import test from "node:test";
import assert from "node:assert/strict";
import {create,join} from "../together-v2/room.mjs";
import {productionControl} from "./playback.mjs";
const h={id:"host",displayName:"Host",isHost:true,joinedAt:0};
const g={id:"guest",displayName:"Guest",isHost:false,joinedAt:1};
const song=(id)=>({videoId:id,title:id,artist:"Artist",durationMs:180000});
const queue=[song("abcdefghijk"),song("lmnopqrstuv")];
const room=()=>join(create("ABC234","epoch",h,0),g);
const command=(s,fields={})=>({epoch:s.epoch,expectedSeq:s.seq,action:"publishPlayback",queue,queueIndex:1,positionMs:30000,isPlaying:true,...fields});
test("queue, track, play and position committed with one revision",()=>{
 const s=room(),n=productionControl(s,"host",command(s),100);
 assert.equal(n.seq,s.seq+1);assert.equal(n.queueSeq,s.queueSeq+1);assert.equal(n.track.videoId,queue[1].videoId);
 assert.equal(n.positionMs,30000);assert.equal(n.isPlaying,true);assert.equal(n.anchorMs,100);assert.equal(s.queue.length,0);
 const paused=productionControl(n,"host",command(n,{isPlaying:false}),200);
 assert.equal(paused.queueSeq,n.queueSeq);assert.equal(paused.seq,n.seq+1);assert.equal(paused.isPlaying,false);
});
test("reject guest, stale revisions and invalid inputs without mutation",()=>{
 const s=room();assert.throws(()=>productionControl(s,"guest",command(s),100),/host_only/);
 assert.throws(()=>productionControl(s,"host",command(s,{expectedSeq:0}),100),/stale_revision/);
 assert.throws(()=>productionControl(s,"host",command(s,{positionMs:-1}),100),/invalid_request/);
 assert.throws(()=>productionControl(s,"host",command(s,{queueIndex:2}),100),/queue_boundary/);
 assert.equal(s.queue.length,0);
});
test("host-only autoplay setting",()=>{
 const s=room(),c={epoch:s.epoch,expectedSeq:s.seq,action:"setAutoplay",enabled:true};
 assert.throws(()=>productionControl(s,"guest",c,100),/host_only/);
 assert.equal(productionControl(s,"host",c,100).autoplayEnabled,true);
});
