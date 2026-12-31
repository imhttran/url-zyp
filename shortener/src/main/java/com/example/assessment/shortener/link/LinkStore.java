package com.example.assessment.shortener.link;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.core.StreamReadFeature;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.MapperFeature;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.cfg.CoercionAction;
import com.fasterxml.jackson.databind.cfg.CoercionInputShape;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.databind.type.LogicalType;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Links held in memory and backed by one JSON file. A change becomes visible only after it has been
 * committed to disk.
 */
// ponytail: one lock and full-file rewrite per mutation, O(n); move to an append log or a
// database if volume grows.
final class LinkStore {

  private static final int MAX_CODE_ATTEMPTS = 10;
  private static final Pattern CODE = Pattern.compile("[A-Za-z0-9_-]{1,32}");
  private static final Duration MIN_TTL = Duration.ofMinutes(1);
  private static final Duration MAX_TTL = Duration.ofDays(365);

  enum AccessStatus {
    LIVE,
    EXPIRED,
    UNKNOWN
  }

  /** Outcome of following a code; {@code link} is present only when it is live. */
  record Access(AccessStatus status, Link link) {}

  private final JsonMapper mapper = strictMapper();
  private final Path path;
  private final Path directory;
  private final Clock clock;
  private final CodeGenerator codes;
  private final FileMover mover;

  private final Duration ttl;

  /** Immutable snapshot, replaced only under the monitor. */
  private volatile Map<String, Link> links;

  LinkStore(Path path, Clock clock, CodeGenerator codes, FileMover mover, Duration linkTtl) {
    // Checked first, so a bad setting never creates directories or touches the store.
    if (linkTtl == null || linkTtl.compareTo(MIN_TTL) < 0 || linkTtl.compareTo(MAX_TTL) > 0) {
      throw new IllegalArgumentException(
          "shortener.link-ttl must be between 1m and 365d inclusive, but was " + linkTtl);
    }
    this.ttl = linkTtl;
    this.path = path.toAbsolutePath();
    this.directory = Objects.requireNonNull(this.path.getParent(), "store path has no parent");
    this.clock = clock;
    this.codes = codes;
    this.mover = mover;
    this.links = load();
  }

  /** Stores an already validated URL under a new code. */
  synchronized Link create(String url) {
    for (int attempt = 0; attempt < MAX_CODE_ATTEMPTS; attempt++) {
      String code = codes.next();
      if (!links.containsKey(code)) {
        Link link = newLink(code, url);
        commit(link);
        return link;
      }
    }
    throw new IllegalStateException("No unused code after " + MAX_CODE_ATTEMPTS + " attempts");
  }

  /** Stores an already validated URL under a caller-chosen code; empty if it is taken. */
  synchronized Optional<Link> createWithAlias(String alias, String url) {
    if (links.containsKey(alias)) {
      return Optional.empty();
    }
    Link link = newLink(alias, url);
    commit(link);
    return Optional.of(link);
  }

  /**
   * Counts one access to a live link; the count is on disk before this returns. Expired and unknown
   * codes write nothing.
   */
  synchronized Access recordClick(String code) {
    Instant now = clock.instant();
    Access access = access(code, now);
    if (access.status() != AccessStatus.LIVE) {
      return access;
    }
    Link link = access.link();
    Link clicked =
        new Link(code, link.url(), link.createdAt(), link.clicks() + 1, now, link.expiresAt());
    commit(clicked);
    return new Access(AccessStatus.LIVE, clicked);
  }

  /** Like {@link #recordClick} without counting the access. */
  Access inspect(String code) {
    return access(code, clock.instant());
  }

  /** Returns the stored link whether or not it has expired. */
  Optional<Link> find(String code) {
    return Optional.ofNullable(links.get(code));
  }

  private Link newLink(String code, String url) {
    Instant now = clock.instant();
    return new Link(code, url, now, 0, null, now.plus(ttl));
  }

  private Access access(String code, Instant now) {
    Link link = links.get(code);
    if (link == null) {
      return new Access(AccessStatus.UNKNOWN, null);
    }
    if (link.expiresAt() != null && !now.isBefore(link.expiresAt())) {
      return new Access(AccessStatus.EXPIRED, null);
    }
    return new Access(AccessStatus.LIVE, link);
  }

