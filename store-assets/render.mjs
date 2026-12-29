#!/usr/bin/env node
/**
 * Reusable HTML/CSS -> Headless Chrome App Store & Play Store Marketing Screenshot Renderer.
 * Uses REAL Apple device bezel PNGs (`store-assets/frames/`):
 *   - Apple iPhone 16 Pro Max Black Titanium (1470x3000, Dynamic Island, screen cutout +75,+66 1320x2868)
 *   - Apple iPad Pro 13-inch (M5) Black (2300x3000, screen cutout +118,+124 2064x2752)
 *   - Apple Watch Series 11 46mm (560x880, screen cutout +72,+192 416x496)
 *
 * Outputs exact App Store Connect pixel dimensions:
 *   - iPhone 6.7"/6.9" (`APP_IPHONE_67`): 1290 x 2796
 *   - iPad Pro 12.9"/13" (`APP_IPAD_PRO_3GEN_129`): 2048 x 2732
 *   - Apple Watch Ultra/Series 10 (`APP_WATCH_ULTRA`): 410 x 502
 *   - IAP Review Screenshot (`iap_review_tipjar.png`): 1290 x 2796
 *
 * Drop an optional real Home Screen Widgets screenshot at `store-assets/raw/iphone/widgets_homescreen.png`
 * and re-run `node store-assets/render.mjs` to automatically include a real Widgets slide!
 */
import { execFileSync } from 'child_process';
import fs from 'fs';
import path from 'path';

const ROOT = path.resolve(path.dirname(new URL(import.meta.url).pathname), '..');
const RAW_IPHONE = path.join(ROOT, 'store-assets', 'raw', 'iphone');
const RAW_IPAD = path.join(ROOT, 'store-assets', 'raw', 'ipad');
const FRAMES = path.join(ROOT, 'store-assets', 'frames');
const OUT_DIR = path.join(ROOT, 'store-assets', 'rendered');
const TMP_HTML = path.join(ROOT, 'store-assets', '.tmp_html');

const CHROME = '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome';
const APP_ICON_PATH = path.join(ROOT, 'apple', 'NeerMinder', 'Assets.xcassets', 'AppIcon.appiconset', 'AppIcon.png');

fs.rmSync(path.join(OUT_DIR, 'iphone_69'), { recursive: true, force: true });
fs.rmSync(path.join(OUT_DIR, 'ipad_13'), { recursive: true, force: true });
fs.rmSync(path.join(OUT_DIR, 'watch_ultra'), { recursive: true, force: true });
fs.mkdirSync(path.join(OUT_DIR, 'iphone_69'), { recursive: true });
fs.mkdirSync(path.join(OUT_DIR, 'ipad_13'), { recursive: true });
fs.mkdirSync(path.join(OUT_DIR, 'watch_ultra'), { recursive: true });
fs.mkdirSync(TMP_HTML, { recursive: true });

function dataUri(filePath) {
  const buf = fs.readFileSync(filePath);
  const ext = path.extname(filePath).toLowerCase();
  const mime = ext === '.jpg' || ext === '.jpeg' ? 'image/jpeg' : ext === '.svg' ? 'image/svg+xml' : 'image/png';
  return `data:${mime};base64,${buf.toString('base64')}`;
}

const iconDataUri = dataUri(APP_ICON_PATH);
const iphoneFrameUri = dataUri(path.join(FRAMES, 'iphone_16_pro_max.png'));
const ipadFrameUri = dataUri(path.join(FRAMES, 'ipad_pro_13.png'));
const watchFrameUri = dataUri(path.join(FRAMES, 'apple_watch.png'));

function renderHtmlToPng(name, html, width, height, outPath) {
  const htmlPath = path.join(TMP_HTML, `${name}.html`);
  const profileDir = path.join(TMP_HTML, `profile_${name.replace(/[^a-z0-9]/gi, '_')}`);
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
    if (!fs.existsSync(outPath) || fs.statSync(outPath).size < 1000) {
      throw err;
    }
  }
  fs.rmSync(profileDir, { recursive: true, force: true });
  execFileSync('sips', ['-z', String(height), String(width), outPath], { stdio: 'pipe' });
  console.log(`  ✓ Rendered ${path.relative(ROOT, outPath)} (${width}x${height})`);
}

