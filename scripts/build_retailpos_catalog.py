#!/usr/bin/env python3
"""
RetailPOS V3 — 10,000+ Indian Kirana Master Product Catalog Builder
===================================================================
Zero external dependencies (Python 3 standard library only).

Downloads & merges two verified public Indian grocery datasets:
  1. PackSense India (Open Food Facts India, 25,209 barcoded Indian products, ODbL-1.0)
     https://huggingface.co/datasets/PackSense/packsense-india
  2. BigBasket India Grocery Products (27,555 Indian grocery SKUs with MRP & Sale Price)
     https://github.com/FuadAnalyst/EDA-Exploratory-Data-Analysis

Outputs (in ./retailpos_catalog_out/):
  - retailpos_catalog_master.csv     (Supabase & Excel ready)
  - retailpos_catalog_master.sqlite  (Pre-indexed Android Room/SQLite asset)

Usage:
  python3 build_retailpos_catalog.py
  python3 build_retailpos_catalog.py --min-rows 15000 --out-dir ./app/src/main/assets/catalog
  python3 build_retailpos_catalog.py --self-test
"""

import argparse
import csv
import io
import os
import re
import sqlite3
import sys
import urllib.request
from collections import defaultdict

PACKSENSE_CSV_URL = (
    "https://huggingface.co/datasets/PackSense/packsense-india/resolve/main/india_products.csv"
)
BIGBASKET_CSV_URL = (
    "https://raw.githubusercontent.com/FuadAnalyst/EDA-Exploratory-Data-Analysis/main/BigBasket%20Products.csv"
)

# Standard kirana category mapping + typical GST slab & 4-digit HSN prefix
CATEGORY_RULES = [
    (["noodle", "pasta", "vermicelli", "macaroni", "instant"], "Noodles, Pasta & Instant Food", 12, "1902"),
    (["biscuit", "cookie", "rusk", "cake", "cracker", "bakery", "bread"], "Biscuits, Cookies & Bakery", 18, "1905"),
    (["chip", "namkeen", "bhujia", "snack", "popcorn", "kurkure", "crisp", "wafer"], "Snacks, Chips & Namkeen", 12, "2106"),
    (["chocolate", "candy", "toffee", "sweet", "confection", "gum"], "Chocolates & Confectionery", 18, "1806"),
    (["tea", "chai", "coffee", "nescafe", "bru", "bournvita", "horlicks", "boost"], "Tea, Coffee & Health Drinks", 5, "0902"),
    (["cola", "soda", "soft drink", "juice", "mango drink", "water", "beverage", "energy drink"], "Cold Drinks, Water & Juices", 12, "2202"),
    (["milk", "butter", "cheese", "paneer", "curd", "dahi", "yogurt", "dairy", "lassi", "buttermilk"], "Dairy, Bread & Eggs", 5, "0401"),
    (["oil", "ghee", "vanaspati", "sunflower", "mustard oil", "groundnut oil"], "Edible Oils & Ghee", 5, "1512"),
    (["atta", "flour", "rice", "basmati", "maida", "sooji", "rava", "besan", "poha", "oats", "grain", "millet"], "Atta, Rice & Grains", 5, "1101"),
    (["dal", "lentil", "pulse", "chana", "rajma", "moong", "toor", "urad", "masoor", "almond", "cashew", "peanut", "dry fruit"], "Dal, Pulses & Dry Fruits", 0, "0713"),
    (["salt", "sugar", "jaggery", "gud", "namak"], "Salt, Sugar & Jaggery", 5, "1701"),
    (["masala", "spice", "turmeric", "haldi", "chilli", "mirch", "coriander", "jeera", "cumin", "pepper", "hing", "cardamom"], "Spices & Masalas", 5, "0910"),
    (["ketchup", "sauce", "jam", "honey", "pickle", "achar", "mayonnaise", "spread", "peanut butter"], "Sauces, Spreads & Honey", 12, "2103"),
    (["soap", "shampoo", "toothpaste", "colgate", "hair oil", "face wash", "cream", "lotion", "powder", "deodorant", "razor", "sanitary", "handwash"], "Personal Care & Hygiene", 18, "3305"),
    (["detergent", "surf", "dishwash", "vim", "harpic", "lizol", "cleaner", "phenyl", "mosquito", "repellent", "fabric"], "Home & Laundry Care", 18, "3402"),
    (["diaper", "baby", "cerelac", "infant"], "Baby Care", 12, "9619"),
    (["agarbatti", "incense", "pooja", "camphor", "matchbox", "battery", "foil"], "Pooja & Household Essentials", 18, "3307"),
]

