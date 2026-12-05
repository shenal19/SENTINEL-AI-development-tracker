export default async function handler(req, res) {
  const base = process.env.SENTINEL_API_URL;
  const key = process.env.SENTINEL_API_KEY;
  if (!base || !key) return res.status(503).json({ error: "proxy_not_configured" });

  const raw = req.query?.path;
  const suffix = Array.isArray(raw) ? raw.join("/") : String(raw || "");
  const path = suffix.startsWith("/") ? suffix : "/" + suffix;
  if (!path.startsWith("/v1/calls/")) return res.status(404).json({ error: "route_not_allowed" });

  const incoming = new URL(req.url || "/", "https://vercel-proxy.invalid");
  const target = new URL("/api" + path + incoming.search, base);
  const method = (req.method || "GET").toUpperCase();
  const headers = {
    "Content-Type": req.headers["content-type"] || "application/json",
    "X-API-Key": key
  };
  try {
    const body = ["GET", "HEAD"].includes(method)
      ? undefined
      : (typeof req.body === "string" ? req.body : JSON.stringify(req.body ?? {}));
    const upstream = await fetch(target, {
      method, headers, body, signal: AbortSignal.timeout(25000)
    });
    const contentType = upstream.headers.get("content-type");
    if (contentType) res.setHeader("Content-Type", contentType);
    res.setHeader("Cache-Control", "no-store");
    const payload = await upstream.arrayBuffer();
    return res.status(upstream.status).send(Buffer.from(payload));
  } catch (error) {
    return res.status(502).json({ error: "upstream_unavailable", message: error?.message || "Network error" });
  }
}
