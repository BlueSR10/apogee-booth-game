// Renders the demo video's footage from the real build, frame by frame (30 fps), through the page's capture mode.
// node tools/video/record.mjs <work-dir> <timing.json> <showcase.json>
// Writes <work-dir>/frames/<scene>/NNNNN.jpg, <work-dir>/events-<scene>.json (sound-effect triggers) and <work-dir>/manifest.json.
import { launch } from '../cdp.mjs';
import { mkdirSync, writeFileSync, readFileSync, existsSync } from 'node:fs';
import { resolve } from 'node:path';

const work = resolve(process.argv[2]);
const T = JSON.parse(readFileSync(process.argv[3], 'utf8'));
const show = JSON.parse(readFileSync(process.argv[4], 'utf8'));
const base = 'file://' + resolve(process.env.APOGEE_PAGE || 'build/dist/js/productionExecutable/index.html');
const FPS = 30;
const only = process.env.ONLY ? process.env.ONLY.split(',') : null;
const manifest = existsSync(`${work}/manifest.json`) ? JSON.parse(readFileSync(`${work}/manifest.json`, 'utf8')) : { scenes: {} };
const secs = (id) => Math.round(T[id] * FPS);
const wanted = (id) => !only || only.includes(id);

const star = show[0];
const aurora = JSON.parse(readFileSync(process.argv[5] || 'docs/video/showcase-aurora.json', 'utf8'))[0];
const fillers = show.slice(1);

async function session(width, height, extra = {}, fn) {
  const b = await launch({ width, height, ...extra });
  const errors = [];
  b.on((d) => { if (d.method === 'Runtime.exceptionThrown') errors.push(JSON.stringify(d.params.exceptionDetails).slice(0, 300)); });
  try { await fn(b); } finally { await b.close(); }
  if (errors.length) { console.log('PAGE ERRORS', errors.join('\n')); process.exitCode = 1; }
}

function sceneWriter(id) {
  const dir = `${work}/frames/${id}`;
  mkdirSync(dir, { recursive: true });
  let n = 0;
  return { dir, get count() { return n; }, next() { return `${dir}/${String(n++).padStart(5, '0')}.jpg`; } };
}

async function shot(b, path) {
  const r = await b.send('Page.captureScreenshot', { format: 'jpeg', quality: 88 });
  writeFileSync(path, Buffer.from(r.data, 'base64'));
}

