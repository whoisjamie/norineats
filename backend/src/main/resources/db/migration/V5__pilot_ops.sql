create table if not exists admin_order_notes (
    id uuid primary key default gen_random_uuid(),
    order_id uuid not null references orders(id) on delete cascade,
    admin_user_id uuid references admin_users(id),
    note_type text not null
        check (note_type in ('CORRECTION', 'STATUS_CHANGE', 'DRIVER_ASSIGNMENT', 'CASH_NOTE')),
    note text not null,
    created_at timestamptz not null default now()
);

create index if not exists idx_admin_order_notes_order_created
    on admin_order_notes(order_id, created_at desc);

create index if not exists idx_audit_events_entity_created
    on audit_events(entity_type, entity_id, created_at desc);
