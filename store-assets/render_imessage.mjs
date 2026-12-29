#!/usr/bin/env node
/**
 * Renders pixel-exact iMessage Sticker Pack ("NeerMojis") screenshots using NeerMinder's real
 * original sticker PNGs from `apple/NeerMinderStickers/StickerPNGs/`:
 *   - `IMESSAGE_APP_IPHONE_67` (1290 x 2796) — iPhone with Dynamic Island
 *   - `IMESSAGE_APP_IPAD_PRO_3GEN_129` (2048 x 2732) — 13-inch iPad
 */
import { execFileSync } from 'child_process';
import fs from 'fs';
import path from 'path';

const ROOT = path.resolve(path.dirname(new URL(import.meta.url).pathname), '..');
const STICKERS_DIR = path.join(ROOT, 'apple', 'NeerMinderStickers', 'StickerPNGs');
const OUT_DIR = path.join(ROOT, 'store-assets', 'rendered', 'imessage');
const TMP_HTML = path.join(ROOT, 'store-assets', '.tmp_imsg');
const CHROME = '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome';
const APP_ICON = path.join(ROOT, 'apple', 'NeerMinder', 'Assets.xcassets', 'AppIcon.appiconset', 'AppIcon.png');

fs.mkdirSync(OUT_DIR, { recursive: true });
fs.mkdirSync(TMP_HTML, { recursive: true });

function dataUri(p) {
  return `data:image/png;base64,${fs.readFileSync(p).toString('base64')}`;
}

const iconUri = dataUri(APP_ICON);
const stickerFiles = [
  'neermoji_01_chug.png',
  'neermoji_06_victory.png',
  'neermoji_08_sparkle.png',
  'neermoji_04_gym.png',
  'neermoji_05_coffee.png',
  'neermoji_11_fit_hydrate.png',
  'neermoji_12_fit_victory.png',
  'neermoji_02_think.png',
  'neermoji_03_desert.png'
];
const stickers = stickerFiles.map((f) => ({ name: f, uri: dataUri(path.join(STICKERS_DIR, f)) }));

function renderHtml(name, html, width, height, outPath) {
  const htmlPath = path.join(TMP_HTML, `${name}.html`);
  const profileDir = path.join(TMP_HTML, `prof_${name}`);
  fs.writeFileSync(htmlPath, html, 'utf8');
  fs.rmSync(outPath, { force: true });
  try {
    execFileSync(CHROME, [
      '--headless=new',
      '--disable-gpu',
      '--no-sandbox',
      '--hide-scrollbars',
      '--disable-crash-reporter',
      '--no-first-run',
      `--user-data-dir=${profileDir}`,
      '--force-device-scale-factor=1',
      `--window-size=${width},${height}`,
      `--screenshot=${outPath}`,
      `file://${htmlPath}`
    ], { stdio: 'pipe', timeout: 30000 });
  } catch (err) {
    if (!fs.existsSync(outPath) || fs.statSync(outPath).size < 1000) throw err;
  }
  fs.rmSync(profileDir, { recursive: true, force: true });
  execFileSync('sips', ['-z', String(height), String(width), outPath], { stdio: 'pipe' });
  console.log(`  ✓ Rendered ${path.relative(ROOT, outPath)} (${width}x${height})`);
}

