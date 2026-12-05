# SENTINEL AI — Voice-Agent Safety & Invariant Verification

**Challenge:** Problem 4 — AI Voice Agent Safety & Invariant Verification  
**Candidate:** Shenbaga Balaji · VIT Chennai · 23BDS1106  
**Repository:** https://github.com/shenal19/SENTINEL-AI-development-tracker

SENTINEL AI is a prototype audit platform for autonomous voice-agent transcript events. It combines deterministic safety invariants with an optional contextual evaluator, persists the original audit decision, and provides a reviewer console for event evaluation, evidence inspection, call timelines and replay.

## Product overview

## Live evaluator demo

**Production dashboard:** https://sentinel-ai-dashboard-tan.vercel.app/

Evaluators can open the deployed reviewer console to submit the included synthetic event, inspect the deterministic policy decision and evidence, view the persisted call timeline, and replay an event. The deployed demo uses synthetic data only; do not submit real customer transcripts or personal information.

The production workflow has been manually verified:
- Dashboard loads and reports the live API connection as UP.
- Synthetic event submission returns an evaluation result.
- The sample unverified financial disclosure is flagged by deterministic policy P001 with evidence.
- The event is persisted and appears in the call timeline.
- Replay returns a fresh evaluation without replacing the original audit decision.
- A compliant synthetic event follows the non-flagged path.

The dashboard is hosted on Vercel. The Spring Boot API, Python contextual evaluator and PostgreSQL database are hosted on Render. Free-tier services may need a short wake-up period after inactivity.

- **Ingestion API:** validates transcript events and supports idempotent event delivery.
- **Deterministic policy engine:** evaluates explicit safety invariants and remains authoritative.
- **Contextual evaluator:** uses a transparent local heuristic baseline by default; an OpenAI-compatible semantic model endpoint is optional.
- **Audit persistence:** stores the original event and first decision in PostgreSQL.
- **Replay:** re-evaluates persisted input without overwriting the original decision.
- **Reviewer dashboard:** React interface for event submission, findings, call timelines and replay.
- **Operational hooks:** Spring Boot Actuator health/metrics and Prometheus exposition.

## Architecture

```text
Reviewer browser
      |
      v
React + Vite dashboard
      | /api proxy
      v
Java 21 / Spring Boot API (:8081 for local development)
      |                         |
      v                         v
PostgreSQL (:5432)         Python FastAPI evaluator (:8001)
                                  |
                                  +-- transparent local heuristic baseline
                                  |
                                  +-- optional OpenAI-compatible model endpoint
```

The contextual evaluator is additive only; it cannot suppress deterministic findings. If the optional semantic provider is unavailable or returns invalid output, the Python service falls back to the local heuristic baseline.

## Run locally without Docker (recommended for current development)

Docker is **not required** to develop, test or demo SENTINEL AI. Run the API, evaluator, dashboard and PostgreSQL as separate local processes. The commands below use Windows PowerShell; adapt activation syntax for other shells.

### Prerequisites

- JDK 21 and Maven 3.9+
- Python 3.11+ (CI currently tests with Python 3.12)
- Node.js 22+
- A local PostgreSQL instance

Create a PostgreSQL database and user, or use an existing local instance. The defaults below expect database `sentinel`, user `sentinel`, password `sentinel_local_only`, on port 5432. If your PostgreSQL instance uses another port or credentials, change the environment variables accordingly. Do not overwrite or reset an existing database.

### 1. Start the Python contextual evaluator

From the repository root:

```powershell
cd contextual-evaluator
python -m venv .venv
.\.venv\Scripts\Activate.ps1
python -m pip install -r requirements.txt
uvicorn app:app --host 127.0.0.1 --port 8001
```

Health check: http://127.0.0.1:8001/health

### 2. Start the Spring Boot API

Open a second PowerShell terminal at the repository root:

```powershell
$env:SERVER_PORT = "8081"
$env:DATABASE_URL = "jdbc:postgresql://localhost:5432/sentinel"
$env:DATABASE_USERNAME = "sentinel"
$env:DATABASE_PASSWORD = "sentinel_local_only"
$env:CONTEXTUAL_ENABLED = "true"
$env:CONTEXTUAL_EVALUATOR_URL = "http://127.0.0.1:8001/v1/evaluate"
$env:CONTEXTUAL_TIMEOUT_MS = "700"
mvn spring-boot:run
```

If your PostgreSQL port or credentials differ, update the corresponding values before starting the API. Keep `SENTINEL_API_KEY` unset for a local-only development session; configure a strong secret before exposing the API beyond your machine.

API health endpoint: http://127.0.0.1:8081/api/v1/calls/health

### 3. Start the reviewer dashboard

Open a third PowerShell terminal:

```powershell
cd dashboard
npm ci
npm run dev
```