  private Map<String, Link> load() {
    try {
      // createDirectories rejects a symlink to a directory, so only call it when needed.
      if (!Files.isDirectory(directory)) {
        Files.createDirectories(directory);
      }
      if (Files.notExists(path, LinkOption.NOFOLLOW_LINKS)) {
        return Map.of();
      }
      StoredContents contents = mapper.readValue(Files.readAllBytes(path), StoredContents.class);
      if (contents == null || contents.links() == null) {
        throw corrupt("no link list");
      }
      Map<String, Link> loaded = new LinkedHashMap<>();
      for (StoredLink stored : contents.links()) {
        if (stored.code == null
            || !CODE.matcher(stored.code).matches()
            || !LinkUrls.isValid(stored.url)
            || stored.createdAt == null
            || stored.clicks == null
            || stored.clicks < 0
            || !stored.hasLastAccessedAt) {
          throw corrupt("invalid link entry");
        }
        Link link = stored.toLink();
        if (loaded.put(link.code(), link) != null) {
          throw corrupt("duplicate code");
        }
      }
      return Collections.unmodifiableMap(loaded);
    } catch (IOException e) {
      throw new UncheckedIOException("Cannot load link store " + path, e);
    }
  }

  private IllegalStateException corrupt(String reason) {
    return new IllegalStateException("Corrupt link store " + path + ": " + reason);
  }

  private void commit(Link link) {
    Map<String, Link> updated = new LinkedHashMap<>(links);
    updated.put(link.code(), link);
    try {
      byte[] json = mapper.writeValueAsBytes(new Contents(new ArrayList<>(updated.values())));
      Path temp = Files.createTempFile(directory, "links-", ".tmp");
      try {
        try (FileChannel channel = FileChannel.open(temp, StandardOpenOption.WRITE)) {
          ByteBuffer buffer = ByteBuffer.wrap(json);
          while (buffer.hasRemaining()) {
            channel.write(buffer);
          }
          channel.force(true);
        }
        mover.move(temp, path);
        links = Collections.unmodifiableMap(updated);
      } finally {
        Files.deleteIfExists(temp);
      }
    } catch (IOException e) {
      throw new UncheckedIOException("Cannot write link store " + path, e);
    }
  }

  private static JsonMapper strictMapper() {
    JsonMapper mapper =
        JsonMapper.builder()
            .addModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
            .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .enable(DeserializationFeature.FAIL_ON_MISSING_CREATOR_PROPERTIES)
            .enable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
            .disable(DeserializationFeature.ACCEPT_FLOAT_AS_INT)
            .disable(MapperFeature.ALLOW_COERCION_OF_SCALARS)
            .build();
    mapper
        .coercionConfigFor(LogicalType.Textual)
        .setCoercion(CoercionInputShape.Integer, CoercionAction.Fail)
        .setCoercion(CoercionInputShape.Float, CoercionAction.Fail)
        .setCoercion(CoercionInputShape.Boolean, CoercionAction.Fail);
    return mapper;
  }

  /** File layout. A list rather than a map keeps duplicate codes detectable. */
  private record Contents(List<Link> links) {

    Contents {
      links = List.copyOf(links);
    }
  }

  /** The file layout as read, before validation. */
  private record StoredContents(List<StoredLink> links) {

    StoredContents {
      // Also rejects null entries; a missing list stays null and is reported by load().
      links = links == null ? null : List.copyOf(links);
    }
  }

  /**
   * A bean rather than a record: {@code expiresAt} may be absent from older files, while every
   * other property stays required through the checks in load().
   */
  private static final class StoredLink {

    private String code;
    private String url;
    private Instant createdAt;
    private Long clicks;
    private Instant lastAccessedAt;
    private boolean hasLastAccessedAt;
    private Instant expiresAt;

    @JsonProperty("code")
    void code(String value) {
      code = value;
    }

    @JsonProperty("url")
    void url(String value) {
      url = value;
    }

    /** Parsed from text because Jackson's Instant reader would also accept a bare number. */
    @JsonProperty("createdAt")
    void createdAt(String value) {
      createdAt = value == null ? null : Instant.parse(value);
    }

    @JsonProperty("clicks")
    void clicks(Long value) {
      clicks = value;
    }

    /** Parsed from text because Jackson's Instant reader would also accept a bare number. */
    @JsonProperty("lastAccessedAt")
    void lastAccessedAt(String value) {
      lastAccessedAt = value == null ? null : Instant.parse(value);
      hasLastAccessedAt = true;
    }

    /** Parsed from text because Jackson's Instant reader would also accept a bare number. */
    @JsonProperty("expiresAt")
    void expiresAt(String value) {
      expiresAt = value == null ? null : Instant.parse(value);
    }

    Link toLink() {
      return new Link(code, url, createdAt, clicks, lastAccessedAt, expiresAt);
    }
  }
}
