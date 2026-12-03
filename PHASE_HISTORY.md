# SENTINEL AI — Phase 1–7 Development History

This repository contains the cumulative project state from the seven development phases. The phases are represented by the final integrated source tree, not seven separate runnable projects.

## Phase 1 — Starter foundation
- Established the Java 21 / Spring Boot application structure.
- Added the initial transcript-event ingestion API, domain model, deterministic policy engine, and starter tests.

## Phase 2 — Deterministic safety controls
- Added project-defined checks P001 (unverified financial disclosure), P002 (sensitive-data request without consent), and P004 (confidential-instruction extraction).
- Added evidence-bearing findings, duplicate event handling, event lookup, call timeline, replay, and HTTP 409 for conflicting event IDs.

## Phase 3 — Durable persistence
- Replaced in-memory audit storage with Spring Data JPA and PostgreSQL.
- Added event ID uniqueness and a call/time index; configured H2 for automated persistence tests.
- Added Docker Compose for PostgreSQL and the Java API.

## Phase 4 — Contextual evaluator
- Added a separate Python FastAPI contextual phrase-based evaluator.
- Integrated it as an additive signal with a bounded timeout and deterministic fallback.
- The bundled evaluator is heuristic-based; it is not represented as a trained LLM.

## Phase 5 — Test and benchmark tooling
- Added adversarial evaluator tests, sample JSONL events, a demo script, and an HTTP load-test script reporting throughput and latency percentiles.

## Phase 6 — Continuous integration
- Added GitHub Actions workflow and a local verification script for Java and Python test suites.

## Phase 7 — Correctness hardening
- Corrected overall evaluation status when contextual findings are accepted.
- Added strict validation of contextual findings and documented deterministic-only replay behavior.

## Validation caveat
The Python evaluator test suite was reported as passing eight tests in the development environment. Java/Maven tests, PostgreSQL integration, Docker Compose, and end-to-end load benchmarks were not executed in that environment. Run the verification workflow and record actual benchmark output before claiming full-stack validation.
