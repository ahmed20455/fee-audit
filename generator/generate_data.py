#!/usr/bin/env python3
"""Generate synthetic seller transactions with labelled fee anomalies.

Produces two CSVs:
  * transactions.csv  - the fee ledger (clean rows plus injected anomalies)
  * ground_truth.csv  - which transactions were corrupted, and how

The same --seed always yields the same dataset. Money uses Decimal, never float.
"""
from __future__ import annotations

import argparse
import csv
import logging
import random
import uuid
from collections import Counter
from dataclasses import dataclass, replace
from datetime import datetime, timedelta
from decimal import ROUND_HALF_UP, Decimal
from enum import Enum
from pathlib import Path
from typing import Iterable, Sequence

ROOT = Path(__file__).resolve().parent.parent
CENT = Decimal("0.01")

# Typical sale price band (INR) per category; unknown categories fall back to the default.
PRICE_RANGES: dict[str, tuple[int, int]] = {
    "electronics": (999, 59_999),
    "clothing": (299, 4_999),
    "books": (149, 1_499),
    "home_kitchen": (399, 9_999),
    "beauty": (199, 2_999),
    "toys": (249, 3_999),
    "sports": (299, 7_999),
    "grocery": (99, 1_999),
}
DEFAULT_PRICE_RANGE = (99, 4_999)

TRANSACTION_HEADER = [
    "txn_id", "seller_id", "sku", "category", "sale_amount", "charged_fee", "txn_time",
]

log = logging.getLogger("generator")


class AnomalyType(str, Enum):
    OVERCHARGE = "OVERCHARGE"
    UNDERCHARGE = "UNDERCHARGE"
    ZERO_FEE = "ZERO_FEE"
    DUPLICATE = "DUPLICATE"


# Relative mix of injected anomalies.
ANOMALY_MIX: dict[AnomalyType, float] = {
    AnomalyType.OVERCHARGE: 0.35,
    AnomalyType.UNDERCHARGE: 0.20,
    AnomalyType.ZERO_FEE: 0.15,
    AnomalyType.DUPLICATE: 0.30,
}


@dataclass(frozen=True)
class FeeRule:
    category: str
    referral_pct: Decimal
    fulfillment_flat: Decimal

    def expected_fee(self, sale_amount: Decimal) -> Decimal:
        fee = sale_amount * self.referral_pct / 100 + self.fulfillment_flat
        return fee.quantize(CENT, rounding=ROUND_HALF_UP)


@dataclass(frozen=True)
class Listing:
    seller_id: str
    sku: str
    category: str


@dataclass(frozen=True)
class Transaction:
    txn_id: uuid.UUID
    seller_id: str
    sku: str
    category: str
    sale_amount: Decimal
    charged_fee: Decimal
    txn_time: datetime

    def csv_row(self) -> list[str]:
        return [
            str(self.txn_id),
            self.seller_id,
            self.sku,
            self.category,
            f"{self.sale_amount:.2f}",
            f"{self.charged_fee:.2f}",
            self.txn_time.isoformat(sep=" "),
        ]


def load_rules(path: Path) -> dict[str, FeeRule]:
    with path.open(newline="") as fh:
        return {
            row["category"]: FeeRule(
                category=row["category"],
                referral_pct=Decimal(row["referral_pct"]),
                fulfillment_flat=Decimal(row["fulfillment_flat"]),
            )
            for row in csv.DictReader(fh)
        }


def new_uuid(rng: random.Random) -> uuid.UUID:
    """Seeded UUIDv4, so runs are reproducible (uuid.uuid4() is not)."""
    return uuid.UUID(int=rng.getrandbits(128), version=4)


def build_catalog(
    rng: random.Random, rules: dict[str, FeeRule], n_sellers: int
) -> tuple[list[Listing], list[float]]:
    """Each seller owns 5-15 SKUs. Seller activity is heavy-tailed, like a real marketplace."""
    categories = sorted(rules)
    catalog: list[Listing] = []
    weights: list[float] = []
    for i in range(1, n_sellers + 1):
        seller_id = f"S{i:04d}"
        activity = min(rng.paretovariate(1.5), 25.0)
        for j in range(1, rng.randint(5, 15) + 1):
            catalog.append(Listing(seller_id, f"{seller_id}-{j:03d}", rng.choice(categories)))
            weights.append(activity)
    return catalog, weights


def random_price(rng: random.Random, category: str) -> Decimal:
    lo, hi = PRICE_RANGES.get(category, DEFAULT_PRICE_RANGE)
    raw = lo + (hi - lo) * rng.random() ** 2  # squared: skews toward cheaper items
    return Decimal(str(round(raw, 2))).quantize(CENT)


def random_timestamp(rng: random.Random, start: datetime, days: int) -> datetime:
    # Seconds are capped at 50 so a duplicate delayed by up to 9s stays inside the
    # same minute, which is the bucket the Day 2 duplicate-detection query uses.
    minute_offset = rng.randrange(days * 24 * 60)
    return start + timedelta(minutes=minute_offset, seconds=rng.randint(0, 50))


