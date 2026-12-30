#!/usr/bin/env node
/**
 * Reusable HTML/CSS -> Headless Chrome Google Play Store Marketing Asset Renderer for NeerMinder.
 *
 * Outputs exact Google Play Console dimensions under `store-assets/rendered/play/`:
 *   - `icon_512.png`         : 512 x 512   (App Icon)
 *   - `feature_graphic.png`  : 1024 x 500  (Feature Graphic Banner)
 *   - `phone/*.png`          : 1080 x 1920 (7 Android Flagship Phone Slides + Wear OS Watch Tease on Slide 1)
 *   - `tablet_7/*.png`       : 1200 x 1920 (4 7-inch Android Tablet Slides)
 *   - `tablet_10/*.png`      : 1600 x 2560 (4 10-inch Android Tablet Slides)
 *   - `wear/*.png`           : 454 x 454   (4 Round Wear OS Screens — pure UI, 1:1 ratio, no watch frame per Play policy)
 *
 * Usage:
 *   node store-assets/render_play.mjs
 */
import { execFileSync } from 'child_process';
import fs from 'fs';
import path from 'path';

const ROOT = path.resolve(path.dirname(new URL(import.meta.url).pathname), '..');
const RAW_ANDROID = path.join(ROOT, 'store-assets', 'raw', 'android');
const OUT_BASE = path.join(ROOT, 'store-assets', 'rendered', 'play');
const TMP_HTML = path.join(ROOT, 'store-assets', '.tmp_html_play');

const CHROME = '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome';
const APP_ICON_PATH = path.join(ROOT, 'androidApp', 'src', 'main', 'res', 'drawable-nodpi', 'neerminder_app_icon.png');

for (const sub of ['phone', 'tablet_7', 'tablet_10', 'wear']) {
  const dir = path.join(OUT_BASE, sub);
  fs.rmSync(dir, { recursive: true, force: true });
  fs.mkdirSync(dir, { recursive: true });
}
fs.mkdirSync(TMP_HTML, { recursive: true });

function dataUri(filePath) {
  const buf = fs.readFileSync(filePath);
  const ext = path.extname(filePath).toLowerCase();
  const mime = ext === '.jpg' || ext === '.jpeg' ? 'image/jpeg' : ext === '.svg' ? 'image/svg+xml' : 'image/png';
  return `data:${mime};base64,${buf.toString('base64')}`;
}

const iconDataUri = dataUri(APP_ICON_PATH);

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

// 1) 512x512 Google Play Hi-Res App Icon (clean full-bleed square; Play applies squircle mask)
function renderPlayIcon512() {
  const out = path.join(OUT_BASE, 'icon_512.png');
  fs.copyFileSync(APP_ICON_PATH, out);
  execFileSync('sips', ['-z', '512', '512', out], { stdio: 'pipe' });
  console.log(`  ✓ Rendered ${path.relative(ROOT, out)} (512x512)`);
}

