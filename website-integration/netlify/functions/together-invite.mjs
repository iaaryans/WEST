const origin = "https://westapp.netlify.app";
const title = "WEST Together";
const description = "Join a listening session on WEST. Listen together, in sync.";
export default async function handler(req) {
  const path = new URL(req.url).pathname;
  const match = /^\/join\/(legacy\/)?([A-Za-z0-9]{6})\/?$/.exec(path);
  if (!match) return new Response("Invalid room link", {status:404});
  const legacy = Boolean(match[1]), code = match[2].toUpperCase();
  if (!legacy && !/^[A-HJ-NP-Z2-9]{6}$/.test(code)) return new Response("Invalid room link", {status:404});
  const canonical = origin + "/join/" + (legacy ? "legacy/" : "") + code;
  const image = origin + "/west-together-logo.png";
  const html = `<!doctype html><html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>${title}</title><meta name="description" content="${description}"><meta property="og:type" content="website"><meta property="og:site_name" content="WEST"><meta property="og:title" content="${title}"><meta property="og:description" content="${description}"><meta property="og:url" content="${canonical}"><meta property="og:image" content="${image}"><meta property="og:image:alt" content="WEST official logo"><meta name="twitter:card" content="summary"><meta name="robots" content="noindex,nofollow"><style>body{font:16px system-ui;background:#101015;color:white;max-width:480px;margin:60px auto;padding:24px;text-align:center}img{width:96px;height:96px;object-fit:contain}a{display:block;padding:16px;margin:12px 0;border-radius:14px;background:#292932;color:white;text-decoration:none}a:first-of-type{background:#c92145}strong{letter-spacing:3px}</style></head><body><img src="/west-together-logo.png" alt="WEST"><h1>WEST Together</h1><p>${description}</p><p>Room code: <strong>${legacy ? "LEGACY-" : ""}${code}</strong></p><a href="/">Get WEST</a><p>Already installed? Open WEST → Together and enter the room code.</p></body></html>`;
  return new Response(req.method === "HEAD" ? null : html,{headers:{"content-type":"text/html; charset=utf-8","cache-control":"public, max-age=60","x-content-type-options":"nosniff","referrer-policy":"no-referrer","content-security-policy":"default-src 'none'; img-src 'self'; style-src 'unsafe-inline'; base-uri 'none'; frame-ancestors 'none'"}});
}
export const config = {path:["/join/:code","/join/legacy/:code"],method:["GET","HEAD"]};
