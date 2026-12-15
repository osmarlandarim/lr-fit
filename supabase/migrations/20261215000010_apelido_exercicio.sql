-- RF01 — Importar ficha do PDF: lembra qual exercicio do app corresponde a cada nome usado
-- no PDF da treinadora ("Hip thrust máquina" -> Elevação pélvica), para o proximo ciclo.

create table public.apelido_exercicio (
  usuario_id   uuid not null default auth.uid() references public.usuario (id) on delete cascade,
  -- Nome do PDF normalizado (minusculas, sem acento, espacos simples).
  nome_chave   text not null check (char_length(nome_chave) between 1 and 200),
  exercicio_id uuid not null references public.exercicio (id) on delete cascade,
  atualizado_em timestamptz not null default now(),
  primary key (usuario_id, nome_chave)
);

create index apelido_exercicio_exercicio_idx on public.apelido_exercicio (exercicio_id);

alter table public.apelido_exercicio enable row level security;

-- So as proprias associacoes, e so para exercicios que a pessoa enxerga (catalogo ou proprios).
create policy apelido_exercicio_proprio on public.apelido_exercicio
  for all to authenticated
  using (usuario_id = (select auth.uid()))
  with check (
    usuario_id = (select auth.uid())
    and exists (select 1 from public.exercicio e where e.id = exercicio_id)
  );

-- Exportacao (LGPD) passa a incluir as associacoes.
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

revoke all on function public.exportar_meus_dados() from public, anon;
grant execute on function public.exportar_meus_dados() to authenticated;
