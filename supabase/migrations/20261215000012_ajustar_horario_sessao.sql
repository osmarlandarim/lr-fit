-- RF08 — Ajustar data, hora e duracao de um treino ja feito (ex.: treino de ontem registrado hoje).
-- As series (e as amostras de FC) andam junto com o inicio, para continuarem dentro do treino.
-- Security invoker: o RLS garante que so a dona altera.
create or replace function public.ajustar_horario_sessao(p_sessao uuid, p_inicio timestamptz, p_fim timestamptz)
returns void
language plpgsql
security invoker
set search_path = ''
as $$
declare
  v_inicio timestamptz;
begin
  if p_fim <= p_inicio or p_fim - p_inicio > interval '5 hours' then
    raise exception 'duracao invalida';
  end if;
  if p_fim > now() + interval '5 minutes' then
    raise exception 'treino no futuro';
  end if;

  select inicio into v_inicio from public.sessao where id = p_sessao;
  if not found then
    raise exception 'sessao nao encontrada';
  end if;

  update public.serie set feita_em = feita_em + (p_inicio - v_inicio) where sessao_id = p_sessao;
  update public.amostra_fc set momento = momento + (p_inicio - v_inicio) where sessao_id = p_sessao;
  update public.sessao set inicio = p_inicio, fim = p_fim where id = p_sessao;
end;
$$;

revoke all on function public.ajustar_horario_sessao(uuid, timestamptz, timestamptz) from public, anon;
grant execute on function public.ajustar_horario_sessao(uuid, timestamptz, timestamptz) to authenticated;
