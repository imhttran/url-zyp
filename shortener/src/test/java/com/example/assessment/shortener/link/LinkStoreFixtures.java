package com.example.assessment.shortener.link;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Hand-authored, deterministic raw JSON fixtures for strict store validation. Nothing here is
 * produced through the production mapper, so serialization cannot mask a parsing defect.
 */
final class LinkStoreFixtures {

  static final String CODE = "abc";
  static final String SECOND_CODE = "def";
  static final String URL = "http://example.com";
  static final String SECOND_URL = "http://example.com/other";
  static final Instant CREATED = Instant.parse("2026-01-02T03:04:05Z");
  static final Instant ACCESSED = Instant.parse("2026-02-03T04:05:06Z");
  static final Instant EXPIRES = Instant.parse("2027-01-02T03:04:05Z");

  static final String UNKNOWN_PROPERTY = "unknown-property";
  static final String DUPLICATE_PROPERTY = "duplicate-property";
  static final String MISSING_REQUIRED = "missing-required";
  static final String MALFORMED_TIMESTAMP = "malformed-timestamp";
  static final String INVALID_CLICKS = "invalid-clicks";

  static final List<String> CATEGORIES =
      List.of(
          UNKNOWN_PROPERTY,
          DUPLICATE_PROPERTY,
          MISSING_REQUIRED,
          MALFORMED_TIMESTAMP,
          INVALID_CLICKS);

  private static final String CODE_FIELD = "\"code\": \"abc\"";
  private static final String SECOND_CODE_FIELD = "\"code\": \"def\"";
  private static final String URL_FIELD = "\"url\": \"http://example.com\"";
  private static final String SECOND_URL_FIELD = "\"url\": \"http://example.com/other\"";
  private static final String CREATED_FIELD = "\"createdAt\": \"2026-01-02T03:04:05Z\"";
  private static final String ZERO_CLICKS_FIELD = "\"clicks\": 0";
  private static final String POSITIVE_CLICKS_FIELD = "\"clicks\": 2";
  private static final String NULL_ACCESSED_FIELD = "\"lastAccessedAt\": null";
  private static final String ACCESSED_FIELD = "\"lastAccessedAt\": \"2026-02-03T04:05:06Z\"";
  private static final String EXPIRES_FIELD = "\"expiresAt\": \"2027-01-02T03:04:05Z\"";

  private static final List<Selection> STARTUP_SELECTION =
      List.of(
          new Selection(UNKNOWN_PROPERTY, "extra-property"),
          new Selection(DUPLICATE_PROPERTY, "duplicate-code-equal"),
          new Selection(MISSING_REQUIRED, "missing-lastAccessedAt"),
          new Selection(MALFORMED_TIMESTAMP, "createdAt-number"),
          new Selection(INVALID_CLICKS, "clicks-boolean"));

  private LinkStoreFixtures() {}