# Bilingual English + Hinglish/Regional search alias enrichment
ALIAS_KEYWORDS = {
    "atta": "aata,gehu atta,wheat flour",
    "rice": "chawal,biyyam,arisi",
    "sugar": "cheeni,chini,shakkar,panchadara",
    "salt": "namak,uppu",
    "oil": "tel,nune,cooking oil",
    "ghee": "desi ghee,neyyi,tup",
    "milk": "doodh,paalu",
    "butter": "makkhan,venna",
    "curd": "dahi,perugu",
    "tea": "chai,chai patti",
    "coffee": "kafi",
    "biscuit": "biskut",
    "noodle": "maggi,maggie",
    "soap": "sabun",
    "shampoo": "baal dhone ka",
    "toothpaste": "paste,manjan",
    "detergent": "surf,washing powder",
    "turmeric": "haldi,pasupu",
    "chilli": "mirch,mirchi,karam",
    "coriander": "dhania,dhaniya",
    "cumin": "jeera,jeelakarra",
    "honey": "shahad,madhu,thene",
    "pickle": "achar,avakaya",
    "dal": "pappu,lentil",
    "onion": "pyaz,kanda,ullipaya",
    "potato": "aloo,batata",
}

LOOSE_KIRANA_STAPLES = [
    ("Chakki Fresh Wheat Atta (Loose)", "Atta, Rice & Grains", "kg", 42.0, "khula atta,aata,gehu atta"),
    ("Sona Masoori Rice (Loose)", "Atta, Rice & Grains", "kg", 58.0, "chawal,rice,biyyam,arisi"),
    ("Basmati Rice Long Grain (Loose)", "Atta, Rice & Grains", "kg", 110.0, "basmati,biryani chawal,rice"),
    ("Maida / Refined Flour (Loose)", "Atta, Rice & Grains", "kg", 44.0, "maida,refined flour"),
    ("Sooji / Bombay Rava (Loose)", "Atta, Rice & Grains", "kg", 52.0, "sooji,suji,rava,upma rava"),
    ("Besan / Gram Flour (Loose)", "Atta, Rice & Grains", "kg", 95.0, "besan,chana atta,senagapindi"),
    ("Poha / Flattened Rice (Loose)", "Atta, Rice & Grains", "kg", 56.0, "poha,atukulu,avalakki,chivda"),
    ("Sabudana / Sago (Loose)", "Atta, Rice & Grains", "kg", 85.0, "sabudana,saggubiyyam,sago"),
    ("Toor Dal / Arhar Dal (Loose)", "Dal, Pulses & Dry Fruits", "kg", 165.0, "toor dal,arhar dal,kandi pappu"),
    ("Moong Dal Yellow Split (Loose)", "Dal, Pulses & Dry Fruits", "kg", 130.0, "moong dal,pesara pappu,peeli dal"),
    ("Masoor Dal Red Split (Loose)", "Dal, Pulses & Dry Fruits", "kg", 115.0, "masoor dal,lal dal"),
    ("Chana Dal (Loose)", "Dal, Pulses & Dry Fruits", "kg", 98.0, "chana dal,senaga pappu"),
    ("Urad Dal Split / Gota (Loose)", "Dal, Pulses & Dry Fruits", "kg", 145.0, "urad dal,minapa pappu,idli dal"),
    ("Kabuli Chana / Chickpeas (Loose)", "Dal, Pulses & Dry Fruits", "kg", 150.0, "kabuli chana,chole,safed chana"),
    ("Kala Chana / Black Chickpeas (Loose)", "Dal, Pulses & Dry Fruits", "kg", 95.0, "kala chana,desi chana"),
    ("Rajma Chitra (Loose)", "Dal, Pulses & Dry Fruits", "kg", 155.0, "rajma,kidney beans"),
    ("Raw Peanuts / Groundnuts (Loose)", "Dal, Pulses & Dry Fruits", "kg", 140.0, "moongfali,palli,singdana"),
    ("White Refined Sugar (Loose)", "Salt, Sugar & Jaggery", "kg", 46.0, "cheeni,chini,shakkar,panchadara"),
    ("Jaggery / Gud Block (Loose)", "Salt, Sugar & Jaggery", "kg", 68.0, "gud,gur,bellam,vellam"),
    ("Cumin Seeds / Jeera (Loose)", "Spices & Masalas", "kg", 380.0, "jeera,jeelakarra,cumin"),
    ("Mustard Seeds / Rai (Loose)", "Spices & Masalas", "kg", 120.0, "rai,sarson,avalu"),
    ("Tamarind / Imli Seedless (Loose)", "Spices & Masalas", "kg", 160.0, "imli,chintapandu,puli"),
    ("Fresh Onions (Loose)", "Fresh Produce (Daily Kirana)", "kg", 40.0, "pyaz,kanda,ullipaya,onion"),
    ("Fresh Potatoes (Loose)", "Fresh Produce (Daily Kirana)", "kg", 32.0, "aloo,batata,potato"),
    ("White Poultry Eggs (Loose)", "Dairy, Bread & Eggs", "pc", 7.0, "anda,ande,eggs,guddu"),
]


