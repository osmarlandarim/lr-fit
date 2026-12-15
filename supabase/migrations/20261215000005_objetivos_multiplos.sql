-- RF09: objetivo passa a aceitar mais de uma opcao (ex.: hipertrofia e emagrecimento).
-- A ordem da lista guarda a escolha; o primeiro e o objetivo principal quando um so for preciso.

alter table public.usuario
  add column objetivos text[] not null default '{}'
  constraint usuario_objetivos_validos
    check (objetivos <@ array['hipertrofia', 'emagrecimento', 'condicionamento']::text[]);

update public.usuario set objetivos = array[objetivo] where objetivo is not null;

alter table public.usuario drop column objetivo;
