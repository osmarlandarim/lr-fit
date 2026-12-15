-- RF02 — Tipos de dia padrao para treino so de bracos ou so de biceps.
insert into public.tipo_dia (usuario_id, nome, cor, musculos)
select null, v.nome, v.cor, v.musculos::text[]
from (values
  ('Braços', '#F97316', '{biceps,triceps,antebracos}'),
  ('Bíceps', '#0EA5E9', '{biceps}')
) as v(nome, cor, musculos)
where not exists (select 1 from public.tipo_dia t where t.usuario_id is null and t.nome = v.nome);
