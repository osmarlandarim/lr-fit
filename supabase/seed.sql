-- LR-FIT — catalogo inicial (rodado por `supabase db reset`)
-- Musculos = regioes do mapa corporal (RF14). Exercicios com usuario_id nulo = catalogo do app.

insert into public.musculo (id, nome, regiao, vista) values
  ('peitoral',      'Peitoral',              'superiores', 'frente'),
  ('dorsais',       'Dorsais',               'superiores', 'costas'),
  ('trapezio',      'Trapézio',              'superiores', 'costas'),
  ('deltoides',     'Deltoides',             'superiores', 'frente'),
  ('biceps',        'Bíceps',                'superiores', 'frente'),
  ('triceps',       'Tríceps',               'superiores', 'costas'),
  ('antebracos',    'Antebraços',            'superiores', 'frente'),
  ('abdomen',       'Abdômen',               'core',       'frente'),
  ('obliquos',      'Oblíquos',              'core',       'frente'),
  ('lombar',        'Lombar',                'core',       'costas'),
  ('gluteos',       'Glúteos',               'inferiores', 'costas'),
  ('quadriceps',    'Quadríceps',            'inferiores', 'frente'),
  ('posteriores',   'Posteriores de coxa',   'inferiores', 'costas'),
  ('adutores',      'Adutores',              'inferiores', 'frente'),
  ('panturrilhas',  'Panturrilhas',          'inferiores', 'costas');

-- Tipos de dia padrao (RF02)
insert into public.tipo_dia (usuario_id, nome, cor, musculos) values
  (null, 'Costas e bíceps',          '#3B82F6', '{dorsais,trapezio,biceps,antebracos}'),
  (null, 'Peito e tríceps',          '#EF4444', '{peitoral,triceps,deltoides}'),
  (null, 'Pernas (quadríceps)',      '#22C55E', '{quadriceps,gluteos,adutores,panturrilhas}'),
  (null, 'Posterior e glúteos',      '#A855F7', '{posteriores,gluteos,lombar}'),
  (null, 'Ombros',                   '#F59E0B', '{deltoides,trapezio}'),
  (null, 'Superiores',               '#06B6D4', '{peitoral,dorsais,deltoides,biceps,triceps}'),
  (null, 'Inferiores',               '#84CC16', '{quadriceps,posteriores,gluteos,panturrilhas}'),
  (null, 'Corpo inteiro',            '#64748B', '{peitoral,dorsais,quadriceps,posteriores,deltoides}'),
  (null, 'Abdômen / core',           '#EC4899', '{abdomen,obliquos,lombar}');

