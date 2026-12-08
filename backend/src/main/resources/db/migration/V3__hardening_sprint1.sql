alter table orders
    add column if not exists delivered_at timestamptz;

alter table support_tickets
    add column if not exists assigned_admin_id uuid references admin_users(id);

alter table support_messages
    add column if not exists sender_admin_id uuid references admin_users(id);

alter table telegram_update_log
    add column if not exists status text not null default 'RECEIVED',
    add column if not exists attempts integer not null default 0,
    add column if not exists error_message text,
    add column if not exists received_at timestamptz not null default now(),
    add column if not exists processing_started_at timestamptz;

alter table telegram_update_log
    alter column processed_at drop not null;

alter table telegram_update_log
    add constraint telegram_update_log_status_check
    check (status in ('RECEIVED', 'PROCESSING', 'PROCESSED', 'FAILED'));

alter table notification_outbox
    drop constraint if exists notification_outbox_status_check;

alter table notification_outbox
    add column if not exists locked_at timestamptz,
    add column if not exists telegram_message_id bigint,
    add constraint notification_outbox_status_check
    check (status in ('PENDING', 'SENDING', 'SENT', 'FAILED'));

alter table cash_ledger
    add column if not exists event_type text;

update cash_ledger
set event_type = direction
where event_type is null;

alter table cash_ledger
    alter column event_type set not null;

create unique index if not exists ux_cash_ledger_order_event_type
    on cash_ledger(order_id, event_type)
    where order_id is not null;

create index if not exists idx_telegram_update_log_status
    on telegram_update_log(status, processed_at);

create index if not exists idx_notification_outbox_claim
    on notification_outbox(status, next_attempt_at, locked_at);