const BASE_CSS = `
* { box-sizing: border-box; margin: 0; padding: 0; }
html, body {
  width: 100%; height: 100%; overflow: hidden;
  font-family: -apple-system, BlinkMacSystemFont, "SF Pro Display", "Helvetica Neue", sans-serif;
  -webkit-font-smoothing: antialiased;
}
.canvas {
  position: relative; width: 100%; height: 100%;
  display: flex; flex-direction: column; align-items: center;
  overflow: hidden;
}
.glow {
  position: absolute; border-radius: 50%; filter: blur(110px); opacity: 0.55; pointer-events: none;
}
.kicker {
  display: inline-flex; align-items: center; gap: 12px;
  padding: 14px 30px; border-radius: 999px;
  background: rgba(255,255,255,0.22);
  border: 1.5px solid rgba(255,255,255,0.38);
  backdrop-filter: blur(20px);
  font-size: 32px; font-weight: 700; letter-spacing: 0.02em;
  margin-bottom: 26px;
}
.title {
  font-size: 96px; font-weight: 800; line-height: 1.04; letter-spacing: -0.03em;
  text-align: center; max-width: 1120px;
}
.subtitle {
  margin-top: 22px; font-size: 40px; font-weight: 500; line-height: 1.32;
  text-align: center; max-width: 1040px; opacity: 0.92;
}
/* Real Apple iPhone 16 Pro Max bezel (1470x3000, cutout +75,+66 1320x2868) scaled cleanly to 960x1959 */
.real-iphone-wrap {
  position: relative;
  width: 960px;
  height: 1959.18px;
  filter: drop-shadow(0 52px 84px rgba(8, 22, 48, 0.44));
}
.real-iphone-screen {
  position: absolute;
  left: 5.102%;
  top: 2.200%;
  width: 89.796%;
  height: 95.600%;
  border-radius: 92px;
  overflow: hidden;
  background: #ffffff;
}
.real-iphone-screen img {
  width: 100%; height: 100%; object-fit: cover; display: block;
}
.real-iphone-bezel {
  position: absolute; inset: 0; width: 100%; height: 100%;
  pointer-events: none; z-index: 4;
}
/* Real Apple Watch S11 46mm bezel (560x880, cutout +72,+192 416x496) */
.real-watch-tease {
  position: absolute;
  width: 390px;
  height: 612.86px;
  z-index: 12;
  filter: drop-shadow(0 36px 56px rgba(4, 14, 34, 0.52));
}
.real-watch-screen {
  position: absolute;
  left: 12.857%;
  top: 21.818%;
  width: 74.286%;
  height: 56.364%;
  border-radius: 44px;
  overflow: hidden;
  background: #000;
}
.real-watch-screen img {
  width: 100%; height: 100%; object-fit: cover; display: block;
}
.real-watch-bezel {
  position: absolute; inset: 0; width: 100%; height: 100%;
  pointer-events: none; z-index: 4;
}
.badge-pill {
  display: inline-flex; align-items: center; gap: 12px;
  padding: 18px 28px; border-radius: 999px;
  background: rgba(255,255,255,0.95);
  color: #0f172a;
  font-size: 31px; font-weight: 700;
  box-shadow: 0 22px 48px rgba(15, 23, 42, 0.22);
}
`;

