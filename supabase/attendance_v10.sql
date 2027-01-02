-- Supervisor attendance and comments. Run in the SQL editor after portal_v9.sql. Safe to run again.
-- It adds two new tables and changes nothing that exists.

create table if not exists public.app_supervisors (
  user_id uuid primary key references auth.users (id) on delete cascade,
  branch text not null               -- the branch name as it appears on enrollments, or '*' for all
);
create table if not exists public.app_class_notes (
  id bigint generated always as identity primary key,
  student_id uuid not null references auth.users (id) on delete cascade,
  supervisor_id uuid references auth.users (id) on delete set null,
  branch text not null default '',
  class_date date not null,
  present boolean not null default true,
  comment text not null default '' check (char_length(comment) <= 500),
  updated_at timestamptz not null default now(),
  unique (student_id, class_date)
);
alter table public.app_supervisors enable row level security;
alter table public.app_class_notes enable row level security;
revoke all on public.app_supervisors, public.app_class_notes from anon, authenticated;

create or replace function public.supervisor_me()
returns jsonb language sql stable security definer set search_path = 'public' as $$
  select jsonb_build_object('branch', (select branch from public.app_supervisors where user_id = auth.uid()))
$$;

-- Students the signed-in supervisor may mark. Names and course only, nothing personal beyond that.
create or replace function public.supervisor_students()
returns jsonb language plpgsql stable security definer set search_path = 'public' as $$
declare
  v_branch text;
  v_today date := (now() at time zone 'Africa/Lagos')::date;
begin
  select branch into v_branch from public.app_supervisors where user_id = auth.uid();
  if v_branch is null then raise exception 'not_supervisor'; end if;
  return (
    with students as (
      select distinct on (e.user_id) e.user_id as id,
             trim(concat_ws(' ', e.first_name, e.surname)) as name,
             coalesce(e.confirmation_code, '') as code,
             coalesce(e.package, '') as package,
             coalesce(trim(e.branch), '') as branch
        from public.enrollments e
       where e.user_id is not null and e.payment_status in ('paid', 'partial')
       order by e.user_id, e.created_at desc
    ), listed as (
      select * from students s where v_branch = '*' or lower(s.branch) = lower(trim(v_branch))
      union all
      -- Test accounts appear so the screen can be tried before real students exist.
      select t.user_id, 'Test Account', 'TEST', 'Testing', '' from public.app_testers t
       where not exists (select 1 from students s where s.id = t.user_id)
    )
    select coalesce(jsonb_agg(jsonb_build_object('id', l.id, 'name', l.name, 'code', l.code,
             'package', l.package, 'present', n.present, 'comment', coalesce(n.comment, ''))
             order by l.name), '[]'::jsonb)
      from listed l
      left join public.app_class_notes n on n.student_id = l.id and n.class_date = v_today);
end $$;

-- Marks today's class. Marking again the same day replaces it.
create or replace function public.supervisor_mark(p_student uuid, p_present boolean, p_comment text)
returns text language plpgsql security definer set search_path = 'public' as $$
declare
  v_branch text;
begin
  select branch into v_branch from public.app_supervisors where user_id = auth.uid();
  if v_branch is null then return 'not_supervisor'; end if;
  if p_present is null or char_length(coalesce(p_comment, '')) > 500 then return 'bad_input'; end if;
  if not exists (select 1 from public.app_testers where user_id = p_student)
     and not exists (select 1 from public.enrollments e
           where e.user_id = p_student and e.payment_status in ('paid', 'partial')
             and (v_branch = '*' or lower(trim(e.branch)) = lower(trim(v_branch))))
  then return 'not_in_branch'; end if;
  insert into public.app_class_notes (student_id, supervisor_id, branch, class_date, present, comment)
    values (p_student, auth.uid(), v_branch, (now() at time zone 'Africa/Lagos')::date,
            p_present, trim(coalesce(p_comment, '')))
  on conflict (student_id, class_date) do update
    set present = excluded.present, comment = excluded.comment, supervisor_id = excluded.supervisor_id,
        branch = excluded.branch, updated_at = now();
  return 'ok';
end $$;

create or replace function public.my_class_notes()
returns jsonb language sql stable security definer set search_path = 'public' as $$
  select coalesce(jsonb_agg(jsonb_build_object('id', id, 'date', class_date, 'present', present,
           'comment', comment, 'updated', updated_at) order by class_date desc), '[]'::jsonb)
  from public.app_class_notes where student_id = auth.uid()
$$;

do $$
declare f text;
begin
  foreach f in array array['supervisor_me()', 'supervisor_students()',
      'supervisor_mark(uuid, boolean, text)', 'my_class_notes()'] loop
    execute format('revoke all on function public.%s from public, anon', f);
    execute format('grant execute on function public.%s to authenticated', f);
  end loop;
end $$;

-- MAKE SOMEONE A SUPERVISOR. They first create an account in the app, then run (change the email and branch):
--   insert into public.app_supervisors (user_id, branch)
--   select id, 'Branch name here' from auth.users where lower(email) = 'supervisor@example.com'
--   on conflict (user_id) do update set branch = excluded.branch;

-- Your test account supervises every branch. Remove with:  delete from public.app_supervisors;
insert into public.app_supervisors (user_id, branch)
select id, '*' from auth.users where lower(email) = 'bayonle1812@gmail.com'
on conflict do nothing;
