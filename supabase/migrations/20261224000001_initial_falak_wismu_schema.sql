-- Shared schema for Kalender Falak (v1.1-beta) & WISmu (LEDmu)
-- Applied to Supabase project: falak-wismu-core (hmolmmoqlzjjjrqhqsdx, ap-southeast-1)
-- Hybrid Offline-First Sync

create or replace function public.set_updated_at()
returns trigger
language plpgsql
set search_path = ''
as $$
begin
  new.updated_at := pg_catalog.now();
  return new;
end;
$$;

create table if not exists public.isbat_overrides (
  id bigint generated always as identity primary key,
  hijri_year integer not null check (hijri_year between 1300 and 2200),
  hijri_month integer not null check (hijri_month between 1 and 12),
  start_date date not null,
  source text not null default 'kemenag',
  note text,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  unique (hijri_year, hijri_month)
);

alter table public.isbat_overrides enable row level security;

create policy "isbat_overrides_read_all"
  on public.isbat_overrides
  for select
  to anon, authenticated
  using (true);

revoke insert, update, delete on public.isbat_overrides from anon, authenticated;
grant select on public.isbat_overrides to anon, authenticated;

create trigger trg_isbat_overrides_updated_at
  before update on public.isbat_overrides
  for each row execute function public.set_updated_at();

create table if not exists public.user_settings (
  user_id uuid primary key references auth.users (id) on delete cascade,
  cal_mode text not null default 'hijri' check (cal_mode in ('hijri', 'masehi')),
  cal_standard text not null default 'meeus' check (cal_standard in ('meeus', 'alanwar')),
  gerhana_method text not null default 'ephemeris' check (gerhana_method in ('ephemeris', 'qathi', 'taqribi')),
  mathla_mode text not null default 'indonesia' check (mathla_mode in ('indonesia', 'markaz')),
  imkan_std text not null default 'mabims' check (imkan_std in ('mabims', 'taqribi28')),
  isbat_follow boolean not null default true,
  hijri_corr integer not null default 0 check (hijri_corr between -2 and 2),
  jam_fmt text not null default 'lokal' check (jam_fmt in ('lokal', 'wis')),
  prevent_agenda_conflict boolean not null default true,
  location jsonb not null default '{"markazName":"Sarang (PP Al-Anwar)","latDeg":-6.733333333333333,"lonDeg":111.66666666666667,"elevM":10,"tz":7}'::jsonb,
  prayer_config jsonb not null default '{"decMode":"ephemeris","thul":[251,2,0],"irtifa":{"hMag":-1.2166666666666666,"hIsya":-18,"hSub":-19,"hDhu":4.5},"useIht":true,"ihtiyat":{"ihtSub":120,"ihtTer":-120,"ihtDhu":120,"ihtDzu":120,"ihtAsh":120,"ihtMag":120,"ihtIsy":120},"imsakBeforeSec":600}'::jsonb,
  appearance jsonb not null default '{}'::jsonb,
  updated_at timestamptz not null default now()
);

alter table public.user_settings enable row level security;

create policy "user_settings_select_own" on public.user_settings for select to authenticated using ((select auth.uid()) = user_id);
create policy "user_settings_insert_own" on public.user_settings for insert to authenticated with check ((select auth.uid()) = user_id);
create policy "user_settings_update_own" on public.user_settings for update to authenticated using ((select auth.uid()) = user_id) with check ((select auth.uid()) = user_id);
create policy "user_settings_delete_own" on public.user_settings for delete to authenticated using ((select auth.uid()) = user_id);

revoke all on public.user_settings from anon;
grant select, insert, update, delete on public.user_settings to authenticated;

create trigger trg_user_settings_updated_at
  before update on public.user_settings
  for each row execute function public.set_updated_at();

create table if not exists public.agendas (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references auth.users (id) on delete cascade,
  title text not null check (length(btrim(title)) > 0),
  notes text,
  category text not null default 'auto' check (category in ('auto','ibadah','pendidikan','pekerjaan','keluarga','kesehatan','sosial')),
  color_override text,
  start_at timestamptz not null,
  end_at timestamptz not null,
  is_all_day boolean not null default false,
  calendar_basis text not null default 'gregorian' check (calendar_basis in ('gregorian', 'hijri_ghurub')),
  recurrence_rule text,
  external_source text not null default 'local' check (external_source in ('local', 'android_cal', 'google')),
  external_event_id text,
  reminder_config jsonb not null default '{}'::jsonb,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  deleted_at timestamptz,
  check (end_at >= start_at)
);

create index if not exists idx_agendas_user_updated on public.agendas (user_id, updated_at desc);
create index if not exists idx_agendas_user_start on public.agendas (user_id, start_at) where deleted_at is null;
create index if not exists idx_agendas_external on public.agendas (user_id, external_source, external_event_id) where external_event_id is not null;

alter table public.agendas enable row level security;

create policy "agendas_select_own" on public.agendas for select to authenticated using ((select auth.uid()) = user_id);
create policy "agendas_insert_own" on public.agendas for insert to authenticated with check ((select auth.uid()) = user_id);
create policy "agendas_update_own" on public.agendas for update to authenticated using ((select auth.uid()) = user_id) with check ((select auth.uid()) = user_id);
create policy "agendas_delete_own" on public.agendas for delete to authenticated using ((select auth.uid()) = user_id);

