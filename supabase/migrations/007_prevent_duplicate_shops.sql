-- 007_prevent_duplicate_shops.sql
-- Prevent duplicate shops for the same owner & shop name (idempotent).
-- If the authenticated owner already owns a shop with the same trimmed case-insensitive name,
-- return that existing shop (preferring active subscription, then oldest created_at)
-- instead of inserting a new shop and resetting the 15-day trial.

create or replace function public.create_shop_and_join(
    p_name text,
    p_phone text default '',
    p_header text default '',
    p_footer text default '',
    p_display_name text default 'Owner'
)
returns public.shops
language plpgsql
security definer
set search_path = public
as $$
declare
    v_uid uuid := auth.uid();
    v_clean_name text := trim(coalesce(p_name, ''));
    v_shop public.shops;
begin
    if v_uid is null then
        raise exception 'Authentication required';
    end if;

    -- Reuse existing shop owned by this user with matching name (preferring active plan, then oldest)
    select s.* into v_shop
    from public.shops s
    inner join public.shop_members sm
        on sm.shop_id = s.id
       and sm.user_id = v_uid
       and sm.role = 'owner'
    left join public.shop_subscriptions sub
        on sub.shop_id = s.id
    where lower(trim(s.name)) = lower(v_clean_name)
    order by
        case when sub.status = 'active' then 0 else 1 end asc,
        s.created_at asc
    limit 1;

    if found then
        return v_shop;
    end if;

    insert into public.shops (name, phone, receipt_header, receipt_footer, created_by)
    values (v_clean_name, trim(coalesce(p_phone, '')), trim(coalesce(p_header, '')), trim(coalesce(p_footer, '')), v_uid)
    returning * into v_shop;

    insert into public.shop_members (shop_id, user_id, role, display_name, phone)
    values (v_shop.id, v_uid, 'owner', coalesce(nullif(trim(p_display_name), ''), 'Owner'), trim(coalesce(p_phone, '')))
    on conflict (shop_id, user_id) do nothing;

    insert into public.shop_subscriptions (shop_id, plan_code, status, trial_ends_at)
    values (v_shop.id, 'trial', 'trial', now() + interval '15 days')
    on conflict (shop_id) do nothing;

    return v_shop;
end;
$$;

revoke execute on function public.create_shop_and_join(text, text, text, text, text) from public, anon;
grant execute on function public.create_shop_and_join(text, text, text, text, text) to authenticated;
