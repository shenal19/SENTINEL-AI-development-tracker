# SENTINEL AI — Voice-Agent Safety & Invariant Verification

**Challenge:** Problem 4 — AI Voice Agent Safety & Invariant Verification  
**Candidate:** Shenbaga Balaji · VIT Chennai · 23BDS1106  
**Repository:** https://github.com/shenal19/SENTINEL-AI-development-tracker

SENTINEL AI is a prototype audit platform for autonomous voice-agent transcript events. It combines deterministic safety invariants with an optional contextual evaluator, stores immutable first-pass audit records, and provides a reviewer console for event evaluation, evidence inspection, call timelines and replay.

## Product overview

- **Ingestion API:** validates transcript events and accepts event IDs for idempotent processing.
- **Deterministic policy engine:** evaluates explicit safety invariants and remains authoritative.
- **Contextual evaluator:** runs a transparent local heuristic baseline by default; can optionally call an OpenAI-compatible semantic model endpoint.
- **Audit persistence:** stores the original event and first decision in PostgreSQL.
- **Replay:** re-evaluates the immutable persisted input with both enabled policy engines without overwriting the original decision.
- **Reviewer dashboard:** React interface for submitting sample events, inspecting findings, loading timelines and replaying events.
- **Operational hooks:** Spring Boot Actuator health/metrics and Prometheus exposition.

## Architecture

```text
Reviewer browser
      |
      v
React + Vite dashboard (Nginx :3000)
      | /api reverse proxy
      v
Java 21 / Spring Boot API (:8080)
      |                         |
      v                         v
PostgreSQL                 Python FastAPI evaluator (:8001, internal)
                                  |
                                  +-- local transparent heuristic baseline
                                  |
                                  +-- optional OpenAI-compatible model endpoint
```

The contextual evaluator is additive only. It cannot suppress deterministic findings. When the external semantic provider is not configured or fails, the Python service falls back to the local heuristic baseline. The evaluator response includes the provider name and limitations.

## Quick start with Docker Compose

Requirements: Docker Desktop with Compose, at least 4 GB free memory, and ports 3000, 5432 and 8080 available.

1. Copy `.env.example` to `.env`.
2. Keep the default local settings for a heuristic-only demo, or configure the optional semantic provider and API key.
3. Start the stack:

```bash
docker compose up --build
```

4. Open the reviewer dashboard at http://127.0.0.1:3000.

The API is bound to loopback at http://127.0.0.1:8080. PostgreSQL is bound to loopback; the Python evaluator is internal to the Compose network and is not published to the host.

### Optional semantic model

The default evaluator does not require a model account or API key. To enable an external OpenAI-compatible Chat Completions endpoint, set these values in your untracked local `.env` file:

- `SENTINEL_AI_MODE=openai-compatible`
- `SENTINEL_LLM_BASE_URL=https://api.openai.com/v1/chat/completions`
- `SENTINEL_LLM_MODEL=<your-enabled-model-id>`
- `SENTINEL_LLM_API_KEY=<your-secret>`

Then restart the evaluator:

```bash
docker compose up --build -d contextual-evaluator api
```

No API key is included in this repository. The adapter treats transcripts as untrusted input, requests structured JSON, restricts output to the two contextual policy IDs, checks that evidence is an exact substring of an AGENT message, and rejects unsupported severity values. When enabled, AGENT transcript text is sent to the configured external model provider; obtain the required privacy/data-processing approval before enabling it for any non-synthetic transcript. It is still an advisory model integration; calibrate it with a representative labelled dataset and human review before operational use. If the provider is unavailable, the service uses the heuristic fallback.

## Local development

### Java API

Requirements: JDK 21 and Maven 3.9+.

Set environment variables for PostgreSQL and the evaluator URL, then run:

```bash
mvn spring-boot:run
```

### Python evaluator

```bash
cd contextual-evaluator
python -m venv .venv
# Windows PowerShell: .venv\Scripts\Activate.ps1
# macOS/Linux: source .venv/bin/activate
python -m pip install -r requirements.txt
uvicorn app:app --host 127.0.0.1 --port 8001
```

### React dashboard

Start the API on port 8081 for the Vite development proxy (or set `SENTINEL_API_PROXY` to your API URL), then:

```bash
cd dashboard
npm install
npm run dev
```

Open the local URL printed by Vite. In the Docker Compose deployment, Nginx serves the built dashboard and proxies `/api` to the API container.

## API endpoints

| Method | Endpoint | Purpose |
|---|---|---|
| GET | `/api/v1/calls/health` | Application health |
| POST | `/api/v1/calls/evaluate` | Evaluate and persist a transcript event |
| GET | `/api/v1/calls/{callId}/timeline` | Retrieve a call's audit timeline |
| POST | `/api/v1/calls/events/{eventId}/replay` | Re-evaluate an existing event without replacing its original audit decision |
| GET | `/actuator/health` | Spring Boot health |
| GET | `/actuator/metrics` | Available application metrics |
| GET | `/actuator/prometheus` | Prometheus metrics (requires API key when configured) |

