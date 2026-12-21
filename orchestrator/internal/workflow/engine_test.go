package workflow

import (
	"context"
	"errors"
	"os"
	"path/filepath"
	"strings"
	"sync"
	"sync/atomic"
	"testing"
	"time"

	"assessment/orchestrator/internal/provider"
	"assessment/orchestrator/internal/skill"
	"assessment/orchestrator/internal/state"
	"assessment/orchestrator/internal/workspace"
)

func TestClarificationFlowAndLimit(t *testing.T) {
	repo := setupRepo(t)
	varRoot := t.TempDir()
	plan := standardPlan(2, 2)
	var reqCalls int32
	std := standardHandler(plan)
	prov := &scriptedProvider{fn: func(ctx context.Context, req provider.Request) (provider.Response, error) {
		if req.TaskKey == "requirements" {
			n := atomic.AddInt32(&reqCalls, 1)
			if n == 1 {
				res := skill.Result{
					Status:        "BLOCKED",
					Summary:       "need storage decision",
					Artifacts:     []skill.ArtifactContent{},
					Findings:      []string{},
					OpenQuestions: []string{"Which persistence backend should be used?"},
					Tasks:         []state.TaskSpec{},
				}
				return respWith(res, req.Profile), nil
			}
			if !strings.Contains(req.Prompt, "JSON file under var/") {
				return provider.Response{}, &provider.Error{Kind: provider.ErrProvider, Message: "clarification answer missing from rerun prompt"}
			}
			return respWith(okResult("requirements clarified", art("requirements.md", "Requirements: JSON file storage.")), req.Profile), nil
		}
		return std(ctx, req)
	}}
	fv := &fakeVerifier{}
	nonTTY := &fakePrompter{interactive: false}
	eng := newTestEngine(t, repo, varRoot, prov, fv, nonTTY, false)
	st, err := eng.Run(context.Background(), mockRunOptions(varRoot))
	if !errors.Is(err, ErrAwaitingHuman) {
		t.Fatalf("expected awaiting human clarification, got %v", err)
	}
	var awe *AwaitingHumanError
	if !errors.As(err, &awe) || awe.Kind != "clarification" || len(awe.Questions) != 1 {
		t.Fatalf("unexpected awaiting error: %v", err)
	}
	if st.Status != state.StatusAwaitingHuman || st.Pending == nil || st.Pending.Kind != "clarification" {
		t.Fatalf("unexpected state: %s %+v", st.Status, st.Pending)
	}
	if st.Task("requirements").Attempts != 0 || st.Task("requirements").Status != state.TaskPending {
		t.Fatalf("clarification attempt should not consume budget: %+v", st.Task("requirements"))
	}
	if len(prov.CallsFor("architecture")) != 0 {
		t.Fatalf("architecture ran before clarification")
	}
	evs := readEvents(t, varRoot, st.ID)
	if !hasEvent(evs, state.EventClarification, "requested") {
		t.Fatalf("missing clarification requested event")
	}

	interactive := &fakePrompter{interactive: true, clarifyFn: func(task string, qs []string) ([]string, error) {
		return []string{"JSON file under var/"}, nil
	}}
	eng2 := newTestEngine(t, repo, varRoot, prov, fv, interactive, false)
	st2, err := eng2.Resume(context.Background(), st.ID)
	if err != nil {
		t.Fatalf("resume with answer: %v", err)
	}
	if st2.Status != state.StatusCompleted {
		t.Fatalf("status = %s", st2.Status)
	}
	if len(st2.Clarifications) != 1 || st2.Clarifications[0].Answers[0] != "JSON file under var/" {
		t.Fatalf("clarification not recorded: %+v", st2.Clarifications)
	}
	if st2.Task("requirements").Attempts != 1 {
		t.Fatalf("requirements attempts = %d, want 1", st2.Task("requirements").Attempts)
	}
	evs2 := readEvents(t, varRoot, st.ID)
	if !hasEvent(evs2, state.EventClarification, "answered") {
		t.Fatalf("missing clarification answered event")
	}

	// Exhausting the two clarification rounds fails the workflow.
	repo2 := setupRepo(t)
	varRoot2 := t.TempDir()
	prov2 := &scriptedProvider{fn: func(ctx context.Context, req provider.Request) (provider.Response, error) {
		if req.TaskKey == "requirements" {
			res := skill.Result{Status: "BLOCKED", Summary: "still ambiguous", Artifacts: []skill.ArtifactContent{}, Findings: []string{}, OpenQuestions: []string{"Still unclear?"}, Tasks: []state.TaskSpec{}}
			return respWith(res, req.Profile), nil
		}
		return std(ctx, req)
	}}
	prompter2 := &fakePrompter{interactive: true, clarifyFn: func(task string, qs []string) ([]string, error) {
		return []string{"answer"}, nil
	}}
	eng3 := newTestEngine(t, repo2, varRoot2, prov2, &fakeVerifier{}, prompter2, false)
	st3, err := eng3.Run(context.Background(), mockRunOptions(varRoot2))
	if err == nil {
		t.Fatalf("expected clarification limit failure")
	}
	var wfErr *WorkflowFailedError
	if !errors.As(err, &wfErr) || !strings.Contains(wfErr.Reason, "clarification limit") {
		t.Fatalf("expected clarification limit error, got %v", err)
	}
	if st3.Status != state.StatusFailed {
		t.Fatalf("status = %s", st3.Status)
	}
	if got := len(prov2.CallsFor("requirements")); got != 3 {
		t.Fatalf("requirements calls = %d, want 3 (2 rounds + failing third)", got)
	}
	if !hasEvent(readEvents(t, varRoot2, st3.ID), state.EventTaskFailed, "clarification_limit") {
		t.Fatalf("missing clarification limit task failure event")
	}
}

func TestClarificationInParallelBatchPreservesSiblingTask(t *testing.T) {
	repo := setupRepo(t)
	varRoot := t.TempDir()
	plan := standardPlan(2, 2)
	std := standardHandler(plan)
	var reqCalls, impactCalls int32
	prov := &scriptedProvider{fn: func(ctx context.Context, req provider.Request) (provider.Response, error) {
		switch req.TaskKey {
		case "requirements":
			n := atomic.AddInt32(&reqCalls, 1)
			if n == 1 {
				res := skill.Result{
					Status:        "BLOCKED",
					Summary:       "need expiry decision",
					Artifacts:     []skill.ArtifactContent{},
					Findings:      []string{},
					OpenQuestions: []string{"What should the default lifetime be?"},
					Tasks:         []state.TaskSpec{},
				}
				return respWith(res, req.Profile), nil
			}
			if !strings.Contains(req.Prompt, "30 days") {
				return provider.Response{}, &provider.Error{Kind: provider.ErrProvider, Message: "clarification answer missing from rerun prompt"}
			}
			return respWith(okResult("requirements clarified", art("requirements.md", "Requirements: 30 days default.")), req.Profile), nil
		case "impact":
			atomic.AddInt32(&impactCalls, 1)
			return std(ctx, req)
		}
		return std(ctx, req)
	}}
	nonTTY := &fakePrompter{interactive: false}
	eng := newTestEngine(t, repo, varRoot, prov, &fakeVerifier{}, nonTTY, false)
	opts := mockRunOptions(varRoot)
	opts.Request = "Brownfield change to the existing shortener."
	st, err := eng.Run(context.Background(), opts)
	if !errors.Is(err, ErrAwaitingHuman) {
		t.Fatalf("expected awaiting human clarification, got %v", err)
	}
	if st.Pending == nil || st.Pending.Kind != "clarification" {
		t.Fatalf("missing clarification pending: %+v", st.Pending)
	}
	if got := st.Task("impact"); got == nil || got.Status != state.TaskDone || got.Attempts != 1 {
		t.Fatalf("parallel impact result was not preserved: %+v", got)
	}
	if atomic.LoadInt32(&impactCalls) != 1 {
		t.Fatalf("impact provider calls = %d, want 1", atomic.LoadInt32(&impactCalls))
	}
	interactive := &fakePrompter{interactive: true, clarifyFn: func(task string, qs []string) ([]string, error) {
		return []string{"30 days by default"}, nil
	}}
	eng2 := newTestEngine(t, repo, varRoot, prov, &fakeVerifier{}, interactive, false)
	st2, err := eng2.Resume(context.Background(), st.ID)
	if err != nil {
		t.Fatalf("resume after clarification: %v", err)
	}
	if st2.Status != state.StatusCompleted {
		t.Fatalf("status = %s", st2.Status)
	}
	if atomic.LoadInt32(&impactCalls) != 1 {
		t.Fatalf("impact provider calls after resume = %d, want 1 (no rerun)", atomic.LoadInt32(&impactCalls))
	}
	if atomic.LoadInt32(&reqCalls) != 2 {
		t.Fatalf("requirements provider calls = %d, want 2", atomic.LoadInt32(&reqCalls))
	}
}

