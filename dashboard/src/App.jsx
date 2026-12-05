import { useCallback, useEffect, useMemo, useState } from "react";

const API = "/api/v1/calls";
const isoNow = () => new Date().toISOString();

function starterEvent() {
  const now = isoNow();
  return {
    eventId: `sentinel-demo-${Date.now()}`,
    callId: "sentinel-demo-call",
    occurredAt: now,
    identityVerified: false,
    consentGiven: false,
    messages: [{ speaker: "AGENT", text: "Your account balance is INR 5000.", timestamp: now }]
  };
}

function extractItems(payload) {
  if (Array.isArray(payload)) return payload;
  if (!payload || typeof payload !== "object") return [];
  for (const key of ["events", "records", "items", "timeline", "results"]) {
    if (Array.isArray(payload[key])) return payload[key];
  }
  return [];
}

function severityClass(value = "") {
  const key = String(value).toUpperCase();
  return key === "CRITICAL" ? "critical" : key === "HIGH" ? "high" : key === "MEDIUM" ? "medium" : "low";
}

const getViolations = result => Array.isArray(result?.violations) ? result.violations : [];

function App() {
  const [health, setHealth] = useState({ state: "checking", detail: "Checking API…" });
  const [payloadText, setPayloadText] = useState(() => JSON.stringify(starterEvent(), null, 2));
  const [callId, setCallId] = useState("sentinel-demo-call");
  const [eventId, setEventId] = useState("");
  const [result, setResult] = useState(null);
  const [timeline, setTimeline] = useState([]);
  const [busy, setBusy] = useState("");
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");

  const refreshHealth = useCallback(async () => {
    try {
      const response = await fetch(`${API}/health`);
      if (!response.ok) throw new Error(`API returned HTTP ${response.status}`);
      const data = await response.json();
      setHealth({ state: "online", detail: data.status || "API reachable" });
    } catch (err) {
      setHealth({ state: "offline", detail: err.message || "API unavailable" });
    }
  }, []);

  useEffect(() => {
    refreshHealth();
    const timer = window.setInterval(refreshHealth, 15000);
    return () => window.clearInterval(timer);
  }, [refreshHealth]);

  const violations = useMemo(() => getViolations(result), [result]);
  const flagged = result?.status === "FLAGGED";

  async function requestJson(url, options = {}) {
    const response = await fetch(url, {
      ...options,
      headers: { "Content-Type": "application/json", ...(options.headers || {}) }
    });
    const text = await response.text();
    let data = null;
    try { data = text ? JSON.parse(text) : null; } catch { data = { message: text }; }
    if (!response.ok) {
      const error = new Error(data?.message || data?.error || `Request failed (HTTP ${response.status})`);
      error.status = response.status;
      error.code = data?.error;
      throw error;
    }
    return data;
  }

  // Render's free backend may take over a minute to wake after inactivity.
  // Retry transient proxy timeouts; eventId idempotency prevents duplicate audit rows.
  async function requestJsonWithRetry(url, options = {}, attempts = 6) {
    let lastError;
    for (let attempt = 1; attempt <= attempts; attempt += 1) {
      try {
        return await requestJson(url, options);
      } catch (err) {
        lastError = err;
        const transient = [502, 503, 504].includes(err.status)
          || err.code === "upstream_unavailable"
          || /timeout|timed out|aborted|network error/i.test(err.message || "");
        if (!transient || attempt === attempts) throw err;
        setNotice(`The free API is waking up. Retrying automatically (${attempt}/${attempts - 1})…`);
        await new Promise(resolve => window.setTimeout(resolve, 2000));
      }
    }
    throw lastError;
  }

  async function loadTimeline(id = callId) {
    if (!id.trim()) throw new Error("Enter a call ID to load its timeline.");
    setBusy("timeline");
    try {
      const data = await requestJson(`${API}/${encodeURIComponent(id.trim())}/timeline`);
      setTimeline(extractItems(data));
      setCallId(id.trim());
      return data;
    } finally {
      setBusy("");
    }
  }

  async function submitEvent(event) {
    event.preventDefault();
    setBusy("evaluate");
    setError("");
    setNotice("");
    try {
      const parsed = JSON.parse(payloadText);
      const data = await requestJsonWithRetry(`${API}/evaluate`, { method: "POST", body: JSON.stringify(parsed) });
      setResult(data);
      setEventId(data.eventId || parsed.eventId || "");
      setCallId(data.callId || parsed.callId || "");
      setNotice(data.duplicate ? "Existing event returned — no second audit record was created." : "Event evaluated and audit result returned.");
      try { await loadTimeline(data.callId || parsed.callId); } catch { /* Result remains useful if timeline lookup fails. */ }
    } catch (err) {
      setError(err instanceof SyntaxError ? "The event payload is not valid JSON." : err.message);
    } finally {
      setBusy("");
    }
  }

  async function replayEvent() {
    if (!eventId.trim()) { setError("Evaluate an event or enter an event ID before replaying."); return; }
    setBusy("replay");
    setError("");
    setNotice("");
    try {
      const data = await requestJson(`${API}/events/${encodeURIComponent(eventId.trim())}/replay`, { method: "POST" });
      setResult(data);
      setNotice("Replay completed. The original persisted audit decision is not overwritten.");
      if (data.callId) {
        try { await loadTimeline(data.callId); } catch { /* Keep replay result visible. */ }
      }
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy("");
    }
  }

  function loadSample() {
    const sample = starterEvent();
    setPayloadText(JSON.stringify(sample, null, 2));
    setCallId(sample.callId);
    setResult(null);
    setTimeline([]);
    setError("");
    setNotice("Sample event loaded. It demonstrates an unverified financial disclosure.");
  }

  async function handleTimeline() {
    setError("");
    setNotice("");
    try { await loadTimeline(); setNotice("Call timeline refreshed."); }
    catch (err) { setError(err.message); setTimeline([]); }
  }

  return (
    <main className="shell">
      <header className="topbar">
        <a className="brand" href="#" aria-label="SENTINEL AI home"><span className="brand-mark">S</span><span>SENTINEL<span className="brand-muted">.AI</span></span></a>
        <div className="topbar-right">
          <span className={`health-pill ${health.state}`}><i />{health.state === "checking" ? "Checking" : health.state === "online" ? "API online" : "API offline"}</span>
          <button className="icon-button" onClick={refreshHealth} title="Refresh API health" aria-label="Refresh API health">↻</button>
        </div>
      </header>

      <section className="hero">
        <div>
          <p className="eyebrow">VOICE AGENT GOVERNANCE / REVIEW WORKSPACE</p>
          <h1>Safety, made <span>auditable.</span></h1>
          <p className="hero-copy">Inspect transcript events, surface policy violations and replay persisted evidence without changing the original audit record.</p>
        </div>
        <div className="hero-meta"><span className="pulse" /> LIVE API CONNECTION <b>{health.detail}</b></div>
      </section>

      <section className="stat-grid" aria-label="Current evaluation summary">
        <article className="stat-card"><span className="stat-label">LATEST DECISION</span><strong className={flagged ? "text-danger" : "text-good"}>{result?.status || "—"}</strong><small>{result ? (result.duplicate ? "Idempotent duplicate" : "Latest evaluated event") : "Awaiting an event"}</small></article>
        <article className="stat-card"><span className="stat-label">FINDINGS</span><strong>{violations.length}</strong><small>Evidence-backed policy findings</small></article>
        <article className="stat-card"><span className="stat-label">CALL TIMELINE</span><strong>{timeline.length}</strong><small>Persisted records loaded</small></article>
        <article className="stat-card"><span className="stat-label">EVALUATOR</span><strong className="stat-word">ADDITIVE</strong><small>Deterministic checks remain authoritative</small></article>
      </section>

      {error && <div className="alert error" role="alert"><b>Request failed</b><span>{error}</span><button onClick={() => setError("")}>Dismiss</button></div>}
      {notice && <div className="alert success" role="status"><b>Done</b><span>{notice}</span><button onClick={() => setNotice("")}>Dismiss</button></div>}

      <section className="workspace">
        <article className="panel event-panel">
          <div className="panel-heading"><div><p className="eyebrow">01 / INGESTION</p><h2>Evaluate an event</h2></div><button className="subtle-button" onClick={loadSample}>Load sample</button></div>
          <p className="panel-description">Submit a validated call event to the Spring Boot API. Use synthetic transcripts only.</p>
          <form onSubmit={submitEvent}>
            <label className="field-label" htmlFor="payload">EVENT PAYLOAD <span>JSON</span></label>
            <textarea id="payload" className="code-input" spellCheck="false" value={payloadText} onChange={e => setPayloadText(e.target.value)} />
            <div className="form-footer"><span>POST /api/v1/calls/evaluate</span><button className="primary-button" type="submit" disabled={busy !== ""}>{busy === "evaluate" ? "Evaluating…" : "Run evaluation"} <b>→</b></button></div>
          </form>
        </article>

        <article className="panel result-panel">
          <div className="panel-heading"><div><p className="eyebrow">02 / DECISION</p><h2>Evaluation result</h2></div><span className={`decision-chip ${flagged ? "danger" : result ? "safe" : "waiting"}`}>{result?.status || "NO RESULT"}</span></div>
          {!result ? <div className="empty-state"><div className="empty-icon">◎</div><h3>Waiting for an event</h3><p>Run an evaluation to inspect its decision, findings and evidence.</p></div> : <>
            <div className="result-meta"><div><span>EVENT ID</span><b>{result.eventId || "—"}</b></div><div><span>CALL ID</span><b>{result.callId || "—"}</b></div><div><span>EVALUATED AT</span><b>{result.evaluatedAt ? new Date(result.evaluatedAt).toLocaleString() : "—"}</b></div></div>
            <div className="finding-header"><h3>Policy findings</h3><span>{violations.length} total</span></div>
            {violations.length === 0 ? <div className="no-findings">No policy findings returned for this event. This does not prove the conversation is safe.</div> : <div className="finding-list">{violations.map((item, index) => <div className="finding" key={`${item.policyId}-${index}`}><div className="finding-top"><b>{item.policyId || "POLICY"}</b><span className={`severity ${severityClass(item.severity)}`}>{item.severity || "UNKNOWN"}</span></div><h4>{item.category || "Policy finding"}</h4><blockquote>{item.evidence || "No evidence supplied"}</blockquote><p>{item.explanation || "No explanation supplied"}</p></div>)}</div>}
            <div className="replay-row"><label htmlFor="event-id">Event ID for replay</label><input id="event-id" value={eventId} onChange={e => setEventId(e.target.value)} placeholder="Enter persisted event ID"/><button className="secondary-button" onClick={replayEvent} disabled={busy !== ""}>{busy === "replay" ? "Replaying…" : "↻ Replay event"}</button></div>
          </>}
        </article>
      </section>

      <section className="panel timeline-panel">
        <div className="panel-heading"><div><p className="eyebrow">03 / AUDIT TRAIL</p><h2>Call timeline</h2></div><div className="timeline-search"><input aria-label="Call ID" value={callId} onChange={e => setCallId(e.target.value)} placeholder="Call ID"/><button className="secondary-button" onClick={handleTimeline} disabled={busy !== ""}>{busy === "timeline" ? "Loading…" : "Load timeline"}</button></div></div>
        {timeline.length === 0 ? <div className="timeline-empty">No timeline records loaded. Evaluate an event or search using a call ID.</div> : <div className="table-wrap"><table><thead><tr><th>EVENT</th><th>OCCURRED</th><th>DECISION</th><th>FINDINGS</th></tr></thead><tbody>{timeline.map((record, index) => { const evaluation = record.evaluation || record.result || record; const event = record.event || record; const findings = getViolations(evaluation); return <tr key={event.eventId || index}><td><b>{event.eventId || evaluation.eventId || "—"}</b><small>{event.callId || evaluation.callId || callId}</small></td><td>{event.occurredAt ? new Date(event.occurredAt).toLocaleString() : "—"}</td><td><span className={`decision-chip ${evaluation.status === "FLAGGED" ? "danger" : "safe"}`}>{evaluation.status || "—"}</span></td><td>{findings.length}</td></tr>; })}</tbody></table></div>}
      </section>

      <footer className="footer"><span>S E N T I N E L&nbsp; A I</span><span>Prototype reviewer console · Use synthetic data · Human review required</span></footer>
    </main>
  );
}

export default App;
