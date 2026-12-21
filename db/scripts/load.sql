-- Idempotent reload of generated data. Safe to run repeatedly.
\set ON_ERROR_STOP on

BEGIN;

TRUNCATE ground_truth, anomalies, transactions;

COPY transactions (txn_id, seller_id, sku, category, sale_amount, charged_fee, txn_time)
FROM '/data/transactions.csv' WITH (FORMAT csv, HEADER true);

COPY ground_truth (txn_id, anomaly_type)
FROM '/data/ground_truth.csv' WITH (FORMAT csv, HEADER true);

COMMIT;

ANALYZE transactions;

SELECT count(*) AS transactions_loaded FROM transactions;