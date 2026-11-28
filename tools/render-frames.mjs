// 逐帧渲染器：用 CDP 直接控制 Chrome，把 film.html 的时间轴定在指定秒数再截图。
// 输出 PNG 序列，交给 ffmpeg 合成 MP4。
//
// 用法：node tools/render-frames.mjs <总秒数> <帧率> <输出目录> [film.html 路径]

import { spawn } from 'node:child_process';
import { mkdir, writeFile, rm } from 'node:fs/promises';
import { existsSync } from 'node:fs';
import path from 'node:path';

const TOTAL = Number(process.argv[2] ?? 54);
const FPS = Number(process.argv[3] ?? 30);
const OUTDIR = path.resolve(process.argv[4] ?? 'promo/frames');
const FILM = path.resolve(process.argv[5] ?? 'promo/film.html');

const CHROME = process.env.CHROME_PATH
  ?? 'C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe';
const PORT = 9333;
const W = 1920, H = 1080;

const sleep = ms => new Promise(r => setTimeout(r, ms));

async function findChrome() {
  const cands = [
    CHROME,
    'C:\\Program Files (x86)\\Google\\Chrome\\Application\\chrome.exe',
    'C:\\Program Files (x86)\\Microsoft\\Edge\\Application\\msedge.exe',
    'C:\\Program Files\\Microsoft\\Edge\\Application\\msedge.exe',
  ];
  for (const c of cands) if (existsSync(c)) return c;
  throw new Error('找不到 Chrome/Edge');
}

class CDP {
  constructor(ws) { this.ws = ws; this.id = 0; this.pending = new Map(); }
  static async attach(wsUrl) {
    const ws = new WebSocket(wsUrl);
    await new Promise((res, rej) => { ws.onopen = res; ws.onerror = rej; });
    const c = new CDP(ws);
    ws.onmessage = ev => {
      const msg = JSON.parse(ev.data);
      if (msg.id && c.pending.has(msg.id)) {
        const { resolve, reject } = c.pending.get(msg.id);
        c.pending.delete(msg.id);
        msg.error ? reject(new Error(msg.error.message)) : resolve(msg.result);
      }
    };
    return c;
  }
  send(method, params = {}) {
    const id = ++this.id;
    this.ws.send(JSON.stringify({ id, method, params }));
    return new Promise((resolve, reject) => {
      this.pending.set(id, { resolve, reject });
      setTimeout(() => {
        if (this.pending.has(id)) { this.pending.delete(id); reject(new Error(`${method} 超时`)); }
      }, 120000);
    });
  }
  close() { this.ws.close(); }
}

async function main() {
  const chrome = await findChrome();
  // 不清空目录：逐帧覆盖即可（批量删除会触发安全策略拦截）
  await mkdir(OUTDIR, { recursive: true });

  const profile = path.join(process.env.TEMP || '.', 'tingke-render-profile');
  const proc = spawn(chrome, [
    `--remote-debugging-port=${PORT}`,
    `--user-data-dir=${profile}`,
    '--headless=new',
    '--disable-gpu',
    '--hide-scrollbars',
    '--no-first-run',
    '--no-default-browser-check',
    '--disable-extensions',
    '--force-device-scale-factor=1',
    `--window-size=${W},${H}`,
    'about:blank',
  ], { stdio: 'ignore', detached: false });

  // 等 CDP 端点就绪
  let wsUrl = null;
  for (let i = 0; i < 60; i++) {
    try {
      const r = await fetch(`http://127.0.0.1:${PORT}/json/version`);
      const j = await r.json();
      wsUrl = j.webSocketDebuggerUrl;
      if (wsUrl) break;
    } catch { /* 还没起来 */ }
    await sleep(500);
  }
  if (!wsUrl) { proc.kill(); throw new Error('Chrome 调试端口未就绪'); }

  const browser = await CDP.attach(wsUrl);
  const { targetId } = await browser.send('Target.createTarget', { url: 'about:blank' });
  const { sessionId } = await browser.send('Target.attachToTarget', { targetId, flatten: true });

  // 会话级 send
  const sess = {
    id: 0,
    pending: new Map(),
    send(method, params = {}) {
      const id = ++this.id;
      browser.ws.send(JSON.stringify({ id, method, params, sessionId }));
      return new Promise((resolve, reject) => {
        this.pending.set(id, { resolve, reject });
        setTimeout(() => {
          if (this.pending.has(id)) { this.pending.delete(id); reject(new Error(`${method} 超时`)); }
        }, 120000);
      });
    },
  };
  browser.ws.addEventListener('message', ev => {
    const msg = JSON.parse(ev.data);
    if (msg.sessionId === sessionId && msg.id && sess.pending.has(msg.id)) {
      const { resolve, reject } = sess.pending.get(msg.id);
      sess.pending.delete(msg.id);
      msg.error ? reject(new Error(msg.error.message)) : resolve(msg.result);
    }
  });

  await sess.send('Page.enable');
  await sess.send('Runtime.enable');
  await sess.send('Emulation.setDeviceMetricsOverride', {
    width: W, height: H, deviceScaleFactor: 1, mobile: false,
    screenWidth: W, screenHeight: H,
  });
  // 关掉浏览器 UI 留下的可视区差
  await sess.send('Emulation.setVisibleSize', { width: W, height: H }).catch(() => {});

  const url = 'file:///' + FILM.replace(/\\/g, '/') + '?render=1';
  await sess.send('Page.navigate', { url });
  await sleep(2500);

  // 等页面就绪
  for (let i = 0; i < 40; i++) {
    const { result } = await sess.send('Runtime.evaluate', {
      expression: 'window.__ready === true', returnByValue: true,
    });
    if (result.value) break;
    await sleep(300);
  }

  const frames = Math.round(TOTAL * FPS);
  const t0 = Date.now();
  for (let i = 0; i < frames; i++) {
    const t = i / FPS;
    await sess.send('Runtime.evaluate', {
      expression: `window.__seek(${t})`, returnByValue: true,
    });
    // 给 transition 一点时间落到目标状态
    await sleep(34);
    const { data } = await sess.send('Page.captureScreenshot', {
      format: 'png',
      captureBeyondViewport: false,
      fromSurface: true,
      clip: { x: 0, y: 0, width: W, height: H, scale: 1 },
    });
    await writeFile(path.join(OUTDIR, `f${String(i).padStart(5, '0')}.png`), Buffer.from(data, 'base64'));
    if (i % 30 === 0) {
      const done = i / frames;
      const el = (Date.now() - t0) / 1000;
      const eta = done > 0 ? el / done - el : 0;
      process.stdout.write(`\r[${i}/${frames}] ${(done * 100).toFixed(0)}%  已用 ${el.toFixed(0)}s  预计剩余 ${eta.toFixed(0)}s   `);
    }
  }
  process.stdout.write('\n');
  console.log(`共 ${frames} 帧，用时 ${((Date.now() - t0) / 1000).toFixed(0)}s`);

  browser.close();
  proc.kill();
  process.exit(0);
}

main().catch(e => { console.error('渲染失败:', e.message); process.exit(1); });
