-- E&U student app on top of the existing web portal tables.
-- Run in the Lovable Cloud SQL editor. Safe to run more than once.
-- Uses: enrollments, class_attendance, has_role(). It changes no existing
-- columns, rows or policies. It adds two triggers on enrollments.

begin;

-- 1. A student creating their own record may not mark it as paid.
--    (Edits are already covered by protect_enrollment_payment_fields.)
create or replace function public.protect_enrollment_payment_on_insert()
returns trigger language plpgsql security definer set search_path = 'public' as $$
begin
  if auth.uid() is null
     or public.has_role(auth.uid(), 'admin')
     or current_setting('app.walk_in_payment', true) = 'on' then
    return new;
  end if;
  if lower(coalesce(new.payment_status, '')) in ('paid', 'partial')
     or coalesce(new.amount_paid, 0) > 0
     or new.paid_at is not null then
    raise exception 'Only authorised staff can record a payment.' using errcode = '42501';
  end if;
  return new;
end $$;

drop trigger if exists protect_enrollment_payment_insert on public.enrollments;
create trigger protect_enrollment_payment_insert
  before insert on public.enrollments
  for each row execute function public.protect_enrollment_payment_on_insert();

-- 2. One app code per account.
create table if not exists public.student_app_codes (
  user_id         uuid primary key references auth.users (id) on delete cascade,
  code            text not null unique default
    ('EU-' || upper(substr(replace(gen_random_uuid()::text, '-', ''), 1, 5))
     || '-' || upper(substr(replace(gen_random_uuid()::text, '-', ''), 1, 5))),
  created_at      timestamptz not null default now(),
  redeemed_at     timestamptz,
  revoked         boolean not null default false,
  failed_attempts int not null default 0,
  locked_until    timestamptz
);

-- Created after any payment. A failure here must never block the payment itself.
create or replace function public.issue_app_code()
returns trigger language plpgsql security definer set search_path = 'public' as $$
begin
  if new.user_id is not null and new.payment_status in ('paid', 'partial') then
    begin
      insert into public.student_app_codes (user_id) values (new.user_id)
      on conflict (user_id) do nothing;
    exception when others then
      raise warning 'app code not issued: %', sqlerrm;
    end;
  end if;
  return new;
end $$;

drop trigger if exists issue_app_code on public.enrollments;
create trigger issue_app_code
  after insert or update on public.enrollments
  for each row execute function public.issue_app_code();

-- Students who have already paid.
insert into public.student_app_codes (user_id)
select distinct e.user_id from public.enrollments e
join auth.users u on u.id = e.user_id
where e.payment_status in ('paid', 'partial')
on conflict (user_id) do nothing;

create or replace function public.has_paid()
returns boolean language sql stable security definer set search_path = 'public' as $$
  select exists (select 1 from public.enrollments
    where user_id = auth.uid() and payment_status in ('paid', 'partial'));
$$;

-- Paid, code entered, not revoked.
create or replace function public.is_active_student()
returns boolean language sql stable security definer set search_path = 'public' as $$
  select public.has_paid() and exists (select 1 from public.student_app_codes
    where user_id = auth.uid() and redeemed_at is not null and not revoked);
$$;

-- Returns a word instead of raising, so the wrong-guess counter is kept.
create or replace function public.redeem_app_code(p_code text)
returns text language plpgsql security definer set search_path = 'public' as $$
declare
  c public.student_app_codes%rowtype;
begin
  if auth.uid() is null or not public.has_paid() then return 'not_paid'; end if;

  select * into c from public.student_app_codes where user_id = auth.uid() for update;
  if not found or c.revoked then return 'no_code'; end if;
  if c.locked_until > now() then return 'locked'; end if;

  if regexp_replace(upper(coalesce(p_code, '')), '[^A-Z0-9]', '', 'g')
     = replace(c.code, '-', '') then
    update public.student_app_codes
      set redeemed_at = coalesce(redeemed_at, now()), failed_attempts = 0, locked_until = null
      where user_id = auth.uid();
    return 'ok';
  end if;

  update public.student_app_codes set
    failed_attempts = case when failed_attempts >= 4 then 0 else failed_attempts + 1 end,
    locked_until = case when failed_attempts >= 4 then now() + interval '15 minutes' end
    where user_id = auth.uid();
  return 'wrong';
