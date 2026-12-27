create policy "Users read own files" on storage.objects for select to authenticated
    using (bucket_id in ('photos', 'avatars')
           and (storage.foldername(name))[1] = (select auth.uid()::text));
