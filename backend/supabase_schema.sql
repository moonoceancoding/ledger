-- Ledger cloud schema (v2: offline-first sync). Run in the Supabase SQL Editor of a PRIVATE project.
-- If you ran an older version of this file, run the DROP line below first (it deletes the old, empty table).
-- drop table if exists public.transactions cascade;

create table if not exists public.transactions (
  id                uuid primary key,                         -- same uuid on phone and web
  user_id           uuid not null default auth.uid() references auth.users(id) on delete cascade,
  type              text not null check (type in ('EXPENSE','INCOME')),
  amount_minor      bigint not null check (amount_minor > 0), -- paise
  merchant          text not null default '',
  category          text not null default 'Other',
  note              text not null default '',
  date_millis       bigint not null,                          -- when the transaction happened (ms since 1970)
  source            text not null default 'MANUAL' check (source in ('MANUAL','SMS','NOTIFICATION','WEB','IMPORT')),
  status            text not null default 'CONFIRMED' check (status in ('CONFIRMED','PENDING','REJECTED')),
  fingerprint       text,                                     -- hash only, never raw SMS text
  client_updated_at bigint not null,                          -- device clock at last edit (last-write-wins)
  updated_at        timestamptz not null default now(),       -- server clock, used as the sync cursor
  deleted           boolean not null default false            -- soft delete so deletions sync
);

create index if not exists transactions_user_updated_idx on public.transactions (user_id, updated_at);
create index if not exists transactions_user_date_idx on public.transactions (user_id, date_millis desc);

-- Server-side conflict rule: an older edit never overwrites a newer one, and updated_at is always server time.
create or replace function public.tx_guard() returns trigger
language plpgsql as $$
begin
  if tg_op = 'UPDATE' then
    if new.client_updated_at < old.client_updated_at then
      return old;                 -- stale edit from an offline device: ignore it
    end if;
    new.user_id := old.user_id;
  end if;
  new.updated_at := now();
  return new;
end $$;

drop trigger if exists tx_guard on public.transactions;
create trigger tx_guard before insert or update on public.transactions
  for each row execute function public.tx_guard();

-- Row-level security: each signed-in user can only see and change their own rows.
alter table public.transactions enable row level security;
grant select, insert, update, delete on public.transactions to authenticated;

drop policy if exists "own rows select" on public.transactions;
drop policy if exists "own rows insert" on public.transactions;
drop policy if exists "own rows update" on public.transactions;
drop policy if exists "own rows delete" on public.transactions;

create policy "own rows select" on public.transactions for select using (auth.uid() = user_id);
create policy "own rows insert" on public.transactions for insert with check (auth.uid() = user_id);
create policy "own rows update" on public.transactions for update using (auth.uid() = user_id) with check (auth.uid() = user_id);
create policy "own rows delete" on public.transactions for delete using (auth.uid() = user_id);