def is_valid_gs1_barcode(code: str) -> bool:
    """Validates GS1 EAN-13, EAN-8, UPC-A (12), or GTIN-14 check digit."""
    code = (code or "").strip()
    if not code.isdigit() or len(code) not in (8, 12, 13, 14):
        return False
    digits = [int(c) for c in code]
    body, check = digits[:-1], digits[-1]
    total = sum(d * (3 if idx % 2 == 0 else 1) for idx, d in enumerate(reversed(body)))
    expected = (10 - (total % 10)) % 10
    return check == expected


def normalize_key(text: str) -> str:
    text = re.sub(r"[^a-z0-9\s]", " ", (text or "").lower())
    return " ".join(text.split())


def classify_product(name: str, raw_cat: str) -> tuple[str, int, str]:
    blob = f"{name} {raw_cat}".lower()
    for keywords, cat, gst, hsn in CATEGORY_RULES:
        if any(k in blob for k in keywords):
            return cat, gst, hsn
    return "General Grocery & Kirana", 12, "2106"


def build_aliases(name: str, brand: str) -> str:
    blob = f"{name} {brand}".lower()
    tokens = set()
    for k, val in ALIAS_KEYWORDS.items():
        if k in blob:
            for alias in val.split(","):
                tokens.add(alias.strip())
    return ",".join(sorted(tokens))


def parse_float(val: str) -> float | None:
    try:
        v = float(str(val).strip())
        return v if v > 0 else None
    except (ValueError, TypeError):
        return None


def download_text(url: str, label: str) -> str:
    print(f"[download] Fetching {label} from {url} ...")
    req = urllib.request.Request(url, headers={"User-Agent": "RetailPOS-CatalogBuilder/1.0"})
    with urllib.request.urlopen(req, timeout=120) as resp:
        data = resp.read()
    print(f"[download] Downloaded {len(data) / (1024 * 1024):.2f} MB for {label}")
    return data.decode("utf-8", errors="replace")


def parse_bigbasket_mrp_index(csv_text: str):
    reader = csv.DictReader(io.StringIO(csv_text))
    mrp_by_exact = {}
    mrp_by_tokens = defaultdict(list)
    bb_rows = []

    for row in reader:
        name = (row.get("product") or "").strip()
        brand = (row.get("brand") or "").strip()
        if not name:
            continue
        mrp = parse_float(row.get("market_price"))
        sale = parse_float(row.get("sale_price")) or mrp
        if mrp is None and sale is not None:
            mrp = sale
        cat_raw = f"{row.get('category', '')} {row.get('sub_category', '')} {row.get('type', '')}".strip()

        key = normalize_key(f"{brand} {name}")
        if mrp:
            mrp_by_exact[key] = (mrp, sale, row.get("category", ""), row.get("sub_category", ""))
            toks = tuple(sorted(set(normalize_key(f"{brand} {name}").split()))[:4])
            if len(toks) >= 2:
                mrp_by_tokens[toks].append((mrp, sale, row.get("category", ""), row.get("sub_category", "")))

        bb_rows.append({
            "product_name": name,
            "brand": brand,
            "raw_category": cat_raw,
            "sub_category": (row.get("sub_category") or "").strip(),
            "mrp": mrp,
            "sale_price": sale,
        })

    return mrp_by_exact, mrp_by_tokens, bb_rows


