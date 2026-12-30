// Starts a round, presses the operator panel's "Hard reset" button mid-round and measures how long the page takes to be back in ATTRACT.
// node tools/reset-latency.mjs [runs] [index.html] [output.json]
import { launch } from './cdp.mjs';
import { resolve } from 'node:path';
import { writeFileSync } from 'node:fs';

const runs = parseInt(process.argv[2] || '20', 10);
const page = resolve(process.argv[3] || 'build/dist/js/productionExecutable/index.html');
const out = process.argv[4] || '/tmp/apogee-reset.json';
const b = await launch({});
await b.goto('file://' + page);
await b.wait(1500);
const results = [];
for (let i = 0; i < runs; i++) {
  await b.eval('window.__apogee.force(true); window.__apogee.fast(2); window.__apogee.fast(150 + 600 + i)'.replace('+ i', `+ ${i * 7}`));
  const before = JSON.parse(await b.eval('window.__apogee.state()'));
  const r = await b.eval(`(()=>{ window.__apogee.operator(); const t = performance.now(); document.getElementById('op-reset').click(); const dt = performance.now() - t; const st = JSON.parse(window.__apogee.state()); window.__apogee.operator(); return JSON.stringify({ dt, mode: st.mode }); })()`);
  const { dt, mode } = JSON.parse(r);
  await b.eval('window.__apogee.force(false); window.__apogee.fast(5)');
  results.push({ run: i + 1, modeBefore: before.mode, tickBefore: before.tick, resetMs: +dt.toFixed(2), modeAfter: mode });
}
const worst = Math.max(...results.map((x) => x.resetMs));
const ok = results.every((x) => x.modeAfter === 'ATTRACT' && x.modeBefore === 'PLAY');
const report = { runs, allBackToAttract: ok, worstMs: worst, results };
console.log(JSON.stringify(report));
writeFileSync(out, JSON.stringify(report, null, 1));
await b.close();
