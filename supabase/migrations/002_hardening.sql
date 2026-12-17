-- RetailPOS V3 Security Hardening Migration
-- 1) Add role column to shop_members ('owner' | 'staff')
-- 2) Harden create_shop_invite with pgcrypto gen_random_bytes + collision retry + TTL cap (1..72h)
-- 3) Restrict RLS policies by role so non-owners cannot delete financial history or manage shop settings/invites

alter table public.shop_members
    add column if not exists role text not null default 'staff'
    check (role in ('owner', 'staff'));

-- Backfill shop creators as owners
update public.shop_members sm
set role = 'owner'
from public.shops s
where sm.shop_id = s.id
  and sm.user_id = s.created_by
  and sm.role <> 'owner';

create or replace function public.is_shop_owner(p_shop_id uuid)
returns boolean
language sql
stable
security definer
set search_path = public
as $$
    select exists (
        select 1
        from public.shop_members m
        where m.shop_id = p_shop_id
          and m.user_id = auth.uid()
          and m.role = 'owner'
    );
$$;

drop function if exists public.create_shop_invite(uuid, integer);

create or replace function public.create_shop_invite(
    p_shop_id uuid,
    p_ttl_hours integer default 24
)
returns table(code text, expires_at timestamptz)
language plpgsql
security definer
set search_path = public
as $$
declare
    v_ttl integer;
    v_code text;
    v_expires timestamptz;
    v_attempts integer := 0;
begin
    if not public.is_shop_owner(p_shop_id) then
        raise exception 'Only shop owners can create invites.';
    end if;

    v_ttl := greatest(1, least(coalesce(p_ttl_hours, 24), 72));
    v_expires := now() + make_interval(hours => v_ttl);

    loop
        v_attempts := v_attempts + 1;
        if v_attempts > 10 then
            raise exception 'Could not generate unique invite code.';
        end if;
        v_code := upper(encode(extensions.gen_random_bytes(5), 'hex'));
        begin
            insert into public.shop_invites (code, shop_id, created_by, expires_at)
            values (v_code, p_shop_id, auth.uid(), v_expires);
            exit;
        exception when unique_violation then
            -- Retry on collision
        end;
    end loop;

    return query select v_code, v_expires;
end;
$$;

-- Restrict shop settings updates & deletes to owners
drop policy if exists "shop_members_update_shops" on public.shops;
create policy "shop_owners_update_shops"
    on public.shops for update
    using (public.is_shop_owner(id))
    with check (public.is_shop_owner(id));

-- Restrict shop_invites management to owners
drop policy if exists "shop_members_manage_invites" on public.shop_invites;
create policy "shop_owners_manage_invites"
    on public.shop_invites for all
    using (public.is_shop_owner(shop_id))
    with check (public.is_shop_owner(shop_id));

-- Prevent non-owners from deleting financial history
drop policy if exists "shop_members_delete_sale_bills" on public.sale_bills;
create policy "shop_owners_delete_sale_bills"
    on public.sale_bills for delete
    using (public.is_shop_owner(shop_id));

drop policy if exists "shop_members_delete_returns" on public.returns;
create policy "shop_owners_delete_returns"
    on public.returns for delete
    using (public.is_shop_owner(shop_id));

drop policy if exists "shop_members_delete_expenses" on public.expenses;
create policy "shop_owners_delete_expenses"
    on public.expenses for delete
    using (public.is_shop_owner(shop_id));

drop policy if exists "shop_members_delete_ledger" on public.customer_ledger_entries;
create policy "shop_owners_delete_ledger"
    on public.customer_ledger_entries for delete
    using (public.is_shop_owner(shop_id));