function iphoneRealFrameSlide({ bg, fg = '#ffffff', kicker, title, subtitle, imgPath, pills = [], glow1, glow2, phoneTop = 76, phoneShiftX = 0, watchOverlayUri = null }) {
  const imgUri = dataUri(imgPath);
  const pillHtml = pills.map((p) =>
    `<div class="badge-pill" style="position:absolute; ${p.pos}; z-index:10;">
      <span style="font-size:34px;">${p.icon}</span><span>${p.text}</span>
    </div>`
  ).join('');

  const watchHtml = watchOverlayUri ? `
    <div class="real-watch-tease" style="right:-128px; bottom:210px; transform:rotate(4deg);">
      <div class="real-watch-screen"><img src="${watchOverlayUri}" /></div>
      <img class="real-watch-bezel" src="${watchFrameUri}" />
    </div>
  ` : '';

  return `<!DOCTYPE html><html><head><meta charset="utf-8"><style>${BASE_CSS}</style></head>
  <body>
    <div class="canvas" style="background:${bg}; color:${fg}; padding-top:122px;">
      <div class="glow" style="width:900px;height:900px;top:-220px;left:-200px;background:${glow1};"></div>
      <div class="glow" style="width:850px;height:850px;bottom:-180px;right:-180px;background:${glow2};"></div>
      <div style="position:relative;z-index:2;display:flex;flex-direction:column;align-items:center;">
        <div class="kicker">${kicker}</div>
        <div class="title">${title}</div>
        <div class="subtitle">${subtitle}</div>
      </div>
      <div style="position:relative;z-index:3;margin-top:${phoneTop}px;transform:translateX(${phoneShiftX}px);">
        <div class="real-iphone-wrap">
          <div class="real-iphone-screen"><img src="${imgUri}" /></div>
          <img class="real-iphone-bezel" src="${iphoneFrameUri}" />
        </div>
        ${watchHtml}
        ${pillHtml}
      </div>
    </div>
  </body></html>`;
}

