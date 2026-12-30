// Real-time unattended run: the page renders at its normal frame rate while a script presses the button,
// plays house runs and lets the kiosk cycle by itself. Samples fps, heap and round counts every minute.
// node tools/soak-live.mjs <minutes> [out.jsonl]
import { launch } from './cdp.mjs';
import { resolve } from 'node:path';
import { appendFileSync, writeFileSync } from 'node:fs';

const minutes = parseFloat(process.argv[2] || '10');
const out = process.argv[3] || '/tmp/apogee-live-soak.jsonl';
const page = resolve(process.env.APOGEE_PAGE || 'build/dist/js/productionExecutable/index.html');
writeFileSync(out, '');
const b = await launch({ extra: ['--enable-precise-memory-info', '--js-flags=--expose-gc'] });
const errors = [];
b.on((d) => { if (d.method === 'Runtime.exceptionThrown') errors.push(JSON.stringify(d.params.exceptionDetails).slice(0, 300)); });
await b.goto('file://' + page);
await b.wait(2000);
const codes = await b.eval('window.__apogee.houseCodes()');
const state = async () => JSON.parse(await b.eval('window.__apogee.state()'));
const t0 = Date.now();
let lastSample = 0;
let armed = false;
let frames = [];
while (Date.now() - t0 < minutes * 60_000) {
  const st = await state();
  if (st.mode === 'ATTRACT') { armed = false; await b.eval('window.__apogee.autoplay(null); window.__apogee.force(true)'); await b.wait(150); await b.eval('window.__apogee.force(false)'); }
  else if (st.mode === 'READY' && !armed) { await b.eval(`window.__apogee.autoplay(${JSON.stringify(codes[st.course])})`); armed = true; }
  else if (st.mode === 'RESULT') { armed = false; await b.eval('window.__apogee.autoplay(null)'); }
  if (st.mode === 'PLAY') frames.push(st.fps);
  if (Date.now() - lastSample > 60_000) {
    lastSample = Date.now();
    const heap = await b.eval('(()=>{ if (window.gc) window.gc(); return performance.memory.usedJSHeapSize })()');
    const sorted = frames.slice().sort((a, c) => a - c);
    const sample = { minute: Math.round((Date.now() - t0) / 60000), rounds: st.rounds, fpsMedian: sorted.length ? sorted[Math.floor(sorted.length / 2)] : null, fpsMin: sorted.length ? sorted[0] : null, heap, entries: st.entries, p99: st.p99, cycles: st.cycles, cycleAvg: st.cycleAvg, cycleMax: st.cycleMax, pending: st.pending, rejected: st.rejected, mode: st.mode, errors: errors.length };
    appendFileSync(out, JSON.stringify(sample) + '\n');
    console.log(JSON.stringify(sample));
    frames = [];
  }
  await b.wait(400);
}
console.log('errors', errors.length, errors.slice(0, 3).join('\n'));
await b.close();
