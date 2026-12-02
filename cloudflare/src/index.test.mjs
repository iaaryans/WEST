import test from "node:test";
import assert from "node:assert/strict";
import {allowed,handle} from "./index.mjs";
test("read and socket allowlist",()=>{
  for(const p of ["/healthz","/api/time","/api/parties/ABC123/preview","/ws/parties/ABC123"]) assert.equal(allowed("GET",p),true);
  for(const [m,p] of [["POST","/api/parties"],["POST","/v1/music-query"],["GET","/api/admin"],["GET","/api/parties/ABC123"]]) assert.equal(allowed(m,p),false);
});
test("health does not call Render",async()=>{
  const r=await handle(new Request("https://worker.example/gateway-health"),()=>{throw Error("unexpected")});
  assert.equal(r.status,200);
  assert.equal((await r.json()).service,"WEST Gateway");
});
test("fixed origin and scrubbed proxy headers",async()=>{
  let count=0;
  const r=await handle(new Request("https://worker.example/api/parties/ABC123/preview?q=1",{headers:{"x-forwarded-for":"spoof","cf-connecting-ip":"192.0.2.1","authorization":"Bearer test","cookie":"secret"}}),(req,options)=>{
    count++;
    assert.equal(req.url,"https://west-together.onrender.com/api/parties/ABC123/preview?q=1");
    assert.equal(req.headers.get("x-forwarded-for"),"192.0.2.1");
    assert.equal(req.headers.get("authorization"),"Bearer test");
    assert.equal(req.headers.has("cookie"),false);
    assert.equal(options.redirect,"manual");
    return new Response("ok");
  });
  assert.equal(count,1);assert.equal(await r.text(),"ok");
});
test("upstream failure and no retry",async()=>{
  let count=0;
  const r=await handle(new Request("https://worker.example/healthz"),()=>{count++;throw Error("down")});
  assert.equal(r.status,502);assert.equal(count,1);
});
test("reject non-upgrade and writes",async()=>{
  const never=()=>{throw Error("unexpected")};
  assert.equal((await handle(new Request("https://worker.example/ws/parties/ABC123"),never)).status,426);
  assert.equal((await handle(new Request("https://worker.example/api/parties",{method:"POST",body:"{}"}),never)).status,404);
});
