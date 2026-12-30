#!/usr/bin/env node
/**
 * Reusable Google Play Developer API v3 Listing, Screenshot & AAB Uploader for NeerMinder.
 * Uploads Phone + Wear OS `.aab` bundles under the single `llc.vibin.neerminder` listing,
 * updates SEO-optimized en-US metadata, and uploads App Icon, Feature Graphic, Phone,
 * 7"/10" Tablet, and Wear OS screenshots.
 *
 * Prerequisites:
 *   1. Invite `play-release-bot@neerminder-sync.iam.gserviceaccount.com` in Google Play Console
 *      (Users and permissions -> Invite new users -> Grant app/release/store permissions).
 *   2. Create app `llc.vibin.neerminder` in Play Console (and upload initial AAB once if brand new).
 *
 * Usage:
 *   node store-assets/upload_play.mjs [--track=internal|production] [--draft] [--metadata-only]
 */
import crypto from 'crypto';
import fs from 'fs';
import os from 'os';
import path from 'path';

const ROOT = path.resolve(path.dirname(new URL(import.meta.url).pathname), '..');
const PACKAGE_NAME = process.env.PLAY_PACKAGE_NAME || 'llc.vibin.neerminder';
const SA_KEY_PATH = process.env.PLAY_SA_KEY_PATH || path.join(os.homedir(), '.config/neerminder-play/play-service-account.json');
const RENDERED = path.join(ROOT, 'store-assets', 'rendered', 'play');
const PHONE_AAB = path.join(ROOT, 'androidApp', 'build', 'outputs', 'bundle', 'release', 'androidApp-release.aab');
const WEAR_AAB = path.join(ROOT, 'wearApp', 'build', 'outputs', 'bundle', 'release', 'wearApp-release.aab');

const args = new Set(process.argv.slice(2));
const trackArg = process.argv.find((a) => a.startsWith('--track='))?.split('=')[1] || 'internal';
const isDraft = args.has('--draft');
const metadataOnly = args.has('--metadata-only');

if (!fs.existsSync(SA_KEY_PATH)) {
  console.error(`Missing Google Play service account key at ${SA_KEY_PATH}`);
  process.exit(1);
}

const sa = JSON.parse(fs.readFileSync(SA_KEY_PATH, 'utf8'));

async function getAccessToken() {
  const b64u = (obj) => Buffer.from(JSON.stringify(obj)).toString('base64url');
  const now = Math.floor(Date.now() / 1000);
  const header = b64u({ alg: 'RS256', typ: 'JWT' });
  const claim = b64u({
    iss: sa.client_email,
    scope: 'https://www.googleapis.com/auth/androidpublisher',
    aud: sa.token_uri || 'https://oauth2.googleapis.com/token',
    iat: now,
    exp: now + 3500
  });
  const sig = crypto.sign('RSA-SHA256', Buffer.from(`${header}.${claim}`), sa.private_key).toString('base64url');
  const assertion = `${header}.${claim}.${sig}`;

  const res = await fetch(sa.token_uri || 'https://oauth2.googleapis.com/token', {
    method: 'POST',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body: new URLSearchParams({
      grant_type: 'urn:ietf:params:oauth:grant-type:jwt-bearer',
      assertion
    })
  });
  const data = await res.json();
  if (!res.ok || !data.access_token) {
    throw new Error(`OAuth token exchange failed: ${JSON.stringify(data)}`);
  }
  return data.access_token;
}

const BASE = `https://androidpublisher.googleapis.com/androidpublisher/v3/applications/${PACKAGE_NAME}`;
const UPLOAD_BASE = `https://androidpublisher.googleapis.com/upload/androidpublisher/v3/applications/${PACKAGE_NAME}`;

async function api(token, method, url, body = null, contentType = 'application/json') {
  const headers = { Authorization: `Bearer ${token}` };
  if (contentType && body !== null) headers['Content-Type'] = contentType;
  const res = await fetch(url, {
    method,
    headers,
    body: body === null ? undefined : (Buffer.isBuffer(body) ? body : JSON.stringify(body))
  });
  const text = await res.text();
  let json = null;
  try { json = text ? JSON.parse(text) : null; } catch {}
  if (!res.ok) {
    throw new Error(`${method} ${url} -> ${res.status}: ${text.slice(0, 700)}`);
  }
  return json;
}

