create extension if not exists pgcrypto;

create table users (
    id uuid primary key default gen_random_uuid(),
    telegram_id bigint unique,
    telegram_username text,
    telegram_first_name text,
    telegram_last_name text,
    phone text,
    role text not null default 'CUSTOMER'
        check (role in ('CUSTOMER', 'RESTAURANT_STAFF', 'DRIVER', 'ADMIN')),
    language text not null default 'uz'
        check (language in ('uz', 'ru')),
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
);

create table admin_users (
    id uuid primary key default gen_random_uuid(),
    username text not null unique,
    password_hash text not null,
    is_active boolean not null default true,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
);

create table villages (
    id uuid primary key default gen_random_uuid(),
    name text not null unique,
    is_active boolean not null default true,
    created_at timestamptz not null default now()
);

create table delivery_zones (
    id uuid primary key default gen_random_uuid(),
    village_id uuid not null references villages(id),
    name text not null,
    base_fee_uzs integer not null check (base_fee_uzs >= 0),
    min_order_uzs integer not null default 0 check (min_order_uzs >= 0),
    is_active boolean not null default true,
    created_at timestamptz not null default now()
);

create table customer_addresses (
    id uuid primary key default gen_random_uuid(),
    customer_id uuid not null references users(id) on delete cascade,
    label text not null default 'Uy',
    village_id uuid references villages(id),
    mahalla text,
    street text,
    landmark text,
    house_description text,
    phone text,
    telegram_location_lat numeric(10, 7),
    telegram_location_lng numeric(10, 7),
    manual_lat numeric(10, 7),
    manual_lng numeric(10, 7),
    location_source text not null default 'MANUAL'
        check (location_source in ('TELEGRAM_LOCATION', 'MINI_APP_GEOLOCATION', 'MANUAL', 'ADMIN_CREATED')),
    is_default boolean not null default false,
    created_at timestamptz not null default now()
);

create table restaurants (
    id uuid primary key default gen_random_uuid(),
    name text not null,
    slug text not null unique,
    village_id uuid references villages(id),
    address text not null,
    phone text,
    status text not null default 'OPEN'
        check (status in ('OPEN', 'CLOSED', 'BUSY')),
    default_prep_minutes integer not null default 20 check (default_prep_minutes > 0),
    delivery_fee_uzs integer not null default 15000 check (delivery_fee_uzs >= 0),
    min_order_uzs integer not null default 0 check (min_order_uzs >= 0),
    full_phone_visible_to_restaurant boolean not null default false,
    image_url text,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
);

create table restaurant_staff (
    id uuid primary key default gen_random_uuid(),
    restaurant_id uuid not null references restaurants(id) on delete cascade,
    user_id uuid not null references users(id) on delete cascade,
    can_accept_orders boolean not null default true,
    created_at timestamptz not null default now(),
    unique (restaurant_id, user_id)
);

create table drivers (
    id uuid primary key default gen_random_uuid(),
    user_id uuid not null unique references users(id) on delete cascade,
    display_name text not null,
    phone text,
    status text not null default 'OFFLINE'
        check (status in ('OFFLINE', 'ONLINE', 'BUSY', 'SUSPENDED')),
    cash_balance_uzs integer not null default 0,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
);

create table menu_categories (
    id uuid primary key default gen_random_uuid(),
    restaurant_id uuid not null references restaurants(id) on delete cascade,
    name text not null,
    sort_order integer not null default 0,
    created_at timestamptz not null default now()
);

create table menu_items (
    id uuid primary key default gen_random_uuid(),
    restaurant_id uuid not null references restaurants(id) on delete cascade,
    category_id uuid references menu_categories(id) on delete set null,
    name text not null,
    description text,
    price_uzs integer not null check (price_uzs >= 0),
    image_url text,
    is_available boolean not null default true,
    is_popular boolean not null default false,
    sort_order integer not null default 0,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
);

create table menu_item_options (
    id uuid primary key default gen_random_uuid(),
    menu_item_id uuid not null references menu_items(id) on delete cascade,
    name text not null,
    price_delta_uzs integer not null default 0,
    is_available boolean not null default true,
    created_at timestamptz not null default now()
);