  static List<Fixture> invalidEntryFixtures() {
    return List.of(
        // Unknown nested property, including a case-variant key.
        invalid(
            UNKNOWN_PROPERTY,
            "extra-property",
            CODE_FIELD,
            URL_FIELD,
            CREATED_FIELD,
            ZERO_CLICKS_FIELD,
            NULL_ACCESSED_FIELD,
            "\"extra\": 1"),
        invalid(
            UNKNOWN_PROPERTY,
            "case-variant-code",
            CODE_FIELD,
            "\"Code\": \"abc\"",
            URL_FIELD,
            CREATED_FIELD,
            ZERO_CLICKS_FIELD,
            NULL_ACCESSED_FIELD),

        // Duplicate nested properties with equal/valid and differing values.
        invalid(
            DUPLICATE_PROPERTY,
            "duplicate-code-equal",
            CODE_FIELD,
            CODE_FIELD,
            URL_FIELD,
            CREATED_FIELD,
            ZERO_CLICKS_FIELD,
            NULL_ACCESSED_FIELD),
        invalid(
            DUPLICATE_PROPERTY,
            "duplicate-code-differing",
            CODE_FIELD,
            SECOND_CODE_FIELD,
            URL_FIELD,
            CREATED_FIELD,
            ZERO_CLICKS_FIELD,
            NULL_ACCESSED_FIELD),
        invalid(
            DUPLICATE_PROPERTY,
            "duplicate-url-equal",
            CODE_FIELD,
            URL_FIELD,
            URL_FIELD,
            CREATED_FIELD,
            ZERO_CLICKS_FIELD,
            NULL_ACCESSED_FIELD),
        invalid(
            DUPLICATE_PROPERTY,
            "duplicate-url-differing",
            CODE_FIELD,
            URL_FIELD,
            SECOND_URL_FIELD,
            CREATED_FIELD,
            ZERO_CLICKS_FIELD,
            NULL_ACCESSED_FIELD),
        invalid(
            DUPLICATE_PROPERTY,
            "duplicate-createdAt-equal",
            CODE_FIELD,
            URL_FIELD,
            CREATED_FIELD,
            CREATED_FIELD,
            ZERO_CLICKS_FIELD,
            NULL_ACCESSED_FIELD),
        invalid(
            DUPLICATE_PROPERTY,
            "duplicate-createdAt-differing",
            CODE_FIELD,
            URL_FIELD,
            CREATED_FIELD,
            "\"createdAt\": \"2026-03-04T05:06:07Z\"",
            ZERO_CLICKS_FIELD,
            NULL_ACCESSED_FIELD),
        invalid(
            DUPLICATE_PROPERTY,
            "duplicate-clicks-equal",
            CODE_FIELD,
            URL_FIELD,
            CREATED_FIELD,
            ZERO_CLICKS_FIELD,
            ZERO_CLICKS_FIELD,
            NULL_ACCESSED_FIELD),
        invalid(
            DUPLICATE_PROPERTY,
            "duplicate-clicks-differing",
            CODE_FIELD,
            URL_FIELD,
            CREATED_FIELD,
            ZERO_CLICKS_FIELD,
            POSITIVE_CLICKS_FIELD,
            NULL_ACCESSED_FIELD),
        invalid(
            DUPLICATE_PROPERTY,
            "duplicate-lastAccessedAt-equal",
            CODE_FIELD,
            URL_FIELD,
            CREATED_FIELD,
            ZERO_CLICKS_FIELD,
            NULL_ACCESSED_FIELD,
            NULL_ACCESSED_FIELD),
        invalid(
            DUPLICATE_PROPERTY,
            "duplicate-lastAccessedAt-differing",
            CODE_FIELD,
            URL_FIELD,
            CREATED_FIELD,
            ZERO_CLICKS_FIELD,
            NULL_ACCESSED_FIELD,
            ACCESSED_FIELD),
        invalid(
            DUPLICATE_PROPERTY,
            "duplicate-expiresAt-equal",
            CODE_FIELD,
            URL_FIELD,
            CREATED_FIELD,
            ZERO_CLICKS_FIELD,
            NULL_ACCESSED_FIELD,
            EXPIRES_FIELD,
            EXPIRES_FIELD),
        invalid(
            DUPLICATE_PROPERTY,
            "duplicate-expiresAt-differing",
            CODE_FIELD,
            URL_FIELD,
            CREATED_FIELD,
            ZERO_CLICKS_FIELD,
            NULL_ACCESSED_FIELD,
            EXPIRES_FIELD,
            "\"expiresAt\": \"2028-01-02T03:04:05Z\""),

        // Missing required properties; only expiresAt is optional.
        invalid(
            MISSING_REQUIRED,
            "missing-code",
            URL_FIELD,
            CREATED_FIELD,
            ZERO_CLICKS_FIELD,
            NULL_ACCESSED_FIELD),
        invalid(
            MISSING_REQUIRED,
            "missing-url",
            CODE_FIELD,
            CREATED_FIELD,
            ZERO_CLICKS_FIELD,
            NULL_ACCESSED_FIELD),
        invalid(
            MISSING_REQUIRED,
            "missing-createdAt",
            CODE_FIELD,
            URL_FIELD,
            ZERO_CLICKS_FIELD,
            NULL_ACCESSED_FIELD),
        invalid(
            MISSING_REQUIRED,
            "missing-clicks",
            CODE_FIELD,
            URL_FIELD,
            CREATED_FIELD,
            NULL_ACCESSED_FIELD),
        invalid(
            MISSING_REQUIRED,
            "missing-lastAccessedAt",
            CODE_FIELD,
            URL_FIELD,
            CREATED_FIELD,
            ZERO_CLICKS_FIELD),
        invalid(MISSING_REQUIRED, "empty-entry"),

        // Malformed createdAt timestamps.
        invalid(
            MALFORMED_TIMESTAMP,
            "createdAt-null",
            CODE_FIELD,
            URL_FIELD,
            "\"createdAt\": null",
            ZERO_CLICKS_FIELD,
            NULL_ACCESSED_FIELD),
        invalid(
            MALFORMED_TIMESTAMP,
            "createdAt-number",
            CODE_FIELD,
            URL_FIELD,
            "\"createdAt\": 5",
            ZERO_CLICKS_FIELD,
            NULL_ACCESSED_FIELD),
        invalid(
            MALFORMED_TIMESTAMP,
            "createdAt-float",
            CODE_FIELD,
            URL_FIELD,
            "\"createdAt\": 1.5",
            ZERO_CLICKS_FIELD,
            NULL_ACCESSED_FIELD),
        invalid(
            MALFORMED_TIMESTAMP,
            "createdAt-boolean",
            CODE_FIELD,
            URL_FIELD,
            "\"createdAt\": true",
            ZERO_CLICKS_FIELD,
            NULL_ACCESSED_FIELD),
        invalid(
            MALFORMED_TIMESTAMP,
            "createdAt-object",
            CODE_FIELD,
            URL_FIELD,
            "\"createdAt\": {}",
            ZERO_CLICKS_FIELD,
            NULL_ACCESSED_FIELD),
        invalid(
            MALFORMED_TIMESTAMP,
            "createdAt-array",
            CODE_FIELD,
            URL_FIELD,
            "\"createdAt\": []",
            ZERO_CLICKS_FIELD,
            NULL_ACCESSED_FIELD),
        invalid(
            MALFORMED_TIMESTAMP,
            "createdAt-numeric-text",
            CODE_FIELD,
            URL_FIELD,
            "\"createdAt\": \"5\"",
            ZERO_CLICKS_FIELD,
            NULL_ACCESSED_FIELD),
        invalid(
            MALFORMED_TIMESTAMP,
            "createdAt-unparseable",
            CODE_FIELD,
            URL_FIELD,
            "\"createdAt\": \"yesterday\"",
            ZERO_CLICKS_FIELD,
            NULL_ACCESSED_FIELD),
        invalid(
            MALFORMED_TIMESTAMP,
            "createdAt-date-only",
            CODE_FIELD,
            URL_FIELD,
            "\"createdAt\": \"2026-01-02\"",
            ZERO_CLICKS_FIELD,
            NULL_ACCESSED_FIELD),
        invalid(
            MALFORMED_TIMESTAMP,
            "createdAt-blank",
            CODE_FIELD,
            URL_FIELD,
            "\"createdAt\": \"\"",
            ZERO_CLICKS_FIELD,
            NULL_ACCESSED_FIELD),
        invalid(
            MALFORMED_TIMESTAMP,
            "createdAt-local-date-time",
            CODE_FIELD,
            URL_FIELD,
            "\"createdAt\": \"2026-01-02T03:04:05\"",
            ZERO_CLICKS_FIELD,
            NULL_ACCESSED_FIELD),

        // Malformed non-null lastAccessedAt timestamps.
        invalid(
            MALFORMED_TIMESTAMP,
            "lastAccessedAt-number",
            CODE_FIELD,
            URL_FIELD,
            CREATED_FIELD,
            ZERO_CLICKS_FIELD,
            "\"lastAccessedAt\": 5"),
        invalid(
            MALFORMED_TIMESTAMP,
            "lastAccessedAt-float",
            CODE_FIELD,
            URL_FIELD,
            CREATED_FIELD,
            ZERO_CLICKS_FIELD,
            "\"lastAccessedAt\": 1.5"),
        invalid(
            MALFORMED_TIMESTAMP,
            "lastAccessedAt-boolean",
            CODE_FIELD,
            URL_FIELD,
            CREATED_FIELD,
            ZERO_CLICKS_FIELD,
            "\"lastAccessedAt\": true"),
        invalid(
            MALFORMED_TIMESTAMP,
            "lastAccessedAt-object",
            CODE_FIELD,
            URL_FIELD,
            CREATED_FIELD,
            ZERO_CLICKS_FIELD,
            "\"lastAccessedAt\": {}"),
        invalid(
            MALFORMED_TIMESTAMP,
            "lastAccessedAt-array",
            CODE_FIELD,
            URL_FIELD,
            CREATED_FIELD,
            ZERO_CLICKS_FIELD,
            "\"lastAccessedAt\": []"),
        invalid(
            MALFORMED_TIMESTAMP,
            "lastAccessedAt-numeric-text",
            CODE_FIELD,
            URL_FIELD,
            CREATED_FIELD,
            ZERO_CLICKS_FIELD,
            "\"lastAccessedAt\": \"5\""),
        invalid(
            MALFORMED_TIMESTAMP,
            "lastAccessedAt-unparseable",
            CODE_FIELD,
            URL_FIELD,
            CREATED_FIELD,
            ZERO_CLICKS_FIELD,
            "\"lastAccessedAt\": \"yesterday\""),
        invalid(
            MALFORMED_TIMESTAMP,
            "lastAccessedAt-date-only",
            CODE_FIELD,
            URL_FIELD,
            CREATED_FIELD,
            ZERO_CLICKS_FIELD,
            "\"lastAccessedAt\": \"2026-01-02\""),
        invalid(
            MALFORMED_TIMESTAMP,
            "lastAccessedAt-blank",
            CODE_FIELD,
            URL_FIELD,
            CREATED_FIELD,
            ZERO_CLICKS_FIELD,
            "\"lastAccessedAt\": \"\""),
        invalid(
            MALFORMED_TIMESTAMP,
            "lastAccessedAt-local-date-time",
            CODE_FIELD,
            URL_FIELD,
            CREATED_FIELD,
            ZERO_CLICKS_FIELD,
            "\"lastAccessedAt\": \"2026-01-02T03:04:05\""),

        // Malformed non-null expiresAt timestamps.
        invalid(
            MALFORMED_TIMESTAMP,
            "expiresAt-number",
            CODE_FIELD,
            URL_FIELD,
            CREATED_FIELD,
            ZERO_CLICKS_FIELD,
            NULL_ACCESSED_FIELD,
            "\"expiresAt\": 5"),
        invalid(
            MALFORMED_TIMESTAMP,
            "expiresAt-float",
            CODE_FIELD,
            URL_FIELD,
            CREATED_FIELD,
            ZERO_CLICKS_FIELD,
            NULL_ACCESSED_FIELD,
            "\"expiresAt\": 1.5"),
        invalid(
            MALFORMED_TIMESTAMP,
            "expiresAt-boolean",
            CODE_FIELD,
            URL_FIELD,
            CREATED_FIELD,
            ZERO_CLICKS_FIELD,
            NULL_ACCESSED_FIELD,
            "\"expiresAt\": true"),
        invalid(
            MALFORMED_TIMESTAMP,
            "expiresAt-object",
            CODE_FIELD,
            URL_FIELD,
            CREATED_FIELD,
            ZERO_CLICKS_FIELD,
            NULL_ACCESSED_FIELD,
            "\"expiresAt\": {}"),
        invalid(
            MALFORMED_TIMESTAMP,
            "expiresAt-array",
            CODE_FIELD,
            URL_FIELD,
            CREATED_FIELD,
            ZERO_CLICKS_FIELD,
            NULL_ACCESSED_FIELD,
            "\"expiresAt\": []"),
        invalid(
            MALFORMED_TIMESTAMP,
            "expiresAt-numeric-text",
            CODE_FIELD,
            URL_FIELD,
            CREATED_FIELD,
            ZERO_CLICKS_FIELD,
            NULL_ACCESSED_FIELD,
            "\"expiresAt\": \"5\""),
        invalid(
            MALFORMED_TIMESTAMP,
            "expiresAt-unparseable",
            CODE_FIELD,
            URL_FIELD,
            CREATED_FIELD,
            ZERO_CLICKS_FIELD,
            NULL_ACCESSED_FIELD,
            "\"expiresAt\": \"yesterday\""),
        invalid(
            MALFORMED_TIMESTAMP,
            "expiresAt-date-only",
            CODE_FIELD,
            URL_FIELD,
            CREATED_FIELD,
            ZERO_CLICKS_FIELD,
            NULL_ACCESSED_FIELD,
            "\"expiresAt\": \"2026-01-02\""),
        invalid(
            MALFORMED_TIMESTAMP,
            "expiresAt-blank",
            CODE_FIELD,
            URL_FIELD,
            CREATED_FIELD,
            ZERO_CLICKS_FIELD,
            NULL_ACCESSED_FIELD,
            "\"expiresAt\": \"\""),
        invalid(
            MALFORMED_TIMESTAMP,
            "expiresAt-local-date-time",
            CODE_FIELD,
            URL_FIELD,
            CREATED_FIELD,
            ZERO_CLICKS_FIELD,
            NULL_ACCESSED_FIELD,
            "\"expiresAt\": \"2026-01-02T03:04:05\""),

        // Invalid clicks.
        invalid(
            INVALID_CLICKS,
            "clicks-negative",
            CODE_FIELD,
            URL_FIELD,
            CREATED_FIELD,
            "\"clicks\": -1",
            NULL_ACCESSED_FIELD),
        invalid(
            INVALID_CLICKS,
            "clicks-fractional",
            CODE_FIELD,
            URL_FIELD,
            CREATED_FIELD,
            "\"clicks\": 1.5",
            NULL_ACCESSED_FIELD),
        invalid(
            INVALID_CLICKS,
            "clicks-integral-float",
            CODE_FIELD,
            URL_FIELD,
            CREATED_FIELD,
            "\"clicks\": 1.0",
            NULL_ACCESSED_FIELD),
        invalid(
            INVALID_CLICKS,
            "clicks-string",
            CODE_FIELD,
            URL_FIELD,
            CREATED_FIELD,
            "\"clicks\": \"1\"",
            NULL_ACCESSED_FIELD),
        invalid(
            INVALID_CLICKS,
            "clicks-boolean",
            CODE_FIELD,
            URL_FIELD,
            CREATED_FIELD,
            "\"clicks\": true",
            NULL_ACCESSED_FIELD),
        invalid(
            INVALID_CLICKS,
            "clicks-object",
            CODE_FIELD,
            URL_FIELD,
            CREATED_FIELD,
            "\"clicks\": {}",
            NULL_ACCESSED_FIELD),
        invalid(
            INVALID_CLICKS,
            "clicks-array",
            CODE_FIELD,
            URL_FIELD,
            CREATED_FIELD,
            "\"clicks\": []",
            NULL_ACCESSED_FIELD),
        invalid(
            INVALID_CLICKS,
            "clicks-null",
            CODE_FIELD,
            URL_FIELD,
            CREATED_FIELD,
            "\"clicks\": null",
            NULL_ACCESSED_FIELD),
        invalid(
            INVALID_CLICKS,
            "clicks-above-max",
            CODE_FIELD,
            URL_FIELD,
            CREATED_FIELD,
            "\"clicks\": 9223372036854775808",
            NULL_ACCESSED_FIELD),
        invalid(
            INVALID_CLICKS,
            "clicks-below-min",
            CODE_FIELD,
            URL_FIELD,
            CREATED_FIELD,
            "\"clicks\": -9223372036854775809",
            NULL_ACCESSED_FIELD));
  }

