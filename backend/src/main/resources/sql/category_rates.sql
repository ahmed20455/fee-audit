WITH stats AS (
    SELECT t.category,
           count(*)        AS txn_count,
           count(f.txn_id) AS flagged_count
    FROM transactions t
    LEFT JOIN (SELECT DISTINCT txn_id FROM anomalies) f ON f.txn_id = t.txn_id
    GROUP BY t.category
)
SELECT category,
       txn_count,
       flagged_count,
       round(CAST(flagged_count AS numeric) / txn_count, 4) AS discrepancy_rate,
       CAST(flagged_count AS numeric) / txn_count > :threshold AS breached
FROM stats
ORDER BY discrepancy_rate DESC, category