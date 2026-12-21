package com.example.assessment.shortener;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest
class ShortenerApplicationTests {

  @TempDir static Path directory;

  @DynamicPropertySource
  static void storage(DynamicPropertyRegistry registry) {
    registry.add("shortener.storage-path", () -> directory.resolve("links.json").toString());
  }

  @Test
  void contextLoads() {}
}
