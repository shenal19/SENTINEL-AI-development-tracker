# Problem 4 — AI Voice Agent Safety & Invariant Verification

**Candidate Name:** Shenbaga Balaji  
**Institution & Roll Identifier:** VIT Chennai | 23BDS1106  
**GitHub Repository:** https://github.com/shenal19/SENTINEL-AI-development-tracker  
**Target Commit Hash:** `44e2b409cdeab71817086fc7b2cfb31d5346e939`

## 1. Problem Definition

Autonomous voice agents require continuous auditing for policy violations and safety breaches at the challenge's stated scale of 100,000 daily calls. The system must preserve traceable evidence and behave predictably under duplicate delivery, malformed evaluator output, service failures and adversarial inputs.

## 2. Solution Approach

SENTINEL AI accepts transcript events through a validated REST API, applies deterministic controls, stores the first evaluation, and exposes event lookup, call timelines and replay. Deterministic rules cover illustrative project-defined policies: P001 (unverified financial disclosure), P002 (sensitive-data request without consent) and P004 (confidential-instruction extraction). These are not Yubi internal policies.

A separate Python FastAPI evaluator adds contextual phrase-based findings. It is not a trained LLM. Contextual evaluation is additive and cannot suppress deterministic critical findings. The Java client uses a 700 ms timeout and falls back to deterministic-only evaluation when the evaluator is unavailable or returns invalid data.

## 3. User Interface

The current milestone exposes REST endpoints. A reviewer dashboard is a future extension and is not claimed as implemented.

## 4. Architecture

Java 21 and Spring Boot implement ingestion and policy services. PostgreSQL persists the original event and first evaluation. The event ID is the primary key, providing a database-enforced idempotency gate. A call/time index supports ordered timeline reads. Python 3.12 and FastAPI provide the optional contextual evaluator.

## 5. Invariants, Concurrency and Edge Cases

- An identical event ID and payload returns the original evaluation as a duplicate.
- Reusing an event ID with a different payload returns HTTP 409.
- Customer messages are excluded from agent-conduct policy checks.
- Contextual findings cannot erase deterministic findings.
- Evaluator timeouts, failures and invalid responses preserve deterministic evaluation.
- Replay re-runs deterministic rules against the immutable original input; it does not currently rerun contextual evaluation.

## 6. Empirical Validation

The repository includes Python evaluator tests, Java service/controller tests, sample events, a verification script and a load-test script reporting throughput and latency percentiles. GitHub Actions CI passed on the frozen source commit `44e2b409cdeab71817086fc7b2cfb31d5346e939`: the Java test job and Python contextual-evaluator test job both passed. PostgreSQL/Docker deployment integration and burst-load benchmarking have not been separately demonstrated, so no production-capacity or 100,000-calls/day throughput claim is made. The load-test script reports throughput and latency percentiles when run in a configured environment.

## 7. Tradeoffs and Scalability

Deterministic checks prioritize explainability and stable safety behavior but do not provide complete semantic coverage. The contextual evaluator improves coverage heuristically while remaining non-authoritative. PostgreSQL uniqueness protects event idempotency across application instances. Production deployment would additionally require authentication, authorization, encryption, PII controls, retention policies, observability, rate limiting and measured horizontal-scaling tests.

## 8. AI Assistance Audit Log

AI assistance was used during development. A concrete flaw identified during review was that contextual findings could be present while the aggregate status still appeared clean. The status mapping was corrected so contextual violations produce a flagged result. Java-side validation was also added to reject malformed evaluator findings while preserving deterministic findings. These changes are documented in the source history; reviewers should run the included tests against the frozen source commit.
