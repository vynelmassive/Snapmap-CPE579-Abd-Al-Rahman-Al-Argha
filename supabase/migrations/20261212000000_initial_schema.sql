create extension if not exists postgis with schema extensions;
create extension if not exists pg_trgm with schema extensions;

create table public.profiles (
    id           uuid primary key references auth.users (id) on delete cascade,
    display_name text not null check (char_length(trim(display_name)) between 1 and 40),
    bio          text check (bio is null or char_length(bio) <= 300),
    avatar_path  text,
    onboarded    boolean not null default false,
    created_at   timestamptz not null default now()
);

create table public.categories (
    id         smallint generated always as identity primary key,
    name       text not null unique check (char_length(name) between 2 and 30),
    sort_order smallint not null default 0
);

create table public.pois (
    id          uuid primary key default gen_random_uuid(),
    title       text not null check (char_length(trim(title)) between 3 and 80),
    description text check (description is null or char_length(description) <= 1000),
    category_id smallint not null references public.categories (id),
    location    extensions.geography(Point, 4326) not null,
    created_by  uuid default auth.uid() references public.profiles (id) on delete set null,
    created_at  timestamptz not null default now(),
    constraint pois_valid_coordinates check (
        extensions.st_y(location::extensions.geometry) between -90 and 90
        and extensions.st_x(location::extensions.geometry) between -180 and 180
    )
);
create index pois_location_geog_idx on public.pois using gist (location);
create index pois_location_geom_idx on public.pois using gist ((location::extensions.geometry));
create index pois_title_trgm_idx on public.pois using gin (title extensions.gin_trgm_ops);
create index pois_category_idx on public.pois (category_id);

create table public.posts (
    id         uuid primary key default gen_random_uuid(),
    poi_id     uuid not null references public.pois (id) on delete cascade,
    user_id    uuid not null default auth.uid() references public.profiles (id) on delete cascade,
    caption    text check (caption is null or char_length(caption) <= 500),
    created_at timestamptz not null default now()
);
create index posts_poi_idx on public.posts (poi_id, created_at desc);
create index posts_user_idx on public.posts (user_id, created_at desc);

create table public.photos (
    id           uuid primary key default gen_random_uuid(),
    post_id      uuid not null references public.posts (id) on delete cascade,
    storage_path text not null unique,
    width        int check (width > 0),
    height       int check (height > 0),
    position     smallint not null default 0,
    created_at   timestamptz not null default now()
);
create index photos_post_idx on public.photos (post_id, position);

create table public.reports (
    id          uuid primary key default gen_random_uuid(),
    reporter_id uuid not null default auth.uid() references public.profiles (id) on delete cascade,
    poi_id      uuid references public.pois (id) on delete cascade,
    post_id     uuid references public.posts (id) on delete cascade,
    reason      text not null check (char_length(trim(reason)) between 3 and 500),
    created_at  timestamptz not null default now(),
    constraint reports_one_target check (num_nonnulls(poi_id, post_id) = 1)
);

create or replace function public.handle_new_user()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
    insert into public.profiles (id, display_name)
    values (
        new.id,
        left(coalesce(
            nullif(trim(new.raw_user_meta_data ->> 'display_name'), ''),
            split_part(new.email, '@', 1),
            'Snapmapper'
        ), 40)
    );
    return new;
end;
$$;

create trigger on_auth_user_created
    after insert on auth.users
    for each row execute function public.handle_new_user();

create view public.poi_summaries
with (security_invoker = true) as
select
    p.id,
    p.title,
    p.description,
    p.category_id,
    c.name                                   as category_name,
    extensions.st_y(p.location::extensions.geometry) as lat,
    extensions.st_x(p.location::extensions.geometry) as lng,
    p.location,
    p.created_by,
    pr.display_name                          as creator_name,
    s.photo_count,
    s.cover_path,
    p.created_at
from public.pois p
join public.categories c on c.id = p.category_id
left join public.profiles pr on pr.id = p.created_by
left join lateral (
    select
        count(ph.id) as photo_count,
        (array_agg(ph.storage_path order by po.created_at desc, ph.position))[1] as cover_path
    from public.posts po
    join public.photos ph on ph.post_id = po.id
    where po.poi_id = p.id
) s on true;