revoke all on public.agendas from anon;
grant select, insert, update, delete on public.agendas to authenticated;

create trigger trg_agendas_updated_at
  before update on public.agendas
  for each row execute function public.set_updated_at();

create table if not exists public.annual_events (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references auth.users (id) on delete cascade,
  client_key text,
  title text not null check (length(btrim(title)) > 0),
  cal_type text not null default 'hijri' check (cal_type in ('hijri', 'masehi')),
  day_num integer not null check (day_num between 1 and 31),
  month_num integer not null check (month_num between 1 and 12),
  note text,
  enabled boolean not null default true,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  deleted_at timestamptz
);

create index if not exists idx_annual_events_user on public.annual_events (user_id, updated_at desc);

alter table public.annual_events enable row level security;

create policy "annual_events_select_own" on public.annual_events for select to authenticated using ((select auth.uid()) = user_id);
create policy "annual_events_insert_own" on public.annual_events for insert to authenticated with check ((select auth.uid()) = user_id);
create policy "annual_events_update_own" on public.annual_events for update to authenticated using ((select auth.uid()) = user_id) with check ((select auth.uid()) = user_id);
create policy "annual_events_delete_own" on public.annual_events for delete to authenticated using ((select auth.uid()) = user_id);

revoke all on public.annual_events from anon;
grant select, insert, update, delete on public.annual_events to authenticated;

create trigger trg_annual_events_updated_at
  before update on public.annual_events
  for each row execute function public.set_updated_at();

create table if not exists public.daily_alarms (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references auth.users (id) on delete cascade,
  label text not null,
  mode text not null default 'fixed' check (mode in ('fixed', 'wis', 'prayer_offset')),
  time_spec jsonb not null default '{}'::jsonb,
  enabled boolean not null default true,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  deleted_at timestamptz
);

create index if not exists idx_daily_alarms_user on public.daily_alarms (user_id);

alter table public.daily_alarms enable row level security;

create policy "daily_alarms_select_own" on public.daily_alarms for select to authenticated using ((select auth.uid()) = user_id);
create policy "daily_alarms_insert_own" on public.daily_alarms for insert to authenticated with check ((select auth.uid()) = user_id);
create policy "daily_alarms_update_own" on public.daily_alarms for update to authenticated using ((select auth.uid()) = user_id) with check ((select auth.uid()) = user_id);
create policy "daily_alarms_delete_own" on public.daily_alarms for delete to authenticated using ((select auth.uid()) = user_id);

revoke all on public.daily_alarms from anon;
grant select, insert, update, delete on public.daily_alarms to authenticated;

create trigger trg_daily_alarms_updated_at
  before update on public.daily_alarms
  for each row execute function public.set_updated_at();

create table if not exists public.markaz_presets (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references auth.users (id) on delete cascade,
  name text not null check (length(btrim(name)) > 0),
  lat_deg double precision not null check (lat_deg between -90 and 90),
  lon_deg double precision not null check (lon_deg between -180 and 180),
  elev_m double precision not null default 10 check (elev_m between -500 and 9000),
  tz integer not null default 7 check (tz between -12 and 14),
  province text,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create index if not exists idx_markaz_presets_user on public.markaz_presets (user_id);

alter table public.markaz_presets enable row level security;

create policy "markaz_presets_select_own" on public.markaz_presets for select to authenticated using ((select auth.uid()) = user_id);
create policy "markaz_presets_insert_own" on public.markaz_presets for insert to authenticated with check ((select auth.uid()) = user_id);
create policy "markaz_presets_update_own" on public.markaz_presets for update to authenticated using ((select auth.uid()) = user_id) with check ((select auth.uid()) = user_id);
create policy "markaz_presets_delete_own" on public.markaz_presets for delete to authenticated using ((select auth.uid()) = user_id);

revoke all on public.markaz_presets from anon;
grant select, insert, update, delete on public.markaz_presets to authenticated;

create trigger trg_markaz_presets_updated_at
  before update on public.markaz_presets
  for each row execute function public.set_updated_at();

create table if not exists public.device_sync_profiles (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references auth.users (id) on delete cascade,
  device_label text not null check (length(btrim(device_label)) > 0),
  location jsonb not null default '{}'::jsonb,
  hisab_profile jsonb not null default '{}'::jsonb,
  last_synced_at timestamptz,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create index if not exists idx_device_sync_profiles_user on public.device_sync_profiles (user_id);

alter table public.device_sync_profiles enable row level security;

create policy "device_sync_profiles_select_own" on public.device_sync_profiles for select to authenticated using ((select auth.uid()) = user_id);
create policy "device_sync_profiles_insert_own" on public.device_sync_profiles for insert to authenticated with check ((select auth.uid()) = user_id);
create policy "device_sync_profiles_update_own" on public.device_sync_profiles for update to authenticated using ((select auth.uid()) = user_id) with check ((select auth.uid()) = user_id);
create policy "device_sync_profiles_delete_own" on public.device_sync_profiles for delete to authenticated using ((select auth.uid()) = user_id);

revoke all on public.device_sync_profiles from anon;
grant select, insert, update, delete on public.device_sync_profiles to authenticated;

create trigger trg_device_sync_profiles_updated_at
  before update on public.device_sync_profiles
  for each row execute function public.set_updated_at();