def generate_clean(
    rng: random.Random,
    rules: dict[str, FeeRule],
    catalog: Sequence[Listing],
    weights: Sequence[float],
    rows: int,
    start: datetime,
    days: int,
) -> list[Transaction]:
    transactions: list[Transaction] = []
    for listing in rng.choices(catalog, weights=weights, k=rows):
        amount = random_price(rng, listing.category)
        transactions.append(
            Transaction(
                txn_id=new_uuid(rng),
                seller_id=listing.seller_id,
                sku=listing.sku,
                category=listing.category,
                sale_amount=amount,
                charged_fee=rules[listing.category].expected_fee(amount),
                txn_time=random_timestamp(rng, start, days),
            )
        )
    return transactions


def corrupt_fee(rng: random.Random, fee: Decimal, kind: AnomalyType) -> Decimal:
    if kind is AnomalyType.ZERO_FEE:
        return Decimal("0.00")
    if kind is AnomalyType.OVERCHARGE:
        factor = Decimal(str(round(rng.uniform(1.15, 1.60), 2)))
    elif kind is AnomalyType.UNDERCHARGE:
        factor = Decimal(str(round(rng.uniform(0.40, 0.85), 2)))
    else:
        raise ValueError(f"{kind} does not corrupt a fee in place")
    return (fee * factor).quantize(CENT, rounding=ROUND_HALF_UP)


def inject_anomalies(
    rng: random.Random, transactions: list[Transaction], rate: float
) -> tuple[list[Transaction], list[tuple[uuid.UUID, AnomalyType]]]:
    """Corrupt `rate` of the rows. Victims are distinct, so a duplicate never copies a bad row."""
    n_bad = round(len(transactions) * rate)
    victims = rng.sample(range(len(transactions)), n_bad)
    kinds = rng.choices(list(ANOMALY_MIX), weights=list(ANOMALY_MIX.values()), k=n_bad)

    result = list(transactions)
    labels: list[tuple[uuid.UUID, AnomalyType]] = []
    for idx, kind in zip(victims, kinds):
        original = transactions[idx]
        if kind is AnomalyType.DUPLICATE:
            duplicate = replace(
                original,
                txn_id=new_uuid(rng),
                txn_time=original.txn_time + timedelta(seconds=rng.randint(1, 9)),
            )
            result.append(duplicate)
            labels.append((duplicate.txn_id, kind))  # the *second* billing is the anomaly
        else:
            result[idx] = replace(original, charged_fee=corrupt_fee(rng, original.charged_fee, kind))
            labels.append((original.txn_id, kind))

    result.sort(key=lambda t: t.txn_time)  # make the file read like a real ledger
    return result, labels


def write_csv(path: Path, header: Sequence[str], rows: Iterable[Sequence[str]]) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    with path.open("w", newline="") as fh:
        writer = csv.writer(fh)
        writer.writerow(header)
        writer.writerows(rows)


def parse_args(argv: Sequence[str] | None = None) -> argparse.Namespace:
    parser = argparse.ArgumentParser(description=(__doc__ or "").splitlines()[0])
    parser.add_argument("--rows", type=int, default=12_000,
                        help="clean transactions to generate (duplicates are added on top)")
    parser.add_argument("--sellers", type=int, default=200)
    parser.add_argument("--anomaly-rate", type=float, default=0.03)
    parser.add_argument("--seed", type=int, default=42)
    parser.add_argument("--start", type=datetime.fromisoformat, default=datetime(2026, 11, 1),
                        help="ISO start date, e.g. 2026-11-01")
    parser.add_argument("--days", type=int, default=30)
    parser.add_argument("--rules", type=Path, default=ROOT / "db" / "seed" / "fee_rules.csv")
    parser.add_argument("--out-dir", type=Path, default=ROOT / "data")
    args = parser.parse_args(argv)

    if not 0 < args.anomaly_rate < 1:
        parser.error("--anomaly-rate must be between 0 and 1 (exclusive)")
    if min(args.rows, args.sellers, args.days) < 1:
        parser.error("--rows, --sellers and --days must be positive")
    return args


def main(argv: Sequence[str] | None = None) -> int:
    args = parse_args(argv)
    logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)-7s %(message)s")
    rng = random.Random(args.seed)

    rules = load_rules(args.rules)
    log.info("Loaded %d fee rules from %s", len(rules), args.rules)

    catalog, weights = build_catalog(rng, rules, args.sellers)
    clean = generate_clean(rng, rules, catalog, weights, args.rows, args.start, args.days)
    transactions, labels = inject_anomalies(rng, clean, args.anomaly_rate)

    write_csv(args.out_dir / "transactions.csv", TRANSACTION_HEADER,
              (t.csv_row() for t in transactions))
    write_csv(args.out_dir / "ground_truth.csv", ["txn_id", "anomaly_type"],
              ((str(txn_id), kind.value) for txn_id, kind in labels))

    log.info("Wrote %d transactions and %d labels to %s",
             len(transactions), len(labels), args.out_dir)
    for kind, count in sorted(Counter(k.value for _, k in labels).items()):
        log.info("  injected %-12s %d", kind, count)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())