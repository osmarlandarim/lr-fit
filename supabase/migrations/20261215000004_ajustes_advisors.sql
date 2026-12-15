-- LR-FIT — ajustes apontados pelos advisors do Supabase

-- Seguranca: a funcao do trigger de cadastro nao deve ser chamada pela API (/rest/v1/rpc).
-- O trigger continua funcionando: o privilegio EXECUTE nao e verificado no disparo.
revoke execute on function public.criar_usuario_ao_cadastrar() from public, anon, authenticated;
revoke execute on function public.tocar_atualizado_em() from public, anon, authenticated;

-- Desempenho: indices para chaves estrangeiras sem cobertura.
create index foto_progresso_medida_idx       on public.foto_progresso (medida_corporal_id);
create index serie_exercicio_previsto_idx    on public.serie (exercicio_previsto_id);
create index sessao_academia_idx             on public.sessao (academia_id);
create index sessao_tipo_dia_idx             on public.sessao (tipo_dia_id);
create index sessao_treino_idx               on public.sessao (treino_id);
create index tipo_dia_usuario_idx            on public.tipo_dia (usuario_id);
create index treino_tipo_dia_idx             on public.treino (tipo_dia_id);
create index treino_exercicio_exercicio_idx  on public.treino_exercicio (exercicio_id);
