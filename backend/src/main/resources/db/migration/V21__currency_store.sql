-- A seller lists in one currency. Online payment is offered for INR only; other orders are paid to the seller directly.
alter table businesses add column currency text not null default 'INR'
  check (currency in ('INR','USD','EUR','GBP','AED','SGD','AUD','CAD','LKR','NPR','BDT'));
alter table orders add column currency text not null default 'INR';

create function order_currency() returns trigger language plpgsql as $$
begin
  new.currency := coalesce((select currency from businesses where id = new.business_id), new.currency);
  return new;
end $$;
create trigger orders_currency before insert on orders for each row execute function order_currency();

-- App store purchases already applied, so one purchase cannot be used twice.
create table store_purchases (
  store text not null check (store in ('APPLE','GOOGLE')),
  purchase_id text not null,
  user_id uuid not null references users(id) on delete cascade,
  plan text not null,
  expires_at timestamptz not null,
  primary key (store, purchase_id)
);
