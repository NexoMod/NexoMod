// Nexo server, Cloudflare Workers versiyasi (server.js dan)
import { DurableObject } from 'cloudflare:workers';
import crypto from 'node:crypto';
const env = { NO_MOJANG: false, MAIL_URL: '', MAIL_KEY: '' };
const sends = {};
let store, db, dirty = false;
const save = () => { dirty = true; };
const seen = {}, live = {}, inbox = {}, unread = {}, typing = {}, challenges = {}, fails = {};
const hash = t => crypto.createHash('sha256').update(t).digest('hex');
const rnd = () => crypto.randomBytes(16).toString('hex');
const own = (o, k) => Object.hasOwn(o, k) ? o[k] : null;
const drop = (a, x) => a.filter(v => v !== x);
const add = (a, x) => { if (!a.includes(x)) a.push(x); };
const no = (code, error) => [code, { error }];
const ok = (x = {}) => [200, { ok: true, ...x }];
const name = k => db.users[k].nick;
const str = (v, n) => String(v || '').slice(0, n);

const HEADERS = { 'User-Agent': 'Nexo-mod/0.1', 'Accept': 'application/json' };
const SOURCES = ['https://api.minecraftservices.com/minecraft/profile/lookup/name/',
  'https://api.mojang.com/users/profiles/minecraft/', 'https://playerdb.co/api/player/minecraft/'];
async function isPremium(nick) {
  if (env.NO_MOJANG) return false;
  for (const url of SOURCES) {
    try {
      const r = await fetch(url + nick, { headers: HEADERS, signal: AbortSignal.timeout(4000) });
      if (url.includes('playerdb')) {
        const j = await r.json();
        if (j.success === true) return true;
        if (String(j.code).includes('invalid_username')) return false;
      } else {
        if (r.status === 200) return true;
        if (r.status === 404 || r.status === 204) return false;
      }
    } catch {}
  }
  throw new Error('mojang');
}
// brauzerda /diag: qaysi xizmat javob berayotganini ko'rsatadi
async function diag() {
  const urls = [...SOURCES.map(u => u + 'Nx_itz_7741'),
    'https://sessionserver.mojang.com/session/minecraft/hasJoined?username=Nx_itz_7741&serverId=test'];
  const out = [];
  for (const url of urls) {
    try {
      const r = await fetch(url, { headers: HEADERS, signal: AbortSignal.timeout(4000) });
      out.push(`${r.status}  ${new URL(url).host}  ${(await r.text()).slice(0, 80)}`);
    } catch (e) { out.push(`XATO  ${new URL(url).host}  ${e.name}`); }
  }
  // pochta skripti: xat yubormasdan kalit va ruxsatni tekshiradi
  try {
    const r = await fetch(env.MAIL_URL, { method: 'POST', body: JSON.stringify({ key: env.MAIL_KEY }) });
    const t = (await r.text()).trim();
    out.push('POCHTA: ' + (t === 'no' ? 'MAIL_KEY bilan Code.gs dagi KEY bir xil emas'
      : /accounts\.google\.com|Sign in/i.test(t) || r.status === 401 || r.status === 403 ? 'Who has access: Anyone qilinmagan (status ' + r.status + ')'
      : r.status === 404 ? 'MAIL_URL notogri' : 'status ' + r.status + ' ' + t.replace(/<style[\s\S]*?<\/style>|<[^>]+>/g, ' ').replace(/\s+/g, ' ').slice(0, 300)));
  } catch (e) { out.push('POCHTA: MAIL_URL notogri (' + e.name + ')'); }
  return out.join('\n');
}
const scrypt = (p, salt) => crypto.scryptSync(p, salt, 32).toString('hex');
function session(u) {
  const token = rnd();
  u.sessions = [...u.sessions, hash(token)].slice(-5);
  save();
  return ok({ token });
}
const newUser = (nick, extra) => ({ nick, sessions: [], friends: [], incoming: [], bio: '', avatar: '', status: 'online', ...extra });

// cracked nick keyin premium bo'lib chiqsa, eski akkaunt butunlay o'chadi
function wipe(key) {
  for (const u of Object.values(db.users)) { u.friends = drop(u.friends, key); u.incoming = drop(u.incoming, key); }
  for (const g of Object.values(db.groups)) g.members = drop(g.members, key);
  for (const id of Object.keys(db.chats)) if (id.split(':').includes(key)) delete db.chats[id];
}

