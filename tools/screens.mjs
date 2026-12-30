// Deterministic screenshots of every screen using the page's capture mode: node tools/screens.mjs <out-dir>
import { launch } from './cdp.mjs';
import { mkdirSync } from 'node:fs';
import { resolve } from 'node:path';

const out = process.argv[2] || '/tmp/apogee-screens';
const base = 'file://' + resolve(process.env.APOGEE_PAGE || 'build/dist/js/productionExecutable/index.html');
mkdirSync(out, { recursive: true });
const b = await launch();
const errors = [];
b.on((d) => { if (d.method === 'Runtime.exceptionThrown') errors.push(JSON.stringify(d.params.exceptionDetails).slice(0, 300)); });
await b.goto(base + '?capture');
let t = 0;
const step = async (ticks) => { t += ticks / 60; await b.eval(`window.__apogee.capture(${ticks}, ${t})`); };
await step(1); await step(600);
await b.shot(`${out}/attract.png`);
await b.eval('window.__apogee.force(true)'); await step(2); await b.eval('window.__apogee.force(false)');
const codes = await b.eval('window.__apogee.houseCodes()');
await b.eval(`window.__apogee.autoplay(${JSON.stringify(codes[JSON.parse(await b.eval('window.__apogee.state()')).course])})`);
await step(60); await b.shot(`${out}/ready.png`);
await step(100);
for (const [name, ticks] of [['play-start', 300], ['play-mid', 900], ['play-high', 1800], ['play-late', 1500]]) { for (let i = 0; i < ticks / 30; i++) await step(30); await b.shot(`${out}/${name}.png`); }
await b.eval('window.__apogee.fast(500)'); await step(1);
console.log(await b.eval('window.__apogee.state()'));
await step(100); await b.shot(`${out}/result.png`);
await step(400); await b.shot(`${out}/result-later.png`);
console.log(errors.join('\n'));
await b.close();