// Apple Watch full-bleed 410x502 screens matching NeerMinderWatchApp.swift
function watchScreenHtml(mode) {
  const base = `
    * { box-sizing: border-box; margin: 0; padding: 0; }
    html, body {
      width: 410px; height: 502px; overflow: hidden; background: #000; color: #fff;
      font-family: -apple-system, BlinkMacSystemFont, "SF Compact Rounded", "SF Pro Display", sans-serif;
      -webkit-font-smoothing: antialiased;
    }
    .w { width: 410px; height: 502px; padding: 30px 30px 26px; display: flex; flex-direction: column; position: relative; }
    .topbar { display: flex; justify-content: space-between; align-items: center; margin-bottom: 10px; }
    .wtitle { font-size: 24px; font-weight: 700; color: #38bdf8; }
    .wtime { font-size: 24px; font-weight: 700; color: #fff; }
  `;

  if (mode === 'ring') {
    return `<!DOCTYPE html><html><head><meta charset="utf-8"><style>${base}</style></head><body>
      <div class="w" style="background:radial-gradient(circle at 50% 45%, rgba(20,125,240,0.28), #000 72%);">
        <div class="topbar"><span class="wtitle">NeerMinder</span><span class="wtime">9:41</span></div>
        <div style="flex:1;display:flex;flex-direction:column;align-items:center;justify-content:center;">
          <div style="width:266px;height:266px;border-radius:50%;background:conic-gradient(#38bdf8 0% 76%, rgba(56,189,248,0.18) 76% 100%);display:flex;align-items:center;justify-content:center;box-shadow:0 0 40px rgba(20,125,240,0.35);">
            <div style="width:218px;height:218px;border-radius:50%;background:#060c16;display:flex;flex-direction:column;align-items:center;justify-content:center;">
              <svg width="60" height="60" viewBox="0 0 24 24" fill="#38bdf8" style="margin-bottom:6px;"><path d="M12 2.69l5.66 5.66a8 8 0 1 1-11.31 0z"/></svg>
              <div style="font-size:52px;font-weight:800;line-height:1;">76%</div>
              <div style="font-size:22px;color:#94a3b8;font-weight:600;margin-top:4px;">68 / 90 oz</div>
            </div>
          </div>
        </div>
        <div style="display:flex;justify-content:center;gap:12px;">
          <div style="padding:12px 24px;border-radius:99px;background:#147df0;font-size:22px;font-weight:700;">+ 8 oz</div>
          <div style="padding:12px 24px;border-radius:99px;background:rgba(255,255,255,0.14);font-size:22px;font-weight:700;">+ 16 oz</div>
        </div>
      </div>
    </body></html>`;
  }

  if (mode === 'cups') {
    return `<!DOCTYPE html><html><head><meta charset="utf-8"><style>${base}
      .grid { flex:1; display:grid; grid-template-columns:1fr 1fr; gap:14px; margin-top:8px; }
      .cup { border-radius:30px; background:rgba(255,255,255,0.11); border:1.5px solid rgba(255,255,255,0.14); display:flex; flex-direction:column; align-items:center; justify-content:center; gap:6px; }
      .amt { font-size:28px; font-weight:800; }
      .lbl { font-size:19px; color:#94a3b8; font-weight:600; }
    </style></head><body>
      <div class="w">
        <div class="topbar"><span class="wtitle">Quick Cups</span><span class="wtime">9:41</span></div>
        <div class="grid">
          <div class="cup" style="background:rgba(20,125,240,0.28);border-color:rgba(56,189,248,0.45);"><div style="font-size:44px;">💧</div><div class="amt">8 oz</div><div class="lbl">Water</div></div>
          <div class="cup" style="background:rgba(56,189,248,0.22);"><div style="font-size:44px;">🧴</div><div class="amt">16.9 oz</div><div class="lbl">Bottle</div></div>
          <div class="cup" style="background:rgba(161,98,7,0.28);"><div style="font-size:44px;">☕</div><div class="amt">12 oz</div><div class="lbl">Coffee</div></div>
          <div class="cup" style="background:rgba(16,185,129,0.24);"><div style="font-size:44px;">⚡</div><div class="amt">16 oz</div><div class="lbl">Electrolyte</div></div>
        </div>
      </div>
    </body></html>`;
  }

  if (mode === 'entry') {
    return `<!DOCTYPE html><html><head><meta charset="utf-8"><style>${base}</style></head><body>
      <div class="w" style="background:radial-gradient(circle at 50% 40%, rgba(14,165,233,0.22), #000 70%);">
        <div class="topbar"><span class="wtitle">Add Drink</span><span class="wtime">9:41</span></div>
        <div style="text-align:center;margin-top:8px;font-size:22px;font-weight:700;color:#94a3b8;">💧 Water • Digital Crown</div>
        <div style="flex:1;display:flex;align-items:center;justify-content:space-between;padding:0 6px;">
          <div style="width:74px;height:74px;border-radius:50%;background:rgba(255,255,255,0.14);display:flex;align-items:center;justify-content:center;font-size:42px;font-weight:700;">−</div>
          <div style="text-align:center;">
            <div style="font-size:84px;font-weight:800;line-height:1;color:#38bdf8;">12</div>
            <div style="font-size:26px;font-weight:700;color:#cbd5e1;margin-top:4px;">oz</div>
          </div>
          <div style="width:74px;height:74px;border-radius:50%;background:rgba(255,255,255,0.14);display:flex;align-items:center;justify-content:center;font-size:42px;font-weight:700;">+</div>
        </div>
        <div style="height:10px;border-radius:99px;background:rgba(255,255,255,0.15);overflow:hidden;margin-bottom:22px;">
          <div style="width:58%;height:100%;background:linear-gradient(90deg,#38bdf8,#147df0);border-radius:99px;"></div>
        </div>
        <div style="width:100%;padding:20px;border-radius:99px;background:linear-gradient(90deg,#0284c7,#2563eb);text-align:center;font-size:28px;font-weight:800;">Log 12 oz</div>
      </div>
    </body></html>`;
  }

  return `<!DOCTYPE html><html><head><meta charset="utf-8"><style>${base}
    .row { display:flex; justify-content:space-between; align-items:center; padding:16px 18px; border-radius:24px; background:rgba(255,255,255,0.1); margin-bottom:12px; }
  </style></head><body>
    <div class="w">
      <div class="topbar"><span class="wtitle">Streak &amp; Logs</span><span class="wtime">9:41</span></div>
      <div style="padding:18px 20px;border-radius:28px;background:linear-gradient(135deg,rgba(249,115,22,0.28),rgba(234,88,12,0.14));border:1.5px solid rgba(251,146,60,0.45);display:flex;align-items:center;justify-content:space-between;margin-bottom:16px;">
        <div><div style="font-size:20px;color:#fdba74;font-weight:700;">CURRENT STREAK</div><div style="font-size:42px;font-weight:800;">12 Days</div></div>
        <div style="font-size:52px;">🔥</div>
      </div>
      <div class="row"><div><div style="font-size:23px;font-weight:700;">💧 Water</div><div style="font-size:18px;color:#94a3b8;">4:15 PM</div></div><div style="font-size:24px;font-weight:800;color:#38bdf8;">12 oz</div></div>
      <div class="row"><div><div style="font-size:23px;font-weight:700;">🍵 Matcha</div><div style="font-size:18px;color:#94a3b8;">2:30 PM</div></div><div style="font-size:24px;font-weight:800;color:#34d399;">12 oz</div></div>
      <div class="row"><div><div style="font-size:23px;font-weight:700;">⚡ Electrolyte</div><div style="font-size:18px;color:#94a3b8;">12:15 PM</div></div><div style="font-size:24px;font-weight:800;color:#22d3ee;">16.9 oz</div></div>
    </div>
  </body></html>`;
}

