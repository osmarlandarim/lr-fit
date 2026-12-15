-- RF10 / LGPD — Exportar os proprios dados e excluir a propria conta.

-- Todos os dados da pessoa logada em um JSON. Security invoker: o RLS garante que so
-- saem as linhas dela.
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

-- Apaga a conta da pessoa logada. O cascade de auth.users -> public.usuario remove
-- ficha, treinos, sessoes, series, medidas, exercicios e tipos proprios, academias e FC.
-- Os arquivos do Storage sao apagados antes pelo app (o Storage nao aceita DELETE direto).
create or replace function public.excluir_minha_conta()
returns void
language plpgsql
security definer
set search_path = ''
as $$
begin
  if auth.uid() is null then
    raise exception 'nao autenticado';
  end if;
  delete from auth.users where id = auth.uid();
end;
$$;

revoke all on function public.excluir_minha_conta() from public, anon;
grant execute on function public.excluir_minha_conta() to authenticated;
