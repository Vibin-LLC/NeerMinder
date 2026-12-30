#!/usr/bin/env node
/**
 * Boots the Android Pixel 8a emulator (headless), installs the debug APK, seeds rich demo data
 * into `llc.vibin.neerminder`, and captures crisp real Android screenshots into
 * `store-assets/raw/android/` for Google Play Store marketing renders.
 */
import { execFileSync, spawn } from 'child_process';
import fs from 'fs';
import os from 'os';
import path from 'path';

const ROOT = path.resolve(path.dirname(new URL(import.meta.url).pathname), '..');
const RAW_OUT = path.join(ROOT, 'store-assets', 'raw', 'android');
const APK = path.join(ROOT, 'androidApp', 'build', 'outputs', 'apk', 'debug', 'androidApp-debug.apk');
const SDK = path.join(os.homedir(), 'Library', 'Android', 'sdk');
const ADB = path.join(SDK, 'platform-tools', 'adb');
const EMULATOR = path.join(SDK, 'emulator', 'emulator');
const PKG = 'llc.vibin.neerminder';
const AVD = process.env.ANDROID_AVD || 'neerminder_pixel8';

fs.mkdirSync(RAW_OUT, { recursive: true });

function adb(serial, args, opts = {}) {
  return execFileSync(ADB, ['-s', serial, ...args], { encoding: 'utf8', ...opts });
}

function sleep(ms) {
  return new Promise((r) => setTimeout(r, ms));
}

function findRunningEmulator() {
  const out = execFileSync(ADB, ['devices'], { encoding: 'utf8' });
  const line = out.split('\n').find((l) => l.startsWith('emulator-') && l.includes('\tdevice'));
  return line ? line.split('\t')[0] : null;
}

async function ensureEmulator() {
  let serial = findRunningEmulator();
  let spawned = null;
  if (!serial) {
    console.log(`Starting Android emulator ${AVD} headless...`);
    spawned = spawn(EMULATOR, ['-avd', AVD, '-no-window', '-no-audio', '-no-boot-anim', '-no-snapshot-load'], {
      stdio: 'ignore',
      detached: true
    });
    spawned.unref();
    for (let i = 0; i < 120; i++) {
      await sleep(2000);
      serial = findRunningEmulator();
      if (serial) {
        try {
          const boot = execFileSync(ADB, ['-s', serial, 'shell', 'getprop', 'sys.boot_completed'], { encoding: 'utf8' }).trim();
          if (boot === '1') break;
        } catch {}
      }
    }
    if (!serial) throw new Error('Timed out waiting for Android emulator to boot');
    await sleep(4000);
  }
  console.log(`Using emulator ${serial}`);
  return { serial, spawned };
}

