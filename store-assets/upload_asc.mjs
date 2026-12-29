#!/usr/bin/env node
/**
 * Reusable App Store Connect 1.0 Listing & Asset Uploader for NeerMinder.
 * Uploads SEO-optimized metadata, screenshots (iPhone 6.9", iPad 13", Apple Watch),
 * IAP review screenshots (all 5 consumables + monthly subscription), and attaches the latest build.
 *
 * Usage:
 *   ASC_KEY_ID=YOUR_KEY_ID ASC_ISSUER_ID=YOUR_ISSUER_ID node store-assets/upload_asc.mjs
 */
import fs from 'fs';
import crypto from 'crypto';
import os from 'os';
import path from 'path';

const APP_ID = process.env.ASC_APP_ID || '6853008201';
const KEY_ID = process.env.ASC_KEY_ID;
const ISSUER_ID = process.env.ASC_ISSUER_ID;
if (!KEY_ID || !ISSUER_ID) {
  console.error('Set ASC_KEY_ID and ASC_ISSUER_ID environment variables before running upload_asc.mjs.');
  process.exit(1);
}
const KEY_PATH = process.env.ASC_KEY_PATH || path.join(os.homedir(), `.appstoreconnect/private_keys/AuthKey_${KEY_ID}.p8`);

const VERSION_ID = '06849279-3d0a-45cc-94f4-106df762ccc4';
const VERSION_LOC_ID = '70ff5c96-c6aa-4c45-8fcc-c4725c9de6c1';
const APP_INFO_ID = '533d63bf-8bd3-4092-a0af-d4cccf05a85b';
const APP_INFO_LOC_ID = 'a1082c65-1bd5-472f-8600-16243bbc6d41';

const CONSUMABLE_IAPS = [
  '6853349002', // small
  '6853349150', // medium
  '6853348767', // large
  '6853349090', // generous
  '6853348951'  // enormous
];
const SUBSCRIPTION_ID = '6853349179';

const privateKey = fs.readFileSync(KEY_PATH, 'utf8');
function makeToken() {
  const b64u = (obj) => Buffer.from(JSON.stringify(obj)).toString('base64url');
  const now = Math.floor(Date.now() / 1000);
  const h = b64u({ alg: 'ES256', kid: KEY_ID, typ: 'JWT' });
  const p = b64u({ iss: ISSUER_ID, iat: now, exp: now + 1100, aud: 'appstoreconnect-v1' });
  const sig = crypto.sign('sha256', Buffer.from(`${h}.${p}`), { key: privateKey, dsaEncoding: 'ieee-p1363' }).toString('base64url');
  return `${h}.${p}.${sig}`;
}

async function api(method, endpoint, body = null) {
  const url = endpoint.startsWith('http') ? endpoint : `https://api.appstoreconnect.apple.com${endpoint}`;
  const res = await fetch(url, {
    method,
    headers: {
      Authorization: `Bearer ${makeToken()}`,
      'Content-Type': 'application/json'
    },
    body: body ? JSON.stringify(body) : undefined
  });
  const text = await res.text();
  let json = null;
  try { json = text ? JSON.parse(text) : null; } catch {}
  if (!res.ok) {
    throw new Error(`${method} ${endpoint} -> ${res.status}: ${text.slice(0, 500)}`);
  }
  return json;
}

async function uploadChunks(uploadOps, buffer) {
  for (const op of uploadOps) {
    const slice = buffer.subarray(op.offset, op.offset + op.length);
    const headers = {};
    for (const h of op.requestHeaders || []) headers[h.name] = h.value;
    const res = await fetch(op.url, { method: op.method, headers, body: slice });
    if (!res.ok) throw new Error(`Chunk upload failed: ${res.status}`);
  }
}

