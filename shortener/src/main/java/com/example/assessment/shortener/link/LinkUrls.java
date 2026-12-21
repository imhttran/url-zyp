package com.example.assessment.shortener.link;

import java.net.URI;
import java.net.URISyntaxException;

/** URL rule shared by the request path and the store load. */
final class LinkUrls {

  private static final int MAX_LENGTH = 2048;

  private LinkUrls() {}

  static boolean isValid(String url) {
    if (url == null || url.length() > MAX_LENGTH) {
      return false;
    }
    try {
      URI uri = new URI(url);
      String scheme = uri.getScheme();
      String host = uri.getHost();
      return ("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme))
          && host != null
          && !host.isEmpty();
    } catch (URISyntaxException e) {
      return false;
    }
  }
}
