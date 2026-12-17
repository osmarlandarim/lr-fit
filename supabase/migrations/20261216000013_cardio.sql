-- Cardio: exercicios medidos por tempo (e distancia opcional), nao por carga x repeticoes.
alter table public.musculo drop constraint musculo_regiao_check;
alter table public.musculo add constraint musculo_regiao_check
  check (regiao = any (array['superiores', 'core', 'inferiores', 'cardio']));

insert into public.musculo (id, nome, regiao, vista) values ('cardio', 'Cardio', 'cardio', 'frente')
on conflict (id) do nothing;

alter table public.serie
  add column duracao_s integer check (duracao_s is null or duracao_s between 1 and 18000),
  add column distancia_km numeric(6, 2) check (distancia_km is null or (distancia_km >= 0 and distancia_km <= 300));

insert into public.exercicio (nome, sinonimos, musculo_principal_id, equipamento, padrao_movimento, incremento_kg, descricao)
select v.nome, v.sinonimos, 'cardio', v.equipamento, 'cardio', 0, v.descricao
from (values
  ('Esteira (caminhada)', array['esteira', 'caminhada'], 'maquina',
   'Passos firmes, tronco ereto e braços soltos. Use a inclinação para deixar mais intenso. Erro comum: segurar no apoio o tempo todo.'),
  ('Esteira (corrida)', array['esteira', 'corrida', 'correr'], 'maquina',
   'Pise com o meio do pé, passos curtos e ritmo constante. Erro comum: passadas longas demais, batendo o calcanhar.'),
  ('Bicicleta ergométrica', array['bike', 'bicicleta', 'spinning'], 'maquina',
   'Banco na altura do quadril: o joelho fica levemente dobrado com o pedal embaixo. Erro comum: banco baixo demais.'),
  ('Elíptico', array['eliptico', 'transport'], 'maquina',
   'Movimento contínuo, empurrando e puxando as alças junto com as pernas. Erro comum: apoiar o peso do corpo nas alças.'),
  ('Escada (simulador)', array['escada', 'stair', 'escalador'], 'maquina',
   'Degraus inteiros, tronco ereto e mãos só para equilíbrio. Erro comum: debruçar sobre o painel.'),
  ('Remo ergômetro', array['remo', 'remada ergometro'], 'maquina',
   'Empurre com as pernas, depois puxe com os braços; na volta, braços, tronco e pernas. Erro comum: puxar só com os braços.'),
  ('Pular corda', array['corda'], 'outro',
   'Saltos baixos na ponta dos pés, corda girada pelos punhos. Erro comum: saltar alto e girar com os ombros.')
) as v(nome, sinonimos, equipamento, descricao)
where not exists (select 1 from public.exercicio e where e.usuario_id is null and e.nome = v.nome);
