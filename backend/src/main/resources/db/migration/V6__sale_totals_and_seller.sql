-- Sale header totals and seller, fixed when the sale is closed (POST /sales):
-- total:      sum of the line totals, so listing sales doesn't need to aggregate their lines
-- line_count: number of lines, same reason
-- created_by: "name surname" of the user who made the sale, as a plain text snapshot (no foreign key: the
--             user may later be renamed or deleted, the label stays as it was)
-- Added nullable, backfilled from the existing lines, then made NOT NULL.
ALTER TABLE sales.sale
    ADD COLUMN total      numeric(14, 2),
    ADD COLUMN line_count integer,
    ADD COLUMN created_by varchar(511);

-- Existing sales have no recorded seller.
UPDATE sales.sale s
SET total      = (SELECT coalesce(sum(l.total), 0) FROM sales.line l WHERE l.sale_id = s.sale_id),
    line_count = (SELECT count(*) FROM sales.line l WHERE l.sale_id = s.sale_id),
    created_by = 'unknown';

ALTER TABLE sales.sale
    ALTER COLUMN total SET NOT NULL,
    ALTER COLUMN line_count SET NOT NULL,
    ALTER COLUMN created_by SET NOT NULL,
    ADD CONSTRAINT ck_sale_total CHECK (total >= 0),
    ADD CONSTRAINT ck_sale_line_count CHECK (line_count >= 0);
