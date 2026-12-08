insert into users (id, telegram_id, telegram_username, telegram_first_name, telegram_last_name, phone, role, language)
values
    (
        '50000000-0000-0000-0000-000000000001',
        900001,
        'ali_lavash_staff',
        'Ali',
        'Staff',
        '+998901010101',
        'RESTAURANT_STAFF',
        'uz'
    ),
    (
        '50000000-0000-0000-0000-000000000002',
        900002,
        'norin_driver',
        'Diyor',
        'Driver',
        '+998902020202',
        'DRIVER',
        'uz'
    ),
    (
        '50000000-0000-0000-0000-000000000003',
        900003,
        'demo_customer',
        'Jamshid',
        'Demo',
        '+998903030303',
        'CUSTOMER',
        'uz'
    )
on conflict (id) do update set
    telegram_id = excluded.telegram_id,
    telegram_username = excluded.telegram_username,
    telegram_first_name = excluded.telegram_first_name,
    telegram_last_name = excluded.telegram_last_name,
    phone = excluded.phone,
    role = excluded.role,
    language = excluded.language,
    updated_at = now();

insert into restaurant_staff (restaurant_id, user_id, can_accept_orders)
values ('20000000-0000-0000-0000-000000000001', '50000000-0000-0000-0000-000000000001', true)
on conflict (restaurant_id, user_id) do update set can_accept_orders = excluded.can_accept_orders;

insert into drivers (id, user_id, display_name, phone, status)
values (
    '60000000-0000-0000-0000-000000000001',
    '50000000-0000-0000-0000-000000000002',
    'Diyor Driver',
    '+998902020202',
    'OFFLINE'
)
on conflict (user_id) do update set
    display_name = excluded.display_name,
    phone = excluded.phone,
    status = case when drivers.status = 'SUSPENDED' then drivers.status else excluded.status end,
    updated_at = now();

insert into customer_addresses (
    id, customer_id, label, village_id, mahalla, street, landmark, house_description, phone,
    telegram_location_lat, telegram_location_lng, location_source, is_default
)
values (
    '70000000-0000-0000-0000-000000000001',
    '50000000-0000-0000-0000-000000000003',
    'Uy',
    '10000000-0000-0000-0000-000000000001',
    'Soybo''yi',
    '12-maktab orqasi',
    'Ko''k darvoza',
    'Masjid yonidagi uy',
    '+998903030303',
    40.9988000,
    71.6726000,
    'TELEGRAM_LOCATION',
    true
)
on conflict (id) do update set
    customer_id = excluded.customer_id,
    village_id = excluded.village_id,
    mahalla = excluded.mahalla,
    street = excluded.street,
    landmark = excluded.landmark,
    house_description = excluded.house_description,
    phone = excluded.phone,
    telegram_location_lat = excluded.telegram_location_lat,
    telegram_location_lng = excluded.telegram_location_lng,
    location_source = excluded.location_source,
    is_default = excluded.is_default;

insert into menu_items (id, restaurant_id, category_id, name, description, price_uzs, image_url, is_popular, sort_order)
values
    (
        '40000000-0000-0000-0000-000000000006',
        '20000000-0000-0000-0000-000000000001',
        '30000000-0000-0000-0000-000000000001',
        'Mini lavash',
        'Kichik porsiya lavash, tez tushlik uchun.',
        22000,
        'https://images.unsplash.com/photo-1606755962773-d324e0a13086?auto=format&fit=crop&w=900&q=80',
        false,
        4
    ),
    (
        '40000000-0000-0000-0000-000000000007',
        '20000000-0000-0000-0000-000000000001',
        '30000000-0000-0000-0000-000000000002',
        'Ayran',
        'Sovuq ayran.',
        8000,
        'https://images.unsplash.com/photo-1577805947697-89e18249d767?auto=format&fit=crop&w=900&q=80',
        false,
        5
    ),
    (
        '40000000-0000-0000-0000-000000000008',
        '20000000-0000-0000-0000-000000000001',
        '30000000-0000-0000-0000-000000000001',
        'Kartoshka fri',
        'Qarsildoq kartoshka fri.',
        15000,
        'https://images.unsplash.com/photo-1573080496219-bb080dd4f877?auto=format&fit=crop&w=900&q=80',
        false,
        6
    )
on conflict (id) do update set
    name = excluded.name,
    description = excluded.description,
    price_uzs = excluded.price_uzs,
    image_url = excluded.image_url,
    is_popular = excluded.is_popular,
    sort_order = excluded.sort_order,
    updated_at = now();
