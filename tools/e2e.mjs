// Browser end-to-end checks of the booth behaviours that unit tests cannot reach: replay-checked board, one device per round,
// toggle input and the operator PIN. Uses real DevTools input events. node tools/e2e.mjs [index.html] [output.txt]
import { launch } from './cdp.mjs';
import { resolve } from 'node:path';
import { writeFileSync } from 'node:fs';

const page = 'file://' + resolve(process.argv[2] || 'build/dist/js/productionExecutable/index.html');
const outFile = process.argv[3] || '/tmp/apogee-e2e.txt';
const b = await launch({});
const lines = [];
let failed = 0;
const check = (name, ok, detail = '') => { lines.push(`${ok ? 'PASS' : 'FAIL'}  ${name}${detail ? '  (' + detail + ')' : ''}`); if (!ok) failed++; };
const A = (expr) => b.eval(`window.__apogee.${expr}`);
const state = async () => JSON.parse(await A('state()'));
const mouse = (type) => b.send('Input.dispatchMouseEvent', { type, x: 900, y: 500, button: 'left', buttons: type === 'mousePressed' ? 1 : 0, clickCount: 1 });
const key = (type) => b.send('Input.dispatchKeyEvent', { type, key: 'x', code: 'KeyX', text: type === 'keyDown' ? 'x' : undefined, windowsVirtualKeyCode: 88 });
let dialogAnswer = null;
b.on((d) => { if (d.method === 'Page.javascriptDialogOpening') b.send('Page.handleJavaScriptDialog', { accept: dialogAnswer !== null, promptText: dialogAnswer ?? '' }); });

await b.goto(page);
await b.wait(800);
const codes = await A('houseCodes()');

// 1. Board entries are re-simulated: a forged score is replaced, a damaged replay is deleted.
const good = codes[0];
// the first house run replayed for twice the length of a real round: it reproduces its own score and digest but is not a real round
const overlong = 'AQAAAhCoRvsBACYLGxAhEC0XLQsVFyMQERcpFykXGR8ZHx8fJR8tFycXKRclHy0XKR8VFx0EAR8lFykQDwsrHx8QKwsZEBEHGxArHwcBLQsdHx8EAR8VByEBAQEBBysHKwEXAQEBAQEBHycXCRAbEC0fExctFx0XLRAXBy0XBwEBAQEBDgsOARIBDh8OAQ4HDgQOBAsHFxAtFxsBAQEBAQEBAQEBAQEBAR8XEBcBAQEBAQEBAQQDFw8fHR8bHx0fIx8tAQEBAQEBBwQHIx8tByEBARAbHwkBAQEOFw4BJgEtAS0QLRcbASEBLRcfHyUfIwEBAQEBAQEBAQEBAQEBAQEfIxfZLK0QuFI';
const damaged = good.slice(0, 20) + (good[20] === 'A' ? 'B' : 'A') + good.slice(21);
const entry = (code, score, callsign, course = 0) => ({ code, score, alt: 1, at: Date.now(), callsign, course });
await b.eval(`localStorage.setItem('apogee.store.v1', JSON.stringify({ entries: [${JSON.stringify(entry(good, 999999, 'FORGED'))}, ${JSON.stringify(entry(damaged, 5000, 'DAMAGED'))}, ${JSON.stringify(entry(codes[3], 5000, 'WRONGCOURSE', 0))}, ${JSON.stringify(entry(overlong, 9000, 'OVERLONG', 0))}], ascent: 0, ascentDay: 0, rounds: 0, aborted: 0, cycleSecondsTotal: 0, houseOverrides: {} }))`);
await b.send('Page.reload');
await b.wait(1200);
await A('setCourse(0)');
await A('fast(60)');
const msg = JSON.parse(await A('board()'));
const st1 = await state();
check('forged score on a valid replay is replaced by the re-simulated score', msg.top.split(';').some((r) => r.split('|')[0] !== '' && Number(r.split('|')[1]) < 999999 && Number(r.split('|')[1]) > 1000), msg.top);
check('damaged replay is rejected and removed', !msg.top.includes('DAMAGED'), `rejected=${st1.rejected}`);
check('a replay of another course or of twice the round length cannot enter the board', st1.rejected === 3 && !msg.top.includes('WRONGCOURSE') && !msg.top.includes('OVERLONG'), `rejected=${st1.rejected}`);

// 2. One device per round: after a mouse press starts the round, the keyboard is ignored until the round is over.
await b.send('Page.reload');
await b.wait(1200);
await b.eval(`localStorage.clear()`);
await b.send('Page.reload');
await b.wait(1200);
await mouse('mousePressed'); await A('fast(3)'); await mouse('mouseReleased'); await A('fast(2)');
let s = await state();
check('a mouse press starts the countdown', s.mode === 'READY', s.mode);
await A('fast(160)');
s = await state();
check('round is running', s.mode === 'PLAY', s.mode);
await key('keyDown');
check('keyboard is ignored during a mouse round', (await A('held()')) === false);
await key('keyUp');
await mouse('mousePressed');
check('the device that started the round still works', (await A('held()')) === true);
await mouse('mouseReleased');

// 3. Toggle input: one press holds, the next press releases.
await A('operator()');
await b.eval(`document.getElementById('op-toggle').click()`);
await A('operator()');
await mouse('mousePressed'); await mouse('mouseReleased');
const heldAfterOne = await A('held()');
await mouse('mousePressed'); await mouse('mouseReleased');
const heldAfterTwo = await A('held()');
check('toggle input: first press holds, second press releases', heldAfterOne === true && heldAfterTwo === false, `${heldAfterOne}/${heldAfterTwo}`);

// 4. Operator PIN
await A('operator()');
await b.eval(`const p = document.getElementById('op-pin'); p.value = '4321'; p.dispatchEvent(new Event('change'))`);
await A('operator()');
dialogAnswer = '0000';
await A('operator()');
await b.wait(300);
const openedWrong = await b.eval(`!!document.getElementById('op')`);
const denied = (await b.eval(`JSON.parse(localStorage.getItem('apogee.store.v1')).operatorDenied`));
dialogAnswer = '4321';
await A('operator()');
await b.wait(300);
const openedRight = await b.eval(`!!document.getElementById('op')`);
check('operator panel stays closed with a wrong PIN and counts the attempt', openedWrong === false && denied === 1, `denied=${denied}`);
check('operator panel opens with the right PIN', openedRight === true);

lines.push('', `${lines.filter((l) => l.startsWith('PASS')).length} passed, ${failed} failed. ${new Date().toISOString()}. Chromium ${await b.eval('navigator.userAgent.match(/Chrome\\/[0-9.]+/)[0]')}`);
console.log(lines.join('\n'));
writeFileSync(outFile, lines.join('\n') + '\n');
await b.close();
process.exit(failed ? 1 : 0);
