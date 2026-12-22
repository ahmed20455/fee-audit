SELECT g.anomaly_type,
       count(*)        AS labelled,
       count(a.txn_id) AS detected,
       round(CAST(count(a.txn_id) AS numeric) / count(*), 4) AS recall_score
FROM ground_truth g
LEFT JOIN anomalies a ON a.txn_id = g.txn_id AND a.type = g.anomaly_type
GROUP BY g.anomaly_type
ORDER BY g.anomaly_type