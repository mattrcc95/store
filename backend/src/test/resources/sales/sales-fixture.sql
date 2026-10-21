-- Fixture of SaleControllerTests, loaded after IntegrationTestSupport has reset the database.
-- Fixed ids (referenced by the tests):
--   organizations 1000...0a (A, 2 sales), 1000...0b (B, 1 sale), 1000...0c (C, no sales)
--   users         admin.a / regular.a in A, admin.b / regular.b in B (tests issue tokens directly, so the
--                 password hash is never checked)
--   articles      PEN 2.50, NOTEBOOK 4.00, STAPLER 8.50 (current prices)
--   sales         A1 (2026-10-19, 2 lines, by Rita Regular), A2 (2026-10-20, 2 lines, PEN sold at the older
--                 price 2.00, by Ann Admin), B1 (2026-10-18, 1 line, by Bob Admin); header totals and line counts
--                 match the lines

INSERT INTO identity.organizations (id, name) VALUES
    ('10000000-0000-0000-0000-00000000000a', 'fixture_org_a'),
    ('10000000-0000-0000-0000-00000000000b', 'fixture_org_b'),
    ('10000000-0000-0000-0000-00000000000c', 'fixture_org_c');

INSERT INTO identity.users (id, name, surname, username, password_hash, role, organization_id) VALUES
    ('20000000-0000-0000-0000-0000000000a1', 'Ann',  'Admin',   'admin.a',   '{noop}unused', 'ADMIN',   '10000000-0000-0000-0000-00000000000a'),
    ('20000000-0000-0000-0000-0000000000a2', 'Rita', 'Regular', 'regular.a', '{noop}unused', 'REGULAR', '10000000-0000-0000-0000-00000000000a'),
    ('20000000-0000-0000-0000-0000000000b1', 'Bob',  'Admin',   'admin.b',   '{noop}unused', 'ADMIN',   '10000000-0000-0000-0000-00000000000b'),
    ('20000000-0000-0000-0000-0000000000b2', 'Ray',  'Regular', 'regular.b', '{noop}unused', 'REGULAR', '10000000-0000-0000-0000-00000000000b');

INSERT INTO sales.article (article_id, code, description, price) VALUES
    ('30000000-0000-0000-0000-000000000001', 'PEN',      'Blue pen',    2.50),
    ('30000000-0000-0000-0000-000000000002', 'NOTEBOOK', 'A5 notebook', 4.00),
    ('30000000-0000-0000-0000-000000000003', 'STAPLER',  'Stapler',     8.50);

INSERT INTO sales.sale (sale_id, organization_id, created_by, created_at, total, line_count) VALUES
    ('40000000-0000-0000-0000-0000000000a1', '10000000-0000-0000-0000-00000000000a', 'Rita Regular', '2026-10-19 10:15:30', 11.50, 2),
    ('40000000-0000-0000-0000-0000000000a2', '10000000-0000-0000-0000-00000000000a', 'Ann Admin',    '2026-10-20 09:00:00', 12.50, 2),
    ('40000000-0000-0000-0000-0000000000b1', '10000000-0000-0000-0000-00000000000b', 'Bob Admin',    '2026-10-18 17:45:00', 20.00, 1);

-- Inserted out of position order on purpose: responses must be ordered by position.
INSERT INTO sales.line (line_id, sale_id, article_id, position, quantity, price_at_sale_time, total) VALUES
    ('50000000-0000-0000-0000-0000000000a2', '40000000-0000-0000-0000-0000000000a1', '30000000-0000-0000-0000-000000000002', 2, 1, 4.00,  4.00),
    ('50000000-0000-0000-0000-0000000000a1', '40000000-0000-0000-0000-0000000000a1', '30000000-0000-0000-0000-000000000001', 1, 3, 2.50,  7.50),
    ('50000000-0000-0000-0000-0000000000a3', '40000000-0000-0000-0000-0000000000a2', '30000000-0000-0000-0000-000000000001', 1, 2, 2.00,  4.00),
    ('50000000-0000-0000-0000-0000000000a4', '40000000-0000-0000-0000-0000000000a2', '30000000-0000-0000-0000-000000000003', 2, 1, 8.50,  8.50),
    ('50000000-0000-0000-0000-0000000000b1', '40000000-0000-0000-0000-0000000000b1', '30000000-0000-0000-0000-000000000002', 1, 5, 4.00, 20.00);
