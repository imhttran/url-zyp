package com.example.assessment.shortener.link;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/** Direct-load validation matrix over hand-authored raw store JSON. */
class LinkStoreValidationTest {

  private static final Instant NOW = Instant.parse("2026-02-03T04:05:06Z");
  private static final Duration TTL = Duration.ofDays(30);

  @TempDir Path directory;

  static List<LinkStoreFixtures.Fixture> invalidEntryFixtures() {
    return LinkStoreFixtures.invalidEntryFixtures();
  }

  static List<LinkStoreFixtures.ValidFixture> validEntryFixtures() {
    return LinkStoreFixtures.validEntryFixtures();
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("invalidEntryFixtures")
  void invalidEntryFailsToLoadAndLeavesStoreUntouched(LinkStoreFixtures.Fixture fixture)
      throws IOException {
    Path file = directory.resolve("links.json");
    byte[] bytes = fixture.json().getBytes(StandardCharsets.UTF_8);
    Files.write(file, bytes);

    assertThrows(RuntimeException.class, () -> load(file));

    assertArrayEquals(bytes, Files.readAllBytes(file));
    assertOnlyStoreFile(file);
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("validEntryFixtures")
  void validEntryLoadsExpectedLinksAndLeavesStoreUntouched(LinkStoreFixtures.ValidFixture fixture)
      throws IOException {
    Path file = directory.resolve("links.json");
    byte[] bytes = fixture.json().getBytes(StandardCharsets.UTF_8);
    Files.write(file, bytes);

    LinkStore store = load(file);

    List<Link> loaded =
        fixture.expectedLinks().stream()
            .map(link -> store.find(link.code()).orElseThrow())
            .toList();
    assertEquals(fixture.expectedLinks(), loaded);
    assertArrayEquals(bytes, Files.readAllBytes(file));
    assertOnlyStoreFile(file);
  }

  @Test
  void fixturesCoverEveryCategoryAndStartupSubsetSelectsOnePerCategory() {
    List<LinkStoreFixtures.Fixture> invalid = LinkStoreFixtures.invalidEntryFixtures();
    List<LinkStoreFixtures.Fixture> startup = LinkStoreFixtures.startupInvalidEntryFixtures();

    assertEquals(
        LinkStoreFixtures.CATEGORIES,
        invalid.stream().map(LinkStoreFixtures.Fixture::category).distinct().toList());
    assertEquals(
        LinkStoreFixtures.CATEGORIES,
        startup.stream().map(LinkStoreFixtures.Fixture::category).toList());
    assertEquals(
        invalid.size(),
        invalid.stream().map(LinkStoreFixtures.Fixture::toString).distinct().count());
    assertTrue(invalid.containsAll(startup));
  }

  private LinkStore load(Path file) {
    Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    CodeGenerator codes =
        () -> {
          throw new AssertionError("code generator must not be invoked during load");
        };
    FileMover mover =
        (source, target) -> {
          throw new AssertionError("file mover must not be invoked during load");
        };
    return new LinkStore(file, clock, codes, mover, TTL);
  }

  private void assertOnlyStoreFile(Path file) throws IOException {
    try (Stream<Path> files = Files.list(directory)) {
      assertEquals(List.of(file), files.toList());
    }
  }
}
