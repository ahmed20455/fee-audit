-- Compares detections against the generator's answer key (ground_truth).
SELECT l.labelled,
       f.flagged,
       f.true_positives,
       round(CAST(f.true_positives AS numeric) / nullif(l.labelled, 0), 4) AS recall_score,
       round(CAST(f.true_positives AS numeric) / nullif(f.flagged, 0), 4)  AS precision_score
FROM (SELECT count(*) AS labelled FROM ground_truth) l
CROSS JOIN (
    SELECT count(*)        AS flagged,
           count(g.txn_id) AS true_positives
    FROM anomalies a
    LEFT JOIN ground_truth g ON g.txn_id = a.txn_id AND g.anomaly_type = a.type
) f