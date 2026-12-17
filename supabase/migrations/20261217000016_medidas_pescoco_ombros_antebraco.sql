-- RF15 — Medidas novas: pescoço, ombros (circunferência na linha dos ombros) e antebraço.
alter table public.medida_corporal
  add column pescoco_cm   numeric(5, 1),
  add column ombros_cm    numeric(5, 1),
  add column antebraco_cm numeric(5, 1);