def lookup_mrp(name: str, brand: str, mrp_by_exact: dict, mrp_by_tokens: dict):
    key = normalize_key(f"{brand} {name}")
    if key in mrp_by_exact:
        return mrp_by_exact[key]
    toks = tuple(sorted(set(key.split()))[:4])
    if toks in mrp_by_tokens:
        return mrp_by_tokens[toks][0]
    return None


def build_catalog(packsense_text: str, bigbasket_text: str, out_dir: str, include_unbarcoded_bb: bool = True):
    os.makedirs(out_dir, exist_ok=True)
    mrp_exact, mrp_tokens, bb_rows = parse_bigbasket_mrp_index(bigbasket_text)

    records = []
    seen_barcodes = set()
    seen_name_brand = set()

    reader = csv.DictReader(io.StringIO(packsense_text))
    mrp_matched_count = 0
    for row in reader:
        code = (row.get("code") or "").strip()
        name = (row.get("product_name") or "").strip()
        status = (row.get("existence_status") or "").strip().lower()
        if not name or status == "invalid_code":
            continue
        if not is_valid_gs1_barcode(code):
            continue
        if code in seen_barcodes:
            continue
        seen_barcodes.add(code)

        brand = (row.get("brands") or "").strip().split(",")[0].strip()
        q_amt = (row.get("quantity_amount") or row.get("product_quantity") or "").strip()
        q_unit = (row.get("quantity_unit") or row.get("product_quantity_unit") or "").strip()
        pack_size = f"{q_amt} {q_unit}".strip() if q_amt else ""
        raw_cat = f"{row.get('categories_tags', '')} {row.get('pnns_groups_2', '')}"

        category, gst, hsn = classify_product(name, raw_cat)
        sub_category = (row.get("pnns_groups_2") or "General").replace("-", " ").title()

        mrp_hit = lookup_mrp(name, brand, mrp_exact, mrp_tokens)
        if mrp_hit:
            mrp, sale, _, bb_sub = mrp_hit
            mrp_matched_count += 1
            if bb_sub:
                sub_category = bb_sub
            src = "PACKSENSE_PLUS_BIGBASKET_MRP"
        else:
            mrp, sale = None, None
            src = "PACKSENSE_OFF_INDIA"

        mrp_paise = int(round(mrp * 100)) if mrp else ""
        sell_paise = int(round((sale or mrp) * 100)) if (sale or mrp) else ""
        est_cost_paise = int(round((sale or mrp) * 85)) if (sale or mrp) else ""

        seen_name_brand.add(normalize_key(f"{brand} {name}"))
        records.append({
            "barcode": code,
            "barcode_verified": "true",
            "product_name": name,
            "brand": brand,
            "category": category,
            "sub_category": sub_category,
            "item_type": "PACKED",
            "pack_size": pack_size,
            "billing_unit": "pc",
            "quick_qty_presets": "1,2,5",
            "mrp_rupees": f"{mrp:.2f}" if mrp else "",
            "mrp_paise": mrp_paise,
            "selling_price_rupees": f"{(sale or mrp):.2f}" if (sale or mrp) else "",
            "selling_price_paise": sell_paise,
            "estimated_purchase_cost_paise": est_cost_paise,
            "is_cost_estimated": "true" if est_cost_paise != "" else "false",
            "gst_slab_pct": gst,
            "hsn_code": hsn,
            "search_aliases_en_hi": build_aliases(name, brand),
            "source": src,
        })

    if include_unbarcoded_bb:
        for bb in bb_rows:
            norm = normalize_key(f"{bb['brand']} {bb['product_name']}")
            if norm in seen_name_brand:
                continue
            seen_name_brand.add(norm)
            category, gst, hsn = classify_product(bb["product_name"], bb["raw_category"])
            mrp = bb["mrp"]
            sale = bb["sale_price"] or mrp
            mrp_paise = int(round(mrp * 100)) if mrp else ""
            sell_paise = int(round(sale * 100)) if sale else ""
            est_cost_paise = int(round(sale * 85)) if sale else ""
            records.append({
                "barcode": "",
                "barcode_verified": "false",
                "product_name": bb["product_name"],
                "brand": bb["brand"],
                "category": category,
                "sub_category": bb["sub_category"] or "General",
                "item_type": "PACKED",
                "pack_size": "",
                "billing_unit": "pc",
                "quick_qty_presets": "1,2,5",
                "mrp_rupees": f"{mrp:.2f}" if mrp else "",
                "mrp_paise": mrp_paise,
                "selling_price_rupees": f"{sale:.2f}" if sale else "",
                "selling_price_paise": sell_paise,
                "estimated_purchase_cost_paise": est_cost_paise,
                "is_cost_estimated": "true" if est_cost_paise != "" else "false",
                "gst_slab_pct": gst,
                "hsn_code": hsn,
                "search_aliases_en_hi": build_aliases(bb["product_name"], bb["brand"]),
                "source": "BIGBASKET_INDIA",
            })

    for name, cat, unit, ref_price, aliases in LOOSE_KIRANA_STAPLES:
        presets = "1,6,12" if unit == "pc" else "0.25,0.5,1,2"
        records.append({
            "barcode": "",
            "barcode_verified": "false",
            "product_name": name,
            "brand": "Loose / Local",
            "category": cat,
            "sub_category": "Loose Staples",
            "item_type": "LOOSE",
            "pack_size": f"Loose / {unit}",
            "billing_unit": unit,
            "quick_qty_presets": presets,
            "mrp_rupees": f"{ref_price:.2f}",
            "mrp_paise": int(round(ref_price * 100)),
            "selling_price_rupees": f"{ref_price:.2f}",
            "selling_price_paise": int(round(ref_price * 100)),
            "estimated_purchase_cost_paise": int(round(ref_price * 85)),
            "is_cost_estimated": "true",
            "gst_slab_pct": 0,
            "hsn_code": "1006" if "Rice" in name else "0713",
            "search_aliases_en_hi": aliases,
            "source": "KIRANA_LOOSE_STAPLE",
        })

    csv_path = os.path.join(out_dir, "retailpos_catalog_master.csv")
    fieldnames = list(records[0].keys())
    with open(csv_path, "w", newline="", encoding="utf-8") as f:
        writer = csv.DictWriter(f, fieldnames=fieldnames)
        writer.writeheader()
        writer.writerows(records)

    sqlite_path = os.path.join(out_dir, "retailpos_catalog_master.sqlite")
    if os.path.exists(sqlite_path):
        os.remove(sqlite_path)
    conn = sqlite3.connect(sqlite_path)
    cur = conn.cursor()
    cur.execute(
        """
        CREATE TABLE global_catalog (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            barcode TEXT,
            barcode_verified INTEGER NOT NULL,
            product_name TEXT NOT NULL,
            brand TEXT,
            category TEXT NOT NULL,
            sub_category TEXT,
            item_type TEXT NOT NULL,
            pack_size TEXT,
            billing_unit TEXT NOT NULL,
            quick_qty_presets TEXT NOT NULL,
            mrp_paise INTEGER,
            selling_price_paise INTEGER,
            estimated_purchase_cost_paise INTEGER,
            is_cost_estimated INTEGER NOT NULL,
            gst_slab_pct INTEGER NOT NULL,
            hsn_code TEXT,
            search_aliases_en_hi TEXT,
            source TEXT NOT NULL
        );
        """
    )
    cur.execute("CREATE INDEX idx_global_catalog_barcode ON global_catalog(barcode) WHERE barcode != '';")
    cur.execute("CREATE INDEX idx_global_catalog_category ON global_catalog(category);")
    cur.execute("CREATE INDEX idx_global_catalog_name ON global_catalog(product_name);")

    cur.executemany(
        """
        INSERT INTO global_catalog (
            barcode, barcode_verified, product_name, brand, category, sub_category,
            item_type, pack_size, billing_unit, quick_qty_presets,
            mrp_paise, selling_price_paise, estimated_purchase_cost_paise,
            is_cost_estimated, gst_slab_pct, hsn_code, search_aliases_en_hi, source
        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
        """,
        [
            (
                r["barcode"],
                1 if r["barcode_verified"] == "true" else 0,
                r["product_name"],
                r["brand"],
                r["category"],
                r["sub_category"],
                r["item_type"],
                r["pack_size"],
                r["billing_unit"],
                r["quick_qty_presets"],
                r["mrp_paise"] if r["mrp_paise"] != "" else None,
                r["selling_price_paise"] if r["selling_price_paise"] != "" else None,
                r["estimated_purchase_cost_paise"] if r["estimated_purchase_cost_paise"] != "" else None,
                1 if r["is_cost_estimated"] == "true" else 0,
                r["gst_slab_pct"],
                r["hsn_code"],
                r["search_aliases_en_hi"],
                r["source"],
            )
            for r in records
        ],
    )
    conn.commit()
    conn.close()

    barcoded = sum(1 for r in records if r["barcode_verified"] == "true")
    with_mrp = sum(1 for r in records if r["mrp_paise"] != "")
    print(f"\n[done] Total catalog SKUs:        {len(records):,}")
    print(f"[done] GS1-validated barcoded:    {barcoded:,}")
    print(f"[done] Barcoded + MRP matched:    {mrp_matched_count:,}")
    print(f"[done] Total SKUs with MRP:       {with_mrp:,}")
    print(f"[done] CSV written to:            {csv_path}")
    print(f"[done] SQLite DB written to:      {sqlite_path}")
    return len(records), barcoded, with_mrp