// 2) Pure Round Wear OS 454x454 Screens (matching WearMainActivity.kt layouts — zero watch bezel per Google Play Wear policy!)
function wearScreenHtml(mode) {
  const base = `
    * { box-sizing: border-box; margin: 0; padding: 0; }
    html, body {
      width: 454px; height: 454px; overflow: hidden; background: #040914; color: #fff;
      font-family: "Roboto", -apple-system, BlinkMacSystemFont, "Segoe UI", sans-serif;
      -webkit-font-smoothing: antialiased;
    }
    .w {
      width: 454px; height: 454px; position: relative;
      display: flex; flex-direction: column; align-items: center; justify-content: center;
      background: radial-gradient(circle at 50% 25%, rgba(43, 140, 238, 0.34), #040914 74%);
      padding: 34px;
    }
    .dots {
      position: absolute; bottom: 14px; left: 50%; transform: translateX(-50%);
      display: flex; gap: 6px;
    }
    .dot { width: 7px; height: 7px; border-radius: 50%; background: rgba(255,255,255,0.3); }
    .dot.on { width: 9px; height: 9px; background: #fff; }
  `;

  if (mode === 'ring') {
    return `<!DOCTYPE html><html><head><meta charset="utf-8"><style>${base}</style></head><body>
      <div class="w">
        <div style="position:absolute;top:40px;left:56px;width:44px;height:44px;border-radius:50%;background:rgba(43,140,238,0.48);display:flex;align-items:center;justify-content:center;">
          <svg width="22" height="22" viewBox="0 0 24 24" fill="#fff"><path d="M12 2.69l5.66 5.66a8 8 0 1 1-11.31 0z"/></svg>
        </div>
        <div style="position:absolute;top:40px;right:56px;width:44px;height:44px;border-radius:50%;background:rgba(255,255,255,0.14);display:flex;align-items:center;justify-content:center;font-size:22px;">↻</div>
        <div style="width:274px;height:274px;border-radius:50%;background:conic-gradient(#2b8cee 0% 76%, rgba(255,255,255,0.14) 76% 100%);display:flex;align-items:center;justify-content:center;box-shadow:0 0 46px rgba(43,140,238,0.35);">
          <div style="width:222px;height:222px;border-radius:50%;background:#060d1c;display:flex;flex-direction:column;align-items:center;justify-content:center;">
            <div style="font-size:64px;font-weight:800;line-height:1;">76%</div>
            <div style="font-size:28px;font-weight:600;color:rgba(255,255,255,0.88);margin-top:6px;">68oz</div>
            <div style="font-size:20px;color:rgba(255,255,255,0.58);margin-top:2px;">-22oz</div>
          </div>
        </div>
        <div style="position:absolute;bottom:34px;padding:10px 26px;border-radius:99px;background:#2b8cee;font-size:22px;font-weight:800;box-shadow:0 8px 20px rgba(43,140,238,0.4);">+8oz</div>
        <div class="dots"><div class="dot on"></div><div class="dot"></div><div class="dot"></div><div class="dot"></div></div>
      </div>
    </body></html>`;
  }

  if (mode === 'cups') {
    return `<!DOCTYPE html><html><head><meta charset="utf-8"><style>${base}
      .grid { width:330px; display:grid; grid-template-columns:1fr 1fr; gap:12px; margin-top:12px; }
      .tile { height:88px; border-radius:20px; display:flex; flex-direction:column; align-items:center; justify-content:center; }
      .vol { font-size:24px; font-weight:800; }
      .lbl { font-size:15px; opacity:0.86; font-weight:600; }
    </style></head><body>
      <div class="w">
        <div style="font-size:24px;font-weight:800;margin-bottom:8px;">68oz • 76%</div>
        <div style="width:290px;height:10px;border-radius:99px;background:rgba(255,255,255,0.18);overflow:hidden;margin-bottom:6px;">
          <div style="width:76%;height:100%;background:linear-gradient(90deg,#38bdf8,#2b8cee);border-radius:99px;"></div>
        </div>
        <div class="grid">
          <div class="tile" style="background:linear-gradient(180deg,#4aa0f5,#2b8cee);"><div class="vol">💧 8oz</div><div class="lbl">Water</div></div>
          <div class="tile" style="background:linear-gradient(180deg,#22d3ee,#0891b2);"><div class="vol">🧴 16.9oz</div><div class="lbl">Bottle</div></div>
          <div class="tile" style="background:linear-gradient(180deg,#b45309,#92400e);"><div class="vol">☕ 12oz</div><div class="lbl">Coffee</div></div>
          <div class="tile" style="background:linear-gradient(180deg,#34d399,#059669);"><div class="vol">⚡ 16oz</div><div class="lbl">Electrolyte</div></div>
        </div>
        <div style="margin-top:12px;width:220px;padding:11px;border-radius:99px;background:#2b8cee;text-align:center;font-size:20px;font-weight:800;">Other Drink</div>
        <div class="dots"><div class="dot on"></div><div class="dot"></div><div class="dot"></div><div class="dot"></div></div>
      </div>
    </body></html>`;
  }

  if (mode === 'entry') {
    return `<!DOCTYPE html><html><head><meta charset="utf-8"><style>${base}</style></head><body>
      <div class="w" style="background:#070c17;padding:42px 34px 36px;justify-content:space-between;">
        <div style="display:flex;gap:8px;margin-top:6px;">
          <div style="padding:8px 18px;border-radius:99px;background:#2b8cee;font-size:18px;font-weight:800;">Water</div>
          <div style="padding:8px 16px;border-radius:99px;background:rgba(255,255,255,0.12);font-size:18px;font-weight:600;">Coffee</div>
          <div style="padding:8px 16px;border-radius:99px;background:rgba(255,255,255,0.12);font-size:18px;font-weight:600;">Tea</div>
        </div>
        <div style="width:100%;display:flex;align-items:center;justify-content:space-between;padding:0 12px;">
          <div style="width:68px;height:68px;border-radius:50%;background:rgba(255,255,255,0.15);display:flex;align-items:center;justify-content:center;font-size:40px;font-weight:700;">−</div>
          <div style="text-align:center;">
            <div style="font-size:62px;font-weight:800;color:#38bdf8;line-height:1;">12oz</div>
            <div style="font-size:17px;color:rgba(255,255,255,0.58);margin-top:6px;">Swipe or tap ±</div>
          </div>
          <div style="width:68px;height:68px;border-radius:50%;background:rgba(255,255,255,0.15);display:flex;align-items:center;justify-content:center;font-size:40px;font-weight:700;">+</div>
        </div>
        <div style="display:flex;gap:12px;width:300px;margin-bottom:6px;">
          <div style="flex:1;height:56px;border-radius:99px;background:rgba(255,255,255,0.14);display:flex;align-items:center;justify-content:center;font-size:24px;font-weight:700;">✕</div>
          <div style="flex:2;height:56px;border-radius:99px;background:#2b8cee;display:flex;align-items:center;justify-content:center;font-size:22px;font-weight:800;">Log Drink</div>
        </div>
      </div>
    </body></html>`;
  }

  // 7-day history chart
  return `<!DOCTYPE html><html><head><meta charset="utf-8"><style>${base}</style></head><body>
    <div class="w" style="padding:46px 44px 40px;justify-content:space-between;">
      <div style="text-align:center;">
        <div style="font-size:24px;font-weight:800;">7-Day History</div>
        <div style="font-size:19px;font-weight:700;color:#38bdf8;margin-top:4px;">Avg 86oz/day • 🔥 12d</div>
      </div>
      <div style="position:relative;width:320px;height:190px;display:flex;align-items:flex-end;justify-content:space-between;padding:0 6px;">
        <div style="position:absolute;left:0;right:0;top:38px;border-top:3px dashed rgba(56,189,248,0.65);"></div>
        ${[
          { d: 'S', h: 152, ok: true },
          { d: 'M', h: 168, ok: true },
          { d: 'T', h: 132, ok: false },
          { d: 'W', h: 174, ok: true },
          { d: 'T', h: 158, ok: true },
          { d: 'F', h: 162, ok: true },
          { d: 'S', h: 140, ok: false }
        ].map((b) => `
          <div style="display:flex;flex-direction:column;align-items:center;gap:8px;">
            <div style="width:28px;height:${b.h}px;border-radius:10px;background:${b.ok ? '#10b981' : '#2b8cee'};"></div>
            <div style="font-size:16px;font-weight:700;color:rgba(255,255,255,0.72);">${b.d}</div>
          </div>
        `).join('')}
      </div>
      <div class="dots"><div class="dot"></div><div class="dot on"></div><div class="dot"></div><div class="dot"></div></div>
    </div>
  </body></html>`;
}

