-- LR-FIT — schema inicial (v1 + v1.1)
-- Espelha a secao "Modelo de dados" da spec.
-- Regra geral: cada linha pertence a um usuario (auth.users) e so ele a le e grava (RLS).
-- Catalogo (musculo e exercicios com usuario_id nulo) e legivel por todos os usuarios logados.

-- ---------------------------------------------------------------------------
-- Usuario e corpo
-- ---------------------------------------------------------------------------

create table public.usuario (
  id                     uuid primary key references auth.users (id) on delete cascade,
  nome                   text,
  nascimento             date,
  sexo                   text check (sexo in ('feminino', 'masculino', 'outro')),
  altura_cm              numeric(5, 1) check (altura_cm between 50 and 260),
  objetivo               text check (objetivo in ('hipertrofia', 'emagrecimento', 'condicionamento')),
  unidade                text not null default 'kg' check (unidade in ('kg', 'lb')),
  descanso_padrao_s      integer not null default 60 check (descanso_padrao_s between 0 and 900),
  meta_treinos_semana    smallint check (meta_treinos_semana between 1 and 14),
  modo_deteccao_chegada  text not null default 'desligada'
                         check (modo_deteccao_chegada in ('desligada', 'horario', 'localizacao_horario', 'localizacao')),
  fc_maxima              smallint check (fc_maxima between 100 and 240), -- nulo = estimada pela idade
  criado_em              timestamptz not null default now(),
  atualizado_em          timestamptz not null default now()
);

create table public.medida_corporal (
  id              uuid primary key default gen_random_uuid(),
  usuario_id      uuid not null references public.usuario (id) on delete cascade,
  data            date not null,
  peso_kg         numeric(5, 2) check (peso_kg between 20 and 400),
  gordura_pct     numeric(4, 1) check (gordura_pct between 2 and 70),
  braco_cm        numeric(5, 1),
  peito_cm        numeric(5, 1),
  cintura_cm      numeric(5, 1),
  quadril_cm      numeric(5, 1),
  coxa_cm         numeric(5, 1),
  panturrilha_cm  numeric(5, 1),
  criado_em       timestamptz not null default now()
);
create index medida_corporal_usuario_data_idx on public.medida_corporal (usuario_id, data desc);

-- v1.1 — fotos de progresso (arquivo no bucket privado "fotos-progresso"; nulo = so no aparelho)
create table public.foto_progresso (
  id                  uuid primary key default gen_random_uuid(),
  usuario_id          uuid not null references public.usuario (id) on delete cascade,
  data                date not null,
  angulo              text not null check (angulo in ('frente', 'lado', 'costas')),
  arquivo_path        text,
  medida_corporal_id  uuid references public.medida_corporal (id) on delete set null,
  criado_em           timestamptz not null default now()
);
create index foto_progresso_usuario_data_idx on public.foto_progresso (usuario_id, data desc);

-- ---------------------------------------------------------------------------
-- Catalogo: musculos e exercicios
-- ---------------------------------------------------------------------------

create table public.musculo (
  id                text primary key,          -- slug estavel, igual a regiao do SVG do mapa corporal (RF14)
  nome              text not null,
  regiao            text not null check (regiao in ('superiores', 'core', 'inferiores')),
  vista             text not null check (vista in ('frente', 'costas'))
);

create table public.exercicio (
  id                    uuid primary key default gen_random_uuid(),
  usuario_id            uuid references public.usuario (id) on delete cascade, -- nulo = catalogo do app
  nome                  text not null,
  sinonimos             text[] not null default '{}',
  musculo_principal_id  text not null references public.musculo (id),
  musculos_secundarios  text[] not null default '{}',
  equipamento           text not null check (equipamento in ('barra', 'halter', 'maquina', 'cabo', 'peso_corporal', 'kettlebell', 'outro')),
  padrao_movimento      text,
  incremento_kg         numeric(4, 2) not null default 2.5,
  criado_em             timestamptz not null default now()
);
create index exercicio_musculo_idx on public.exercicio (musculo_principal_id);
create index exercicio_usuario_idx on public.exercicio (usuario_id);
create unique index exercicio_catalogo_nome_uidx on public.exercicio (lower(nome)) where usuario_id is null;

-- ---------------------------------------------------------------------------
-- Fichas e treinos (prescricao da treinadora)
-- ---------------------------------------------------------------------------

create table public.tipo_dia (
  id          uuid primary key default gen_random_uuid(),
  usuario_id  uuid references public.usuario (id) on delete cascade, -- nulo = tipo padrao do app
  nome        text not null,
  cor         text not null default '#888888',
  musculos    text[] not null default '{}'
);

create table public.ficha (
  id               uuid primary key default gen_random_uuid(),
  usuario_id       uuid not null references public.usuario (id) on delete cascade,
  nome             text not null,
  origem           text not null check (origem in ('pdf', 'manual')),
  arquivo_pdf_path text,   -- bucket privado "fichas-pdf"
  ativa            boolean not null default true,
  criada_em        timestamptz not null default now()
);
create index ficha_usuario_idx on public.ficha (usuario_id);
-- Uma ficha ativa por usuario: importar outra arquiva a anterior (RF01).
create unique index ficha_ativa_uidx on public.ficha (usuario_id) where ativa;

