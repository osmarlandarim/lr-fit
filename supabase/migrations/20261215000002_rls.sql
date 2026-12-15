-- LR-FIT — Row Level Security
-- Cada usuario so acessa as proprias linhas. (select auth.uid()) e avaliado uma vez por consulta.

alter table public.usuario           enable row level security;
alter table public.medida_corporal   enable row level security;
alter table public.foto_progresso    enable row level security;
alter table public.musculo           enable row level security;
alter table public.exercicio         enable row level security;
alter table public.tipo_dia          enable row level security;
alter table public.ficha             enable row level security;
alter table public.treino            enable row level security;
alter table public.treino_exercicio  enable row level security;
alter table public.academia          enable row level security;
alter table public.horario_academia  enable row level security;
alter table public.sessao            enable row level security;
alter table public.serie             enable row level security;
alter table public.sensor_fc         enable row level security;
alter table public.amostra_fc        enable row level security;

-- Perfil: o proprio usuario le e atualiza (a linha e criada pelo trigger de cadastro).
create policy usuario_proprio_select on public.usuario
  for select to authenticated using (id = (select auth.uid()));
create policy usuario_proprio_update on public.usuario
  for update to authenticated using (id = (select auth.uid())) with check (id = (select auth.uid()));

-- Tabelas com usuario_id direto.
create policy medida_corporal_propria on public.medida_corporal
  for all to authenticated using (usuario_id = (select auth.uid())) with check (usuario_id = (select auth.uid()));
create policy foto_progresso_propria on public.foto_progresso
  for all to authenticated using (usuario_id = (select auth.uid())) with check (usuario_id = (select auth.uid()));
create policy ficha_propria on public.ficha
  for all to authenticated using (usuario_id = (select auth.uid())) with check (usuario_id = (select auth.uid()));
create policy academia_propria on public.academia
  for all to authenticated using (usuario_id = (select auth.uid())) with check (usuario_id = (select auth.uid()));
create policy sessao_propria on public.sessao
  for all to authenticated using (usuario_id = (select auth.uid())) with check (usuario_id = (select auth.uid()));
create policy sensor_fc_proprio on public.sensor_fc
  for all to authenticated using (usuario_id = (select auth.uid())) with check (usuario_id = (select auth.uid()));

-- Catalogo: musculos sao somente leitura.
create policy musculo_leitura on public.musculo
  for select to authenticated using (true);

-- Exercicios e tipos de dia: catalogo (usuario_id nulo) legivel por todos; os proprios, leitura e escrita.
create policy exercicio_leitura on public.exercicio
  for select to authenticated using (usuario_id is null or usuario_id = (select auth.uid()));
create policy exercicio_escrita on public.exercicio
  for insert to authenticated with check (usuario_id = (select auth.uid()));
create policy exercicio_alteracao on public.exercicio
  for update to authenticated using (usuario_id = (select auth.uid())) with check (usuario_id = (select auth.uid()));
create policy exercicio_exclusao on public.exercicio
  for delete to authenticated using (usuario_id = (select auth.uid()));

create policy tipo_dia_leitura on public.tipo_dia
  for select to authenticated using (usuario_id is null or usuario_id = (select auth.uid()));
create policy tipo_dia_escrita on public.tipo_dia
  for insert to authenticated with check (usuario_id = (select auth.uid()));
create policy tipo_dia_alteracao on public.tipo_dia
  for update to authenticated using (usuario_id = (select auth.uid())) with check (usuario_id = (select auth.uid()));
create policy tipo_dia_exclusao on public.tipo_dia
  for delete to authenticated using (usuario_id = (select auth.uid()));

-- Tabelas filhas: acesso pelo dono da linha pai.
create policy treino_pela_ficha on public.treino
  for all to authenticated
  using (exists (select 1 from public.ficha f where f.id = ficha_id and f.usuario_id = (select auth.uid())))
  with check (exists (select 1 from public.ficha f where f.id = ficha_id and f.usuario_id = (select auth.uid())));

create policy treino_exercicio_pelo_treino on public.treino_exercicio
  for all to authenticated
  using (exists (
    select 1 from public.treino t join public.ficha f on f.id = t.ficha_id
    where t.id = treino_id and f.usuario_id = (select auth.uid())))
  with check (exists (
    select 1 from public.treino t join public.ficha f on f.id = t.ficha_id
    where t.id = treino_id and f.usuario_id = (select auth.uid())));

create policy horario_pela_academia on public.horario_academia
  for all to authenticated
  using (exists (select 1 from public.academia a where a.id = academia_id and a.usuario_id = (select auth.uid())))
  with check (exists (select 1 from public.academia a where a.id = academia_id and a.usuario_id = (select auth.uid())));

create policy serie_pela_sessao on public.serie
  for all to authenticated
  using (exists (select 1 from public.sessao s where s.id = sessao_id and s.usuario_id = (select auth.uid())))
  with check (exists (select 1 from public.sessao s where s.id = sessao_id and s.usuario_id = (select auth.uid())));

create policy amostra_fc_pela_sessao on public.amostra_fc
  for all to authenticated
  using (exists (select 1 from public.sessao s where s.id = sessao_id and s.usuario_id = (select auth.uid())))
  with check (exists (select 1 from public.sessao s where s.id = sessao_id and s.usuario_id = (select auth.uid())));