function buildDemoData() {
  const now = new Date();
  const year = String(now.getFullYear());
  const startOfToday = new Date(now.getFullYear(), now.getMonth(), now.getDate(), 0, 0, 0, 0).getTime();
  const dayMs = 86_400_000;

  const profileMeta = {
    schemaVersion: 2,
    profile: {
      displayName: 'Alex',
      weightKg: 72.5,
      biologicalProfile: 'MALE',
      activityLevel: 'MODERATE',
      lifeStage: 'NONE',
      climateCondition: 'TEMPERATE',
      manualGoalMl: 2365.88,
      useDynamicWeatherGoal: true,
      useWorkoutGoalBoost: true,
      unitSystem: 'US_OZ',
      weekStartDayOfWeek: 3,
      dayResetHour: 0,
      overhydrationHourlyLimitMl: 1000.0,
      overhydrationDailyMultiplier: 1.75,
      homeDisplayStyle: 'SILHOUETTE',
      silhouetteVariant: 'CLASSIC',
      selectedCharacterId: 'classic_casual',
      themeMode: 'LIGHT',
      accentPalette: 'OCEAN',
      hapticsEnabled: true,
      waterHapticsEnabled: true,
      overhydrationAlertEnabled: true,
      showTwoDecimals: false,
      useMetricWeightKg: false,
      tiltPhysicsEnabled: true,
      appIconBadgeMode: 'NONE',
      healthSyncEnabled: true,
      iCloudSyncEnabled: false
    },
    reminderSettings: {
      enabled: true,
      mode: 'SMART_ADAPTIVE',
      startHour: 8,
      startMinute: 0,
      endHour: 20,
      endMinute: 0,
      intervalMinutes: 60,
      waterLevelCheckpointCount: 8,
      fixedTimesMinutesFromMidnight: [480, 570, 660, 750, 840, 930, 1020],
      activeDaysOfWeek: [1, 2, 3, 4, 5, 6, 7],
      pauseWhenGoalReached: true,
      snoozeAfterLogMinutes: 30,
      snoozeAfterLogEnabled: false,
      showProgressInNotification: true,
      timeSensitiveNotifications: false,
      dailySummaryNotification: true,
      soundKey: 'water_drop',
      disabledMessageIds: [],
      customFirstMessages: [],
      customBelowMessages: [],
      customAboveMessages: []
    },
    customDrinks: [],
    cups: [
      { id: 'cup_glass', name: 'Water', volumeMl: 236.588, iconKey: 'water_drop', defaultDrinkTypeId: 'water', sortOrder: 0 },
      { id: 'cup_bottle', name: 'Bottle', volumeMl: 500.0, iconKey: 'sparkling_bottle', defaultDrinkTypeId: 'water', sortOrder: 1 },
      { id: 'cup_coffee', name: 'Coffee', volumeMl: 354.882, iconKey: 'coffee_beans', defaultDrinkTypeId: 'coffee', sortOrder: 2 },
      { id: 'cup_electro', name: 'Electrolyte', volumeMl: 473.176, iconKey: 'energy_bolt', defaultDrinkTypeId: 'electrolyte', sortOrder: 3 }
    ],
    dynamicGoalContext: {
      temperatureCelsius: 22.0,
      humidityPercent: 45,
      workoutMinutesToday: 40,
      activeCaloriesBurnedToday: 340.0
    }
  };

  const catalog = {
    water: { name: 'Water', factor: 1.0, hex: 0xFF2B8CEE, caf: 0 },
    coffee: { name: 'Coffee', factor: 0.85, hex: 0xFF8B5E3C, caf: 40 },
    tea: { name: 'Green Tea', factor: 0.98, hex: 0xFF22C55E, caf: 12 },
    electrolyte: { name: 'Electrolyte', factor: 1.15, hex: 0xFF06B6D4, caf: 0 },
    juice: { name: 'Orange Juice', factor: 0.92, hex: 0xFFF59E0B, caf: 0 },
    smoothie: { name: 'Smoothie', factor: 0.88, hex: 0xFFEC4899, caf: 0 }
  };

  const entries = [];
  let seq = 1;
  const push = (daysAgo, hour, min, volMl, drinkId) => {
    const d = catalog[drinkId] || catalog.water;
    const ts = startOfToday - daysAgo * dayMs + (hour * 60 + min) * 60_000;
    entries.push({
      id: `demo_${seq++}`,
      timestampEpochMs: ts,
      volumeMl: volMl,
      effectiveHydrationMl: Math.round(volMl * d.factor * 10) / 10,
      drinkTypeId: drinkId,
      drinkName: d.name,
      colorHex: d.hex,
      caffeineMg: Math.round((volMl / 100.0) * d.caf * 10) / 10,
      alcoholUnits: 0.0,
      note: null,
      source: 'MANUAL',
      externalHealthId: null
    });
  };

  // Today (~74% hydrated with colorful variety)
  push(0, 8, 15, 500, 'water');
  push(0, 9, 30, 355, 'coffee');
  push(0, 11, 20, 473, 'electrolyte');
  push(0, 13, 10, 355, 'tea');
  push(0, 15, 5, 355, 'water');

  // Past 6 days for rich weekly history bars & streaks
  const pastDays = [
    [[8, 500, 'water'], [10, 355, 'coffee'], [12, 500, 'electrolyte'], [15, 500, 'water'], [18, 473, 'tea'], [20, 450, 'water']],
    [[8, 500, 'water'], [9, 355, 'coffee'], [12, 473, 'juice'], [14, 500, 'water'], [17, 500, 'electrolyte'], [20, 420, 'water']],
    [[8, 500, 'water'], [11, 355, 'tea'], [13, 500, 'water'], [16, 473, 'smoothie'], [19, 500, 'water']],
    [[7, 500, 'water'], [9, 355, 'coffee'], [12, 500, 'electrolyte'], [15, 500, 'water'], [18, 500, 'water'], [21, 355, 'tea']],
    [[8, 500, 'water'], [10, 355, 'coffee'], [13, 500, 'water'], [16, 473, 'electrolyte'], [19, 500, 'water'], [21, 400, 'water']],
    [[9, 500, 'water'], [11, 355, 'juice'], [14, 500, 'water'], [17, 473, 'tea'], [20, 500, 'water']]
  ];
  pastDays.forEach((dayLogs, idx) => {
    dayLogs.forEach(([hr, vol, drink]) => push(idx + 1, hr, 15, vol, drink));
  });

  const shard = {
    schemaVersion: 2,
    yearKey: year,
    updatedAtEpochMs: Date.now(),
    entries,
    deletedEntryIds: []
  };

  return { year, profileMeta, shard };
}