// akkaunt va unga tegishli ma'lumotlarni o'chiradi, email bo'shaydi
async function deleteAccount(key) {
  const avatar = db.users[key].avatar;
  wipe(key);
  delete db.users[key];
  for (const [id, g] of Object.entries(db.groups)) if (!g.members.length) delete db.groups[id];
  const gone = id => id.startsWith('g:') ? !db.groups[id.slice(2)] : id.split(':').includes(key);
  for (const id of Object.keys(db.chats)) if (gone(id)) delete db.chats[id];
  for (const id of Object.keys(db.pins)) if (gone(id)) delete db.pins[id];
  for (const [k, v] of await store.list({ prefix: 'm:' })) {
    if (k === 'm:' + avatar || gone(JSON.parse(v).owner)) await store.delete(k);
  }
  await store.delete('code:' + key);
  for (const map of [seen, live, inbox, unread, challenges, fails]) delete map[key];
  save();
}

// bitta manzil/IP ga ko'p xat ketmasligi uchun
function limited(id, max, ms) {
  const list = (sends[id] || []).filter(t => Date.now() - t < ms);
  sends[id] = list;
  if (list.length >= max) return true;
  list.push(Date.now());
  return false;
}
function gmail(value) {
  const m = String(value || '').trim().toLowerCase().match(/^([a-z0-9.+]{1,64})@gmail\.com$/);
  return m ? m[1].split('+')[0].replace(/\./g, '') + '@gmail.com' : null;
}

async function sendCode(b, nick, key) {
  const email = gmail(b.email);
  if (!email) return no(400, 'bad_email');
  if (await isPremium(nick)) return no(403, 'premium_nick');
  if (own(db.users, key)) return no(409, 'nick_taken');
  if (Object.values(db.users).some(u => u.email === email)) return no(409, 'email_taken');
  if (limited('e:' + email, 1, 60000) || limited('ip:' + b.ip, 5, 3600000) || limited('all', 80, 86400000)) return no(429, 'wait');
  const code = String(crypto.randomInt(100000, 1000000));
  await store.put('code:' + key, JSON.stringify({ email, hash: hash(code), until: Date.now() + 600000, tries: 0 }));
  const r = await fetch(env.MAIL_URL, { method: 'POST', body: JSON.stringify({ key: env.MAIL_KEY, email, nick, code }) });
  return (await r.text()).trim() === 'ok' ? ok() : no(503, 'mail_failed');
}

async function auth(path, b, nick, key) {
  let u = own(db.users, key);
  if (path === '/auth/status') return ok({ premium: await isPremium(nick), registered: !!u });
  if (path === '/auth/challenge') { challenges[key] = rnd(); return ok({ serverId: challenges[key] }); }
  if (path === '/auth/premium') {
    const id = challenges[key]; delete challenges[key];
    if (!id) return no(400, 'bad_request');
    const r = await fetch(`https://sessionserver.mojang.com/session/minecraft/hasJoined?username=${nick}&serverId=${id}`, { signal: AbortSignal.timeout(5000) });
    if (r.status !== 200) return no(403, 'not_premium');
    if (u && !u.premium) { wipe(key); u = null; }
    u ||= db.users[key] = newUser(nick, { premium: true });
    return session(u);
  }
  if (path === '/auth/code') return sendCode(b, nick, key);
  const password = String(b.password || '');
  if (password.length < 6 || password.length > 64) return no(400, 'short_password');
  if (path === '/auth/register') {
    if (await isPremium(nick)) return no(403, 'premium_nick');
    if (own(db.users, key)) return no(409, 'nick_taken');
    const raw = await store.get('code:' + key);
    const c = raw && JSON.parse(raw);
    if (!c || Date.now() > c.until || c.tries >= 5 || c.email !== gmail(b.email)) return no(403, 'bad_code');
    if (c.hash !== hash(String(b.code || '').trim())) {
      c.tries++;
      await store.put('code:' + key, JSON.stringify(c));
      return no(403, 'bad_code');
    }
    if (Object.values(db.users).some(u => u.email === c.email)) return no(409, 'email_taken');
    await store.delete('code:' + key);
    const salt = rnd();
    return session(db.users[key] = newUser(nick, { salt, pass: scrypt(password, salt), email: c.email }));
  }
  if (path === '/auth/login') {
    const f = fails[key] ||= { n: 0, until: 0 };
    if (Date.now() < f.until) return no(429, 'wait');
    if (!u || !u.pass || scrypt(password, u.salt) !== u.pass) {
      if (++f.n >= 5) { f.n = 0; f.until = Date.now() + 60000; }
      return no(403, 'wrong_password');
    }
    f.n = 0;
    return session(u);
  }
  return no(404, 'unknown');
}