create or replace function public.get_pois_with_coords(
    min_lat       double precision,
    min_lng       double precision,
    max_lat       double precision,
    max_lng       double precision,
    p_category_id integer default null,
    max_results   integer default 500
)
returns table (
    id uuid, title text, description text, category_id smallint, category_name text,
    lat double precision, lng double precision, created_by uuid, creator_name text,
    photo_count bigint, cover_path text, created_at timestamptz, distance_m double precision
)
language sql
stable
set search_path = public, extensions
as $$
    select s.id, s.title, s.description, s.category_id, s.category_name,
           s.lat, s.lng, s.created_by, s.creator_name,
           s.photo_count, s.cover_path, s.created_at, null::double precision
    from public.poi_summaries s
    where (p_category_id is null or s.category_id = p_category_id)
      and case
            when min_lng <= max_lng then
                s.location::geometry && st_makeenvelope(min_lng, min_lat, max_lng, max_lat, 4326)
            else
                s.location::geometry && st_makeenvelope(min_lng, min_lat, 180, max_lat, 4326)
                or s.location::geometry && st_makeenvelope(-180, min_lat, max_lng, max_lat, 4326)
          end
    order by s.created_at desc
    limit least(greatest(max_results, 1), 1000);
$$;

create or replace function public.nearby_pois(
    user_lat      double precision,
    user_lng      double precision,
    radius_m      double precision default 25000,
    p_category_id integer default null,
    max_results   integer default 100
)
returns table (
    id uuid, title text, description text, category_id smallint, category_name text,
    lat double precision, lng double precision, created_by uuid, creator_name text,
    photo_count bigint, cover_path text, created_at timestamptz, distance_m double precision
)
language sql
stable
set search_path = public, extensions
as $$
    with origin as (
        select st_setsrid(st_makepoint(user_lng, user_lat), 4326)::geography as g
    )
    select s.id, s.title, s.description, s.category_id, s.category_name,
           s.lat, s.lng, s.created_by, s.creator_name,
           s.photo_count, s.cover_path, s.created_at,
           st_distance(s.location, o.g) as distance_m
    from public.poi_summaries s, origin o
    where st_dwithin(s.location, o.g, least(greatest(radius_m, 1), 500000))
      and (p_category_id is null or s.category_id = p_category_id)
    order by st_distance(s.location, o.g)
    limit least(greatest(max_results, 1), 500);
$$;

