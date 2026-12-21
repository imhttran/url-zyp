package com.example.assessment.shortener.link;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class LinkStoreTest {

  private static final int THREADS = 8;
  private static final String URL = "http://example.com/a";
  private static final Instant CREATED = Instant.parse("2026-01-02T03:04:05Z");
  private static final Instant CLICKED = Instant.parse("2026-02-03T04:05:06Z");
  // Long enough that a link created at CREATED is still live at CLICKED.
  private static final Duration TTL = Duration.ofDays(365);

  @TempDir Path directory;

  @Test
  void missingFileAndParentDirectoryMeanEmptyStore() {
    Path file = directory.resolve("nested").resolve("deeper").resolve("links.json");

    LinkStore store = open(file, CREATED);

    assertTrue(store.find("missing").isEmpty());
    assertEquals(LinkStore.AccessStatus.UNKNOWN, store.recordClick("missing").status());
    assertTrue(Files.notExists(file));
    Link link = store.create(URL);
    assertEquals(link, open(file, CREATED).find(link.code()).orElseThrow());
  }

  @Test
  void reloadPreservesAllFields() throws IOException {
    Path file = directory.resolve("links.json");
    Link untouched = open(file, CREATED).create(URL);
    Link second = open(file, CREATED).create(URL);

    Link clicked = click(open(file, CLICKED), second.code());

    assertEquals(new Link(second.code(), URL, CREATED, 1, CLICKED, CREATED.plus(TTL)), clicked);
    LinkStore reloaded = open(file, CREATED);
    assertEquals(clicked, reloaded.find(second.code()).orElseThrow());
    assertEquals(untouched, reloaded.find(untouched.code()).orElseThrow());
    assertNull(untouched.lastAccessedAt());
    assertOnlyFile(file);
  }

  static Stream<String> corruptStores() {
    String code = "\"code\":\"abc\"";
    String url = "\"url\":\"http://example.com\"";
    String created = "\"createdAt\":\"2026-01-02T03:04:05Z\"";
    String clicks = "\"clicks\":0";
    String accessed = "\"lastAccessedAt\":null";
    String valid = entry(code, url, created, clicks, accessed);
    return Stream.of(
        "",
        "{\"links\":[",
        "not json",
        "null",
        "[]",
        "{}",
        "{\"links\":null}",
        "{\"links\":{}}",
        "{\"links\":[null]}",
        "{\"links\":[],\"extra\":1}",
        "{\"links\":[],\"links\":[]}",
        "{\"links\":[]} trailing",
        store(entry(url, created, clicks, accessed)),
        store(entry(code, created, clicks, accessed)),
        store(entry(code, url, clicks, accessed)),
        store(entry(code, url, created, accessed)),
        store(entry(code, url, created, clicks)),
        store(entry("\"code\":null", url, created, clicks, accessed)),
        store(entry("\"code\":\"a/b\"", url, created, clicks, accessed)),
        store(entry(code, "\"url\":\"ftp://example.com\"", created, clicks, accessed)),
        store(entry(code, "\"url\":5", created, clicks, accessed)),
        store(entry(code, url, "\"createdAt\":null", clicks, accessed)),
        store(entry(code, url, "\"createdAt\":\"yesterday\"", clicks, accessed)),
        store(entry(code, url, created, "\"clicks\":-1", accessed)),
        store(entry(code, url, created, "\"clicks\":null", accessed)),
        store(entry(code, url, created, "\"clicks\":1.5", accessed)),
        store(entry(code, url, created, "\"clicks\":\"1\"", accessed)),
        store(entry(code, url, created, clicks, accessed, "\"expiresAt\":5")),
        store(entry(code, url, created, clicks, accessed, "\"expiresAt\":\"5\"")),
        store(entry(code, url, created, clicks, accessed, "\"expiresAt\":\"tomorrow\"")),
        store(valid + "," + valid));
  }

  @Test
  void linkExpiresExactlyAtItsExpiryWithoutWriting() throws IOException {
    Path file = directory.resolve("links.json");
    Link link = open(file, CREATED).create(URL);
    byte[] before = Files.readAllBytes(file);
    LinkStore expired = open(file, link.expiresAt());

    assertEquals(LinkStore.AccessStatus.EXPIRED, expired.inspect(link.code()).status());
    assertEquals(LinkStore.AccessStatus.EXPIRED, expired.recordClick(link.code()).status());

    assertArrayEquals(before, Files.readAllBytes(file));
    assertEquals(link, expired.find(link.code()).orElseThrow());
    assertEquals(1, click(open(file, link.expiresAt().minusNanos(1)), link.code()).clicks());
  }

  @ParameterizedTest
  @MethodSource("corruptStores")
  void corruptStoreFailsToLoadAndIsNotOverwritten(String content) throws IOException {
    Path file = directory.resolve("links.json");
    byte[] bytes = content.getBytes(StandardCharsets.UTF_8);
    Files.write(file, bytes);

    assertThrows(RuntimeException.class, () -> open(file, CREATED));

    assertArrayEquals(bytes, Files.readAllBytes(file));
    assertOnlyFile(file);
  }

  @Test
  void directoryAtStorePathFailsToLoad() throws IOException {
    Path file = directory.resolve("links.json");
    Files.createDirectory(file);

    assertThrows(UncheckedIOException.class, () -> open(file, CREATED));

    assertTrue(Files.isDirectory(file));
  }

  @Test
  void failedWriteChangesNothingAndLaterWritesSucceed() throws IOException {
    Path file = directory.resolve("links.json");
    AtomicBoolean fail = new AtomicBoolean();
    FileMover real = new LinkConfig().fileMover();
    FileMover mover =
        (source, target) -> {
          if (fail.get()) {
            throw new IOException("forced");
          }
          real.move(source, target);
        };
    AtomicInteger next = new AtomicInteger();
    CodeGenerator codes = () -> "code" + next.incrementAndGet();
    LinkStore store = new LinkStore(file, Clock.fixed(CREATED, ZoneOffset.UTC), codes, mover, TTL);
    Link link = store.create(URL);
    byte[] before = Files.readAllBytes(file);

    fail.set(true);
    assertThrows(UncheckedIOException.class, () -> store.create(URL));
    assertThrows(UncheckedIOException.class, () -> store.recordClick(link.code()));

    assertTrue(store.find("code2").isEmpty());
    assertEquals(link, store.find(link.code()).orElseThrow());
    assertArrayEquals(before, Files.readAllBytes(file));
    assertOnlyFile(file);

    fail.set(false);
    assertEquals(1, click(store, link.code()).clicks());
    Link later = store.create(URL);
    assertEquals(later, open(file, CREATED).find(later.code()).orElseThrow());
  }

  @Test
  void collisionIsRetriedWithoutOverwriting() {
    Path file = directory.resolve("links.json");
    Iterator<String> codes = List.of("same", "same", "other").iterator();
    LinkStore store = open(file, codes::next);

    Link first = store.create("http://example.com/first");
    Link second = store.create("http://example.com/second");

    assertEquals("same", first.code());
    assertEquals("other", second.code());
    assertEquals(first, store.find("same").orElseThrow());
  }

  @Test
  void exhaustedRetriesFailWithoutOverwriting() throws IOException {
    Path file = directory.resolve("links.json");
    AtomicInteger calls = new AtomicInteger();
    LinkStore store =
        open(
            file,
            () -> {
              calls.incrementAndGet();
              return "same";
            });
    Link first = store.create(URL);
    byte[] before = Files.readAllBytes(file);

    assertThrows(IllegalStateException.class, () -> store.create("http://example.com/b"));

    assertEquals(11, calls.get());
    assertEquals(first, store.find("same").orElseThrow());
    assertArrayEquals(before, Files.readAllBytes(file));
  }

  @Test
  void concurrentCreatesAndClicksLoseNothing() throws InterruptedException, ExecutionException {
    Path file = directory.resolve("links.json");
    AtomicInteger next = new AtomicInteger();
    // Every code is offered twice, so creates also collide while running concurrently.
    LinkStore store = open(file, () -> "code" + next.getAndIncrement() / 2);
    Link clicked = store.create(URL);
    List<Callable<Link>> tasks = new ArrayList<>();
    for (int i = 0; i < 50; i++) {
      tasks.add(() -> store.create(URL));
      tasks.add(() -> click(store, clicked.code()));
    }

    List<Link> results = runConcurrently(tasks);

    Set<String> codes = new HashSet<>();
    for (Link result : results) {
      codes.add(result.code());
    }
    assertEquals(51, codes.size());
    LinkStore reloaded = open(file, CREATED);
    for (String code : codes) {
      assertEquals(store.find(code), reloaded.find(code));
    }
    assertEquals(50, reloaded.find(clicked.code()).orElseThrow().clicks());
  }

  @Test
  void aliasIsStoredAsCodeAndTakenNamesAreRefused() throws IOException {
    Path file = directory.resolve("links.json");
    LinkStore store = open(file, () -> "generated");
    Link generated = store.create(URL);

    Link alias = store.createWithAlias("my-alias", URL).orElseThrow();
    byte[] before = Files.readAllBytes(file);

    assertEquals(new Link("my-alias", URL, CREATED, 0, null, CREATED.plus(TTL)), alias);
    assertTrue(store.createWithAlias("my-alias", "http://example.com/b").isEmpty());
    assertTrue(store.createWithAlias("generated", "http://example.com/b").isEmpty());
    assertArrayEquals(before, Files.readAllBytes(file));
    LinkStore reloaded = open(file, CREATED);
    assertEquals(alias, reloaded.find("my-alias").orElseThrow());
    assertEquals(generated, reloaded.find("generated").orElseThrow());
    assertTrue(reloaded.createWithAlias("my-alias", URL).isEmpty());
  }

  @Test
  void generatedCodeCollidingWithAliasIsRetried() {
    Path file = directory.resolve("links.json");
    Iterator<String> codes = List.of("taken", "other").iterator();
    LinkStore store = open(file, codes::next);
    Link alias = store.createWithAlias("taken", "http://example.com/alias").orElseThrow();

    Link generated = store.create("http://example.com/generated");

    assertEquals("other", generated.code());
    assertEquals(alias, store.find("taken").orElseThrow());
    assertEquals(alias, open(file, CREATED).find("taken").orElseThrow());
  }

  @Test
  void exhaustedRetriesAgainstAliasFailWithoutOverwriting() throws IOException {
    Path file = directory.resolve("links.json");
    AtomicInteger calls = new AtomicInteger();
    LinkStore store =
        open(
            file,
            () -> {
              calls.incrementAndGet();
              return "taken";
            });
    Link alias = store.createWithAlias("taken", URL).orElseThrow();
    byte[] before = Files.readAllBytes(file);

    assertThrows(IllegalStateException.class, () -> store.create("http://example.com/b"));

    assertEquals(10, calls.get());
    assertEquals(alias, store.find("taken").orElseThrow());
    assertArrayEquals(before, Files.readAllBytes(file));
  }

  @Test
  void failedAliasWriteLeavesAliasFree() throws IOException {
    Path file = directory.resolve("links.json");
    AtomicBoolean fail = new AtomicBoolean(true);
    FileMover real = new LinkConfig().fileMover();
    FileMover mover =
        (source, target) -> {
          if (fail.get()) {
            throw new IOException("forced");
          }
          real.move(source, target);
        };
    Clock clock = Clock.fixed(CREATED, ZoneOffset.UTC);
    LinkStore store = new LinkStore(file, clock, new LinkConfig().codeGenerator(), mover, TTL);

    assertThrows(UncheckedIOException.class, () -> store.createWithAlias("my-alias", URL));

    assertTrue(store.find("my-alias").isEmpty());
    assertTrue(Files.notExists(file));
    fail.set(false);
    Link alias = store.createWithAlias("my-alias", URL).orElseThrow();
    assertEquals(alias, open(file, CREATED).find("my-alias").orElseThrow());
    assertOnlyFile(file);
  }

  @Test
  void storeWrittenBeforeAliasesStillLoads() throws IOException {
    Path file = directory.resolve("links.json");
    Files.writeString(
        file,
        store(
            entry(
                "\"code\":\"Ab3dE9x\"",
                "\"url\":\"http://example.com/a\"",
                "\"createdAt\":\"2026-01-02T03:04:05Z\"",
                "\"clicks\":2",
                "\"lastAccessedAt\":\"2026-02-03T04:05:06Z\"")));

    LinkStore store = open(file, CLICKED);

    assertEquals(
        new Link("Ab3dE9x", URL, CREATED, 2, CLICKED, null), store.find("Ab3dE9x").orElseThrow());
    assertTrue(store.createWithAlias("Ab3dE9x", URL).isEmpty());
    assertEquals(3, click(store, "Ab3dE9x").clicks());
  }

  @Test
  void concurrentAliasAndGeneratedCreatesOverwriteNothing()
      throws InterruptedException, ExecutionException {
    Path file = directory.resolve("links.json");
    AtomicInteger next = new AtomicInteger();
    // Every other code is an alias name, so the two kinds of create contend for the same keys.
    // A collision is always followed by a fresh code, so retries cannot run out.
    LinkStore store =
        open(
            file,
            () -> {
              int n = next.getAndIncrement();
              return n % 2 == 0 ? "alias" + n / 2 : "fresh" + n;
            });
    // The first generated code is already taken, which guarantees at least one collision.
    Link seeded = store.createWithAlias("alias0", URL).orElseThrow();
    List<Callable<Optional<Link>>> tasks = new ArrayList<>();
    for (int i = 1; i <= 50; i++) {
      String alias = "alias" + i;
      String aliasUrl = URL + "/alias/" + i;
      String generatedUrl = URL + "/generated/" + i;
      tasks.add(() -> store.createWithAlias(alias, aliasUrl));
      tasks.add(() -> Optional.of(store.create(generatedUrl)));
    }

    List<Optional<Link>> results = runConcurrently(tasks);

    List<Link> created = new ArrayList<>(results.stream().flatMap(Optional::stream).toList());
    created.add(seeded);
    Set<String> codes = new HashSet<>();
    LinkStore reloaded = open(file, CREATED);
    for (Link link : created) {
      codes.add(link.code());
      assertEquals(link, store.find(link.code()).orElseThrow());
      assertEquals(link, reloaded.find(link.code()).orElseThrow());
    }
    assertEquals(created.size(), codes.size());
    // Generated creates are at the odd indexes and must all have succeeded.
    for (int i = 1; i < results.size(); i += 2) {
      assertTrue(results.get(i).isPresent());
    }
  }

  /** Runs the tasks on a pool whose workers start together, with bounded waits. */
  static <T> List<T> runConcurrently(List<Callable<T>> tasks)
      throws InterruptedException, ExecutionException {
    CountDownLatch start = new CountDownLatch(THREADS);
    List<Callable<T>> gated = new ArrayList<>();
    for (Callable<T> task : tasks) {
      gated.add(() -> {
        start.countDown();
        if (!start.await(10, TimeUnit.SECONDS)) {
          throw new IllegalStateException("workers did not start");
        }
        return task.call();
      });
    }
    ExecutorService pool = Executors.newFixedThreadPool(THREADS);
    try {
      List<T> results = new ArrayList<>();
      for (Future<T> future : pool.invokeAll(gated, 60, TimeUnit.SECONDS)) {
        results.add(future.get());
      }
      return results;
    } finally {
      pool.shutdownNow();
    }
  }

  private static LinkStore open(Path file, Instant now) {
    LinkConfig config = new LinkConfig();
    Clock clock = Clock.fixed(now, ZoneOffset.UTC);
    return new LinkStore(file, clock, config.codeGenerator(), config.fileMover(), TTL);
  }

  private static LinkStore open(Path file, CodeGenerator codes) {
    Clock clock = Clock.fixed(CREATED, ZoneOffset.UTC);
    return new LinkStore(file, clock, codes, new LinkConfig().fileMover(), TTL);
  }

  /** Follows a code that is expected to be live. */
  private static Link click(LinkStore store, String code) {
    LinkStore.Access access = store.recordClick(code);
    assertEquals(LinkStore.AccessStatus.LIVE, access.status());
    return access.link();
  }

  private static String entry(String... fields) {
    return "{" + String.join(",", fields) + "}";
  }

  private static String store(String entries) {
    return "{\"links\":[" + entries + "]}";
  }

  private void assertOnlyFile(Path file) throws IOException {
    try (Stream<Path> files = Files.list(directory)) {
      assertEquals(List.of(file), files.toList());
    }
  }
}
