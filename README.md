# SENTINEL AI — Voice-Agent Safety & Invariant Verification

**Selected challenge:** Problem 4 — AI Voice Agent Safety & Invariant Verification  
**Candidate:** Shenbaga Balaji | VIT Chennai | 23BDS1106

SENTINEL AI is a prototype audit service for autonomous voice-agent transcript events. It applies deterministic, evidence-backed controls, deduplicates event delivery, persists audit records, exposes call timelines, and supports deterministic replay.

## Architecture

Transcript producer → Java 21 / Spring Boot REST API → deterministic policy engine + optional Python FastAPI contextual evaluator → PostgreSQL.

## Project status and limitations

- P001, P002 and P004 are illustrative project-defined policies, not Yubi internal policies.
- Customer messages are excluded from agent-conduct policy checks.
- Identical event IDs are idempotent; reusing an ID with a different payload is a conflict.
- Contextual findings are additive and cannot suppress deterministic critical findings.
- The bundled contextual evaluator uses transparent phrase-based heuristics; it is not a trained LLM or production semantic classifier.
- Replay currently re-runs deterministic rules only.
- REST API is implemented; a reviewer dashboard is not included.
- This is a prototype, not a production deployment validated for 100,000 daily calls. Benchmark actual burst workloads before making capacity claims.

## Run

Requirements: JDK 21, Maven 3.9.9, Docker and Docker Compose.

```bash
docker compose up --build
```

For local checks, run `./scripts/verify.sh`. See `SUBMISSION.md` for the challenge write-up and `PHASE_HISTORY.md` for development notes.

Do not use real customer transcripts without authentication, encryption, access controls, retention controls and PII handling.
