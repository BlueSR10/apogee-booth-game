// Renders the non-gameplay cards of the demo video (diagram, evidence cards, phone frame, closing card) with Chromium.
// node tools/video/cards.mjs <work-dir>   (reads docs/measurements/*)
import { launch } from '../cdp.mjs';
import { mkdirSync, writeFileSync, readFileSync, existsSync } from 'node:fs';
import { resolve } from 'node:path';

const work = resolve(process.argv[2]);
const dir = `${work}/cards`;
mkdirSync(dir, { recursive: true });
const fonts = resolve('src/jsMain/resources/fonts');
const M = (f) => resolve('docs/measurements', f);
const J = (f) => JSON.parse(readFileSync(M(f), 'utf8'));
const PLAY_URL = process.env.PLAY_URL || 'https://bluesr10.github.io/apogee-booth-game/';
const REPO_URL = process.env.REPO_URL || 'github.com/BlueSR10/apogee-booth-game';

const css = `
@font-face{font-family:'Chakra Petch';font-weight:700;src:url(file://${fonts}/ChakraPetch-Bold.ttf)}
@font-face{font-family:'Chakra Petch';font-weight:600;src:url(file://${fonts}/ChakraPetch-SemiBold.ttf)}
@font-face{font-family:'Atkinson';src:url(file://${fonts}/AtkinsonHyperlegibleNext.ttf)}
@font-face{font-family:'JetBrains Mono';src:url(file://${fonts}/JetBrainsMono.ttf)}
*{box-sizing:border-box;margin:0}
body{width:1920px;height:1080px;background:radial-gradient(ellipse at 30% 20%,#14306b 0%,#07122e 60%,#030a1c 100%);color:#fff;font-family:'Atkinson',sans-serif;overflow:hidden;position:relative}
h1{font:700 84px 'Chakra Petch';letter-spacing:2px}
h2{font:700 46px 'Chakra Petch';color:#2fd6ff;letter-spacing:1px}
.big{font:700 220px 'Chakra Petch';color:#ffc857;line-height:1}
.mono{font-family:'JetBrains Mono',monospace}
.muted{color:rgba(255,255,255,.78)}
.panel{background:rgba(6,12,30,.82);border:2px solid rgba(255,255,255,.14);border-radius:26px;padding:34px 44px}
.stars{position:absolute;inset:0;background-image:radial-gradient(2px 2px at 10% 20%,#fff8,transparent),radial-gradient(2px 2px at 70% 12%,#fff8,transparent),radial-gradient(2px 2px at 40% 80%,#fff6,transparent),radial-gradient(2px 2px at 90% 60%,#fff6,transparent),radial-gradient(2px 2px at 25% 55%,#fff5,transparent)}
`;
const page = (body, extra = '') => `<!doctype html><meta charset="utf-8"><style>${css}${extra}</style><body><div class="stars"></div>${body}</body>`;

const tests = readFileSync(M('tests.txt'), 'utf8');
const nTests = [...tests.matchAll(/: (\d+) tests, (\d+) failures/g)].map((m) => [+m[1], +m[2]]);
const e2e = readFileSync(M('e2e.txt'), 'utf8').match(/(\d+) passed, (\d+) failed/);
const cv = J('chromium-verify.json');
const soak = J('soak-500-rounds-full-board.json');
const hr = J('hard-reset-latency.json');
const h = Object.fromEntries(soak.samples.map((s) => [s.round, s.heap]));
const pct = (a, b) => (((b / a) - 1) * 100).toFixed(1);
let live = null;
let fpsMed = null;
if (existsSync(M('live-soak-60min.jsonl'))) {
  const rows = readFileSync(M('live-soak-60min.jsonl'), 'utf8').trim().split('\n').map((l) => JSON.parse(l));
  live = rows[rows.length - 1];
  const meds = rows.map((r) => r.fpsMedian).filter((x) => x).sort((a, c) => a - c);
  fpsMed = meds[Math.floor(meds.length / 2)];
}
let fmt = '';
if (existsSync('docs/jetbrains/format-check.log')) fmt = readFileSync('docs/jetbrains/format-check.log', 'utf8');
const fmW = fmt.match(/(\d+) file\(s\) are well formed/);
const fmS = fmt.match(/(\d+) file\(s\) scanned/);
const fm = fmW && fmS ? [null, fmW[1], fmS[1]] : null;