func TestParallelClarificationsDoNotOverwritePending(t *testing.T) {
	repo := setupRepo(t)
	varRoot := t.TempDir()
	plan := standardPlan(2, 2)
	std := standardHandler(plan)
	var reqCalls, impactCalls int32
	prov := &scriptedProvider{fn: func(ctx context.Context, req provider.Request) (provider.Response, error) {
		switch req.TaskKey {
		case "requirements":
			if atomic.AddInt32(&reqCalls, 1) == 1 {
				res := skill.Result{Status: "BLOCKED", Summary: "need TTL decision", Artifacts: []skill.ArtifactContent{}, Findings: []string{}, OpenQuestions: []string{"What should the TTL be?"}, Tasks: []state.TaskSpec{}}
				return respWith(res, req.Profile), nil
			}
			if !strings.Contains(req.Prompt, "30 days by default") {
				return provider.Response{}, &provider.Error{Kind: provider.ErrProvider, Message: "clarification answer missing from requirements rerun"}
			}
			return respWith(okResult("requirements clarified", art("requirements.md", "Requirements: TTL 30 days by default.")), req.Profile), nil
		case "impact":
			if atomic.AddInt32(&impactCalls, 1) == 1 {
				res := skill.Result{Status: "BLOCKED", Summary: "need TTL decision", Artifacts: []skill.ArtifactContent{}, Findings: []string{}, OpenQuestions: []string{"Impact question: which configuration key?"}, Tasks: []state.TaskSpec{}}
				return respWith(res, req.Profile), nil
			}
			if !strings.Contains(req.Prompt, "30 days by default") {
				return provider.Response{}, &provider.Error{Kind: provider.ErrProvider, Message: "clarification answer missing from impact rerun"}
			}
			return std(ctx, req)
		}
		return std(ctx, req)
	}}
	nonTTY := &fakePrompter{interactive: false}
	eng := newTestEngine(t, repo, varRoot, prov, &fakeVerifier{}, nonTTY, false)
	opts := mockRunOptions(varRoot)
	opts.Request = "Brownfield change to the existing shortener."
	st, err := eng.Run(context.Background(), opts)
	if !errors.Is(err, ErrAwaitingHuman) {
		t.Fatalf("expected awaiting clarification, got %v", err)
	}
	if st.Pending == nil || st.Pending.Kind != "clarification" || st.Pending.Task != "requirements" {
		t.Fatalf("pending clarification was overwritten: %+v", st.Pending)
	}
	if got := st.Task("impact"); got == nil || got.Status != state.TaskPending || got.Attempts != 0 || got.ClarificationRounds != 0 {
		t.Fatalf("deferred parallel task state = %+v", got)
	}
	interactive := &fakePrompter{interactive: true, clarifyFn: func(task string, qs []string) ([]string, error) {
		return []string{"30 days by default"}, nil
	}}
	eng2 := newTestEngine(t, repo, varRoot, prov, &fakeVerifier{}, interactive, false)
	st2, err := eng2.Resume(context.Background(), st.ID)
	if err != nil {
		t.Fatalf("resume after clarification: %v", err)
	}
	if st2.Status != state.StatusCompleted {
		t.Fatalf("status = %s", st2.Status)
	}
	if atomic.LoadInt32(&impactCalls) != 2 {
		t.Fatalf("impact calls = %d, want 2 (deferred rerun only)", atomic.LoadInt32(&impactCalls))
	}
}

func TestSelectBatchRunsHighImpactTasksAlone(t *testing.T) {
	hi := &state.TaskState{Spec: state.TaskSpec{Key: "review-a", Skill: "review", HighImpact: true}}
	lo := &state.TaskState{Spec: state.TaskSpec{Key: "review-b", Skill: "review"}}
	batch := selectBatch([]*state.TaskState{hi, lo})
	if len(batch) != 1 || batch[0] != hi {
		t.Fatalf("high-impact task must run alone, batch = %+v", batch)
	}
}

func TestDownstreamClarificationResetsRequirementsAttemptBudget(t *testing.T) {
	repo := setupRepo(t)
	varRoot := t.TempDir()
	plan := standardPlan(2, 2)
	std := standardHandler(plan)
	var reqCount, implCount int32
	prov := &scriptedProvider{fn: func(ctx context.Context, req provider.Request) (provider.Response, error) {
		switch req.TaskKey {
		case "requirements":
			n := atomic.AddInt32(&reqCount, 1)
			if n == 1 {
				return provider.Response{}, &provider.Error{Kind: provider.ErrInvalidOutput, Message: "malformed requirements output"}
			}
			content := "Requirements v1"
			if n >= 3 {
				content = "Requirements v2 after clarification"
			}
			return respWith(okResult("requirements", art("requirements.md", content)), req.Profile), nil
		case "impl":
			if atomic.AddInt32(&implCount, 1) == 1 {
				res := skill.Result{Status: "BLOCKED", Summary: "need answer", Artifacts: []skill.ArtifactContent{}, Findings: []string{}, OpenQuestions: []string{"Which default?"}, Tasks: []state.TaskSpec{}}
				return respWith(res, req.Profile), nil
			}
		}
		return std(ctx, req)
	}}
	interactive := &fakePrompter{interactive: true, clarifyFn: func(task string, qs []string) ([]string, error) {
		return []string{"30 days"}, nil
	}}
	eng := newTestEngine(t, repo, varRoot, prov, &fakeVerifier{}, interactive, false)
	st, err := eng.Run(context.Background(), mockRunOptions(varRoot))
	if err != nil {
		t.Fatalf("Run: %v", err)
	}
	if st.Status != state.StatusCompleted || st.PlanRevision != 2 {
		t.Fatalf("unexpected completion: status=%s revision=%d", st.Status, st.PlanRevision)
	}
	if got := atomic.LoadInt32(&reqCount); got != 3 {
		t.Fatalf("requirements calls = %d, want 3 (initial retry, success, downstream rerun)", got)
	}
	if len(st.Clarifications) != 1 {
		t.Fatalf("clarifications = %d, want 1", len(st.Clarifications))
	}
}

