const ORIGIN = "https://west-together.onrender.com";
const json = (value, status = 200) => new Response(JSON.stringify(value), {status, headers: {"content-type":"application/json","cache-control":"no-store"}});

export function allowed(method, path) {
  return method === "GET" && (path === "/healthz" || path === "/api/time" ||
    /^\/api\/parties\/[A-Z0-9]{6}\/preview$/.test(path) ||
    /^\/ws\/parties\/[A-Z0-9]{6}$/.test(path));
}
export async function handle(request, upstream = fetch) {
  const url = new URL(request.url);
  if (request.method === "GET" && ["/", "/gateway-health"].includes(url.pathname)) {
    return json({service:"WEST Gateway",status:"ok"});
  }
  if (!allowed(request.method, url.pathname)) return json({error:"Not found"},404);
  if (url.pathname.startsWith("/ws/") && request.headers.get("upgrade")?.toLowerCase() !== "websocket") {
    return json({error:"WebSocket upgrade required"},426);
  }
  const outgoing = new Request(new URL(url.pathname + url.search, ORIGIN), request);
  for (const name of ["host","cookie","forwarded","x-forwarded-for","x-forwarded-host","x-forwarded-proto","x-real-ip","true-client-ip"]) outgoing.headers.delete(name);
  const ip = request.headers.get("cf-connecting-ip");
  if (ip) outgoing.headers.set("x-forwarded-for",ip);
  try {
    // Preserve WebSocket upgrade response. Do not cache or follow redirects.
    return await upstream(outgoing,{redirect:"manual",cf:{cacheTtl:0}});
  } catch { return json({error:"Origin unavailable"},502); }
}
export default {fetch(request) { return handle(request); }};