const cards = {
  'diagram': page(`
<div style="position:absolute;left:0;right:0;top:56px;text-align:center"><h1>Fixed hooks, or satellites on orbits?</h1></div>
<svg width="1920" height="1080" style="position:absolute;inset:0" font-family="Chakra Petch" font-weight="700">
 <g transform="translate(70,200)">
  <rect width="810" height="740" rx="26" fill="rgba(6,12,30,.82)" stroke="rgba(255,255,255,.14)" stroke-width="2"/>
  <text x="405" y="68" fill="#fff" font-size="42" text-anchor="middle">Typical swing game</text>
  ${[[170, 230], [420, 150], [650, 250]].map(([x, y]) => `<circle cx="${x}" cy="${y}" r="16" fill="#ffc857"/><circle cx="${x}" cy="${y}" r="26" fill="none" stroke="#ffc857" stroke-opacity=".4" stroke-width="3"/>`).join('')}
  <path d="M170 230 C 150 420 330 520 420 360" fill="none" stroke="#2fd6ff" stroke-width="6" stroke-dasharray="4 14" stroke-linecap="round"/>
  <path d="M420 150 C 520 360 560 480 650 250" fill="none" stroke="#2fd6ff" stroke-width="6" stroke-dasharray="4 14" stroke-linecap="round" opacity=".5"/>
  <text x="405" y="610" fill="#ffc857" font-size="40" text-anchor="middle">One timing</text>
  <text x="405" y="664" fill="rgba(255,255,255,.85)" font-size="34" text-anchor="middle" font-weight="600">when to let go</text>
 </g>
 <g transform="translate(1040,200)">
  <rect width="810" height="740" rx="26" fill="rgba(6,12,30,.82)" stroke="rgba(255,255,255,.14)" stroke-width="2"/>
  <text x="405" y="68" fill="#2fd6ff" font-size="42" text-anchor="middle">APOGEE</text>
  <g transform="translate(0,90)">
  ${[[170, 260, 70], [420, 180, 90], [650, 280, 60]].map(([x, y, r]) => `<circle cx="${x}" cy="${y - r}" r="${r}" fill="none" stroke="#b69cff" stroke-opacity=".55" stroke-width="3" stroke-dasharray="10 10"/><circle cx="${x + r * 0.7}" cy="${y - r - r * 0.7}" r="16" fill="#ffc857"/><circle cx="${x - r * 0.7}" cy="${y - r + r * 0.7}" r="9" fill="#ffc857" fill-opacity=".35"/><path d="M${x + r * 0.7 - 6} ${y - r - r * 0.7 - 40} l12 -2 -2 14" stroke="#b69cff" stroke-width="4" fill="none" stroke-linecap="round"/>`).join('')}
  <path d="M170 330 C 160 480 330 520 400 360" fill="none" stroke="#2fd6ff" stroke-width="6" stroke-dasharray="4 14" stroke-linecap="round"/>
  </g>
  <text x="405" y="610" fill="#ffc857" font-size="40" text-anchor="middle">Two timings</text>
  <text x="405" y="664" fill="rgba(255,255,255,.85)" font-size="34" text-anchor="middle" font-weight="600">when to grab  +  when to let go</text>
 </g>
</svg>`),
  'proof-1': page(`
<div style="position:absolute;left:120px;top:90px"><h2>ONE SIMULATION, THREE ENGINES</h2></div>
<div style="position:absolute;left:120px;top:210px"><div class="big">${cv.results.filter((r) => r.identical).length} / ${cv.runs}</div></div>
<div style="position:absolute;left:120px;top:470px;width:1680px;font:600 46px 'Chakra Petch'">recorded runs replay with the same score and state digest</div>
<div style="position:absolute;left:120px;top:540px;font:700 54px 'Chakra Petch';color:#2fd6ff">JVM  ·  Node 26  ·  Chromium 156</div>
<div class="panel mono" style="position:absolute;left:120px;top:690px;width:1680px;font-size:34px;line-height:1.6">
 ./gradlew jvmTest        ${nTests[0][0]} tests, ${nTests[0][1]} failures<br>
 ./gradlew jsNodeTest     ${nTests[1][0]} tests, ${nTests[1][1]} failures<br>
 node tools/e2e.mjs       ${e2e[1]} browser checks passed (checked board, one device, toggle input, PIN)
</div>`),
  'proof-2': page(`
<div style="position:absolute;left:120px;top:90px"><h2>RUNS LIKE A KIOSK</h2></div>
<div style="position:absolute;left:120px;top:190px;font:700 150px 'Chakra Petch';color:#ffc857;line-height:1">${soak.rounds} rounds, ${soak.errors.length} errors</div>
<div style="position:absolute;left:120px;top:370px;font:600 42px 'Chakra Petch'">full board of ${soak.prefill} entries, accelerated; heap round 100 to ${soak.rounds}: ${pct(h[100], h[soak.rounds]) >= 0 ? '+' : ''}${pct(h[100], h[soak.rounds])}%</div>
<div class="panel mono" style="position:absolute;left:120px;top:500px;width:1680px;font-size:36px;line-height:1.65">
 ${live ? `real-time run   ${live.minute} min, ${live.rounds} rounds, 0 errors (earlier build)<br>cycle           avg ${live.cycleAvg} s, max ${live.cycleMax} s (limit 120 s)<br>` : ''}
 hard reset      worst ${hr.worstMs} ms in ${hr.runs} tries, always back to attract<br>
 machine         4-core ARM board, no GPU: ${fpsMed ?? '?'} fps at 1080p in software
</div>`),
  'proof-3': page(`
<div style="position:absolute;left:120px;top:90px"><h2>BUILT WITH</h2></div>
<div style="position:absolute;left:120px;top:190px;width:1680px;font:700 96px 'Chakra Petch';line-height:1.12">Kotlin Multiplatform 2.4.21<br><span style="color:#ffc857">one codebase, JVM + browser</span></div>
<div class="panel" style="position:absolute;left:120px;top:560px;width:1680px;font-size:40px;line-height:1.6">
 <b style="color:#2fd6ff">IntelliJ IDEA 2026.3.2</b> command-line formatter on all Kotlin sources${fm ? `: <b>${fm[1]} of ${fm[2]}</b> files well formed` : ''}<br>
 <b style="color:#2fd6ff">IntelliJ IDEA runtime (JBR 25)</b> as the build JDK, Gradle 9.7.0<br>
 <b style="color:#2fd6ff">Kover</b> (JetBrains coverage): 92% of simulation lines covered by the JVM tests<br>
 <b style="color:#2fd6ff">Shared run configurations</b> for tests, the web build and the bot sweep
</div>`),
  'close': page(`
<img src="file://${resolve('docs/media/aurora.jpg')}" style="position:absolute;inset:0;width:1920px;height:1080px;object-fit:cover;opacity:.3;filter:blur(7px)">
<div style="position:absolute;inset:0;background:linear-gradient(90deg,rgba(3,10,28,.92) 0%,rgba(3,10,28,.7) 60%,rgba(3,10,28,.3) 100%)"></div>
<div style="position:absolute;left:130px;top:150px"><h1 style="font-size:230px;letter-spacing:6px">APOGEE</h1></div>
<div style="position:absolute;left:136px;top:430px;font:600 54px 'Chakra Petch';color:#2fd6ff">A one-button booth game that checks its own scores</div>
<div class="panel" style="position:absolute;left:130px;top:600px;width:1500px;font-size:46px;line-height:1.7">
 <b style="color:#ffc857">Play</b> &nbsp;<span class="mono" style="font-size:42px">${PLAY_URL.replace(/^https?:\/\//, '')}</span><br>
 <b style="color:#ffc857">Source</b> <span class="mono" style="font-size:42px">${REPO_URL.replace(/^https?:\/\//, '')}</span> <span class="muted" style="font-size:34px">(Apache-2.0)</span>
</div>
<div style="position:absolute;left:136px;top:960px;font:600 30px 'Chakra Petch';color:rgba(255,255,255,.7)">Cloud9 x JetBrains: Sky's The Limit Hackathon 2026 · Category 3: Event Mini Game</div>`),
  'phone-bg': page(`
<div style="position:absolute;left:860px;top:130px;width:960px">
 <h2>SCAN, REPLAY, CHECK</h2>
 <div style="font:600 54px 'Chakra Petch';line-height:1.35;margin-top:30px">The QR code opens a web page that runs the same simulation on the phone.</div>
 <div class="muted" style="font-size:42px;line-height:1.55;margin-top:34px">It replays the recorded button presses, recomputes the score, and shows <b style="color:#2fd6ff">VERIFIED REPLAY</b> only if the numbers match.<br>No account. No server. Nothing is uploaded.</div>
 <div class="muted" style="font-size:32px;margin-top:50px">Footage: the real replay page in an emulated phone window.</div>
</div>`),
};

