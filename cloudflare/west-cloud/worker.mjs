const reply = (body, status = 200) => Response.json(body, {
  status, headers: { 'Cache-Control': 'no-store' }
})

async function subject(request, audience) {
  const token = request.headers.get('Authorization')?.match(/^Bearer ([\w.-]+)$/)?.[1]
  if (!token || !audience) return
  const [head, body, signature, ...extra] = token.split('.')
  if (!signature || extra.length) return
  const bytes = part => Uint8Array.from(atob(part.replace(/-/g,'+').replace(/_/g,'/')), c => c.charCodeAt(0))
  const decode = part => JSON.parse(new TextDecoder().decode(bytes(part)))
  const header = decode(head)
  if (header.alg !== 'RS256') return
  const response = await fetch('https://www.googleapis.com/oauth2/v3/certs')
  const jwk = (await response.json()).keys.find(k => k.kid === header.kid)
  if (!jwk) return
  const key = await crypto.subtle.importKey('jwk', jwk, {name:'RSASSA-PKCS1-v1_5', hash:'SHA-256'}, false, ['verify'])
  if (!await crypto.subtle.verify('RSASSA-PKCS1-v1_5',key,bytes(signature),new TextEncoder().encode(head+'.'+body))) return
  const claims = decode(body)
  if (!['accounts.google.com','https://accounts.google.com'].includes(claims.iss) ||
      claims.aud !== audience || !Number.isFinite(claims.exp) || claims.exp <= Date.now()/1000 ||
      typeof claims.sub !== 'string') return
  return claims.sub
}

export async function library(request, db, sub) {
  const url = new URL(request.url)
  if (url.pathname !== '/v1/library') return reply({},404)
  if (!['GET','PUT'].includes(request.method)) return reply({},405)
  await db.prepare('INSERT OR IGNORE INTO accounts VALUES (?,?)').bind(crypto.randomUUID(), sub).run()
  const {id} = await db.prepare('SELECT id FROM accounts WHERE google_subject=?').bind(sub).first()
  if (request.method === 'GET') {
    const records = await db.prepare('SELECT kind,record_id,revision,operation,payload FROM records WHERE owner=?').bind(id).all()
    return reply({id, records: records.results.map(row => ({...row,payload:JSON.parse(row.payload)}))})
  }
  const item = await request.json().catch(()=>null)
  const valid = value => typeof value === 'string' && value.length > 0 && value.length <= 256
  if (!item || item.owner !== id || !valid(item.record_id) || !valid(item.operation) ||
      !Number.isSafeInteger(item.revision) || item.revision < 0 ||
      !['playlist','favourite'].includes(item.kind) || !('payload' in item)) return reply({},400)
  const {kind,record_id,operation,revision,payload} = item
  const data = payload === null ? null : JSON.stringify(payload)
  if (data?.length > 250000) return reply({},413)
  const args = [id,kind,record_id]
  if (revision === 0) {
    await db.prepare('INSERT OR IGNORE INTO records VALUES (?,?,?,1,?,?)').bind(...args,operation,data).run()
  } else {
    await db.prepare('UPDATE records SET revision=revision+1,operation=?,payload=? WHERE owner=? AND kind=? AND record_id=? AND revision=? AND operation<>?')
      .bind(operation,data,...args,revision,operation).run()
  }
  const row = await db.prepare('SELECT revision,operation,payload FROM records WHERE owner=? AND kind=? AND record_id=?').bind(...args).first()
  return row?.operation === operation && row.payload === data ? reply({revision:row.revision}) : reply({conflict:true},409)
}

export default {
  async fetch(request,env) {
    const sub = await subject(request,env.GOOGLE_CLIENT_ID).catch(()=>null)
    if (sub && new URL(request.url).pathname === "/v1/insights") return insights(request,env.DB,sub)
    return sub ? library(request,env.DB,sub) : reply({},401)
  }
}

// Sessions are immutable. Device row IDs are never used for cross-device identity.
export async function insights(request, db, sub) {
  if (request.method !== 'POST') return reply({},405)
  if (Number(request.headers.get('content-length')) > 1500000) return reply({},413)
  const body = await request.json().catch(()=>null)
  if (!body || !Number.isSafeInteger(body.after) || body.after < 0 ||
      !Array.isArray(body.plays) || body.plays.length > 30) return reply({},400)
  const account = await db.prepare('SELECT id FROM accounts WHERE google_subject=?').bind(sub).first()
  if (!account || account.id !== body.owner) return reply({},403)
  const owner = account.id
  const str = v => typeof v === 'string' && v.length <= 8192
  const row = (v,n) => Array.isArray(v) && v.length === n && str(v[0]) && v[0].length > 0 &&
      v.every(x=>x===null || str(x))
  const credits = v => Array.isArray(v) && v.length <= 20 && v.every(x=>row(x,4))
  const writes = []
  for (const p of body.plays) {
    if (!p || !row(p.song,5) || !str(p.song[1]) || !credits(p.artists) || !credits(p.albums) ||
        ![p.start,p.end,p.ms].every(Number.isSafeInteger) || p.ms <= 0 ||
        typeof p.counted !== 'boolean') return reply({},400)
    const identity = JSON.stringify([p.song[0],p.start,p.end,p.ms])
    const payload = JSON.stringify(p)
    if (payload.length > 35000) return reply({},413)
    writes.push(db.prepare('INSERT OR IGNORE INTO insight_plays(owner,identity,payload) VALUES(?,?,?)')
      .bind(owner,identity,payload))
  }
  if ('moods' in body) {
    if (!Array.isArray(body.moods) || body.moods.length > 20 ||
        !body.moods.every(m=>str(m) && m.length<=120)) return reply({},400)
    writes.push(db.prepare('INSERT INTO insight_taste(owner,moods) VALUES(?,?) ON CONFLICT(owner) DO UPDATE SET moods=excluded.moods')
      .bind(owner,JSON.stringify(body.moods)))
  }
  const read = db.prepare('SELECT seq,payload FROM insight_plays WHERE owner=? AND seq>? ORDER BY seq LIMIT 30').bind(owner,body.after)
  const taste = db.prepare('SELECT moods FROM insight_taste WHERE owner=?').bind(owner)
  const result = await db.batch([...writes,read,taste])
  const rows = result[writes.length].results.map(r=>({seq:r.seq,play:JSON.parse(r.payload)}))
  return reply({rows,moods:JSON.parse(result[writes.length+1].results[0]?.moods ?? 'null')})
}