// Real Apple iPad Pro 13-inch (M5) Black bezel (2300x3000, screen cutout +118,+124 2064x2752)
function ipadRealFrameSlide({ bg, kicker, title, subtitle, imgFile, glow1, glow2 }) {
  const imgUri = dataUri(path.join(RAW_IPAD, imgFile));
  return `<!DOCTYPE html><html><head><meta charset="utf-8"><style>
  ${BASE_CSS}
  .kicker { font-size: 38px; padding: 18px 36px; margin-bottom: 28px; }
  .title { font-size: 110px; max-width: 1760px; }
  .subtitle { font-size: 46px; max-width: 1620px; margin-top: 20px; }
  .real-ipad-wrap {
    position: relative; z-index: 3; margin-top: 72px;
    width: 1680px; height: 2191.3px;
    filter: drop-shadow(0 54px 96px rgba(8, 22, 48, 0.44));
  }
  .real-ipad-screen {
    position: absolute;
    left: 5.130%;
    top: 4.133%;
    width: 89.739%;
    height: 91.733%;
    border-radius: 34px;
    overflow: hidden;
    background: #fff;
  }
  .real-ipad-screen img { width: 100%; height: 100%; object-fit: cover; display: block; }
  .real-ipad-bezel { position: absolute; inset: 0; width: 100%; height: 100%; pointer-events: none; z-index: 4; }
  </style></head>
  <body>
    <div class="canvas" style="background:${bg}; color:#fff; padding-top:112px;">
      <div class="glow" style="width:1100px;height:1100px;top:-260px;left:-220px;background:${glow1};"></div>
      <div class="glow" style="width:1000px;height:1000px;bottom:-220px;right:-200px;background:${glow2};"></div>
      <div style="position:relative;z-index:2;display:flex;flex-direction:column;align-items:center;">
        <div class="kicker">${kicker}</div>
        <div class="title">${title}</div>
        <div class="subtitle">${subtitle}</div>
      </div>
      <div class="real-ipad-wrap">
        <div class="real-ipad-screen"><img src="${imgUri}" /></div>
        <img class="real-ipad-bezel" src="${ipadFrameUri}" />
      </div>
    </div>
  </body></html>`;
}

// 1. Render Apple Watch screenshots (410x502) first so Hero Slide 1 teases Watch cleanly!
console.log('==> Rendering Apple Watch screenshots (410x502)...');
for (const [fname, mode] of [
  ['01_watch_ring.png', 'ring'],
  ['02_watch_cups.png', 'cups'],
  ['03_watch_entry.png', 'entry'],
  ['04_watch_streaks.png', 'streaks']
]) {
  renderHtmlToPng(fname, watchScreenHtml(mode), 410, 502, path.join(OUT_DIR, 'watch_ultra', fname));
}
const watch1Uri = dataUri(path.join(OUT_DIR, 'watch_ultra', '01_watch_ring.png'));

