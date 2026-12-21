\set ON_ERROR_STOP on

-- Sanity check: fee mismatches found by SQL must equal the non-duplicate injected anomalies.
SELECT
    (SELECT count(*) FROM transactions) AS total_txns,
    (SELECT count(*) FROM ground_truth) AS injected_total,
    (SELECT count(*)
       FROM transactions t
       JOIN fee_rules r USING (category)
      WHERE abs(t.charged_fee
                - round(t.sale_amount * r.referral_pct / 100 + r.fulfillment_flat, 2)) > 0.01
    ) AS fee_mismatches_found,
    (SELECT count(*) FROM ground_truth WHERE anomaly_type <> 'DUPLICATE') AS fee_mismatches_expected;

SELECT anomaly_type, count(*) AS n
FROM ground_truth
GROUP BY anomaly_type
ORDER BY n DESC;