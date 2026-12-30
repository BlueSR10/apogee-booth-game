// Fills the board with several verified rounds, unlocks the aurora and captures the key screens: node tools/showcase.mjs <out-dir>
import { launch } from './cdp.mjs';
import { mkdirSync } from 'node:fs';
import { resolve } from 'node:path';

const out = process.argv[2] || '/tmp/apogee-showcase';
const base = 'file://' + resolve(process.env.APOGEE_PAGE || 'build/dist/js/productionExecutable/index.html');
mkdirSync(out, { recursive: true });
const b = await launch();
const errors = [];
b.on((d) => { if (d.method === 'Runtime.exceptionThrown') errors.push(JSON.stringify(d.params.exceptionDetails).slice(0, 300)); });
await b.goto(base + '?capture');
let t = 0;
const step = async (ticks) => { t += ticks / 60; await b.eval(`window.__apogee.capture(${ticks}, ${t})`); };
const state = async () => JSON.parse(await b.eval('window.__apogee.state()'));
const codes = await b.eval('window.__apogee.houseCodes()');
// fill the board with the house run perturbed by starting later is not possible, so use the bot codes of other courses on this course's seed is invalid;
// instead play the real course's house run several times (scores identical) to populate the board.
for (let i = 0; i < 4; i++) {
  await b.eval('window.__apogee.force(true)'); await step(2); await b.eval('window.__apogee.force(false)');
  const c = (await state()).course;
  await b.eval(`window.__apogee.autoplay(${JSON.stringify(codes[c])})`);
  await step(4600 + 150);
  await b.eval('window.__apogee.autoplay(null)');
  await step(900);
}
await step(300);
await b.shot(`${out}/attract-board.png`);
await b.eval('window.__apogee.setAscent(36000)');
await step(120); await b.shot(`${out}/attract-aurora.png`);
await b.eval('window.__apogee.force(true)'); await step(2); await b.eval('window.__apogee.force(false)');
const c = (await state()).course;
await b.eval(`window.__apogee.autoplay(null)`);
for (let i = 0; i < 12; i++) { await b.eval('window.__apogee.force(true)'); await step(30); await b.eval('window.__apogee.force(false)'); await step(20); }
await step(200);
await b.shot(`${out}/play-aurora.png`);
console.log(JSON.stringify(await state()));
console.log(errors.join('\n'));
await b.close();