// Sleek realistic Android Flagship CSS Device Frame (punch-hole camera, titanium bezel, ultra-clean edges)
const ANDROID_FRAME_CSS = `
* { box-sizing: border-box; margin: 0; padding: 0; }
html, body {
  width: 100%; height: 100%; overflow: hidden;
  font-family: -apple-system, BlinkMacSystemFont, "SF Pro Display", "Roboto", "Segoe UI", sans-serif;
  -webkit-font-smoothing: antialiased;
}
.canvas {
  position: relative; width: 100%; height: 100%;
  display: flex; flex-direction: column; align-items: center;
  overflow: hidden;
}
.glow {
  position: absolute; border-radius: 50%; filter: blur(95px); opacity: 0.52; pointer-events: none;
}
.kicker {
  display: inline-flex; align-items: center; gap: 10px;
  padding: 12px 26px; border-radius: 999px;
  background: rgba(255,255,255,0.20);
  border: 1.5px solid rgba(255,255,255,0.36);
  backdrop-filter: blur(16px);
  font-size: 26px; font-weight: 700; letter-spacing: 0.02em;
  margin-bottom: 18px;
}
.title {
  font-size: 74px; font-weight: 800; line-height: 1.05; letter-spacing: -0.03em;
  text-align: center; max-width: 960px;
}
.subtitle {
  margin-top: 16px; font-size: 32px; font-weight: 500; line-height: 1.32;
  text-align: center; max-width: 900px; opacity: 0.92;
}
.android-phone {
  position: relative;
  width: 650px;
  height: 1380px;
  padding: 18px;
  border-radius: 68px;
  background: linear-gradient(145deg, #2d3748 0%, #0f172a 45%, #1e293b 100%);
  box-shadow:
    0 44px 78px rgba(6, 16, 36, 0.52),
    inset 0 0 0 3px rgba(255,255,255,0.22),
    inset 0 0 0 8px #070b14;
}
.android-screen {
  position: relative;
  width: 100%; height: 100%;
  border-radius: 52px;
  overflow: hidden;
  background: #ffffff;
}
.android-screen img {
  width: 100%; height: 100%; object-fit: cover; object-position: top center; display: block;
}
.punch-hole {
  position: absolute;
  top: 20px; left: 50%; transform: translateX(-50%);
  width: 24px; height: 24px; border-radius: 50%;
  background: #0b0f19;
  box-shadow: inset 0 0 4px rgba(255,255,255,0.18);
  z-index: 6;
}
.wear-round-tease {
  position: absolute;
  width: 318px; height: 318px;
  border-radius: 50%;
  padding: 18px;
  background: linear-gradient(145deg, #334155 0%, #0f172a 55%, #1e293b 100%);
  box-shadow:
    0 28px 54px rgba(4, 12, 28, 0.62),
    inset 0 0 0 3px rgba(255,255,255,0.24),
    inset 0 0 0 9px #050810;
  z-index: 12;
}
.wear-round-tease img {
  width: 100%; height: 100%; border-radius: 50%; display: block; object-fit: cover;
}
.badge-pill {
  display: inline-flex; align-items: center; gap: 10px;
  padding: 14px 22px; border-radius: 999px;
  background: rgba(255,255,255,0.96);
  color: #0f172a;
  font-size: 24px; font-weight: 700;
  box-shadow: 0 18px 36px rgba(15, 23, 42, 0.24);
}
`;

