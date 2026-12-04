-- Strip trailing address/owner details after the first '/' from existing shop names.
-- Auto-onboarded FSSAI certificates sometimes carry the full address line in shop_name.
UPDATE shops
SET shop_name = TRIM(split_part(shop_name, '/', 1)),
    updated_at = NOW()
WHERE shop_name LIKE '%/%';
