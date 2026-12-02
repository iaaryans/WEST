import {DurableObject} from "cloudflare:workers";
import {create,join,leave,view,control,name,RoomError} from "./room.mjs";
const LIMIT=16384;
const json=(data,status=200)=>new Response(JSON.stringify(data),{status,headers:{"content-type":"application/json","cache-control":"no-store"}});
const fail=(status,error)=>json({error},status);
const hash=async v=>Array.from(new Uint8Array(await crypto.subtle.digest("SHA-256",new TextEncoder().encode(v))),b=>b.toString(16).padStart(2,"0")).join("");
const equal=(a,b)=>{if(a.length!==b.length)return false;let d=0;for(let i=0;i<a.length;i++)d|=a.charCodeAt(i)^b.charCodeAt(i);return d===0;};
async function gate(req,env){const k=env.WEST_STAGING_KEY,v=req.headers.get("x-west-staging-key");return typeof k==="string"&&k.length>=32&&!!v&&v.length<=256&&equal(await hash(k),await hash(v));}
async function body(req){if(!req.body)throw new RoomError("invalid_body");const reader=req.body.getReader(),chunks=[];let size=0;try{for(;;){const {done,value}=await reader.read();if(done)break;size+=value.byteLength;if(size>LIMIT){await reader.cancel();throw new RoomError("too_large",413);}chunks.push(value);}}finally{reader.releaseLock();}const bytes=new Uint8Array(size);let off=0;for(const c of chunks){bytes.set(c,off);off+=c.length;}try{return JSON.parse(new TextDecoder().decode(bytes));}catch{throw new RoomError("invalid_json");}}
const route=url=>/^\/v2\/rooms\/([a-f0-9]{32})(?:\/(join|leave|socket))?$/.exec(url.pathname);
export default {async fetch(req,env){if(!await gate(req,env))return fail(404,"not_found");const url=new URL(req.url);if(req.method==="GET"&&url.pathname==="/v2/health")return json({service:"WEST Together staging",protocol:2});const m=route(url);if(!m||url.search)return fail(404,"not_found");return env.WEST_ROOMS.get(env.WEST_ROOMS.idFromName(m[1])).fetch(req);}};
export class WestRoom extends DurableObject{
 constructor(ctx,env){super(ctx,env);this.ctx=ctx;this.env=env;this.serial=Promise.resolve();ctx.storage.sql.exec("CREATE TABLE IF NOT EXISTS room (id INTEGER PRIMARY KEY CHECK(id=1), state TEXT NOT NULL)");}
 run(fn){const t=this.serial.then(fn);this.serial=t.catch(()=>{});return t;}
 load(){const r=this.ctx.storage.sql.exec("SELECT state FROM room WHERE id=1").toArray()[0];return r?JSON.parse(r.state):null;}
 save(s){this.ctx.storage.sql.exec("INSERT INTO room(id,state) VALUES(1,?) ON CONFLICT(id) DO UPDATE SET state=excluded.state",JSON.stringify(s));}
 active(){const s=this.load();if(!s||!s.members.length||s.expiresAt<=Date.now())throw new RoomError("room_not_found",404);return s;}
 async member(s,req){const raw=req.headers.get("authorization")?.match(/^Bearer ([a-f0-9]{64})$/)?.[1];if(!raw)throw new RoomError("unauthorized",401);const digest=await hash(raw),m=s.members.find(x=>equal(x.tokenHash,digest));if(!m)throw new RoomError("unauthorized",401);return m;}
 async newMember(displayName,isHost){const raw=crypto.randomUUID().replaceAll("-","")+crypto.randomUUID().replaceAll("-","");return {raw,m:{id:crypto.randomUUID(),displayName,isHost,joinedAt:Date.now(),tokenHash:await hash(raw)}};}
 send(ws,v){try{ws.send(JSON.stringify(v));}catch{}}
 publish(s){for(const ws of this.ctx.getWebSockets()){const a=ws.deserializeAttachment();if(!s.members.some(m=>m.id===a?.memberId)){try{ws.close(4003,"membership ended");}catch{};continue;}this.send(ws,{type:"state",room:view(s,Date.now())});}}
 fetch(req){return this.run(async()=>{try{
 if(!await gate(req,this.env))return fail(404,"not_found");const url=new URL(req.url),r=route(url);if(!r||url.search)return fail(404,"not_found");const [,id,action]=r;
 if(req.method==="POST"&&!action){if(this.load())return fail(409,"room_exists");const input=await body(req),h=await this.newMember(name(input),true),s=create(id,crypto.randomUUID(),h.m,Date.now(),input.maxMembers??5);await this.ctx.storage.setAlarm(s.expiresAt);this.save(s);return json({token:h.raw,memberId:h.m.id,room:view(s,Date.now())},201);}
 let s=this.active();
 if(req.method==="POST"&&action==="join"){const g=await this.newMember(name(await body(req)),false);s=join(s,g.m);this.save(s);this.publish(s);return json({token:g.raw,memberId:g.m.id,room:view(s,Date.now())});}
 const m=await this.member(s,req);
 if(req.method==="GET"&&!action)return json({room:view(s,Date.now())});
 if(req.method==="POST"&&action==="leave"){s=leave(s,m.id);this.save(s);this.publish(s);return json({ok:true});}
 if(req.method==="GET"&&action==="socket"){if(req.headers.get("upgrade")?.toLowerCase()!=="websocket")return fail(426,"upgrade_required");const pair=new WebSocketPair(),client=pair[0],server=pair[1];for(const old of this.ctx.getWebSockets(m.id)){try{old.serializeAttachment({revoked:true});old.close(4001,"replaced");}catch{}}this.ctx.acceptWebSocket(server,[m.id]);server.serializeAttachment({memberId:m.id,window:Date.now(),count:0});this.send(server,{type:"welcome",memberId:m.id,room:view(s,Date.now()),serverMs:Date.now()});return new Response(null,{status:101,webSocket:client});}
 return fail(404,"not_found");
 }catch(e){return e instanceof RoomError?fail(e.status,e.message):fail(500,"internal_error");}});}
 webSocketMessage(ws,message){return this.run(async()=>{try{const s=this.active(),a=ws.deserializeAttachment(),now=Date.now();if(!a||a.revoked||!s.members.some(m=>m.id===a.memberId)){ws.close(4003,"membership ended");return;}if(now-a.window>=10000){a.window=now;a.count=0;}a.count++;ws.serializeAttachment(a);if(a.count>60){ws.close(4008,"rate limited");return;}if(typeof message!=="string"||new TextEncoder().encode(message).length>LIMIT){ws.close(1009,"too large");return;}let f;try{f=JSON.parse(message);}catch{throw new RoomError("invalid_json");}if(f?.type==="ping"){this.send(ws,{type:"pong",clientMs:Number.isSafeInteger(f.clientMs)?f.clientMs:null,serverMs:now});return;}if(f?.type==="sync"){this.send(ws,{type:"state",room:view(s,now)});return;}if(f?.type!=="control")throw new RoomError("unsupported_frame");const n=control(s,a.memberId,f,now);this.save(n);this.publish(n);}catch(e){this.send(ws,{type:"error",error:e instanceof RoomError?e.message:"internal_error"});}});}
 webSocketClose(){}
 webSocketError(ws){try{ws.close(1011,"socket error");}catch{}}
 alarm(){return this.run(async()=>{const s=this.load();if(s&&s.expiresAt>Date.now()){await this.ctx.storage.setAlarm(s.expiresAt);return;}for(const ws of this.ctx.getWebSockets()){try{ws.close(4004,"room expired");}catch{}}await this.ctx.storage.deleteAll();await this.ctx.storage.deleteAlarm();});}
}