async function updateMetadata() {
  console.log('1) Updating App Info (Categories & Subtitle & Privacy Policy)...');
  await api('PATCH', `/v1/appInfos/${APP_INFO_ID}`, {
    data: {
      type: 'appInfos',
      id: APP_INFO_ID,
      relationships: {
        primaryCategory: { data: { type: 'appCategories', id: 'HEALTH_AND_FITNESS' } },
        secondaryCategory: { data: { type: 'appCategories', id: 'LIFESTYLE' } }
      }
    }
  });

  await api('PATCH', `/v1/appInfoLocalizations/${APP_INFO_LOC_ID}`, {
    data: {
      type: 'appInfoLocalizations',
      id: APP_INFO_LOC_ID,
      attributes: {
        name: 'Water Tracker by NeerMinder',
        subtitle: 'Free Daily Hydration Reminder', // 29 chars, zero overlap with Name!
        privacyPolicyUrl: 'https://neerminder.vibin.llc/privacy'
      }
    }
  });

  console.log('2) Updating Version 1.0 Copyright & SEO Localization...');
  await api('PATCH', `/v1/appStoreVersions/${VERSION_ID}`, {
    data: {
      type: 'appStoreVersions',
      id: VERSION_ID,
      attributes: {
        copyright: '© 2026 Vibin LLC'
      }
    }
  });

  // High-intent ASO keywords (<= 100 chars, zero overlap with Name "Water Tracker by NeerMinder" or Subtitle "Free Daily Hydration Reminder")
  const keywords = 'drink,log,intake,health,watch,widget,caffeine,streak,oz,ml,glass,cup,bottle,smart,voice,goal,open,ad';
  if (keywords.length > 100) throw new Error(`Keywords too long: ${keywords.length}`);

  const description = [
    'Stay effortlessly hydrated every day with NeerMinder — the 100% free, open-source, ad-free water & hydration tracker built for iPhone, iPad, and Apple Watch.',
    '',
    'No paywalls. No locked widgets. No tracking. Every single feature is unlocked forever.',
    '',
    'TRACK EVERY DRINK WITH REAL HYDRATION MATH',
    '• Log water, coffee, tea, milk, juice, electrolytes, coconut water, smoothies, sparkling water, and alcohol — or create your own custom drinks.',
    '• Automatic water-equivalency factors accurately convert every beverage toward your daily hydration goal.',
    '• Personalized daily goals calculated from your weight, activity level, workouts, climate, and life stage (including pregnancy & breastfeeding adjustments).',
    '• Built-in overhydration safety alerts help keep your hourly intake healthy.',
    '',
    'LOG IN ONE SECOND — TAP, HOLD, OR SPEAK',
    '• Press, hold, and slide from the + button to log your favorite quick cups in one fluid gesture.',
    '• Speak or type natural phrases like "16 oz iced coffee at 9am and 20 oz water now" to log multiple drinks and timestamps at once — completely on-device.',
    '• Full Siri & Apple Shortcuts support plus Home Screen quick actions.',
    '',
    'WIDGETS, LOCK SCREEN & APPLE WATCH',
    '• Rich Home Screen widgets, Lock Screen complications, and Apple Watch complications for instant glanceable progress.',
    '• Independent Apple Watch app with live two-way sync, Digital Crown drink entry, and quick cups.',
    '• Original fillable characters and customizable accent themes.',
    '',
    'SMART REMINDERS & DEEP ANALYTICS',
    '• Adaptive hydration reminders that pause automatically once you hit your goal, with custom water sounds and rich expandable previews.',
    '• Daily, weekly, monthly, and yearly charts showing drink breakdowns, streaks, and goal completion.',
    '',
    'PRIVATE BY DESIGN & CROSS-PLATFORM SYNC',
    '• Seamless Apple Health sync for water, caffeine, weight, and workouts.',
    '• End-to-end encrypted iCloud Friend Sharing to cheer and nudge friends privately.',
    '• Optional Google Drive sync to keep your history effortlessly synced across iOS, iPadOS, and Android.',
    '• Zero ads, zero analytics, open-source under GNU GPLv3 (AFOSS by Vibin LLC).'
  ].join('\n');

  await api('PATCH', `/v1/appStoreVersionLocalizations/${VERSION_LOC_ID}`, {
    data: {
      type: 'appStoreVersionLocalizations',
      id: VERSION_LOC_ID,
      attributes: {
        promotionalText: '100% free & open-source hydration tracker with zero ads or paywalls. Includes Apple Watch, Lock Screen widgets, voice logging, and Apple Health sync.',
        keywords,
        description,
        supportUrl: 'https://neerminder.vibin.llc',
        marketingUrl: 'https://neerminder.vibin.llc'
      }
    }
  });
}

