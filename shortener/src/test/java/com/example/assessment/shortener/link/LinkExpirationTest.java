package com.example.assessment.shortener.link;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.assessment.shortener.ShortenerApplication;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.support.GenericApplicationContext;

/** Expiration behavior, driven by a clock that only moves when a test moves it. */
class LinkExpirationTest {

  private static final Duration TIMEOUT = Duration.ofSeconds(10);
  private static final Duration TTL = Duration.ofHours(1);
  private static final Instant START = Instant.parse("2026-01-02T03:04:05Z");
  private static final Instant FAR_FUTURE = Instant.parse("2999-01-01T00:00:00Z");
  private static final String URL = "http://example.com/a";
  private static final ObjectMapper JSON = new ObjectMapper();
  private static final HttpClient CLIENT =
      HttpClient.newBuilder()
          .connectTimeout(TIMEOUT)
          .followRedirects(HttpClient.Redirect.NEVER)
          .proxy(HttpClient.Builder.NO_PROXY)
          .build();

  // Not canonical output (note the spaces), so any rewrite on load changes the bytes.
  private static final String LEGACY_STORE =
      """
      {"links": [
        {"code": "missing", "url": "http://example.com/a",
         "createdAt": "2020-01-01T00:00:00Z", "clicks": 2, "lastAccessedAt": null},
        {"code": "explicit", "url": "http://example.com/a",
         "createdAt": "2020-01-01T00:00:00Z", "clicks": 0, "lastAccessedAt": null,
         "expiresAt": null}
      ]}
      """;

  @TempDir Path directory;

  private final TestClock clock = new TestClock();
  private final AtomicBoolean failWrites = new AtomicBoolean();
  private final AtomicInteger writeAttempts = new AtomicInteger();

  @Test
  void unsetTtlDefaultsToThirtyDays() throws IOException, InterruptedException {
    try (App app = start(null)) {
      JsonNode created = app.create("a-link");

      String expected = START.plus(Duration.ofDays(30)).toString();
      assertEquals(expected, created.get("expiresAt").textValue());
      assertEquals(START.toString(), app.stats("a-link").get("createdAt").textValue());
      assertEquals(expected, app.stats("a-link").get("expiresAt").textValue());
      assertTrue(Files.readString(file()).contains("\"expiresAt\":\"" + expected + "\""));
    }
  }

