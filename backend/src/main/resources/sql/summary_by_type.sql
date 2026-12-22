-- fee_impact: the amount over/under-charged, or the full fee for a duplicate (it was billed twice).
SELECT type,
       count(*) AS anomaly_count,
       coalesce(sum(CASE WHEN type = 'DUPLICATE'
                         THEN charged_fee
                         ELSE abs(charged_fee - expected_fee) END), 0) AS fee_impact
FROM anomalies
GROUP BY type
ORDER BY anomaly_count DESC, type