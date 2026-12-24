import "jsr:@supabase/functions-js/edge-runtime.d.ts";
import {
  DEFAULT_LOCATION,
  UNIFIED_AGENDA_CATEGORIES,
  UNIFIED_SETTINGS_DEFAULTS,
  calJdFromDate,
  calDateFromJD,
  meeusEvaluasiSoreHari,
  meeusMoonset,
  meeusNationalScan,
  hfComputeQiblaObj,
  taq16Screen,
  computePrayerSchedule,
  computePrayerCache31Days,
  buildWismuAutonomousHisabPayload,
  buildWismuHijriPayload,
  computeRashdulQiblatGlobal,
  computeRashdulQiblatDaily,
  computeEclipsesWithStatus,
  setCoreState,
} from "./falak-core-bundle.ts";

const CORS_HEADERS = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
  "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
  "Content-Type": "application/json; charset=utf-8",
};

function json(data: unknown, status = 200) {
  return new Response(JSON.stringify(data), { status, headers: CORS_HEADERS });
}

function parseLocation(input: Record<string, unknown> | undefined) {
  if (!input) return { ...DEFAULT_LOCATION };
  const latDeg = Number(input.latDeg ?? input.lat ?? DEFAULT_LOCATION.latDeg);
  const lonDeg = Number(input.lonDeg ?? input.lon ?? DEFAULT_LOCATION.lonDeg);
  const elevM = Number(input.elevM ?? input.elev ?? DEFAULT_LOCATION.elevM);
  const tz = Number(input.tz ?? DEFAULT_LOCATION.tz);
  if (!Number.isFinite(latDeg) || latDeg < -90 || latDeg > 90) throw new Error("Invalid latDeg");
  if (!Number.isFinite(lonDeg) || lonDeg < -180 || lonDeg > 180) throw new Error("Invalid lonDeg");
  if (!Number.isFinite(tz) || tz < -12 || tz > 14) throw new Error("Invalid tz");
  return {
    markazName: String(input.markazName ?? input.name ?? "Custom"),
    latDeg,
    lonDeg,
    elevM: Number.isFinite(elevM) ? elevM : 10,
    tz,
  };
}

