-- One-time import of the article catalog into the hosted database (see the root README, "Deployment"). Same 200 sample
-- articles as DevArticleSeeder (local profile): every product in every color, codes ART-0001..ART-0200, each
-- color adding 0.10 to the product's base price. Safe to run again: existing codes are left as they are.
--   psql "<Neon connection string>" -f deploy/articles.sql
INSERT INTO sales.article (article_id, code, description, price)
SELECT gen_random_uuid(),
       'ART-' || lpad(((p.n - 1) * 10 + c.n)::text, 4, '0'),
       p.name || ', ' || c.color,
       p.base_price + 0.10 * (c.n - 1)
FROM unnest(
         ARRAY['Ballpoint pen', 'Gel pen', 'Pencil', 'Highlighter', 'Permanent marker', 'Notebook A5', 'Notebook A4',
               'Sticky notes', 'Ring binder', 'Folder', 'Stapler', 'Scissors', 'Ruler 30 cm', 'Eraser',
               'Pencil sharpener', 'Glue stick', 'Desk organizer', 'Backpack', 'Pencil case', 'Water bottle'],
         ARRAY[1.20, 1.80, 0.60, 1.50, 2.20, 3.50, 4.90, 2.40, 5.90, 1.10, 8.50, 4.30, 1.90, 0.80, 1.00, 1.70, 12.90,
               34.90, 7.50, 9.90]::numeric[]
     ) WITH ORDINALITY AS p(name, base_price, n)
CROSS JOIN unnest(ARRAY['black', 'blue', 'red', 'green', 'yellow', 'white', 'grey', 'orange', 'purple', 'pink'])
     WITH ORDINALITY AS c(color, n)
ON CONFLICT (code) WHERE organization_id IS NULL DO NOTHING;