end $$;

-- The only enrollment data the app receives. NIN, TIN, health and family
-- fields are never sent.
create or replace function public.app_student()
returns jsonb language plpgsql stable security definer set search_path = 'public' as $$
declare
  e public.enrollments%rowtype;
  c public.student_app_codes%rowtype;
  missing text[] := '{}';
begin
  select * into e from public.enrollments
    where user_id = auth.uid() and payment_status in ('paid', 'partial')
    order by created_at desc limit 1;
  if not found then return jsonb_build_object('eligible', false); end if;

  select * into c from public.student_app_codes where user_id = auth.uid();
  if c.revoked then return jsonb_build_object('eligible', false); end if;

  if e.dob is null then missing := missing || 'dob'::text; end if;
  if coalesce(trim(e.gender), '') = '' then missing := missing || 'gender'::text; end if;
  if coalesce(trim(e.phone), '') = '' then missing := missing || 'phone'::text; end if;
  if coalesce(trim(e.home_address), '') = '' then missing := missing || 'home_address'::text; end if;
  if coalesce(trim(e.city), '') = '' then missing := missing || 'city'::text; end if;
  if coalesce(trim(e.lga), '') = '' then missing := missing || 'lga'::text; end if;
  if coalesce(trim(e.state_of_origin), '') = '' then missing := missing || 'state_of_origin'::text; end if;
  if coalesce(trim(e.next_of_kin_phone), '') = '' then missing := missing || 'next_of_kin_phone'::text; end if;

  return jsonb_build_object(
    'eligible', true,
    'unlocked', c.redeemed_at is not null,
    'id', auth.uid(),
    'full_name', trim(concat_ws(' ', e.first_name, e.surname)),
    'student_code', coalesce(e.confirmation_code, ''),
    'package', concat_ws(' · ', e.package, e.transmission, e.branch),
    'class_schedule', e.class_schedule,
    'missing', to_jsonb(missing));
end $$;

-- Fills blank details only. It can never touch payment fields or overwrite.
create or replace function public.complete_details(p_details jsonb)
returns void language plpgsql security definer set search_path = 'public' as $$
declare
  v_dob date := nullif(p_details ->> 'dob', '')::date;
begin
  if not public.is_active_student() then
    raise exception 'not_an_active_student' using errcode = '42501';
  end if;
  if v_dob is not null and (v_dob > current_date or v_dob < date '1920-01-01') then
    raise exception 'invalid_date_of_birth';
  end if;

  update public.enrollments set
    dob               = coalesce(dob, v_dob),
    gender            = coalesce(nullif(trim(gender), ''), left(nullif(trim(p_details ->> 'gender'), ''), 20), gender),
    phone             = coalesce(nullif(trim(phone), ''), left(nullif(trim(p_details ->> 'phone'), ''), 20), phone),
    home_address      = coalesce(nullif(trim(home_address), ''), left(nullif(trim(p_details ->> 'home_address'), ''), 200), home_address),
    city              = coalesce(nullif(trim(city), ''), left(nullif(trim(p_details ->> 'city'), ''), 80), city),
    lga               = coalesce(nullif(trim(lga), ''), left(nullif(trim(p_details ->> 'lga'), ''), 80), lga),
    state_of_origin   = coalesce(nullif(trim(state_of_origin), ''), left(nullif(trim(p_details ->> 'state_of_origin'), ''), 80), state_of_origin),
    next_of_kin_phone = coalesce(nullif(trim(next_of_kin_phone), ''), left(nullif(trim(p_details ->> 'next_of_kin_phone'), ''), 20), next_of_kin_phone)
  where user_id = auth.uid() and payment_status in ('paid', 'partial');
end $$;

