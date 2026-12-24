-- Align agendas.category CHECK constraint with exact v1.1-beta CAL_AGENDA_CATEGORIES keys
alter table public.agendas drop constraint if exists agendas_category_check;
alter table public.agendas add constraint agendas_category_check
  check (category in (
    'auto',
    'cat_ibadah', 'cat_pendidikan', 'cat_pekerjaan', 'cat_keluarga', 'cat_kesehatan', 'cat_sosial',
    'ibadah', 'pendidikan', 'pekerjaan', 'keluarga', 'kesehatan', 'sosial'
  ));
