package com.example.assessment.shortener.link;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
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
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = "server.address=127.0.0.1")
class LinkApiTest {

  private static final Duration TIMEOUT = Duration.ofSeconds(10);
  private static final String PREFIX = "http://example.com/";
  private static final ObjectMapper JSON = new ObjectMapper();
  private static final AtomicBoolean FAIL_WRITES = new AtomicBoolean();
  private static final HttpClient CLIENT =
      HttpClient.newBuilder()
          .connectTimeout(TIMEOUT)
          .followRedirects(HttpClient.Redirect.NEVER)
          .proxy(HttpClient.Builder.NO_PROXY)
          .build();

  @TempDir static Path directory;

  @LocalServerPort private int port;

  @DynamicPropertySource
  static void storage(DynamicPropertyRegistry registry) {
    registry.add("shortener.storage-path", () -> storeFile().toString());
  }

  @TestConfiguration
  static class SwitchableWrites {

    @Bean
    @Primary
    FileMover switchableFileMover() {
      FileMover real = new LinkConfig().fileMover();
      return (source, target) -> {
        if (FAIL_WRITES.get()) {
          throw new IOException("forced failure for " + target);
        }
        real.move(source, target);
      };
    }
  }

  @AfterEach
  void restoreWrites() {
    FAIL_WRITES.set(false);
  }

  @Test
  void createRedirectAndStats() throws IOException, InterruptedException {
    String url = PREFIX + "page?q=1#top";
    Instant before = Instant.now();

    HttpResponse<String> created = create(port, url);

    assertEquals(201, created.statusCode());
    JsonNode body = JSON.readTree(created.body());
    String code = body.get("code").textValue();
    assertTrue(code.matches("[A-Za-z0-9]{7}"), code);
    assertEquals(url, body.get("url").textValue());
    assertEquals(base(port) + "/" + code, body.get("shortUrl").textValue());

    JsonNode fresh = stats(port, code);
    assertEquals(code, fresh.get("code").textValue());
    assertEquals(url, fresh.get("url").textValue());
    assertEquals(0, fresh.get("clicks").longValue());
    assertTrue(fresh.has("lastAccessedAt"));
    assertTrue(fresh.get("lastAccessedAt").isNull());
    String createdAt = fresh.get("createdAt").textValue();
    assertTrue(createdAt.endsWith("Z"), createdAt);
    assertFalse(Instant.parse(createdAt).isBefore(before.minusSeconds(1)));
    // Reading stats is not an access.
    assertEquals(0, stats(port, code).get("clicks").longValue());

    HttpResponse<String> redirect = send(port, "GET", "/" + code);

    assertEquals(302, redirect.statusCode());
    assertEquals(url, redirect.headers().firstValue("location").orElseThrow());
    JsonNode clicked = stats(port, code);
    assertEquals(1, clicked.get("clicks").longValue());
    Instant accessed = Instant.parse(clicked.get("lastAccessedAt").textValue());
    assertFalse(accessed.isBefore(Instant.parse(createdAt)));
    // The click is on disk by the time the response arrives.
    assertTrue(Files.readString(storeFile()).contains("\"clicks\":1"));
  }

  @Test
  void headRedirectsWithoutCountingClick() throws IOException, InterruptedException {
    String code = createCode(port, PREFIX);

    HttpResponse<String> head = send(port, "HEAD", "/" + code);

    assertEquals(302, head.statusCode());
    assertEquals(PREFIX, head.headers().firstValue("location").orElseThrow());
    JsonNode stats = stats(port, code);
    assertEquals(0, stats.get("clicks").longValue());
    assertTrue(stats.get("lastAccessedAt").isNull());
  }

