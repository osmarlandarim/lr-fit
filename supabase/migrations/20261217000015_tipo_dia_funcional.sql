alter table public.tipo_dia add column modalidade text not null default 'musculacao' check (modalidade in ('musculacao','funcional'));
insert into public.tipo_dia (usuario_id, nome, cor, musculos, modalidade)
select null, 'Funcional', '#0F766E', '{}', 'funcional'
where not exists (select 1 from public.tipo_dia where usuario_id is null and modalidade = 'funcional');