async function uploadScreenshotSet(displayType, filePaths) {
  console.log(`Uploading ${filePaths.length} screenshots for ${displayType}...`);
  const existingSets = await api('GET', `/v1/appStoreVersionLocalizations/${VERSION_LOC_ID}/appScreenshotSets`);
  let set = (existingSets.data || []).find((s) => s.attributes.screenshotDisplayType === displayType);
  if (!set) {
    const created = await api('POST', '/v1/appScreenshotSets', {
      data: {
        type: 'appScreenshotSets',
        attributes: { screenshotDisplayType: displayType },
        relationships: {
          appStoreVersionLocalization: { data: { type: 'appStoreVersionLocalizations', id: VERSION_LOC_ID } }
        }
      }
    });
    set = created.data;
  } else {
    // Delete old screenshots in this set so re-runs replace cleanly
    const oldShots = await api('GET', `/v1/appScreenshotSets/${set.id}/appScreenshots`);
    for (const s of oldShots.data || []) {
      await api('DELETE', `/v1/appScreenshots/${s.id}`);
    }
  }

  for (const fp of filePaths) {
    const buf = fs.readFileSync(fp);
    const md5 = crypto.createHash('md5').update(buf).digest('hex');
    const fileName = path.basename(fp);
    const reserve = await api('POST', '/v1/appScreenshots', {
      data: {
        type: 'appScreenshots',
        attributes: { fileName, fileSize: buf.length },
        relationships: {
          appScreenshotSet: { data: { type: 'appScreenshotSets', id: set.id } }
        }
      }
    });
    const shotId = reserve.data.id;
    await uploadChunks(reserve.data.attributes.uploadOperations, buf);
    await api('PATCH', `/v1/appScreenshots/${shotId}`, {
      data: {
        type: 'appScreenshots',
        id: shotId,
        attributes: { uploaded: true, sourceFileChecksum: md5 }
      }
    });
    console.log(`  ✓ ${fileName}`);
  }
}

async function uploadIapReviewScreenshots(reviewPngPath) {
  if (!fs.existsSync(reviewPngPath)) {
    console.log('Skipping IAP review screenshots (missing file):', reviewPngPath);
    return;
  }
  const buf = fs.readFileSync(reviewPngPath);
  const md5 = crypto.createHash('md5').update(buf).digest('hex');
  const fileName = path.basename(reviewPngPath);

  console.log('Uploading Tip Jar review screenshot to all 5 consumables...');
  for (const iapId of CONSUMABLE_IAPS) {
    try {
      const existing = await api('GET', `/v2/inAppPurchases/${iapId}/appStoreReviewScreenshot`);
      if (existing?.data?.id) {
        await api('DELETE', `/v1/inAppPurchaseAppStoreReviewScreenshots/${existing.data.id}`);
      }
    } catch {}
    const res = await api('POST', '/v1/inAppPurchaseAppStoreReviewScreenshots', {
      data: {
        type: 'inAppPurchaseAppStoreReviewScreenshots',
        attributes: { fileName, fileSize: buf.length },
        relationships: { inAppPurchaseV2: { data: { type: 'inAppPurchases', id: iapId } } }
      }
    });
    await uploadChunks(res.data.attributes.uploadOperations, buf);
    await api('PATCH', `/v1/inAppPurchaseAppStoreReviewScreenshots/${res.data.id}`, {
      data: {
        type: 'inAppPurchaseAppStoreReviewScreenshots',
        id: res.data.id,
        attributes: { uploaded: true, sourceFileChecksum: md5 }
      }
    });
    console.log(`  ✓ IAP ${iapId}`);
  }

  console.log('Uploading Tip Jar review screenshot to monthly subscription...');
  try {
    const existing = await api('GET', `/v1/subscriptions/${SUBSCRIPTION_ID}/appStoreReviewScreenshot`);
    if (existing?.data?.id) {
      await api('DELETE', `/v1/subscriptionAppStoreReviewScreenshots/${existing.data.id}`);
    }
  } catch {}
  const subRes = await api('POST', '/v1/subscriptionAppStoreReviewScreenshots', {
    data: {
      type: 'subscriptionAppStoreReviewScreenshots',
      attributes: { fileName, fileSize: buf.length },
      relationships: { subscription: { data: { type: 'subscriptions', id: SUBSCRIPTION_ID } } }
    }
  });
  await uploadChunks(subRes.data.attributes.uploadOperations, buf);
  await api('PATCH', `/v1/subscriptionAppStoreReviewScreenshots/${subRes.data.id}`, {
    data: {
      type: 'subscriptionAppStoreReviewScreenshots',
      id: subRes.data.id,
      attributes: { uploaded: true, sourceFileChecksum: md5 }
    }
  });
  console.log(`  ✓ Subscription ${SUBSCRIPTION_ID}`);
}

