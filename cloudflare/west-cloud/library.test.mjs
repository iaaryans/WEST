import {DatabaseSync} from 'node:sqlite'
import {readFileSync} from 'node:fs'
import test from 'node:test'
import assert from 'node:assert/strict'
import worker,{library} from './worker.mjs'

test('account isolation, retry, track order and stale writes',async()=>{
  const sqlite = new DatabaseSync(':memory:')
  sqlite.exec(readFileSync(new URL('schema.sql',import.meta.url),'utf8'))
  const db = {prepare(sql){
    const statement = sqlite.prepare(sql)
    return {bind:(...args)=>({
      run:()=>statement.run(...args),
      first:()=>statement.get(...args),
      all:()=>({results:statement.all(...args)})
    })}
  }}
  const request = item => new Request('https://example.org/v1/library',item && {method:'PUT',body:JSON.stringify(item)})
  const get = async user => (await library(request(),db,user)).json()
  const put = (item,user='A')=>library(request(item),db,user)
  assert.equal((await worker.fetch(request(),{})).status,401)
  const item={owner:(await get('A')).id,kind:'playlist',record_id:'one',revision:0,operation:'create',payload:['b','a','b']}
  assert.equal((await put(item)).status,200)
  assert.equal((await put(item)).status,200)
  assert.equal((await put(item,'B')).status,400)
  assert.deepEqual((await get('B')).records,[])
  const rows=(await get('A')).records
  assert.equal(rows.length,1)
  assert.deepEqual(rows[0].payload,item.payload)
  assert.equal((await put({...item,revision:1,operation:'delete',payload:null})).status,200)
  assert.equal((await put(item)).status,409)
  assert.equal((await get('A')).records[0].payload,null)
})