function phoneSlideHtml({ bg, fg = '#ffffff', kicker, title, subtitle, imgPath, pills = [], glow1, glow2, phoneShiftX = 0, wearOverlayUri = null }) {
  const imgUri = dataUri(imgPath);
  const pillHtml = pills.map((p) =>
    `<div class="badge-pill" style="position:absolute; ${p.pos}; z-index:10;">
      <span style="font-size:26px;">${p.icon}</span><span>${p.text}</span>
    </div>`
  ).join('');

  const wearHtml = wearOverlayUri ? `
    <div class="wear-round-tease" style="right:-125px; bottom:330px;">
      <img src="${wearOverlayUri}" />
    </div>
  ` : '';

  return `<!DOCTYPE html><html><head><meta charset="utf-8"><style>${ANDROID_FRAME_CSS}</style></head>
  <body>
    <div class="canvas" style="background:${bg}; color:${fg}; padding-top:86px;">
      <div class="glow" style="width:760px;height:760px;top:-200px;left:-180px;background:${glow1};"></div>
      <div class="glow" style="width:720px;height:720px;bottom:-160px;right:-160px;background:${glow2};"></div>
      <div style="position:relative;z-index:2;display:flex;flex-direction:column;align-items:center;">
        <div class="kicker">${kicker}</div>
        <div class="title">${title}</div>
        <div class="subtitle">${subtitle}</div>
      </div>
      <div style="position:relative;z-index:3;margin-top:52px;transform:translateX(${phoneShiftX}px);">
        <div class="android-phone">
          <div class="android-screen">
            <div class="punch-hole"></div>
            <img src="${imgUri}" />
          </div>
        </div>
        ${wearHtml}
        ${pillHtml}
      </div>
    </div>
  </body></html>`;
}

