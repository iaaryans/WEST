import {positionAt} from "./timeline.mjs";
export const TTL=21600000;
export class RoomError extends Error { constructor(code,status=400){super(code);this.status=status;} }
const check=(ok,code="invalid_request",status=400)=>{if(!ok)throw new RoomError(code,status);};
const integer=x=>Number.isSafeInteger(x)&&x>=0;
export function name(input){const n=input?.displayName;check(typeof n==="string"&&n.trim().length>0&&n.length<=80&&!/[\u0000-\u001f\u007f]/.test(n));return n.trim();}
export function track(t){check(t&&/^[A-Za-z0-9_-]{11}$/.test(t.videoId)&&typeof t.title==="string"&&t.title.length>0&&t.title.length<=300&&typeof t.artist==="string"&&t.artist.length<=200&&(t.durationMs==null||(integer(t.durationMs)&&t.durationMs>0&&t.durationMs<=86400000)));return {videoId:t.videoId,title:t.title,artist:t.artist,durationMs:t.durationMs??null};}
export function create(id,epoch,host,now,max=5){check(integer(max)&&max>=2&&max<=10);return {roomId:id,epoch,expiresAt:now+TTL,maxMembers:max,members:[host],hostOnly:true,seq:0,queueSeq:0,queue:[],queueIndex:-1,track:null,positionMs:0,anchorMs:now,isPlaying:false};}
export function view(s,now){const {members,...rest}=s;return {...rest,effectivePositionMs:positionAt(s,now),members:members.map(({id,displayName,isHost,joinedAt})=>({id,displayName,isHost,joinedAt}))};}
export function join(s,m){check(s.members.length>0,"room_closed",409);check(s.members.length<s.maxMembers,"room_full",409);const n=structuredClone(s);n.members.push(m);n.seq++;return n;}
export function leave(s,id){const n=structuredClone(s),i=n.members.findIndex(m=>m.id===id);check(i>=0,"not_member",403);const [m]=n.members.splice(i,1);if(m.isHost&&n.members.length){n.members.sort((a,b)=>a.joinedAt-b.joinedAt||a.id.localeCompare(b.id));n.members[0].isHost=true;}n.seq++;if(!n.members.length){n.isPlaying=false;n.queue=[];n.track=null;n.queueIndex=-1;n.positionMs=0;}return n;}
export function control(s,id,c,now){
 const m=s.members.find(m=>m.id===id);check(m,"not_member",403);check(c?.epoch===s.epoch&&c.expectedSeq===s.seq,"stale_revision",409);
 check(m.isHost||(!s.hostOnly&&!["kick","setMaxMembers","setHostOnlyControl"].includes(c.action)),"host_only",403);
 const n=structuredClone(s),freeze=()=>{n.positionMs=positionAt(n,now);n.anchorMs=now;};
 const seek=v=>{check(integer(v)&&v<=86400000);n.positionMs=Math.min(v,n.track?.durationMs??86400000);n.anchorMs=now;};
 const choose=i=>{check(integer(i)&&i<n.queue.length,"queue_boundary",409);n.queueIndex=i;n.track=n.queue[i];n.positionMs=0;n.anchorMs=now;};
 switch(c.action){
 case "play":check(n.track,"no_track",409);freeze();if(c.positionMs!==undefined)seek(c.positionMs);n.isPlaying=true;break;
 case "pause":freeze();if(c.positionMs!==undefined)seek(c.positionMs);n.isPlaying=false;break;
 case "seek":check(n.track,"no_track",409);seek(c.positionMs);break;
 case "setTrack":n.queue=[track(c.track)];choose(0);n.isPlaying=c.isPlaying===true;n.queueSeq++;break;
 case "setQueue":check(Array.isArray(c.queue)&&c.queue.length>0&&c.queue.length<=25);n.queue=c.queue.map(track);choose(c.queueIndex??0);n.queueSeq++;break;
 case "queueAdd":check(Array.isArray(c.tracks)&&c.tracks.length>0&&n.queue.length+c.tracks.length<=25);n.queue.splice(c.playNext===true?n.queueIndex+1:n.queue.length,0,...c.tracks.map(track));if(n.queueIndex<0)choose(0);n.queueSeq++;break;
 case "queueRemove":check(integer(c.index)&&c.index>n.queueIndex&&c.index<n.queue.length);n.queue.splice(c.index,1);n.queueSeq++;break;
 case "queueClear":n.queue=n.queue.slice(0,n.queueIndex+1);n.queueSeq++;break;
 case "queueMove":check(integer(c.from)&&integer(c.to)&&c.from>n.queueIndex&&c.to>n.queueIndex&&c.from<n.queue.length&&c.to<n.queue.length);n.queue.splice(c.to,0,n.queue.splice(c.from,1)[0]);n.queueSeq++;break;
 case "next":choose(n.queueIndex+1);n.queueSeq++;break;
 case "previous":choose(n.queueIndex-1);n.queueSeq++;break;
 case "setHostOnlyControl":check(typeof c.enabled==="boolean");n.hostOnly=c.enabled;break;
 case "setMaxMembers":check(integer(c.maxMembers)&&c.maxMembers>=Math.max(2,n.members.length)&&c.maxMembers<=10);n.maxMembers=c.maxMembers;break;
 case "kick":check(c.memberId!==id);return leave(n,c.memberId);
 default:throw new RoomError("unsupported_action");
 }n.seq++;return n;
}
