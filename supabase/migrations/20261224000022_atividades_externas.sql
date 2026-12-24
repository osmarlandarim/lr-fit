-- Atividades feitas fora do app (pedal, corrida, caminhada...) importadas de arquivo .FIT.
-- Viram um treino finalizado com uma serie de cardio; a rota (GPS) nao sai do aparelho.

-- Frequencia cardiaca lida do arquivo.
alter table public.sessao drop constraint sessao_fonte_fc_check;
alter table public.sessao add constraint sessao_fonte_fc_check
  check (fonte_fc = any (array['cinta_ble', 'relogio_ble', 'galaxy_watch', 'health_connect', 'apple_saude', 'arquivo_fit']));

-- Pedal longo: ate 24 horas e 1000 km.
alter table public.serie drop constraint serie_duracao_s_check;
alter table public.serie add constraint serie_duracao_s_check
  check (duracao_s is null or duracao_s between 1 and 86400);
alter table public.serie drop constraint serie_distancia_km_check;
alter table public.serie add constraint serie_distancia_km_check
  check (distancia_km is null or (distancia_km >= 0 and distancia_km <= 1000));

-- Exercicios usados para cada esporte do arquivo (AtividadeExterna.nomeExercicio).
insert into public.exercicio (nome, sinonimos, musculo_principal_id, equipamento, padrao_movimento, incremento_kg, descricao, medida, modalidade)
select v.nome, v.sinonimos, 'cardio', 'outro', 'cardio', 0, v.descricao, 'tempo_distancia', 'cardio'
from (values
  ('Ciclismo (rua)', array['pedal', 'bike', 'bicicleta', 'mtb', 'speed'],
   'Pedal fora da academia. Pode ser importado do ciclocomputador ou do relógio pelo arquivo .FIT.'),
  ('Corrida (rua)', array['corrida', 'correr', 'run'],
   'Corrida fora da academia. Pode ser importada do relógio pelo arquivo .FIT.'),
  ('Caminhada (rua)', array['caminhada', 'caminhar', 'walk'],
   'Caminhada fora da academia. Pode ser importada do relógio pelo arquivo .FIT.'),
  ('Trilha', array['trilha', 'trekking', 'hiking'],
   'Trilha a pé. Pode ser importada do relógio pelo arquivo .FIT.'),
  ('Natação', array['natacao', 'nadar', 'piscina'],
   'Natação. Pode ser importada do relógio pelo arquivo .FIT.'),
  ('Atividade ao ar livre', array['atividade', 'outdoor'],
   'Outra atividade importada de arquivo .FIT.')
) as v(nome, sinonimos, descricao)
where not exists (select 1 from public.exercicio e where e.usuario_id is null and e.nome = v.nome);
