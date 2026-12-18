-- Ciclo de treino: inicio (nulo = data em que a ficha foi criada) e duracao em semanas (opcional).
alter table public.ficha add column if not exists inicio date;
alter table public.ficha add column if not exists semanas smallint check (semanas between 1 and 52);
comment on column public.ficha.inicio is 'Inicio do ciclo de treino; nulo = data de criada_em';
comment on column public.ficha.semanas is 'Duracao do ciclo em semanas (opcional)';
