#!/usr/bin/env node
/**
 * Integration test verifying packages/falak-core/supabase-client.mjs against the live
 * Supabase project (falak-wismu-core, ap-southeast-1) AND exact parity with local falak-core.
 */
import assert from 'node:assert/strict';
import {
  fetchIsbatOverrides,
  callFalakEngine,
  buildLocalLedmuBundle,
  SUPABASE_CONFIG,
} from './supabase-client.mjs';

// 1. Live public read of isbat_overrides (must succeed with publishable key)
const ov = await fetchIsbatOverrides();
assert.equal(ov.ok, true, `fetchIsbatOverrides failed: ${ov.error}`);
assert.equal(typeof ov.overrides, 'object');
console.log('PASS [1/3] Live public read isbat_overrides', { count: Object.keys(ov.overrides).length });

// 2. Local offline-first LEDmu bundle
const local = buildLocalLedmuBundle({
  date: '2026-12-24',
  isbatOverrides: ov.overrides,
});
assert.equal(local.set_wis_config.hisab.enabled, true);
assert.equal(local.set_prayer_schedule.cache.length, 31);
assert.equal(local.set_hijri_date.cache.length, 31);
console.log('PASS [2/3] Offline-first local LEDmu bundle', {
  times: local.set_prayer_schedule.times,
  hijri: `${local.set_hijri_date.day} ${local.set_hijri_date.month_name} ${local.set_hijri_date.year}`,
});

// 3. Remote Edge Function parity check (0-second drift!)
const remote = await callFalakEngine('ledmu_bundle', { date: '2026-12-24', isbatOverrides: ov.overrides });
assert.equal(remote.ok, true, `callFalakEngine failed: ${remote.error}`);
assert.deepEqual(remote.data.set_prayer_schedule.times, local.set_prayer_schedule.times, 'Prayer times mismatch between local and Supabase Edge!');
assert.equal(remote.data.set_hijri_date.day, local.set_hijri_date.day, 'Hijri day mismatch');
assert.equal(remote.data.set_hijri_date.month, local.set_hijri_date.month, 'Hijri month mismatch');
assert.equal(remote.data.set_hijri_date.year, local.set_hijri_date.year, 'Hijri year mismatch');
assert.deepEqual(remote.data.set_wis_config.hisab, local.set_wis_config.hisab, 'LEDmu autonomous hisab mismatch');
console.log('PASS [3/3] 0-second exact parity: local falak-core == Supabase Edge', SUPABASE_CONFIG.projectRef);