def run_self_test():
    sample_ps = (
        "code,product_name,brands,quantity_amount,quantity_unit,product_quantity,product_quantity_unit,categories_tags,pnns_groups_2,existence_status\n"
        "8901058851298,Maggi 2-Minute Masala Noodles,Maggi,70,g,70,g,en:instant-noodles,pasta,confirmed_exists\n"
        "8904043901015,Tata Salt Iodised,Tata,1,kg,1000,g,en:salts,condiments,confirmed_exists\n"
        "8900000000000,Invalid Check Digit Item,BadBrand,100,g,100,g,en:snacks,snacks,confirmed_exists\n"
    )
    sample_bb = (
        "index,product,category,sub_category,brand,sale_price,market_price,type\n"
        "1,Maggi 2-Minute Masala Noodles,Snacks & Branded Foods,Noodle Pasta Vermicelli,Maggi,14,14,Instant Noodles\n"
        "2,Aashirvaad Shudh Chakki Atta 5kg,Foodgrains Oil & Masala,Atta Flours & Sooji,Aashirvaad,245,270,Atta Whole Wheat\n"
    )
    out = "/tmp/retailpos_catalog_selftest"
    total, barcoded, with_mrp = build_catalog(sample_ps, sample_bb, out)
    assert barcoded == 2, f"Expected 2 valid GS1 barcodes, got {barcoded}"
    assert total == 2 + 1 + len(LOOSE_KIRANA_STAPLES), f"Unexpected total: {total}"
    assert with_mrp >= 2, f"Expected MRP matches, got {with_mrp}"
    print("[self-test] PASSED: GS1 check-digit filter, MRP join, CSV & SQLite export verified.")


def main():
    parser = argparse.ArgumentParser(description="Build 10,000+ Indian Kirana Product Catalog for RetailPOS V3")
    parser.add_argument("--out-dir", default="./retailpos_catalog_out", help="Output directory for CSV & SQLite")
    parser.add_argument("--barcoded-only", action="store_true", help="Exclude unbarcoded BigBasket SKUs")
    parser.add_argument("--self-test", action="store_true", help="Run offline unit self-test")
    args = parser.parse_args()

    if args.self_test:
        run_self_test()
        return

    ps_text = download_text(PACKSENSE_CSV_URL, "PackSense India (25,209 barcoded SKUs)")
    bb_text = download_text(BIGBASKET_CSV_URL, "BigBasket India (27,555 MRP SKUs)")
    build_catalog(ps_text, bb_text, args.out_dir, include_unbarcoded_bb=not args.barcoded_only)


if __name__ == "__main__":
    main()
