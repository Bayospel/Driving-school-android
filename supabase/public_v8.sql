-- PUBLIC APP: practice exam without an account, locked course videos, deletion requests.
-- Run after RUN_THIS.sql and exam_setup.sql. Safe to run again. Holds no answers.
begin;

-- Anyone may practise: 50 random questions, preferring ones this phone has not seen.
create or replace function public.start_guest_exam(p_seen bigint[] default '{}')
returns jsonb language plpgsql volatile security definer set search_path = 'public' as $$
declare v jsonb;
begin
  select jsonb_agg(jsonb_build_object('id', id, 'prompt', prompt, 'options', options) order by random()) into v
  from (
    select q.id, q.prompt, q.options from public.exam_questions q
    join public.exam_answer_keys k on k.question_id = q.id
    where q.published
    order by (q.id = any (coalesce(p_seen, '{}'))), random()
    limit 50
  ) picked;
  if v is null then raise exception 'no_published_questions'; end if;
  return jsonb_build_object('session_id', 0, 'seconds', 45 * 60, 'questions', v);
end $$;

-- Marks exactly the set that was handed out. Returns the total only, never the key.
create or replace function public.submit_guest_exam(p_ids bigint[], p_answers jsonb)
returns jsonb language plpgsql stable security definer set search_path = 'public' as $$
declare v_score int; v_total int;
begin
  if p_ids is null or cardinality(p_ids) <> 50
     or (select count(distinct x) from unnest(p_ids) x) <> 50 then
    raise exception 'bad_question_set';
  end if;
  select count(*), count(*) filter (where coalesce(p_answers, '{}'::jsonb) ->> k.question_id::text = k.correct_index::text)
    into v_total, v_score
  from public.exam_answer_keys k where k.question_id = any (p_ids);
  return jsonb_build_object('score', v_score, 'total', v_total);
end $$;

-- Course videos. Everyone sees the titles; only students with access can play them.
create table if not exists public.app_videos (
  id           bigint generated always as identity primary key,
  title        text not null,
  description  text not null default '',
  storage_path text not null unique,   -- file name inside the course-videos bucket
  position     int not null default 0,
  published    boolean not null default true
);
alter table public.app_videos enable row level security;
revoke all on public.app_videos from anon, authenticated;
grant select (id, title, description, position, published) on public.app_videos to anon, authenticated;
drop policy if exists videos_list on public.app_videos;
create policy videos_list on public.app_videos for select to anon, authenticated using (published);

create or replace function public.video_path(p_id bigint)
returns text language plpgsql stable security definer set search_path = 'public' as $$
begin
  if auth.uid() is null or not public.is_active_student() then
    raise exception 'no_video_access' using errcode = '42501';
  end if;
  return (select storage_path from public.app_videos where id = p_id and published);
end $$;

insert into storage.buckets (id, name, public) values ('course-videos', 'course-videos', false)
on conflict (id) do update set public = false;
drop policy if exists course_videos_students on storage.objects;
create policy course_videos_students on storage.objects for select to authenticated
  using (bucket_id = 'course-videos' and public.is_active_student());

-- Google Play requires a way to ask for an account to be deleted.
create table if not exists public.account_deletion_requests (
  user_id      uuid primary key references auth.users (id) on delete cascade,
  requested_at timestamptz not null default now()
);
alter table public.account_deletion_requests enable row level security;
revoke all on public.account_deletion_requests from anon, authenticated;

create or replace function public.request_account_deletion()
returns void language plpgsql security definer set search_path = 'public' as $$
begin
  if auth.uid() is null then raise exception 'not_signed_in' using errcode = '42501'; end if;
  insert into public.account_deletion_requests (user_id) values (auth.uid()) on conflict do nothing;
end $$;

revoke all on function public.start_guest_exam(bigint[]), public.submit_guest_exam(bigint[], jsonb),
  public.video_path(bigint), public.request_account_deletion() from public;
grant execute on function public.start_guest_exam(bigint[]), public.submit_guest_exam(bigint[], jsonb) to anon, authenticated;
grant execute on function public.video_path(bigint), public.request_account_deletion() to authenticated;

commit;

-- AFTER UPLOADING A VIDEO to Storage > course-videos, list it in the app like this:
--   insert into public.app_videos (title, description, storage_path, position)
--   values ('Starting the car', 'Seat, mirrors and ignition', 'lesson1.mp4', 1);