-- Exercicios do catalogo
insert into public.exercicio (nome, sinonimos, musculo_principal_id, musculos_secundarios, equipamento, padrao_movimento, incremento_kg) values
  -- Peito
  ('Supino reto com barra',        '{supino reto,supino barra}',          'peitoral',    '{triceps,deltoides}',            'barra',         'empurrar_horizontal', 2.5),
  ('Supino reto com halteres',     '{supino halter}',                      'peitoral',    '{triceps,deltoides}',            'halter',        'empurrar_horizontal', 1.0),
  ('Supino inclinado com barra',   '{supino inclinado}',                   'peitoral',    '{deltoides,triceps}',            'barra',         'empurrar_horizontal', 2.5),
  ('Supino inclinado com halteres','{inclinado halter}',                   'peitoral',    '{deltoides,triceps}',            'halter',        'empurrar_horizontal', 1.0),
  ('Supino na máquina',            '{chest press,supino maquina}',         'peitoral',    '{triceps,deltoides}',            'maquina',       'empurrar_horizontal', 5.0),
  ('Crucifixo com halteres',       '{crucifixo reto}',                     'peitoral',    '{deltoides}',                    'halter',        'aducao_ombro',        1.0),
  ('Voador (peck deck)',           '{peck deck,voador peitoral}',          'peitoral',    '{deltoides}',                    'maquina',       'aducao_ombro',        5.0),
  ('Crossover no cabo',            '{crossover,cross over}',               'peitoral',    '{deltoides}',                    'cabo',          'aducao_ombro',        2.5),
  ('Flexão de braço',              '{flexao,push up}',                     'peitoral',    '{triceps,deltoides,abdomen}',    'peso_corporal', 'empurrar_horizontal', 0),
  -- Costas
  ('Puxada alta pegada aberta',    '{puxada frente,puxada aberta,pulldown}','dorsais',    '{biceps,deltoides}',             'maquina',       'puxar_vertical',      5.0),
  ('Puxada alta pegada fechada',   '{puxada triangulo,puxada fechada}',    'dorsais',     '{biceps}',                       'maquina',       'puxar_vertical',      5.0),
  ('Barra fixa',                   '{pull up,barra}',                      'dorsais',     '{biceps,antebracos}',            'peso_corporal', 'puxar_vertical',      0),
  ('Remada curvada com barra',     '{remada curvada}',                     'dorsais',     '{trapezio,biceps,lombar}',       'barra',         'puxar_horizontal',    2.5),
  ('Remada unilateral com halter', '{serrote,remada serrote}',             'dorsais',     '{trapezio,biceps}',              'halter',        'puxar_horizontal',    1.0),
  ('Remada baixa no cabo',         '{remada sentada,remada baixa}',        'dorsais',     '{trapezio,biceps}',              'cabo',          'puxar_horizontal',    5.0),
  ('Remada na máquina',            '{remada articulada}',                  'dorsais',     '{trapezio,biceps}',              'maquina',       'puxar_horizontal',    5.0),
  ('Pulldown com braços estendidos','{pullover no cabo}',                  'dorsais',     '{triceps}',                      'cabo',          'extensao_ombro',      2.5),
  ('Encolhimento com halteres',    '{encolhimento}',                       'trapezio',    '{antebracos}',                   'halter',        'elevacao_escapula',   2.0),
  -- Ombros
  ('Desenvolvimento com halteres', '{desenvolvimento,ombro halter}',       'deltoides',   '{triceps,trapezio}',             'halter',        'empurrar_vertical',   1.0),
  ('Desenvolvimento na máquina',   '{shoulder press}',                     'deltoides',   '{triceps}',                      'maquina',       'empurrar_vertical',   5.0),
  ('Elevação lateral',             '{elevacao lateral halter}',            'deltoides',   '{trapezio}',                     'halter',        'abducao_ombro',       1.0),
  ('Elevação frontal',             '{elevacao frontal}',                   'deltoides',   '{peitoral}',                     'halter',        'flexao_ombro',        1.0),
  ('Crucifixo invertido',          '{voador inverso,peck deck invertido}', 'deltoides',   '{trapezio,dorsais}',             'maquina',       'abducao_horizontal',  5.0),
  -- Biceps / triceps / antebraco
  ('Rosca direta com barra',       '{rosca direta}',                       'biceps',      '{antebracos}',                   'barra',         'flexao_cotovelo',     2.0),
  ('Rosca alternada com halteres', '{rosca alternada}',                    'biceps',      '{antebracos}',                   'halter',        'flexao_cotovelo',     1.0),
  ('Rosca martelo',                '{martelo}',                            'biceps',      '{antebracos}',                   'halter',        'flexao_cotovelo',     1.0),
  ('Rosca Scott',                  '{scott}',                              'biceps',      '{antebracos}',                   'maquina',       'flexao_cotovelo',     2.5),
  ('Rosca no cabo',                '{rosca polia}',                        'biceps',      '{antebracos}',                   'cabo',          'flexao_cotovelo',     2.5),
  ('Tríceps na polia (corda)',     '{triceps corda,triceps pulley}',       'triceps',     '{}',                             'cabo',          'extensao_cotovelo',   2.5),
  ('Tríceps testa',                '{testa}',                              'triceps',     '{}',                             'barra',         'extensao_cotovelo',   2.0),
  ('Tríceps francês',              '{frances}',                            'triceps',     '{}',                             'halter',        'extensao_cotovelo',   1.0),
  ('Mergulho no banco',            '{triceps banco,paralelas}',            'triceps',     '{peitoral,deltoides}',           'peso_corporal', 'empurrar_vertical',   0),
  ('Rosca de punho',               '{rosca punho}',                        'antebracos',  '{}',                             'barra',         'flexao_punho',        1.0),
  -- Pernas
  ('Agachamento livre',            '{agachamento,back squat}',             'quadriceps',  '{gluteos,posteriores,lombar,adutores}', 'barra',  'agachar',             2.5),
  ('Agachamento no Smith',         '{smith}',                              'quadriceps',  '{gluteos,posteriores}',          'maquina',       'agachar',             2.5),
  ('Leg press 45°',                '{leg press,leg 45}',                   'quadriceps',  '{gluteos,posteriores,adutores}', 'maquina',       'agachar',             10.0),
  ('Cadeira extensora',            '{extensora}',                          'quadriceps',  '{}',                             'maquina',       'extensao_joelho',     5.0),
  ('Afundo com halteres',          '{passada,afundo}',                     'quadriceps',  '{gluteos,posteriores,adutores}', 'halter',        'afundar',             1.0),
  ('Agachamento búlgaro',          '{bulgaro}',                            'quadriceps',  '{gluteos,posteriores}',          'halter',        'afundar',             1.0),
  ('Cadeira flexora',              '{flexora sentada}',                    'posteriores', '{panturrilhas}',                 'maquina',       'flexao_joelho',       5.0),
  ('Mesa flexora',                 '{flexora deitada}',                    'posteriores', '{panturrilhas}',                 'maquina',       'flexao_joelho',       5.0),
  ('Stiff com barra',              '{stiff,levantamento romeno}',          'posteriores', '{gluteos,lombar}',               'barra',         'dobrar_quadril',      2.5),
  ('Levantamento terra',           '{terra,deadlift}',                     'posteriores', '{gluteos,lombar,trapezio,quadriceps,antebracos}', 'barra', 'dobrar_quadril', 5.0),
  ('Elevação pélvica',             '{hip thrust,elevacao pelvica}',        'gluteos',     '{posteriores}',                  'barra',         'extensao_quadril',    5.0),
  ('Glúteo no cabo (coice)',       '{coice,kickback}',                     'gluteos',     '{posteriores}',                  'cabo',          'extensao_quadril',    2.5),
  ('Cadeira abdutora',             '{abdutora}',                           'gluteos',     '{}',                             'maquina',       'abducao_quadril',     5.0),
  ('Cadeira adutora',              '{adutora}',                            'adutores',    '{}',                             'maquina',       'aducao_quadril',      5.0),
  ('Panturrilha em pé',            '{gemeos em pe,panturrilha maquina}',   'panturrilhas','{}',                             'maquina',       'flexao_plantar',      5.0),
  ('Panturrilha sentado',          '{gemeos sentado,soleo}',               'panturrilhas','{}',                             'maquina',       'flexao_plantar',      5.0),
  -- Core
  ('Abdominal supra',              '{abdominal,crunch}',                   'abdomen',     '{}',                             'peso_corporal', 'flexao_tronco',       0),
  ('Abdominal infra',              '{elevacao de pernas}',                 'abdomen',     '{obliquos}',                     'peso_corporal', 'flexao_quadril',      0),
  ('Prancha',                      '{plank}',                              'abdomen',     '{obliquos,lombar,deltoides}',    'peso_corporal', 'estabilizacao',       0),
  ('Abdominal oblíquo',            '{obliquo,bicicleta}',                  'obliquos',    '{abdomen}',                      'peso_corporal', 'rotacao_tronco',      0),
  ('Extensão lombar no banco',     '{hiperextensao,banco romano}',         'lombar',      '{gluteos,posteriores}',          'peso_corporal', 'extensao_tronco',     0);