create table public.treino (
  id           uuid primary key default gen_random_uuid(),
  ficha_id     uuid not null references public.ficha (id) on delete cascade,
  nome         text not null,               -- A, B, C...
  tipo_dia_id  uuid references public.tipo_dia (id) on delete set null,
  dias_semana  smallint[] not null default '{}', -- 1 = segunda ... 7 = domingo
  ordem        smallint not null default 0
);
create index treino_ficha_idx on public.treino (ficha_id);

create table public.treino_exercicio (
  id            uuid primary key default gen_random_uuid(),
  treino_id     uuid not null references public.treino (id) on delete cascade,
  exercicio_id  uuid not null references public.exercicio (id),
  ordem         smallint not null,
  series        smallint not null default 3,
  reps_alvo     text,                -- "10-12", "15", "ate a falha"
  carga_alvo_kg numeric(6, 2),
  descanso_s    integer,
  observacao    text
);
create index treino_exercicio_treino_idx on public.treino_exercicio (treino_id, ordem);

-- ---------------------------------------------------------------------------
-- Academias (RF11 / RF12)
-- ---------------------------------------------------------------------------

create table public.academia (
  id              uuid primary key default gen_random_uuid(),
  usuario_id      uuid not null references public.usuario (id) on delete cascade,
  nome            text not null,
  endereco        text,
  latitude        double precision check (latitude between -90 and 90),
  longitude       double precision check (longitude between -180 and 180),
  raio_m          smallint not null default 150 check (raio_m between 100 and 300),
  principal       boolean not null default false,
  deteccao_ativa  boolean not null default true,
  criado_em       timestamptz not null default now()
);
create index academia_usuario_idx on public.academia (usuario_id);
create unique index academia_principal_uidx on public.academia (usuario_id) where principal;

create table public.horario_academia (
  id           uuid primary key default gen_random_uuid(),
  academia_id  uuid not null references public.academia (id) on delete cascade,
  dia_semana   smallint not null check (dia_semana between 1 and 7),
  hora_inicio  time not null,
  hora_fim     time not null,
  check (hora_fim > hora_inicio)
);
create index horario_academia_academia_idx on public.horario_academia (academia_id);

-- ---------------------------------------------------------------------------
-- Execucao: sessoes e series
-- ---------------------------------------------------------------------------

create table public.sessao (
  id             uuid primary key default gen_random_uuid(),
  usuario_id     uuid not null references public.usuario (id) on delete cascade,
  treino_id      uuid references public.treino (id) on delete set null, -- nulo = sugestao por tipo de dia
  academia_id    uuid references public.academia (id) on delete set null,
  tipo_dia_id    uuid references public.tipo_dia (id) on delete set null,
  inicio         timestamptz not null,
  fim            timestamptz,
  origem_inicio  text not null default 'manual' check (origem_inicio in ('manual', 'lembrete', 'chegada')),
  fonte_fc       text check (fonte_fc in ('cinta_ble', 'relogio_ble', 'galaxy_watch', 'health_connect', 'apple_saude')),
  fc_media       smallint,
  fc_max         smallint,
  calorias       integer,
  strava_id      bigint,
  criado_em      timestamptz not null default now(),
  check (fim is null or fim >= inicio)
);
create index sessao_usuario_inicio_idx on public.sessao (usuario_id, inicio desc);

create table public.serie (
  id                     uuid primary key default gen_random_uuid(),
  sessao_id              uuid not null references public.sessao (id) on delete cascade,
  exercicio_id           uuid not null references public.exercicio (id),
  exercicio_previsto_id  uuid references public.exercicio (id), -- preenchido quando houve troca (RF03)
  numero                 smallint not null,
  peso_kg                numeric(6, 2) not null check (peso_kg >= 0),
  reps                   smallint not null check (reps >= 0),
  feita_em               timestamptz not null,
  recorde                boolean not null default false
);
create index serie_sessao_idx on public.serie (sessao_id);
create index serie_exercicio_idx on public.serie (exercicio_id, feita_em desc);

-- ---------------------------------------------------------------------------
-- Frequencia cardiaca (RF13, v1.1)
-- ---------------------------------------------------------------------------

create table public.sensor_fc (
  id            uuid primary key default gen_random_uuid(),
  usuario_id    uuid not null references public.usuario (id) on delete cascade,
  tipo          text not null check (tipo in ('cinta_ble', 'relogio_ble', 'galaxy_watch', 'health_connect', 'apple_saude')),
  nome          text,
  endereco_ble  text,
  preferido     boolean not null default false
);
create index sensor_fc_usuario_idx on public.sensor_fc (usuario_id);

create table public.amostra_fc (
  sessao_id  uuid not null references public.sessao (id) on delete cascade,
  momento    timestamptz not null,
  bpm        smallint not null check (bpm between 25 and 250),
  primary key (sessao_id, momento)
);

-- ---------------------------------------------------------------------------
-- Cadastro automatico do perfil ao criar a conta (e-mail ou Google)
-- ---------------------------------------------------------------------------

create function public.criar_usuario_ao_cadastrar()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
  insert into public.usuario (id, nome)
  values (new.id, coalesce(new.raw_user_meta_data ->> 'full_name', new.raw_user_meta_data ->> 'name'));
  return new;
end;
$$;

create trigger ao_criar_auth_user
  after insert on auth.users
  for each row execute function public.criar_usuario_ao_cadastrar();

create function public.tocar_atualizado_em()
returns trigger
language plpgsql
set search_path = ''
as $$
begin
  new.atualizado_em := now();
  return new;
end;
$$;

create trigger usuario_atualizado_em
  before update on public.usuario
  for each row execute function public.tocar_atualizado_em();