function status(k) {
  if (db.users[k].status === 'offline' || Date.now() - (seen[k] || 0) > 15000) return 'offline';
  return live[k]?.hosting ? 'hosting' : live[k]?.ingame ? 'ingame' : 'online';
}
const card = k => ({ nick: name(k), status: status(k), bio: db.users[k].bio, avatar: db.users[k].avatar, premium: !!db.users[k].premium });
function storeMedia(owner, data) {
  const id = crypto.randomBytes(8).toString('hex');
  store.put('m:' + id, JSON.stringify({ owner, ...data }));
  return id;
}
const picture = b => Array.isArray(b.frames) && b.frames.length > 0 && b.frames.length <= 24 && b.frames.every(x => typeof x === 'string')
  ? { frames: b.frames, delay: Math.max(30, Number(b.delay) || 100) } : null;

// admin chiqib ketsa, navbatdagi a'zo admin bo'ladi
const adminOf = g => g.members.includes(g.admin) ? g.admin : g.members[0];

// suhbat: do'st bilan yoki guruhda
function conv(b, key) {
  if (b.group) {
    const g = own(db.groups, String(b.group));
    return g && g.members.includes(key) ? { id: 'g:' + b.group, members: g.members, tag: 'g:' + b.group } : null;
  }
  const t = String(b.to || '').toLowerCase();
  return db.users[key].friends.includes(t) ? { id: [key, t].sort().join(':'), members: [key, t], tag: name(key) } : null;
}
const inConv = (id, key) => id.startsWith('g:') ? !!own(db.groups, id.slice(2))?.members.includes(key)
  : id.split(':').includes(key) && id.split(':').every(k => k === key || db.users[key].friends.includes(k));

function chat(path, b, key) {
  const c = conv(b, key);
  if (!c) return no(403, 'not_friend');
  const list = db.chats[c.id] ||= [];
  const mine = b.group ? 'g:' + b.group : name(String(b.to).toLowerCase());
  if (path === '/chat_send') {
    const kind = ['text', 'image', 'voice', 'gift'].includes(b.kind) ? b.kind : 'text';
    const msg = { id: rnd(), from: name(key), kind, text: str(b.text, 200).trim(), reactions: {} };
    if (kind === 'image') {
      const p = picture(b);
      if (!p) return no(400, 'bad_request');
      msg.media = storeMedia(c.id, p);
    } else if (kind === 'voice') {
      if (typeof b.audio !== 'string' || !b.audio) return no(400, 'bad_request');
      msg.media = storeMedia(c.id, { audio: b.audio });
    } else if (!msg.text) return no(400, 'bad_request');
    list.push(msg);
    db.chats[c.id] = list.slice(-100);
    const group = b.group ? db.groups[String(b.group)].name : '';
    for (const m of c.members) if (m !== key) {
      add(unread[m] ||= [], c.tag);
      const note = { type: 'msg', from: name(key), address: '', group, tag: c.tag, time: Date.now(),
        text: kind === 'text' || kind === 'gift' ? msg.text : kind === 'image' ? 'Rasm' : 'Ovozli xabar' };
      inbox[m] = [...(inbox[m] || []), note].slice(-20);
    }
    delete typing[c.id]?.[key];
    save();
  } else if (path === '/react' || path === '/pin') {
    const msg = list.find(m => m.id === b.msg);
    if (!msg) return no(404, 'no_message');
    if (path === '/pin') db.pins[c.id] = db.pins[c.id] === msg.id ? '' : msg.id;
    else {
      const e = str(b.emoji, 4);
      if (!['❤', '👍', '😂', '🔥'].includes(e)) return no(400, 'bad_request');
      const who = msg.reactions[e] || [];
      msg.reactions[e] = who.includes(name(key)) ? drop(who, name(key)) : [...who, name(key)];
      if (!msg.reactions[e].length) delete msg.reactions[e];
    }
    save();
  } else {
    unread[key] = drop(unread[key] || [], mine);
    if (b.typing === true) (typing[c.id] ||= {})[key] = Date.now();
  }
  const pin = (db.chats[c.id] || []).find(m => m.id === db.pins[c.id]);
  return ok({
    messages: db.chats[c.id].slice(-30), pinned: pin ? `${pin.from}: ${pin.text || pin.kind}` : '',
    typing: Object.entries(typing[c.id] || {}).filter(([k, t]) => k !== key && Date.now() - t < 5000).map(([k]) => name(k))
  });
}

