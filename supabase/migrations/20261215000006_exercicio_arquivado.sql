-- RF01: exercicio criado pela usuaria que ja foi usado em treino ou ficha nao pode ser apagado
-- (as series e a ficha apontam para ele). "Excluir" entao arquiva: sai das listas de escolha,
-- mas continua no historico, nos graficos e nos recordes.

alter table public.exercicio add column arquivado boolean not null default false;
