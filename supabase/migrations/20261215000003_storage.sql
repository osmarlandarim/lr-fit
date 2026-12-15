-- LR-FIT — buckets privados do Storage
-- Arquivos ficam em <bucket>/<id do usuario>/<arquivo>; cada usuario so acessa a propria pasta.

insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values
  ('fichas-pdf',      'fichas-pdf',      false, 20971520, array['application/pdf']),
  ('fotos-progresso', 'fotos-progresso', false, 10485760, array['image/jpeg', 'image/png', 'image/webp'])
on conflict (id) do nothing;

create policy arquivos_proprios_select on storage.objects
  for select to authenticated
  using (bucket_id in ('fichas-pdf', 'fotos-progresso')
         and (storage.foldername(name))[1] = (select auth.uid())::text);

create policy arquivos_proprios_insert on storage.objects
  for insert to authenticated
  with check (bucket_id in ('fichas-pdf', 'fotos-progresso')
              and (storage.foldername(name))[1] = (select auth.uid())::text);

create policy arquivos_proprios_update on storage.objects
  for update to authenticated
  using (bucket_id in ('fichas-pdf', 'fotos-progresso')
         and (storage.foldername(name))[1] = (select auth.uid())::text);

create policy arquivos_proprios_delete on storage.objects
  for delete to authenticated
  using (bucket_id in ('fichas-pdf', 'fotos-progresso')
         and (storage.foldername(name))[1] = (select auth.uid())::text);