create or replace function public.search_pois_by_title(
    search_query  text,
    p_category_id integer default null,
    user_lat      double precision default null,
    user_lng      double precision default null,
    max_results   integer default 50
)
returns table (
    id uuid, title text, description text, category_id smallint, category_name text,
    lat double precision, lng double precision, created_by uuid, creator_name text,
    photo_count bigint, cover_path text, created_at timestamptz, distance_m double precision
)
language sql
stable
set search_path = public, extensions
as $$
    with q as (
        select trim(search_query) as raw,
               replace(replace(replace(trim(search_query), '\', '\\'), '%', '\%'), '_', '\_') as escaped
    ),
    origin as (
        select case when user_lat is not null and user_lng is not null
                    then st_setsrid(st_makepoint(user_lng, user_lat), 4326)::geography
               end as g
    )
    select s.id, s.title, s.description, s.category_id, s.category_name,
           s.lat, s.lng, s.created_by, s.creator_name,
           s.photo_count, s.cover_path, s.created_at,
           case when o.g is not null then st_distance(s.location, o.g) end as distance_m
    from public.poi_summaries s, q, origin o
    where char_length(q.raw) >= 1
      and (p_category_id is null or s.category_id = p_category_id)
      and (s.title ilike '%' || q.escaped || '%' or similarity(s.title, q.raw) > 0.3)
    order by (s.title ilike q.escaped || '%') desc,
             similarity(s.title, q.raw) desc,
             distance_m asc nulls last
    limit least(greatest(max_results, 1), 200);
$$;

create or replace function public.create_poi(
    p_title       text,
    p_description text,
    p_category_id integer,
    p_lat         double precision,
    p_lng         double precision
)
returns uuid
language plpgsql
set search_path = public, extensions
as $$
declare
    new_id uuid;
begin
    if auth.uid() is null then
        raise exception 'You must be logged in' using errcode = '42501';
    end if;
    if p_lat is null or p_lng is null
       or p_lat not between -90 and 90 or p_lng not between -180 and 180 then
        raise exception 'Invalid coordinates' using errcode = '22023';
    end if;

    insert into public.pois (title, description, category_id, location, created_by)
    values (
        trim(p_title),
        nullif(trim(p_description), ''),
        p_category_id,
        st_setsrid(st_makepoint(p_lng, p_lat), 4326)::geography,
        auth.uid()
    )
    returning id into new_id;

    return new_id;
end;
$$;

create or replace function public.create_post(
    p_poi_id  uuid,
    p_caption text,
    p_photos  jsonb
)
returns uuid
language plpgsql
set search_path = public
as $$
declare
    new_id uuid;
begin
    if auth.uid() is null then
        raise exception 'You must be logged in' using errcode = '42501';
    end if;
    if p_photos is null or jsonb_typeof(p_photos) <> 'array'
       or jsonb_array_length(p_photos) not between 1 and 10 then
        raise exception 'A post needs 1 to 10 photos' using errcode = '22023';
    end if;
    if exists (
        select 1 from jsonb_array_elements(p_photos) e
        where coalesce(e ->> 'path', '') not like auth.uid()::text || '/%'
    ) then
        raise exception 'Photos must be in your own storage folder' using errcode = '42501';
    end if;

    insert into public.posts (poi_id, user_id, caption)
    values (p_poi_id, auth.uid(), nullif(trim(p_caption), ''))
    returning id into new_id;

    insert into public.photos (post_id, storage_path, width, height, position)
    select new_id,
           e.value ->> 'path',
           nullif(e.value ->> 'width', '')::int,
           nullif(e.value ->> 'height', '')::int,
           (e.ordinality - 1)::smallint
    from jsonb_array_elements(p_photos) with ordinality as e (value, ordinality);

    return new_id;
end;
$$;

alter table public.profiles   enable row level security;
alter table public.categories enable row level security;
alter table public.pois       enable row level security;
alter table public.posts      enable row level security;
alter table public.photos     enable row level security;
alter table public.reports    enable row level security;

create policy "Profiles are public"   on public.profiles   for select to anon, authenticated using (true);
create policy "Categories are public" on public.categories for select to anon, authenticated using (true);
create policy "POIs are public"       on public.pois       for select to anon, authenticated using (true);
create policy "Posts are public"      on public.posts      for select to anon, authenticated using (true);
create policy "Photos are public"     on public.photos     for select to anon, authenticated using (true);

create policy "Users update own profile" on public.profiles for update to authenticated
    using ((select auth.uid()) = id) with check ((select auth.uid()) = id);

create policy "Users create POIs" on public.pois for insert to authenticated
    with check ((select auth.uid()) = created_by);
create policy "Creators update POIs" on public.pois for update to authenticated
    using ((select auth.uid()) = created_by) with check ((select auth.uid()) = created_by);
create policy "Creators delete POIs" on public.pois for delete to authenticated
    using ((select auth.uid()) = created_by);

create policy "Users create posts" on public.posts for insert to authenticated
    with check ((select auth.uid()) = user_id);
create policy "Owners update posts" on public.posts for update to authenticated
    using ((select auth.uid()) = user_id) with check ((select auth.uid()) = user_id);
create policy "Owners delete posts" on public.posts for delete to authenticated
    using ((select auth.uid()) = user_id);

create policy "Users add photos to own posts" on public.photos for insert to authenticated
    with check (exists (select 1 from public.posts p where p.id = post_id and p.user_id = (select auth.uid())));
create policy "Users delete photos of own posts" on public.photos for delete to authenticated
    using (exists (select 1 from public.posts p where p.id = post_id and p.user_id = (select auth.uid())));

create policy "Users file reports" on public.reports for insert to authenticated
    with check ((select auth.uid()) = reporter_id);

insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values
    ('photos',  'photos',  true, 10485760, array['image/jpeg', 'image/png', 'image/webp']),
    ('avatars', 'avatars', true,  2097152, array['image/jpeg', 'image/png', 'image/webp'])
on conflict (id) do nothing;

create policy "Users upload to own folder" on storage.objects for insert to authenticated
    with check (bucket_id in ('photos', 'avatars')
                and (storage.foldername(name))[1] = (select auth.uid()::text));
create policy "Users update own files" on storage.objects for update to authenticated
    using (bucket_id in ('photos', 'avatars') and (storage.foldername(name))[1] = (select auth.uid()::text))
    with check (bucket_id in ('photos', 'avatars') and (storage.foldername(name))[1] = (select auth.uid()::text));
create policy "Users delete own files" on storage.objects for delete to authenticated
    using (bucket_id in ('photos', 'avatars') and (storage.foldername(name))[1] = (select auth.uid()::text));

insert into public.categories (name, sort_order) values
    ('Nature', 1), ('Urban', 2), ('Architecture', 3), ('Landmark', 4),
    ('Beach', 5), ('Viewpoint', 6), ('Street art', 7), ('Other', 99);
