-- Recompute the expected fee from fee_rules and flag any transaction that deviates by more than the tolerance.
INSERT INTO anomalies (txn_id, seller_id, type, expected_fee, charged_fee)
SELECT t.txn_id,
       t.seller_id,
       CASE
           WHEN t.charged_fee = 0                THEN 'ZERO_FEE'
           WHEN t.charged_fee > e.expected_fee   THEN 'OVERCHARGE'
           ELSE                                       'UNDERCHARGE'
       END,
       e.expected_fee,
       t.charged_fee
FROM transactions t
JOIN fee_rules r ON r.category = t.category
CROSS JOIN LATERAL (
    SELECT round(t.sale_amount * r.referral_pct / 100 + r.fulfillment_flat, 2) AS expected_fee
) e
WHERE abs(t.charged_fee - e.expected_fee) > :tolerance
ON CONFLICT (txn_id, type) DO NOTHING