-- 3. Books and exams (new tables).
create table if not exists public.driving_books (
  id          bigint generated always as identity primary key,
  title       text not null unique,
  category    text not null default 'Manual',
  description text not null default '',
  chapters    jsonb not null default '[]'::jsonb check (jsonb_typeof(chapters) = 'array'),
  published   boolean not null default false
);
create table if not exists public.book_progress (
  student_id    uuid not null references auth.users (id) on delete cascade,
  book_id       bigint not null references public.driving_books (id) on delete cascade,
  read_progress real not null default 0 check (read_progress between 0 and 1),
  primary key (student_id, book_id)
);
create table if not exists public.exam_questions (
  id        bigint generated always as identity primary key,
  position  int not null default 0,
  prompt    text not null unique,
  options   jsonb not null check (jsonb_typeof(options) = 'array' and jsonb_array_length(options) between 2 and 6),
  published boolean not null default false
);
create table if not exists public.exam_answer_keys (
  question_id   bigint primary key references public.exam_questions (id) on delete cascade,
  correct_index int not null check (correct_index >= 0)
);
create table if not exists public.exam_attempts (
  id         bigint generated always as identity primary key,
  student_id uuid not null references auth.users (id) on delete cascade,
  score      int not null,
  total      int not null,
  created_at timestamptz not null default now()
);

-- 4. Privileges and Row Level Security for the new tables only.
revoke all on public.student_app_codes, public.driving_books, public.book_progress,
  public.exam_questions, public.exam_answer_keys, public.exam_attempts from anon, authenticated;
grant select (user_id, code) on public.student_app_codes to authenticated;
grant select on public.driving_books, public.book_progress, public.exam_questions,
  public.exam_attempts to authenticated;
grant insert, update on public.book_progress to authenticated;

alter table public.student_app_codes enable row level security;
alter table public.driving_books     enable row level security;
alter table public.book_progress     enable row level security;
alter table public.exam_questions    enable row level security;
alter table public.exam_answer_keys  enable row level security; -- no policies: deny all
alter table public.exam_attempts     enable row level security;

drop policy if exists code_read_own on public.student_app_codes;
create policy code_read_own on public.student_app_codes for select to authenticated
  using (user_id = auth.uid() and not revoked and public.has_paid());

drop policy if exists books_read_published on public.driving_books;
create policy books_read_published on public.driving_books for select to authenticated
  using (published and public.is_active_student());

drop policy if exists progress_read_own on public.book_progress;
create policy progress_read_own on public.book_progress for select to authenticated
  using (student_id = auth.uid() and public.is_active_student());
drop policy if exists progress_insert_own on public.book_progress;
create policy progress_insert_own on public.book_progress for insert to authenticated
  with check (student_id = auth.uid() and public.is_active_student());
drop policy if exists progress_update_own on public.book_progress;
create policy progress_update_own on public.book_progress for update to authenticated
  using (student_id = auth.uid() and public.is_active_student())
  with check (student_id = auth.uid() and public.is_active_student());

drop policy if exists questions_read_published on public.exam_questions;
create policy questions_read_published on public.exam_questions for select to authenticated
  using (published and public.is_active_student());

drop policy if exists attempts_read_own on public.exam_attempts;
create policy attempts_read_own on public.exam_attempts for select to authenticated
  using (student_id = auth.uid() and public.is_active_student());

-- 5. Server-side grading: totals only, every question answered, 5 tries an hour.
create or replace function public.grade_exam(p_answers jsonb)
returns jsonb language plpgsql security definer set search_path = 'public' as $$
declare
  v_uid uuid := auth.uid();
  v_total int; v_answered int; v_score int;