// 1024x500 Google Play Feature Graphic
function featureGraphicHtml(todayPath, wearRingUri) {
  const todayUri = dataUri(todayPath);
  return `<!DOCTYPE html><html><head><meta charset="utf-8"><style>
    * { box-sizing: border-box; margin: 0; padding: 0; }
    html, body {
      width: 1024px; height: 500px; overflow: hidden;
      font-family: -apple-system, BlinkMacSystemFont, "SF Pro Display", "Roboto", sans-serif;
      -webkit-font-smoothing: antialiased;
    }
    .fg {
      width: 1024px; height: 500px; position: relative; overflow: hidden;
      background: linear-gradient(135deg, #0b4fa3 0%, #147df0 52%, #06b6d4 100%);
      color: #fff; display: flex; align-items: center; padding: 0 56px;
    }
    .glow { position: absolute; border-radius: 50%; filter: blur(70px); opacity: 0.55; }
    .mini-phone {
      width: 248px; height: 510px; padding: 10px; border-radius: 34px;
      background: linear-gradient(145deg, #334155, #0f172a);
      box-shadow: 0 28px 54px rgba(4, 14, 34, 0.5), inset 0 0 0 2px rgba(255,255,255,0.22);
      transform: translateY(42px) rotate(-4deg);
    }
    .mini-phone img { width: 100%; height: 100%; border-radius: 26px; object-fit: cover; object-position: top; display: block; }
    .mini-watch {
      position: absolute; right: 32px; bottom: 24px;
      width: 164px; height: 164px; border-radius: 50%; padding: 9px;
      background: linear-gradient(145deg, #334155, #0f172a);
      box-shadow: 0 20px 40px rgba(4, 12, 28, 0.58), inset 0 0 0 2px rgba(255,255,255,0.24);
    }
    .mini-watch img { width: 100%; height: 100%; border-radius: 50%; display: block; }
  </style></head><body>
    <div class="fg">
      <div class="glow" style="width:460px;height:460px;top:-160px;left:-120px;background:#38bdf8;"></div>
      <div class="glow" style="width:420px;height:420px;bottom:-140px;right:120px;background:#0ea5e9;"></div>
      <div style="position:relative;z-index:3;max-width:540px;">
        <div style="display:flex;align-items:center;gap:16px;margin-bottom:20px;">
          <img src="${iconDataUri}" style="width:68px;height:68px;border-radius:18px;box-shadow:0 12px 24px rgba(0,0,0,0.25);" />
          <div style="padding:8px 18px;border-radius:99px;background:rgba(255,255,255,0.20);border:1px solid rgba(255,255,255,0.35);font-size:16px;font-weight:700;">100% Free &amp; Open Source • Zero Ads</div>
        </div>
        <div style="font-size:50px;font-weight:800;line-height:1.05;letter-spacing:-0.03em;">Water Tracker by NeerMinder</div>
        <div style="font-size:21px;font-weight:500;opacity:0.92;margin-top:14px;line-height:1.35;">Daily hydration goals, 30+ drinks, smart reminders, Health Connect &amp; Wear OS — unlocked forever.</div>
        <div style="display:flex;gap:10px;margin-top:22px;flex-wrap:wrap;">
          <span style="padding:7px 14px;border-radius:99px;background:rgba(255,255,255,0.94);color:#0f172a;font-size:14px;font-weight:700;">⌚ Wear OS &amp; Tile</span>
          <span style="padding:7px 14px;border-radius:99px;background:rgba(255,255,255,0.94);color:#0f172a;font-size:14px;font-weight:700;">❤️ Health Connect</span>
          <span style="padding:7px 14px;border-radius:99px;background:rgba(255,255,255,0.94);color:#0f172a;font-size:14px;font-weight:700;">🎙️ Voice Log</span>
        </div>
      </div>
      <div style="position:relative;z-index:3;margin-left:auto;margin-right:116px;">
        <div class="mini-phone"><img src="${todayUri}" /></div>
      </div>
      <div class="mini-watch"><img src="${wearRingUri}" /></div>
    </div>
  </body></html>`;
}