func TestRetryAndFallback(t *testing.T) {
	t.Run("retry then success", func(t *testing.T) {
		repo := setupRepo(t)
		varRoot := t.TempDir()
		plan := standardPlan(2, 2)
		std := standardHandler(plan)
		prov := &scriptedProvider{fn: func(ctx context.Context, req provider.Request) (provider.Response, error) {
			if req.TaskKey == "impl" && req.Attempt == 1 {
				return provider.Response{}, &provider.Error{Kind: provider.ErrTimeout, Message: "timed out"}
			}
			return std(ctx, req)
		}}
		prompter := &fakePrompter{interactive: true}
		eng := newTestEngine(t, repo, varRoot, prov, &fakeVerifier{}, prompter, false)
		st, err := eng.Run(context.Background(), mockRunOptions(varRoot))
		if err != nil {
			t.Fatalf("Run: %v", err)
		}
		if st.Status != state.StatusCompleted || st.Task("impl").Attempts != 2 {
			t.Fatalf("unexpected state: %s attempts=%d", st.Status, st.Task("impl").Attempts)
		}
		evs := readEvents(t, varRoot, st.ID)
		if eventCount(evs, state.EventRetry) != 1 || eventCount(evs, state.EventFallback) != 0 {
			t.Fatalf("events retry=%d fallback=%d", eventCount(evs, state.EventRetry), eventCount(evs, state.EventFallback))
		}
		if eventCount(evs, state.EventRecoveryStarted) != 1 || eventCount(evs, state.EventRecoveryCompleted) != 1 {
			t.Fatalf("recovery events started=%d completed=%d", eventCount(evs, state.EventRecoveryStarted), eventCount(evs, state.EventRecoveryCompleted))
		}
		m := state.ComputeMetrics(evs)
		if m.SuccessRate == nil || *m.SuccessRate != 1 || m.RetryFrequency == nil || *m.RetryFrequency != 1 {
			t.Fatalf("unexpected metrics: %+v", m)
		}
		if m.MTTRSeconds == nil || m.TaskSuccessRate == nil || *m.TaskSuccessRate != 1 {
			t.Fatalf("missing mttr/task success: %+v", m)
		}
	})

	t.Run("fallback after primary exhausted", func(t *testing.T) {
		repo := setupRepo(t)
		varRoot := t.TempDir()
		plan := standardPlan(2, 2)
		std := standardHandler(plan)
		var fallbackCalls int32
		prov := &scriptedProvider{fn: func(ctx context.Context, req provider.Request) (provider.Response, error) {
			if req.TaskKey == "impl" {
				if req.Profile != provider.ProfileFallback {
					return provider.Response{}, &provider.Error{Kind: provider.ErrUnavailable, Message: "service unavailable"}
				}
				atomic.AddInt32(&fallbackCalls, 1)
			}
			return std(ctx, req)
		}}
		eng := newTestEngine(t, repo, varRoot, prov, &fakeVerifier{}, &fakePrompter{interactive: true}, true)
		st, err := eng.Run(context.Background(), mockRunOptions(varRoot))
		if err != nil {
			t.Fatalf("Run with fallback: %v", err)
		}
		if st.Status != state.StatusCompleted || st.Task("impl").Attempts != 3 || !st.Task("impl").FallbackUsed {
			t.Fatalf("unexpected impl state: %+v", st.Task("impl"))
		}
		if atomic.LoadInt32(&fallbackCalls) != 1 {
			t.Fatalf("fallback calls = %d", fallbackCalls)
		}
		calls := prov.CallsFor("impl")
		if len(calls) != 3 || calls[0].Profile != provider.ProfilePrimary || calls[1].Profile != provider.ProfilePrimary || calls[2].Profile != provider.ProfileFallback {
			t.Fatalf("unexpected impl profiles: %+v", calls)
		}
		evs := readEvents(t, varRoot, st.ID)
		if !hasEvent(evs, state.EventFallback, "scheduled") || eventCount(evs, state.EventFallback) != 1 {
			t.Fatalf("fallback event missing")
		}
	})

	t.Run("fallback disabled fails", func(t *testing.T) {
		repo := setupRepo(t)
		varRoot := t.TempDir()
		plan := standardPlan(2, 2)
		std := standardHandler(plan)
		prov := &scriptedProvider{fn: func(ctx context.Context, req provider.Request) (provider.Response, error) {
			if req.TaskKey == "impl" {
				return provider.Response{}, &provider.Error{Kind: provider.ErrTimeout, Message: "timed out"}
			}
			return std(ctx, req)
		}}
		eng := newTestEngine(t, repo, varRoot, prov, &fakeVerifier{}, &fakePrompter{interactive: true}, false)
		st, err := eng.Run(context.Background(), mockRunOptions(varRoot))
		if err == nil || st.Status != state.StatusFailed {
			t.Fatalf("expected failure without fallback, err=%v status=%s", err, st.Status)
		}
		if st.Task("impl").Attempts != 2 || eventCount(readEvents(t, varRoot, st.ID), state.EventFallback) != 0 {
			t.Fatalf("unexpected retry/fallback state: attempts=%d", st.Task("impl").Attempts)
		}
	})

	t.Run("invalid output never falls back", func(t *testing.T) {
		repo := setupRepo(t)
		varRoot := t.TempDir()
		plan := standardPlan(2, 2)
		std := standardHandler(plan)
		prov := &scriptedProvider{fn: func(ctx context.Context, req provider.Request) (provider.Response, error) {
			if req.TaskKey == "impl" {
				return provider.Response{}, &provider.Error{Kind: provider.ErrInvalidOutput, Message: "bad structured output"}
			}
			return std(ctx, req)
		}}
		eng := newTestEngine(t, repo, varRoot, prov, &fakeVerifier{}, &fakePrompter{interactive: true}, true)
		st, err := eng.Run(context.Background(), mockRunOptions(varRoot))
		if err == nil || st.Status != state.StatusFailed {
			t.Fatalf("expected failure, err=%v", err)
		}
		evs := readEvents(t, varRoot, st.ID)
		if eventCount(evs, state.EventFallback) != 0 {
			t.Fatalf("invalid output must not fall back")
		}
		if st.Task("impl").Attempts != 2 || eventCount(evs, state.EventRetry) != 1 {
			t.Fatalf("invalid output retry budget wrong: attempts=%d retries=%d", st.Task("impl").Attempts, eventCount(evs, state.EventRetry))
		}
	})

	t.Run("provider policy fails immediately", func(t *testing.T) {
		repo := setupRepo(t)
		varRoot := t.TempDir()
		plan := standardPlan(2, 2)
		std := standardHandler(plan)
		prov := &scriptedProvider{fn: func(ctx context.Context, req provider.Request) (provider.Response, error) {
			if req.TaskKey == "impl" {
				return provider.Response{}, &provider.Error{Kind: provider.ErrPolicy, Message: "provider permission denied"}
			}
			return std(ctx, req)
		}}
		eng := newTestEngine(t, repo, varRoot, prov, &fakeVerifier{}, &fakePrompter{interactive: true}, true)
		st, err := eng.Run(context.Background(), mockRunOptions(varRoot))
		if err == nil || st.Status != state.StatusFailed {
			t.Fatalf("expected policy failure, err=%v", err)
		}
		if st.Task("impl").Attempts != 1 {
			t.Fatalf("policy failure should not retry: attempts=%d", st.Task("impl").Attempts)
		}
		evs := readEvents(t, varRoot, st.ID)
		if eventCount(evs, state.EventRetry) != 0 || eventCount(evs, state.EventFallback) != 0 || !hasEvent(evs, state.EventPolicy, "violation") {
			t.Fatalf("unexpected policy failure events")
		}
	})

	t.Run("result failed retries without fallback", func(t *testing.T) {
		repo := setupRepo(t)
		varRoot := t.TempDir()
		plan := standardPlan(2, 2)
		std := standardHandler(plan)
		prov := &scriptedProvider{fn: func(ctx context.Context, req provider.Request) (provider.Response, error) {
			if req.TaskKey == "impl" && req.Attempt == 1 {
				res := skill.Result{Status: "FAILED", Summary: "could not implement", Artifacts: []skill.ArtifactContent{}, Findings: []string{}, OpenQuestions: []string{}, Tasks: []state.TaskSpec{}}
				return respWith(res, req.Profile), nil
			}
			return std(ctx, req)
		}}
		eng := newTestEngine(t, repo, varRoot, prov, &fakeVerifier{}, &fakePrompter{interactive: true}, true)
		st, err := eng.Run(context.Background(), mockRunOptions(varRoot))
		if err != nil {
			t.Fatalf("Run: %v", err)
		}
		if st.Status != state.StatusCompleted || st.Task("impl").Attempts != 2 {
			t.Fatalf("unexpected state: %s attempts=%d", st.Status, st.Task("impl").Attempts)
		}
		if eventCount(readEvents(t, varRoot, st.ID), state.EventFallback) != 0 {
			t.Fatalf("result failure must not fall back")
		}
	})
}

