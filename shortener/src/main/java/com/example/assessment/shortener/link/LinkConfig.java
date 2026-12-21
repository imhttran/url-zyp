package com.example.assessment.shortener.link;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class LinkConfig {

  private static final String ALPHABET =
      "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789";
  private static final int CODE_LENGTH = 7;

  @Bean
  Clock clock() {
    return Clock.systemUTC();
  }

  @Bean
  CodeGenerator codeGenerator() {
    SecureRandom random = new SecureRandom();
    return () -> {
      StringBuilder code = new StringBuilder(CODE_LENGTH);
      for (int i = 0; i < CODE_LENGTH; i++) {
        code.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
      }
      return code.toString();
    };
  }

  @Bean
  FileMover fileMover() {
    // No non-atomic fallback: a filesystem without atomic moves fails the write.
    return (source, target) ->
        Files.move(
            source, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
  }

  @Bean
  LinkStore linkStore(
      @Value("${shortener.storage-path}") String path,
      @Value("${shortener.link-ttl:30d}") Duration linkTtl,
      Clock clock,
      CodeGenerator codes,
      FileMover mover) {
    return new LinkStore(Path.of(path), clock, codes, mover, linkTtl);
  }
}
