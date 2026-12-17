-- Funcional: cada exercicio diz como e medido e a que modalidade pertence.
alter table public.exercicio
  add column medida text not null default 'carga_reps'
    check (medida in ('carga_reps', 'reps', 'tempo', 'tempo_distancia')),
  add column modalidade text not null default 'musculacao'
    check (modalidade in ('musculacao', 'cardio', 'funcional'));

update public.exercicio set medida = 'tempo_distancia', modalidade = 'cardio'
where musculo_principal_id = 'cardio';

-- Do catalogo e nunca usados: passam a ser medidos do jeito certo.
update public.exercicio set medida = 'tempo', modalidade = 'funcional', incremento_kg = 0
where usuario_id is null and nome = 'Prancha';
update public.exercicio set medida = 'reps', modalidade = 'funcional', incremento_kg = 0
where usuario_id is null and nome = 'Flexão de braço';

insert into public.exercicio
  (nome, sinonimos, musculo_principal_id, musculos_secundarios, equipamento, padrao_movimento, incremento_kg, medida, modalidade, descricao)
select v.nome, v.sinonimos, v.musculo, v.secundarios, v.equipamento, 'funcional', v.incremento, v.medida, 'funcional', v.descricao
from (values
  ('Burpee', array['burpe'], 'quadriceps', array['peitoral', 'deltoides', 'abdomen'], 'peso_corporal', 0, 'reps',
   'Agache, apoie as mãos, jogue as pernas para trás, faça a flexão, volte e salte com os braços para cima. Erro comum: deixar o quadril cair na prancha.'),
  ('Polichinelo', array['jumping jack'], 'panturrilhas', array['deltoides', 'quadriceps'], 'peso_corporal', 0, 'reps',
   'Salte abrindo pernas e braços ao mesmo tempo e volte fechando. Erro comum: pousar com os joelhos travados.'),
  ('Mountain climber', array['escalador', 'alpinista'], 'abdomen', array['quadriceps', 'deltoides'], 'peso_corporal', 0, 'tempo',
   'Em prancha alta, traga os joelhos ao peito alternando, em ritmo rápido. Erro comum: subir o quadril.'),
  ('Prancha lateral', array['prancha de lado'], 'obliquos', array['abdomen', 'gluteos'], 'peso_corporal', 0, 'tempo',
   'Apoio no antebraço e na lateral do pé, corpo em linha reta. Erro comum: deixar o quadril cair.'),
  ('Agachamento com salto', array['jump squat', 'agachamento saltado'], 'quadriceps', array['gluteos', 'panturrilhas'], 'peso_corporal', 0, 'reps',
   'Agache até a coxa ficar paralela e salte; pouse macio e já desça para o próximo. Erro comum: joelhos para dentro no pouso.'),
  ('Afundo alternado', array['passada', 'lunge'], 'quadriceps', array['gluteos'], 'peso_corporal', 0, 'reps',
   'Passo à frente, desça até os dois joelhos ficarem em 90° e volte; alterne as pernas. Erro comum: joelho da frente passar muito da ponta do pé.'),
  ('Salto na caixa', array['box jump', 'caixote'], 'quadriceps', array['gluteos', 'panturrilhas'], 'peso_corporal', 0, 'reps',
   'Salte com os dois pés para cima da caixa, fique em pé e desça com cuidado. Erro comum: descer saltando de costas.'),
  ('Corda naval', array['battle rope', 'cordas'], 'deltoides', array['antebracos', 'abdomen'], 'outro', 0, 'tempo',
   'Semi-agachado, faça ondas alternando os braços sem parar. Erro comum: ficar com as pernas esticadas.'),
  ('Kettlebell swing', array['swing', 'kettlebell'], 'gluteos', array['posteriores', 'lombar'], 'kettlebell', 4, 'carga_reps',
   'Leve o kettlebell entre as pernas dobrando o quadril e projete para a frente até a altura do peito com o quadril. Erro comum: levantar com os braços.'),
  ('Agachamento goblet', array['goblet squat', 'goblet'], 'quadriceps', array['gluteos', 'abdomen'], 'kettlebell', 2, 'carga_reps',
   'Peso junto ao peito, agache com o tronco ereto e os cotovelos entre os joelhos. Erro comum: tirar os calcanhares do chão.'),
  ('Thruster', array['agachamento com desenvolvimento'], 'quadriceps', array['deltoides', 'gluteos'], 'halter', 2, 'carga_reps',
   'Halteres nos ombros: agache e, ao subir, empurre os pesos acima da cabeça num só movimento. Erro comum: parar entre o agachamento e o empurrão.'),
  ('Wall ball', array['bola na parede', 'medicine ball'], 'quadriceps', array['deltoides', 'gluteos'], 'outro', 1, 'carga_reps',
   'Agache segurando a bola e, ao subir, arremesse num alvo na parede; pegue e já desça. Erro comum: arremessar só com os braços.'),
  ('Slam ball', array['arremesso de bola', 'bola no chao'], 'abdomen', array['dorsais', 'deltoides'], 'outro', 1, 'carga_reps',
   'Leve a bola acima da cabeça e arremesse com força no chão, dobrando o quadril. Erro comum: arredondar as costas para pegar a bola.'),
  ('Caminhada do fazendeiro', array['farmer walk', 'farmer'], 'antebracos', array['trapezio', 'abdomen'], 'halter', 2, 'tempo',
   'Segure um peso pesado em cada mão e caminhe com o tronco firme e ombros para trás. Erro comum: inclinar o corpo para um lado.'),
  ('Abdominal remador', array['canivete', 'v-up'], 'abdomen', array[]::text[], 'peso_corporal', 0, 'reps',
   'Deitado, suba tronco e pernas ao mesmo tempo abraçando os joelhos e volte estendendo. Erro comum: usar impulso do pescoço.')
) as v(nome, sinonimos, musculo, secundarios, equipamento, incremento, medida, descricao)
where not exists (select 1 from public.exercicio e where e.usuario_id is null and e.nome = v.nome);