const PLAY_LISTING_EN_US = {
  language: 'en-US',
  title: 'Water Tracker by NeerMinder', // 27 / 30 chars
  shortDescription: 'Free, open-source daily water reminder & hydration log for Android & Wear OS.', // 77 / 80 chars
  fullDescription: [
    'Stay effortlessly hydrated every day with Water Tracker by NeerMinder — the 100% free, open-source, ad-free water intake tracker & hydration reminder built for Android phones, tablets, and Wear OS smartwatches.',
    '',
    'No paywalls. No locked widgets. No ads. No tracking. Every single feature is unlocked forever.',
    '',
    'WHY CHOOSE NEERMINDER?',
    '• 100% Free & Open Source (GNU GPLv3): Zero ads, zero subscriptions, zero data selling.',
    '• Personalized Daily Hydration Goals: Automatically tailored to your body weight, biological profile, activity level, climate, and workouts — or set your own custom goal.',
    '• One-Tap & Hold-to-Slide Quick Logging: Tap + or press, hold, and slide to log your favorite cups in a single fluid gesture.',
    '• Natural Language Voice & Text Logging: Speak or type naturally (e.g. "12 oz iced coffee at 9am and 16 oz water right now") and log multiple drinks at once.',
    '• 30+ Beverage Types with Real Hydration Math: Track water, sparkling water, coffee, tea, matcha, milk, juice, smoothies, coconut water, electrolytes, protein shakes, and alcohol with accurate hydration conversion factors.',
    '• Smart Adaptive Reminders: Choose Set Times, Intervals, or Water Level checkpoints with varied friendly messages, custom water sound effects, and quick-log notification actions.',
    '• Deep Hydration History & Analytics: Explore Day, Week, Month, and Year charts, drink-type breakdowns, streaks, goal completion stats, and caffeine/alcohol totals — all free.',
    '• Android Home Screen Widgets & Quick Settings Tile: Monitor your daily progress and log your favorite cups straight from your Home screen or Quick Settings.',
    '• Built-In Health Connect Sync: Automatically syncs hydration, workouts, and weight privately with Google Health (Fitbit), Samsung Health, and Health Connect.',
    '• Wear OS Smartwatch App, Tile & 4 Watch Face Complications: Log drinks from your wrist with Ring, Drop, or Quick Cup layouts, swipe-to-adjust volume entry, 7-day history, streaks, and automatic phone sync.',
    '• Optional Cross-Platform Google Drive Sync: Seamlessly back up and sync your hydration history across Android, iPhone, and iPad using your private Google Drive app space.',
    '• Expressive Characters & Live Liquid Tilt Physics: Choose from original illustrated characters and vessels that tilt and pour dynamically as you drink.',
    '• Full Data Portability: Export or import your complete hydration history anytime in open JSON or CSV formats.',
    '',
    'Crafted by Vibin LLC as an AFOSS (Agentic Free & Open Source Software) project.',
    'Source code: https://github.com/Vibin-LLC/NeerMinder'
  ].join('\n')
};

const RELEASE_NOTES_EN_US = [
  {
    language: 'en-US',
    text: 'Welcome to NeerMinder 1.0 for Android & Wear OS! Free, open-source, ad-free hydration tracking with Health Connect sync, Wear OS app/Tile/Complications, Home Screen widgets, voice & text drink logging, 30+ beverages, smart reminders, and optional Google Drive cross-platform sync.'
  }
];

async function uploadImage(token, editId, imageType, filePath) {
  const buf = fs.readFileSync(filePath);
  await api(
    token,
    'POST',
    `${UPLOAD_BASE}/edits/${editId}/listings/en-US/${imageType}?uploadType=media`,
    buf,
    'image/png'
  );
  console.log(`  ✓ Uploaded ${imageType}: ${path.basename(filePath)}`);
}