function screencap(serial, fileName) {
  const out = path.join(RAW_OUT, fileName);
  const png = execFileSync(ADB, ['-s', serial, 'exec-out', 'screencap', '-p']);
  fs.writeFileSync(out, png);
  console.log(`  ✓ Captured ${path.relative(ROOT, out)} (${png.length} bytes)`);
}

function findNodeCenter(serial, predicate) {
  adb(serial, ['shell', 'uiautomator', 'dump', '/sdcard/ui.xml']);
  const xml = adb(serial, ['shell', 'cat', '/sdcard/ui.xml']);
  const regex = /<node\s+([^>]+)\/?>/g;
  let m;
  while ((m = regex.exec(xml)) !== null) {
    const attrs = m[1];
    const get = (k) => {
      const am = attrs.match(new RegExp(`${k}="([^"]*)"`));
      return am ? am[1] : '';
    };
    const text = get('text');
    const desc = get('content-desc');
    const bounds = get('bounds');
    if (predicate({ text, desc, bounds })) {
      const bm = bounds.match(/\[(\d+),(\d+)\]\[(\d+),(\d+)\]/);
      if (bm) {
        const x = Math.round((Number(bm[1]) + Number(bm[3])) / 2);
        const y = Math.round((Number(bm[2]) + Number(bm[4])) / 2);
        return { x, y };
      }
    }
  }
  return null;
}

async function tapNode(serial, predicate, label) {
  const pt = findNodeCenter(serial, predicate);
  if (!pt) throw new Error(`Could not find UI node: ${label}`);
  adb(serial, ['shell', 'input', 'tap', String(pt.x), String(pt.y)]);
  await sleep(1100);
}

