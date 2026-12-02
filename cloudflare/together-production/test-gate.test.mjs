import test from "node:test";
import assert from "node:assert/strict";
import {admissionMode} from "./test-gate.mjs";
const now=Date.parse("2026-12-02T12:00:00Z"),key="a".repeat(64),until=new Date(now+3600000).toISOString();
const env={WEST_PUBLIC_ENABLED:"false",WEST_RUNTIME_TEST_KEY:key,WEST_RUNTIME_TEST_UNTIL:until};
test("disabled service admits only valid temporary credential",async()=>{
 assert.equal(await admissionMode(env,null,now),null);
 assert.equal(await admissionMode(env,"b".repeat(64),now),null);
 assert.equal(await admissionMode({...env,WEST_RUNTIME_TEST_KEY:"short"},"short",now),null);
 assert.deepEqual(await admissionMode(env,key,now),{mode:"test",until:now+3600000});
});
test("expiry and excessive lifetime fail closed",async()=>{
 assert.equal(await admissionMode(env,key,now+3600000),null);
 assert.equal(await admissionMode({...env,WEST_RUNTIME_TEST_UNTIL:"invalid"},key,now),null);
 assert.equal(await admissionMode({...env,WEST_RUNTIME_TEST_UNTIL:new Date(now+86400001).toISOString()},key,now),null);
 assert.equal(await admissionMode({...env,WEST_RUNTIME_TEST_UNTIL:undefined},key,now),null);
});
test("public mode remains explicitly configured",async()=>{
 assert.equal(await admissionMode({...env,WEST_PUBLIC_ENABLED:"true"},key,now),null);
 assert.deepEqual(await admissionMode({WEST_PUBLIC_ENABLED:"true"},null,now),{mode:"public"});
});