create table orders (
    id uuid primary key default gen_random_uuid(),
    order_number bigserial unique,
    customer_id uuid not null references users(id),
    restaurant_id uuid not null references restaurants(id),
    address_id uuid references customer_addresses(id),
    assigned_driver_id uuid references drivers(id),
    status text not null default 'AWAITING_RESTAURANT'
        check (status in (
            'AWAITING_RESTAURANT', 'RESTAURANT_ACCEPTED', 'PREPARING',
            'READY_FOR_PICKUP', 'DRIVER_ASSIGNED', 'DRIVER_ACCEPTED',
            'TO_RESTAURANT', 'PICKED_UP', 'ON_THE_WAY', 'NEARBY',
            'DELIVERED', 'RESTAURANT_REJECTED', 'CANCELLED', 'PROBLEM'
        )),
    delivery_mode text not null default 'EXPRESS'
        check (delivery_mode in ('EXPRESS', 'STANDARD', 'SCHEDULED', 'PICKUP')),
    payment_method text not null default 'CASH'
        check (payment_method in ('CASH', 'ONLINE_LATER')),
    subtotal_uzs integer not null check (subtotal_uzs >= 0),
    delivery_fee_uzs integer not null check (delivery_fee_uzs >= 0),
    total_uzs integer not null check (total_uzs >= 0),
    customer_note text,
    restaurant_note text,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
);

create table order_items (
    id uuid primary key default gen_random_uuid(),
    order_id uuid not null references orders(id) on delete cascade,
    menu_item_id uuid references menu_items(id),
    name_snapshot text not null,
    unit_price_uzs integer not null check (unit_price_uzs >= 0),
    quantity integer not null check (quantity > 0),
    line_total_uzs integer not null check (line_total_uzs >= 0),
    note text,
    created_at timestamptz not null default now()
);

create table order_status_events (
    id uuid primary key default gen_random_uuid(),
    order_id uuid not null references orders(id) on delete cascade,
    status text not null,
    actor_user_id uuid references users(id),
    source text not null default 'SYSTEM'
        check (source in ('CUSTOMER_MINIAPP', 'TELEGRAM_BOT', 'ADMIN_PANEL', 'SYSTEM')),
    note text,
    created_at timestamptz not null default now()
);

create table driver_assignments (
    id uuid primary key default gen_random_uuid(),
    order_id uuid not null references orders(id) on delete cascade,
    driver_id uuid not null references drivers(id),
    assigned_by_admin_id uuid references admin_users(id),
    status text not null default 'ASSIGNED'
        check (status in ('ASSIGNED', 'ACCEPTED', 'REJECTED', 'COMPLETED', 'CANCELLED')),
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
);

create table payments (
    id uuid primary key default gen_random_uuid(),
    order_id uuid not null references orders(id) on delete cascade,
    method text not null default 'CASH',
    status text not null default 'PENDING'
        check (status in ('PENDING', 'PAID', 'FAILED', 'REFUNDED')),
    amount_uzs integer not null check (amount_uzs >= 0),
    provider text,
    provider_reference text,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
);

create table cash_ledger (
    id uuid primary key default gen_random_uuid(),
    order_id uuid references orders(id),
    driver_id uuid references drivers(id),
    restaurant_id uuid references restaurants(id),
    direction text not null check (direction in ('CUSTOMER_TO_DRIVER', 'DRIVER_TO_RESTAURANT', 'DRIVER_TO_ADMIN', 'ADMIN_TO_RESTAURANT')),
    amount_uzs integer not null check (amount_uzs >= 0),
    status text not null default 'PENDING'
        check (status in ('PENDING', 'SETTLED', 'VOID')),
    created_at timestamptz not null default now()
);

create table cash_settlements (
    id uuid primary key default gen_random_uuid(),
    driver_id uuid references drivers(id),
    restaurant_id uuid references restaurants(id),
    admin_user_id uuid references admin_users(id),
    amount_uzs integer not null check (amount_uzs >= 0),
    note text,
    created_at timestamptz not null default now()
);

create table telegram_sessions (
    id uuid primary key default gen_random_uuid(),
    user_id uuid references users(id),
    chat_id bigint not null,
    role_context text not null default 'CUSTOMER',
    last_command text,
    last_message_id bigint,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    unique(chat_id)
);

create table telegram_callbacks (
    id uuid primary key default gen_random_uuid(),
    token text not null unique,
    user_id uuid references users(id),
    callback_data text,
    action text not null,
    order_id uuid references orders(id),
    allowed_role text not null,
    source_message_id bigint,
    expires_at timestamptz not null,
    processed_at timestamptz,
    status text not null default 'PENDING'
        check (status in ('PENDING', 'PROCESSED', 'EXPIRED', 'FAILED')),
    error_message text,
    created_at timestamptz not null default now()
);

