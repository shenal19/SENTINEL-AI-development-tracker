export default async function handler(req, res) {
  const base = process.env.SENTINEL_API_URL;
  const key = process.env.SENTINEL_API_KEY;
  if (!base || !key) {
    return res.status(503).json({ error: "proxy_not_configured" });
  }

  // Normalize both the full URL path and Vercel's catch-all suffix.
  const incoming = new URL(req.url || "/", "https://vercel-proxy.invalid");
  let path = incoming.pathname;
  if (!path.startsWith("/api/")) {
    const suffix = Array.isArray(req.query?.path)
      ? req.query.path.join("/")
      : (typeof req.query?.path === "string" ? req.query.path : "");
    if (suffix) path = "/api/" + suffix.replace(/^\/+/, "");
  }

  if (!path.startsWith("/api/v1/calls/")) {
    return res.status(404).json({ error: "route_not_allowed", path });
  }

  const target = new URL(path + incoming.search, base);
  const headers = {
    "Content-Type": req.headers["content-type"] || "application/json",
    "X-API-Key": key
  };

  try {
    const method = (req.method || "GET").toUpperCase();
    const body = ["GET", "HEAD"].includes(method)
      ? undefined
      : (typeof req.body === "string" ? req.body : JSON.stringify(req.body ?? {}));
    const upstream = await fetch(target, {
      method,
      headers,
      body,
      signal: AbortSignal.timeout(25000)
    });
    const contentType = upstream.headers.get("content-type");
    if (contentType) res.setHeader("Content-Type", contentType);
    res.setHeader("Cache-Control", "no-store");
    const payload = await upstream.arrayBuffer();
    return res.status(upstream.status).send(Buffer.from(payload));
  } catch {
    return res.status(502).json({ error: "upstream_unavailable" });
  }
}