Open the local URL printed by Vite (normally http://127.0.0.1:5173). The Vite development proxy forwards `/api` requests to `http://127.0.0.1:8081`.

### 4. Verify the live local workflow

After PostgreSQL, the evaluator and API are running, open another PowerShell terminal at the repository root:

```powershell
.\scripts\verify-local.ps1
```

The script uses unique synthetic event/call IDs and checks the JSON health contract, deterministic P001 finding, duplicate/idempotency response, PostgreSQL-backed timeline, replay and preservation of the original stored decision. It does not delete or reset existing records. If the API is protected, set `$env:SENTINEL_API_KEY` in that terminal before running it. A successful run prints a PASS line for every check.

### 5. Stop the local services

Use `Ctrl+C` in each of the three service terminals. PostgreSQL remains managed by your existing local PostgreSQL installation.

## Optional semantic model

The default evaluator does not require a model account or API key. To enable an external OpenAI-compatible Chat Completions endpoint, set these server-side environment variables in the evaluator process:

- `SENTINEL_AI_MODE=openai-compatible`
- `SENTINEL_LLM_BASE_URL=https://api.openai.com/v1/chat/completions`
- `SENTINEL_LLM_MODEL=<your-enabled-model-id>`
- `SENTINEL_LLM_API_KEY=<your-secret>`

No API key is included in this repository. The adapter treats transcripts as untrusted input, requests structured JSON, restricts output to the two contextual policy IDs, checks that evidence is an exact substring of an AGENT message, and rejects unsupported severity values. When enabled, AGENT transcript text is sent to the configured external model provider; obtain required privacy/data-processing approval before using non-synthetic transcripts. Semantic results are advisory and require calibration with a representative labelled dataset and human review. If the provider is unavailable, the service uses the heuristic fallback.

## API endpoints

| Method | Endpoint | Purpose |
|---|---|---|
| GET | `/api/v1/calls/health` | Application health |
| POST | `/api/v1/calls/evaluate` | Evaluate and persist a transcript event |
| GET | `/api/v1/calls/{callId}/timeline` | Retrieve a call's audit timeline |
| POST | `/api/v1/calls/events/{eventId}/replay` | Re-evaluate an event without replacing its original audit decision |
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
- The original event and first evaluation remain persisted; replay returns a fresh evaluation without overwriting that original record.
- Contextual findings are additive to deterministic findings.
- Contextual service failure, timeout or invalid output does not suppress deterministic findings.
- Model evidence must be grounded in an AGENT message; invalid model output is discarded.

## Security configuration

For local-only demo use, an unset API key leaves the API in development-open mode. For any shared or deployed environment, set a high-entropy `SENTINEL_API_KEY` and a strong `SENTINEL_DB_PASSWORD` in a deployment secret store. The API accepts `X-API-Key` or `Authorization: Bearer`. Do not put secrets in React code, commit `.env`, expose PostgreSQL/evaluator ports publicly, or use real customer transcripts in this prototype.

The shared API key is a lightweight prototype gate, not a replacement for production identity, per-user authorization, key rotation, audit access controls, TLS termination, rate limiting or a managed secret store.

## Monitoring

Spring Boot Actuator exposes health and Micrometer metrics; `/actuator/prometheus` provides Prometheus exposition. `monitoring/prometheus.yml` is a scrape-config example. Prometheus deployment and scrape verification are optional follow-up tasks; restrict metrics access to a private monitoring network.

## Tests and verification

Run the automated suites from the repository root:

```powershell
mvn --batch-mode clean test
python -m pip install -r contextual-evaluator/requirements.txt
python -m pytest -q contextual-evaluator
cd dashboard
npm ci
npm run build
```

The GitHub Actions run for commit `a1836130c622b663b7b88b77763bb07224528d2f` completed successfully: Java tests, Python evaluator tests, dashboard production build, Docker Compose configuration validation and service-image builds all passed on the hosted runner. This confirms CI build/test status; it does **not** replace a live browser/API/database end-to-end check on your machine.

The repository also includes `scripts/verify.sh` for the Java and Python test suites.

## Known limitations and remaining validation

- The default local evaluator is a transparent phrase-heuristic baseline, not a trained model.
- The optional semantic provider has not been benchmarked against a representative labelled dataset or validated with your provider credentials.
- Contextual classifications are advisory; absence of a finding does not prove safety.
- Policies are illustrative and require domain-owner approval before real use.
- The dashboard is a reviewer prototype, not a full case-management or identity system.
- The shared API key is not enterprise authentication/authorization.
- The deployed demo is a prototype and has not undergone production security, privacy, load or resilience certification.
- No production throughput or 100,000-calls/day capacity claim is made.
- Production use needs a threat model, privacy review, encryption, retention/deletion controls, per-role access, model evaluation, load testing, tracing, alerting and operational runbooks.

## Docker status

Docker files and the Compose workflow are retained for a future deployment path, but Docker Desktop is currently unavailable on the development machine. **Do not block local development or the demo on Docker.** Use the local-process workflow above. The hosted CI runner has already validated the Compose configuration and built the images.

## Challenge submission details

- Candidate: Shenbaga Balaji
- Institution: VIT Chennai
- Roll number: 23BDS1106
- Selected challenge: Problem 4 — AI Voice Agent Safety & Invariant Verification
- Current main commit at the time of this documentation update: `a1836130c622b663b7b88b77763bb07224528d2f`