create table telegram_messages (
    id uuid primary key default gen_random_uuid(),
    user_id uuid references users(id),
    chat_id bigint not null,
    telegram_message_id bigint,
    direction text not null check (direction in ('INBOUND', 'OUTBOUND')),
    message_type text not null,
    text text,
    payload jsonb,
    created_at timestamptz not null default now()
);

create table telegram_update_log (
    update_id bigint primary key,
    payload jsonb not null,
    processed_at timestamptz not null default now()
);

create table notification_outbox (
    id uuid primary key default gen_random_uuid(),
    channel text not null default 'TELEGRAM',
    chat_id bigint,
    user_id uuid references users(id),
    order_id uuid references orders(id),
    message_text text not null,
    reply_markup jsonb,
    status text not null default 'PENDING'
        check (status in ('PENDING', 'SENT', 'FAILED')),
    attempts integer not null default 0,
    last_error text,
    next_attempt_at timestamptz not null default now(),
    sent_at timestamptz,
    created_at timestamptz not null default now()
);

create table campaigns (
    id uuid primary key default gen_random_uuid(),
    type text not null check (type in ('REFERRAL', 'RESTAURANT', 'VILLAGE', 'PROMO', 'DRIVER')),
    name text not null,
    start_param text not null unique,
    restaurant_id uuid references restaurants(id),
    village_id uuid references villages(id),
    promo_id uuid,
    is_active boolean not null default true,
    created_at timestamptz not null default now()
);

create table referral_events (
    id uuid primary key default gen_random_uuid(),
    referrer_customer_id uuid references users(id),
    new_customer_id uuid references users(id),
    start_param text not null,
    campaign_id uuid references campaigns(id),
    reward_status text not null default 'PENDING'
        check (reward_status in ('PENDING', 'EARNED', 'PAID', 'VOID')),
    created_at timestamptz not null default now()
);

create table support_tickets (
    id uuid primary key default gen_random_uuid(),
    order_id uuid references orders(id),
    customer_id uuid references users(id),
    driver_id uuid references drivers(id),
    status text not null default 'OPEN'
        check (status in ('OPEN', 'IN_PROGRESS', 'RESOLVED', 'CLOSED')),
    reason text not null,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
);

create table support_messages (
    id uuid primary key default gen_random_uuid(),
    ticket_id uuid not null references support_tickets(id) on delete cascade,
    telegram_message_id bigint,
    sender_user_id uuid references users(id),
    message_type text not null default 'TEXT'
        check (message_type in ('TEXT', 'PHOTO', 'VOICE', 'LOCATION', 'SYSTEM')),
    text text,
    photo_url text,
    voice_file_id text,
    location_lat numeric(10, 7),
    location_lng numeric(10, 7),
    created_at timestamptz not null default now()
);

create table driver_locations (
    id uuid primary key default gen_random_uuid(),
    driver_id uuid not null references drivers(id) on delete cascade,
    order_id uuid references orders(id) on delete set null,
    latitude numeric(10, 7) not null,
    longitude numeric(10, 7) not null,
    source text not null
        check (source in ('TELEGRAM_LOCATION', 'LIVE_LOCATION', 'MINI_APP_LOCATION', 'MANUAL_STATUS')),
    created_at timestamptz not null default now()
);

create table audit_events (
    id uuid primary key default gen_random_uuid(),
    actor_user_id uuid references users(id),
    actor_admin_id uuid references admin_users(id),
    entity_type text not null,
    entity_id uuid,
    action text not null,
    metadata jsonb,
    created_at timestamptz not null default now()
);

create index idx_users_telegram_id on users(telegram_id);
create index idx_addresses_customer_default on customer_addresses(customer_id, is_default);
create index idx_restaurants_status on restaurants(status);
create index idx_menu_items_restaurant_available on menu_items(restaurant_id, is_available);
create index idx_orders_customer_created on orders(customer_id, created_at desc);
create index idx_orders_status_created on orders(status, created_at desc);
create index idx_orders_restaurant_status on orders(restaurant_id, status);
create index idx_order_items_order on order_items(order_id);
create index idx_order_status_events_order_created on order_status_events(order_id, created_at);
create index idx_driver_assignments_driver_status on driver_assignments(driver_id, status);
create index idx_cash_ledger_driver_status on cash_ledger(driver_id, status);
create index idx_telegram_callbacks_token_status on telegram_callbacks(token, status);
create index idx_outbox_status_next_attempt on notification_outbox(status, next_attempt_at);
create index idx_support_tickets_status_created on support_tickets(status, created_at desc);
create index idx_driver_locations_driver_created on driver_locations(driver_id, created_at desc);

