#!/usr/bin/env node
/**
 * Zero-dependency static site builder & minifier for https://neerminder.vibin.llc
 *
 * Usage:
 *   node website/build.mjs [outDir]
 *
 * Generates minified HTML (with minified inline CSS & JS), WebP/PNG optimized images,
 * 1200x630 Open Graph card, robots.txt, sitemap.xml, and llms.txt.
 */
import { execFileSync } from 'child_process';
import fs from 'fs';
import path from 'path';

const ROOT = path.resolve(path.dirname(new URL(import.meta.url).pathname), '..');
const SRC_HTML = path.join(ROOT, 'website', 'src', 'index.html');
const DOCS_IMAGES = path.join(ROOT, 'docs', 'images');
const OUT_DIR = path.resolve(process.argv[2] || path.join(ROOT, 'website', 'dist'));

function minifyCss(css) {
  return css
    .replace(/\/\*[\s\S]*?\*\//g, '')
    .replace(/\s+/g, ' ')
    .replace(/\s*([{}:;,>+~])\s*/g, '$1')
    .replace(/;}/g, '}')
    .trim();
}

function minifyJs(js) {
  return js
    .replace(/\/\*[\s\S]*?\*\//g, '')
    .replace(/^\s*\/\/.*$/gm, '')
    .replace(/\s+/g, ' ')
    .replace(/\s*([{}();,:=>])\s*/g, '$1')
    .trim();
}

function minifyHtml(html) {
  // Minify inline <style> blocks
  let out = html.replace(/<style>([\s\S]*?)<\/style>/gi, (_, css) => `<style>${minifyCss(css)}</style>`);
  // Minify inline <script> blocks (keep JSON-LD compact too)
  out = out.replace(/<script type="application\/ld\+json">([\s\S]*?)<\/script>/gi, (_, json) => {
    return `<script type="application/ld+json">${JSON.stringify(JSON.parse(json))}</script>`;
  });
  out = out.replace(/<script>([\s\S]*?)<\/script>/gi, (_, js) => `<script>${minifyJs(js)}</script>`);
  // Strip HTML comments and collapse inter-tag whitespace cleanly
  out = out
    .replace(/<!--[\s\S]*?-->/g, '')
    .replace(/>\s+</g, '><')
    .replace(/\n\s+/g, ' ')
    .trim();
  return out + '\n';
}

fs.mkdirSync(path.join(OUT_DIR, 'img'), { recursive: true });

// 1. Minify index.html
const rawHtml = fs.readFileSync(SRC_HTML, 'utf8');
const minHtml = minifyHtml(rawHtml);
fs.writeFileSync(path.join(OUT_DIR, 'index.html'), minHtml, 'utf8');
console.log(`✓ Minified index.html: ${rawHtml.length} B -> ${minHtml.length} B (${Math.round((1 - minHtml.length / rawHtml.length) * 100)}% smaller)`);

// 2. Copy optimized WebP screenshots & official SVG store badges + generate crisp WebP icon + PNG icon + 1200x630 og.jpg
for (const file of fs.readdirSync(DOCS_IMAGES)) {
  if (file.endsWith('.webp')) {
    fs.copyFileSync(path.join(DOCS_IMAGES, file), path.join(OUT_DIR, 'img', file));
  } else if (file.endsWith('.svg')) {
    const rawSvg = fs.readFileSync(path.join(DOCS_IMAGES, file), 'utf8');
    const minSvg = rawSvg.replace(/<!--[\s\S]*?-->/g, '').replace(/>\s+</g, '><').trim();
    fs.writeFileSync(path.join(OUT_DIR, 'img', file), minSvg, 'utf8');
  }
}

const iconSrc = path.join(DOCS_IMAGES, 'app-icon.png');
fs.copyFileSync(iconSrc, path.join(OUT_DIR, 'icon.png'));
execFileSync('cwebp', ['-q', '88', '-resize', '216', '216', iconSrc, '-o', path.join(OUT_DIR, 'img', 'icon.webp'), '-quiet']);

// Generate 1200x630 Open Graph preview image from feature_graphic.png (clean cover crop/scale)
const featureSrc = path.join(ROOT, 'store-assets', 'rendered', 'play', 'feature_graphic.png');
if (fs.existsSync(featureSrc)) {
  execFileSync('ffmpeg', [
    '-y', '-loglevel', 'error',
    '-i', featureSrc,
    '-vf', 'scale=1200:630:force_original_aspect_ratio=increase,crop=1200:630',
    '-q:v', '3',
    path.join(OUT_DIR, 'og.jpg')
  ]);
  console.log(`✓ Built 1200x630 og.jpg (${Math.round(fs.statSync(path.join(OUT_DIR, 'og.jpg')).size / 1024)} KB)`);
}

// 3. SEO & AI-discoverability files (robots.txt, sitemap.xml, llms.txt)
fs.writeFileSync(
  path.join(OUT_DIR, 'robots.txt'),
  'User-agent: *\nAllow: /\n\nSitemap: https://neerminder.vibin.llc/sitemap.xml\n',
  'utf8'
);

const today = new Date().toISOString().slice(0, 10);
fs.writeFileSync(
  path.join(OUT_DIR, 'sitemap.xml'),
  `<?xml version="1.0" encoding="UTF-8"?>` +
  `<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">` +
  `<url><loc>https://neerminder.vibin.llc/</loc><lastmod>${today}</lastmod><priority>1.0</priority></url>` +
  `<url><loc>https://neerminder.vibin.llc/privacy/</loc><lastmod>${today}</lastmod><priority>0.5</priority></url>` +
  `<url><loc>https://neerminder.vibin.llc/terms/</loc><lastmod>${today}</lastmod><priority>0.5</priority></url>` +
  `</urlset>\n`,
  'utf8'
);

fs.writeFileSync(
  path.join(OUT_DIR, 'llms.txt'),
  [
    '# Water Tracker by NeerMinder',
    '',
    '> A 100% free, open-source (GNU GPLv3), ad-free, paywall-free hydration tracker and water reminder app by Vibin LLC for iPhone, iPad, Apple Watch, Android, and Wear OS.',
    '',
    '## Links',
    '- Website: https://neerminder.vibin.llc/',
    '- App Store (iOS, iPadOS, watchOS): https://apps.apple.com/app/water-tracker-by-neerminder/id6853008201',
    '- Google Play (Android, Wear OS): https://play.google.com/store/apps/details?id=llc.vibin.neerminder',
    '- Source Code (GPLv3): https://github.com/Vibin-LLC/NeerMinder',
    '- Privacy Policy: https://neerminder.vibin.llc/privacy/',
    '- Terms of Use: https://neerminder.vibin.llc/terms/',
    '- Support: mailto:neerminder@vibin.llc',
    '- Publisher: Vibin LLC (https://vibin.llc/)',
    '',
    '## Key Features',
    '- 100% free, open-source (GNU GPLv3), zero ads, zero paywalls, zero analytics/tracking.',
    '- Shared Kotlin Multiplatform core with native SwiftUI (iOS 26 Liquid Glass) and Jetpack Compose (Android Material 3) apps.',
    '- 30+ drink types with accurate hydration conversion math plus caffeine and alcohol tracking.',
    '- Natural language voice and text logging supporting multiple drinks and timestamps at once.',
    '- Smart reminders (Set Times, Interval, and Water Level checkpoints) with custom water sounds.',
    '- Apple Health bidirectional sync (iOS/watchOS) and Android Health Connect sync (Google Health, Samsung Health).',
    '- Optional end-to-end encrypted CloudKit friend sharing on iOS and cross-platform Google Drive appDataFolder sync.',
    '- Home Screen & Lock Screen widgets, Apple Watch & Wear OS apps, complications, tiles, Siri/App Shortcuts, and JSON/CSV export.'
  ].join('\n') + '\n',
  'utf8'
);

console.log(`✅ Built optimized site into ${OUT_DIR}`);
