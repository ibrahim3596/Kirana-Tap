#!/usr/bin/env python3
"""Build compact GS1 India (890) company-prefix brand table from global_catalog.sqlite.gz."""

from __future__ import annotations

import gzip
import json
import os
import re
import sqlite3
import tempfile
from collections import Counter, defaultdict
from pathlib import Path

REPO_ROOT = Path(__file__).resolve().parent.parent
ASSET_CANDIDATES = [
    REPO_ROOT / "app" / "src" / "main" / "assets" / "catalog" / "global_catalog.sqlite.gz",
    REPO_ROOT / "app" / "src" / "main" / "assets" / "global_catalog.sqlite.gz",
]
OUTPUT_PATH = REPO_ROOT / "app" / "src" / "main" / "assets" / "gs1_890_prefixes.json"

MIN_SKU_COUNT = 3
MIN_BRAND_PURITY = 0.90
MIN_CATEGORY_PURITY = 0.85
PREFIX_LENGTHS = range(6, 11)  # 6..10 inclusive
GENERIC_CATEGORIES = {
    "",
    "general",
    "general grocery & kirana",
    "general grocery",
    "other",
    "others",
    "miscellaneous",
}

# Verified major Indian FMCG conglomerate company prefixes (category intentionally null
# so multi-category conglomerates never misclassify individual SKUs).
VERIFIED_FMCG_SEEDS: dict[str, dict[str, object]] = {
    "8901030": {"brand": "Hindustan Unilever (HUL)", "confidence": 0.99},
    "8901058": {"brand": "Nestlé India", "confidence": 0.99},
    "8901725": {"brand": "ITC", "confidence": 0.99},
    "8901491": {"brand": "PepsiCo India", "confidence": 0.99},
    "8901063": {"brand": "Britannia", "confidence": 0.99},
}


def find_catalog_gz() -> Path:
    for candidate in ASSET_CANDIDATES:
        if candidate.is_file():
            return candidate
    raise FileNotFoundError(
        "Could not find global_catalog.sqlite.gz in: "
        + ", ".join(str(p) for p in ASSET_CANDIDATES)
    )


def normalize_key(text: str) -> str:
    return re.sub(r"\s+", " ", text.strip().lower())


def detect_catalog_table_and_columns(conn: sqlite3.Connection) -> tuple[str, str, str, str | None]:
    tables = [
        row[0]
        for row in conn.execute(
            "SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%'"
        ).fetchall()
    ]
    for table in tables:
        cols = [row[1] for row in conn.execute(f"PRAGMA table_info({table})").fetchall()]
        col_map = {c.lower(): c for c in cols}
        if "barcode" in col_map and "brand" in col_map:
            cat_col = col_map.get("category")
            return table, col_map["barcode"], col_map["brand"], cat_col
    raise RuntimeError(f"No table with barcode and brand columns found. Tables: {tables}")