// Tablet Slide (scales cleanly for both 7-inch 1200x1920 and 10-inch 1600x2560)
function tabletSlideHtml({ width, height, bg, kicker, title, subtitle, imgPath, glow1, glow2 }) {
  const imgUri = dataUri(imgPath);
  const scale = width / 1200;
  return `<!DOCTYPE html><html><head><meta charset="utf-8"><style>
    ${ANDROID_FRAME_CSS}
    .kicker { font-size: ${Math.round(28 * scale)}px; padding: ${Math.round(13 * scale)}px ${Math.round(28 * scale)}px; margin-bottom: ${Math.round(20 * scale)}px; }
    .title { font-size: ${Math.round(78 * scale)}px; max-width: ${Math.round(1040 * scale)}px; }
    .subtitle { font-size: ${Math.round(32 * scale)}px; max-width: ${Math.round(960 * scale)}px; margin-top: ${Math.round(16 * scale)}px; }
    .tablet-frame {
      position: relative; z-index: 3; margin-top: ${Math.round(54 * scale)}px;
      width: ${Math.round(880 * scale)}px; height: ${Math.round(1360 * scale)}px;
      padding: ${Math.round(20 * scale)}px; border-radius: ${Math.round(44 * scale)}px;
      background: linear-gradient(145deg, #2d3748, #0f172a);
      box-shadow: 0 ${Math.round(40 * scale)}px ${Math.round(74 * scale)}px rgba(6, 16, 36, 0.48), inset 0 0 0 3px rgba(255,255,255,0.22);
    }
    .tablet-screen {
      width: 100%; height: 100%; border-radius: ${Math.round(28 * scale)}px; overflow: hidden; background: #fff;
    }
    .tablet-screen img { width: 100%; height: 100%; object-fit: cover; object-position: top; display: block; }
  </style></head><body>
    <div class="canvas" style="background:${bg}; color:#fff; padding-top:${Math.round(86 * scale)}px;">
      <div class="glow" style="width:${Math.round(820 * scale)}px;height:${Math.round(820 * scale)}px;top:-180px;left:-160px;background:${glow1};"></div>
      <div class="glow" style="width:${Math.round(780 * scale)}px;height:${Math.round(780 * scale)}px;bottom:-160px;right:-160px;background:${glow2};"></div>
      <div style="position:relative;z-index:2;display:flex;flex-direction:column;align-items:center;">
        <div class="kicker">${kicker}</div>
        <div class="title">${title}</div>
        <div class="subtitle">${subtitle}</div>
      </div>
      <div class="tablet-frame">
        <div class="tablet-screen"><img src="${imgUri}" /></div>
      </div>
    </div>
  </body></html>`;
}

function rawOrFallback(name) {
  const androidPath = path.join(RAW_ANDROID, name);
  if (fs.existsSync(androidPath)) return androidPath;
  throw new Error(`Missing raw Android screenshot: ${androidPath}`);
}

console.log('Rendering Google Play Hi-Res App Icon (512x512)...');
renderPlayIcon512();

