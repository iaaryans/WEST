import { getStore } from "@netlify/blobs";
import { createHash } from "node:crypto";

const MAX_BYTES = 512 * 1024;
const ID = /^[A-Za-z0-9_-]{16}$/;
const VIDEO = /^[A-Za-z0-9_-]{11}$/;
const headers = {"cache-control":"no-store","x-content-type-options":"nosniff","referrer-policy":"no-referrer","x-robots-tag":"noindex, nofollow"};
const json = (body, status = 200) => new Response(JSON.stringify(body), {status, headers:{...headers,"content-type":"application/json; charset=utf-8"}});
const escape = value => String(value).replace(/[&<>"']/g, c => ({"&":"&amp;","<":"&lt;",">":"&gt;",'"':"&quot;","'":"&#39;"}[c]));
const optional = (value, max) => typeof value === "string" ? value.slice(0,max) : null;
function art(value) {
  try {
    if (typeof value !== "string" || value.length > 2048) return null;
    const u = new URL(value);
    return u.protocol === "https:" && !u.username && !u.password &&
      (u.hostname === "i.ytimg.com" || u.hostname === "yt3.ggpht.com" || u.hostname.endsWith(".googleusercontent.com")) ? value : null;
  } catch { return null; }
}
function validate(p) {
  if (p?.format !== "west-playlist" || p.version !== 1 || typeof p.name !== "string" ||
      !Array.isArray(p.tracks) || p.tracks.length > 10000) throw Error("Invalid playlist");
  const seen = new Set(), tracks = [];
  for (const t of p.tracks) {
    if (!t || typeof t.id !== "string" || !VIDEO.test(t.id) || typeof t.title !== "string") throw Error("Invalid track");
    if (seen.has(t.id)) continue;
    seen.add(t.id);
    tracks.push({id:t.id,title:t.title.trim().slice(0,500)||"Unknown song",
      artist:optional(t.artist,500),duration:optional(t.duration,32),artwork:art(t.artwork)});
  }
  return {format:"west-playlist",version:1,name:p.name.trim().slice(0,500)||"WEST playlist",tracks};
}
async function boundedBody(req) {
  if (Number(req.headers.get("content-length")) > MAX_BYTES) throw Error("Too large");
  const reader = req.body?.getReader();
  if (!reader) throw Error("Missing body");
  const chunks = []; let size=0;
  try {
    while (true) {
      const {value,done}=await reader.read(); if(done) break;
      size+=value.byteLength; if(size>MAX_BYTES) { await reader.cancel(); throw Error("Too large"); }
      chunks.push(Buffer.from(value));
    }
  } finally { reader.releaseLock(); }
  return Buffer.concat(chunks).toString("utf8");
}
export default async function handler(req) {
  const url = new URL(req.url);
  const page = url.pathname.startsWith("/p/");
  const store = getStore({name:"west-playlists-v1",consistency:"strong"});
  if (req.method === "POST" && !page) {
    if (!req.headers.get("content-type")?.startsWith("application/json")) return json({error:"JSON required"},415);
    let playlist;
    try { playlist = validate(JSON.parse(await boundedBody(req))); } catch { return json({error:"Invalid or oversized playlist"},400); }
    const content=JSON.stringify(playlist);
    if (Buffer.byteLength(content)>MAX_BYTES) return json({error:"Too large"},413);
    const id=createHash("sha256").update(content).digest("base64url").slice(0,16);
    await store.set(id,content);
    return json({id},201);
  }
  if (req.method !== "GET") return json({error:"Method not allowed"},405);
  const id=page ? url.pathname.slice(3) : url.searchParams.get("id");
  if (!ID.test(id||"")) return json({error:"Invalid playlist ID"},400);
  const content=await store.get(id);
  if (content===null) return json({error:"Playlist not found"},404);
  if (!page) return new Response(content,{headers:{...headers,"content-type":"application/json; charset=utf-8",
    ...(url.searchParams.get("download")==="1"?{"content-disposition":'attachment; filename="WEST-playlist.westplaylist"'}:{})}});
  const p=JSON.parse(content);
  const previewArtwork = p.tracks.map(t => art(t.artwork)).find(Boolean) || "https://westapp.netlify.app/west-together-logo.png";
  const trackCount = p.tracks.length + (p.tracks.length === 1 ? " song" : " songs");
  const html='<!doctype html><html lang="en"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><meta name="robots" content="noindex,nofollow"><title>'+escape(p.name)+' · WEST</title><meta property="og:type" content="website"><meta property="og:site_name" content="WEST"><meta property="og:title" content="'+escape(p.name)+' — WEST Playlist"><meta property="og:description" content="'+trackCount+' · Listen on WEST"><meta property="og:image" content="'+escape(previewArtwork)+'"><meta property="og:image:alt" content="WEST playlist artwork"><meta property="og:url" content="https://westapp.netlify.app/p/'+id+'"><style>body{font:16px system-ui;background:#101015;color:#fff;max-width:560px;margin:48px auto;padding:24px}a{display:block;background:#292932;color:white;padding:15px;border-radius:12px;margin:12px 0;text-decoration:none}a:first-of-type{background:#c92145}small{color:#aaa}li{margin:12px 0}</style><h2>WEST</h2><h1>'+escape(p.name)+'</h1><p>'+trackCount+' · Shared playlist</p><a href="west://share?playlist='+id+'">Open in WEST</a><a href="/">Get WEST</a><a href="/api/playlist-share?id='+id+'&amp;download=1">Download playlist file</a><small>Import the file in WEST Library → Import Playlist.</small><ol>'+p.tracks.slice(0,100).map(t=>'<li>'+escape(t.title)+(t.artist?' · '+escape(t.artist):'')+'</li>').join('')+'</ol></html>';
  return new Response(html,{headers:{...headers,"content-type":"text/html; charset=utf-8","content-security-policy":"default-src 'none'; style-src 'unsafe-inline'; base-uri 'none'; frame-ancestors 'none'"}});
}
export const config = {path:["/api/playlist-share","/p/:id"],method:["GET","POST"],rateLimit:{action:"rate_limit",aggregateBy:["ip"],windowSize:60,windowLimit:30}};
