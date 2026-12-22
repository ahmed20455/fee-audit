-- Flag the later of two identical charges (same seller, SKU, amount and fee) made within the duplicate window.
INSERT INTO anomalies (txn_id, seller_id, type, expected_fee, charged_fee)
SELECT txn_id, seller_id, 'DUPLICATE', NULL, charged_fee
FROM (
    SELECT txn_id,
           seller_id,
           charged_fee,
           txn_time,
           lag(txn_time) OVER (
               PARTITION BY seller_id, sku, sale_amount, charged_fee
               ORDER BY txn_time, txn_id
           ) AS previous_time
    FROM transactions
) ordered
WHERE previous_time IS NOT NULL
  AND txn_time - previous_time <= :windowSeconds * INTERVAL '1 second'
ON CONFLICT (txn_id, type) DO NOTHING