  @Test
  void unknownCodesAreNotFoundAndChangeNothing() throws IOException, InterruptedException {
    createCode(port, PREFIX);
    byte[] before = Files.readAllBytes(storeFile());

    assertEquals(404, send(port, "GET", "/unknown").statusCode());
    assertEquals(404, send(port, "HEAD", "/unknown").statusCode());
    assertEquals(404, send(port, "GET", "/api/links/unknown/stats").statusCode());

    assertArrayEquals(before, Files.readAllBytes(storeFile()));
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "",
        "{",
        "not json",
        "null",
        "[]",
        "\"http://example.com\"",
        "{}",
        "{\"url\":null}",
        "{\"url\":1}",
        "{\"url\":\"\"}",
        "{\"url\":\"   \"}",
        "{\"url\":\"/relative\"}",
        "{\"url\":\"example.com\"}",
        "{\"url\":\"ftp://example.com\"}",
        "{\"url\":\"mailto:someone@example.com\"}",
        "{\"url\":\"http:///path\"}",
        "{\"url\":\"http://exa mple.com\"}",
        "{\"url\":\"http://under_score.example\"}",
        "{\"url\":\"http://example.com\"}garbage",
        "{\"url\":\"http://example.com\"}{}"
      })
  void invalidRequestsAreRejectedAndStoreNothing(String body)
      throws IOException, InterruptedException {
    createCode(port, PREFIX);
    byte[] before = Files.readAllBytes(storeFile());

    assertEquals(400, post(port, body).statusCode());

    assertArrayEquals(before, Files.readAllBytes(storeFile()));
  }

  @Test
  void urlLengthLimitIs2048() throws IOException, InterruptedException {
    String longest = PREFIX + "a".repeat(2048 - PREFIX.length());

    assertEquals(201, create(port, longest).statusCode());
    assertEquals(400, create(port, longest + "a").statusCode());
  }

  @ParameterizedTest
  @ValueSource(strings = {"HTTP://example.com/x", "HtTpS://example.com/x"})
  void schemeCheckIgnoresCase(String url) throws IOException, InterruptedException {
    assertEquals(201, create(port, url).statusCode());
  }

  @Test
  void longNonAsciiUrlRedirectsEncoded() throws IOException, InterruptedException {
    String url = PREFIX + "\u4e2d".repeat(2048 - PREFIX.length());
    String code = createCode(port, url);

    HttpResponse<String> redirect = send(port, "GET", "/" + code);

    assertEquals(302, redirect.statusCode());
    String location = redirect.headers().firstValue("location").orElseThrow();
    assertEquals(URI.create(url).toASCIIString(), location);
    assertTrue(location.length() > 8192);
    assertEquals(url, stats(port, code).get("url").textValue());
  }

  @Test
  void concurrentCreatesAndRedirectsLoseNothing()
      throws IOException, InterruptedException, ExecutionException {
    String clicked = createCode(port, PREFIX);
    int serverPort = port;
    List<Callable<String>> creates = new ArrayList<>();
    List<Callable<Integer>> redirects = new ArrayList<>();
    for (int i = 0; i < 40; i++) {
      creates.add(() -> createCode(serverPort, PREFIX));
      redirects.add(() -> send(serverPort, "GET", "/" + clicked).statusCode());
    }

    Set<String> codes = new HashSet<>(LinkStoreTest.runConcurrently(creates));
    List<Integer> statuses = LinkStoreTest.runConcurrently(redirects);

    assertEquals(40, codes.size());
    assertEquals(List.of(302), statuses.stream().distinct().toList());
    assertEquals(40, stats(port, clicked).get("clicks").longValue());
    for (String code : codes) {
      assertEquals(PREFIX, stats(port, code).get("url").textValue());
    }
  }

  @Test
  void failedWritesReturn500AndKeepPreviousState() throws IOException, InterruptedException {
    String code = createCode(port, PREFIX);
    byte[] before = Files.readAllBytes(storeFile());
    FAIL_WRITES.set(true);

    HttpResponse<String> create = create(port, PREFIX);
    HttpResponse<String> redirect = send(port, "GET", "/" + code);

    assertSafeServerError(create);
    assertSafeServerError(redirect);
    assertTrue(redirect.headers().firstValue("location").isEmpty());
    assertEquals(0, stats(port, code).get("clicks").longValue());
    assertArrayEquals(before, Files.readAllBytes(storeFile()));

    FAIL_WRITES.set(false);
    assertEquals(302, send(port, "GET", "/" + code).statusCode());
    assertEquals(1, stats(port, code).get("clicks").longValue());
    assertEquals(201, create(port, PREFIX).statusCode());
  }

  @Test
  void stateSurvivesApplicationRestart(@TempDir Path restartDirectory)
      throws IOException, InterruptedException {
    Path file = restartDirectory.resolve("links.json");
    String code;
    JsonNode before;
    try (ConfigurableApplicationContext first = start(file)) {
      int firstPort = portOf(first);
      code = createCode(firstPort, PREFIX);
      assertEquals(302, send(firstPort, "GET", "/" + code).statusCode());
      before = stats(firstPort, code);
    }

    try (ConfigurableApplicationContext second = start(file)) {
      assertEquals(before, stats(portOf(second), code));
    }
  }

  @Test
  void corruptStoreFailsStartupAndIsNotOverwritten(@TempDir Path corruptDirectory)
      throws IOException {
    Path file = corruptDirectory.resolve("links.json");
    byte[] content = "{\"links\":[".getBytes(StandardCharsets.UTF_8);
    Files.write(file, content);

    assertThrows(RuntimeException.class, () -> start(file).close());

    assertArrayEquals(content, Files.readAllBytes(file));
  }

  @Test
  void decomposedCharactersRedirectWithoutNormalization() throws IOException, InterruptedException {
    // "e" plus a combining acute accent; NFC would collapse the pair into U+00E9.
    String url = PREFIX + "cafe\u0301?q=%20%c3%a9";
    String expected = PREFIX + "cafe%CC%81?q=%20%c3%a9";
    String code = createCode(port, url);

    HttpResponse<String> head = send(port, "HEAD", "/" + code);
    HttpResponse<String> redirect = send(port, "GET", "/" + code);

    assertEquals(302, head.statusCode());
    assertEquals(expected, head.headers().firstValue("location").orElseThrow());
    assertEquals(302, redirect.statusCode());
    assertEquals(expected, redirect.headers().firstValue("location").orElseThrow());
    assertEquals(url, stats(port, code).get("url").textValue());
  }

  @Test
  void headerExpandingUrlRedirectsWithinLimitAndCountsOneClick()
      throws IOException, InterruptedException {
    // U+0958 is a composition exclusion: NFC turns it into two code points.
    int count = 2048 - PREFIX.length();
    String url = PREFIX + "\u0958".repeat(count);
    String expected = PREFIX + "%E0%A5%98".repeat(count);
    assertTrue(expected.length() < 32 * 1024);
    String code = createCode(port, url);

    HttpResponse<String> head = send(port, "HEAD", "/" + code);
    HttpResponse<String> redirect = send(port, "GET", "/" + code);

    assertEquals(302, head.statusCode());
    assertEquals(expected, head.headers().firstValue("location").orElseThrow());
    assertEquals(302, redirect.statusCode());
    assertEquals(expected, redirect.headers().firstValue("location").orElseThrow());
    JsonNode stats = stats(port, code);
    assertEquals(1, stats.get("clicks").longValue());
    assertEquals(url, stats.get("url").textValue());
  }

  @Test
  void unpairedSurrogateUrlIsRejectedAndStoresNothing() throws IOException, InterruptedException {
    createCode(port, PREFIX);
    byte[] before = Files.readAllBytes(storeFile());

    assertEquals(400, post(port, "{\"url\":\"http://example.com/\\ud800\"}").statusCode());

    assertArrayEquals(before, Files.readAllBytes(storeFile()));
  }

  @ParameterizedTest
  @ValueSource(strings = {"abc", "abcdefghijklmnopqrstuvwxyz012345", "A-z_9", "api", "Error"})
  void validAliasBehavesLikeAGeneratedCode(String alias) throws IOException, InterruptedException {
    String url = PREFIX + "alias/" + alias;

    HttpResponse<String> created = createAlias(port, alias, url);

    assertEquals(201, created.statusCode());
    // The default lifetime is 30 days.
    String expiresAt =
        Instant.parse(stats(port, alias).get("createdAt").textValue())
            .plus(Duration.ofDays(30))
            .toString();
    JsonNode expected =
        JSON.valueToTree(
            Map.of(
                "code",
                alias,
                "shortUrl",
                base(port) + "/" + alias,
                "url",
                url,
                "expiresAt",
                expiresAt));
    assertEquals(expected, JSON.readTree(created.body()));
    HttpResponse<String> head = send(port, "HEAD", "/" + alias);
    assertEquals(302, head.statusCode());
    assertEquals(url, head.headers().firstValue("location").orElseThrow());
    assertEquals(0, stats(port, alias).get("clicks").longValue());
    HttpResponse<String> redirect = send(port, "GET", "/" + alias);
    assertEquals(302, redirect.statusCode());
    assertEquals(url, redirect.headers().firstValue("location").orElseThrow());
    JsonNode stats = stats(port, alias);
    assertEquals(alias, stats.get("code").textValue());
    assertEquals(url, stats.get("url").textValue());
    assertEquals(1, stats.get("clicks").longValue());
  }

  @Test
  void aliasesAreCaseSensitive() throws IOException, InterruptedException {
    assertEquals(201, createAlias(port, "MixedCase", PREFIX + "upper").statusCode());
    assertEquals(404, send(port, "GET", "/mixedcase").statusCode());
    assertEquals(201, createAlias(port, "mixedcase", PREFIX + "lower").statusCode());

    assertEquals(PREFIX + "upper", stats(port, "MixedCase").get("url").textValue());
    assertEquals(PREFIX + "lower", stats(port, "mixedcase").get("url").textValue());
  }

  /** Each value is the raw JSON of the alias field. */
  @ParameterizedTest
  @ValueSource(
      strings = {
        "\"\"",
        "\"ab\"",
        "\"abcdefghijklmnopqrstuvwxyz0123456\"",
        "\"   \"",
        "\"has space\"",
        "\"has/slash\"",
        "\"has.dot\"",
        "\"has%41\"",
        "\"caf\\u00e9\"",
        "\"newline\\n\"",
        "\"error\"",
        "123",
        "true",
        "{}",
        "[\"abc\"]"
      })
  void invalidAliasesAreRejectedAndStoreNothing(String alias)
      throws IOException, InterruptedException {
    createCode(port, PREFIX);
    byte[] before = Files.readAllBytes(storeFile());
    String body = "{\"url\":\"" + PREFIX + "\",\"alias\":" + alias + "}";

    assertEquals(400, post(port, body).statusCode());

    assertArrayEquals(before, Files.readAllBytes(storeFile()));
  }

  @Test
  void invalidUrlWithAnyAliasIsBadRequestAndStoresNothing()
      throws IOException, InterruptedException {
    String taken = createCode(port, PREFIX);
    byte[] before = Files.readAllBytes(storeFile());

    assertEquals(400, createAlias(port, "unused-alias", "ftp://example.com").statusCode());
    // Validation comes before the conflict check.
    assertEquals(400, createAlias(port, taken, "ftp://example.com").statusCode());

    assertArrayEquals(before, Files.readAllBytes(storeFile()));
    assertEquals(404, send(port, "GET", "/unused-alias").statusCode());
  }

  @Test
  void takenAliasOrCodeIsConflictAndChangesNothing() throws IOException, InterruptedException {
    String code = createCode(port, PREFIX + "generated");
    assertEquals(201, createAlias(port, "taken-alias", PREFIX + "first").statusCode());
    assertEquals(302, send(port, "GET", "/taken-alias").statusCode());
    byte[] before = Files.readAllBytes(storeFile());

    assertEquals(409, createAlias(port, "taken-alias", PREFIX + "first").statusCode());
    assertEquals(409, createAlias(port, "taken-alias", PREFIX + "second").statusCode());
    assertEquals(409, createAlias(port, code, PREFIX + "second").statusCode());

    assertArrayEquals(before, Files.readAllBytes(storeFile()));
    assertEquals(PREFIX + "first", stats(port, "taken-alias").get("url").textValue());
    assertEquals(1, stats(port, "taken-alias").get("clicks").longValue());
    assertEquals(PREFIX + "generated", stats(port, code).get("url").textValue());
  }

  @Test
  void nullAliasAndUnknownFieldsKeepGeneratedCodeBehavior()
      throws IOException, InterruptedException {
    String body = "{\"url\":\"" + PREFIX + "\",\"alias\":null,\"other\":\"ignored\"}";

    HttpResponse<String> first = post(port, body);
    HttpResponse<String> second = post(port, body);

    assertEquals(201, first.statusCode());
    assertEquals(201, second.statusCode());
    String firstCode = JSON.readTree(first.body()).get("code").textValue();
    String secondCode = JSON.readTree(second.body()).get("code").textValue();
    assertTrue(firstCode.matches("[A-Za-z0-9]{7}"), firstCode);
    assertTrue(secondCode.matches("[A-Za-z0-9]{7}"), secondCode);
    assertNotEquals(firstCode, secondCode);
  }

  @Test
  void concurrentCreatesOfOneAliasHaveOneWinner()
      throws IOException, InterruptedException, ExecutionException {
    int serverPort = port;
    List<Callable<Integer>> creates = new ArrayList<>();
    for (int i = 0; i < 40; i++) {
      String url = PREFIX + "contended/" + i;
      creates.add(() -> createAlias(serverPort, "contended", url).statusCode());
    }

    List<Integer> statuses = LinkStoreTest.runConcurrently(creates);

    assertEquals(1, Collections.frequency(statuses, 201), statuses.toString());
    assertEquals(39, Collections.frequency(statuses, 409), statuses.toString());
    // Results are in task order, so the winner's index identifies its URL.
    assertEquals(
        PREFIX + "contended/" + statuses.indexOf(201),
        stats(port, "contended").get("url").textValue());
  }

  @Test
  void concurrentAliasAndGeneratedCreatesLoseNothing()
      throws IOException, InterruptedException, ExecutionException {
    int serverPort = port;
    List<String> urls = new ArrayList<>();
    List<Callable<String>> creates = new ArrayList<>();
    for (int i = 0; i < 20; i++) {
      String alias = "mixed-" + i;
      String aliasUrl = PREFIX + "mixed/alias/" + i;
      String generatedUrl = PREFIX + "mixed/generated/" + i;
      urls.add(aliasUrl);
      creates.add(() -> createAliasCode(serverPort, alias, aliasUrl));
      urls.add(generatedUrl);
      creates.add(() -> createCode(serverPort, generatedUrl));
    }

    List<String> codes = LinkStoreTest.runConcurrently(creates);

    assertEquals(40, new HashSet<>(codes).size());
    for (int i = 0; i < codes.size(); i++) {
      assertEquals(urls.get(i), stats(port, codes.get(i)).get("url").textValue());
    }
  }

  @Test
  void failedAliasWriteReturns500AndLeavesAliasFree() throws IOException, InterruptedException {
    createCode(port, PREFIX);
    byte[] before = Files.readAllBytes(storeFile());
    FAIL_WRITES.set(true);

    assertSafeServerError(createAlias(port, "retry-alias", PREFIX));

    assertEquals(404, send(port, "GET", "/api/links/retry-alias/stats").statusCode());
    assertArrayEquals(before, Files.readAllBytes(storeFile()));
    FAIL_WRITES.set(false);
    assertEquals(201, createAlias(port, "retry-alias", PREFIX).statusCode());
  }

  @Test
  void aliasSurvivesApplicationRestart(@TempDir Path restartDirectory)
      throws IOException, InterruptedException {
    Path file = restartDirectory.resolve("links.json");
    JsonNode before;
    try (ConfigurableApplicationContext first = start(file)) {
      int firstPort = portOf(first);
      assertEquals(201, createAlias(firstPort, "durable", PREFIX).statusCode());
      assertEquals(302, send(firstPort, "GET", "/durable").statusCode());
      before = stats(firstPort, "durable");
    }

    try (ConfigurableApplicationContext second = start(file)) {
      int secondPort = portOf(second);
      assertEquals(before, stats(secondPort, "durable"));
      assertEquals(409, createAlias(secondPort, "durable", PREFIX).statusCode());
      assertEquals(302, send(secondPort, "GET", "/durable").statusCode());
      assertEquals(2, stats(secondPort, "durable").get("clicks").longValue());
    }
  }

  private static Path storeFile() {
    return directory.resolve("links.json");
  }

  private static ConfigurableApplicationContext start(Path file) {
    return new SpringApplicationBuilder(ShortenerApplication.class)
        .run("--server.port=0", "--server.address=127.0.0.1", "--shortener.storage-path=" + file);
  }

  private static int portOf(ConfigurableApplicationContext context) {
    return context.getEnvironment().getRequiredProperty("local.server.port", Integer.class);
  }

  private static String base(int port) {
    return "http://127.0.0.1:" + port;
  }

  private static HttpResponse<String> send(int port, String method, String path)
      throws IOException, InterruptedException {
    HttpRequest request =
        HttpRequest.newBuilder(URI.create(base(port) + path))
            .timeout(TIMEOUT)
            .method(method, HttpRequest.BodyPublishers.noBody())
            .build();
    return CLIENT.send(request, HttpResponse.BodyHandlers.ofString());
  }

  private static HttpResponse<String> post(int port, String body)
      throws IOException, InterruptedException {
    HttpRequest request =
        HttpRequest.newBuilder(URI.create(base(port) + "/api/links"))
            .timeout(TIMEOUT)
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(body))
            .build();
    return CLIENT.send(request, HttpResponse.BodyHandlers.ofString());
  }

  private static HttpResponse<String> create(int port, String url)
      throws IOException, InterruptedException {
    return post(port, JSON.writeValueAsString(Map.of("url", url)));
  }

  private static HttpResponse<String> createAlias(int port, String alias, String url)
      throws IOException, InterruptedException {
    return post(port, JSON.writeValueAsString(Map.of("url", url, "alias", alias)));
  }

  private static String createAliasCode(int port, String alias, String url)
      throws IOException, InterruptedException {
    HttpResponse<String> response = createAlias(port, alias, url);
    assertEquals(201, response.statusCode());
    return JSON.readTree(response.body()).get("code").textValue();
  }

  private static String createCode(int port, String url) throws IOException, InterruptedException {
    HttpResponse<String> response = create(port, url);
    assertEquals(201, response.statusCode());
    return JSON.readTree(response.body()).get("code").textValue();
  }

  private static JsonNode stats(int port, String code) throws IOException, InterruptedException {
    HttpResponse<String> response = send(port, "GET", "/api/links/" + code + "/stats");
    assertEquals(200, response.statusCode());
    return JSON.readTree(response.body());
  }

  private static void assertSafeServerError(HttpResponse<String> response) {
    assertEquals(500, response.statusCode());
    String body = response.body();
    for (String leak :
        List.of(directory.toString(), "links.json", "Exception", "trace", "com.example")) {
      assertFalse(body.contains(leak), body);
    }
  }
}
