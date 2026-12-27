'use strict';
// Records the Charabodol how-to guide scene by scene from the running app (demo database), with
// in-page effects (step badges, icon callouts, click ripples, success bursts) and a timed event log
// that assemble.py turns into sound effects.
// Usage: node record.cjs [--rehearse] [--from s6] [--only s3]
const { chromium } = require('playwright');
const fs = require('fs');
const path = require('path');

const HERE = __dirname;
const ROOT = path.join(HERE, 'work'); // frames, audio durations, listings.json, deal id (gitignored)
const WEB = 'http://localhost:3000/bn';
const API = 'http://localhost:8080/api/v1';
const bn = JSON.parse(fs.readFileSync(path.join(HERE, '../../frontend/messages/bn.json'), 'utf8'));
const accounts = fs.readFileSync(path.join(HERE, '../dev-accounts.local.md'), 'utf8');
const PASSWORD = /DEMO_PASSWORD: `([^`]+)`/.exec(accounts)[1];
const DUR = JSON.parse(fs.readFileSync(path.join(ROOT, 'audio', 'durations.json'), 'utf8'));
const LISTINGS = JSON.parse(fs.readFileSync(path.join(ROOT, 'listings.json'), 'utf8'));
const REHEARSE = process.argv.includes('--rehearse');
const FROM = process.argv.includes('--from') ? process.argv[process.argv.indexOf('--from') + 1] : null;
const ONLY = process.argv.includes('--only') ? process.argv[process.argv.indexOf('--only') + 1] : null;
const T = (k) => k.split('.').reduce((o, p) => o[p], bn);
const email = (u) => `demo-${u}@example.com`;
// Brand name for the end card, from the one place the app keeps it (CLAUDE.md).
const NAME_BN = /nameBn: "([^"]+)"/.exec(fs.readFileSync(path.join(HERE, '../../frontend/src/config/site.ts'), 'utf8'))[1];

// Lucide icon paths (ISC licence), drawn inline so the overlay needs no network.
const ICONS = {
  search: '<circle cx="11" cy="11" r="8"/><path d="m21 21-4.3-4.3"/>',
  tag: '<path d="M12.586 2.586A2 2 0 0 0 11.172 2H4a2 2 0 0 0-2 2v7.172a2 2 0 0 0 .586 1.414l8.704 8.704a2.426 2.426 0 0 0 3.42 0l6.58-6.58a2.426 2.426 0 0 0 0-3.42z"/><circle cx="7.5" cy="7.5" r="1"/>',
  truck: '<path d="M14 18V6a2 2 0 0 0-2-2H4a2 2 0 0 0-2 2v11a1 1 0 0 0 1 1h2"/><path d="M15 18H9"/><path d="M19 18h2a1 1 0 0 0 1-1v-3.65a1 1 0 0 0-.22-.624l-3.48-4.35A1 1 0 0 0 17.52 8H14"/><circle cx="17" cy="18" r="2"/><circle cx="7" cy="18" r="2"/>',
  cash: '<rect width="20" height="12" x="2" y="6" rx="2"/><circle cx="12" cy="12" r="2"/><path d="M6 12h.01M18 12h.01"/>',
  bell: '<path d="M6 8a6 6 0 0 1 12 0c0 7 3 9 3 9H3s3-2 3-9"/><path d="M10.3 21a1.94 1.94 0 0 0 3.4 0"/>',
  chat: '<path d="M7.9 20A9 9 0 1 0 4 16.1L2 22Z"/>',
  shield: '<path d="M20 13c0 5-3.5 7.5-7.66 8.95a1 1 0 0 1-.67-.01C7.5 20.5 4 18 4 13V6a1 1 0 0 1 1-1c2 0 4.5-1.2 6.24-2.72a1.17 1.17 0 0 1 1.52 0C14.51 3.81 17 5 19 5a1 1 0 0 1 1 1z"/><path d="m9 12 2 2 4-4"/>',
  calendar: '<rect width="18" height="18" x="3" y="4" rx="2"/><path d="M16 2v4M8 2v4M3 10h18"/>',
  star: '<polygon points="12 2 15.09 8.26 22 9.27 17 14.14 18.18 21.02 12 17.77 5.82 21.02 7 14.14 2 9.27 8.91 8.26 12 2"/>',
  swap: '<path d="M8 3 4 7l4 4"/><path d="M4 7h16"/><path d="m16 21 4-4-4-4"/><path d="M20 17H4"/>',
  gift: '<rect x="3" y="8" width="18" height="4" rx="1"/><path d="M12 8v13"/><path d="M19 12v7a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2v-7"/><path d="M7.5 8a2.5 2.5 0 0 1 0-5A4.8 8 0 0 1 12 8a4.8 8 0 0 1 4.5-5 2.5 2.5 0 0 1 0 5"/>',
  camera: '<path d="M14.5 4h-5L7 7H4a2 2 0 0 0-2 2v9a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2V9a2 2 0 0 0-2-2h-3l-2.5-3z"/><circle cx="12" cy="13" r="3"/>',
  check: '<path d="M20 6 9 17l-5-5"/>',
  sparkles: '<path d="M9.937 15.5A2 2 0 0 0 8.5 14.063l-6.135-1.582a.5.5 0 0 1 0-.962L8.5 9.936A2 2 0 0 0 9.937 8.5l1.582-6.135a.5.5 0 0 1 .963 0L14.063 8.5A2 2 0 0 0 15.5 9.937l6.135 1.581a.5.5 0 0 1 0 .964L15.5 14.063a2 2 0 0 0-1.437 1.437l-1.582 6.135a.5.5 0 0 1-.963 0z"/>',
  sprout: '<path d="M7 20h10"/><path d="M10 20c5.5-2.5.8-6.4 3-10"/><path d="M9.5 9.4c1.1.8 1.8 2.2 2.3 3.7-2 .4-3.5.4-4.8-.3-1.2-.6-2.3-1.9-3-4.2 2.8-.5 4.4 0 5.5.8z"/><path d="M14.1 6a7 7 0 0 0-1.1 4c1.9-.1 3.3-.6 4.3-1.4 1-1 1.6-2.3 1.7-4.6-2.7.1-4 1-4.9 2z"/>',
};

// ---- page overlay: cursor + effects (re-injected on every navigation) ----
const OVERLAY = `(() => {
  const ICONS = ${JSON.stringify(ICONS)};
  const svg = (name, size, color) => '<svg width="' + size + '" height="' + size + '" viewBox="0 0 24 24" fill="none" stroke="' + color + '" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round">' + ICONS[name] + '</svg>';
  const CSS = \`
    nextjs-portal{display:none!important} html{scrollbar-width:none}
    .fx{position:fixed;z-index:2147483646;pointer-events:none;font-family:var(--font-bengali),'Noto Sans Bengali',sans-serif}
    @keyframes fxPop{0%{transform:scale(.3) translateY(14px);opacity:0}55%{transform:scale(1.08);opacity:1}78%{transform:scale(.97)}100%{transform:scale(1)}}
    @keyframes fxOut{to{transform:scale(.85) translateY(-6px);opacity:0}}
    @keyframes fxSlide{0%{transform:translateX(-40px);opacity:0}70%{transform:translateX(4px);opacity:1}100%{transform:none}}
    @keyframes fxRipple{0%{transform:translate(-50%,-50%) scale(.2);opacity:.7}100%{transform:translate(-50%,-50%) scale(1.6);opacity:0}}
    @keyframes fxRing{0%{transform:scale(.6);opacity:.9}100%{transform:scale(2.2);opacity:0}}
    @keyframes fxDot{0%{transform:translate(0,0) scale(1);opacity:1}100%{transform:translate(var(--dx),var(--dy)) scale(.2);opacity:0}}
    @keyframes fxFloat{0%,100%{transform:translateY(0)}50%{transform:translateY(-4px)}}
    .fx-chip{display:flex;align-items:center;gap:10px;padding:8px 16px 8px 8px;border-radius:999px;background:#fff;color:#0f3d2b;font-size:17px;font-weight:600;box-shadow:0 10px 30px rgba(15,61,43,.22),0 0 0 1px rgba(15,61,43,.08);animation:fxPop .55s cubic-bezier(.2,.9,.3,1.3) both, fxFloat 2.4s ease-in-out .6s infinite;white-space:nowrap}
    .fx-chip i{display:grid;place-items:center;width:34px;height:34px;border-radius:999px;background:#167a52;flex:none}
    .fx-chip.warm i{background:#e8833a} .fx-chip.red i{background:#d93b4a}
    .fx-step{display:flex;align-items:center;gap:10px;padding:10px 18px 10px 10px;border-radius:16px;background:#0f3d2b;color:#fff;font-size:18px;font-weight:600;box-shadow:0 12px 30px rgba(0,0,0,.25);animation:fxSlide .5s cubic-bezier(.2,.9,.3,1.2) both}
    .fx-step b{display:grid;place-items:center;width:30px;height:30px;border-radius:10px;background:#2fb37a;font-size:16px}
    .fx-ripple{width:70px;height:70px;border-radius:999px;border:3px solid #2fb37a;background:rgba(47,179,122,.18);animation:fxRipple .6s ease-out forwards}
    .fx-done{inset:0;display:grid;place-items:center;background:rgba(15,26,22,.18);animation:fxPop .3s ease-out both}
    .fx-done .card{display:grid;justify-items:center;gap:12px;padding:26px 40px;border-radius:28px;background:#fff;box-shadow:0 30px 80px rgba(0,0,0,.3);animation:fxPop .6s cubic-bezier(.2,.9,.3,1.35) both;position:relative}
    .fx-done .tick{display:grid;place-items:center;width:84px;height:84px;border-radius:999px;background:#167a52;position:relative}
    .fx-done .tick::after{content:'';position:absolute;inset:0;border-radius:999px;border:4px solid #2fb37a;animation:fxRing .9s ease-out .15s both}
    .fx-done .dot{position:absolute;left:50%;top:60px;width:10px;height:10px;border-radius:99px;animation:fxDot .8s ease-out .1s both}
    .fx-done p{margin:0;font-size:24px;font-weight:700;color:#0f3d2b}
    .fx-end{inset:0;display:grid;place-items:center;background:radial-gradient(70% 60% at 30% 70%,#1f8a5f 0%,transparent 60%),linear-gradient(160deg,#0b4d36,#0f1a16);animation:fxPop .7s ease-out both}
    .fx-end .in{display:grid;justify-items:center;gap:18px;color:#fff;text-align:center}
    .fx-end .logo{display:grid;place-items:center;width:110px;height:110px;border-radius:32px;background:#167a52;box-shadow:0 20px 50px rgba(47,179,122,.45);animation:fxPop .8s cubic-bezier(.2,.9,.3,1.4) .2s both}
    .fx-end h1{margin:0;font-size:72px;font-weight:700;animation:fxPop .7s ease-out .45s both}
    .fx-end p{margin:0;font-size:28px;opacity:.85;animation:fxPop .7s ease-out .7s both}
    .fx-end .pills{display:flex;gap:12px;animation:fxPop .7s ease-out .95s both}
    .fx-end .pills span{padding:8px 18px;border-radius:999px;background:rgba(255,255,255,.12);border:1px solid rgba(255,255,255,.25);font-size:20px}
  \`;
  const mount = () => {
    if (document.getElementById('demo-cursor')) return;
    const s = document.createElement('style'); s.textContent = CSS; document.head.appendChild(s);
    const c = document.createElement('div');
    c.id = 'demo-cursor';
    c.innerHTML = '<svg width="26" height="26" viewBox="0 0 24 24"><path d="M5 3L19 12L12 13L9 20L5 3Z" fill="white" stroke="black" stroke-width="1.5" stroke-linejoin="round"/></svg>';
    const p = JSON.parse(sessionStorage.getItem('demo-cursor') || '[640,360]');
    c.style.cssText = 'position:fixed;z-index:2147483647;pointer-events:none;width:26px;height:26px;transition:transform .12s;filter:drop-shadow(1px 2px 2px rgba(0,0,0,.35));left:' + p[0] + 'px;top:' + p[1] + 'px';
    document.body.appendChild(c);
    addEventListener('mousemove', (e) => {
      c.style.left = e.clientX + 'px'; c.style.top = e.clientY + 'px';
      sessionStorage.setItem('demo-cursor', JSON.stringify([e.clientX, e.clientY]));
    }, true);
    addEventListener('mousedown', (e) => { c.style.transform = 'scale(.82)'; window.__fx.ripple(e.clientX, e.clientY); }, true);
    addEventListener('mouseup', () => { c.style.transform = ''; }, true);
  };
  const add = (cls, html, style, ms) => {
    const el = document.createElement('div');
    el.className = 'fx ' + cls; el.innerHTML = html; if (style) el.style.cssText = style;
    document.body.appendChild(el);
    if (ms) setTimeout(() => { el.style.animation = 'fxOut .35s ease-in forwards'; setTimeout(() => el.remove(), 400); }, ms);
    return el;
  };
  window.__fx = {
    ripple: (x, y) => add('fx-ripple', '', 'left:' + x + 'px;top:' + y + 'px', 0) && setTimeout(() => document.querySelectorAll('.fx-ripple').forEach((r) => r.remove()), 700),
    chip: (icon, text, x, y, tone, ms) => add('fx-chip' + (tone ? ' ' + tone : ''), '<i>' + svg(icon, 18, '#fff') + '</i>' + text, 'left:' + x + 'px;top:' + y + 'px', ms || 2600),
    step: (n, icon, text) => { document.querySelectorAll('.fx-step').forEach((e) => e.remove()); add('fx-step', '<b>' + n + '</b>' + svg(icon, 20, '#9fe5c4') + text, 'left:24px;top:112px', 0); },
    clearStep: () => document.querySelectorAll('.fx-step').forEach((e) => e.remove()),
    done: (text) => {
      const colors = ['#2fb37a', '#e8833a', '#f2c94c', '#d93b4a', '#167a52'];
      let dots = '';
      for (let i = 0; i < 14; i++) { const a = (i / 14) * Math.PI * 2; dots += '<span class="dot" style="background:' + colors[i % 5] + ';--dx:' + Math.round(Math.cos(a) * 120) + 'px;--dy:' + Math.round(Math.sin(a) * 90) + 'px"></span>'; }
      add('fx-done', '<div class="card"><div class="tick">' + svg('check', 46, '#fff') + '</div>' + dots + '<p>' + text + '</p></div>', '', 1500);
    },
    end: (name, line, pills) => add('fx-end', '<div class="in"><div class="logo">' + svg('sprout', 60, '#fff') + '</div><h1>' + name + '</h1><p>' + line + '</p><div class="pills">' + pills.map((p) => '<span>' + p + '</span>').join('') + '</div></div>', '', 0),
  };
  if (document.readyState === 'loading') addEventListener('DOMContentLoaded', mount); else mount();
})();`;

// ---- timed event log for sound effects ----
let events = null;
const ev = (type, extra = {}) => { if (events) events.push({ type, at: Date.now(), ...extra }); };

// Effects; each logs its sound cue.
const fx = {
  chip: async (page, icon, text, x, y, { tone, ms, sound = 'pop' } = {}) => {
    await page.evaluate(([i, t, x2, y2, to, m]) => window.__fx.chip(i, t, x2, y2, to, m), [icon, text, x, y, tone || '', ms || 0]);
    ev(sound);
  },
  near: async (page, loc, icon, text, opts = {}) => {
    const box = await (typeof loc === 'string' ? page.locator(loc).first() : loc).boundingBox();
    const { dx = 0, dy = -62 } = opts;
    await fx.chip(page, icon, text, Math.max(16, Math.min(1000, (box ? box.x : 600) + dx)), Math.max(96, (box ? box.y : 300) + dy), opts);
  },
  step: async (page, n, icon, text) => { await page.evaluate(([a, b, c]) => window.__fx.step(a, b, c), [n, icon, text]); ev('step'); },
  done: async (page, text) => { await page.evaluate((t) => window.__fx.done(t), text); ev('success'); },
};

// ---- API for the "other side" between scenes ----
async function api(method, p, body, user) {
  const headers = { 'Content-Type': 'application/json' };
  if (user) {
    const r = await fetch(`${API}/auth/login`, { method: 'POST', headers, body: JSON.stringify({ email: email(user), password: PASSWORD }) });
    headers.Authorization = 'Bearer ' + (await r.json()).accessToken;
  }
  const r = await fetch(API + p, { method, headers, body: body ? JSON.stringify(body) : undefined });
  const text = await r.text();
  if (!r.ok) throw new Error(`${method} ${p} → ${r.status} ${text}`);
  return text ? JSON.parse(text) : null;
}

// ---- helpers (skill: move before click, type visibly, fail loudly) ----
async function moveTo(page, loc, label) {
  const el = typeof loc === 'string' ? page.locator(loc).first() : loc;
  await el.waitFor({ state: 'visible', timeout: 10000 }).catch(() => { throw new Error(`not visible: ${label}`); });
  await el.scrollIntoViewIfNeeded();
  await page.waitForTimeout(250);
  const box = await el.boundingBox();
  if (box) await page.mouse.move(box.x + box.width / 2, box.y + box.height / 2, { steps: 18 });
  await page.waitForTimeout(350);
  return el;
}
async function click(page, loc, label, after = 900) {
  const el = await moveTo(page, loc, label);
  if (!REHEARSE || label.startsWith('nav:') || label.startsWith('safe:')) { ev('click'); await el.click(); }
  console.log('  ok', label);
  await page.waitForTimeout(after);
}
async function type(page, loc, text, label, delay = 55) {
  const el = await moveTo(page, loc, label);
  ev('click');
  await el.click();
  ev('typing', { chars: [...text].length, delay });
  await el.pressSequentially(text, { delay });
  console.log('  ok', label);
  await page.waitForTimeout(400);
}
async function smoothScroll(page, y, ms = 1500) {
  await page.evaluate(([top]) => window.scrollTo({ top, behavior: 'smooth' }), [y]);
  await page.waitForTimeout(ms);
}
async function go(page, url) {
  await page.goto(url, { waitUntil: 'networkidle' });
  await page.waitForTimeout(600);
}

// ---- frame capture per scene ----
async function scene(name, page, fn) {
  if (ONLY && ONLY !== name) return;
  if (FROM && name < FROM) return;
  console.log('scene', name);
  const frames = [];
  events = [];
  const started = Date.now();
  if (!REHEARSE) {
    await page.screencast.start({ size: { width: 1920, height: 1080 }, quality: 92,
      onFrame: (f) => frames.push({ data: f.data, at: Date.now() }) });
  }
  await fn();
  const minMs = (DUR[name] + 0.9) * 1000;
  const spent = Date.now() - started;
  if (!REHEARSE && spent < minMs) await page.waitForTimeout(minMs - spent);
  await page.evaluate(() => window.__fx && window.__fx.clearStep());
  if (REHEARSE) return;
  await page.waitForTimeout(120);
  const ended = Date.now();
  await page.screencast.stop();
  const dir = path.join(ROOT, 'frames', name);
  fs.rmSync(dir, { recursive: true, force: true });
  fs.mkdirSync(dir, { recursive: true });
  // Variable frame rate list for ffmpeg's concat demuxer: each frame lasts until the next one.
  const lines = [];
  frames.forEach((f, i) => {
    const file = `${String(i).padStart(5, '0')}.jpg`;
    fs.writeFileSync(path.join(dir, file), f.data);
    const next = i + 1 < frames.length ? frames[i + 1].at : ended;
    lines.push(`file '${file}'`, `duration ${((next - f.at) / 1000).toFixed(3)}`);
  });
  lines.push(`file '${String(frames.length - 1).padStart(5, '0')}.jpg'`);
  fs.writeFileSync(path.join(dir, 'list.txt'), lines.join('\n'));
  const t0 = frames[0].at;
  fs.writeFileSync(path.join(dir, 'meta.json'), JSON.stringify({
    frames: frames.length, seconds: (ended - t0) / 1000,
    events: events.map(({ at, ...e }) => ({ ...e, t: Math.max(0, (at - t0) / 1000) })),
  }));
  console.log(`  ${frames.length} frames, ${((ended - t0) / 1000).toFixed(1)}s, ${events.length} sound cues`);
}

async function contextFor(browser, user) {
  const ctx = await browser.newContext({ viewport: { width: 1280, height: 720 }, deviceScaleFactor: 1.5, locale: 'bn-BD', timezoneId: 'Asia/Dhaka' });
  await ctx.addInitScript(OVERLAY);
  if (user) {
    const r = await ctx.request.post(`${API}/auth/login`, { data: { email: email(user), password: PASSWORD } });
    if (!r.ok()) throw new Error('login failed for ' + user);
    // The app only trades the refresh cookie for a session when this hint says it has one.
    await ctx.addInitScript(() => localStorage.setItem('ps_has_session', '1'));
  }
  return ctx;
}

(async () => {
  const browser = await chromium.launch({ channel: 'chrome', headless: true });
  const tanvirCtx = await contextFor(browser, 'tanvir');
  const nusratCtx = await contextFor(browser, 'nusrat');
  const tanvir = await tanvirCtx.newPage();
  const nusrat = await nusratCtx.newPage();
  // Some actions ask "are you sure?" with window.confirm; answer yes like a person would.
  for (const p of [tanvir, nusrat]) p.on('dialog', (d) => d.accept());
  const snake = LISTINGS['স্নেক প্ল্যান্ট, টবসহ'];
  const rose = LISTINGS['লাল গোলাপের চারা'];
  let dealId = fs.existsSync(path.join(ROOT, 'deal.txt')) ? fs.readFileSync(path.join(ROOT, 'deal.txt'), 'utf8').trim() : null;

  try {
    await go(tanvir, WEB);
    await scene('s1', tanvir, async () => {
      await tanvir.waitForTimeout(2600);
      // "গাছ বদল … ফ্রিতে … বিক্রিও": the three ways, popping in as they're named.
      // Either side of the headline, where the hero is empty; they leave together.
      await fx.chip(tanvir, 'swap', 'বদল', 96, 250, { ms: 5200 });
      await tanvir.waitForTimeout(1300);
      await fx.chip(tanvir, 'gift', 'ফ্রি', 1070, 300, { tone: 'warm', ms: 3900 });
      await tanvir.waitForTimeout(1300);
      await fx.chip(tanvir, 'tag', 'বিক্রি', 120, 360, { tone: 'red', ms: 2600 });
      await tanvir.waitForTimeout(1600);
      await moveTo(tanvir, tanvir.getByRole('button', { name: T('Home.guide.watch') }), 'guide button');
      await smoothScroll(tanvir, 900, 1800);
      await smoothScroll(tanvir, 1700, 1800);
      await smoothScroll(tanvir, 2500, 1800);
    });

    await scene('s2', tanvir, async () => {
      await smoothScroll(tanvir, 0, 900);
      await click(tanvir, tanvir.getByRole('link', { name: T('Header.browse') }).first(), 'nav: browse', 1200);
      await fx.step(tanvir, '১', 'search', 'গাছ খুঁজুন');
      await tanvir.waitForTimeout(800);
      const typeSelect = tanvir.getByLabel(T('Browse.type'));
      await moveTo(tanvir, typeSelect, 'type filter');
      ev('click');
      await typeSelect.selectOption('SELL');
      await fx.near(tanvir, typeSelect, 'tag', 'ধরন: বিক্রি', { dy: -58 });
      await tanvir.waitForTimeout(900);
      await click(tanvir, tanvir.getByRole('button', { name: T('Browse.apply') }).first(), 'nav: apply filter', 1800);
      await fx.step(tanvir, '১', 'search', 'গাছ খুঁজুন');
      for (const card of (await tanvir.locator('main a[href*="/listings/"]').all()).slice(0, 3)) {
        await moveTo(tanvir, card, 'card'); await tanvir.waitForTimeout(450);
      }
    });

    await scene('s3', tanvir, async () => {
      await click(tanvir, tanvir.locator(`main a[href$="/listings/${snake}"]`).first(), 'nav: snake card', 1800);
      await fx.step(tanvir, '২', 'tag', 'কিনুন বা চেয়ে নিন');
      await moveTo(tanvir, tanvir.locator('main h1').first(), 'title'); await tanvir.waitForTimeout(500);
      const price = tanvir.locator('main p.text-2xl').first();
      await moveTo(tanvir, price, 'price');
      await fx.near(tanvir, price, 'tag', 'দাম ৩৫০৳', { dx: 150, dy: -6 });
      await tanvir.waitForTimeout(1100);
      await smoothScroll(tanvir, 520, 1300);
      const radio = tanvir.getByLabel(/বাসায় ডেলিভারি/);
      await click(tanvir, radio, 'safe: delivery radio', 300);
      await fx.near(tanvir, radio, 'truck', 'বাসায় ডেলিভারি', { dx: -250, dy: -10 });
      await tanvir.waitForTimeout(500);
      await type(tanvir, tanvir.getByLabel(T('Deal.addressLabel')), 'মিরপুর ১০, রোড ৩, বাসা ১৪', 'address');
      const total = tanvir.getByText(T('Deal.totalLabel')).first();
      await moveTo(tanvir, total, 'total');
      await fx.near(tanvir, total, 'cash', 'গাছ হাতে পেয়ে টাকা দিন', { dx: -270, dy: -10, tone: 'warm' });
      await tanvir.waitForTimeout(1700);
      if (!REHEARSE) {
        await click(tanvir, tanvir.getByRole('button', { name: T('Deal.propose.SELL') }), 'buy', 0);
        await tanvir.waitForURL(/\/deals\//, { timeout: 10000 });
        dealId = tanvir.url().split('/deals/')[1];
        fs.writeFileSync(path.join(ROOT, 'deal.txt'), dealId);
        await tanvir.waitForTimeout(700);
        await fx.done(tanvir, 'রিকোয়েস্ট চলে গেছে!');
        await tanvir.waitForTimeout(1600);
      } else {
        await moveTo(tanvir, tanvir.getByRole('button', { name: T('Deal.propose.SELL') }), 'buy button');
      }
    });

    if (REHEARSE && !dealId) { console.log('REHEARSAL PASSED up to s3 (deal-dependent scenes need a deal)'); return; }

    await go(nusrat, `${WEB}/notifications`);
    await scene('s4', nusrat, async () => {
      await fx.step(nusrat, '৩', 'bell', 'মালিক রাজি হন');
      const note = nusrat.locator(`main a[href*="/deals/${dealId}"]`).first();
      await fx.near(nusrat, note, 'bell', 'নতুন রিকোয়েস্ট!', { dx: 520, dy: -50, sound: 'ding' });
      await nusrat.waitForTimeout(1100);
      await click(nusrat, note, 'nav: notification', 1500);
      await fx.step(nusrat, '৩', 'bell', 'মালিক রাজি হন');
      await click(nusrat, nusrat.getByRole('button', { name: T('Deal.action.ACCEPT'), exact: true }), 'accept', 600);
      await fx.done(nusrat, 'রাজি!');
      await nusrat.waitForTimeout(1500);
    });

    await go(tanvir, `${WEB}/deals/${dealId}`);
    await scene('s5', tanvir, async () => {
      await tanvir.waitForTimeout(500);
      await click(tanvir, tanvir.getByRole('link', { name: T('Deal.openChat') }), 'nav: open chat', 1400);
      await fx.step(tanvir, '৪', 'chat', 'চ্যাটে কথা বলুন');
      const box = tanvir.getByLabel(T('Chat.placeholder'));
      await fx.near(tanvir, box, 'shield', 'ফোন নম্বর লাগবে না', { dx: 330, dy: -70 });
      await type(tanvir, box, 'আসসালামু আলাইকুম! শুক্রবার বিকেলে পাঠাতে পারবেন?', 'chat text', 45);
      await click(tanvir, tanvir.getByRole('button', { name: T('Chat.send') }), 'send', 300);
      ev('send');
      await tanvir.waitForTimeout(1200);
      if (!REHEARSE) {
        const conv = tanvir.url().split('/messages/')[1];
        await api('POST', `/conversations/${conv}/messages`, { kind: 'TEXT', body: 'জি, শুক্রবার বিকেল চারটায় পৌঁছে দেব। 🌿', clientId: 'demo-' + Date.now() }, 'nusrat');
        await tanvir.waitForTimeout(250);
        ev('receive');
        await tanvir.waitForTimeout(2200);
      }
    });

    if (!REHEARSE && (!FROM || FROM <= 's6') && (!ONLY || ONLY === 's6')) {
      const friday = new Date(); friday.setDate(friday.getDate() + ((5 - friday.getDay() + 7) % 7 || 7)); friday.setUTCHours(10, 0, 0, 0); // 4pm Dhaka
      await api('POST', `/deals/${dealId}/handover`, { method: 'DROPOFF', place: 'মিরপুর ১০, রোড ৩, বাসা ১৪', at: friday.toISOString() }, 'nusrat');
    }
    await go(tanvir, `${WEB}/deals/${dealId}`);
    await scene('s6', tanvir, async () => {
      await fx.step(tanvir, '৫', 'calendar', 'হাতবদল');
      const handover = tanvir.getByRole('heading', { name: T('Deal.handover.title') });
      await moveTo(tanvir, handover, 'handover box');
      await fx.near(tanvir, handover, 'calendar', 'শুক্রবার, বিকেল ৪টা', { dx: 520, dy: 4 });
      await tanvir.waitForTimeout(1100);
      await click(tanvir, tanvir.getByRole('button', { name: T('Deal.action.CONFIRM_HANDOVER') }), 'confirm handover', 1500);
      await click(tanvir, tanvir.getByRole('button', { name: T('Deal.action.CONFIRM_RECEIVED') }), 'received', 600);
      await fx.done(tanvir, 'ডিল শেষ!');
      await tanvir.waitForTimeout(1600);
      const rating = tanvir.getByLabel(T('Review.rating'));
      await moveTo(tanvir, rating, 'rating (defaults to 5 stars)');
      await fx.near(tanvir, rating, 'star', 'রেটিং দিন', { dx: 640, dy: -2, tone: 'warm' });
      await tanvir.waitForTimeout(700);
      await type(tanvir, tanvir.getByLabel(T('Review.comment')), 'গাছটা একদম ছবির মতোই সুন্দর, সময়মতো পেয়েছি!', 'review comment', 40);
      await click(tanvir, tanvir.getByRole('button', { name: T('Review.submit') }), 'send review', 1400);
    });

    await go(tanvir, `${WEB}/listings/${rose}`);
    await scene('s7', tanvir, async () => {
      await fx.step(tanvir, '★', 'swap', 'বদলের অফার');
      await tanvir.waitForTimeout(700);
      await smoothScroll(tanvir, 480, 1200);
      const pickOwn = tanvir.getByLabel(T('Deal.offerWhich'));
      await moveTo(tanvir, pickOwn, 'offer select');
      ev('click');
      await pickOwn.selectOption({ label: 'জেডজেড প্ল্যান্ট' });
      await fx.near(tanvir, pickOwn, 'swap', 'আমার জেডজেড প্ল্যান্ট', { dx: 140, dy: -60 });
      await tanvir.waitForTimeout(700);
      await type(tanvir, tanvir.getByLabel(T('Deal.messageLabel.SWAP')), 'আমার জেডজেড প্ল্যান্টের সাথে বদলাবেন?', 'swap message', 45);
      await click(tanvir, tanvir.getByRole('button', { name: T('Deal.propose.SWAP') }), 'offer swap', 700);
      await fx.done(tanvir, 'অফার চলে গেছে!');
      await tanvir.waitForTimeout(1500);
    });

    await go(tanvir, WEB);
    await scene('s8', tanvir, async () => {
      await click(tanvir, tanvir.getByRole('link', { name: T('Header.post') }).first(), 'nav: post', 1300);
      await fx.step(tanvir, '৬', 'camera', 'গাছ পোস্ট করুন');
      const sell = tanvir.getByLabel(new RegExp(T('Listing.type.SELL'))).first();
      await click(tanvir, sell, 'safe: type sell', 300);
      await fx.near(tanvir, sell, 'tag', 'বিক্রি', { dx: 60, dy: -70, tone: 'red' });
      await tanvir.waitForTimeout(500);
      await type(tanvir, tanvir.locator('input[role=combobox]'), 'মানি', 'species search', 90);
      await tanvir.waitForTimeout(700);
      await click(tanvir, tanvir.getByRole('option').first(), 'safe: species option', 700);
      await type(tanvir, tanvir.getByLabel(T('Listing.fields.price')), '150', 'price', 120);
      await click(tanvir, tanvir.getByLabel(T('Listing.fields.homeDelivery')), 'safe: delivery', 500);
      const charge = tanvir.getByLabel(T('Listing.fields.deliveryCharge'));
      await type(tanvir, charge, '50', 'charge', 120);
      await fx.near(tanvir, charge, 'truck', 'ডেলিভারি চার্জ ৫০৳', { dx: 420, dy: -60 });
      const addPhotos = tanvir.getByText(T('Listing.addPhotos'), { exact: true });
      await moveTo(tanvir, addPhotos, 'add photos');
      ev('click');
      await tanvir.locator('input[type=file]').setInputFiles(path.join(HERE, 'photos', 'pothos_1.jpg'));
      await tanvir.waitForTimeout(400);
      await fx.near(tanvir, addPhotos, 'camera', 'ছবি দিন', { dx: 160, dy: -30 });
      await tanvir.waitForTimeout(1100);
      if (!REHEARSE) {
        await click(tanvir, tanvir.getByRole('button', { name: T('Listing.publish') }), 'publish', 0);
        await tanvir.waitForURL(/\/listings\/[0-9a-f-]{36}$/, { timeout: 20000 });
        await tanvir.waitForTimeout(600);
        await fx.done(tanvir, 'পোস্ট হয়ে গেছে!');
        await tanvir.waitForTimeout(1700);
      }
    });

    await go(tanvir, WEB);
    await scene('s9', tanvir, async () => {
      await tanvir.mouse.move(1180, 650, { steps: 10 });
      await tanvir.waitForTimeout(600);
      await fx.chip(tanvir, 'sparkles', '০ ফি', 420, 560);
      await tanvir.waitForTimeout(700);
      await fx.chip(tanvir, 'sparkles', '০ কমিশন', 640, 560, { tone: 'warm' });
      await tanvir.waitForTimeout(1500);
      await tanvir.evaluate((name) => window.__fx.end(name, 'গাছ দিন, গাছ নিন, সবুজ হোক ঢাকা', ['বদল', 'ফ্রি', 'বিক্রি']), NAME_BN);
      ev('outro');
      await tanvir.waitForTimeout(3600);
    });
    console.log(REHEARSE ? 'REHEARSAL PASSED' : 'RECORDED');
  } catch (e) {
    console.error('DEMO ERROR:', e.message);
    await tanvir.screenshot({ path: path.join(ROOT, 'error-tanvir.png') }).catch(() => {});
    await nusrat.screenshot({ path: path.join(ROOT, 'error-nusrat.png') }).catch(() => {});
    process.exitCode = 1;
  } finally {
    await browser.close();
  }
})();
