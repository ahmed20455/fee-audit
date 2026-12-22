SELECT seller_id, count(*) AS anomaly_count
FROM anomalies
GROUP BY seller_id
ORDER BY anomaly_count DESC, seller_id
LIMIT :limit