-- THEORY EXAM: a different random 50 for each attempt, marked on the server.
-- Run after RUN_THIS.sql, then load the question files. Safe to run again.
-- This file holds no questions or answers, so it can live in the repository.
begin;

create table if not exists public.exam_sessions (
  id           bigint generated always as identity primary key,
  student_id   uuid not null references auth.users (id) on delete cascade,
  question_ids bigint[] not null,
  answers      jsonb,
  score        int,
  total        int not null,
  reason       text,   -- manual, time, left, closed or abandoned
  started_at   timestamptz not null default now(),
  submitted_at timestamptz
);
revoke all on public.exam_sessions from anon, authenticated;
alter table public.exam_sessions enable row level security; -- no policies: functions only

-- Students no longer read the question table directly, only the 50 they are given.
drop policy if exists questions_read_published on public.exam_questions;
revoke select on public.exam_questions from anon, authenticated;
drop function if exists public.grade_exam(jsonb);

-- Hide the old sample questions; the question files publish the real bank.
update public.exam_questions set published = false
where prompt in ('What must you do at a STOP sign?', 'A steady red traffic light means:',
                 'In Nigeria, vehicles drive on which side of the road?');

create or replace function public.start_exam()
returns jsonb language plpgsql security definer set search_path = 'public' as $$
declare
  v_uid uuid := auth.uid();
  v_ids bigint[];
  v_id  bigint;
begin
  if v_uid is null or not public.is_active_student() then
    raise exception 'not_an_active_student' using errcode = '42501';
  end if;
  perform pg_advisory_xact_lock(hashtext(v_uid::text));

  -- An exam that was started and never handed in counts as a zero.
  with dropped as (
    update public.exam_sessions set submitted_at = now(), score = 0, reason = 'abandoned'
    where student_id = v_uid and submitted_at is null
    returning total
  )
  insert into public.exam_attempts (student_id, score, total)
  select v_uid, 0, total from dropped;

  if not public.is_tester() and (select count(*) from public.exam_sessions
      where student_id = v_uid and started_at > now() - interval '1 hour') >= 5 then
    raise exception 'too_many_attempts';
  end if;

  -- Questions this student has seen least come first, so a retake is a new set.
  select array_agg(id order by random()) into v_ids from (
    select q.id from public.exam_questions q
    join public.exam_answer_keys k on k.question_id = q.id
    where q.published
    order by (select count(*) from public.exam_sessions s
              where s.student_id = v_uid and q.id = any (s.question_ids)), random()
    limit 50
  ) picked;
  if v_ids is null then raise exception 'no_published_questions'; end if;

  insert into public.exam_sessions (student_id, question_ids, total)
  values (v_uid, v_ids, cardinality(v_ids)) returning id into v_id;

  return jsonb_build_object(
    'session_id', v_id,
    'seconds', 45 * 60,
    'questions', (select jsonb_agg(jsonb_build_object('id', q.id, 'prompt', q.prompt, 'options', q.options)
                                   order by u.n)
                  from unnest(v_ids) with ordinality u(qid, n)
                  join public.exam_questions q on q.id = u.qid));
end $$;

create or replace function public.submit_exam(p_session bigint, p_answers jsonb, p_reason text)
returns jsonb language plpgsql security definer set search_path = 'public' as $$
declare
  v_uid uuid := auth.uid();
  s public.exam_sessions%rowtype;
  v_score int := 0;
begin
  if v_uid is null or not public.is_active_student() then
    raise exception 'not_an_active_student' using errcode = '42501';
  end if;
  select * into s from public.exam_sessions
    where id = p_session and student_id = v_uid for update;
  if not found then raise exception 'exam_not_found'; end if;

  -- Sending twice returns the first result; answers cannot be changed afterwards.
  if s.submitted_at is null then
    -- Two minutes of grace for a slow connection. Later answers score nothing.
    if now() <= s.started_at + interval '47 minutes' then
      select count(*) into v_score
      from public.exam_answer_keys k
      where k.question_id = any (s.question_ids)
        and coalesce(p_answers, '{}'::jsonb) ->> k.question_id::text = k.correct_index::text;
    end if;
    update public.exam_sessions
      set submitted_at = now(), score = v_score, answers = p_answers, reason = left(p_reason, 20)
      where id = s.id returning * into s;
    insert into public.exam_attempts (student_id, score, total) values (v_uid, s.score, s.total);
  end if;
  return jsonb_build_object('score', s.score, 'total', s.total, 'reason', s.reason);
end $$;

revoke all on function public.start_exam(), public.submit_exam(bigint, jsonb, text) from public, anon;
grant execute on function public.start_exam(), public.submit_exam(bigint, jsonb, text) to authenticated;

commit;
