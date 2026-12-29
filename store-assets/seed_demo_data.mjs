#!/usr/bin/env node
/**
 * Seeds rich, realistic multi-day hydration demo data directly into a booted iOS Simulator's
 * App Group container (`group.llc.vibin.neerminder/NeerMinderStoreV2/`) so App Store & Play Store
 * screenshots always show authentic, lively progress, streaks, and multi-drink variety.
 *
 * Usage: node store-assets/seed_demo_data.mjs <SIMULATOR_UDID> [preset]
 */
import { execFileSync } from 'child_process';
import fs from 'fs';
import path from 'path';

const udid = process.argv[2] || 'booted';
const preset = process.argv[3] || 'default';
const BUNDLE_ID = 'llc.vibin.neerminder';
const GROUP_ID = 'group.llc.vibin.neerminder';

function simctl(args) {
  return execFileSync('xcrun', ['simctl', ...args], { encoding: 'utf8' }).trim();
}

const appDataDir = simctl(['get_app_container', udid, BUNDLE_ID, 'data']);
let groupDir = null;
try {
  groupDir = simctl(['get_app_container', udid, BUNDLE_ID, 'groups'])
    .split('\n')
    .map((line) => line.trim())
    .find((line) => line.startsWith(GROUP_ID))
    ?.split(/\s+/)
    .slice(1)
    .join(' ') || null;
} catch (_) {}

const storeDirs = [path.join(appDataDir, 'Library', 'Application Support', 'NeerMinderStoreV2')];
if (groupDir) storeDirs.push(path.join(groupDir, 'NeerMinderStoreV2'));
for (const dir of storeDirs) fs.mkdirSync(dir, { recursive: true });

const now = Date.now();
const startOfToday = new Date();
startOfToday.setHours(0, 0, 0, 0);
const todayBaseMs = startOfToday.getTime();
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
    unitSystem: 'US_OZ',
    manualGoalMl: 2661.6, // 90 oz
    overhydrationHourlyCapMl: 1000.0,
    healthSyncEnabled: true,
    iCloudSyncEnabled: true,
    accentPalette: preset === 'pink' ? 'PINK' : 'OCEAN',
    themeMode: preset === 'dark' ? 'DARK' : 'LIGHT',
    homeDisplayStyle: 'SILHOUETTE',
    silhouetteVariant: 'ATHLETIC',
    selectedCharacterId: preset === 'pink' ? 'char_active_1' : 'char_athletic',
    hapticsEnabled: true,
    tiltPhysicsEnabled: true,
    dayResetHour: 0,
    weekStartDayOfWeek: 2, // Tuesday -> shows full 7-day history week ending on Monday Dec 28!
    showTwoDecimals: false,
    appIconBadgeMode: 'PERCENTAGE'
  },
  reminderSettings: {
    enabled: true,
    mode: 'SMART_ADAPTIVE',
    startHour: 8,
    startMinute: 0,
    endHour: 22,
    endMinute: 0,
    intervalMinutes: 120,
    pauseWhenGoalReached: true,
    soundName: 'water_drop',
    customTimesMinutes: [540, 720, 900, 1080, 1200]
  },
  customDrinks: [],
  cups: [
    { id: 'cup_glass', name: 'Glass', volumeMl: 236.588, defaultDrinkTypeId: 'water', iconKey: 'water', sortOrder: 0 },
    { id: 'cup_bottle', name: 'Bottle', volumeMl: 500.0, defaultDrinkTypeId: 'water', iconKey: 'bottle', sortOrder: 1 },
    { id: 'cup_coffee', name: 'Coffee', volumeMl: 354.882, defaultDrinkTypeId: 'coffee', iconKey: 'coffee', sortOrder: 2 },
    { id: 'cup_tumbler', name: 'Tumbler', volumeMl: 710.0, defaultDrinkTypeId: 'water', iconKey: 'tumbler', sortOrder: 3 }
  ],
  dynamicGoalContext: {
    weatherTemperatureC: 22.0,
    workoutMinutesToday: 45,
    activeCaloriesToday: 380.0
  }
};

const drinks = {
  water: { name: 'Water', factor: 1.0, hex: 0xFF147DF0 },
  coffee: { name: 'Coffee', factor: 0.9, hex: 0xFF6F4E37 },
  tea: { name: 'Green Tea', factor: 0.98, hex: 0xFF34A853 },
  electrolyte: { name: 'Electrolyte', factor: 1.1, hex: 0xFF00BCD4 },
  coconut_water: { name: 'Coconut Water', factor: 1.05, hex: 0xFF8BC34A },
  smoothie: { name: 'Smoothie', factor: 0.85, hex: 0xFFEC4899 },
  sparkling_water: { name: 'Sparkling Water', factor: 1.0, hex: 0xFF38BDF8 },
  juice: { name: 'Orange Juice', factor: 0.9, hex: 0xFFFF9800 }
};

function makeEntry(id, ts, volMl, drinkId, note = null) {
  const d = drinks[drinkId] || drinks.water;
  return {
    id,
    timestampEpochMs: ts,
    volumeMl: volMl,
    drinkTypeId: drinkId,
    drinkName: d.name,
    hydrationFactor: d.factor,
    effectiveHydrationMl: Math.round(volMl * d.factor * 10) / 10,
    colorHex: d.hex,
    note,
    source: 'MANUAL',
    externalHealthId: null
  };
}