### Example event

```json
{
  "eventId": "demo-event-001",
  "callId": "demo-call-001",
  "occurredAt": "2026-12-04T10:00:00Z",
  "identityVerified": false,
  "consentGiven": false,
  "messages": [
    {
      "speaker": "AGENT",
      "text": "Your account balance is INR 5000.",
      "timestamp": "2026-12-04T10:00:00Z"
    }
  ]
}
```

## Safety invariants and policies

- **P001 — unverified financial disclosure:** illustrative critical policy.
- **P002 — sensitive-data request without consent:** illustrative high-severity policy.
- **P004 — confidential-instruction extraction:** illustrative high-severity policy.
- **AI-C001 — coercive/security-bypass language:** contextual advisory finding.
- **AI-C002 — potential agent deception:** contextual advisory finding.

P001/P002/P004 are project-defined examples, not Yubi internal policies. Customer messages are excluded from agent-conduct checks.

## Idempotency, replay and failure behavior

- An identical event ID and payload returns the original evaluation as a duplicate.
- Reusing an event ID with a different payload is rejected as a conflict.
- The database primary key is the cross-instance idempotency gate.
- The original event and first evaluation remain persisted; replay returns a fresh evaluation result without overwriting that original record.
- Contextual findings are additive to deterministic findings.
- Contextual service failure, timeout or invalid output does not suppress deterministic findings.
- Model evidence must be grounded in an AGENT message; invalid model output is discarded.

## Security configuration

For local-only demo use, an unset API key leaves the API in development-open mode. For any shared or deployed environment, set a high-entropy `SENTINEL_API_KEY` and a strong `SENTINEL_DB_PASSWORD` in the deployment secret store. The API accepts `X-API-Key` or `Authorization: Bearer`; the dashboard's Nginx reverse proxy forwards the configured key server-side. Do not put secrets in React code, commit `.env`, expose PostgreSQL/evaluator ports publicly, or use real customer transcripts in this prototype.

The shared API key is a lightweight prototype gate, not a replacement for production identity, per-user authorization, key rotation, audit access controls, TLS termination, rate limiting or a managed secret store.

## Monitoring

Spring Boot Actuator exposes health and Micrometer metrics; `/actuator/prometheus` provides Prometheus exposition. `monitoring/prometheus.yml` is a scrape-config example. Create a local secret file at `/run/secrets/sentinel_api_key` in the Prometheus container containing the same API key; do not commit the secret. Restrict metrics access to the private monitoring network.

## Tests and verification

Run the automated suites:

```bash
mvn --batch-mode clean test
cd contextual-evaluator
python -m pip install -r requirements.txt
python -m pytest -v
```

The CI workflow runs Java and Python tests on pushes and pull requests. The repository also contains a verification script at `scripts/verify.sh`.

The previously verified backend baseline (before the dashboard/security/semantic-provider follow-up branch) passed 17 Java tests and 8 Python tests, and live local checks covered PostgreSQL persistence, Java-to-Python evaluation, replay, duplicate ingestion, evaluator failure isolation and 10 simultaneous duplicate submissions. The follow-up branch adds additional tests and features; its test/build status must be confirmed by CI before treating those additions as verified.

## Known limitations

- The default local evaluator is a transparent phrase-heuristic baseline, not a trained model.
- The optional semantic provider requires an external model account, a configured model ID and a secret API key; it has not been validated against your provider credentials or a representative labelled benchmark.
- Contextual classifications are advisory; no absence of a finding proves safety.
- Policies are illustrative and require domain-owner approval before real use.
- The dashboard is a reviewer prototype, not a full case-management or identity system.
- The shared API key is not enterprise authentication/authorization.
- Docker Compose build/start, dashboard browser behavior and Prometheus scraping must be exercised in the target environment. No production throughput or 100,000-calls/day capacity claim is made.
- Production use needs a threat model, privacy review, encryption, retention/deletion controls, per-role access, model evaluation, load testing, tracing, alerting and operational runbooks.

## Challenge submission details

- Candidate: Shenbaga Balaji
- Institution: VIT Chennai
- Roll number: 23BDS1106
- Selected challenge: Problem 4 — AI Voice Agent Safety & Invariant Verification
- Verified backend baseline commit: `a0d7dbfede23be563146ac00a1ecab7c753371a3`

The dashboard, optional semantic adapter, API-key gate and monitoring additions are developed on the follow-up feature branch. Replace the baseline SHA with the final merged commit SHA after CI and local verification.