async function replaceImageSet(token, editId, imageType, files) {
  if (!files.length) return;
  await api(token, 'DELETE', `${BASE}/edits/${editId}/listings/en-US/${imageType}`).catch(() => {});
  for (const f of files) {
    await uploadImage(token, editId, imageType, f);
  }
}

function listPngs(dir) {
  if (!fs.existsSync(dir)) return [];
  return fs.readdirSync(dir)
    .filter((f) => f.endsWith('.png'))
    .sort()
    .map((f) => path.join(dir, f));
}

async function main() {
  if (PLAY_LISTING_EN_US.title.length > 30) throw new Error('Title exceeds 30 chars');
  if (PLAY_LISTING_EN_US.shortDescription.length > 80) throw new Error('Short description exceeds 80 chars');
  if (PLAY_LISTING_EN_US.fullDescription.length > 4000) throw new Error('Full description exceeds 4000 chars');

  console.log(`Authenticating as ${sa.client_email}...`);
  const token = await getAccessToken();

  console.log(`Opening Google Play edit for ${PACKAGE_NAME}...`);
  const edit = await api(token, 'POST', `${BASE}/edits`, {});
  const editId = edit.id;
  console.log(`  ✓ Edit ID: ${editId}`);

  // 1. Update SEO Store Listing (en-US)
  console.log('1) Updating en-US Store Listing (Title, Short & Full Description)...');
  await api(token, 'PUT', `${BASE}/edits/${editId}/listings/en-US`, PLAY_LISTING_EN_US);

  // 2. Update App Details (Contact Email & Website)
  console.log('2) Updating App Contact Details...');
  await api(token, 'PATCH', `${BASE}/edits/${editId}/details`, {
    defaultLanguage: 'en-US',
    contactEmail: 'neerminder@vibin.llc',
    contactWebsite: 'https://neerminder.vibin.llc'
  });

  // 3. Upload Graphic Assets (Icon, Feature Graphic, Phone, 7" & 10" Tablet, Wear OS)
  console.log('3) Uploading Play Store Graphics & Screenshots...');
  const icon512 = path.join(RENDERED, 'icon_512.png');
  const feature = path.join(RENDERED, 'feature_graphic.png');
  if (fs.existsSync(icon512)) await replaceImageSet(token, editId, 'icon', [icon512]);
  if (fs.existsSync(feature)) await replaceImageSet(token, editId, 'featureGraphic', [feature]);
  await replaceImageSet(token, editId, 'phoneScreenshots', listPngs(path.join(RENDERED, 'phone')));
  await replaceImageSet(token, editId, 'sevenInchScreenshots', listPngs(path.join(RENDERED, 'tablet_7')));
  await replaceImageSet(token, editId, 'tenInchScreenshots', listPngs(path.join(RENDERED, 'tablet_10')));
  await replaceImageSet(token, editId, 'wearScreenshots', listPngs(path.join(RENDERED, 'wear')));

  // 4. Upload Phone & Wear OS AABs into the SAME app listing (idempotent if already uploaded)
  if (!metadataOnly) {
    if (!fs.existsSync(PHONE_AAB)) throw new Error(`Missing Phone AAB: ${PHONE_AAB}`);
    if (!fs.existsSync(WEAR_AAB)) throw new Error(`Missing Wear OS AAB: ${WEAR_AAB}`);

    const existingBundles = (await api(token, 'GET', `${BASE}/edits/${editId}/bundles`).catch(() => ({})))?.bundles || [];
    const existingCodes = new Set(existingBundles.map((b) => Number(b.versionCode)));
    console.log(`  Existing bundle versionCodes in Play: [${[...existingCodes].join(', ')}]`);

    let phoneVersionCode = 1;
    if (existingCodes.has(1)) {
      console.log('4) Phone Release AAB (versionCode=1) already uploaded — reusing.');
    } else {
      console.log('4) Uploading Phone Release AAB...');
      const phoneBundle = await api(
        token,
        'POST',
        `${UPLOAD_BASE}/edits/${editId}/bundles?uploadType=media`,
        fs.readFileSync(PHONE_AAB),
        'application/octet-stream'
      );
      phoneVersionCode = Number(phoneBundle.versionCode);
      console.log(`  ✓ Phone AAB uploaded: versionCode=${phoneVersionCode}`);
    }

    let wearVersionCode = 10001;
    if (existingCodes.has(10001)) {
      console.log('5) Wear OS Release AAB (versionCode=10001) already uploaded — reusing.');
    } else {
      console.log('5) Uploading Wear OS Release AAB...');
      const wearBundle = await api(
        token,
        'POST',
        `${UPLOAD_BASE}/edits/${editId}/bundles?uploadType=media`,
        fs.readFileSync(WEAR_AAB),
        'application/octet-stream'
      );
      wearVersionCode = Number(wearBundle.versionCode);
      console.log(`  ✓ Wear OS AAB uploaded: versionCode=${wearVersionCode}`);
    }

    const tracksResp = await api(token, 'GET', `${BASE}/edits/${editId}/tracks`);
    const availableTracks = new Set((tracksResp.tracks || []).map((t) => t.track));
    console.log(`  Available tracks: [${[...availableTracks].join(', ')}]`);

    const releaseStatus = isDraft ? 'draft' : 'completed';
    const wearTrack = `wear:${trackArg}`;

    if (availableTracks.has(wearTrack)) {
      console.log(`6) Assigning Phone bundle (${phoneVersionCode}) to track "${trackArg}" (${releaseStatus})...`);
      await api(token, 'PUT', `${BASE}/edits/${editId}/tracks/${trackArg}`, {
        track: trackArg,
        releases: [{
          name: '1.0.0',
          versionCodes: [String(phoneVersionCode)],
          status: releaseStatus,
          releaseNotes: RELEASE_NOTES_EN_US
        }]
      });

      console.log(`7) Assigning Wear OS bundle (${wearVersionCode}) to track "${wearTrack}" (${releaseStatus})...`);
      await api(token, 'PUT', `${BASE}/edits/${editId}/tracks/${wearTrack}`, {
        track: wearTrack,
        releases: [{
          name: '1.0.0-wear',
          versionCodes: [String(wearVersionCode)],
          status: releaseStatus,
          releaseNotes: RELEASE_NOTES_EN_US
        }]
      });
    } else {
      console.log(`6) Attempting combined Phone (${phoneVersionCode}) + Wear OS (${wearVersionCode}) release on "${trackArg}" (${releaseStatus})...`);
      try {
        await api(token, 'PUT', `${BASE}/edits/${editId}/tracks/${trackArg}`, {
          track: trackArg,
          releases: [{
            name: '1.0.0',
            versionCodes: [String(phoneVersionCode), String(wearVersionCode)],
            status: releaseStatus,
            releaseNotes: RELEASE_NOTES_EN_US
          }]
        });
        console.log(`  ✓ Assigned BOTH Phone (${phoneVersionCode}) and Wear OS (${wearVersionCode}) to "${trackArg}"!`);
      } catch (err) {
        console.log(`  ! Combined track rejected (${err.message.slice(0, 160)}). Assigning Phone bundle (${phoneVersionCode}) to "${trackArg}" — enable Wear OS form factor in Play Console to attach wear:${trackArg}.`);
        await api(token, 'PUT', `${BASE}/edits/${editId}/tracks/${trackArg}`, {
          track: trackArg,
          releases: [{
            name: '1.0.0',
            versionCodes: [String(phoneVersionCode)],
            status: releaseStatus,
            releaseNotes: RELEASE_NOTES_EN_US
          }]
        });
      }
    }
  }

  console.log('8) Committing Google Play Edit...');
  await api(token, 'POST', `${BASE}/edits/${editId}:commit`, {});
  console.log('✅ Google Play release & listing committed successfully!');
}

main().catch((err) => {
  console.error('❌ Play upload failed:', err.message);
  process.exit(1);
});
