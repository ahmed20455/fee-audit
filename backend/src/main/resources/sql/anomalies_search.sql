SELECT id, txn_id, seller_id, type, expected_fee, charged_fee, detected_at
FROM anomalies
WHERE (CAST(:type AS varchar) IS NULL OR type = :type)
  AND (CAST(:sellerId AS varchar) IS NULL OR seller_id = :sellerId)
ORDER BY id
LIMIT :limit OFFSET :offset