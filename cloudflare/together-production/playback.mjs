import {control,RoomError} from "../together-v2/room.mjs";
// One revision for one accepted local player snapshot. Preserve shared queue
// on transport-only updates; all input passes the existing strict validator.
export function productionControl(s,id,c,now){
 if(c?.action!=="publishPlayback"&&c?.action!=="setAutoplay")return control(s,id,c,now);
 const member=s.members.find(m=>m.id===id);
 if(!member)throw new RoomError("not_member",403);
 if(c.epoch!==s.epoch||c.expectedSeq!==s.seq)throw new RoomError("stale_revision",409);
 if(!member.isHost&&(s.hostOnly||c.action==="setAutoplay"))throw new RoomError("host_only",403);
 if(c.action==="setAutoplay"){
  if(typeof c.enabled!=="boolean")throw new RoomError("invalid_request");
  return {...s,autoplayEnabled:c.enabled,seq:s.seq+1};
 }
 if(typeof c.isPlaying!=="boolean"||!Number.isSafeInteger(c.positionMs)||c.positionMs<0||c.positionMs>86400000)
  throw new RoomError("invalid_request");
 let n=control(s,id,{...c,action:"setQueue"},now);
 const same=JSON.stringify(n.queue)===JSON.stringify(s.queue)&&n.queueIndex===s.queueIndex;
 if(same)n.queueSeq=s.queueSeq;
 n=control(n,id,{epoch:n.epoch,expectedSeq:n.seq,action:c.isPlaying?"play":"pause",positionMs:c.positionMs},now);
 n.seq=s.seq+1;
 return n;
}