func TestVerificationFailureRollbackAndRetry(t *testing.T) {
	repo := setupRepo(t)
	varRoot := t.TempDir()
	plan := standardPlan(2, 2)
	std := standardHandler(plan)
	var seenSecondAttemptContent string
	var mu sync.Mutex
	prov := &scriptedProvider{fn: func(ctx context.Context, req provider.Request) (provider.Response, error) {
		if req.TaskKey == "impl" && req.Attempt == 2 {
			data, _ := os.ReadFile(filepath.Join(req.WorkspaceDir, "README.md"))
			mu.Lock()
			seenSecondAttemptContent = string(data)
			mu.Unlock()
		}
		return std(ctx, req)
	}}
	var shortenerCalls int32
	fv := &fakeVerifier{}
	fv.shortenerFn = func() (workspace.Result, error) {
		if atomic.AddInt32(&shortenerCalls, 1) == 1 {
			return workspace.Result{ExitCode: 1, Stderr: "tests failed on first attempt"}, nil
		}
		return workspace.Result{ExitCode: 0}, nil
	}
	eng := newTestEngine(t, repo, varRoot, prov, fv, &fakePrompter{interactive: true}, true)
	st, err := eng.Run(context.Background(), mockRunOptions(varRoot))
	if err != nil {
		t.Fatalf("Run: %v", err)
	}
	if st.Status != state.StatusCompleted || st.Task("impl").Attempts != 2 {
		t.Fatalf("unexpected state: %s attempts=%d", st.Status, st.Task("impl").Attempts)
	}
	mu.Lock()
	rollbackSeen := seenSecondAttemptContent
	mu.Unlock()
	if rollbackSeen != "base readme\n" {
		t.Fatalf("workspace was not rolled back before retry: %q", rollbackSeen)
	}
	evs := readEvents(t, varRoot, st.ID)
	if !hasEvent(evs, state.EventVerification, "failed") || !hasEvent(evs, state.EventRollback, "rolled_back") || !hasEvent(evs, state.EventRetry, "scheduled") {
		t.Fatalf("missing verification failure/rollback/retry events")
	}
	if eventCount(evs, state.EventFallback) != 0 {
		t.Fatalf("verification failure must not fall back")
	}
	calls := prov.CallsFor("impl")
	if len(calls) != 2 || !strings.Contains(calls[1].Prompt, "tests failed on first attempt") {
		t.Fatalf("verification feedback not passed to retry prompt")
	}
}

func TestPolicyViolationsAndControlledFaults(t *testing.T) {
	plan := standardPlan(2, 2)
	std := standardHandler(plan)

	t.Run("out of scope file", func(t *testing.T) {
		repo := setupRepo(t)
		varRoot := t.TempDir()
		prov := &scriptedProvider{fn: func(ctx context.Context, req provider.Request) (provider.Response, error) {
			if req.TaskKey == "impl" {
				_ = os.WriteFile(filepath.Join(req.WorkspaceDir, "README.md"), []byte("ok\n"), 0o644)
				_ = os.WriteFile(filepath.Join(req.WorkspaceDir, "outside.txt"), []byte("out of scope\n"), 0o644)
				return respWith(okResult("done"), req.Profile), nil
			}
			return std(ctx, req)
		}}
		fv := &fakeVerifier{}
		eng := newTestEngine(t, repo, varRoot, prov, fv, &fakePrompter{interactive: true}, false)
		st, err := eng.Run(context.Background(), mockRunOptions(varRoot))
		if err == nil || st.Status != state.StatusFailed {
			t.Fatalf("expected policy failure, err=%v status=%s", err, st.Status)
		}
		if fv.formatCalls != 0 {
			t.Fatalf("verification ran before policy check")
		}
		evs := readEvents(t, varRoot, st.ID)
		if !hasEvent(evs, state.EventPolicy, "violation") || !hasEvent(evs, state.EventRollback, "rolled_back") {
			t.Fatalf("missing policy/rollback events")
		}
		ws, err := workspace.Open(repo, varRoot, st.ID, st.Baseline)
		if err != nil {
			t.Fatal(err)
		}
		if _, err := os.Stat(filepath.Join(ws.Dir, "outside.txt")); !os.IsNotExist(err) {
			t.Fatalf("out-of-scope file survived rollback")
		}
		if data, _ := os.ReadFile(filepath.Join(ws.Dir, "README.md")); string(data) != "base readme\n" {
			t.Fatalf("in-scope edit survived policy rollback: %q", data)
		}
		if _, err := eng.Resume(context.Background(), st.ID); err == nil || !strings.Contains(err.Error(), "non-recoverable") {
			t.Fatalf("failed policy violation must not resume: %v", err)
		}
	})

	t.Run("protected path", func(t *testing.T) {
		repo := setupRepo(t)
		varRoot := t.TempDir()
		prov := &scriptedProvider{fn: func(ctx context.Context, req provider.Request) (provider.Response, error) {
			if req.TaskKey == "impl" {
				_ = os.WriteFile(filepath.Join(req.WorkspaceDir, "Makefile"), []byte("evil:\n"), 0o644)
				return respWith(okResult("done"), req.Profile), nil
			}
			return std(ctx, req)
		}}
		eng := newTestEngine(t, repo, varRoot, prov, &fakeVerifier{}, &fakePrompter{interactive: true}, false)
		st, err := eng.Run(context.Background(), mockRunOptions(varRoot))
		if err == nil || st.Status != state.StatusFailed {
			t.Fatalf("expected protected path failure")
		}
		evs := readEvents(t, varRoot, st.ID)
		if !hasEvent(evs, state.EventPolicy, "violation") {
			t.Fatalf("missing policy event")
		}
	})

	t.Run("secret-like content", func(t *testing.T) {
		repo := setupRepo(t)
		varRoot := t.TempDir()
		prov := &scriptedProvider{fn: func(ctx context.Context, req provider.Request) (provider.Response, error) {
			if req.TaskKey == "impl" {
				_ = os.WriteFile(filepath.Join(req.WorkspaceDir, "README.md"), []byte("key AKIAIOSFODNN7EXAMPLE\n"), 0o644)
				return respWith(okResult("done"), req.Profile), nil
			}
			return std(ctx, req)
		}}
		eng := newTestEngine(t, repo, varRoot, prov, &fakeVerifier{}, &fakePrompter{interactive: true}, false)
		st, err := eng.Run(context.Background(), mockRunOptions(varRoot))
		if err == nil || st.Status != state.StatusFailed {
			t.Fatalf("expected secret policy failure")
		}
		evs := readEvents(t, varRoot, st.ID)
		if !hasEvent(evs, state.EventPolicy, "violation") {
			t.Fatalf("missing policy event")
		}
	})

	t.Run("read-only task changes files", func(t *testing.T) {
		repo := setupRepo(t)
		varRoot := t.TempDir()
		prov := &scriptedProvider{fn: func(ctx context.Context, req provider.Request) (provider.Response, error) {
			if req.TaskKey == "tests" {
				_ = os.WriteFile(filepath.Join(req.WorkspaceDir, "README.md"), []byte("read only should not edit\n"), 0o644)
				return respWith(okResult("tests"), req.Profile), nil
			}
			return std(ctx, req)
		}}
		eng := newTestEngine(t, repo, varRoot, prov, &fakeVerifier{}, &fakePrompter{interactive: true}, false)
		st, err := eng.Run(context.Background(), mockRunOptions(varRoot))
		if err == nil || st.Status != state.StatusFailed {
			t.Fatalf("expected read-only integrity failure")
		}
		evs := readEvents(t, varRoot, st.ID)
		if !hasEvent(evs, state.EventPolicy, "violation") || !hasEvent(evs, state.EventRollback, "rolled_back") {
			t.Fatalf("missing read-only policy/rollback events")
		}
	})

	t.Run("controlled out_of_scope fault", func(t *testing.T) {
		repo := setupRepo(t)
		varRoot := t.TempDir()
		prov := &scriptedProvider{fn: std}
		faults := []state.FaultSpec{{Skill: "implementation", Attempt: 1, Fault: "out_of_scope"}}
		eng := newTestEngine(t, repo, varRoot, prov, &fakeVerifier{}, &fakePrompter{interactive: true}, false)
		st, err := eng.Run(context.Background(), mockRunOptions(varRoot, faults...))
		if err == nil || st.Status != state.StatusFailed {
			t.Fatalf("expected controlled fault failure, err=%v", err)
		}
		if len(prov.CallsFor("impl")) != 0 {
			t.Fatalf("controlled fault attempt should not call the provider")
		}
		evs := readEvents(t, varRoot, st.ID)
		sawControlled := false
		for _, e := range evs {
			if e.Task == "impl" && e.Origin == state.OriginControlledFault {
				sawControlled = true
			}
		}
		if !sawControlled {
			t.Fatalf("missing CONTROLLED_FAULT origin on task events")
		}
		if !hasEvent(evs, state.EventPolicy, "violation") || !hasEvent(evs, state.EventRollback, "rolled_back") {
			t.Fatalf("missing policy/rollback events")
		}
	})

	t.Run("controlled verify_fail fault retries and rolls back", func(t *testing.T) {
		repo := setupRepo(t)
		varRoot := t.TempDir()
		prov := &scriptedProvider{fn: std}
		faults := []state.FaultSpec{{Skill: "implementation", Attempt: 1, Fault: "verify_fail"}}
		eng := newTestEngine(t, repo, varRoot, prov, &fakeVerifier{}, &fakePrompter{interactive: true}, false)
		st, err := eng.Run(context.Background(), mockRunOptions(varRoot, faults...))
		if err != nil {
			t.Fatalf("Run: %v", err)
		}
		if st.Status != state.StatusCompleted || st.Task("impl").Attempts != 2 {
			t.Fatalf("unexpected state: %s attempts=%d", st.Status, st.Task("impl").Attempts)
		}
		if got := len(prov.CallsFor("impl")); got != 1 {
			t.Fatalf("provider impl calls = %d, want 1 (second attempt only)", got)
		}
		evs := readEvents(t, varRoot, st.ID)
		if !hasEvent(evs, state.EventVerification, "failed") || !hasEvent(evs, state.EventRollback, "rolled_back") || !hasEvent(evs, state.EventRetry, "scheduled") {
			t.Fatalf("missing controlled verify/rollback/retry events")
		}
	})
}