  @ParameterizedTest
  @CsvSource({
    "1m, 60",
    "60s, 60",
    "PT1M, 60",
    "365d, 31536000",
    "P365D, 31536000",
    "PT8760H, 31536000"
  })
  void boundsAreAcceptedByValue(String ttl, long seconds) throws IOException, InterruptedException {
    try (App app = start(ttl)) {
      JsonNode created = app.create("bounded");

      assertEquals(START.plusSeconds(seconds).toString(), created.get("expiresAt").textValue());
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"59s", "0", "-1d", "366d", "31536001s"})
  void outOfRangeTtlFailsStartupNamingTheProperty(String ttl) throws IOException {
    Files.writeString(file(), LEGACY_STORE);
    byte[] before = Files.readAllBytes(file());

    Exception failure = assertThrows(Exception.class, () -> start(ttl).close());

    Throwable cause = failure;
    while (cause.getCause() != null) {
      cause = cause.getCause();
    }
    assertTrue(cause.getMessage().contains("shortener.link-ttl"), cause.toString());
    assertArrayEquals(before, Files.readAllBytes(file()));
    assertEquals(0, writeAttempts.get());
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "   ", "soon", "1 fortnight"})
  void blankOrUnparseableTtlFailsStartup(String ttl) throws IOException {
    Files.writeString(file(), LEGACY_STORE);
    byte[] before = Files.readAllBytes(file());

    assertThrows(Exception.class, () -> start(ttl).close());

    assertArrayEquals(before, Files.readAllBytes(file()));
    assertEquals(0, writeAttempts.get());
  }

  @Test
  void storeChecksTtlBoundsToTheNanosecondBeforeTouchingDisk() {
    Path file = directory.resolve("absent").resolve("links.json");
    Duration tooShort = Duration.ofMinutes(1).minusNanos(1);
    Duration tooLong = Duration.ofDays(365).plusNanos(1);

    assertThrows(IllegalArgumentException.class, () -> store(file, tooShort, () -> "code"));
    assertThrows(IllegalArgumentException.class, () -> store(file, tooLong, () -> "code"));
    assertThrows(IllegalArgumentException.class, () -> store(file, null, () -> "code"));

    assertTrue(Files.notExists(file.getParent()));
  }

  @Test
  void createdAtAndExpiresAtComeFromOneClockRead() {
    Clock ticking =
        new TestClock() {
          @Override
          public Instant instant() {
            Instant now = super.instant();
            set(now.plusSeconds(1));
            return now;
          }
        };
    LinkStore store =
        new LinkStore(file(), ticking, () -> "code", new LinkConfig().fileMover(), TTL);

    Link link = store.create(URL);

    assertEquals(link.createdAt().plus(TTL), link.expiresAt());
  }

  @Test
  void linkIsLiveJustBeforeExpiry() throws IOException, InterruptedException {
    try (App app = start("1h")) {
      app.create("edge");
      Instant expiresAt = START.plus(TTL);
      Instant justBefore = expiresAt.minusNanos(1);
      clock.set(justBefore);

      HttpResponse<String> head = app.send("HEAD", "/edge");
      assertEquals(302, head.statusCode());
      assertEquals(URL, head.headers().firstValue("location").orElseThrow());
      assertEquals(0, app.stats("edge").get("clicks").longValue());

      HttpResponse<String> get = app.send("GET", "/edge");
      assertEquals(302, get.statusCode());
      assertEquals(URL, get.headers().firstValue("location").orElseThrow());
      JsonNode stats = app.stats("edge");
      assertEquals(1, stats.get("clicks").longValue());
      assertEquals(justBefore.toString(), stats.get("lastAccessedAt").textValue());
      assertEquals(expiresAt.toString(), stats.get("expiresAt").textValue());
    }
  }

  /** Offsets are nanoseconds relative to expiresAt. */
  @ParameterizedTest
  @ValueSource(longs = {0, 1, 86_400_000_000_000L})
  void expiredLinkIsGoneAndNothingIsWritten(long offset) throws IOException, InterruptedException {
    try (App app = start("1h")) {
      app.create("edge");
      assertEquals(302, app.send("GET", "/edge").statusCode());
      JsonNode historical = app.stats("edge");
      byte[] before = Files.readAllBytes(file());
      int attempts = writeAttempts.get();
      clock.set(START.plus(TTL).plusNanos(offset));

      assertGone(app.send("GET", "/edge"));
      assertGone(app.send("HEAD", "/edge"));

      assertEquals(historical, app.stats("edge"));
      assertEquals(1, historical.get("clicks").longValue());
      assertEquals(START.toString(), historical.get("lastAccessedAt").textValue());
      assertEquals(START.plus(TTL).toString(), historical.get("expiresAt").textValue());
      assertArrayEquals(before, Files.readAllBytes(file()));
      assertEquals(attempts, writeAttempts.get());
    }
  }

  @Test
  void accessNeverExtendsTheLifetime() throws IOException, InterruptedException {
    try (App app = start("1h")) {
      app.create("fixed");
      String expiresAt = START.plus(TTL).toString();
      for (int minutes = 20; minutes < 60; minutes += 20) {
        clock.set(START.plus(Duration.ofMinutes(minutes)));
        assertEquals(302, app.send("HEAD", "/fixed").statusCode());
        assertEquals(302, app.send("GET", "/fixed").statusCode());
        assertEquals(expiresAt, app.stats("fixed").get("expiresAt").textValue());
      }

      clock.set(START.plus(TTL));

      assertGone(app.send("GET", "/fixed"));
      assertEquals(2, app.stats("fixed").get("clicks").longValue());
    }
  }

  @Test
  void expiredAccessIsGoneEvenWhenTheWriterFails() throws IOException, InterruptedException {
    try (App app = start("1h")) {
      app.create("stuck");
      byte[] before = Files.readAllBytes(file());
      failWrites.set(true);
      assertEquals(500, app.send("GET", "/stuck").statusCode());
      int attempts = writeAttempts.get();
      clock.set(START.plus(TTL));

      assertGone(app.send("GET", "/stuck"));
      assertGone(app.send("HEAD", "/stuck"));

      assertEquals(0, app.stats("stuck").get("clicks").longValue());
      assertEquals(attempts, writeAttempts.get());
      assertArrayEquals(before, Files.readAllBytes(file()));
    }
  }

  @Test
  void unknownCodesStayNotFound() throws IOException, InterruptedException {
    try (App app = start("1h")) {
      app.create("known");
      byte[] before = Files.readAllBytes(file());
      clock.set(FAR_FUTURE);

      assertEquals(404, app.send("GET", "/unknown").statusCode());
      assertEquals(404, app.send("HEAD", "/unknown").statusCode());
      assertEquals(404, app.send("GET", "/api/links/unknown/stats").statusCode());
      assertArrayEquals(before, Files.readAllBytes(file()));
    }
  }

  @Test
  void requestCannotChooseItsOwnExpiry() throws IOException, InterruptedException {
    try (App app = start("1h")) {
      String body =
          "{\"url\":\""
              + URL
              + "\",\"alias\":\"mine\",\"ttl\":\"365d\",\"expiresAt\":\"2999-01-01T00:00:00Z\"}";

      HttpResponse<String> created = app.post(body);

      assertEquals(201, created.statusCode());
      assertEquals(
          START.plus(TTL).toString(), JSON.readTree(created.body()).get("expiresAt").textValue());
    }
  }

  @Test
  void restartWithAnotherTtlKeepsStoredExpiry() throws IOException, InterruptedException {
    String original = START.plus(TTL).toString();
    try (App app = start("1h")) {
      app.create("old-link");
    }
    byte[] before = Files.readAllBytes(file());

    try (App app = start("2d")) {
      assertArrayEquals(before, Files.readAllBytes(file()));
      assertEquals(original, app.stats("old-link").get("expiresAt").textValue());
      assertEquals(
          START.plus(Duration.ofDays(2)).toString(),
          app.create("new-link").get("expiresAt").textValue());

      clock.set(START.plus(TTL));

      assertGone(app.send("GET", "/old-link"));
      assertEquals(302, app.send("GET", "/new-link").statusCode());
    }

    // A longer lifetime does not revive an expired link.
    try (App app = start("365d")) {
      assertGone(app.send("GET", "/old-link"));
      assertGone(app.send("HEAD", "/old-link"));
      assertEquals(original, app.stats("old-link").get("expiresAt").textValue());
    }
  }

  @Test
  void expiredAliasStaysReservedAcrossRestart() throws IOException, InterruptedException {
    try (App app = start("1h")) {
      app.create("Reserved");
      clock.set(START.plus(TTL));
      byte[] before = Files.readAllBytes(file());

      assertEquals(409, app.createStatus("Reserved"));
      assertArrayEquals(before, Files.readAllBytes(file()));
    }

    try (App app = start("1h")) {
      assertEquals(409, app.createStatus("Reserved"));
      assertGone(app.send("GET", "/Reserved"));
      // Aliases remain case-sensitive.
      assertEquals(201, app.createStatus("reserved"));
    }
  }

  @Test
  void expiredGeneratedCodeIsNotReused() {
    Iterator<String> codes = List.of("first", "first", "second").iterator();
    LinkStore store = store(file(), TTL, codes::next);
    Link expired = store.create(URL);
    clock.set(expired.expiresAt());

    Link next = store.create(URL);

    assertEquals("second", next.code());
    assertEquals(expired, store.find("first").orElseThrow());
    assertTrue(store.createWithAlias("first", URL).isEmpty());
  }

  @Test
  void legacyLinksNeverExpireAndAreNotRewrittenOnLoad() throws IOException, InterruptedException {
    Files.writeString(file(), LEGACY_STORE);
    byte[] before = Files.readAllBytes(file());
    clock.set(FAR_FUTURE);

    try (App app = start("1m")) {
      for (String code : List.of("missing", "explicit")) {
        assertEquals(302, app.send("HEAD", "/" + code).statusCode());
        assertTrue(app.stats(code).has("expiresAt"));
        assertTrue(app.stats(code).get("expiresAt").isNull());
        assertEquals(409, app.createStatus(code));
      }
      assertArrayEquals(before, Files.readAllBytes(file()));
      assertEquals(0, writeAttempts.get());

      assertEquals(302, app.send("GET", "/missing").statusCode());
      assertEquals(3, app.stats("missing").get("clicks").longValue());
    }

    try (App app = start("1m")) {
      for (String code : List.of("missing", "explicit")) {
        assertTrue(app.stats(code).get("expiresAt").isNull());
        assertEquals(302, app.send("GET", "/" + code).statusCode());
        assertEquals(409, app.createStatus(code));
      }
      assertEquals(4, app.stats("missing").get("clicks").longValue());
    }
    assertOnlyStoreFile();
  }

  /** Each value is the raw JSON following the other fields of an otherwise valid entry. */
  @ParameterizedTest
  @ValueSource(
      strings = {
        "\"expiresAt\":5",
        "\"expiresAt\":1.5",
        "\"expiresAt\":true",
        "\"expiresAt\":{}",
        "\"expiresAt\":[]",
        "\"expiresAt\":\"\"",
        "\"expiresAt\":\"2026-01-02\"",
        "\"expiresAt\":\"2026-01-02 03:04:05\"",
        "\"expiresAt\":null,\"expiresAt\":null"
      })
  void malformedExpiresAtFailsStartupAndLeavesTheStore(String field) throws IOException {
    String content =
        "{\"links\":[{\"code\":\"abc\",\"url\":\"http://example.com\","
            + "\"createdAt\":\"2026-01-02T03:04:05Z\",\"clicks\":0,\"lastAccessedAt\":null,"
            + field
            + "}]}";
    byte[] before = content.getBytes(StandardCharsets.UTF_8);
    Files.write(file(), before);

    assertThrows(Exception.class, () -> start("1h").close());

    assertArrayEquals(before, Files.readAllBytes(file()));
  }

  static List<LinkStoreFixtures.Fixture> malformedEntryFixtures() {
    return LinkStoreFixtures.startupInvalidEntryFixtures();
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("malformedEntryFixtures")
  void malformedEntryFailsStartupWithoutRewritingStore(LinkStoreFixtures.Fixture fixture)
      throws IOException {
    byte[] before = fixture.json().getBytes(StandardCharsets.UTF_8);
    Files.write(file(), before);

    assertThrows(Exception.class, () -> start("1h").close());

    assertArrayEquals(before, Files.readAllBytes(file()));
    assertEquals(0, writeAttempts.get());
    assertOnlyStoreFile();
  }

  @Test
  void concurrentLiveClicksAreAllCounted() throws InterruptedException, ExecutionException {
    LinkStore store = store(file(), TTL, () -> "busy");
    Link link = store.create(URL);
    clock.set(link.expiresAt().minusNanos(1));
    List<Callable<LinkStore.AccessStatus>> clicks =
        Collections.nCopies(40, () -> store.recordClick("busy").status());

    List<LinkStore.AccessStatus> statuses = LinkStoreTest.runConcurrently(clicks);

    assertEquals(40, Collections.frequency(statuses, LinkStore.AccessStatus.LIVE));
    assertEquals(40, store(file(), TTL, () -> "busy").find("busy").orElseThrow().clicks());
  }

  @Test
  void clicksRacingTheExpiryCountOnlyLiveAccesses()
      throws InterruptedException, ExecutionException {
    LinkStore store = store(file(), TTL, () -> "busy");
    Link link = store.create(URL);
    List<Callable<LinkStore.AccessStatus>> clicks = new ArrayList<>();
    for (int i = 0; i < 40; i++) {
      boolean expires = i == 20;
      clicks.add(() -> {
        if (expires) {
          clock.set(link.expiresAt());
        }
        return store.recordClick("busy").status();
      });
    }

    List<LinkStore.AccessStatus> statuses = LinkStoreTest.runConcurrently(clicks);

    // How many win the race varies; what each outcome records must not.
    int live = Collections.frequency(statuses, LinkStore.AccessStatus.LIVE);
    assertEquals(40 - live, Collections.frequency(statuses, LinkStore.AccessStatus.EXPIRED));
    Link stored = store.find("busy").orElseThrow();
    assertEquals(live, stored.clicks());
    Instant accessed = stored.lastAccessedAt();
    assertTrue(accessed == null || accessed.isBefore(stored.expiresAt()));
  }

  private Path file() {
    return directory.resolve("links.json");
  }

  private void assertOnlyStoreFile() throws IOException {
    try (Stream<Path> files = Files.list(directory)) {
      assertEquals(List.of(file().getFileName()), files.map(path -> path.getFileName()).toList());
    }
  }

  private LinkStore store(Path file, Duration ttl, CodeGenerator codes) {
    return new LinkStore(file, clock, codes, new LinkConfig().fileMover(), ttl);
  }

  /** Starts the application on the test clock; a null TTL leaves the property unset. */
  private App start(String ttl) {
    List<String> arguments = new ArrayList<>();
    arguments.add("--server.port=0");
    arguments.add("--server.address=127.0.0.1");
    arguments.add("--shortener.storage-path=" + file());
    if (ttl != null) {
      arguments.add("--shortener.link-ttl=" + ttl);
    }
    FileMover real = new LinkConfig().fileMover();
    FileMover mover =
        (source, target) -> {
          writeAttempts.incrementAndGet();
          if (failWrites.get()) {
            throw new IOException("forced failure");
          }
          real.move(source, target);
        };
    ConfigurableApplicationContext context =
        new SpringApplicationBuilder(ShortenerApplication.class)
            .initializers(application -> {
              GenericApplicationContext beans = (GenericApplicationContext) application;
              beans.registerBean(
                  "testClock", Clock.class, () -> clock, definition -> definition.setPrimary(true));
              beans.registerBean(
                  "testFileMover",
                  FileMover.class,
                  () -> mover,
                  definition -> definition.setPrimary(true));
            })
            .run(arguments.toArray(String[]::new));
    return new App(context);
  }

  private static void assertGone(HttpResponse<String> response) {
    assertEquals(410, response.statusCode());
    assertTrue(response.headers().firstValue("location").isEmpty());
  }

  private static class TestClock extends Clock {

    private volatile Instant now = START;

    void set(Instant instant) {
      now = instant;
    }

    @Override
    public Instant instant() {
      return now;
    }

    @Override
    public ZoneId getZone() {
      return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(ZoneId zone) {
      throw new UnsupportedOperationException();
    }
  }

  private record App(ConfigurableApplicationContext context) implements AutoCloseable {

    HttpResponse<String> send(String method, String path) throws IOException, InterruptedException {
      HttpRequest request =
          request(path).method(method, HttpRequest.BodyPublishers.noBody()).build();
      return CLIENT.send(request, HttpResponse.BodyHandlers.ofString());
    }

    HttpResponse<String> post(String body) throws IOException, InterruptedException {
      HttpRequest request =
          request("/api/links")
              .header("Content-Type", "application/json")
              .POST(HttpRequest.BodyPublishers.ofString(body))
              .build();
      return CLIENT.send(request, HttpResponse.BodyHandlers.ofString());
    }

    int createStatus(String alias) throws IOException, InterruptedException {
      return post(JSON.writeValueAsString(Map.of("url", URL, "alias", alias))).statusCode();
    }

    JsonNode create(String alias) throws IOException, InterruptedException {
      HttpResponse<String> response =
          post(JSON.writeValueAsString(Map.of("url", URL, "alias", alias)));
      assertEquals(201, response.statusCode());
      return JSON.readTree(response.body());
    }

    JsonNode stats(String code) throws IOException, InterruptedException {
      HttpResponse<String> response = send("GET", "/api/links/" + code + "/stats");
      assertEquals(200, response.statusCode());
      return JSON.readTree(response.body());
    }

    @Override
    public void close() {
      context.close();
    }

    private HttpRequest.Builder request(String path) {
      int port = context.getEnvironment().getRequiredProperty("local.server.port", Integer.class);
      return HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path)).timeout(TIMEOUT);
    }
  }
}