console.log('Rendering Wear OS 454x454 round screenshots...');
const wearModes = [
  ['01_wear_ring.png', 'ring'],
  ['02_wear_cups.png', 'cups'],
  ['03_wear_entry.png', 'entry'],
  ['04_wear_history.png', 'history']
];
for (const [file, mode] of wearModes) {
  renderHtmlToPng(`wear_${mode}`, wearScreenHtml(mode), 454, 454, path.join(OUT_BASE, 'wear', file));
}
const wearRingUri = dataUri(path.join(OUT_BASE, 'wear', '01_wear_ring.png'));

console.log('Rendering Google Play Feature Graphic (1024x500)...');
renderHtmlToPng(
  'feature_graphic',
  featureGraphicHtml(rawOrFallback('today.png'), wearRingUri),
  1024,
  500,
  path.join(OUT_BASE, 'feature_graphic.png')
);

console.log('Rendering Android Phone 1080x1920 screenshots...');
const phoneSlides = [
  {
    file: '01_hero_hydration_wear.png',
    bg: 'linear-gradient(155deg, #0b4fa3 0%, #147df0 50%, #38bdf8 100%)',
    glow1: '#7dd3fc', glow2: '#1d4ed8',
    kicker: `<img src="${iconDataUri}" style="width:32px;height:32px;border-radius:8px;"> 100% Free &amp; Open Source • Android &amp; Wear OS`,
    title: 'Hydration Made<br/>Effortless.',
    subtitle: 'Track every sip on Android &amp; Wear OS — zero ads, zero paywalls.',
    imgPath: rawOrFallback('today.png'),
    phoneShiftX: -72,
    wearOverlayUri: wearRingUri,
    pills: [
      { icon: '❤️', text: 'Health Connect', pos: 'left:-32px; top:250px;' },
      { icon: '⌚', text: 'Wear OS Included', pos: 'right:-92px; top:480px;' }
    ]
  },
  {
    file: '02_voice_natural_log.png',
    bg: 'linear-gradient(160deg, #312e81 0%, #4f46e5 52%, #06b6d4 100%)',
    glow1: '#818cf8', glow2: '#22d3ee',
    kicker: '🎙️ Natural Language Voice &amp; Text',
    title: 'Just Say What<br/>You Drank.',
    subtitle: 'Log multiple drinks &amp; timestamps in one tap — completely free.',
    imgPath: rawOrFallback('voice.png'),
    pills: [
      { icon: '✨', text: 'Multi-Drink Parser', pos: 'right:-36px; bottom:330px;' }
    ]
  },
  {
    file: '03_drinks_conversion.png',
    bg: 'linear-gradient(160deg, #065f46 0%, #0d9488 50%, #0ea5e9 100%)',
    glow1: '#34d399', glow2: '#38bdf8',
    kicker: '☕ 30+ Drinks • Smart Math',
    title: 'Every Drink Counts<br/>Accurately.',
    subtitle: 'Coffee, tea, electrolytes, smoothies &amp; alcohol with real hydration factors.',
    imgPath: rawOrFallback('other_drinks.png'),
    pills: [
      { icon: '⚡', text: 'Electrolytes 115%', pos: 'left:-38px; top:290px;' },
      { icon: '☕', text: 'Coffee 85%', pos: 'right:-34px; top:510px;' }
    ]
  },
  {
    file: '04_history_analytics.png',
    bg: 'linear-gradient(160deg, #0f172a 0%, #1e3a8a 52%, #0284c7 100%)',
    glow1: '#38bdf8', glow2: '#6366f1',
    kicker: '📊 Deep Hydration Analytics',
    title: 'See Your Streaks<br/>&amp; Trends.',
    subtitle: 'Day, Week, Month &amp; Year charts, averages &amp; drink breakdowns.',
    imgPath: rawOrFallback('history.png'),
    pills: [
      { icon: '🔥', text: 'Streaks &amp; Goals', pos: 'right:-32px; top:280px;' }
    ]
  },
  {
    file: '05_smart_reminders.png',
    bg: 'linear-gradient(160deg, #1d4ed8 0%, #2563eb 50%, #06b6d4 100%)',
    glow1: '#60a5fa', glow2: '#67e8f9',
    kicker: '🔔 Smart Adaptive Reminders',
    title: 'Gentle Nudges,<br/>Right On Time.',
    subtitle: 'Set Times, Intervals, or Water Level checkpoints with quick-log alerts.',
    imgPath: rawOrFallback('reminders.png'),
    pills: [
      { icon: '💧', text: 'Water Level Mode', pos: 'right:-34px; bottom:290px;' }
    ]
  },
  {
    file: '06_characters_customize.png',
    bg: 'linear-gradient(160deg, #701a75 0%, #be185d 52%, #f97316 100%)',
    glow1: '#f472b6', glow2: '#fb923c',
    kicker: '🎨 Personalize Everything',
    title: 'Your Style,<br/>Your Character.',
    subtitle: 'Original characters, vibrant accent palettes &amp; Wear OS customization.',
    imgPath: rawOrFallback('characters.png'),
    pills: [
      { icon: '☁️', text: 'Google Drive Sync', pos: 'right:-36px; top:310px;' }
    ]
  }
];