async function attachLatestValidBuild() {
  const builds = await api('GET', `/v1/builds?filter[app]=${APP_ID}&sort=-uploadedDate&limit=5`);
  const valid = (builds.data || []).find((b) => b.attributes.processingState === 'VALID');
  if (!valid) {
    console.log('No VALID processed build ready yet (latest may still be processing in TestFlight).');
    return;
  }
  await api('PATCH', `/v1/appStoreVersions/${VERSION_ID}/relationships/build`, {
    data: { type: 'builds', id: valid.id }
  });
  console.log(`Attached Build ${valid.attributes.version} (${valid.id}) to Version 1.0!`);
}

(async () => {
  const renderedDir = path.resolve('store-assets/rendered');
  await updateMetadata();

  const iphoneShots = fs.readdirSync(path.join(renderedDir, 'iphone_69'))
    .filter((f) => f.endsWith('.png')).sort().map((f) => path.join(renderedDir, 'iphone_69', f));
  if (iphoneShots.length) await uploadScreenshotSet('APP_IPHONE_67', iphoneShots);

  const ipadShots = fs.readdirSync(path.join(renderedDir, 'ipad_13'))
    .filter((f) => f.endsWith('.png')).sort().map((f) => path.join(renderedDir, 'ipad_13', f));
  if (ipadShots.length) await uploadScreenshotSet('APP_IPAD_PRO_3GEN_129', ipadShots);

  const watchShots = fs.readdirSync(path.join(renderedDir, 'watch_ultra'))
    .filter((f) => f.endsWith('.png')).sort().map((f) => path.join(renderedDir, 'watch_ultra', f));
  if (watchShots.length) await uploadScreenshotSet('APP_WATCH_ULTRA', watchShots);

  const imsgDir = path.join(renderedDir, 'imessage');
  if (fs.existsSync(imsgDir)) {
    const imsg67 = fs.readdirSync(imsgDir).filter((f) => f.startsWith('iphone_67_') && f.endsWith('.png')).sort().map((f) => path.join(imsgDir, f));
    const imsg61 = fs.readdirSync(imsgDir).filter((f) => f.startsWith('iphone_61_') && f.endsWith('.png')).sort().map((f) => path.join(imsgDir, f));
    const imsgPad = fs.readdirSync(imsgDir).filter((f) => f.startsWith('ipad_13_') && f.endsWith('.png')).sort().map((f) => path.join(imsgDir, f));
    if (imsg67.length) await uploadScreenshotSet('IMESSAGE_APP_IPHONE_67', imsg67);
    if (imsg61.length) await uploadScreenshotSet('IMESSAGE_APP_IPHONE_61', imsg61);
    if (imsgPad.length) await uploadScreenshotSet('IMESSAGE_APP_IPAD_PRO_3GEN_129', imsgPad);
  }

  await uploadIapReviewScreenshots(path.join(renderedDir, 'iap_review_tipjar.png'));
  await attachLatestValidBuild();
  console.log('ALL APP STORE CONNECT ASSETS & METADATA UPLOADED!');
})().catch((err) => {
  console.error(err);
  process.exit(1);
});
