# SENTINEL AI Reviewer Dashboard

React + Vite reviewer console for the SENTINEL Spring Boot API.

## Run locally

1. Start the Java API on port 8081 (or change the proxy target in `vite.config.js`).
2. In this directory run:

```bash
npm install
npm run dev
```

3. Open the local URL printed by Vite (normally http://127.0.0.1:5173).

The Vite development server proxies `/api` to `http://127.0.0.1:8081`, avoiding browser CORS configuration during local development. Override the target with `SENTINEL_API_PROXY`.

## Features

- API health indicator
- Submit/edit a JSON transcript event
- Inspect status, policy IDs, severity, evidence and explanation
- Load a persisted call timeline
- Replay an event without overwriting the original audit record

Use synthetic data only. The dashboard is a reviewer interface, not an authentication boundary. Do not expose it publicly or submit real customer transcripts without production access controls.