begin
  if v_uid is null or not public.is_active_student() then
    raise exception 'not_an_active_student' using errcode = '42501';
  end if;
  if p_answers is null or jsonb_typeof(p_answers) <> 'object' then
    raise exception 'answers_must_be_an_object';
  end if;
  perform pg_advisory_xact_lock(hashtext(v_uid::text));
  if (select count(*) from public.exam_attempts
      where student_id = v_uid and created_at > now() - interval '1 hour') >= 5 then
    raise exception 'too_many_attempts';
  end if;

  select count(*),
         count(*) filter (where p_answers ? q.id::text),
         count(*) filter (where p_answers ->> q.id::text = k.correct_index::text)
    into v_total, v_answered, v_score
  from public.exam_questions q
  join public.exam_answer_keys k on k.question_id = q.id
  where q.published;

  if v_total = 0 then raise exception 'no_published_questions'; end if;
  if v_answered < v_total then raise exception 'answer_every_question'; end if;

  insert into public.exam_attempts (student_id, score, total) values (v_uid, v_score, v_total);
  return jsonb_build_object('score', v_score, 'total', v_total);
end $$;

revoke all on function public.has_paid(), public.is_active_student(), public.redeem_app_code(text),
  public.app_student(), public.complete_details(jsonb), public.grade_exam(jsonb) from public, anon;
grant execute on function public.has_paid(), public.is_active_student(), public.redeem_app_code(text),
  public.app_student(), public.complete_details(jsonb), public.grade_exam(jsonb) to authenticated;

commit;

-- TEST ACCOUNTS: they skip payment and the app code. Remove before real students use the app:
--   delete from public.app_testers;
-- Only this SQL editor can add one. The app and website cannot read or write this table.
begin;

create table if not exists public.app_testers (
  user_id uuid primary key references auth.users (id) on delete cascade
);
revoke all on public.app_testers from anon, authenticated;
alter table public.app_testers enable row level security;

insert into public.app_testers (user_id)
select id from auth.users where lower(email) = 'bayonle1812@gmail.com'
on conflict do nothing;

create or replace function public.is_tester()
returns boolean language sql stable security definer set search_path = 'public' as $$
  select exists (select 1 from public.app_testers where user_id = auth.uid());
$$;

create or replace function public.is_active_student()
returns boolean language sql stable security definer set search_path = 'public' as $$
  select public.is_tester() or (public.has_paid() and exists (select 1 from public.student_app_codes
    where user_id = auth.uid() and redeemed_at is not null and not revoked));
$$;

create or replace function public.app_student()
returns jsonb language plpgsql stable security definer set search_path = 'public' as $$
declare
  e public.enrollments%rowtype;
  c public.student_app_codes%rowtype;
  missing text[] := '{}';
begin
  if public.is_tester() then
    return jsonb_build_object('eligible', true, 'unlocked', true, 'id', auth.uid(),
      'full_name', 'Test Account', 'student_code', 'TEST', 'package', 'Testing',
      'class_schedule', null, 'missing', '[]'::jsonb);
  end if;
  select * into e from public.enrollments
    where user_id = auth.uid() and payment_status in ('paid', 'partial')
    order by created_at desc limit 1;
  if not found then return jsonb_build_object('eligible', false); end if;

  select * into c from public.student_app_codes where user_id = auth.uid();
  if c.revoked then return jsonb_build_object('eligible', false); end if;

  if e.dob is null then missing := missing || 'dob'::text; end if;
  if coalesce(trim(e.gender), '') = '' then missing := missing || 'gender'::text; end if;
  if coalesce(trim(e.phone), '') = '' then missing := missing || 'phone'::text; end if;
  if coalesce(trim(e.home_address), '') = '' then missing := missing || 'home_address'::text; end if;
  if coalesce(trim(e.city), '') = '' then missing := missing || 'city'::text; end if;
  if coalesce(trim(e.lga), '') = '' then missing := missing || 'lga'::text; end if;
  if coalesce(trim(e.state_of_origin), '') = '' then missing := missing || 'state_of_origin'::text; end if;
  if coalesce(trim(e.next_of_kin_phone), '') = '' then missing := missing || 'next_of_kin_phone'::text; end if;

  return jsonb_build_object(
    'eligible', true,
    'unlocked', c.redeemed_at is not null,
    'id', auth.uid(),
    'full_name', trim(concat_ws(' ', e.first_name, e.surname)),
    'student_code', coalesce(e.confirmation_code, ''),
    'package', concat_ws(' · ', e.package, e.transmission, e.branch),
    'class_schedule', e.class_schedule,
    'missing', to_jsonb(missing));