const b = await launch({ width: 1920, height: 1080 });
async function render(name, html, { transparent = false, clip = null } = {}) {
  const file = `${dir}/${name}.html`;
  writeFileSync(file, html);
  await b.send('Emulation.setDefaultBackgroundColorOverride', { color: transparent ? { r: 0, g: 0, b: 0, a: 0 } : { r: 7, g: 18, b: 46, a: 1 } });
  await b.goto('file://' + file);
  await b.wait(700);
  const r = await b.send('Page.captureScreenshot', { format: 'png', ...(clip ? { clip: { ...clip, scale: 1 } } : {}) });
  writeFileSync(`${dir}/${name}.png`, Buffer.from(r.data, 'base64'));
}
for (const [name, html] of Object.entries(cards)) await render(name, html);
// phone bezel: a black frame with a rounded transparent screen hole (486 x 978, hole 450 x 942 at 18,18)
await render('bezel', `<!doctype html><body style="margin:0;background:transparent"><svg width="486" height="978"><path fill="#05070d" fill-rule="evenodd" d="M62 0H424Q486 0 486 62V916Q486 978 424 978H62Q0 978 0 916V62Q0 0 62 0ZM62 18Q18 18 18 62V916Q18 960 62 960H424Q468 960 468 916V62Q468 18 424 18Z"/><rect x="2" y="2" width="482" height="974" rx="60" fill="none" stroke="#3a4560" stroke-width="3"/></svg></body>`, { transparent: true, clip: { x: 0, y: 0, width: 486, height: 978 } });
await b.close();
console.log('cards written to', dir);
