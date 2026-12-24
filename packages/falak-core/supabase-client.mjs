/**
 * Shared offline-first Supabase client for Kalender Falak (v1.1-beta) & WISmu (LEDmu).
 * Uses ONLY the publishable key (never service_role). Zero external SDK required so it works
 * cleanly inside Android WebViews, plain browsers, Node.js, and offline bundles.
 */
import {
  DEFAULT_LOCATION,
  UNIFIED_SETTINGS_DEFAULTS,
  UNIFIED_AGENDA_CATEGORIES,
  computePrayerSchedule,
  computePrayerCache31Days,
  buildWismuAutonomousHisabPayload,
  buildWismuHijriPayload,
  computeRashdulQiblatGlobal,
  computeRashdulQiblatDaily,
  computeEclipsesWithStatus,
} from './index.mjs';

export const SUPABASE_CONFIG = Object.freeze({
  projectRef: 'hmolmmoqlzjjjrqhqsdx',
  region: 'ap-southeast-1',
  url: 'https://hmolmmoqlzjjjrqhqsdx.supabase.co',
  publishableKey: 'sb_publishable_p-wve3czQehmnve_IIu5jA_4CnCjakP',
  engineUrl: 'https://hmolmmoqlzjjjrqhqsdx.supabase.co/functions/v1/falak-engine',
});

function buildHeaders({ accessToken = null, contentType = true, extra = {} } = {}) {
  const h = {
    apikey: SUPABASE_CONFIG.publishableKey,
    ...extra,
  };
  if (contentType) h['Content-Type'] = 'application/json';
  if (accessToken) h['Authorization'] = `Bearer ${accessToken}`;
  return h;
}

/**
 * Fetch public official Isbat overrides from Postgres (`public.isbat_overrides`).
 * Returns a map keyed by `${hijri_year}_${hijri_month}` matching v1.1-beta's `calState.isbatOverrides`.
 * Never throws when offline — returns `{ ok: false, overrides: cachedFallback }`.
 */
export async function fetchIsbatOverrides({ cachedFallback = {}, timeoutMs = 8000 } = {}) {
  const ctrl = new AbortController();
  const timer = setTimeout(() => ctrl.abort(), timeoutMs);
  try {
    const res = await fetch(
      `${SUPABASE_CONFIG.url}/rest/v1/isbat_overrides?select=hijri_year,hijri_month,start_date,source,note&order=hijri_year.asc,hijri_month.asc`,
      { headers: buildHeaders({ contentType: false }), signal: ctrl.signal },
    );
    if (!res.ok) throw new Error(`HTTP ${res.status}`);
    const rows = await res.json();
    const overrides = {};
    for (const r of rows) {
      overrides[`${r.hijri_year}_${r.hijri_month}`] = {
        date: String(r.start_date),
        source: String(r.source || 'kemenag'),
        note: r.note ? String(r.note) : '',
      };
    }
    return { ok: true, overrides, source: 'supabase' };
  } catch (err) {
    return {
      ok: false,
      overrides: cachedFallback,
      source: 'offline_cache',
      error: err instanceof Error ? err.message : String(err),
    };
  } finally {
    clearTimeout(timer);
  }
}

/**
 * Call the remote Supabase Edge Function (`falak-engine`) for cross-verification or LEDmu bundles.
 */
export async function callFalakEngine(action, params = {}, { method = 'POST', timeoutMs = 15000 } = {}) {
  const ctrl = new AbortController();
  const timer = setTimeout(() => ctrl.abort(), timeoutMs);
  try {
    let res;
    if (method === 'GET') {
      const qs = new URLSearchParams({ action, ...params }).toString();
      res = await fetch(`${SUPABASE_CONFIG.engineUrl}?${qs}`, {
        headers: buildHeaders({ contentType: false }),
        signal: ctrl.signal,
      });
    } else {
      res = await fetch(SUPABASE_CONFIG.engineUrl, {
        method: 'POST',
        headers: buildHeaders(),
        body: JSON.stringify({ action, ...params }),
        signal: ctrl.signal,
      });
    }
    const data = await res.json();
    if (!res.ok || data.ok === false) {
      throw new Error(data.error || `HTTP ${res.status}`);
    }
    return { ok: true, data, source: 'supabase_edge' };
  } catch (err) {
    return { ok: false, error: err instanceof Error ? err.message : String(err), source: 'offline' };
  } finally {
    clearTimeout(timer);
  }
}

/**
 * Offline-first LEDmu bundle builder:
 * Always computes instantaneously via local `falak-core` (0 ms, works offline),
 * using cached/supplied `isbatOverrides`.
 */