end $$;

revoke all on function public.is_tester() from public, anon;
grant execute on function public.is_tester() to authenticated;

commit;

-- Sample books and questions for testing. Run after schema_rls.sql.

insert into public.driving_books (title, category, chapters, published) values
  ('Highway Code study notes', 'Highway Code',
   '["Road signs", "Traffic lights", "Right of way", "Overtaking"]', true),
  ('Vehicle manual basics', 'Manual',
   '["Dashboard", "Daily checks", "Tyres"]', true)
on conflict (title) do nothing;

-- Sample questions only. Have an instructor write and check the real bank.
with q(position, prompt, options, correct) as (values
  (1, 'What must you do at a STOP sign?',
      '["Slow down and continue", "Come to a complete stop", "Sound the horn"]'::jsonb, 1),
  (2, 'A steady red traffic light means:',
      '["Stop behind the stop line", "Proceed with care", "Speed up to clear"]'::jsonb, 0),
  (3, 'In Nigeria, vehicles drive on which side of the road?',
      '["Left", "Right", "Either"]'::jsonb, 1)
), ins as (
  insert into public.exam_questions (position, prompt, options, published)
  select position, prompt, options, true from q
  on conflict (prompt) do nothing
  returning id, prompt
)
insert into public.exam_answer_keys (question_id, correct_index)
select ins.id, q.correct from ins join q using (prompt);

-- Should return one row with your email. No row means that account does not exist yet.
select u.email as test_account from public.app_testers t join auth.users u on u.id = t.user_id;

create or replace function public.app_student()
returns jsonb language plpgsql stable security definer set search_path = 'public' as $$
declare
  e public.enrollments%rowtype;
  c public.student_app_codes%rowtype;
  tester boolean := public.is_tester();
  found_row boolean;
  missing text[] := '{}';
  v_email text;
begin
  select * into e from public.enrollments
    where user_id = auth.uid() and payment_status in ('paid', 'partial')
    order by created_at desc limit 1;
  found_row := found;
  select * into c from public.student_app_codes where user_id = auth.uid();
  if not tester and (not found_row or c.revoked) then
    return jsonb_build_object('eligible', false);
  end if;
  select email into v_email from auth.users where id = auth.uid();

  if found_row then
    if e.dob is null then missing := missing || 'dob'::text; end if;
    if coalesce(trim(e.gender), '') = '' then missing := missing || 'gender'::text; end if;
    if coalesce(trim(e.phone), '') = '' then missing := missing || 'phone'::text; end if;
    if coalesce(trim(e.home_address), '') = '' then missing := missing || 'home_address'::text; end if;
    if coalesce(trim(e.city), '') = '' then missing := missing || 'city'::text; end if;
    if coalesce(trim(e.lga), '') = '' then missing := missing || 'lga'::text; end if;
    if coalesce(trim(e.state_of_origin), '') = '' then missing := missing || 'state_of_origin'::text; end if;
    if coalesce(trim(e.next_of_kin_phone), '') = '' then missing := missing || 'next_of_kin_phone'::text; end if;
  end if;

  return jsonb_build_object(
    'eligible', true,
    'unlocked', tester or c.redeemed_at is not null,
    'id', auth.uid(),
    'full_name', coalesce(nullif(trim(concat_ws(' ', e.first_name, e.surname)), ''), 'Test Account'),
    'student_code', coalesce(e.confirmation_code, case when tester then 'TEST' else '' end),
    'package', coalesce(e.package, ''),
    'transmission', e.transmission,
    'branch', e.branch,
    'class_schedule', e.class_schedule,
    'email', v_email,
    'phone', e.phone,
    'amount_paid', e.amount_paid,
    'balance_due', e.balance_due,
    'missing', to_jsonb(case when tester then '{}'::text[] else missing end));
end $$;
