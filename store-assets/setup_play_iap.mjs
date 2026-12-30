#!/usr/bin/env node
/**
 * Creates & activates all 5 one-time Tip Jar products and the Monthly Supporter Subscription
 * in Google Play Console via the Android Publisher v3 API with automatic global regional pricing.
 *
 * Product IDs match `TipJarCatalog.kt` & `PlayTipJarManager.kt`:
 *   - llc.vibin.neerminder.tip.small    ($1.99)
 *   - llc.vibin.neerminder.tip.medium   ($4.99)
 *   - llc.vibin.neerminder.tip.large    ($9.99)
 *   - llc.vibin.neerminder.tip.generous ($19.99)
 *   - llc.vibin.neerminder.tip.enormous ($49.99)
 *   - llc.vibin.neerminder.tip.monthly  ($0.99/month auto-renewing subscription)
 */
import crypto from 'crypto';
import fs from 'fs';
import os from 'os';
import path from 'path';

const PACKAGE_NAME = process.env.PLAY_PACKAGE_NAME || 'llc.vibin.neerminder';
const SA_KEY_PATH = process.env.PLAY_SA_KEY_PATH || path.join(os.homedir(), '.config/neerminder-play/play-service-account.json');
const sa = JSON.parse(fs.readFileSync(SA_KEY_PATH, 'utf8'));
const BASE = `https://androidpublisher.googleapis.com/androidpublisher/v3/applications/${PACKAGE_NAME}`;

async function getAccessToken() {
  const b64u = (o) => Buffer.from(JSON.stringify(o)).toString('base64url');
  const now = Math.floor(Date.now() / 1000);
  const h = b64u({ alg: 'RS256', typ: 'JWT' });
  const c = b64u({
    iss: sa.client_email,
    scope: 'https://www.googleapis.com/auth/androidpublisher',
    aud: sa.token_uri || 'https://oauth2.googleapis.com/token',
    iat: now,
    exp: now + 3500
  });
  const sig = crypto.sign('RSA-SHA256', Buffer.from(`${h}.${c}`), sa.private_key).toString('base64url');
  const res = await fetch(sa.token_uri || 'https://oauth2.googleapis.com/token', {
    method: 'POST',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body: new URLSearchParams({
      grant_type: 'urn:ietf:params:oauth:grant-type:jwt-bearer',
      assertion: `${h}.${c}.${sig}`
    })
  });
  const data = await res.json();
  if (!res.ok || !data.access_token) throw new Error(`OAuth failed: ${JSON.stringify(data)}`);
  return data.access_token;
}

async function api(token, method, url, body = null) {
  const res = await fetch(url, {
    method,
    headers: {
      Authorization: `Bearer ${token}`,
      ...(body !== null ? { 'Content-Type': 'application/json' } : {})
    },
    body: body !== null ? JSON.stringify(body) : undefined
  });
  const text = await res.text();
  let json = null;
  try { json = text ? JSON.parse(text) : null; } catch {}
  if (!res.ok) {
    throw new Error(`${method} ${url} -> ${res.status}: ${text.slice(0, 700)}`);
  }
  return json;
}

async function convertRegionPrices(token, units, nanos) {
  const res = await api(token, 'POST', `${BASE}/pricing:convertRegionPrices`, {
    price: { currencyCode: 'USD', units: String(units), nanos }
  });
  return res;
}

const ONE_TIME_TIPS = [
  { sku: 'llc.vibin.neerminder.tip.small', title: 'Small Tip', desc: 'Optional small tip supporting free, open-source NeerMinder development.', units: 1, nanos: 990000000 },
  { sku: 'llc.vibin.neerminder.tip.medium', title: 'Medium Tip', desc: 'Optional medium tip supporting free, open-source NeerMinder development.', units: 4, nanos: 990000000 },
  { sku: 'llc.vibin.neerminder.tip.large', title: 'Large Tip', desc: 'Optional large tip supporting free, open-source NeerMinder development.', units: 9, nanos: 990000000 },
  { sku: 'llc.vibin.neerminder.tip.generous', title: 'Generous Tip', desc: 'Optional generous tip supporting free, open-source NeerMinder development.', units: 19, nanos: 990000000 },
  { sku: 'llc.vibin.neerminder.tip.enormous', title: 'Enormous Tip', desc: 'Optional enormous tip supporting free, open-source NeerMinder development.', units: 49, nanos: 990000000 }
];

const FALLBACK_REGIONS_VERSION = '2026/01';