function parseDate(dateStr?: string) {
  if (dateStr && /^\d{4}-\d{2}-\d{2}$/.test(dateStr)) {
    const [y, m, d] = dateStr.split("-").map(Number);
    return { y, m, d, iso: dateStr };
  }
  const now = new Date();
  const y = now.getUTCFullYear();
  const m = now.getUTCMonth() + 1;
  const d = now.getUTCDate();
  return { y, m, d, iso: `${y}-${String(m).padStart(2, "0")}-${String(d).padStart(2, "0")}` };
}

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: CORS_HEADERS });

  try {
    const url = new URL(req.url);
    const body = req.method === "POST" ? await req.json().catch(() => ({})) : {};
    const action = String(
      url.searchParams.get("action") ?? body.action ?? "health",
    ).toLowerCase();

    const loc = parseLocation(
      body.location ?? (
        url.searchParams.has("lat") && url.searchParams.has("lon")
          ? {
              latDeg: url.searchParams.get("lat"),
              lonDeg: url.searchParams.get("lon"),
              elevM: url.searchParams.get("elev") ?? 10,
              tz: url.searchParams.get("tz") ?? 7,
              markazName: url.searchParams.get("name") ?? "Query",
            }
          : undefined
      ),
    );
    const dt = parseDate(String(body.date ?? url.searchParams.get("date") ?? ""));

    if (action === "health" || action === "contract") {
      return json({
        ok: true,
        service: "falak-engine",
        source_of_truth: "muhnashikhuddin-beep/v1.1-beta",
        region: "ap-southeast-1",
        actions: [
          "health",
          "contract",
          "prayer",
          "prayer_cache",
          "ijtima",
          "eclipse",
          "hijri",
          "qibla",
          "rashdul",
          "ledmu_bundle",
        ],
        defaults: UNIFIED_SETTINGS_DEFAULTS,
        agenda_categories: UNIFIED_AGENDA_CATEGORIES,
      });
    }

    if (action === "prayer") {
      return json({
        ok: true,
        data: computePrayerSchedule(dt.y, dt.m, dt.d, loc, body.prayer ?? body.opts ?? {}),
      });
    }

    if (action === "prayer_cache") {
      const days = Math.max(1, Math.min(62, Number(body.days ?? url.searchParams.get("days") ?? 31)));
      return json({
        ok: true,
        days,
        location: loc,
        cache: computePrayerCache31Days(dt.iso, loc, body.prayer ?? body.opts ?? {}, days),
      });
    }

    if (action === "hijri") {
      return json({
        ok: true,
        data: buildWismuHijriPayload(dt.y, dt.m, dt.d, loc, {
          calStandard: body.calStandard ?? url.searchParams.get("standard") ?? "meeus",
          mathlaMode: body.mathlaMode ?? url.searchParams.get("mathla") ?? "indonesia",
          imkanStd: body.imkanStd ?? url.searchParams.get("imkan") ?? "mabims",
          isbatFollow: Boolean(body.isbatFollow ?? false),
          isbatOverrides: body.isbatOverrides ?? {},
          hijriCorr: Number(body.hijriCorr ?? 0),
          prayer: body.prayer ?? {},
        }),
      });
    }

    if (action === "qibla") {
      return json({
        ok: true,
        location: loc,
        qibla: hfComputeQiblaObj(loc.latDeg, loc.lonDeg),
      });
    }

    if (action === "rashdul") {
      const year = Number(body.year ?? url.searchParams.get("year") ?? dt.y);
      return json({
        ok: true,
        location: loc,
        global: computeRashdulQiblatGlobal(year, loc.tz),
        daily: computeRashdulQiblatDaily(dt.y, dt.m, dt.d, loc),
      });
    }

    if (action === "ijtima") {
      const hy = Number(body.hijriYear ?? url.searchParams.get("hy") ?? 1447);
      const hm = Number(body.hijriMonth ?? url.searchParams.get("hm") ?? 9);
      const imkanStd = String(body.imkanStd ?? url.searchParams.get("imkan") ?? "mabims");
      setCoreState({
        calStandard: "meeus",
        mathlaMode: String(body.mathlaMode ?? "indonesia"),
        imkanStd,
        isbatFollow: false,
        location: loc,
      });
      const jdDay = Math.floor(calJdFromDate(dt.y, dt.m, dt.d, 12) + 0.5);
      const evaluation = meeusEvaluasiSoreHari(jdDay, hy, hm, loc.latDeg, loc.lonDeg, loc.elevM, loc.tz);
      const moonset = meeusMoonset(evaluation);
      const includeScan = Boolean(body.includeScan ?? url.searchParams.get("scan") === "1");
      const nationalScan = includeScan ? meeusNationalScan(jdDay, hy, hm, imkanStd) : null;
      return json({
        ok: true,
        date: dt.iso,
        hijri_target: { year: hy, month: hm },
        imkan_std: imkanStd,
        location: loc,
        evaluation,
        moonset,
        national_scan: nationalScan,
      });
    }

    if (action === "eclipse") {
      const year = Number(body.year ?? url.searchParams.get("year") ?? dt.y);
      const hy = Number(body.hijriYear ?? url.searchParams.get("hy") ?? 0);
      const hm = Number(body.hijriMonth ?? url.searchParams.get("hm") ?? 0);
      const eclipses = computeEclipsesWithStatus(year, loc);
      const taqribi = hy > 0 && hm >= 1 && hm <= 12
        ? {
            lunar: taq16Screen(hy, hm, "lunar"),
            solar: taq16Screen(hy, hm, "solar"),
          }
        : null;
      return json({
        ok: true,
        year,
        location: loc,
        count: eclipses.length,
        eclipses,
        taqribi_table_16: taqribi,
      });
    }

    if (action === "ledmu_bundle") {
      const prayerOpts = body.prayer ?? {};
      const capabilities = body.capabilities ?? { hisab_horizon_v2: true };
      const prayerToday = computePrayerSchedule(dt.y, dt.m, dt.d, loc, prayerOpts);
      const prayerCache = computePrayerCache31Days(dt.iso, loc, prayerOpts, 31);
      const hisabContract = buildWismuAutonomousHisabPayload(prayerOpts, capabilities);
      const hijriPayload = buildWismuHijriPayload(dt.y, dt.m, dt.d, loc, {
        calStandard: body.calStandard ?? "meeus",
        mathlaMode: body.mathlaMode ?? "indonesia",
        imkanStd: body.imkanStd ?? "mabims",
        isbatFollow: Boolean(body.isbatFollow ?? false),
        isbatOverrides: body.isbatOverrides ?? {},
        hijriCorr: Number(body.hijriCorr ?? 0),
        prayer: prayerOpts,
      });
      return json({
        ok: true,
        source: "falak-core-v1.1-beta",
        date: dt.iso,
        location: loc,
        set_wis_config: { hisab: hisabContract },
        set_prayer_schedule: {
          date: prayerToday.date,
          schedule_date: prayerToday.date,
          times: prayerToday.times,
          cache: prayerCache,
        },
        set_hijri_date: hijriPayload,
      });
    }

    return json({ ok: false, error: `Unknown action: ${action}` }, 400);
  } catch (err) {
    return json({ ok: false, error: err instanceof Error ? err.message : String(err) }, 400);
  }
});