export function buildLocalLedmuBundle({
  date,
  location = DEFAULT_LOCATION,
  prayer = {},
  capabilities = { hisab_horizon_v2: true },
  calStandard = 'meeus',
  mathlaMode = 'indonesia',
  imkanStd = 'mabims',
  isbatFollow = true,
  isbatOverrides = {},
  hijriCorr = 0,
} = {}) {
  const iso = date && /^\d{4}-\d{2}-\d{2}$/.test(date)
    ? date
    : new Date().toISOString().slice(0, 10);
  const [y, m, d] = iso.split('-').map(Number);

  const prayerToday = computePrayerSchedule(y, m, d, location, prayer);
  const prayerCache = computePrayerCache31Days(iso, location, prayer, 31);
  const hisabContract = buildWismuAutonomousHisabPayload(prayer, capabilities);
  const hijriPayload = buildWismuHijriPayload(y, m, d, location, {
    calStandard,
    mathlaMode,
    imkanStd,
    isbatFollow,
    isbatOverrides,
    hijriCorr,
    prayer,
  });

  return {
    source: 'falak-core-local',
    date: iso,
    location,
    set_wis_config: { hisab: hisabContract },
    set_prayer_schedule: {
      date: prayerToday.date,
      schedule_date: prayerToday.date,
      times: prayerToday.times,
      cache: prayerCache,
    },
    set_hijri_date: hijriPayload,
    rashdul_global: computeRashdulQiblatGlobal(y, location.tz ?? 7),
    rashdul_daily: computeRashdulQiblatDaily(y, m, d, location),
    eclipses: computeEclipsesWithStatus(y, location),
  };
}

/**
 * Authenticated PostgREST CRUD helpers for unified sync tables.
 * Requires a valid user accessToken (RLS enforces `(select auth.uid()) = user_id`).
 */
export function createUserSyncApi(accessToken) {
  if (!accessToken) throw new Error('accessToken is required for authenticated user sync');

  async function req(path, { method = 'GET', body = undefined, prefer = undefined } = {}) {
    const extra = prefer ? { Prefer: prefer } : {};
    const res = await fetch(`${SUPABASE_CONFIG.url}/rest/v1/${path}`, {
      method,
      headers: buildHeaders({ accessToken, contentType: body !== undefined, extra }),
      body: body !== undefined ? JSON.stringify(body) : undefined,
    });
    if (!res.ok) {
      const txt = await res.text().catch(() => '');
      throw new Error(`Supabase ${method} ${path} failed (${res.status}): ${txt}`);
    }
    if (res.status === 204) return null;
    return res.json();
  }

  return {
    // Unified settings
    getSettings: () => req('user_settings?select=*&limit=1').then((rows) => rows?.[0] || null),
    upsertSettings: (row) => req('user_settings?on_conflict=user_id', {
      method: 'POST',
      body: row,
      prefer: 'resolution=merge-duplicates,return=representation',
    }),

    // Unified agendas (preserves CalendarContract IDs & soft delete)
    listAgendasSince: (sinceIso = null) => {
      const filter = sinceIso ? `&updated_at=gt.${encodeURIComponent(sinceIso)}` : '';
      return req(`agendas?select=*${filter}&order=updated_at.asc`);
    },
    upsertAgendas: (rows) => req('agendas?on_conflict=id', {
      method: 'POST',
      body: rows,
      prefer: 'resolution=merge-duplicates,return=representation',
    }),

    // Annual events (Haul, etc.)
    listAnnualEvents: () => req('annual_events?select=*&deleted_at=is.null&order=month_num.asc,day_num.asc'),
    upsertAnnualEvents: (rows) => req('annual_events?on_conflict=id', {
      method: 'POST',
      body: rows,
      prefer: 'resolution=merge-duplicates,return=representation',
    }),

    // Daily alarms (prayer / WIS / fixed)
    listDailyAlarms: () => req('daily_alarms?select=*&deleted_at=is.null'),
    upsertDailyAlarms: (rows) => req('daily_alarms?on_conflict=id', {
      method: 'POST',
      body: rows,
      prefer: 'resolution=merge-duplicates,return=representation',
    }),

    // Markaz presets
    listMarkazPresets: () => req('markaz_presets?select=*&order=name.asc'),
    upsertMarkazPresets: (rows) => req('markaz_presets?on_conflict=id', {
      method: 'POST',
      body: rows,
      prefer: 'resolution=merge-duplicates,return=representation',
    }),

    // Non-secret LEDmu device sync snapshots
    listDeviceProfiles: () => req('device_sync_profiles?select=*&order=updated_at.desc'),
    upsertDeviceProfile: (row) => req('device_sync_profiles?on_conflict=id', {
      method: 'POST',
      body: row,
      prefer: 'resolution=merge-duplicates,return=representation',
    }),
  };
}

export { UNIFIED_SETTINGS_DEFAULTS, UNIFIED_AGENDA_CATEGORIES };
