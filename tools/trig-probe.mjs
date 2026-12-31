// Compares math function results bit for bit between the JVM (output of TrigProbe.kt), Node and Chromium.
// node tools/trig-probe.mjs <jvm-output.txt> [output.json]
import { launch } from './cdp.mjs';
import { readFileSync, writeFileSync } from 'node:fs';

const jvmFile = process.argv[2];
const out = process.argv[3] || '/tmp/apogee-trig-probe.json';
const probe = `(() => {
  const buf = new DataView(new ArrayBuffer(8));
  const bits = (v) => { buf.setFloat64(0, v); return buf.getBigUint64(0).toString(16); };
  const rows = [];
  for (let i = 0; i < 200; i++) {
    const a = i * 0.37 + 0.001, b = (i % 50) * 0.13 + 0.1;
    const f = { sin: Math.sin(a), cos: Math.cos(a), tan: Math.tan(a), atan: Math.atan(a), atan2: Math.atan2(a, 1.3), exp: Math.exp(a / 40), ln: Math.log(b), pow: Math.pow(b, 1.7),
      hypot: Math.hypot(a, 2.1), tanh: Math.tanh(a / 20), cbrt: Math.cbrt(a), sqrt: Math.sqrt(b), floor: Math.floor(a) };
    for (const [k, v] of Object.entries(f)) rows.push(k + ' ' + i + ' ' + bits(v));
  }
  return rows.join('\\n');
})()`;
const node = (0, eval)(probe);
const b = await launch({});
await b.goto('about:blank');
const chromium = await b.eval(probe);
const ua = await b.eval('navigator.userAgent.match(/Chrome\\/[0-9.]+/)[0]');
const chromiumV8 = (await b.send('Browser.getVersion')).jsVersion;
await b.close();
const jvm = readFileSync(jvmFile, 'utf8').trim();
const parse = (t) => new Map(t.split('\n').map((l) => { const [k, i, h] = l.split(' '); return [k + ' ' + i, h]; }));
const J = parse(jvm), N = parse(node), C = parse(chromium);
const fns = [...new Set([...J.keys()].map((k) => k.split(' ')[0]))];
const rows = fns.map((fn) => {
  let jn = 0, jc = 0, nc = 0, n = 0;
  for (const [k, h] of J) if (k.startsWith(fn + ' ')) { n++; if (N.get(k) !== h) jn++; if (C.get(k) !== h) jc++; if (N.get(k) !== C.get(k)) nc++; }
  return { fn, inputs: n, jvmVsNode: jn, jvmVsChromium: jc, nodeVsChromium: nc };
});
const report = { node: process.version, nodeV8: process.versions.v8, chromium: ua, chromiumV8, rows };
console.log(rows.map((r) => `${r.fn.padEnd(6)} jvm/node ${String(r.jvmVsNode).padStart(3)}  jvm/chromium ${String(r.jvmVsChromium).padStart(3)}  node/chromium ${String(r.nodeVsChromium).padStart(3)}  of ${r.inputs}`).join('\n'));
writeFileSync(out, JSON.stringify(report, null, 1));
