import {readFileSync} from "node:fs";
import {test} from "node:test";
import assert from "node:assert/strict";
const source=readFileSync(new URL("./worker.mjs",import.meta.url),"utf8")
 .replace('import {DurableObject} from "cloudflare:workers";','class DurableObject {}')
 .replace(/from "([.][^"]+)"/g,(_,path)=>'from "'+new URL(path,import.meta.url).href+'"');
const {WestPublicRoom}=await import("data:text/javascript;base64,"+Buffer.from(source).toString("base64"));
function socket(id,revoked=false){
 return {a:{memberId:id,revoked,window:Date.now(),count:0},frames:[],
 deserializeAttachment(){return this.a},serializeAttachment(x){this.a=x},
 send(x){this.frames.push(JSON.parse(x))},close(code){this.closed=code}};
}
function setup(){
 const slots=[socket("a"),socket("b"),socket("c",true),socket("guest")];
 const room=new WestPublicRoom({getWebSockets:()=>slots},{});
 room.active=async()=>({members:[{id:"a"},{id:"b"},{id:"c"}]});
 return {room,slots};
}
test("one shared timestamp for current members only",async()=>{
 const {room,slots}=setup();
 await room.webSocketMessage(slots[0],'{"type":"snowball","at":1,"text":"ignore"}');
 assert.deepEqual(slots.map(x=>x.frames.length),[1,1,0,0]);
 assert.deepEqual(slots[0].frames,slots[1].frames);
 assert.equal(slots[1].frames[0].type,"snowball");
 assert.ok(slots[1].frames[0].at>1);
 assert.equal(slots[1].frames[0].text,undefined);
});
test("rapid repeats are ignored",async()=>{
 const {room,slots}=setup();
 for(let i=0;i<4;i++)await room.webSocketMessage(slots[0],'{"type":"snowball"}');
 assert.equal(slots[1].frames.length,1);
});
test("removed and revoked senders cannot throw",async()=>{
 const {room,slots}=setup();
 for(const ws of slots.slice(2)) {
  await room.webSocketMessage(ws,'{"type":"snowball"}');
  assert.equal(ws.closed,4003);
 }
 assert.equal(slots[0].frames.length,0);
});
