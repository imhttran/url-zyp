package com.example.assessment.shortener.link;

import java.time.Instant;

/**
 * A stored short link; also the persisted entry and the stats response. A null {@code expiresAt}
 * marks a link stored before expiration existed; it never expires.
 */
record Link(
    String code,
    String url,
    Instant createdAt,
    long clicks,
    Instant lastAccessedAt,
    Instant expiresAt) {}
