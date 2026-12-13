import {DurableObject} from "cloudflare:workers";
import {create,join,leave,view,name,RoomError} from "../together-v2/room.mjs";
import {route,newCode,GRACE,schedule,sweep} from "./admission.mjs";
import {productionControl} from "./playback.mjs";
import {admissionMode} from "./test-gate.mjs";
const LIMIT=16384;
const json=(data,status=200)=>new Response(JSON.stringify(data),{status,headers:{"content-type":"application/json","cache-control":"no-store"}});
const fail=(status,error)=>json({error},status);
const hash=async v=>Array.from(new Uint8Array(await crypto.subtle.digest("SHA-256",new TextEncoder().encode(v))),b=>b.toString(16).padStart(2,"0")).join("");
const equal=(a,b)=>{if(a.length!==b.length)return false;let d=0;for(let i=0;i<a.length;i++)d|=a.charCodeAt(i)^b.charCodeAt(i);return d===0;};
async function body(req){
 if(!req.body)throw new RoomError("invalid_body");
 const reader=req.body.getReader(),chunks=[];let size=0;
 try{for(;;){const {done,value}=await reader.read();if(done)break;size+=value.byteLength;if(size>LIMIT){await reader.cancel();throw new RoomError("too_large",413);}chunks.push(value);}}
 finally{reader.releaseLock();}
 const bytes=new Uint8Array(size);let off=0;for(const c of chunks){bytes.set(c,off);off+=c.length;}
 try{return JSON.parse(new TextDecoder().decode(bytes));}catch{throw new RoomError("invalid_json");}
}
const roomStub=(env,code,mode)=>env.WEST_PUBLIC_ROOMS.get(env.WEST_PUBLIC_ROOMS.idFromName(mode==="test"?"runtime-test:"+code:code));
export default {async fetch(req,env){
 try{
  // Fail closed, including when bindings or configuration are missing.
  const access=await admissionMode(env,req.headers.get("x-west-runtime-test-key"));
  if(!access)return fail(503,"disabled");
  const url=new URL(req.url),r=route(url.pathname,req.method);
  if(!r||url.search)return fail(404,"not_found");
  if(r.kind==="health")return json({service:"WEST Together",protocol:2,...(access.mode==="test"?{mode:"protected_test"}:{})});
  const ip=req.headers.get("CF-Connecting-IP");
  if(!ip||!env.WEST_REQUEST_LIMIT||!env.WEST_CREATE_LIMIT)return fail(503,"admission_unavailable");
  if(!(await env.WEST_REQUEST_LIMIT.limit({key:ip})).success)return fail(429,"rate_limited");
  if(r.kind==="create"){
   if(!(await env.WEST_CREATE_LIMIT.limit({key:ip})).success)return fail(429,"rate_limited");
   const input=await body(req),displayName=name(input),maxMembers=input.maxMembers??5;
   if(!Number.isInteger(maxMembers)||maxMembers<2||maxMembers>10)return fail(400,"invalid_request");
   for(let i=0;i<6;i++){
    const code=newCode();
    const res=await roomStub(env,code,access.mode).fetch(new Request("https://internal/v2/rooms/"+code+"/create",{method:"POST",headers:{"content-type":"application/json"},body:JSON.stringify({displayName,maxMembers,testUntil:access.until})}));
    if(res.status!==409)return res;
    await res.body?.cancel();
   }
   return fail(503,"code_unavailable");
  }
  // The test credential is checked only at the edge, never stored in rooms.
  const headers=new Headers(req.headers);headers.delete("x-west-runtime-test-key");
  return await roomStub(env,r.code,access.mode).fetch(new Request(req,{headers}));
 }catch(e){return e instanceof RoomError?fail(e.status,e.message):fail(503,"unavailable");}
}};
export class WestPublicRoom extends DurableObject{
 constructor(ctx,env){super(ctx,env);this.ctx=ctx;this.serial=Promise.resolve();}
 run(fn){const t=this.serial.then(fn);this.serial=t.catch(()=>{});return t;}
 load(){
  if(!this.ctx.storage.sql.exec("SELECT 1 FROM sqlite_schema WHERE type='table' AND name='room'").toArray().length)return null;
  const r=this.ctx.storage.sql.exec("SELECT state FROM room WHERE id=1").toArray()[0];return r?JSON.parse(r.state):null;}
 save(s){this.ctx.storage.sql.exec("CREATE TABLE IF NOT EXISTS room (id INTEGER PRIMARY KEY CHECK(id=1), state TEXT NOT NULL)");this.ctx.storage.sql.exec("INSERT INTO room(id,state) VALUES(1,?) ON CONFLICT(id) DO UPDATE SET state=excluded.state",JSON.stringify(s));}
 async persist(s){await this.ctx.storage.setAlarm(schedule(s,Date.now()));this.save(s);}
 online(exclude){return new Set(this.ctx.getWebSockets().filter(ws=>ws!==exclude&&ws.readyState===1).map(ws=>ws.deserializeAttachment()).filter(a=>a&&!a.revoked).map(a=>a.memberId));}
 async active(){let s=this.load();if(!s||!s.members.length||s.expiresAt<=Date.now())throw new RoomError("room_not_found",404);
  const n=sweep(s,Date.now(),this.online());if(n!==s){await this.persist(n);this.publish(n);s=n;}
  if(!s.members.length)throw new RoomError("room_not_found",404);return s;}
 async member(s,req){const raw=req.headers.get("authorization")?.match(/^Bearer ([a-f0-9]{64})$/)?.[1];if(!raw)throw new RoomError("unauthorized",401);const digest=await hash(raw),m=s.members.find(x=>equal(x.tokenHash,digest));if(!m)throw new RoomError("unauthorized",401);return m;}
 async newMember(displayName,isHost){const raw=Array.from(crypto.getRandomValues(new Uint8Array(32)),b=>b.toString(16).padStart(2,"0")).join("");return {raw,m:{id:crypto.randomUUID(),displayName,isHost,joinedAt:Date.now(),tokenHash:await hash(raw),offlineUntil:Date.now()+GRACE}};}
 send(ws,v){try{ws.send(JSON.stringify(v));}catch{}}
 snapshot(s){return {...view(s,Date.now()),connectedMembers:[...this.online()]};}
 publish(s){const room=this.snapshot(s);for(const ws of this.ctx.getWebSockets()){const a=ws.deserializeAttachment();if(a?.revoked||!s.members.some(m=>m.id===a?.memberId)){try{ws.close(4003,"membership ended");}catch{};continue;}this.send(ws,{type:"state",room});}}
 fetch(req){return this.run(async()=>{try{
  const u=new URL(req.url);const init=/^\/v2\/rooms\/([A-HJ-NP-Z2-9]{6})\/create$/.exec(u.pathname);
  if(req.method==="POST"&&init&&u.hostname==="internal"){
   const old=this.load();if(old&&old.expiresAt>Date.now())return fail(409,"room_exists");
   if(old)for(const ws of this.ctx.getWebSockets()){try{ws.close(4004,"room expired");}catch{}}
   const input=await body(req),h=await this.newMember(name(input),true),s=create(init[1],crypto.randomUUID(),h.m,Date.now(),input.maxMembers);
   if(Number.isFinite(input.testUntil))s.expiresAt=Math.min(s.expiresAt,input.testUntil);
   await this.persist(s);return json({token:h.raw,memberId:h.m.id,room:this.snapshot(s)},201);
  }
  const r=route(u.pathname,req.method);if(!r?.code||u.search)return fail(404,"not_found");
  let s=await this.active();
  if(r.kind==="preview")return json({code:r.code,memberCount:s.members.length,maxMembers:s.maxMembers,isFull:s.members.length>=s.maxMembers});
  if(r.kind==="join"){const g=await this.newMember(name(await body(req)),false);s=join(s,g.m);await this.persist(s);this.publish(s);return json({token:g.raw,memberId:g.m.id,room:this.snapshot(s)});}
  const m=await this.member(s,req);
  if(r.kind==="read")return json({room:this.snapshot(s)});
  if(r.kind==="leave"){s=leave(s,m.id);await this.persist(s);this.publish(s);return json({ok:true});}
  if(r.kind==="socket"){
   if(req.headers.get("upgrade")?.toLowerCase()!=="websocket")return fail(426,"upgrade_required");
   const pair=new WebSocketPair(),client=pair[0],server=pair[1];
   for(const old of this.ctx.getWebSockets(m.id)){try{old.serializeAttachment({revoked:true});old.close(4001,"replaced");}catch{}}
   this.ctx.acceptWebSocket(server,[m.id]);server.serializeAttachment({memberId:m.id,window:Date.now(),count:0});
   m.offlineUntil=null;s.seq++;await this.persist(s);
   this.send(server,{type:"welcome",snowRelay:true,memberId:m.id,room:this.snapshot(s),serverMs:Date.now()});this.publish(s);
   return new Response(null,{status:101,webSocket:client});
  }
  return fail(404,"not_found");
 }catch(e){return e instanceof RoomError?fail(e.status,e.message):fail(500,"internal_error");}});}
 webSocketMessage(ws,message){return this.run(async()=>{try{
  const s=await this.active(),a=ws.deserializeAttachment(),now=Date.now();
  if(!a||a.revoked||!s.members.some(m=>m.id===a.memberId)){ws.close(4003,"membership ended");return;}
  if(now-a.window>=10000){a.window=now;a.count=0;}a.count++;ws.serializeAttachment(a);
  if(a.count>60){ws.close(4008,"rate limited");return;}
  if(typeof message!=="string"||new TextEncoder().encode(message).length>LIMIT){ws.close(1009,"too large");return;}
  let f;try{f=JSON.parse(message);}catch{throw new RoomError("invalid_json");}
  if(f?.type==="snowball"){
   if(now-(a.lastThrow||0)<1750)return;
   a.lastThrow=now;ws.serializeAttachment(a);
   for(const target of this.ctx.getWebSockets()){
    const member=target.deserializeAttachment();
    if(member&&!member.revoked&&s.members.some(m=>m.id===member.memberId))
     this.send(target,{type:"snowball",at:now+250});
   }
   return;
  }
  if(f?.type==="ping"){this.send(ws,{type:"pong",clientMs:Number.isSafeInteger(f.clientMs)?f.clientMs:null,serverMs:now});return;}
  if(f?.type==="sync"){this.send(ws,{type:"state",room:this.snapshot(s)});return;}
  if(f?.type!=="control")throw new RoomError("unsupported_frame");
  const n=productionControl(s,a.memberId,f,now);await this.persist(n);this.publish(n);
 }catch(e){this.send(ws,{type:"error",error:e instanceof RoomError?e.message:"internal_error"});}});}
 disconnected(ws){return this.run(async()=>{
  const a=ws.deserializeAttachment();if(!a||a.revoked||this.online(ws).has(a.memberId))return;
  const s=this.load(),m=s?.members.find(x=>x.id===a.memberId);if(!m||s.expiresAt<=Date.now())return;
  if(m.offlineUntil==null){m.offlineUntil=Date.now()+GRACE;s.seq++;await this.persist(s);this.publish(s);}
 });}
 webSocketClose(ws){return this.disconnected(ws);}
 webSocketError(ws){try{ws.close(1011,"socket error");}catch{}return this.disconnected(ws);}
 alarm(){return this.run(async()=>{
  const s=this.load(),now=Date.now();
  if(!s||!s.members.length||s.expiresAt<=now){for(const ws of this.ctx.getWebSockets()){try{ws.close(4004,"room expired");}catch{}}await this.ctx.storage.deleteAll();await this.ctx.storage.deleteAlarm();return;}
  const n=sweep(s,now,this.online());await this.persist(n);if(n!==s)this.publish(n);
 });}
}
