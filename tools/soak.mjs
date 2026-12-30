// Plays many full rounds through the real page at accelerated time and reports leaderboard, timing and heap growth.
// node tools/soak.mjs <rounds> [index.html] [output.json] [prefill entries]
import { launch } from './cdp.mjs';
import { resolve } from 'node:path';
import { writeFileSync } from 'node:fs';

const rounds = parseInt(process.argv[2] || '20', 10);
const page = resolve(process.argv[3] || process.env.APOGEE_PAGE || 'build/dist/js/productionExecutable/index.html');
const outPath = process.argv[4] || '/tmp/apogee-soak.json';
const prefill = parseInt(process.argv[5] || '0', 10);
const b = await launch({ extra: ['--enable-precise-memory-info', '--js-flags=--expose-gc'] });
const errors = [];
b.on((d) => { if (d.method === 'Runtime.exceptionThrown') errors.push(JSON.stringify(d.params.exceptionDetails).slice(0, 300)); });
await b.goto('file://' + page);
await b.wait(2000);
if (prefill > 0) await b.eval(`window.__apogee.prefill(${prefill}); window.__apogee.fast(6 * ${prefill} + 60)`);
const heap = () => b.eval('(async()=>{ if (window.gc) window.gc(); return performance.memory.usedJSHeapSize })()');
const codes = await b.eval('window.__apogee.houseCodes()');
const samples = [];
const t0 = Date.now();
const h0 = await heap();
for (let i = 0; i < rounds; i++) {
  await b.eval('window.__apogee.autoplay(null); window.__apogee.force(true); window.__apogee.fast(2); window.__apogee.force(false); window.__apogee.fast(4)');
  await b.eval(`window.__apogee.autoplay(${JSON.stringify(codes[JSON.parse(await b.eval('window.__apogee.state()')).course])})`);
  const st0 = JSON.parse(await b.eval('window.__apogee.state()'));
  if (st0.mode !== 'READY') throw new Error('expected READY, got ' + st0.mode);
  await b.eval('window.__apogee.fast(150 + 4520)');
  const st1 = JSON.parse(await b.eval('window.__apogee.state()'));
  if (st1.mode !== 'RESULT') throw new Error('expected RESULT, got ' + st1.mode);
  await b.eval('window.__apogee.autoplay(null); window.__apogee.fast(800)');
  const st2 = JSON.parse(await b.eval('window.__apogee.state()'));
  if (st2.mode !== 'ATTRACT') throw new Error('expected ATTRACT, got ' + st2.mode);
  if (i % 5 === 4 || i === rounds - 1) samples.push({ round: i + 1, heap: await heap(), entries: st2.entries });
}
const finalState = JSON.parse(await b.eval('window.__apogee.state()'));
const report = { rounds, prefill, finalState, seconds: (Date.now() - t0) / 1000, heapStart: h0, samples, errors };
console.log(JSON.stringify(report, null, 1));
writeFileSync(outPath, JSON.stringify(report));
await b.close();