func TestReviewReplanAndLimit(t *testing.T) {
	plan := standardPlan(2, 2)
	std := standardHandler(plan)
	t.Run("changes required replans and completes", func(t *testing.T) {
		repo := setupRepo(t)
		varRoot := t.TempDir()
		var reviewCalls int32
		prov := &scriptedProvider{fn: func(ctx context.Context, req provider.Request) (provider.Response, error) {
			if req.TaskKey == "review" {
				if atomic.AddInt32(&reviewCalls, 1) == 1 {
					res := skill.Result{
						Status:        "CHANGES_REQUIRED",
						Summary:       "needs work",
						Artifacts:     []skill.ArtifactContent{{Name: "review.md", Content: "issues"}},
						Findings:      []string{"BLOCKING: tests must cover rollback"},
						OpenQuestions: []string{},
						Tasks:         []state.TaskSpec{},
					}
					return respWith(res, req.Profile), nil
				}
			}
			return std(ctx, req)
		}}
		prompter := &fakePrompter{interactive: true}
		eng := newTestEngine(t, repo, varRoot, prov, &fakeVerifier{}, prompter, false)
		st, err := eng.Run(context.Background(), mockRunOptions(varRoot))
		if err != nil {
			t.Fatalf("Run: %v", err)
		}
		if st.Status != state.StatusCompleted || st.PlanRevision != 2 {
			t.Fatalf("unexpected completion: status=%s revision=%d", st.Status, st.PlanRevision)
		}
		if got := len(prov.CallsFor("planning")); got != 2 {
			t.Fatalf("planning calls = %d, want 2", got)
		}
		if got := len(prov.CallsFor("impl")); got != 2 {
			t.Fatalf("impl calls = %d, want 2 after replan reruns every task", got)
		}
		planCalls := prov.CallsFor("planning")
		if !strings.Contains(planCalls[1].Prompt, "tests must cover rollback") {
			t.Fatalf("review feedback missing from replan prompt")
		}
		if len(prompter.approveCalls) != 4 {
			t.Fatalf("approval prompts = %d, want 4 (design + plan rev1 + plan rev2 + release)", len(prompter.approveCalls))
		}
		evs := readEvents(t, varRoot, st.ID)
		if !hasEvent(evs, state.EventReplan, "scheduled") {
			t.Fatalf("missing replan event")
		}
	})

	t.Run("replan limit fails workflow", func(t *testing.T) {
		repo := setupRepo(t)
		varRoot := t.TempDir()
		prov := &scriptedProvider{fn: func(ctx context.Context, req provider.Request) (provider.Response, error) {
			if req.TaskKey == "review" {
				res := skill.Result{
					Status:        "CHANGES_REQUIRED",
					Summary:       "still needs work",
					Artifacts:     []skill.ArtifactContent{},
					Findings:      []string{"BLOCKING: still broken"},
					OpenQuestions: []string{},
					Tasks:         []state.TaskSpec{},
				}
				return respWith(res, req.Profile), nil
			}
			return std(ctx, req)
		}}
		eng := newTestEngine(t, repo, varRoot, prov, &fakeVerifier{}, &fakePrompter{interactive: true}, false)
		st, err := eng.Run(context.Background(), mockRunOptions(varRoot))
		if err == nil || st.Status != state.StatusFailed {
			t.Fatalf("expected replan limit failure, err=%v status=%s", err, st.Status)
		}
		if st.PlanRevision != 2 {
			t.Fatalf("plan revision = %d, want 2", st.PlanRevision)
		}
		if got := len(prov.CallsFor("planning")); got != 2 {
			t.Fatalf("planning calls = %d, want 2", got)
		}
		evs := readEvents(t, varRoot, st.ID)
		if !hasEvent(evs, state.EventReplan, "limit_reached") {
			t.Fatalf("missing replan limit event")
		}
	})

	t.Run("controlled changes_required fault triggers replan", func(t *testing.T) {
		repo := setupRepo(t)
		varRoot := t.TempDir()
		prov := &scriptedProvider{fn: std}
		faults := []state.FaultSpec{{Skill: "review", Attempt: 1, Fault: "changes_required"}}
		eng := newTestEngine(t, repo, varRoot, prov, &fakeVerifier{}, &fakePrompter{interactive: true}, false)
		st, err := eng.Run(context.Background(), mockRunOptions(varRoot, faults...))
		if err != nil {
			t.Fatalf("Run: %v", err)
		}
		if st.Status != state.StatusCompleted || st.PlanRevision != 2 {
			t.Fatalf("unexpected: %s rev=%d", st.Status, st.PlanRevision)
		}
		if got := len(prov.CallsFor("review")); got != 1 {
			t.Fatalf("review calls = %d, want 1 (revision 2 only)", got)
		}
		evs := readEvents(t, varRoot, st.ID)
		if !hasEvent(evs, state.EventReplan, "scheduled") {
			t.Fatalf("missing replan event")
		}
		sawControlledReview := false
		for _, e := range evs {
			if e.Task == "review" && e.Type == state.EventTaskStarted && e.Origin == state.OriginControlledFault {
				sawControlledReview = true
			}
		}
		if !sawControlledReview {
			t.Fatalf("missing CONTROLLED_FAULT review attempt")
		}
	})
}