async function upsertOneTimeTips(token) {
  console.log('1) Setting up 5 one-time Tip Jar products (monetization.onetimeproducts API)...');
  const purchaseOptionId = 'buy-default';
  for (const tip of ONE_TIME_TIPS) {
    const converted = await convertRegionPrices(token, tip.units, tip.nanos);
    const regionsVersion = converted.regionVersion?.version || FALLBACK_REGIONS_VERSION;
    const regionalPricingAndAvailabilityConfigs = Object.entries(converted.convertedRegionPrices || {}).map(([regionCode, info]) => ({
      regionCode,
      availability: 'AVAILABLE',
      price: info.price
    }));
    const newRegionsConfig = {
      usdPrice: converted.convertedOtherRegionsPrice?.usdPrice || { currencyCode: 'USD', units: String(tip.units), nanos: tip.nanos },
      eurPrice: converted.convertedOtherRegionsPrice?.eurPrice || { currencyCode: 'EUR', units: String(tip.units), nanos: tip.nanos },
      availability: 'AVAILABLE'
    };

    const body = {
      packageName: PACKAGE_NAME,
      productId: tip.sku,
      listings: [
        {
          languageCode: 'en-US',
          title: tip.title,
          description: tip.desc
        }
      ],
      purchaseOptions: [
        {
          purchaseOptionId,
          buyOption: {
            legacyCompatible: true
          },
          regionalPricingAndAvailabilityConfigs,
          newRegionsConfig
        }
      ]
    };

    await api(
      token,
      'PATCH',
      `${BASE}/onetimeproducts/${encodeURIComponent(tip.sku)}?allowMissing=true&updateMask=listings,purchaseOptions&regionsVersion.version=${encodeURIComponent(regionsVersion)}`,
      body
    );

    try {
      await api(
        token,
        'POST',
        `${BASE}/oneTimeProducts/${encodeURIComponent(tip.sku)}/purchaseOptions:batchUpdateStates`,
        {
          requests: [
            {
              activatePurchaseOptionRequest: {
                packageName: PACKAGE_NAME,
                productId: tip.sku,
                purchaseOptionId
              }
            }
          ]
        }
      );
    } catch (err) {
      if (!String(err.message).includes('already active') && !String(err.message).includes('ACTIVE')) {
        throw err;
      }
    }
    console.log(`  ✓ Active one-time tip: ${tip.sku} ($${tip.units}.${String(tip.nanos / 10000000).padStart(2, '0')})`);
  }
}

async function upsertMonthlySubscription(token) {
  const productId = 'llc.vibin.neerminder.tip.monthly';
  const basePlanId = 'monthly';
  console.log(`2) Converting regional prices for ${productId} ($0.99/mo)...`);
  const converted = await convertRegionPrices(token, 0, 990000000);
  const regionalConfigs = Object.entries(converted.convertedRegionPrices || {}).map(([regionCode, info]) => ({
    regionCode,
    newSubscriberAvailability: true,
    price: info.price
  }));
  const otherRegionsConfig = {
    usdPrice: converted.convertedOtherRegionsPrice?.usdPrice || { currencyCode: 'USD', units: '0', nanos: 990000000 },
    eurPrice: converted.convertedOtherRegionsPrice?.eurPrice || { currencyCode: 'EUR', units: '0', nanos: 990000000 },
    newSubscriberAvailability: true
  };

  const regionsVersion = converted.regionVersion?.version || FALLBACK_REGIONS_VERSION;
  const subBody = {
    packageName: PACKAGE_NAME,
    productId,
    listings: [
      {
        languageCode: 'en-US',
        title: 'Tip Jar Subscription',
        description: 'Optional monthly tip supporting free, open-source NeerMinder development.',
        benefits: [
          'Supports free open-source development',
          'Keeps NeerMinder 100% free & ad-free'
        ]
      }
    ],
    basePlans: [
      {
        basePlanId,
        autoRenewingBasePlanType: {
          billingPeriodDuration: 'P1M',
          gracePeriodDuration: 'P3D',
          resubscribeState: 'RESUBSCRIBE_STATE_ACTIVE',
          prorationMode: 'SUBSCRIPTION_PRORATION_MODE_CHARGE_ON_NEXT_BILLING_DATE'
        },
        regionalConfigs,
        otherRegionsConfig
      }
    ]
  };

  let createdOrUpdated = false;
  try {
    await api(
      token,
      'POST',
      `${BASE}/subscriptions?productId=${encodeURIComponent(productId)}&regionsVersion.version=${encodeURIComponent(regionsVersion)}`,
      subBody
    );
    console.log(`  ✓ Created subscription: ${productId}`);
    createdOrUpdated = true;
  } catch (err) {
    if (String(err.message).includes('409') || String(err.message).includes('ALREADY_EXISTS')) {
      console.log(`  ✓ Subscription ${productId} already exists — updating...`);
      await api(
        token,
        'PATCH',
        `${BASE}/subscriptions/${encodeURIComponent(productId)}?updateMask=listings,basePlans&regionsVersion.version=${encodeURIComponent(regionsVersion)}`,
        subBody
      );
      createdOrUpdated = true;
    } else {
      throw err;
    }
  }

  if (createdOrUpdated) {
    try {
      await api(token, 'POST', `${BASE}/subscriptions/${encodeURIComponent(productId)}/basePlans/${basePlanId}:activate`, {});
      console.log(`  ✓ Activated base plan "${basePlanId}" for ${productId}`);
    } catch (err) {
      if (String(err.message).includes('already active') || String(err.message).includes('ACTIVE')) {
        console.log(`  ✓ Base plan "${basePlanId}" already active`);
      } else {
        throw err;
      }
    }
  }
}

async function main() {
  const token = await getAccessToken();
  await upsertOneTimeTips(token);
  await upsertMonthlySubscription(token);
  console.log('✅ All 6 Google Play Tip Jar IAPs & Monthly Subscription are live!');
}

main().catch((err) => {
  console.error('❌ Play IAP setup failed:', err.message);
  process.exit(1);
});
