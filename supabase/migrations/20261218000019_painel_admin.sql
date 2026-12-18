-- Painel do administrador: numeros de uso do app, sem peso, medidas, fotos, cargas nem fichas.

-- Quem e administrador. So muda pelo banco (SQL/painel do Supabase); o app nao le nem grava.
create table public.administrador (
  usuario_id uuid primary key references auth.users (id) on delete cascade,
  criado_em timestamptz not null default now()
);
alter table public.administrador enable row level security;
-- Sem politicas: nenhum acesso pela API.

-- Ultimo acesso e versao do app de cada pessoa (o app grava ao abrir).
create table public.acesso_app (
  usuario_id uuid primary key references auth.users (id) on delete cascade,
  versao text,
  ultimo_acesso timestamptz not null default now()
);
alter table public.acesso_app enable row level security;
create policy acesso_app_proprio on public.acesso_app
  for all to authenticated
  using (usuario_id = (select auth.uid()))
  with check (usuario_id = (select auth.uid()));

create or replace function public.registrar_acesso(p_versao text)
returns void
language sql
security invoker
set search_path = ''
as $$
  insert into public.acesso_app (usuario_id, versao, ultimo_acesso)
  values (auth.uid(), left(p_versao, 60), now())
  on conflict (usuario_id) do update set versao = excluded.versao, ultimo_acesso = excluded.ultimo_acesso;
$$;
revoke all on function public.registrar_acesso(text) from public, anon;
grant execute on function public.registrar_acesso(text) to authenticated;

create or replace function public.sou_administrador()
returns boolean
language sql
stable
security definer
set search_path = ''
as $$
  select exists (select 1 from public.administrador a where a.usuario_id = auth.uid());
$$;
revoke all on function public.sou_administrador() from public, anon;
grant execute on function public.sou_administrador() to authenticated;

-- Numeros do painel. Recusa quem nao e administrador.
create or replace function public.painel_admin()
returns jsonb
language plpgsql
stable
security definer
set search_path = ''
as $$
declare
  resultado jsonb;
begin
  if not exists (select 1 from public.administrador a where a.usuario_id = auth.uid()) then
    raise exception 'acesso negado' using errcode = '42501';
  end if;

  with feitas as (
    select s.usuario_id, s.inicio from public.sessao s where s.fim is not null
  )
  select jsonb_build_object(
    'gerado_em', now(),
    'usuarios', (select count(*) from auth.users),
    'ativos_7d', (select count(distinct f.usuario_id) from feitas f where f.inicio >= now() - interval '7 days'),
    'ativos_30d', (select count(distinct f.usuario_id) from feitas f where f.inicio >= now() - interval '30 days'),
    'treinos', (select count(*) from feitas),
    'treinos_30d', (select count(*) from feitas f where f.inicio >= now() - interval '30 days'),
    'treinos_com_fc', (select count(*) from public.sessao s where s.fim is not null and s.fonte_fc is not null),
    'treinos_abertos', (select count(*) from public.sessao s where s.fim is null and s.inicio < now() - interval '6 hours'),
    'por_semana', coalesce((
      select jsonb_agg(jsonb_build_object('semana', w.semana, 'treinos', w.n) order by w.semana)
      from (
        select g.semana::date as semana, (select count(*) from feitas f where date_trunc('week', f.inicio) = g.semana) as n
        from generate_series(date_trunc('week', now()) - interval '7 weeks', date_trunc('week', now()), interval '1 week') g(semana)
      ) w
    ), '[]'::jsonb),
    'versoes', coalesce((
      select jsonb_agg(jsonb_build_object('versao', v.versao, 'usuarios', v.n) order by v.n desc)
      from (select coalesce(a.versao, '?') as versao, count(*) as n from public.acesso_app a group by 1) v
    ), '[]'::jsonb),
    'lista', coalesce((
      select jsonb_agg(jsonb_build_object(
        'nome', u.nome,
        'email', au.email,
        'cadastro', au.created_at,
        'ultimo_acesso', greatest(a.ultimo_acesso, au.last_sign_in_at),
        'versao', a.versao,
        'treinos', (select count(*) from feitas f where f.usuario_id = au.id),
        'ultimo_treino', (select max(f.inicio) from feitas f where f.usuario_id = au.id)
      ) order by greatest(a.ultimo_acesso, au.last_sign_in_at) desc nulls last)
      from auth.users au
      left join public.usuario u on u.id = au.id
      left join public.acesso_app a on a.usuario_id = au.id
    ), '[]'::jsonb)
  ) into resultado;
  return resultado;
end;
$$;
revoke all on function public.painel_admin() from public, anon;
grant execute on function public.painel_admin() to authenticated;

-- LGPD: a exportacao passa a incluir o registro de acesso (versao e ultimo acesso).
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
    'sensores_fc', coalesce((select jsonb_agg(to_jsonb(s)) from public.sensor_fc s where s.usuario_id = auth.uid()), '[]'::jsonb)
  );
$$;
