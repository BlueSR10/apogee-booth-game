// Plays a round through the real page and saves screenshots: node tools/shots.mjs <out-dir> [index.html path]
import { launch } from './cdp.mjs';
import { mkdirSync } from 'node:fs';
import { resolve } from 'node:path';

const out = process.argv[2] || '/tmp/apogee-shots';
const page = resolve(process.argv[3] || process.env.APOGEE_PAGE || 'build/dist/js/productionExecutable/index.html');
mkdirSync(out, { recursive: true });
const b = await launch();
const logs = [];
b.on((d) => { if (d.method === 'Runtime.exceptionThrown') logs.push(JSON.stringify(d.params.exceptionDetails).slice(0, 400)); if (d.method === 'Runtime.consoleAPICalled') logs.push(d.params.type + ': ' + d.params.args.map((a) => a.value ?? a.description).join(' ')); });
await b.goto('file://' + page);
await b.wait(2500);
await b.shot(`${out}/01-attract.png`);
console.log('state', await b.eval('window.__apogee.state()'));
await b.eval('window.__apogee.force(true)');
await b.wait(300);
await b.eval('window.__apogee.force(false)');
await b.wait(1200);
await b.shot(`${out}/02-ready.png`);
await b.wait(1800);
console.log('state', await b.eval('window.__apogee.state()'));
// play: pulse the button
for (let i = 0; i < 40; i++) {
  await b.eval('window.__apogee.force(true)'); await b.wait(350);
  await b.eval('window.__apogee.force(false)'); await b.wait(250);
  if (i === 6) await b.shot(`${out}/03-play.png`);
}
console.log('state', await b.eval('window.__apogee.state()'));
await b.shot(`${out}/04-play-late.png`);
await b.eval('window.__apogee.fast(5000)');
await b.wait(500);
console.log('state', await b.eval('window.__apogee.state()'));
await b.shot(`${out}/05-result.png`);
console.log(logs.slice(0, 20).join('\n'));
await b.close();
