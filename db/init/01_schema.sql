-- Schema for the Seller Fee Anomaly Detector.
-- Runs once, automatically, on first container start (empty data volume).

CREATE TABLE fee_rules (
    category          VARCHAR(50)   PRIMARY KEY,
    referral_pct      NUMERIC(5,2)  NOT NULL CHECK (referral_pct BETWEEN 0 AND 100),
    fulfillment_flat  NUMERIC(10,2) NOT NULL CHECK (fulfillment_flat >= 0)
);

CREATE TABLE transactions (
    txn_id       UUID          PRIMARY KEY,
    seller_id    VARCHAR(20)   NOT NULL,
    sku          VARCHAR(40)   NOT NULL,
    category     VARCHAR(50)   NOT NULL REFERENCES fee_rules (category),
    sale_amount  NUMERIC(12,2) NOT NULL CHECK (sale_amount > 0),
    charged_fee  NUMERIC(12,2) NOT NULL CHECK (charged_fee >= 0),
    txn_time     TIMESTAMP     NOT NULL
);

CREATE INDEX idx_transactions_seller   ON transactions (seller_id);
CREATE INDEX idx_transactions_category ON transactions (category);
CREATE INDEX idx_transactions_time     ON transactions (txn_time);

-- Output of the reconciliation job (populated from Day 2).
CREATE TABLE anomalies (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    txn_id        UUID          NOT NULL REFERENCES transactions (txn_id),
    seller_id     VARCHAR(20)   NOT NULL,
    type          VARCHAR(20)   NOT NULL
                  CHECK (type IN ('OVERCHARGE', 'UNDERCHARGE', 'ZERO_FEE', 'DUPLICATE')),
    expected_fee  NUMERIC(12,2),
    charged_fee   NUMERIC(12,2) NOT NULL,
    detected_at   TIMESTAMPTZ   NOT NULL DEFAULT now(),
    UNIQUE (txn_id, type)
);
CREATE INDEX idx_anomalies_seller ON anomalies (seller_id);

-- Labels written by the data generator; used only to measure detection accuracy.
CREATE TABLE ground_truth (
    txn_id        UUID        PRIMARY KEY REFERENCES transactions (txn_id),
    anomaly_type  VARCHAR(20) NOT NULL
                  CHECK (anomaly_type IN ('OVERCHARGE', 'UNDERCHARGE', 'ZERO_FEE', 'DUPLICATE'))
);