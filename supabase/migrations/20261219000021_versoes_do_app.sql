-- Versoes do app para os testadores (distribuicao fora da loja).
--
-- Cada APK publicado ganha uma linha aqui, gravada pelo script scripts/publicar-apk.ps1
-- com a chave secreta (service_role). Ao abrir, o app pergunta a ultima_versao se ha um
-- versionCode maior que o instalado; se houver, baixa o APK do bucket "apk", confere o
-- SHA-256 e abre o instalador do Android.
--   obrigatoria = true: a versao instalada deixou de funcionar com o servidor
--                       (a pessoa so tem a opcao de atualizar).
--   publicada = false:  tira uma versao com problema da oferta (o Android nao volta
--                       versao: para corrigir, publique outra com versionCode maior).

create table public.versao_app (
  id          bigint generated always as identity primary key,
  plataforma  text   not null default 'android' check (plataforma in ('android')),
  codigo      int    not null check (codigo > 0),
  nome        text   not null check (char_length(nome) between 1 and 30),
  -- So o nome do arquivo dentro do bucket "apk"; o app monta a URL com o proprio Supabase.
  arquivo     text   not null check (arquivo ~ '^[A-Za-z0-9._-]+\.apk$'),
  sha256      text   not null check (sha256 ~ '^[0-9a-f]{64}$'),
  tamanho     bigint not null check (tamanho > 0),
  notas       text   check (char_length(notas) <= 500),
  obrigatoria boolean not null default false,
  publicada   boolean not null default true,
  criado_em   timestamptz not null default now(),
  unique (plataforma, codigo)
);
alter table public.versao_app enable row level security;

-- Leitura publica das versoes publicadas (o app checa antes do login tambem,
-- para uma versao com login quebrado ainda conseguir se atualizar).
create policy versao_app_leitura on public.versao_app
  for select to anon, authenticated
  using (publicada);
revoke all on public.versao_app from anon, authenticated;
grant select on public.versao_app to anon, authenticated;
-- Escrita so pela service_role (script de publicacao).

-- A mais nova acima da instalada; obrigatoria se alguma acima da instalada for.
create or replace function public.ultima_versao(p_plataforma text, p_instalada int)
returns table (codigo int, nome text, arquivo text, sha256 text, tamanho bigint, notas text, obrigatoria boolean)
language sql
stable
security invoker
set search_path = ''
as $$
  select v.codigo, v.nome, v.arquivo, v.sha256, v.tamanho, v.notas,
         exists (select 1 from public.versao_app x
                  where x.plataforma = p_plataforma and x.publicada
                    and x.codigo > p_instalada and x.obrigatoria)
    from public.versao_app v
   where v.plataforma = p_plataforma and v.publicada and v.codigo > p_instalada
   order by v.codigo desc
   limit 1;
$$;
revoke all on function public.ultima_versao(text, int) from public;
grant execute on function public.ultima_versao(text, int) to anon, authenticated;

-- Onde ficam os APKs. Publico para leitura (o link vai no WhatsApp para a primeira
-- instalacao); sem policies de escrita, entao so a service_role envia arquivos.
-- 50 MB e o limite por arquivo do plano gratuito.
insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values ('apk', 'apk', true, 52428800,
        array['application/vnd.android.package-archive', 'application/octet-stream'])
on conflict (id) do update
  set public = excluded.public,
      file_size_limit = excluded.file_size_limit,
      allowed_mime_types = excluded.allowed_mime_types;