async function dropChat(id) {
  delete db.chats[id];
  delete db.pins[id];
  for (const [k, v] of await store.list({ prefix: 'm:' })) if (JSON.parse(v).owner === id) await store.delete(k);
}

async function handle(path, b) {
  const nick = String(b.nick || ''), key = nick.toLowerCase();
  if (!/^[A-Za-z0-9_]{3,16}$/.test(nick)) return no(400, 'bad_request');
  if (path.startsWith('/auth/')) return auth(path, b, nick, key);
  const me = own(db.users, key);
  if (!me || !me.sessions.includes(hash(String(b.token || '')))) return no(401, 'not_auth');
  seen[key] = Date.now();
  const tKey = String(b.target || '').toLowerCase(), t = own(db.users, tKey);

  if (path === '/state') {
    live[key] = { hosting: b.hosting === true, ingame: b.ingame === true };
    const events = (inbox[key] || []).filter(e => Date.now() - e.time < 60000);
    inbox[key] = [];
    return ok({
      events, unread: unread[key] || [], me: { ...card(key), status: me.status },
      friends: me.friends.map(card), incoming: me.incoming.map(name),
      groups: Object.entries(db.groups).filter(([, g]) => g.members.includes(key))
        .map(([id, g]) => ({ id, name: g.name, members: g.members.map(name),
          admin: name(adminOf(g)), avatar: g.avatar || '' }))
    });
  }
  if (path === '/account_delete') {
    // cracked akkaunt parolni qayta kiritadi
    if (!me.premium) {
      const f = fails[key] ||= { n: 0, until: 0 };
      if (Date.now() < f.until) return no(429, 'wait');
      if (scrypt(String(b.password || ''), me.salt) !== me.pass) {
        if (++f.n >= 5) { f.n = 0; f.until = Date.now() + 60000; }
        return no(403, 'wrong_password');
      }
    }
    await deleteAccount(key);
    return ok();
  }
  if (path === '/search') {
    const q = String(b.query || '').toLowerCase();
    return ok({ results: q.length < 2 ? [] : Object.keys(db.users).filter(k => k !== key && k.startsWith(q)).slice(0, 5).map(name) });
  }
  if (path === '/profile_set') {
    if (typeof b.bio === 'string') me.bio = b.bio.slice(0, 100);
    if (b.status === 'online' || b.status === 'offline') me.status = b.status;
    const p = picture(b);
    if (p) me.avatar = storeMedia('avatar', p);
    save();
    return ok();
  }
  if (path === '/media') {
    const raw = /^[0-9a-f]{16}$/.test(b.id) && await store.get('m:' + b.id);
    if (!raw) return no(404, 'no_media');
    const data = JSON.parse(raw);
    return data.owner === 'avatar' || inConv(data.owner, key) ? ok(data) : no(403, 'forbidden');
  }
  if (['/chat', '/chat_send', '/react', '/pin'].includes(path)) return chat(path, b, key);
  if (path === '/group_create') {
    const members = (Array.isArray(b.members) ? b.members : []).map(m => String(m).toLowerCase()).filter(m => me.friends.includes(m));
    if (!members.length || !str(b.name, 24).trim()) return no(400, 'bad_request');
    db.groups[rnd()] = { name: str(b.name, 24).trim(), members: [...new Set([key, ...members])].slice(0, 10), admin: key };
    save();
    return ok();
  }
  if (path === '/group_leave') {
    const g = own(db.groups, String(b.group));
    if (g) {
      g.members = drop(g.members, key);
      unread[key] = drop(unread[key] || [], 'g:' + b.group);
      if (!g.members.length) { await dropChat('g:' + b.group); delete db.groups[b.group]; }
      save();
    }
    return ok();
  }
  if (['/group_add', '/group_kick', '/group_avatar'].includes(path)) {
    const g = own(db.groups, String(b.group));
    if (!g || !g.members.includes(key)) return no(404, 'no_group');
    if (adminOf(g) !== key) return no(403, 'not_admin');
    if (path === '/group_avatar') {
      const p = picture(b);
      if (!p) return no(400, 'bad_request');
      g.avatar = storeMedia('avatar', p);
    } else if (path === '/group_add') {
      if (!me.friends.includes(tKey) || g.members.length >= 10) return no(400, 'bad_request');
      add(g.members, tKey);
    } else {
      if (tKey === key || !g.members.includes(tKey)) return no(400, 'bad_request');
      g.members = drop(g.members, tKey);
      unread[tKey] = drop(unread[tKey] || [], 'g:' + b.group);
    }
    g.admin = key;
    save();
    return ok();
  }
  if (!t || tKey === key) return no(404, 'no_user');
  const link = () => { add(me.friends, tKey); add(t.friends, key);
    me.incoming = drop(me.incoming, tKey); t.incoming = drop(t.incoming, key); };
  if (path === '/send') {
    if (!me.friends.includes(tKey)) return no(403, 'not_friend');
    if (!['join', 'invite', 'accept', 'deny'].includes(b.type)) return no(400, 'bad_request');
    const q = (inbox[tKey] || []).filter(e => !(e.from === me.nick && e.type === b.type));
    q.push({ from: me.nick, type: b.type, text: str(b.text, 100), address: str(b.address, 200), time: Date.now() });
    inbox[tKey] = q.slice(-20);
    return ok();
  }
  if (path === '/request') {
    if (me.incoming.includes(tKey)) link();
    else if (!me.friends.includes(tKey)) add(t.incoming, key);
  } else if (path === '/accept') {
    if (!me.incoming.includes(tKey)) return no(409, 'no_request');
    link();
  } else if (path === '/decline') me.incoming = drop(me.incoming, tKey);
  else if (path === '/remove') {
    me.friends = drop(me.friends, tKey); t.friends = drop(t.friends, key);
    await dropChat([key, tKey].sort().join(':'));
    unread[key] = drop(unread[key] || [], t.nick);
    unread[tKey] = drop(unread[tKey] || [], me.nick);
  }
  else return no(404, 'unknown');
  save();
  return ok();
}

