package com.example.assessment.shortener.link;

import com.fasterxml.jackson.databind.JsonNode;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HexFormat;
import java.util.regex.Pattern;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
class LinkController {

  private static final Pattern ALIAS = Pattern.compile("[A-Za-z0-9_-]{3,32}");

  private final LinkStore store;

  LinkController(LinkStore store) {
    this.store = store;
  }

  @PostMapping("/api/links")
  ResponseEntity<Created> create(@RequestBody(required = false) JsonNode body) {
    // path() yields a missing node for absent fields and non-object bodies.
    JsonNode url = body == null ? null : body.path("url");
    // An unpaired surrogate has no UTF-8 form, so it could not be redirected to unchanged.
    if (url == null
        || !url.isTextual()
        || !LinkUrls.isValid(url.textValue())
        || !StandardCharsets.UTF_8.newEncoder().canEncode(url.textValue())) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
    }
    JsonNode alias = body.path("alias");
    Link link;
    if (alias.isMissingNode() || alias.isNull()) {
      link = store.create(url.textValue());
    } else if (alias.isTextual()
        && ALIAS.matcher(alias.textValue()).matches()
        // Spring Boot's own /error route wins over /{code}.
        && !"error".equals(alias.textValue())) {
      link =
          store
              .createWithAlias(alias.textValue(), url.textValue())
              .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT));
    } else {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
    }
    String shortUrl =
        ServletUriComponentsBuilder.fromCurrentContextPath().pathSegment(link.code()).toUriString();
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(new Created(link.code(), shortUrl, link.url(), link.expiresAt()));
  }

  @GetMapping("/{code}")
  ResponseEntity<Void> redirect(@PathVariable("code") String code) {
    return follow(store.recordClick(code));
  }

  /** Explicit mapping: Spring would otherwise serve HEAD with the GET handler and count a click. */
  @RequestMapping(path = "/{code}", method = RequestMethod.HEAD)
  ResponseEntity<Void> head(@PathVariable("code") String code) {
    return follow(store.inspect(code));
  }

  @GetMapping("/api/links/{code}/stats")
  Link stats(@PathVariable("code") String code) {
    return store.find(code).orElseThrow(LinkController::notFound);
  }

  private static ResponseEntity<Void> follow(LinkStore.Access access) {
    return switch (access.status()) {
      case LIVE -> found(access.link());
      case EXPIRED -> throw new ResponseStatusException(HttpStatus.GONE);
      case UNKNOWN -> throw notFound();
    };
  }

  private static ResponseEntity<Void> found(Link link) {
    // A string header: location(URI) serializes with toASCIIString(), which applies NFC.
    return ResponseEntity.status(HttpStatus.FOUND)
        .header(HttpHeaders.LOCATION, asciiLocation(link.url()))
        .build();
  }

  /** Percent-encodes non-ASCII as raw UTF-8 bytes; no Unicode normalization. */
  private static String asciiLocation(String url) {
    HexFormat hex = HexFormat.of().withUpperCase();
    StringBuilder location = new StringBuilder();
    for (byte b : url.getBytes(StandardCharsets.UTF_8)) {
      if (b >= 0) {
        location.append((char) b); // ASCII, including existing %XX
      } else {
        location.append('%').append(hex.toHexDigits(b));
      }
    }
    return location.toString();
  }

  private static ResponseStatusException notFound() {
    return new ResponseStatusException(HttpStatus.NOT_FOUND);
  }

  record Created(String code, String shortUrl, String url, Instant expiresAt) {}
}