function imessageHtml({ isPad, variant = 1 }) {
  const padScale = isPad ? 1.15 : 1.0;
  const cols = isPad ? 5 : 3;
  const drawerHeight = isPad ? 1140 : 1240;
  const gridStickers = isPad ? stickers.concat(stickers.slice(0, 1)) : stickers;

  const chatBubbles = variant === 1 ? `
    <div class="msg-in">Did you hit your water goal yet? 👀</div>
    <div class="sticker-out"><img src="${stickers[1].uri}" /></div>
    <div class="msg-out">Just crushed 90 oz! 💧🔥</div>
    <div class="sticker-in"><img src="${stickers[0].uri}" /></div>
  ` : `
    <div class="msg-in">Afternoon energy check ☕️</div>
    <div class="sticker-out"><img src="${stickers[4].uri}" /></div>
    <div class="msg-out">Time for a glass of water next!</div>
    <div class="sticker-in"><img src="${stickers[2].uri}" /></div>
  `;

  return `<!DOCTYPE html><html><head><meta charset="utf-8"><style>
    * { box-sizing: border-box; margin: 0; padding: 0; }
    html, body {
      width: 100%; height: 100%; overflow: hidden; background: #ffffff;
      font-family: -apple-system, BlinkMacSystemFont, "SF Pro Display", "Helvetica Neue", sans-serif;
      color: #0f172a;
      -webkit-font-smoothing: antialiased;
    }
    .screen { width: 100%; height: 100%; display: flex; flex-direction: column; background: #ffffff; }
    .status {
      height: ${isPad ? 70 : 126}px; padding: 0 ${isPad ? 48 : 74}px;
      display: flex; align-items: center; justify-content: space-between;
      font-size: ${isPad ? 32 : 44}px; font-weight: 700;
      background: rgba(248,250,252,0.95);
    }
    .nav {
      padding: ${isPad ? 22 : 16}px ${isPad ? 48 : 40}px ${isPad ? 26 : 24}px;
      display: flex; align-items: center; justify-content: space-between;
      background: rgba(248,250,252,0.95);
      border-bottom: 2px solid #e2e8f0;
    }
    .contact { display: flex; flex-direction: column; align-items: center; gap: 10px; }
    .avatar {
      width: ${isPad ? 96 : 108}px; height: ${isPad ? 96 : 108}px; border-radius: 50%;
      background: linear-gradient(135deg, #38bdf8, #147df0);
      color: #fff; font-size: ${isPad ? 42 : 46}px; font-weight: 800;
      display: flex; align-items: center; justify-content: center;
    }
    .cname { font-size: ${isPad ? 32 : 34}px; font-weight: 600; color: #0f172a; }
    .chat {
      flex: 1; padding: ${isPad ? 40 : 34}px ${isPad ? 88 : 42}px;
      display: flex; flex-direction: column; justify-content: center; gap: ${isPad ? 24 : 22}px;
      background: #ffffff; overflow: hidden;
    }
    .msg-in, .msg-out {
      max-width: 72%; padding: ${isPad ? 26 : 24}px ${isPad ? 36 : 34}px;
      border-radius: 42px; font-size: ${isPad ? 40 : 42}px; line-height: 1.3; font-weight: 500;
    }
    .msg-in { align-self: flex-start; background: #e9e9eb; color: #0f172a; border-bottom-left-radius: 14px; }
    .msg-out { align-self: flex-end; background: #147df0; color: #ffffff; border-bottom-right-radius: 14px; }
    .sticker-out { align-self: flex-end; }
    .sticker-in { align-self: flex-start; }
    .sticker-out img, .sticker-in img {
      width: ${isPad ? 300 : 280}px; height: ${isPad ? 300 : 280}px; object-fit: contain;
      filter: drop-shadow(0 12px 24px rgba(15, 23, 42, 0.14));
    }
    .input-bar {
      padding: 18px ${isPad ? 60 : 34}px 22px; display: flex; align-items: center; gap: 22px;
      border-top: 2px solid #e2e8f0; background: #ffffff;
    }
    .plus-btn {
      width: 78px; height: 78px; border-radius: 50%; background: #e2e8f0;
      display: flex; align-items: center; justify-content: center; font-size: 48px; color: #475569;
    }
    .field {
      flex: 1; height: 82px; border-radius: 42px; border: 2px solid #cbd5e1;
      padding: 0 34px; display: flex; align-items: center; color: #94a3b8; font-size: 36px;
    }
    .drawer {
      height: ${drawerHeight}px;
      background: #f1f5f9;
      border-top: 2px solid #cbd5e1;
      padding: 26px ${isPad ? 64 : 36}px 44px;
      display: flex; flex-direction: column;
    }
    .drawer-head {
      display: flex; align-items: center; gap: 20px; margin-bottom: 24px;
    }
    .drawer-head img {
      width: 72px; height: 72px; border-radius: 18px;
      box-shadow: 0 6px 16px rgba(20,125,240,0.25);
    }
    .drawer-title { font-size: 40px; font-weight: 800; color: #0f172a; }
    .drawer-sub { font-size: 28px; font-weight: 600; color: #64748b; }
    .grid {
      flex: 1; display: grid; grid-template-columns: repeat(${cols}, 1fr);
      gap: ${isPad ? 26 : 22}px; align-items: center; justify-items: center;
    }
    .cell {
      width: 100%; aspect-ratio: 1; border-radius: 36px;
      background: #ffffff; border: 2px solid rgba(15,23,42,0.06);
      display: flex; align-items: center; justify-content: center; padding: 18px;
      box-shadow: 0 8px 20px rgba(15,23,42,0.06);
    }
    .cell img { width: 100%; height: 100%; object-fit: contain; }
  </style></head>
  <body>
    <div class="screen">
      <div class="status">
        <span>9:41</span>
        <span>${isPad ? 'Wi-Fi • 100%' : '5G • 100%'}</span>
      </div>
      <div class="nav">
        <span style="color:#147df0;font-size:${isPad ? 42 : 44}px;font-weight:600;">‹ Messages</span>
        <div class="contact">
          <div class="avatar">M</div>
          <div class="cname">Maya</div>
        </div>
        <span style="color:#147df0;font-size:${isPad ? 42 : 44}px;">📹</span>
      </div>
      <div class="chat">${chatBubbles}</div>
      <div class="input-bar">
        <div class="plus-btn">+</div>
        <div class="field">iMessage</div>
      </div>
      <div class="drawer">
        <div class="drawer-head">
          <img src="${iconUri}" />
          <div>
            <div class="drawer-title">NeerMojis</div>
            <div class="drawer-sub">Free Hydration Stickers by NeerMinder</div>
          </div>
        </div>
        <div class="grid">
          ${gridStickers.map((s) => `<div class="cell"><img src="${s.uri}" /></div>`).join('')}
        </div>
      </div>
    </div>
  </body></html>`;
}

console.log('==> Rendering iMessage NeerMojis screenshots...');
renderHtml('imsg_iphone_1', imessageHtml({ isPad: false, variant: 1 }), 1290, 2796, path.join(OUT_DIR, 'iphone_67_01.png'));
renderHtml('imsg_iphone_2', imessageHtml({ isPad: false, variant: 2 }), 1290, 2796, path.join(OUT_DIR, 'iphone_67_02.png'));
renderHtml('imsg_iphone61_1', imessageHtml({ isPad: false, variant: 1 }), 1179, 2556, path.join(OUT_DIR, 'iphone_61_01.png'));
renderHtml('imsg_iphone61_2', imessageHtml({ isPad: false, variant: 2 }), 1179, 2556, path.join(OUT_DIR, 'iphone_61_02.png'));
renderHtml('imsg_ipad_1', imessageHtml({ isPad: true, variant: 1 }), 2048, 2732, path.join(OUT_DIR, 'ipad_13_01.png'));
renderHtml('imsg_ipad_2', imessageHtml({ isPad: true, variant: 2 }), 2048, 2732, path.join(OUT_DIR, 'ipad_13_02.png'));

fs.rmSync(TMP_HTML, { recursive: true, force: true });
console.log('✅ Rendered iMessage screenshots!');