// faqat o'zgargan yozuvlarni saqlaydi (bepul tarifda yozish limiti bor)
const written = new Map();
async function persist() {
  dirty = false;
  const now = new Map([['groups', db.groups], ['pins', db.pins]]);
  for (const [k, v] of Object.entries(db.users)) now.set('u:' + k, v);
  for (const [k, v] of Object.entries(db.chats)) now.set('c:' + k, v);
  for (const [k, v] of now) {
    const text = JSON.stringify(v);
    if (written.get(k) !== text) { await store.put(k, text); written.set(k, text); }
  }
  for (const k of [...written.keys()]) if (!now.has(k)) { await store.delete(k); written.delete(k); }
}

export class Nexo extends DurableObject {
  constructor(ctx, e) {
    super(ctx, e);
    store = ctx.storage;
    env.NO_MOJANG = !!e.NO_MOJANG;
    env.MAIL_URL = e.MAIL_URL;
    env.MAIL_KEY = e.MAIL_KEY;
    ctx.blockConcurrencyWhile(async () => {
      db = { users: {}, chats: {}, pins: {}, groups: {} };
      for (const prefix of ['u:', 'c:']) {
        for (const [k, v] of await store.list({ prefix })) {
          db[prefix === 'u:' ? 'users' : 'chats'][k.slice(2)] = JSON.parse(v);
          written.set(k, v);
        }
      }
      for (const k of ['groups', 'pins']) {
        const v = await store.get(k);
        if (v) { db[k] = JSON.parse(v); written.set(k, v); }
      }
    });
  }

  async fetch(request) {
    const path = new URL(request.url).pathname;
    if (path === '/diag') return new Response(await diag());
    if (request.method !== 'POST') return new Response('Nexo server ishlayapti');
    const body = await request.text();
    const limit = ['/chat_send', '/profile_set', '/group_avatar'].includes(path) ? 1_500_000 : 4096;
    if (body.length > limit) return Response.json({ error: 'too_big' }, { status: 413 });
    let out;
    try {
      const data = JSON.parse(body) || {};
      data.ip = request.headers.get('CF-Connecting-IP') || '';
      out = await handle(path, data);
    } catch { out = no(503, 'server_error'); }
    if (dirty) await persist();
    return Response.json(out[1], { status: out[0] });
  }
}

export default {
  fetch: (request, e) => e.NEXO.get(e.NEXO.idFromName('main')).fetch(request)
};
