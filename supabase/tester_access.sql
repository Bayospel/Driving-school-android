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

revoke all on function public.is_tester() from public, anon;
grant execute on function public.is_tester() to authenticated;

commit;
