// Re-simulates the twelve house runs inside the real page (Chromium) and compares them with the claimed score and digest.
// node tools/verify-houses.mjs [index.html] [output.json]
import { launch } from './cdp.mjs';
import { resolve } from 'node:path';
import { writeFileSync } from 'node:fs';

const page = resolve(process.argv[2] || 'build/dist/js/productionExecutable/index.html');
const out = process.argv[3] || '/tmp/apogee-chromium-verify.json';
const b = await launch({});
await b.goto('file://' + page);
await b.wait(1000);
const version = await b.eval('navigator.userAgent');
const codes = await b.eval('window.__apogee.houseCodes()');
const results = [];
for (let i = 0; i < codes.length; i++) {
  const r = await b.eval(`window.__apogee.verify(${JSON.stringify(codes[i])})`);
  const [score, digest] = r.split(' ');
  const [s1, s2] = score.split('/');
  const [d1, d2] = digest.split('/');
  results.push({ course: i + 1, score: +s1, claimedScore: +s2, digest: +d1, claimedDigest: +d2, identical: s1 === s2 && d1 === d2 });
}
const report = { userAgent: version, runs: results.length, allIdentical: results.every((x) => x.identical), results };
console.log(JSON.stringify({ runs: report.runs, allIdentical: report.allIdentical, userAgent: version }));
writeFileSync(out, JSON.stringify(report, null, 1));
await b.close();
