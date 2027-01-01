-- Dashboard, lesson bookings and licence status for the student app. Safe to run again.
-- Needs RUN_THIS.sql, exam_setup.sql and public_v8.sql first.

create table if not exists public.app_branches (
  id bigint generated always as identity primary key,
  name text not null unique,
  detail text not null default '',
  active boolean not null default true
);
create table if not exists public.app_instructors (
  id bigint generated always as identity primary key,
  name text not null,
  about text not null default '',
  branch_id bigint references public.app_branches (id),
  active boolean not null default true
);
create table if not exists public.app_time_slots (at time primary key);
create table if not exists public.app_packages (package text primary key, classes int);
create table if not exists public.app_licence (
  user_id uuid primary key references auth.users (id) on delete cascade,
  stage int not null default 0 check (stage between 0 and 4),
  note text not null default ''
);
create table if not exists public.lesson_bookings (
  id bigint generated always as identity primary key,
  student_id uuid not null references auth.users (id) on delete cascade,
  branch_id bigint not null references public.app_branches (id),
  instructor_id bigint references public.app_instructors (id),
  lesson_date date not null,
  lesson_time time not null,
  status text not null default 'requested'
    check (status in ('requested', 'confirmed', 'declined', 'cancelled')),
  created_at timestamptz not null default now()
);
create unique index if not exists one_lesson_a_day on public.lesson_bookings (student_id, lesson_date)
  where status in ('requested', 'confirmed');
create unique index if not exists instructor_not_double_booked
  on public.lesson_bookings (instructor_id, lesson_date, lesson_time)
  where status in ('requested', 'confirmed') and instructor_id is not null;

-- The app reaches these tables only through the functions below.
do $$
declare t text;
begin
  foreach t in array array['app_branches', 'app_instructors', 'app_time_slots', 'app_packages',
                           'app_licence', 'lesson_bookings'] loop
    execute format('alter table public.%I enable row level security', t);
    execute format('revoke all on public.%I from anon, authenticated', t);
  end loop;
end $$;

-- Start from what enrollments already hold. Edit these rows to suit the school.
insert into public.app_branches (name)
  select distinct trim(branch) from public.enrollments where coalesce(trim(branch), '') <> ''
  on conflict (name) do nothing;
insert into public.app_packages (package)
  select distinct trim(package) from public.enrollments where coalesce(trim(package), '') <> ''
  on conflict (package) do nothing;
insert into public.app_time_slots (at) values ('08:00'), ('10:00'), ('11:30'), ('13:00'), ('15:00')
  on conflict do nothing;

create or replace function public.app_dashboard()
returns jsonb language plpgsql stable security definer set search_path = 'public' as $$
declare
  v_total int;
  v_best int;
  v_stage int;
  v_note text;
begin
  if not public.is_active_student() then raise exception 'not_student'; end if;
  select p.classes into v_total from public.app_packages p
    join public.enrollments e on trim(e.package) = p.package
    where e.user_id = auth.uid() and e.payment_status in ('paid', 'partial')
    order by e.created_at desc limit 1;
  select max(score * 100 / nullif(total, 0)) into v_best
    from public.exam_attempts where student_id = auth.uid();
  select stage, note into v_stage, v_note from public.app_licence where user_id = auth.uid();
  return jsonb_build_object('total_classes', v_total, 'theory_best', v_best,
    'licence_stage', coalesce(v_stage, 0), 'licence_note', coalesce(v_note, ''));
end $$;

create or replace function public.booking_options()
returns jsonb language sql stable security definer set search_path = 'public' as $$
  select jsonb_build_object(
    'branches', coalesce((select jsonb_agg(jsonb_build_object('id', id, 'name', name, 'detail', detail)
                  order by name) from public.app_branches where active), '[]'::jsonb),
    'instructors', coalesce((select jsonb_agg(jsonb_build_object('id', id, 'name', name, 'about', about,
                  'branch_id', branch_id) order by name) from public.app_instructors where active), '[]'::jsonb),
    'times', coalesce((select jsonb_agg(to_char(at, 'HH24:MI') order by at) from public.app_time_slots), '[]'::jsonb))
$$;

create or replace function public.my_bookings()
returns jsonb language sql stable security definer set search_path = 'public' as $$
  select coalesce(jsonb_agg(jsonb_build_object('id', k.id, 'date', k.lesson_date,
      'time', to_char(k.lesson_time, 'HH24:MI'), 'status', k.status, 'branch', b.name,
      'instructor', i.name) order by k.lesson_date, k.lesson_time), '[]'::jsonb)
  from public.lesson_bookings k
  join public.app_branches b on b.id = k.branch_id
  left join public.app_instructors i on i.id = k.instructor_id
  where k.student_id = auth.uid() and k.status <> 'cancelled'
    and k.lesson_date >= (now() at time zone 'Africa/Lagos')::date
$$;

create or replace function public.book_lesson(p_branch bigint, p_instructor bigint, p_date date, p_time text)
returns text language plpgsql security definer set search_path = 'public' as $$
declare
  today date := (now() at time zone 'Africa/Lagos')::date;
begin
  if not public.is_active_student() then return 'not_student'; end if;
  if p_date is null or p_date <= today or p_date > today + 30 then return 'bad_date'; end if;
  if not exists (select 1 from public.app_time_slots where at = p_time::time)
     or not exists (select 1 from public.app_branches where id = p_branch and active)
     or (p_instructor is not null and not exists (select 1 from public.app_instructors
           where id = p_instructor and active and (branch_id is null or branch_id = p_branch)))
  then return 'unavailable'; end if;
  if exists (select 1 from public.lesson_bookings where student_id = auth.uid()
       and lesson_date = p_date and status in ('requested', 'confirmed')) then return 'already'; end if;
  insert into public.lesson_bookings (student_id, branch_id, instructor_id, lesson_date, lesson_time)
    values (auth.uid(), p_branch, p_instructor, p_date, p_time::time);
  return 'ok';
exception when unique_violation then
  return 'taken';
end $$;

create or replace function public.cancel_booking(p_id bigint)
returns void language sql security definer set search_path = 'public' as $$
  update public.lesson_bookings set status = 'cancelled' where id = p_id and student_id = auth.uid()
$$;

do $$
declare f text;
begin
  foreach f in array array['app_dashboard()', 'booking_options()', 'my_bookings()',
      'book_lesson(bigint, bigint, date, text)', 'cancel_booking(bigint)'] loop
    execute format('revoke all on function public.%s from public, anon', f);
    execute format('grant execute on function public.%s to authenticated', f);
  end loop;
end $$;

-- How staff use it (in the SQL editor):
-- insert into public.app_instructors (name, about, branch_id) values ('Name here', 'Short note', 1);
-- update public.app_packages set classes = 15 where package = 'Beginner';
-- update public.lesson_bookings set status = 'confirmed' where id = 1;
-- insert into public.app_licence (user_id, stage) values ('<user id>', 2)
--   on conflict (user_id) do update set stage = excluded.stage;
--   stages: 0 registered, 1 learner's permit, 2 driving test, 3 processing, 4 licence ready