// ---- main game session -------------------------------------------------------------------------------------------------
await session(1920, 1080, {}, async (b) => {
  await b.goto(base + '?capture');
  const A = (e) => b.eval(`window.__apogee.${e}`);
  let t = 0;
  const events = {};
  const trace = [];
  const marks = {};
  // one video frame: advance `tpf` ticks, render, grab, remember sound triggers
  async function f(w, tpf, scene, speedMark) {
    await A(`capture(${tpf}, ${t})`);
    t += 1 / FPS;
    const ev = await A('takeEvents()');
    const idx = w.count;
    for (let i = 0; i < ev.length; i += 3) (events[scene] ||= []).push({ frame: idx, tick: ev[i], ev: ev[i + 1], combo: ev[i + 2], tpf });
    await shot(b, w.next());
    if (speedMark !== undefined) (marks[scene] ||= []).push({ frame: idx, speed: speedMark });
  }
  const sim = async (ticks) => { await A(`fast(${ticks})`); };
  const press = async (w, scene) => { await A('force(true)'); await A('capture(2, ' + t + ')'); await A('force(false)'); };

  await A('setCourse(0)');
  // fill the board with other pilots (real replayed rounds on today's course)
  for (const r of fillers) {
    await A('force(true)'); await sim(2); await A('force(false)');
    await A(`autoplay(${JSON.stringify(r.code)})`);
    await sim(150 + 4520 + 2);
    await A('autoplay(null)'); await sim(800);
  }
  await sim(60);

  if (wanted('s1-hook')) {
    const w = sceneWriter('s1-hook');
    for (let i = 0; i < secs('s1-hook'); i++) await f(w, 2, 's1-hook');
  }
  if (wanted('s2-concept')) {
    const w = sceneWriter('s2-concept');
    const n = Math.round((T['s2-concept'] - T['s2-card']) * FPS);
    for (let i = 0; i < n; i++) await f(w, 1, 's2-concept');
  }
  if (wanted('s3-round')) {
    const w = sceneWriter('s3-round');
    await A('force(true)'); await sim(2); await A('force(false)');
    await A(`autoplay(${JSON.stringify(star.code)})`);
    const tr = [];
    for (let i = 0; i < 75; i++) { await f(w, 2, 's3-round'); tr.push(await A('board()')); }
    // play: 25 s real time, 3x for 35 s, then real time again until the end
    for (const [from, to, tpf] of [[0, 1500, 2], [1500, 3600, 6], [3600, 4500, 2]]) {
      for (let tick = from; tick < to; tick += tpf) { await f(w, tpf, 's3-round', tpf === 6 ? 3 : 1); tr.push(await A('board()')); }
    }
    writeFileSync(`${work}/trace-s3.json`, JSON.stringify(tr));
    const st = JSON.parse(await A('state()'));
    console.log('s3 end state', JSON.stringify(st));
  }
  if (wanted('s4-result')) {
    const w = sceneWriter('s4-result');
    for (let i = 0; i < Math.round(T['s4-result-seconds'] * FPS); i++) await f(w, 2, 's4-result');
  }
  if (wanted('s5-booth')) {
    if (!wanted('s3-round')) {
      await A('force(true)'); await sim(2); await A('force(false)');
      await A(`autoplay(${JSON.stringify(star.code)})`);
      await sim(150 + 4520 + 2);
      await A('autoplay(null)');
      await sim(800);
    }
    const total = secs('s5-booth');
    const parts = { attract: Math.round(total * 0.2), play: Math.round(total * 0.22), panel: Math.round(total * 0.33) };
    await A('autoplay(null)'); await sim(400);
    await A('setAscent(36000)');
    const wa = sceneWriter('s5a-aurora-attract');
    for (let i = 0; i < parts.attract; i++) await f(wa, 2, 's5a');
    const wp = sceneWriter('s5b-aurora-play');
    await A('force(true)'); await A('capture(2, ' + t + ')'); await A('force(false)');
    await A(`autoplay(${JSON.stringify(aurora.code)})`);
    await sim(150 + 1500);
    await A('takeEvents()');
    for (let i = 0; i < parts.play; i++) await f(wp, 2, 's5b');
    const wo = sceneWriter('s5c-operator');
    await A('operator()');
    const resetAt = Math.round(parts.panel * 0.55);
    for (let i = 0; i < parts.panel; i++) {
      if (i === resetAt - 20) await b.eval("document.getElementById('op-reset').style.outline = '4px solid #ffc857'");
      if (i === resetAt) await b.eval("document.getElementById('op-reset').click()");
      await f(wo, 2, 's5c');
    }
  }
  const prevEvents = existsSync(`${work}/events.json`) ? JSON.parse(readFileSync(`${work}/events.json`, 'utf8')) : {};
writeFileSync(`${work}/events.json`, JSON.stringify({ ...prevEvents, ...events }));
  manifest.marks = { ...(manifest.marks || {}), ...marks };
});

// ---- phone replay page --------------------------------------------------------------------------------------------------
if (wanted('s4-phone')) {
  await session(430, 900, {}, async (b) => {
    await b.send('Emulation.setDeviceMetricsOverride', { width: 430, height: 900, deviceScaleFactor: 2, mobile: true });
    await b.goto(base + '?capture&r=' + star.code);
    // the viewer is a separate page that reads ?r=; "capture" must be present as a query key
    const w = sceneWriter('s4-phone');
    let t = 0;
    const n = Math.round((T['s4-phone-seconds']) * FPS);
    for (let i = 0; i < n; i++) {
      await b.eval(`window.__viewer.step(3, ${t})`);
      t += 1 / FPS;
      await shot(b, w.next());
    }
    console.log('viewer verified:', await b.eval('window.__viewer.verified()'));
  });
}

// ---- second-screen scoreboard --------------------------------------------------------------------------------------------
if (wanted('s5d-spectator')) {
  const trace = JSON.parse(readFileSync(`${work}/trace-s3.json`, 'utf8'));
  await session(1920, 1080, {}, async (b) => {
    await b.goto(base + '?screen=board&capture');
    const w = sceneWriter('s5d-spectator');
    const n = Math.round(T['s5d-spectator'] * FPS);
    let t = 0;
    const start = 360;
    for (let i = 0; i < n; i++) {
      const msg = trace[Math.min(trace.length - 1, start + i)];
      await b.eval(`window.__spectator.feed(JSON.parse(${JSON.stringify(msg)})); window.__spectator.render(${t})`);
      t += 1 / FPS;
      await shot(b, w.next());
    }
  });
}
writeFileSync(`${work}/manifest.json`, JSON.stringify(manifest, null, 1));
console.log('done');
