# Problem 4 — AI Voice Agent Safety & Invariant Verification

**Candidate Name:** Shenbaga Balaji  
**Institution & Roll Identifier:** VIT Chennai | 23BDS1106  
**GitHub Repository:** https://github.com/shenal19/SENTINEL-AI-development-tracker  
**Verified backend baseline commit:** `a0d7dbfede23be563146ac00a1ecab7c753371a3`  
**Follow-up implementation:** `feat/reviewer-dashboard-and-submission-hardening` (pending CI and target-environment verification)

## 1. Problem Definition

Autonomous voice agents require continuous auditing for policy violations and safety breaches at the challenge's stated scale of 100,000 daily calls. The system must preserve traceable evidence and behave predictably under duplicate delivery, malformed evaluator output, service failures and adversarial inputs.

## 2. Solution Approach

SENTINEL AI accepts transcript events through a validated REST API, applies deterministic controls, stores the first evaluation, and exposes event lookup, call timelines and replay. Deterministic rules cover illustrative project-defined policies: P001 (unverified financial disclosure), P002 (sensitive-data request without consent) and P004 (confidential-instruction extraction). These are not Yubi internal policies.

The Python FastAPI evaluator has two modes:
- The default transparent local heuristic baseline, which is explainable but not a trained model.
- An optional OpenAI-compatible semantic model adapter, enabled only when configured with a server-side model ID and API key. It treats transcripts as untrusted input, validates model output and requires evidence to be an exact substring of an AGENT message.

Contextual findings are additive and cannot suppress deterministic findings. If the optional model provider is unavailable or returns invalid output, the evaluator falls back to the local heuristic baseline. Semantic model results are advisory and require human review. When enabled, AGENT transcript text is sent to the configured external provider; obtain privacy and data-processing approval before using non-synthetic transcripts.

## 3. Reviewer Interface

The follow-up implementation adds a React/Vite reviewer console served through Nginx. It supports event submission, result inspection, evidence/severity display, call timeline lookup and replay. The dashboard is a prototype review interface, not a complete case-management or identity system.

## 4. Architecture

- Java 21 / Spring Boot: event ingestion, deterministic policy evaluation, audit persistence, timeline and replay endpoints.
- PostgreSQL: original event and first evaluation persistence; event ID uniqueness provides a database-enforced idempotency gate.
- Python FastAPI: contextual heuristic baseline and optional external semantic model adapter.
- React + Vite + Nginx: reviewer console and same-origin API reverse proxy.
- Spring Boot Actuator + Micrometer Prometheus registry: health and metrics exposition.

## 5. Invariants, Concurrency and Edge Cases

- An identical event ID and payload returns the original evaluation as a duplicate.
- Reusing an event ID with a different payload returns HTTP 409.
- Customer messages are excluded from agent-conduct policy checks.
- Contextual findings cannot erase deterministic findings.
- Evaluator timeouts, failures and invalid responses preserve deterministic evaluation.
- Replay re-runs deterministic and contextual evaluation against immutable persisted input; it does not overwrite the original audit decision.
- Optional semantic findings are accepted only for allowed policy IDs/severities and evidence grounded in an AGENT message.

## 6. Empirical Validation

The verified backend baseline commit `a0d7dbfede23be563146ac00a1ecab7c753371a3` passed 17 Java tests and 8 Python tests. Local integration checks on that baseline covered PostgreSQL persistence, Java-to-Python contextual evaluation, replay, duplicate ingestion, evaluator failure isolation and 10 simultaneous submissions for one event ID (one original plus nine duplicates).

The follow-up branch adds tests for API-key enforcement and semantic output grounding, plus a React dashboard and Actuator/Prometheus instrumentation. These follow-up changes must pass GitHub Actions CI and be exercised in the target Docker/browser environment before they are represented as verified. Docker Compose deployment and production-scale throughput have not yet been demonstrated. No 100,000-calls/day capacity claim is made.

## 7. Security, Monitoring and Tradeoffs

The follow-up implementation adds an optional shared API-key filter. When `SENTINEL_API_KEY` is unset, the API remains in local-development mode; deployments must configure a high-entropy secret. The dashboard reverse proxy forwards the key server-side. The shared-key gate is not a replacement for OAuth/OIDC, per-user authorization, key rotation, TLS, rate limiting or managed secrets.

Actuator and Prometheus metrics are exposed for operational integration. The Prometheus scrape example uses bearer authentication. Production monitoring still requires protected network placement, dashboards, alert rules, tracing and runbooks.

Deterministic checks prioritize explainability and stable safety behavior but do not provide complete semantic coverage. The optional model adapter can broaden contextual analysis but depends on the external provider and requires a labelled evaluation set, threshold calibration and human review. PostgreSQL uniqueness protects event idempotency across application instances. Production deployment additionally requires encryption, PII controls, retention/deletion policies, access controls, measured horizontal-scaling tests and a formal privacy/security review.

## 8. AI Assistance Audit Log

AI assistance was used during development. A concrete flaw identified during review was that contextual findings could be present while the aggregate status still appeared clean. The status mapping was corrected so contextual violations produce a flagged result. Java-side validation was added to reject malformed evaluator findings while preserving deterministic findings. The follow-up semantic adapter validates output structure and evidence grounding; it does not treat model output as authoritative.