func TestParallelReadsAndMutatingExclusivity(t *testing.T) {
	t.Run("seed read-only tasks overlap and join", func(t *testing.T) {
		repo := setupRepo(t)
		varRoot := t.TempDir()
		plan := standardPlan(2, 2)
		std := standardHandler(plan)
		var mu sync.Mutex
		started := 0
		both := make(chan struct{})
		prov := &scriptedProvider{fn: func(ctx context.Context, req provider.Request) (provider.Response, error) {
			if req.TaskKey == "requirements" || req.TaskKey == "impact" {
				mu.Lock()
				started++
				if started == 2 {
					close(both)
				}
				mu.Unlock()
				select {
				case <-both:
				case <-time.After(3 * time.Second):
					return provider.Response{}, &provider.Error{Kind: provider.ErrProvider, Message: "read-only tasks did not run in parallel"}
				}
			}
			return std(ctx, req)
		}}
		eng := newTestEngine(t, repo, varRoot, prov, &fakeVerifier{}, &fakePrompter{interactive: true}, false)
		opts := mockRunOptions(varRoot)
		opts.Request = "Brownfield enhancement: add aliases to the existing shortener."
		st, err := eng.Run(context.Background(), opts)
		if err != nil {
			t.Fatalf("Run: %v", err)
		}
		if st.Status != state.StatusCompleted || !st.Brownfield {
			t.Fatalf("unexpected: %s brownfield=%v", st.Status, st.Brownfield)
		}
		if prov.maxActive < 2 {
			t.Fatalf("max active provider calls = %d, want 2 for parallel reads", prov.maxActive)
		}
		if st.Task("impact") == nil {
			t.Fatalf("impact task missing for brownfield workflow")
		}
		archCalls := prov.CallsFor("architecture")
		if len(archCalls) == 0 || !strings.Contains(archCalls[0].Prompt, "impact.md") {
			t.Fatalf("impact artifact not passed to architecture prompt")
		}
	})

	t.Run("mutating tasks are exclusive", func(t *testing.T) {
		repo := setupRepo(t)
		varRoot := t.TempDir()
		plan := []state.TaskSpec{
			{Key: "impla", Title: "Impl A", Skill: "implementation", Objective: "Implement A", DependsOn: []string{}, Mutating: true, WriteScope: []string{"README.md"}, MaxAttempts: 2, HighImpact: false},
			{Key: "implb", Title: "Impl B", Skill: "implementation", Objective: "Implement B", DependsOn: []string{}, Mutating: true, WriteScope: []string{"NOTES.md"}, MaxAttempts: 2, HighImpact: false},
			{Key: "docs", Title: "Docs", Skill: "documentation", Objective: "Document", DependsOn: []string{"impla", "implb"}, Mutating: true, WriteScope: []string{"README.md"}, MaxAttempts: 2, HighImpact: false},
			{Key: "tests", Title: "Tests", Skill: "testing", Objective: "Test", DependsOn: []string{"impla", "implb"}, Mutating: false, WriteScope: []string{}, MaxAttempts: 2, HighImpact: false},
			{Key: "review", Title: "Review", Skill: "review", Objective: "Review", DependsOn: []string{"docs", "tests"}, Mutating: false, WriteScope: []string{}, MaxAttempts: 2, HighImpact: false},
			{Key: "release", Title: "Release", Skill: "release", Objective: "Release", DependsOn: []string{"review"}, Mutating: false, WriteScope: []string{}, MaxAttempts: 2, HighImpact: false},
		}
		prov := &scriptedProvider{fn: standardHandler(plan)}
		eng := newTestEngine(t, repo, varRoot, prov, &fakeVerifier{}, &fakePrompter{interactive: true}, false)
		st, err := eng.Run(context.Background(), mockRunOptions(varRoot))
		if err != nil {
			t.Fatalf("Run: %v", err)
		}
		if st.Status != state.StatusCompleted {
			t.Fatalf("status = %s", st.Status)
		}
		if prov.maxMut != 1 {
			t.Fatalf("max concurrent mutating provider calls = %d, want 1", prov.maxMut)
		}
		if len(prov.CallsFor("impla")) != 1 || len(prov.CallsFor("implb")) != 1 {
			t.Fatalf("expected both implementation tasks to run")
		}
	})
}

func TestSafeStopAndResume(t *testing.T) {
	repo := setupRepo(t)
	varRoot := t.TempDir()
	plan := standardPlan(2, 2)
	std := standardHandler(plan)
	started := make(chan struct{})
	prov := &scriptedProvider{fn: func(ctx context.Context, req provider.Request) (provider.Response, error) {
		if req.TaskKey == "impl" {
			if err := os.WriteFile(filepath.Join(req.WorkspaceDir, "README.md"), []byte("partial edit\n"), 0o644); err != nil {
				return provider.Response{}, err
			}
			select {
			case <-started:
			default:
				close(started)
			}
			<-ctx.Done()
			return provider.Response{}, ctx.Err()
		}
		return std(ctx, req)
	}}
	eng := newTestEngine(t, repo, varRoot, prov, &fakeVerifier{}, &fakePrompter{interactive: true}, false)
	ctx, cancel := context.WithCancel(context.Background())
	type runRes struct {
		st  *state.State
		err error
	}
	ch := make(chan runRes, 1)
	go func() {
		st, err := eng.Run(ctx, mockRunOptions(varRoot))
		ch <- runRes{st: st, err: err}
	}()
	select {
	case <-started:
	case <-time.After(3 * time.Second):
		t.Fatalf("implementation provider did not start")
	}
	cancel()
	var out runRes
	select {
	case out = <-ch:
	case <-time.After(5 * time.Second):
		t.Fatalf("engine did not stop promptly")
	}
	if !errors.Is(out.err, ErrStopped) {
		t.Fatalf("expected ErrStopped, got %v", out.err)
	}
	if out.st.Status != state.StatusStopped {
		t.Fatalf("status = %s, want stopped", out.st.Status)
	}
	implTask := out.st.Task("impl")
	if implTask.Status != state.TaskPending || implTask.Attempts != 0 {
		t.Fatalf("stopped task state = status %s attempts %d, want pending/0", implTask.Status, implTask.Attempts)
	}
	ws, err := workspace.Open(repo, varRoot, out.st.ID, out.st.Baseline)
	if err != nil {
		t.Fatal(err)
	}
	if data, _ := os.ReadFile(filepath.Join(ws.Dir, "README.md")); string(data) != "base readme\n" {
		t.Fatalf("partial edit survived safe stop: %q", data)
	}
	evs := readEvents(t, varRoot, out.st.ID)
	if !hasEvent(evs, state.EventRollback, "rolled_back") || !hasEvent(evs, state.EventWorkflowStopped, "stopped") {
		t.Fatalf("missing stop rollback/stopped events")
	}

	prov2 := &scriptedProvider{fn: std}
	eng2 := newTestEngine(t, repo, varRoot, prov2, &fakeVerifier{}, &fakePrompter{interactive: true}, false)
	st2, err := eng2.Resume(context.Background(), out.st.ID)
	if err != nil {
		t.Fatalf("Resume: %v", err)
	}
	if st2.Status != state.StatusCompleted {
		t.Fatalf("resumed status = %s", st2.Status)
	}
	if st2.Task("impl").Attempts != 1 {
		t.Fatalf("resumed impl attempts = %d, want 1", st2.Task("impl").Attempts)
	}
	evs2 := readEvents(t, varRoot, out.st.ID)
	if !hasEvent(evs2, state.EventWorkflowStarted, "resumed") {
		t.Fatalf("missing resumed workflow event")
	}
}

