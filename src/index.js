const BASE = "https://ds-game-store-web.dsgamestoreworkersdev.workers.dev";

const urls = [
  "/",
  "/apk-center.html",
  "/console-homebrew.html",
  "/homebrew-catalog.html",
  "/ps4-hen-webkit.html",
  "/teknisi-guide.html",
  "/hardware-diagnostics.html",
  "/solusi-masalah-playstation.html"
];

function sitemapXml() {
  const entries = urls.map(path => `  <url><loc>${BASE}${path}</loc></url>`).join("\n");
  return [
    '<?xml version="1.0" encoding="UTF-8"?>',
    '<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">',
    entries,
    '</urlset>',
    ''
  ].join("\n");
}

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    const path = url.pathname.replace(/\\/+$/, "") || "/";

    if (request.method !== "GET" && request.method !== "HEAD") {
      return new Response("Method Not Allowed", {
        status: 405,
        headers: { "Allow": "GET, HEAD" }
      });
    }

    if (path === "/sitemap.xml" || path === "/google-sitemap.xml" || path === "/ds-game-sitemap.xml") {
      return new Response(request.method === "HEAD" ? null : sitemapXml(), {
        status: 200,
        headers: {
          "Content-Type": "text/xml; charset=UTF-8",
          "Cache-Control": "no-store, no-cache, must-revalidate",
          "X-Content-Type-Options": "nosniff"
        }
      });
    }

    if (path === "/robots.txt") {
      const body = `User-agent: *\nAllow: /\nSitemap: ${BASE}/google-sitemap.xml\n`;
      return new Response(request.method === "HEAD" ? null : body, {
        status: 200,
        headers: {
          "Content-Type": "text/plain; charset=UTF-8",
          "Cache-Control": "no-store, no-cache, must-revalidate",
          "X-Content-Type-Options": "nosniff"
        }
      });
    }

    return env.ASSETS.fetch(request);
  }
};
