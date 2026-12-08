insert into villages (id, name)
values
    ('10000000-0000-0000-0000-000000000001', 'Soybo''yi'),
    ('10000000-0000-0000-0000-000000000002', 'Qoratepa'),
    ('10000000-0000-0000-0000-000000000003', 'Markaz')
on conflict do nothing;

insert into delivery_zones (village_id, name, base_fee_uzs, min_order_uzs)
values
    ('10000000-0000-0000-0000-000000000001', 'Soybo''yi express', 15000, 30000),
    ('10000000-0000-0000-0000-000000000002', 'Qoratepa express', 18000, 30000),
    ('10000000-0000-0000-0000-000000000003', 'Markaz express', 12000, 25000);

insert into restaurants (id, name, slug, village_id, address, phone, status, default_prep_minutes, delivery_fee_uzs, min_order_uzs, image_url)
values
    (
        '20000000-0000-0000-0000-000000000001',
        'Ali Lavash',
        'ali-lavash',
        '10000000-0000-0000-0000-000000000003',
        'Markaz ko''chasi, bekat yonida',
        '+998901112233',
        'OPEN',
        20,
        15000,
        30000,
        'https://images.unsplash.com/photo-1565299585323-38d6b0865b47?auto=format&fit=crop&w=900&q=80'
    ),
    (
        '20000000-0000-0000-0000-000000000002',
        'Norin Osh Markazi',
        'norin-osh-markazi',
        '10000000-0000-0000-0000-000000000003',
        'Bozor yonida',
        '+998901114455',
        'OPEN',
        30,
        16000,
        35000,
        'https://images.unsplash.com/photo-1603133872878-684f208fb84b?auto=format&fit=crop&w=900&q=80'
    )
on conflict (slug) do nothing;

insert into menu_categories (id, restaurant_id, name, sort_order)
values
    ('30000000-0000-0000-0000-000000000001', '20000000-0000-0000-0000-000000000001', 'Lavash', 1),
    ('30000000-0000-0000-0000-000000000002', '20000000-0000-0000-0000-000000000001', 'Ichimliklar', 2),
    ('30000000-0000-0000-0000-000000000003', '20000000-0000-0000-0000-000000000002', 'Milliy taomlar', 1)
on conflict do nothing;

insert into menu_items (id, restaurant_id, category_id, name, description, price_uzs, image_url, is_popular, sort_order)
values
    (
        '40000000-0000-0000-0000-000000000001',
        '20000000-0000-0000-0000-000000000001',
        '30000000-0000-0000-0000-000000000001',
        'Mol go''shtli lavash',
        'Yumshoq lavash, mol go''shti, sabzavot va maxsus sous.',
        30000,
        'https://images.unsplash.com/photo-1626700051175-6818013e1d4f?auto=format&fit=crop&w=900&q=80',
        true,
        1
    ),
    (
        '40000000-0000-0000-0000-000000000002',
        '20000000-0000-0000-0000-000000000001',
        '30000000-0000-0000-0000-000000000001',
        'Tovuqli lavash',
        'Tovuq go''shti, kartoshka fri, bodring va oq sous.',
        28000,
        'https://images.unsplash.com/photo-1599487488170-d11ec9c172f0?auto=format&fit=crop&w=900&q=80',
        false,
        2
    ),
    (
        '40000000-0000-0000-0000-000000000003',
        '20000000-0000-0000-0000-000000000001',
        '30000000-0000-0000-0000-000000000002',
        'Cola 1L',
        'Sovuq ichimlik.',
        12000,
        'https://images.unsplash.com/photo-1629203851122-3726ecdf080e?auto=format&fit=crop&w=900&q=80',
        true,
        3
    ),
    (
        '40000000-0000-0000-0000-000000000004',
        '20000000-0000-0000-0000-000000000002',
        '30000000-0000-0000-0000-000000000003',
        'Osh',
        'Sabzi, guruch va mol go''shti bilan tayyorlangan issiq osh.',
        35000,
        'https://images.unsplash.com/photo-1617093727343-374698b1b08d?auto=format&fit=crop&w=900&q=80',
        true,
        1
    ),
    (
        '40000000-0000-0000-0000-000000000005',
        '20000000-0000-0000-0000-000000000002',
        '30000000-0000-0000-0000-000000000003',
        'Manti',
        'Bug''da pishgan manti, qaymoq bilan.',
        32000,
        'https://images.unsplash.com/photo-1619926342084-01a432427a5f?auto=format&fit=crop&w=900&q=80',
        false,
        2
    )
on conflict do nothing;

insert into campaigns (type, name, start_param, restaurant_id, village_id)
values
    ('RESTAURANT', 'Ali Lavash QR', 'restaurant_ali_lavash', '20000000-0000-0000-0000-000000000001', null),
    ('VILLAGE', 'Soybo''yi launch', 'village_soyboyi', null, '10000000-0000-0000-0000-000000000001'),
    ('DRIVER', 'Driver onboarding', 'driver_apply', null, null)
on conflict (start_param) do nothing;

