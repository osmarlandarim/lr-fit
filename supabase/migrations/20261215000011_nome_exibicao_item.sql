-- RF01 — Nome do exercicio como a treinadora escreveu na ficha (ex.: "Hip thrust máquina"),
-- mostrado no lugar do nome do catalogo. O exercicio continua ligado ao do catalogo, entao
-- evolucao e recordes seguem juntos entre ciclos. Nulo = usa o nome do exercicio.
alter table public.treino_exercicio
  add column nome_exibicao text check (nome_exibicao is null or char_length(nome_exibicao) between 1 and 80);
