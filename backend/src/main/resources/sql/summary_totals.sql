SELECT (SELECT count(*) FROM transactions)                       AS total_transactions,
       (SELECT coalesce(sum(charged_fee), 0) FROM transactions)  AS total_fees_charged,
       (SELECT count(DISTINCT txn_id) FROM anomalies)            AS flagged_transactions,
       (SELECT count(DISTINCT seller_id) FROM anomalies)         AS flagged_sellers