async function main() {
  const { serial, spawned } = await ensureEmulator();
  try {
    // Enable clean demo status bar (9:41, full Wi-Fi/battery)
    try {
      adb(serial, ['shell', 'settings', 'put', 'global', 'sysui_demo_allowed', '1']);
      adb(serial, ['shell', 'am', 'broadcast', '-a', 'com.android.systemui.demo', '-e', 'command', 'enter']);
      adb(serial, ['shell', 'am', 'broadcast', '-a', 'com.android.systemui.demo', '-e', 'command', 'clock', '-e', 'hhmm', '0941']);
      adb(serial, ['shell', 'am', 'broadcast', '-a', 'com.android.systemui.demo', '-e', 'command', 'battery', '-e', 'level', '100', '-e', 'plugged', 'false']);
      adb(serial, ['shell', 'am', 'broadcast', '-a', 'com.android.systemui.demo', '-e', 'command', 'notifications', '-e', 'visible', 'false']);
    } catch {}

    console.log('Installing debug APK on emulator...');
    adb(serial, ['install', '-r', '-d', APK]);
    adb(serial, ['shell', 'am', 'force-stop', PKG]);

    console.log('Seeding realistic demo hydration data...');
    const { year, profileMeta, shard } = buildDemoData();
    const tmpDir = path.join(ROOT, 'store-assets', '.tmp_seed_android');
    fs.mkdirSync(tmpDir, { recursive: true });
    const profFile = path.join(tmpDir, 'profile_v2.json');
    const shardFile = path.join(tmpDir, `entries_${year}.json`);
    const uiPrefsFile = path.join(tmpDir, 'neerminder_ui_prefs.xml');
    const homePrefsFile = path.join(tmpDir, 'neerminder_home_prefs.xml');

    fs.writeFileSync(profFile, JSON.stringify(profileMeta), 'utf8');
    fs.writeFileSync(shardFile, JSON.stringify(shard), 'utf8');
    fs.writeFileSync(uiPrefsFile, `<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map>
    <boolean name="neerminder_has_completed_onboarding_v1" value="true" />
    <string name="neerminder_history_selected_range_v1">WEEK</string>
</map>`, 'utf8');
    fs.writeFileSync(homePrefsFile, `<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map>
    <string name="neer_home_layout">default</string>
    <string name="neer_home_water_fill">by_type</string>
    <boolean name="neer_home_water_level_indicator" value="false" />
    <boolean name="neer_home_show_calendar" value="true" />
    <boolean name="neer_home_show_share" value="true" />
    <boolean name="neer_home_voice_in_menu" value="true" />
</map>`, 'utf8');

    adb(serial, ['push', profFile, '/data/local/tmp/profile_v2.json']);
    adb(serial, ['push', shardFile, `/data/local/tmp/entries_${year}.json`]);
    adb(serial, ['push', uiPrefsFile, '/data/local/tmp/neerminder_ui_prefs.xml']);
    adb(serial, ['push', homePrefsFile, '/data/local/tmp/neerminder_home_prefs.xml']);
    adb(serial, ['shell', `run-as ${PKG} mkdir -p files/neerminder_store_v2 shared_prefs`]);
    adb(serial, ['shell', `run-as ${PKG} cp /data/local/tmp/profile_v2.json files/neerminder_store_v2/profile_v2.json`]);
    adb(serial, ['shell', `run-as ${PKG} cp /data/local/tmp/entries_${year}.json files/neerminder_store_v2/entries_${year}.json`]);
    adb(serial, ['shell', `run-as ${PKG} cp /data/local/tmp/neerminder_ui_prefs.xml shared_prefs/neerminder_ui_prefs.xml`]);
    adb(serial, ['shell', `run-as ${PKG} cp /data/local/tmp/neerminder_home_prefs.xml shared_prefs/neerminder_home_prefs.xml`]);
    fs.rmSync(tmpDir, { recursive: true, force: true });

    // 1. Launch -> Today screen (wait for cold Compose render past splash screen)
    adb(serial, ['shell', 'am', 'start', '-W', '-n', `${PKG}/com.neerminder.android.MainActivity`]);
    await sleep(8000);
    screencap(serial, 'today.png');

    // 2. Other Drinks screen (tap ≡ button to the right of the centered + button on 1080x2400)
    adb(serial, ['shell', 'input', 'tap', '742', '1835']);
    await sleep(1800);
    screencap(serial, 'other_drinks.png');
    adb(serial, ['shell', 'input', 'keyevent', '4']);
    await sleep(1200);

    // 3. Smart Voice & Text Log screen via built-in intent action
    adb(serial, ['shell', 'am', 'start', '-W', '-n', `${PKG}/com.neerminder.android.MainActivity`, '-e', 'neerminder_action', 'nl_log']);
    await sleep(2200);
    // Tap the multi-line text field & type word-by-word so software IME drops zero characters
    adb(serial, ['shell', 'input', 'tap', '540', '640']);
    await sleep(900);
    for (const tok of ['12', 'oz', 'coffee', 'and', '16', 'oz', 'water']) {
      adb(serial, ['shell', 'input', 'text', tok]);
      await sleep(350);
      adb(serial, ['shell', 'input', 'keyevent', '62']); // SPACE
      await sleep(250);
    }
    await sleep(900);
    adb(serial, ['shell', 'input', 'keyevent', '4']); // hide IME
    await sleep(1200);
    screencap(serial, 'voice.png');
    adb(serial, ['shell', 'input', 'keyevent', '4']); // close Smart Log
    await sleep(1200);

    // 4. History tab (Weekly bar chart + stats) via built-in intent action
    adb(serial, ['shell', 'am', 'start', '-W', '-n', `${PKG}/com.neerminder.android.MainActivity`, '-e', 'neerminder_action', 'history']);
    await sleep(2500);
    screencap(serial, 'history.png');

    // 5. Settings -> Reminders (Sticky 24h Water Level timeline!)
    adb(serial, ['shell', 'input', 'tap', '900', '2230']);
    await sleep(2000);
    await tapNode(serial, (n) => n.text === 'Reminders', 'Reminders row');
    await sleep(1800);
    screencap(serial, 'reminders.png');
    adb(serial, ['shell', 'input', 'keyevent', '4']);
    await sleep(1600);

    // 6. Settings -> Home Screen -> Character picker
    await tapNode(serial, (n) => n.text === 'Home Screen', 'Home Screen row');
    await sleep(1600);
    await tapNode(serial, (n) => n.text === 'Character', 'Character row');
    await sleep(2000);
    screencap(serial, 'characters.png');

    try {
      adb(serial, ['shell', 'am', 'broadcast', '-a', 'com.android.systemui.demo', '-e', 'command', 'exit']);
    } catch {}

    console.log('✅ All real Android screenshots captured!');
  } finally {
    if (spawned) {
      console.log('Shutting down temporary headless emulator...');
      try { adb(serial, ['emu', 'kill']); } catch {}
    }
  }
}

main().catch((err) => {
  console.error('❌ Android capture failed:', err.message);
  process.exit(1);
});
