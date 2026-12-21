package com.example.assessment.shortener.link;

/** Source of candidate short codes; replaceable so tests can force collisions. */
@FunctionalInterface
interface CodeGenerator {

  String next();
}