func TestInfrastructureFailureStopsWithoutRetry(t *testing.T) {
	repo := setupRepo(t)
	varRoot := t.TempDir()
	plan := standardPlan(3, 2)
	std := standardHandler(plan)
	prov := &scriptedProvider{fn: std}
	fv := &fakeVerifier{}
	fv.formatFn = func() (workspace.Result, error) {
		return workspace.Result{
			ExitCode: 1,
			Stderr:   "Error: Could not find or load main class org.gradle.wrapper.GradleWrapperMain\nCaused by: java.lang.ClassNotFoundException: org.gradle.wrapper.GradleWrapperMain\n",
		}, nil
	}
	eng := newTestEngine(t, repo, varRoot, prov, fv, &fakePrompter{interactive: true}, true)
	st, err := eng.Run(context.Background(), mockRunOptions(varRoot))
	if err == nil {
		t.Fatalf("expected infrastructure failure")
	}
	var wfErr *WorkflowFailedError
	if !errors.As(err, &wfErr) || !strings.Contains(wfErr.Reason, "infrastructure failure") {
		t.Fatalf("expected infrastructure WorkflowFailedError, got %v", err)
	}
	if st.Status != state.StatusFailed {
		t.Fatalf("status = %s", st.Status)
	}
	impl := st.Task("impl")
	if impl.Status != state.TaskFailed || impl.Attempts != 1 {
		t.Fatalf("implementation state = status %s attempts %d, want failed/1 (no retry)", impl.Status, impl.Attempts)
	}
	if !strings.Contains(impl.LastError, "infrastructure failure") {
		t.Fatalf("last error not classified as infrastructure: %q", impl.LastError)
	}
	if got := len(prov.CallsFor("impl")); got != 1 {
		t.Fatalf("provider implementation calls = %d, want 1 (no repeated expensive calls)", got)
	}
	if fv.baselineCalls != 1 || fv.formatCalls != 1 || fv.shortenerCalls != 0 {
		t.Fatalf("verifier calls baseline=%d format=%d shortener=%d", fv.baselineCalls, fv.formatCalls, fv.shortenerCalls)
	}
	evs := readEvents(t, varRoot, st.ID)
	if eventCount(evs, state.EventRetry) != 0 || eventCount(evs, state.EventFallback) != 0 || eventCount(evs, state.EventRecoveryStarted) != 0 {
		t.Fatalf("infrastructure failure must not retry or fall back")
	}
	if !hasEvent(evs, state.EventTaskFailed, "infrastructure") {
		t.Fatalf("missing task_failed infrastructure event")
	}
	sawInfraVerification := false
	for _, e := range evs {
		if e.Type == state.EventVerification && e.Outcome == "failed" {
			if v, ok := e.Detail["infrastructure_failure"].(bool); ok && v && e.Detail["stage"] == "format" {
				sawInfraVerification = true
			}
		}
	}
	if !sawInfraVerification {
		t.Fatalf("missing infrastructure_failure marker on verification event")
	}
	ws, err := workspace.Open(repo, varRoot, st.ID, st.Baseline)
	if err != nil {
		t.Fatal(err)
	}
	if data, _ := os.ReadFile(filepath.Join(ws.Dir, "README.md")); string(data) != "base readme\n" {
		t.Fatalf("workspace was not rolled back after infrastructure failure: %q", data)
	}
}

func TestBaselineSandboxFailureStopsBeforeProviderDispatch(t *testing.T) {
	repo := setupRepo(t)
	varRoot := t.TempDir()
	plan := standardPlan(2, 2)
	prov := &scriptedProvider{fn: standardHandler(plan)}
	fv := &fakeVerifier{}
	fv.baselineFn = func() (workspace.Result, error) {
		return workspace.Result{
			ExitCode: 1,
			Stderr:   "Error: Could not find or load main class org.gradle.wrapper.GradleWrapperMain\nCaused by: java.lang.ClassNotFoundException: org.gradle.wrapper.GradleWrapperMain\n",
		}, nil
	}
	eng := newTestEngine(t, repo, varRoot, prov, fv, &fakePrompter{interactive: true}, false)
	st, err := eng.Run(context.Background(), mockRunOptions(varRoot))
	if err == nil {
		t.Fatalf("expected baseline infrastructure failure")
	}
	var wfErr *WorkflowFailedError
	if !errors.As(err, &wfErr) || !strings.Contains(wfErr.Reason, "infrastructure failure") {
		t.Fatalf("expected infrastructure WorkflowFailedError, got %v", err)
	}
	if st.Status != state.StatusFailed {
		t.Fatalf("status = %s", st.Status)
	}
	if got := len(prov.Calls()); got != 0 {
		t.Fatalf("provider calls = %d, want 0 before baseline infrastructure passes", got)
	}
	evs := readEvents(t, varRoot, st.ID)
	if eventCount(evs, state.EventTaskStarted) != 0 || eventCount(evs, state.EventRetry) != 0 || eventCount(evs, state.EventFallback) != 0 {
		t.Fatalf("no tasks/retries/fallback should run when baseline sandbox is broken")
	}
	sawBaseline := false
	for _, e := range evs {
		if e.Type == state.EventVerification && e.Outcome == "failed" && e.Detail["stage"] == "baseline-sandbox" {
			if v, ok := e.Detail["infrastructure_failure"].(bool); ok && v {
				sawBaseline = true
			}
		}
	}
	if !sawBaseline {
		t.Fatalf("missing baseline-sandbox infrastructure verification event")
	}
}

func TestClarificationDuringImplementationReplansUpstream(t *testing.T) {
	repo := setupRepo(t)
	varRoot := t.TempDir()
	plan := standardPlan(2, 2)
	std := standardHandler(plan)
	var reqCount, implCount int32
	prov := &scriptedProvider{fn: func(ctx context.Context, req provider.Request) (provider.Response, error) {
		switch req.TaskKey {
		case "requirements":
			n := atomic.AddInt32(&reqCount, 1)
			content := "Requirements v1"
			if n >= 2 {
				content = "Requirements v2 after clarification"
			}
			return respWith(okResult("requirements", art("requirements.md", content)), req.Profile), nil
		case "impl":
			if atomic.AddInt32(&implCount, 1) == 1 {
				res := skill.Result{Status: "BLOCKED", Summary: "need answer", Artifacts: []skill.ArtifactContent{}, Findings: []string{}, OpenQuestions: []string{"Should aliases be case-sensitive?"}, Tasks: []state.TaskSpec{}}
				return respWith(res, req.Profile), nil
			}
		}
		return std(ctx, req)
	}}
	interactive := &fakePrompter{interactive: true, clarifyFn: func(task string, qs []string) ([]string, error) {
		return []string{"Treat aliases as case-sensitive."}, nil
	}}
	eng := newTestEngine(t, repo, varRoot, prov, &fakeVerifier{}, interactive, false)
	st, err := eng.Run(context.Background(), mockRunOptions(varRoot))
	if err != nil {
		t.Fatalf("Run: %v", err)
	}
	if st.Status != state.StatusCompleted || st.PlanRevision != 2 {
		t.Fatalf("unexpected: status=%s revision=%d", st.Status, st.PlanRevision)
	}
	if atomic.LoadInt32(&reqCount) != 2 {
		t.Fatalf("requirements calls = %d, want 2 (initial + upstream rerun)", reqCount)
	}
	if atomic.LoadInt32(&implCount) != 2 {
		t.Fatalf("impl calls = %d, want 2 (clarification attempt + rerun)", implCount)
	}
	evs := readEvents(t, varRoot, st.ID)
	if !hasEvent(evs, state.EventReplan, "scheduled") {
		t.Fatalf("missing replan after upstream digest change")
	}
	reqCalls := prov.CallsFor("requirements")
	if len(reqCalls) != 2 || !strings.Contains(reqCalls[1].Prompt, "case-sensitive") {
		t.Fatalf("clarification answer not present in upstream requirements rerun")
	}
	if len(st.Clarifications) != 1 {
		t.Fatalf("clarification missing from state")
	}
}

