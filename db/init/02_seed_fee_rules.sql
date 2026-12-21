COPY fee_rules (category, referral_pct, fulfillment_flat)
FROM '/seed/fee_rules.csv'
WITH (FORMAT csv, HEADER true);