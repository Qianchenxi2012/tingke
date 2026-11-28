// 成片不变量验证：逐帧 seek 整部片子，检查转场期间是否出现过「两幕同时可见」。
//
// 用法：node tools/verify-film.mjs [秒数=56] [帧率=30]
// 退出码非 0 表示存在重叠帧。

import { spawn } from 'node:child_process';
import { existsSync } from 'node:fs';
import path from 'node:path';

const DUR = Number(process.argv[2] ?? 56);
const FPS = Number(process.argv[3] ?? 30);
const FILM = path.resolve(process.argv[4] ?? 'promo/film.html');
const CHROME = process.env.CHROME_PATH ?? 'C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe';
const PORT = 9334;
const sleep = ms => new Promise(r => setTimeout(r, ms));

async function main() {
  const profile = path.join(process.env.TEMP || '.', 'tingke-verify-profile');
  const proc = spawn(CHROME, [
    `--remote-debugging-port=${PORT}`, `--user-data-dir=${profile}`,
    '--headless=new', '--disable-gpu', '--hide-scrollbars', '--no-first-run',
    '--window-size=1920,1080', 'about:blank',
  ], { stdio: 'ignore' });

  let ver = null;
  for (let i = 0; i < 60 && !ver; i++) {
    try { ver = await (await fetch(`http://127.0.0.1:${PORT}/json/version`)).json(); } catch { await sleep(400); }
  }
  if (!ver) throw new Error('Chrome 调试端口未就绪');

  const ws = new WebSocket(ver.webSocketDebuggerUrl);
  await new Promise((res, rej) => { ws.onopen = res; ws.onerror = rej; });
  let id = 0; const pending = new Map();
  ws.onmessage = ev => {
    const m = JSON.parse(ev.data);
    if (m.id && pending.has(m.id)) { const p = pending.get(m.id); pending.delete(m.id); m.error ? p.reject(new Error(m.error.message)) : p.resolve(m.result); }
  };
  const send = (method, sessionId, params = {}) => new Promise((resolve, reject) => {
    const myId = ++id; pending.set(myId, { resolve, reject });
    ws.send(JSON.stringify({ id: myId, method, params, sessionId }));
    setTimeout(() => { if (pending.has(myId)) { pending.delete(myId); reject(new Error(`${method} 超时`)); } }, 180000);
  });

  const { targetId } = await send('Target.createTarget', undefined, { url: 'about:blank' });
  const { sessionId } = await send('Target.attachToTarget', undefined, { targetId, flatten: true });
  await send('Page.enable', sessionId);
  await send('Runtime.enable', sessionId);
  await send('Emulation.setDeviceMetricsOverride', sessionId, { width: 1920, height: 1080, deviceScaleFactor: 1, mobile: false });
  await send('Page.navigate', sessionId, { url: 'file:///' + FILM.replace(/\\/g, '/') + '?render=1' });
  for (let i = 0; i < 40; i++) {
    const { result } = await send('Runtime.evaluate', sessionId, { expression: 'window.__ready===true', returnByValue: true });
    if (result.value) break;
    await sleep(250);
  }

  const expr = `(() => {
    const scenes = [...document.querySelectorAll('.scene')];
    const n = ${DUR} * ${FPS};
    const bad = []; let maxSum = 0; let maxAt = 0;
    for (let k = 0; k < n; k++) {
      const t = k / ${FPS};
      window.__seek(t);
      const ops = scenes.map(e => parseFloat(e.style.opacity) || 0);
      const vis = ops.filter(o => o > 0.002).length;
      const sum = ops.reduce((a, b) => a + b, 0);
      if (sum > maxSum) { maxSum = sum; maxAt = t; }
      if (vis > 1) bad.push({ t: +t.toFixed(3), ops: ops.map(o => +o.toFixed(2)).join(' ') });
    }
    return { frames: n, overlapFrames: bad.length, first: bad.slice(0, 4), maxSum: +maxSum.toFixed(3), maxSumAt: +maxAt.toFixed(3) };
  })()`;
  const { result, exceptionDetails } = await send('Runtime.evaluate', sessionId, { expression: expr, returnByValue: true });
  if (exceptionDetails) throw new Error(exceptionDetails.text + ' ' + (exceptionDetails.exception?.description || ''));
  const r = result.value;
  console.log(`帧数 ${r.frames}`);
  console.log(`同时可见两幕以上的帧数：${r.overlapFrames}`);
  console.log(`单帧透明度之和的最大值：${r.maxSum}（出现在 ${r.maxSumAt}s；>1.01 说明存在叠加）`);
  if (r.overlapFrames) console.log('前几帧：', JSON.stringify(r.first));

  ws.close(); proc.kill();
  process.exit(r.overlapFrames || r.maxSum > 1.01 ? 1 : 0);
}

main().catch(e => { console.error('验证失败:', e.message); process.exit(2); });