func TestFailedWorkflowResumeUsesRemainingBudget(t *testing.T) {
	repo := setupRepo(t)
	varRoot := t.TempDir()
	plan := standardPlan(2, 2)
	std := standardHandler(plan)
	var releasePrompts []string
	var releaseCalls int32
	prov := &scriptedProvider{fn: func(ctx context.Context, req provider.Request) (provider.Response, error) {
		if req.TaskKey == "release" {
			n := atomic.AddInt32(&releaseCalls, 1)
			releasePrompts = append(releasePrompts, req.Prompt)
			if n == 1 {
				return provider.Response{}, &provider.Error{Kind: provider.ErrPolicy, Message: "provider permission denial during task: Grep /Users/example/var; Glob /Users/example/var"}
			}
		}
		return std(ctx, req)
	}}
	prompter := &fakePrompter{interactive: true}
	eng := newTestEngine(t, repo, varRoot, prov, &fakeVerifier{}, prompter, false)
	st, err := eng.Run(context.Background(), mockRunOptions(varRoot))
	if err == nil || st.Status != state.StatusFailed {
		t.Fatalf("expected failed workflow on release policy error, err=%v status=%s", err, st.Status)
	}
	if rel := st.Task("release"); rel.Status != state.TaskFailed || rel.Attempts != 1 {
		t.Fatalf("release before recovery: status %s attempts %d", rel.Status, rel.Attempts)
	}
	if got := len(prov.CallsFor("impl")); got != 1 {
		t.Fatalf("implementation calls before recovery = %d, want 1", got)
	}
	eng2 := newTestEngine(t, repo, varRoot, prov, &fakeVerifier{}, prompter, false)
	st2, err := eng2.Resume(context.Background(), st.ID)
	if err != nil {
		t.Fatalf("resume failed workflow: %v", err)
	}
	if st2.Status != state.StatusCompleted {
		t.Fatalf("status after recovery = %s, want completed", st2.Status)
	}
	if rel := st2.Task("release"); rel.Attempts != 2 {
		t.Fatalf("release attempts after recovery = %d, want 2 (attempts preserved, not reset)", rel.Attempts)
	}
	if got := len(prov.CallsFor("impl")); got != 1 {
		t.Fatalf("implementation calls after recovery = %d, want 1 (completed tasks not rerun)", got)
	}
	if atomic.LoadInt32(&releaseCalls) != 2 {
		t.Fatalf("release provider calls = %d, want 2", releaseCalls)
	}
	if len(st2.Approvals) < 3 {
		t.Fatalf("expected preserved design/plan plus release approval, got %d", len(st2.Approvals))
	}
	if len(releasePrompts) < 2 || !strings.Contains(releasePrompts[1], "permission denial") || !strings.Contains(releasePrompts[1], "Workspace boundary") {
		t.Fatalf("release retry prompt missing prior failure feedback or workspace boundary")
	}
	evs := readEvents(t, varRoot, st.ID)
	foundResume := false
	for _, e := range evs {
		if e.Type == state.EventWorkflowStarted && e.Outcome == "resumed" && e.Detail["previous_status"] == "failed" && e.Detail["recovery"] == "failed_task_retry" {
			foundResume = true
		}
	}
	if !foundResume {
		t.Fatalf("missing failed-workflow recovery resume event")
	}
}

func TestFailedWorkflowResumeRefusesExhaustedBudget(t *testing.T) {
	repo := setupRepo(t)
	varRoot := t.TempDir()
	plan := standardPlan(2, 2)
	plan[4].MaxAttempts = 1
	std := standardHandler(plan)
	prov := &scriptedProvider{fn: func(ctx context.Context, req provider.Request) (provider.Response, error) {
		if req.TaskKey == "release" {
			return provider.Response{}, &provider.Error{Kind: provider.ErrPolicy, Message: "provider permission denial during task: Grep /Users/example/var; Glob /Users/example/var"}
		}
		return std(ctx, req)
	}}
	eng := newTestEngine(t, repo, varRoot, prov, &fakeVerifier{}, &fakePrompter{interactive: true}, false)
	st, err := eng.Run(context.Background(), mockRunOptions(varRoot))
	if err == nil || st.Status != state.StatusFailed {
		t.Fatalf("expected released failed workflow, err=%v status=%s", err, st.Status)
	}
	callsBefore := len(prov.Calls())
	eng2 := newTestEngine(t, repo, varRoot, prov, &fakeVerifier{}, &fakePrompter{interactive: true}, false)
	if _, err := eng2.Resume(context.Background(), st.ID); err == nil || !strings.Contains(err.Error(), "exhausted its attempt budget") {
		t.Fatalf("expected exhausted-budget resume refusal, got %v", err)
	}
	if got := len(prov.Calls()); got != callsBefore {
		t.Fatalf("provider calls changed on refused resume: %d -> %d", callsBefore, got)
	}
	store := state.NewStore(varRoot, st.ID)
	loaded, err := store.Load()
	if err != nil {
		t.Fatal(err)
	}
	if loaded.Status != state.StatusFailed || loaded.Task("release").Attempts != 1 {
		t.Fatalf("failed workflow state changed by refused resume: status=%s attempts=%d", loaded.Status, loaded.Task("release").Attempts)
	}
}

func TestReleasePromptContainsEvidenceBoundaryAndReportPaths(t *testing.T) {
	repo := setupRepo(t)
	varRoot := t.TempDir()
	plan := standardPlan(2, 2)
	std := standardHandler(plan)
	var releasePrompt string
	var mu sync.Mutex
	prov := &scriptedProvider{fn: func(ctx context.Context, req provider.Request) (provider.Response, error) {
		if req.TaskKey == "release" {
			mu.Lock()
			releasePrompt = req.Prompt
			mu.Unlock()
		}
		return std(ctx, req)
	}}
	fv := &fakeVerifier{}
	fv.allFn = func() (workspace.Result, error) {
		fv.mu.Lock()
		wsDir := ""
		if fv.ws != nil {
			wsDir = fv.ws.Dir
		}
		fv.mu.Unlock()
		return workspace.Result{
			ExitCode: 0,
			Stdout:   "BUILD SUCCESSFUL\nworkspace=" + wsDir + "\n",
			Stderr:   "Picked up JAVA_TOOL_OPTIONS\nruntime-warning-stderr\n",
		}, nil
	}
	eng := newTestEngine(t, repo, varRoot, prov, fv, &fakePrompter{interactive: true}, false)
	st, err := eng.Run(context.Background(), mockRunOptions(varRoot))
	if err != nil {
		t.Fatalf("Run: %v", err)
	}
	if st.Status != state.StatusCompleted {
		t.Fatalf("status = %s", st.Status)
	}
	mu.Lock()
	prompt := releasePrompt
	mu.Unlock()
	for _, want := range []string{
		"Workspace boundary",
		"do not attempt to Read, Grep, Glob",
		"Workspace verification reports",
		"shortener/build/reports/spotbugs/main.xml",
		"BUILD SUCCESSFUL",
		"runtime-warning-stderr",
		"<workspace>",
	} {
		if !strings.Contains(prompt, want) {
			t.Fatalf("release prompt missing %q", want)
		}
	}
	fv.mu.Lock()
	wsDir := fv.ws.Dir
	fv.mu.Unlock()
	if strings.Contains(prompt, wsDir) {
		t.Fatalf("release prompt leaked absolute workspace path %q", wsDir)
	}
}
