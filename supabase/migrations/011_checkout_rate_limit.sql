-- 011_checkout_rate_limit.sql
-- Lightweight Postgres-backed rate limiter for create-razorpay-subscription
-- so abusive clients cannot spam Razorpay's /v1/orders API.

create table if not exists public.checkout_rate_limits (
    id bigint generated always as identity primary key,
    user_id uuid not null,
    shop_id uuid not null references public.shops(id) on delete cascade,
    created_at timestamptz not null default now()
);

create index if not exists idx_checkout_rate_limits_user_time
    on public.checkout_rate_limits (user_id, created_at desc);

-- Lock table to service_role only (Edge Functions).
alter table public.checkout_rate_limits enable row level security;

create or replace function public.check_and_record_checkout_rate_limit(
    p_user_id uuid,
    p_shop_id uuid,
    p_max_requests integer default 6,
    p_window_seconds integer default 600
)
returns boolean
language plpgsql
security definer
set search_path = public
as $$
declare
    v_recent_count integer;
begin
    -- Serialize concurrent checks per user
    perform pg_advisory_xact_lock(hashtext('checkout_rl_' || p_user_id::text));

    -- Opportunistic cleanup of rows older than 1 hour for this user
    delete from public.checkout_rate_limits
    where user_id = p_user_id
      and created_at < now() - interval '1 hour';

    select count(*) into v_recent_count
    from public.checkout_rate_limits
    where user_id = p_user_id
      and created_at >= now() - make_interval(secs => p_window_seconds);

    if v_recent_count >= p_max_requests then
        return false;
    end if;

    insert into public.checkout_rate_limits (user_id, shop_id)
    values (p_user_id, p_shop_id);

    return true;
end;
$$;

revoke execute on function public.check_and_record_checkout_rate_limit(uuid, uuid, integer, integer)
    from public, anon, authenticated;
grant execute on function public.check_and_record_checkout_rate_limit(uuid, uuid, integer, integer)
    to service_role;