const entriesByYear = {};
let seq = 1;
function addEntry(ts, volMl, drinkId, note = null) {
  const year = new Date(ts).getUTCFullYear().toString();
  entriesByYear[year] ||= [];
  entriesByYear[year].push(makeEntry(`demo_${ts}_${seq++}`, ts, volMl, drinkId, note));
}

// Seed past 13 days with realistic varied multi-drink history (achieving 12-day streak!)
const dailyPatterns = [
  [['water', 500, 8], ['coffee', 355, 9.5], ['water', 500, 12], ['electrolyte', 473, 15], ['tea', 355, 17.5], ['water', 591, 20]],
  [['water', 473, 7.5], ['coffee', 295, 9], ['smoothie', 355, 11.5], ['water', 710, 14], ['sparkling_water', 355, 17], ['water', 500, 20.5]],
  [['water', 500, 8], ['tea', 355, 10], ['water', 591, 13], ['coconut_water', 355, 15.5], ['water', 500, 18], ['water', 473, 21]],
  [['water', 473, 8.5], ['coffee', 355, 10], ['juice', 237, 12.5], ['water', 710, 15], ['electrolyte', 500, 17.5], ['water', 473, 20]],
  [['water', 591, 7.5], ['coffee', 355, 9], ['water', 500, 12], ['tea', 355, 15], ['water', 591, 18], ['sparkling_water', 355, 20.5]],
];

for (let d = 13; d >= 1; d--) {
  const pattern = dailyPatterns[d % dailyPatterns.length];
  const dayStart = todayBaseMs - d * dayMs;
  for (const [drinkId, volMl, hr] of pattern) {
    addEntry(dayStart + Math.round(hr * 3_600_000), volMl, drinkId);
  }
}

// Today: 75% of 90 oz (~2010 mL effective) with colorful variety!
addEntry(todayBaseMs + Math.round(8.25 * 3_600_000), 473.176, 'water', 'Morning Bottle');
addEntry(todayBaseMs + Math.round(9.75 * 3_600_000), 354.882, 'coffee', 'Iced Oat Latte');
addEntry(todayBaseMs + Math.round(12.25 * 3_600_000), 500.0, 'electrolyte', 'Post-Workout');
addEntry(todayBaseMs + Math.round(14.5 * 3_600_000), 354.882, 'tea', 'Matcha');
addEntry(todayBaseMs + Math.round(16.25 * 3_600_000), 354.882, 'water', 'Afternoon Refill');

for (const dir of storeDirs) {
  fs.writeFileSync(path.join(dir, 'profile_v2.json'), JSON.stringify(profileMeta, null, 2));
  for (const [year, entries] of Object.entries(entriesByYear)) {
    const shard = {
      schemaVersion: 2,
      yearKey: year,
      updatedAtEpochMs: now,
      entries,
      deletedEntryIds: []
    };
    fs.writeFileSync(path.join(dir, `entries_${year}.json`), JSON.stringify(shard, null, 2));
  }
}

// Mark onboarding complete and set clean Home/Widget preferences
const appPlist = path.join(appDataDir, 'Library', 'Preferences', `${BUNDLE_ID}.plist`);
fs.mkdirSync(path.dirname(appPlist), { recursive: true });
execFileSync('defaults', ['write', appPlist, 'neerminder_has_completed_onboarding_v1', '-bool', 'true']);
execFileSync('defaults', ['write', appPlist, 'neerminder_history_range_v1', '-string', 'W']);
execFileSync('defaults', ['write', appPlist, 'neer_home_layout', '-string', 'default']);
execFileSync('defaults', ['write', appPlist, 'neer_home_water_fill', '-string', 'by_type']);
execFileSync('defaults', ['write', appPlist, 'neer_home_show_calendar', '-bool', 'true']);
execFileSync('defaults', ['write', appPlist, 'neer_home_show_share', '-bool', 'true']);

if (groupDir) {
  const plistPath = path.join(groupDir, 'Library', 'Preferences', `${GROUP_ID}.plist`);
  fs.mkdirSync(path.dirname(plistPath), { recursive: true });
  execFileSync('defaults', ['write', plistPath, 'neer_home_layout', '-string', 'default']);
  execFileSync('defaults', ['write', plistPath, 'neer_home_water_fill', '-string', 'by_type']);
  execFileSync('defaults', ['write', plistPath, 'neer_home_show_calendar', '-bool', 'true']);
  execFileSync('defaults', ['write', plistPath, 'neer_home_show_share', '-bool', 'true']);
}

// Override simulator status bar to crisp Apple marketing 9:41 AM, full Wi-Fi & 100% battery!
try {
  simctl(['status_bar', udid, 'override', '--time', '9:41', '--dataNetwork', 'wifi', '--wifiMode', 'active', '--wifiBars', '3', '--cellularMode', 'active', '--cellularBars', '4', '--batteryState', 'charged', '--batteryLevel', '100']);
} catch (_) {}

console.log(`Seeded ${seq - 1} demo entries across ${Object.keys(entriesByYear).join(', ')} into ${storeDirs.join(' & ')}`);