// 2. Render iPhone 6.7"/6.9" (1290x2796) using REAL Apple iPhone 16 Pro Max + Apple Watch S11 frames!
console.log('==> Rendering iPhone 6.7"/6.9" screenshots with REAL device frames (1290x2796)...');
const iphoneSlides = [
  ['01_hero_today.png', iphoneRealFrameSlide({
    bg: 'linear-gradient(160deg, #0b3b75 0%, #147df0 55%, #38bdf8 100%)',
    kicker: `<img src="${iconDataUri}" style="width:42px;height:42px;border-radius:10px;"/> 100% Free • Open Source • Zero Ads`,
    title: 'Stay Hydrated,<br/>Effortlessly.',
    subtitle: 'Personalized daily goals, 1-tap logging & Apple Watch companion.',
    imgPath: path.join(RAW_IPHONE, 'today.png'),
    glow1: '#38bdf8', glow2: '#1d4ed8',
    phoneShiftX: -56,
    watchOverlayUri: watch1Uri,
    pills: [
      { icon: '❤️', text: 'Apple Health Sync', pos: 'top:540px; left:-58px;' }
    ]
  })],
  ['02_voice_smart_log.png', iphoneRealFrameSlide({
    bg: 'linear-gradient(160deg, #1e1b4b 0%, #4338ca 52%, #6366f1 100%)',
    kicker: '🎙️ On-Device Voice & Text Log',
    title: 'Just Say What<br/>You Drank.',
    subtitle: 'Log multiple drinks & times at once with natural language.',
    imgPath: path.join(RAW_IPHONE, 'voice.png'),
    glow1: '#818cf8', glow2: '#38bdf8',
    pills: [
      { icon: '✨', text: '100% On-Device', pos: 'bottom:310px; right:-65px;' }
    ]
  })],
  ['03_other_drinks.png', iphoneRealFrameSlide({
    bg: 'linear-gradient(160deg, #064e3b 0%, #059669 52%, #14b8a6 100%)',
    kicker: '☕ 21+ Drinks & Custom Recipes',
    title: 'Every Drink Counts<br/>Automatically.',
    subtitle: 'Real hydration-equivalency math for water, coffee, tea & more.',
    imgPath: path.join(RAW_IPHONE, 'other_drinks.png'),
    glow1: '#34d399', glow2: '#0ea5e9',
    pills: [
      { icon: '⚡', text: 'Electrolyte 110%', pos: 'top:950px; left:-65px;' },
      { icon: '☕', text: 'Coffee 90%', pos: 'top:950px; right:-65px;' }
    ]
  })],
  ['04_history_analytics.png', iphoneRealFrameSlide({
    bg: 'linear-gradient(160deg, #0c4a6e 0%, #0284c7 52%, #2563eb 100%)',
    kicker: '📊 Daily, Weekly, Monthly & Yearly',
    title: 'See Your Hydration<br/>Story Clearly.',
    subtitle: 'Stacked drink charts, streak tracking & goal breakdowns.',
    imgPath: path.join(RAW_IPHONE, 'history.png'),
    glow1: '#38bdf8', glow2: '#60a5fa',
    pills: [
      { icon: '📊', text: '88.2 oz Daily Avg', pos: 'top:520px; right:-65px;' }
    ]
  })],
  ['05_friend_sharing.png', iphoneRealFrameSlide({
    bg: 'linear-gradient(160deg, #0f172a 0%, #1d4ed8 50%, #0ea5e9 100%)',
    kicker: '💧 Private iCloud Friend Sharing',
    title: 'Stay Hydrated<br/>Together.',
    subtitle: 'Share progress privately & send friends friendly nudges & cheers.',
    imgPath: path.join(RAW_IPHONE, 'sharing.png'),
    glow1: '#38bdf8', glow2: '#818cf8',
    pills: [
      { icon: '🔒', text: 'End-to-End Encrypted', pos: 'top:225px; right:-55px;' }
    ]
  })],
  ['06_characters_afoss.png', iphoneRealFrameSlide({
    bg: 'linear-gradient(160deg, #4c1d95 0%, #7c3aed 48%, #ec4899 100%)',
    kicker: '🎨 Personal, Private & Forever Free',
    title: 'Make It Yours.<br/>Zero Paywalls.',
    subtitle: 'Original characters, custom themes, Apple Health & Drive sync.',
    imgPath: path.join(RAW_IPHONE, 'characters.png'),
    glow1: '#f472b6', glow2: '#818cf8',
    pills: [
      { icon: '🔓', text: 'No Subscriptions', pos: 'top:380px; left:-65px;' },
      { icon: '🛡️', text: 'Zero Tracking', pos: 'top:500px; right:-65px;' }
    ]
  })]
];