for (const s of phoneSlides) {
  renderHtmlToPng(
    `phone_${s.file}`,
    phoneSlideHtml(s),
    1080,
    1920,
    path.join(OUT_BASE, 'phone', s.file)
  );
}

console.log('Rendering 7-inch (1200x1920) & 10-inch (1600x2560) Android Tablet screenshots...');
const tabletSlides = [
  {
    file: '01_tablet_today.png',
    bg: 'linear-gradient(155deg, #0b4fa3 0%, #147df0 50%, #38bdf8 100%)',
    glow1: '#7dd3fc', glow2: '#1d4ed8',
    kicker: '💧 100% Free &amp; Open Source',
    title: 'Hydration Made Effortless.',
    subtitle: 'Beautiful live liquid fill, quick cups &amp; Health Connect sync.',
    imgPath: rawOrFallback('today.png')
  },
  {
    file: '02_tablet_history.png',
    bg: 'linear-gradient(160deg, #0f172a 0%, #1e3a8a 52%, #0284c7 100%)',
    glow1: '#38bdf8', glow2: '#6366f1',
    kicker: '📊 Deep Hydration Analytics',
    title: 'Track Every Streak &amp; Trend.',
    subtitle: 'Day, Week, Month &amp; Year history unlocked forever.',
    imgPath: rawOrFallback('history.png')
  },
  {
    file: '03_tablet_drinks.png',
    bg: 'linear-gradient(160deg, #065f46 0%, #0d9488 50%, #0ea5e9 100%)',
    glow1: '#34d399', glow2: '#38bdf8',
    kicker: '☕ 30+ Drinks • Smart Math',
    title: 'Every Beverage Counts.',
    subtitle: 'Accurate hydration factors for coffee, tea, electrolytes &amp; more.',
    imgPath: rawOrFallback('other_drinks.png')
  },
  {
    file: '04_tablet_reminders.png',
    bg: 'linear-gradient(160deg, #1d4ed8 0%, #2563eb 50%, #06b6d4 100%)',
    glow1: '#60a5fa', glow2: '#67e8f9',
    kicker: '🔔 Smart Adaptive Reminders',
    title: 'Stay Effortlessly On Track.',
    subtitle: 'Adaptive checkpoints, custom water sounds &amp; Google Drive sync.',
    imgPath: rawOrFallback('reminders.png')
  }
];

for (const s of tabletSlides) {
  renderHtmlToPng(`t7_${s.file}`, tabletSlideHtml({ ...s, width: 1200, height: 1920 }), 1200, 1920, path.join(OUT_BASE, 'tablet_7', s.file));
  renderHtmlToPng(`t10_${s.file}`, tabletSlideHtml({ ...s, width: 1600, height: 2560 }), 1600, 2560, path.join(OUT_BASE, 'tablet_10', s.file));
}

fs.rmSync(TMP_HTML, { recursive: true, force: true });
console.log('✅ All Google Play Store assets rendered under store-assets/rendered/play/');
