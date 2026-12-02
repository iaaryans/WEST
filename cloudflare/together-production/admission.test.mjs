import test from "node:test";
import assert from "node:assert/strict";
import {CODE,newCode,route,GRACE,schedule,sweep} from "./admission.mjs";
import {create,join,view,control} from "../together-v2/room.mjs";
const h={id:"host",displayName:"Host",isHost:true,joinedAt:0,tokenHash:"secret",offlineUntil:GRACE};
const g={id:"guest",displayName:"Guest",isHost:false,joinedAt:1,tokenHash:"secret2",offlineUntil:null};
const room=()=>join(create("ABC234","epoch",h,0,5),g);
test("32 symbol code generation and routing",()=>{
 const chars=new Set();
 for(let i=0;i<256;i++){const c=newCode(new Uint8Array(6).fill(i));assert.match(c,CODE);chars.add(c[0]);}
 assert.equal(chars.size,32);
 assert.deepEqual(route("/v2/rooms","POST"),{kind:"create"});
 assert.deepEqual(route("/v2/rooms/ABC234/join","POST"),{kind:"join",code:"ABC234"});
 assert.equal(route("/v2/rooms/ABC234/create","POST"),null);
 assert.equal(route("/v2/rooms/ABC234/socket","POST"),null);
 assert.equal(route("/v2/rooms/ABC230","GET"),null);
});
test("host grace and migration",()=>{
 const s=room();assert.equal(schedule(s,0),GRACE);
 assert.equal(sweep(s,GRACE-1,new Set(["guest"])),s);
 const n=sweep(s,GRACE,new Set(["guest"]));
 assert.equal(n.members.length,1);assert.equal(n.members[0].isHost,true);assert.equal(n.seq,s.seq+1);
 assert.equal(s.members.length,2);
 assert.throws(()=>control(n,"host",{epoch:n.epoch,expectedSeq:n.seq,action:"pause"},GRACE),/not_member/);
});
test("connected host not evicted and all expired closes room",()=>{
 const s=room();assert.equal(sweep(s,GRACE,new Set(["host","guest"])),s);
 s.members[1].offlineUntil=GRACE;
 const n=sweep(s,GRACE,new Set());assert.equal(n.members.length,0);assert.equal(n.isPlaying,false);
});
test("public view never contains credential hashes",()=>{const s=room();const output=JSON.stringify(view(s,0));assert.ok(!output.includes("tokenHash"));assert.ok(!output.includes("secret"));});
