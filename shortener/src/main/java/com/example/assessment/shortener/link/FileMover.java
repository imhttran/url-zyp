package com.example.assessment.shortener.link;

import java.io.IOException;
import java.nio.file.Path;

/** Commits a written temp file over the store; replaceable so tests can force write failures. */
@FunctionalInterface
interface FileMover {

  void move(Path source, Path target) throws IOException;
}
