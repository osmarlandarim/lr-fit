-- Suplementos: o que a pessoa usa (ou o que o profissional prescreveu) e os dias em que tomou.
-- O app so registra; nao sugere produto, dose nem protocolo.

create table public.suplemento (
  id               uuid primary key default gen_random_uuid(),
  usuario_id       uuid not null references public.usuario (id) on delete cascade,
  nome             text not null check (length(trim(nome)) between 1 and 60),
  dose             numeric(7, 2) check (dose > 0),
  unidade          text not null default 'g' check (length(unidade) between 1 and 20),
  -- diario = todo dia; treino = so em dia de treino; dias = nos dias da semana escolhidos.
  frequencia       text not null default 'diario' check (frequencia in ('diario', 'treino', 'dias')),
  -- 1 = segunda ... 7 = domingo (so quando frequencia = 'dias').
  dias_semana      smallint[] not null default '{}',
  horario          time,
  lembrete         boolean not null default false,
  -- Pote: quantidade total na mesma unidade da dose e o dia em que foi aberto.
  quantidade_pote  numeric(8, 2) check (quantidade_pote > 0),
  pote_aberto_em   date,
  inicio           date not null default current_date,
  arquivado_em     date,
  criado_em        timestamptz not null default now()
);
create index suplemento_usuario_idx on public.suplemento (usuario_id);

create table public.suplemento_tomado (
  suplemento_id  uuid not null references public.suplemento (id) on delete cascade,
  usuario_id     uuid not null references public.usuario (id) on delete cascade,
  data           date not null,
  tomado_em      timestamptz not null default now(),
  primary key (suplemento_id, data)
);
create index suplemento_tomado_usuario_idx on public.suplemento_tomado (usuario_id, data desc);

alter table public.suplemento enable row level security;
alter table public.suplemento_tomado enable row level security;

create policy suplemento_proprio on public.suplemento
  for all to authenticated
  using (usuario_id = (select auth.uid()))
  with check (usuario_id = (select auth.uid()));

create policy suplemento_tomado_proprio on public.suplemento_tomado
  for all to authenticated
  using (usuario_id = (select auth.uid()))
  with check (
    usuario_id = (select auth.uid())
    and exists (select 1 from public.suplemento s where s.id = suplemento_id and s.usuario_id = (select auth.uid()))
  );

-- LGPD: a exportacao passa a incluir os suplementos e os dias em que foram tomados.
create or replace function public.exportar_meus_dados()
returns jsonb
language sql
stable
security invoker
set search_path = ''
as $$
  select jsonb_build_object(
    'gerado_em', now(),
    'conta', jsonb_build_object('id', auth.uid(), 'email', auth.jwt() ->> 'email'),
    'perfil', (select to_jsonb(u) from public.usuario u where u.id = auth.uid()),
    'acesso_app', (select to_jsonb(a) from public.acesso_app a where a.usuario_id = auth.uid()),
    'medidas', coalesce((select jsonb_agg(to_jsonb(m) order by m.data)
                         from public.medida_corporal m where m.usuario_id = auth.uid()), '[]'::jsonb),
    'fotos_progresso', coalesce((select jsonb_agg(to_jsonb(f))
                                 from public.foto_progresso f where f.usuario_id = auth.uid()), '[]'::jsonb),
    'exercicios_proprios', coalesce((select jsonb_agg(to_jsonb(e) order by e.nome)
                                     from public.exercicio e where e.usuario_id = auth.uid()), '[]'::jsonb),
    'tipos_dia_proprios', coalesce((select jsonb_agg(to_jsonb(t) order by t.nome)
                                    from public.tipo_dia t where t.usuario_id = auth.uid()), '[]'::jsonb),
    'apelidos_exercicio', coalesce((select jsonb_agg(to_jsonb(ap) order by ap.nome_chave)
                                    from public.apelido_exercicio ap where ap.usuario_id = auth.uid()), '[]'::jsonb),
    'fichas', coalesce((
      select jsonb_agg(to_jsonb(f) || jsonb_build_object('treinos', coalesce((
        select jsonb_agg(to_jsonb(t) || jsonb_build_object('exercicios', coalesce((
          select jsonb_agg(to_jsonb(te)) from public.treino_exercicio te where te.treino_id = t.id
        ), '[]'::jsonb)))
        from public.treino t where t.ficha_id = f.id
      ), '[]'::jsonb)))
      from public.ficha f where f.usuario_id = auth.uid()
    ), '[]'::jsonb),
    'sessoes', coalesce((
      select jsonb_agg(to_jsonb(s) || jsonb_build_object(
        'series', coalesce((select jsonb_agg(to_jsonb(x)) from public.serie x where x.sessao_id = s.id), '[]'::jsonb),
        'frequencia_cardiaca', coalesce((select jsonb_agg(to_jsonb(a)) from public.amostra_fc a where a.sessao_id = s.id), '[]'::jsonb)
      ) order by s.inicio)
      from public.sessao s where s.usuario_id = auth.uid()
    ), '[]'::jsonb),
    'academias', coalesce((
      select jsonb_agg(to_jsonb(a) || jsonb_build_object('horarios', coalesce((
        select jsonb_agg(to_jsonb(h)) from public.horario_academia h where h.academia_id = a.id
      ), '[]'::jsonb)))
      from public.academia a where a.usuario_id = auth.uid()
    ), '[]'::jsonb),
    'sensores_fc', coalesce((select jsonb_agg(to_jsonb(s)) from public.sensor_fc s where s.usuario_id = auth.uid()), '[]'::jsonb),
    'suplementos', coalesce((
      select jsonb_agg(to_jsonb(s) || jsonb_build_object('tomados', coalesce((
        select jsonb_agg(t.data order by t.data) from public.suplemento_tomado t where t.suplemento_id = s.id
      ), '[]'::jsonb)) order by s.nome)
      from public.suplemento s where s.usuario_id = auth.uid()
    ), '[]'::jsonb)
  );
$$;
