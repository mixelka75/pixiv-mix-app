/** Proxies only Pixiv API/image hosts. Session cookies are never sent to images. */
export interface Env {
  PIXMIX_TOKEN?: string;
  ALLOWED_ORIGIN: string;
}

const PIXIV_HOST = "www.pixiv.net";
const IMG_HOST = "i.pximg.net";
const ALLOWED_HEADERS = [
  "Content-Type", "Accept", "Accept-Language", "User-Agent", "X-Pixmix-Token",
  "X-Pixmix-Cookie", "X-CSRF-Token", "Range", "If-None-Match", "If-Modified-Since",
  "Cache-Control", "Sec-Fetch-Site", "Sec-Fetch-Mode", "Sec-Fetch-Dest",
];
const ALLOWED_HEADER_NAMES = new Set(ALLOWED_HEADERS.map((name) => name.toLowerCase()));
const UPSTREAM_HEADERS = new Set([
  "accept", "accept-language", "content-type", "user-agent", "range",
  "if-none-match", "if-modified-since", "cache-control",
]);

export default {
  async fetch(req: Request, env: Env): Promise<Response> {
    const url = new URL(req.url);
    const origin = req.headers.get("Origin");
    const allow = env.ALLOWED_ORIGIN || "";
    if (origin && allow !== "*" && origin !== allow) {
      return new Response("forbidden origin", { status: 403 });
    }

    if (req.method === "OPTIONS") {
      const method = req.headers.get("Access-Control-Request-Method");
      const headers = req.headers.get("Access-Control-Request-Headers") || "";
      if (!method || !["GET", "HEAD", "POST"].includes(method.toUpperCase()) ||
          headers.split(",").some((name) => name.trim() && !ALLOWED_HEADER_NAMES.has(name.trim().toLowerCase()))) {
        return cors(new Response("unsupported preflight", { status: 400 }), env, req);
      }
      return cors(new Response(null, { status: 204 }), env, req);
    }

    if (!["GET", "HEAD", "POST"].includes(req.method)) {
      return cors(new Response("method not allowed", { status: 405, headers: { Allow: "GET, HEAD, POST, OPTIONS" } }), env, req);
    }
    if (url.pathname === "/" || url.pathname === "/health") {
      return cors(new Response(req.method === "HEAD" ? null : "pixmix-proxy ok", { status: 200 }), env, req);
    }

    // Missing configuration must never turn the proxy into an unauthenticated relay.
    if (!env.PIXMIX_TOKEN?.trim()) {
      return cors(new Response("proxy authentication is not configured", { status: 503 }), env, req);
    }
    if (req.headers.get("X-Pixmix-Token") !== env.PIXMIX_TOKEN) {
      return cors(new Response("forbidden", { status: 403 }), env, req);
    }

    let upstream: URL;
    let isPixiv: boolean;
    if (url.pathname.startsWith("/pixiv/")) {
      isPixiv = true;
      upstream = new URL(`https://${PIXIV_HOST}${url.pathname.slice("/pixiv".length)}${url.search}`);
    } else if (url.pathname.startsWith("/img/")) {
      isPixiv = false;
      upstream = new URL(`https://${IMG_HOST}${url.pathname.slice("/img".length)}${url.search}`);
      if (req.method === "POST") {
        return cors(new Response("method not allowed", { status: 405, headers: { Allow: "GET, HEAD, OPTIONS" } }), env, req);
      }
    } else {
      return cors(new Response("not found", { status: 404 }), env, req);
    }

    const upstreamHeaders = new Headers();
    req.headers.forEach((value, name) => {
      if (UPSTREAM_HEADERS.has(name.toLowerCase())) upstreamHeaders.set(name, value);
    });
    upstreamHeaders.set("Referer", `https://${PIXIV_HOST}/`);
    if (!upstreamHeaders.has("User-Agent")) {
      upstreamHeaders.set("User-Agent", "Mozilla/5.0 (compatible; PixMix/0.2)");
    }
    if (isPixiv) {
      if (req.method === "POST") upstreamHeaders.set("Origin", "https://" + PIXIV_HOST);
      const cookie = req.headers.get("X-Pixmix-Cookie") ?? req.headers.get("Cookie");
      if (cookie) upstreamHeaders.set("Cookie", cookie);
      const csrf = req.headers.get("X-CSRF-Token");
      if (csrf) upstreamHeaders.set("X-CSRF-Token", csrf);
    }

    const init: RequestInit = {
      method: req.method,
      headers: upstreamHeaders,
      redirect: "manual",
    };
    if (req.method !== "GET" && req.method !== "HEAD") init.body = req.body;

    let upstreamRes: Response;
    try {
      upstreamRes = await fetch(upstream.toString(), init);
    } catch {
      return cors(new Response("upstream fetch failed", { status: 502 }), env, req);
    }

    const respHeaders = new Headers(upstreamRes.headers);
    respHeaders.delete("Set-Cookie");
    respHeaders.delete("X-Pixmix-Set-Cookie");
    if (isPixiv) {
      // Workers preserves Set-Cookie individually via getAll; Node's Fetch uses
      // getSetCookie. JSON avoids corrupting Expires commas or multiple cookies.
      const headers = upstreamRes.headers as Headers & { getSetCookie?: () => string[]; getAll?: (name: string) => string[] };
      const setCookies = typeof headers.getSetCookie === "function"
        ? headers.getSetCookie()
        : headers.getAll?.("Set-Cookie") ?? [];
      if (setCookies.length) respHeaders.set("X-Pixmix-Set-Cookie", JSON.stringify(setCookies));
      // Authenticated API responses must not be retained by shared HTTP caches.
      respHeaders.set("Cache-Control", "private, no-store");
    }
    // Keep redirects inside the proxy so an HTTP client cannot forward the proxy
    // token to the canonical upstream or an unrelated redirect destination.
    const location = respHeaders.get("Location");
    if (location) {
      const target = new URL(location, upstream);
      const prefix = target.hostname === PIXIV_HOST ? "pixiv" : target.hostname === IMG_HOST ? "img" : null;
      if (target.protocol === "https:" && prefix) {
        respHeaders.set("Location", `${url.origin}/${prefix}${target.pathname}${target.search}${target.hash}`);
      } else {
        respHeaders.delete("Location");
      }
    }

    return cors(new Response(req.method === "HEAD" ? null : upstreamRes.body, {
      status: upstreamRes.status,
      statusText: upstreamRes.statusText,
      headers: respHeaders,
    }), env, req);
  },
};

function cors(res: Response, env: Env, req: Request): Response {
  const headers = new Headers(res.headers);
  // Upstream CORS headers must not override the proxy's origin restriction.
  headers.delete("Access-Control-Allow-Origin");
  headers.delete("Access-Control-Allow-Credentials");
  const origin = req.headers.get("Origin");
  if (origin && (env.ALLOWED_ORIGIN === "*" || env.ALLOWED_ORIGIN === origin)) {
    headers.set("Access-Control-Allow-Origin", origin);
    headers.set("Access-Control-Allow-Credentials", "true");
  }
  headers.set("Access-Control-Allow-Methods", "GET, HEAD, POST, OPTIONS");
  headers.set("Access-Control-Allow-Headers", ALLOWED_HEADERS.join(", "));
  headers.set("Access-Control-Expose-Headers", "X-Pixmix-Set-Cookie");
  headers.set("Access-Control-Max-Age", "86400");
  const vary = new Set((headers.get("Vary") || "").split(",").map((item) => item.trim()).filter(Boolean));
  vary.add("Origin");
  vary.add("Access-Control-Request-Headers");
  headers.set("Vary", [...vary].join(", "));
  return new Response(res.body, { status: res.status, statusText: res.statusText, headers });
}
