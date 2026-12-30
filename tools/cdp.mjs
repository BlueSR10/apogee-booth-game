// Minimal Chrome DevTools Protocol client using only Node built-ins (Node 22+ has global WebSocket and fetch).
import { spawn } from 'node:child_process';
import { mkdtempSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';

export async function launch({ port = 9333, width = 1920, height = 1080, extra = [] } = {}) {
  const dir = mkdtempSync(join(tmpdir(), 'apogee-chromium-'));
  const args = [
    '--headless=new', '--no-sandbox', '--disable-gpu', '--allow-file-access-from-files', '--autoplay-policy=no-user-gesture-required',
    '--hide-scrollbars', '--mute-audio', `--remote-debugging-port=${port}`, `--window-size=${width},${height}`, `--user-data-dir=${dir}`, ...extra, 'about:blank',
  ];
  const proc = spawn(process.env.CHROMIUM || '/usr/bin/chromium', args, { stdio: 'ignore' });
  let wsUrl = null;
  for (let i = 0; i < 100 && !wsUrl; i++) {
    await new Promise((r) => setTimeout(r, 200));
    try {
      const list = await (await fetch(`http://127.0.0.1:${port}/json`)).json();
      const page = list.find((t) => t.type === 'page');
      if (page) wsUrl = page.webSocketDebuggerUrl;
    } catch { /* not up yet */ }
  }
  if (!wsUrl) { proc.kill(); throw new Error('chromium did not start'); }
  const ws = new WebSocket(wsUrl);
  await new Promise((res, rej) => { ws.onopen = res; ws.onerror = rej; });
  let id = 0;
  const pending = new Map();
  const listeners = [];
  ws.onmessage = (m) => {
    const d = JSON.parse(m.data);
    if (d.id && pending.has(d.id)) { const { res, rej } = pending.get(d.id); pending.delete(d.id); d.error ? rej(new Error(JSON.stringify(d.error))) : res(d.result); }
    else listeners.forEach((l) => l(d));
  };
  const send = (method, params = {}) => new Promise((res, rej) => { const i = ++id; pending.set(i, { res, rej }); ws.send(JSON.stringify({ id: i, method, params })); });
  await send('Page.enable');
  await send('Runtime.enable');
  await send('Emulation.setDeviceMetricsOverride', { width, height, deviceScaleFactor: 1, mobile: false });
  const api = {
    send,
    on: (fn) => listeners.push(fn),
    async goto(url) { await send('Page.navigate', { url }); await new Promise((r) => setTimeout(r, 1500)); },
    async eval(expr) {
      const r = await send('Runtime.evaluate', { expression: expr, returnByValue: true, awaitPromise: true });
      if (r.exceptionDetails) throw new Error(JSON.stringify(r.exceptionDetails));
      return r.result.value;
    },
    async shot(path, quality = 90) {
      const r = await send('Page.captureScreenshot', { format: 'png' });
      writeFileSync(path, Buffer.from(r.data, 'base64'));
    },
    async wait(ms) { await new Promise((r) => setTimeout(r, ms)); },
    async close() { try { await send('Browser.close'); } catch { /* ignore */ } ws.close(); proc.kill(); },
  };
  return api;
}
