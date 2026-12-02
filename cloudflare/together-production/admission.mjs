// Public protocol v2 admission. Room codes identify rooms; they never authorize controls.
export const CODE=/^[A-HJ-NP-Z2-9]{6}$/;
const ALPHABET="ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
export function newCode(random=crypto.getRandomValues(new Uint8Array(6))){
 if(random.length!==6)throw new TypeError("random length");
 return Array.from(random,b=>ALPHABET[b&31]).join("");
}
export function route(path,method){
 if(path==="/v2/health"&&method==="GET")return {kind:"health"};
 if(path==="/v2/rooms"&&method==="POST")return {kind:"create"};
 const m=/^\/v2\/rooms\/([A-HJ-NP-Z2-9]{6})(?:\/(join|leave|socket|preview))?$/.exec(path);
 if(!m)return null;
 const kind=m[2]??"read";
 if(method!==(["join","leave"].includes(kind)?"POST":"GET"))return null;
 return {kind,code:m[1]};
}
export const GRACE=45000;
export function schedule(state,now){
 if(!state.members.length)return now+1;
 return Math.max(now+1,Math.min(state.expiresAt,...state.members.map(m=>m.offlineUntil??Infinity)));
}
export function sweep(state,now,online){
 const expired=state.members.filter(m=>m.offlineUntil!=null&&m.offlineUntil<=now&&!online.has(m.id));
 if(!expired.length)return state;
 const n=structuredClone(state);
 n.members=n.members.filter(m=>!expired.some(e=>e.id===m.id));
 if(n.members.length&&!n.members.some(m=>m.isHost)){
  const ordered=[...n.members].sort((a,b)=>Number(online.has(b.id))-Number(online.has(a.id))||a.joinedAt-b.joinedAt||a.id.localeCompare(b.id));
  ordered[0].isHost=true;
 }
 if(!n.members.length){n.isPlaying=false;n.queue=[];n.track=null;n.queueIndex=-1;n.positionMs=0;}
 n.seq++;
 return n;
}