  static List<Fixture> startupInvalidEntryFixtures() {
    List<Fixture> all = invalidEntryFixtures();
    List<Fixture> selected = new ArrayList<>();
    for (Selection selection : STARTUP_SELECTION) {
      Fixture match =
          all.stream()
              .filter(fixture ->
                  fixture.category().equals(selection.category())
                      && fixture.name().equals(selection.name()))
              .findFirst()
              .orElseThrow(() ->
                  new IllegalStateException(
                      "Missing startup fixture " + selection.category() + "/" + selection.name()));
      selected.add(match);
    }
    return List.copyOf(selected);
  }

  static List<ValidFixture> validEntryFixtures() {
    return List.of(
        valid(
            "current-zero-clicks",
            store(
                entry(
                    CODE_FIELD,
                    URL_FIELD,
                    CREATED_FIELD,
                    ZERO_CLICKS_FIELD,
                    NULL_ACCESSED_FIELD,
                    EXPIRES_FIELD)),
            new Link(CODE, URL, CREATED, 0, null, EXPIRES)),
        valid(
            "current-clicked-positive",
            store(
                entry(
                    CODE_FIELD,
                    URL_FIELD,
                    CREATED_FIELD,
                    POSITIVE_CLICKS_FIELD,
                    ACCESSED_FIELD,
                    EXPIRES_FIELD)),
            new Link(CODE, URL, CREATED, 2, ACCESSED, EXPIRES)),
        valid(
            "legacy-omitted-expires",
            store(
                entry(
                    CODE_FIELD, URL_FIELD, CREATED_FIELD, ZERO_CLICKS_FIELD, NULL_ACCESSED_FIELD)),
            new Link(CODE, URL, CREATED, 0, null, null)),
        valid(
            "legacy-explicit-null-expires",
            store(
                entry(
                    CODE_FIELD,
                    URL_FIELD,
                    CREATED_FIELD,
                    ZERO_CLICKS_FIELD,
                    NULL_ACCESSED_FIELD,
                    "\"expiresAt\": null")),
            new Link(CODE, URL, CREATED, 0, null, null)),
        valid(
            "legacy-clicked-omitted-expires",
            store(
                entry(
                    SECOND_CODE_FIELD,
                    SECOND_URL_FIELD,
                    CREATED_FIELD,
                    "\"clicks\": 7",
                    ACCESSED_FIELD)),
            new Link(SECOND_CODE, SECOND_URL, CREATED, 7, ACCESSED, null)),
        valid(
            "mixed-legacy-and-current",
            store(
                entry(CODE_FIELD, URL_FIELD, CREATED_FIELD, ZERO_CLICKS_FIELD, NULL_ACCESSED_FIELD),
                entry(
                    SECOND_CODE_FIELD,
                    SECOND_URL_FIELD,
                    CREATED_FIELD,
                    POSITIVE_CLICKS_FIELD,
                    ACCESSED_FIELD,
                    EXPIRES_FIELD)),
            new Link(CODE, URL, CREATED, 0, null, null),
            new Link(SECOND_CODE, SECOND_URL, CREATED, 2, ACCESSED, EXPIRES)));
  }

  private static Fixture invalid(String category, String name, String... fields) {
    return new Fixture(category, name, store(entry(fields)));
  }

  private static ValidFixture valid(String name, String json, Link... expectedLinks) {
    return new ValidFixture(name, json, List.of(expectedLinks));
  }

  // Pretty-printed with spaces so any rewrite on load changes the bytes.
  private static String entry(String... fields) {
    return "{\n      " + String.join(",\n      ", fields) + "\n    }";
  }

  private static String store(String... entries) {
    return "{\n  \"links\": [\n    " + String.join(",\n    ", entries) + "\n  ]\n}\n";
  }

  record Fixture(String category, String name, String json) {

    @Override
    public String toString() {
      return category + ": " + name;
    }
  }

  record ValidFixture(String name, String json, List<Link> expectedLinks) {

    ValidFixture {
      expectedLinks = List.copyOf(expectedLinks);
    }

    @Override
    public String toString() {
      return name;
    }
  }

  private record Selection(String category, String name) {}
}
