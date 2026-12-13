import test from 'node:test'
import assert from 'node:assert/strict'
import {DatabaseSync} from 'node:sqlite'
import {readFileSync} from 'node:fs'
import worker,{insights} from './worker.mjs'

test('Insights: retries, device merge, paging, mood updates and isolation',async()=>{
 const sql=new DatabaseSync(':memory:')
 for(const file of ['schema.sql','insights.sql','insights.sql'])sql.exec(readFileSync(new URL(file,import.meta.url),'utf8'))
 sql.exec("INSERT INTO accounts VALUES('A','one'),('B','two')")
 const db={prepare(q){const st=sql.prepare(q);return {bind:(...args)=>({first:()=>st.get(...args),run:()=>({results:st.all(...args)})})}},
  batch:xs=>xs.map(x=>x.run())}
 const request=body=>new Request('https://example.org/v1/insights',{method:'POST',body:JSON.stringify(body)})
 const post=(body={},sub='one')=>insights(request({after:0,owner:'A',plays:[],...body}),db,sub)
 const get=async body=>(await post(body)).json()
 const play={song:['s','Song',null,null,null],artists:[['a','Artist',null,null]],albums:[['b','Album',null,'Artist']],start:1000,end:51000,ms:50000,counted:true}
 assert.equal((await worker.fetch(request({}),{})).status,401)
 const plays=Array.from({length:30},(_,i)=>({...play,start:1000+i}))
 assert.equal((await post({plays},'two')).status,403)
 const first=await get({plays,moods:['Focus','Rock']})
 assert.equal(first.rows.length,30)
 assert.deepEqual(await get({plays}),first)
 assert.equal((await post({plays:[...plays,play]})).status,400)
 assert.equal((await post({plays:[{...play,ms:-1}]})).status,400)
 const next=await get({after:first.rows[29].seq,plays:[play,{...play,start:70000}]})
 assert.equal(next.rows.length,1)
 assert.deepEqual(next.moods,['Focus','Rock'])
 assert.deepEqual((await get({after:next.rows[0].seq,moods:[]})),{rows:[],moods:[]})
 assert.deepEqual(await (await post({owner:'B'},'two')).json(),{rows:[],moods:null})
 assert.equal(sql.prepare(`SELECT sum(json_extract(payload,'$.ms')) as ms FROM insight_plays`).get().ms,1550000)
})
