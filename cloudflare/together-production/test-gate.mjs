// A disabled public service may admit explicitly authorized, short-lived test traffic.
const digest=async s=>new Uint8Array(await crypto.subtle.digest("SHA-256",new TextEncoder().encode(s)));
export async function admissionMode(env,header,now=Date.now()){
 if(env.WEST_PUBLIC_ENABLED==="true")return header==null?{mode:"public"}:null;
 const key=env.WEST_RUNTIME_TEST_KEY;
 const until=Date.parse(env.WEST_RUNTIME_TEST_UNTIL??"");
 if(typeof key!=="string"||!/^[a-fA-F0-9]{64}$/.test(key)||typeof header!=="string"||header.length!==64||
 !Number.isFinite(until)||until<=now||until-now>86400000)return null;
 const [a,b]=await Promise.all([digest(key),digest(header)]);
 let d=0;for(let i=0;i<a.length;i++)d|=a[i]^b[i];
 return d===0?{mode:"test",until}:null;
}
