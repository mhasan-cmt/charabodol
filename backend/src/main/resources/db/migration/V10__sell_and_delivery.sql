-- Selling (price in whole taka, paid directly between people; the site never handles money) and
-- optional home delivery with an owner-set charge. PRODUCT_SPEC §4.2/§4.3.

ALTER TABLE listings DROP CONSTRAINT listings_type_check;
ALTER TABLE listings ADD CONSTRAINT listings_type_check CHECK (type IN ('SWAP', 'GIVEAWAY', 'SELL'));
ALTER TABLE listings ADD COLUMN price INT CHECK (price > 0);
ALTER TABLE listings ADD COLUMN delivery_charge INT CHECK (delivery_charge >= 0); -- NULL = no home delivery
ALTER TABLE listings ADD CONSTRAINT listings_price_iff_sell CHECK ((type = 'SELL') = (price IS NOT NULL));

ALTER TABLE deals DROP CONSTRAINT deals_type_check;
ALTER TABLE deals ADD CONSTRAINT deals_type_check CHECK (type IN ('SWAP', 'GIVEAWAY', 'SELL'));
-- Snapshots taken when the request is made, so a later listing edit doesn't change an agreed deal.
ALTER TABLE deals ADD COLUMN price INT;
ALTER TABLE deals ADD COLUMN delivery_charge INT;            -- NULL = pickup / meetup
ALTER TABLE deals ADD COLUMN delivery_address VARCHAR(300);  -- only participants ever see it
ALTER TABLE deals ADD CONSTRAINT deals_delivery_address CHECK ((delivery_charge IS NULL) = (delivery_address IS NULL));