def extract_prefixes(db_path: Path) -> tuple[dict[str, dict[str, object]], int]:
    conn = sqlite3.connect(str(db_path))
    try:
        table, barcode_col, brand_col, cat_col = detect_catalog_table_and_columns(conn)
        select_cat = cat_col if cat_col else "''"
        rows = conn.execute(
            f"""
            SELECT {barcode_col}, {brand_col}, {select_cat}
            FROM {table}
            WHERE {barcode_col} LIKE '890%'
              AND LENGTH({barcode_col}) >= 12
              AND {brand_col} IS NOT NULL
              AND TRIM({brand_col}) != ''
            """
        ).fetchall()
    finally:
        conn.close()

    # Keep only numeric barcodes
    clean_rows: list[tuple[str, str, str]] = []
    for bc, brand, cat in rows:
        bcs = str(bc).strip()
        brs = re.sub(r"\s+", " ", str(brand).strip())
        cts = re.sub(r"\s+", " ", str(cat).strip()) if cat else ""
        if bcs.isdigit() and bcs.startswith("890") and len(bcs) >= 12 and brs:
            clean_rows.append((bcs, brs, cts))

    # Count raw rows for seeded prefixes
    seed_counts = {
        prefix: sum(1 for bc, _, _ in clean_rows if bc.startswith(prefix))
        for prefix in VERIFIED_FMCG_SEEDS
    }

    # Build qualifying entries for lengths 6..10
    kept_shortest_first: dict[str, dict[str, object]] = {}
    for length in PREFIX_LENGTHS:
        buckets: dict[str, list[tuple[str, str]]] = defaultdict(list)
        for bc, brand, cat in clean_rows:
            if len(bc) >= length:
                buckets[bc[:length]].append((brand, cat))

        for prefix in sorted(buckets.keys()):
            items = buckets[prefix]
            total = len(items)
            if total < MIN_SKU_COUNT:
                continue

            brand_norm_counts: Counter[str] = Counter()
            brand_display_counts: dict[str, Counter[str]] = defaultdict(Counter)
            cat_counts: Counter[str] = Counter()

            for brand, cat in items:
                bn = normalize_key(brand)
                brand_norm_counts[bn] += 1
                brand_display_counts[bn][brand] += 1
                if cat and normalize_key(cat) not in GENERIC_CATEGORIES:
                    cat_counts[cat] += 1

            top_brand_norm, top_brand_count = brand_norm_counts.most_common(1)[0]
            brand_purity = top_brand_count / total
            if brand_purity < MIN_BRAND_PURITY:
                continue

            display_brand = brand_display_counts[top_brand_norm].most_common(1)[0][0]
            entry: dict[str, object] = {
                "brand": display_brand,
                "confidence": round(brand_purity, 3),
                "count": total,
            }

            if cat_counts:
                top_cat, top_cat_count = cat_counts.most_common(1)[0]
                if (top_cat_count / total) >= MIN_CATEGORY_PURITY:
                    entry["category"] = top_cat

            kept_shortest_first[prefix] = entry

    # Seed verified major Indian FMCG conglomerate prefixes (omit category so they never misclassify)
    for prefix, meta in VERIFIED_FMCG_SEEDS.items():
        if prefix not in kept_shortest_first:
            kept_shortest_first[prefix] = {
                "brand": meta["brand"],
                "confidence": meta["confidence"],
                "count": seed_counts[prefix],
            }
        else:
            # Ensure conglomerate prefixes have category omitted
            kept_shortest_first[prefix].pop("category", None)

    # Prune redundant longer prefixes whose nearest kept ancestor has the exact same (brand, category)
    pruned: dict[str, dict[str, object]] = {}
    for prefix in sorted(kept_shortest_first.keys(), key=lambda p: (len(p), p)):
        entry = kept_shortest_first[prefix]
        sig = (normalize_key(str(entry["brand"])), normalize_key(str(entry.get("category", ""))))
        redundant = False
        for anc_len in range(len(prefix) - 1, 5, -1):
            anc = prefix[:anc_len]
            if anc in pruned:
                anc_entry = pruned[anc]
                anc_sig = (
                    normalize_key(str(anc_entry["brand"])),
                    normalize_key(str(anc_entry.get("category", ""))),
                )
                if anc_sig == sig:
                    redundant = True
                break
        if not redundant:
            pruned[prefix] = entry

    # Order longest-first for LPM readability
    ordered_lpm: dict[str, dict[str, object]] = {
        p: pruned[p] for p in sorted(pruned.keys(), key=lambda p: (-len(p), p))
    }
    return ordered_lpm, len(clean_rows)


def main() -> None:
    gz_path = find_catalog_gz()
    with tempfile.NamedTemporaryFile(suffix=".sqlite", delete=True) as tmp:
        with gzip.open(gz_path, "rb") as gz:
            tmp.write(gz.read())
        tmp.flush()
        entries, scanned_rows = extract_prefixes(Path(tmp.name))

    payload = {
        "version": 1,
        "source": gz_path.name,
        "minSkuCount": MIN_SKU_COUNT,
        "minBrandPurity": MIN_BRAND_PURITY,
        "minCategoryPurity": MIN_CATEGORY_PURITY,
        "entries": entries,
    }
    serialized = json.dumps(payload, ensure_ascii=False, separators=(",", ":"))
    OUTPUT_PATH.parent.mkdir(parents=True, exist_ok=True)
    OUTPUT_PATH.write_text(serialized, encoding="utf-8")

    size_bytes = OUTPUT_PATH.stat().st_size
    size_kb = size_bytes / 1024.0
    print(f"Scanned 890 rows (len>=12, non-empty brand): {scanned_rows}")
    print(f"Wrote {len(entries)} prefixes to {OUTPUT_PATH} ({size_bytes} bytes / {size_kb:.2f} KB)")
    if size_bytes >= 80 * 1024:
        raise SystemExit(f"ERROR: {OUTPUT_PATH} exceeds 80 KB limit ({size_kb:.2f} KB)")

    by_len = Counter(len(p) for p in entries)
    print(f"Breakdown by prefix length: {dict(sorted(by_len.items()))}")
    for seed in VERIFIED_FMCG_SEEDS:
        print(f"  seed {seed}: {entries.get(seed)}")


if __name__ == "__main__":
    main()