// Optional real Home Screen Widgets screenshot (never an HTML recreation — only included when a real screenshot exists!)
const realWidgetsShot = path.join(RAW_IPHONE, 'widgets_homescreen.png');
if (fs.existsSync(realWidgetsShot)) {
  iphoneSlides.splice(4, 0, ['04b_widgets_real.png', iphoneRealFrameSlide({
    bg: 'linear-gradient(160deg, #0a2540 0%, #0f4c81 52%, #0284c7 100%)',
    kicker: '✨ Home & Lock Screen Widgets',
    title: 'Hydration at a Glance.<br/>All 100% Free.',
    subtitle: 'Interactive quick-log widgets & Lock Screen complications.',
    imgPath: realWidgetsShot,
    glow1: '#38bdf8', glow2: '#818cf8'
  })]);
}

for (const [fname, html] of iphoneSlides) {
  renderHtmlToPng(fname, html, 1290, 2796, path.join(OUT_DIR, 'iphone_69', fname));
}

// 3. Render iPad Pro 13" (2048x2732) with REAL Apple iPad Pro 13-inch (M5) frame!
console.log('==> Rendering iPad Pro 13" screenshots with REAL device frame (2048x2732)...');
for (const [fname, html] of [
  ['01_ipad_today.png', ipadRealFrameSlide({
    bg: 'linear-gradient(160deg, #0b3b75 0%, #147df0 55%, #38bdf8 100%)',
    kicker: '💧 Designed for iPad',
    title: 'Beautiful Hydration Tracking on the Big Screen.',
    subtitle: 'Personalized daily goals, quick cups, smart reminders & Apple Health sync.',
    imgFile: 'today.png',
    glow1: '#38bdf8', glow2: '#2563eb'
  })],
  ['02_ipad_history.png', ipadRealFrameSlide({
    bg: 'linear-gradient(160deg, #0c4a6e 0%, #0284c7 52%, #2563eb 100%)',
    kicker: '📊 2-Column iPad Dashboard',
    title: 'Deep Hydration Analytics at a Glance.',
    subtitle: 'Stacked daily & weekly charts, drink breakdowns, and goal summaries side by side.',
    imgFile: 'history.png',
    glow1: '#38bdf8', glow2: '#818cf8'
  })],
  ['03_ipad_other_drinks.png', ipadRealFrameSlide({
    bg: 'linear-gradient(160deg, #064e3b 0%, #059669 52%, #14b8a6 100%)',
    kicker: '☕ 21+ Beverages & Custom Units',
    title: 'Log Any Drink with Automatic Hydration Math.',
    subtitle: 'Switch units on the fly and track water, coffee, tea, electrolytes, and smoothies.',
    imgFile: 'other_drinks.png',
    glow1: '#34d399', glow2: '#0ea5e9'
  })],
  ['04_ipad_settings.png', ipadRealFrameSlide({
    bg: 'linear-gradient(160deg, #1e1b4b 0%, #4338ca 52%, #7c3aed 100%)',
    kicker: '🛡️ Private, Open-Source & Cross-Platform',
    title: '100% Free Forever. Sync Everywhere.',
    subtitle: 'Apple Health, end-to-end encrypted iCloud Friends, and Google Drive sync built right in.',
    imgFile: 'settings.png',
    glow1: '#818cf8', glow2: '#ec4899'
  })]
]) {
  renderHtmlToPng(fname, html, 2048, 2732, path.join(OUT_DIR, 'ipad_13', fname));
}

// 4. IAP Review screenshot
const rawTipJar = path.join(RAW_IPHONE, 'tipjar.png');
const iapReviewOut = path.join(OUT_DIR, 'iap_review_tipjar.png');
fs.copyFileSync(rawTipJar, iapReviewOut);
execFileSync('sips', ['-z', '2796', '1290', iapReviewOut], { stdio: 'pipe' });
console.log(`  ✓ Prepared IAP review screenshot: ${path.relative(ROOT, iapReviewOut)} (1290x2796)`);

fs.rmSync(TMP_HTML, { recursive: true, force: true });
console.log('✅ All real-framed App Store screenshots rendered cleanly!');
