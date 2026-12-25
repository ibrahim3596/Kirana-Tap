#!/usr/bin/env python3
"""
Clean, deduplicate, reclassify, and enrich KiranaTap's bundled offline catalog:
  app/src/main/assets/catalog/global_catalog.sqlite.gz

Idempotent: safe to re-run directly on the existing .sqlite.gz asset.
"""

from __future__ import annotations

import gzip
import html
import os
import re
import sqlite3
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
ASSET_GZ = ROOT / "app" / "src" / "main" / "assets" / "catalog" / "global_catalog.sqlite.gz"

# Acronyms & brand codes preserved in UPPERCASE when Title-Casing noisy names.
PRESERVE_UPPER = {
    "SGP", "MTR", "MDH", "ITC", "HUL", "GL", "MRP", "LED", "USB", "UHT", "BBQ",
    "MSG", "ORS", "SPF", "XL", "XXL", "XXXL", "HP", "LG", "BB", "DM", "JK",
    "P&G", "GSK", "II", "III", "IV", "A2", "B12", "D3", "H2O", "UV", "TV",
    "RO", "AC", "DC", "DIY", "FSSA", "FSSAI", "ISO", "GI", "OM", "SK", "MK",
    "RK", "AK", "VR", "SR", "KLF", "NPL", "GRB", "RKG", "ID", "LML", "TR",
}

SMALL_WORDS = {"of", "and", "in", "for", "with", "to", "by", "on", "at", "a", "an", "the", "per"}

IMPERIAL_PACK_RE = re.compile(r"(?:\bfl\.?[\s_]*oz\b|\boz\b|\blbs?\b|\bpounds?\b)", re.I)
IMPERIAL_NAME_RE = re.compile(r"\b\d+(?:\.\d+)?\s*(?:fl\.?\s*oz|oz|lbs?)\b", re.I)
OCR_BOILERPLATE_RE = re.compile(
    r"use by|best before|toll free|fssai|mrp rs|exp\.?\s*date|\[removed\]", re.I
)
DUMMY_BARCODE_RE = re.compile(r"^123456789")
MAX_PRODUCT_NAME_LEN = 100
BOGUS_PACK_SET = {
    "0", "0 g", "0g", "0 ml", "0ml", "0 kg", "0kg", "0 l", "0l", "0 pc", "0 pcs",
    "unknown", "n/a", "na", "none", "null", "-", "--", ".", "?",
}
TRAILING_PAREN_COUNT_RE = re.compile(r"\s*\(\d{1,3}\)\s*$")
WHITESPACE_RE = re.compile(r"\s+")
PACK_UNIT_TOKEN_RE = re.compile(r"^(\d+(?:\.\d+)?)(g|gm|gms|kg|ml|l|ltr|pc|pcs)$", re.I)

MISCLASSIFIED_CATS = {
    "Cold Drinks, Water & Juices",
    "Chocolates & Confectionery",
    "Edible Oils & Ghee",
    "Dal, Pulses & Dry Fruits",
}

OIL_KEEP_RE = re.compile(r"\b(oil|ghee|vanaspati|butter|lard|tallow|fat|tel|nune)\b", re.I)

SPICE_RE = re.compile(
    r"\b(masala|haldi|turmeric|mirch|mirchi|chilli|chili|jeera|cumin|dhaniya|"
    r"coriander|elaichi|cardamom|laung|clove|dalchini|cinnamon|hing|asafoetida|"
    r"spice|spices|garam|sambar powder|rasam powder|pepper powder|kasuri methi|"
    r"methi|ajwain|saunf|fennel|mustard seed|rai|tamarind|imli|curry powder|"
    r"biryani powder|pav bhaji|chole masala|chana masala|meat masala|chicken masala|"
    r"turmeric powder)\b",
    re.I,
)

PULSE_RE = re.compile(
    r"\b(dal|dhal|chana|channa|rajma|moong|mung|urad|masoor|toor|arhar|kabuli|"
    r"chole|chickpea|chickpeas|lobia|moth bean|matki|green gram|black gram|"
    r"bengal gram|red lentil|split pea|dalia|putnalu|peas dry|dry peas)\b",
    re.I,
)

PULSE_SWEET_EXCLUDE_RE = re.compile(
    r"\b(barfi|burfi|ladoo|laddu|halwa|soan|chikki|mysore pak|chocolate|candy|cookie|biscuit|cake)\b",
    re.I,
)

GRAIN_RE = re.compile(
    r"\b(atta|aata|wheat flour|rice|chawal|basmati|sona masoori|kolam|ponni|idli rice|"
    r"poha|aval|atukulu|rava|sooji|suji|semolina|besan|gram flour|maida|daliya|"
    r"broken wheat|sabudana|sago|jowar|bajra|ragi|millet|foxtail|little millet|"
    r"barnyard|oats|quinoa|corn flour|rice flour|ragi flour|jowar flour)\b",
    re.I,
)

# 75 Essential Indian Kirana Loose Staples
# Tuple: (product_name, category, sub_category, billing_unit, quick_qty_presets, indicative_mrp_paise, gst_pct, hsn, aliases)
LOOSE_STAPLES = [
    # --- Dals & Pulses (15) ---
    ("Chana Dal (Loose)", "Dal, Pulses & Dry Fruits", "Dals & Pulses", "kg", "0.25,0.5,1,2", 9800, 0, "0713", "chana dal,senaga pappu,chana,bengal gram split,kadalai paruppu"),
    ("Kabuli Chana (Loose)", "Dal, Pulses & Dry Fruits", "Dals & Pulses", "kg", "0.25,0.5,1,2", 15000, 0, "0713", "kabuli chana,white chana,safed chana,chole,chickpeas,tellasanagalu"),
    ("Kala Chana (Loose)", "Dal, Pulses & Dry Fruits", "Dals & Pulses", "kg", "0.25,0.5,1,2", 9500, 0, "0713", "kala chana,black chana,desi chana,bengal gram whole,nalla sanagalu"),
    ("Toor Dal (Loose)", "Dal, Pulses & Dry Fruits", "Dals & Pulses", "kg", "0.25,0.5,1,2", 16500, 0, "0713", "toor dal,arhar dal,kandi pappu,tuvar dal,thuvaram paruppu"),
    ("Moong Dal (Loose)", "Dal, Pulses & Dry Fruits", "Dals & Pulses", "kg", "0.25,0.5,1,2", 13000, 0, "0713", "moong dal,pesara pappu,yellow moong,peeli dal,green gram split"),
    ("Whole Green Moong (Loose)", "Dal, Pulses & Dry Fruits", "Dals & Pulses", "kg", "0.25,0.5,1,2", 12500, 0, "0713", "green moong,sabut moong,pesalu,whole green gram"),
    ("Masoor Dal (Loose)", "Dal, Pulses & Dry Fruits", "Dals & Pulses", "kg", "0.25,0.5,1,2", 11500, 0, "0713", "masoor dal,red lentil,lal dal,errapappu"),
    ("Whole Masoor (Loose)", "Dal, Pulses & Dry Fruits", "Dals & Pulses", "kg", "0.25,0.5,1,2", 11000, 0, "0713", "sabut masoor,kali masoor,whole red lentil"),
    ("Urad Dal (Loose)", "Dal, Pulses & Dry Fruits", "Dals & Pulses", "kg", "0.25,0.5,1,2", 14500, 0, "0713", "urad dal,minapa pappu,idli dal,split urad,ulundhu"),
    ("Whole Urad Gota (Loose)", "Dal, Pulses & Dry Fruits", "Dals & Pulses", "kg", "0.25,0.5,1,2", 15000, 0, "0713", "urad gota,minapa gullu,sabut urad white,idli urad"),
    ("Whole Black Urad (Loose)", "Dal, Pulses & Dry Fruits", "Dals & Pulses", "kg", "0.25,0.5,1,2", 14000, 0, "0713", "kali urad,sabut kala urad,makhani dal,nalla minapappu"),
    ("Rajma (Loose)", "Dal, Pulses & Dry Fruits", "Dals & Pulses", "kg", "0.25,0.5,1,2", 15500, 0, "0713", "rajma,rajma chitra,kidney beans,red kidney beans"),
    ("Lobia / Black Eyed Peas (Loose)", "Dal, Pulses & Dry Fruits", "Dals & Pulses", "kg", "0.25,0.5,1,2", 12000, 0, "0713", "lobia,chawli,alasandalu,black eyed peas,bobbarlu"),
    ("Roasted Chana / Dalia (Loose)", "Dal, Pulses & Dry Fruits", "Dals & Pulses", "kg", "0.25,0.5,1,2", 11000, 0, "0713", "roasted chana,dalia,putnalu,bhuna chana,pottukadalai,chutney dal"),
    ("Dry Green Peas / Matar (Loose)", "Dal, Pulses & Dry Fruits", "Dals & Pulses", "kg", "0.25,0.5,1,2", 9500, 0, "0713", "dry matar,batani,pachai pattani,dried green peas,ragda peas"),

    # --- Grains, Rice & Flours (20) ---
    ("Sona Masoori Rice (Loose)", "Atta, Rice & Grains", "Rice", "kg", "0.25,0.5,1,2", 5800, 0, "1006", "sona masoori,biyyam,chawal,rice,arisi,daily rice"),
    ("Basmati Rice (Loose)", "Atta, Rice & Grains", "Rice", "kg", "0.25,0.5,1,2", 11000, 0, "1006", "basmati,biryani chawal,basmati biyyam,long grain rice"),
    ("Kolam Rice (Loose)", "Atta, Rice & Grains", "Rice", "kg", "0.25,0.5,1,2", 6400, 0, "1006", "kolam,surti kolam,wada kolam,chawal,rice"),
    ("Idli Rice / Boiled Rice (Loose)", "Atta, Rice & Grains", "Rice", "kg", "0.25,0.5,1,2", 4800, 0, "1006", "idli rice,parboiled rice,ukda chawal,dosa rice,puzhungal arisi"),
    ("Brown Rice (Loose)", "Atta, Rice & Grains", "Rice", "kg", "0.25,0.5,1,2", 9000, 0, "1006", "brown rice,mudi biyyam,unpolished rice"),
    ("Wheat Atta (Loose)", "Atta, Rice & Grains", "Flours & Atta", "kg", "0.25,0.5,1,2", 4200, 0, "1101", "wheat atta,gehu,godhuma pindi,chakki atta,aata,khula atta"),
    ("Besan (Loose)", "Atta, Rice & Grains", "Flours & Atta", "kg", "0.25,0.5,1,2", 9500, 0, "1106", "besan,chana flour,senaga pindi,gram flour,kadalai maavu"),
    ("Rava / Sooji (Loose)", "Atta, Rice & Grains", "Flours & Atta", "kg", "0.25,0.5,1,2", 5200, 0, "1103", "rava,sooji,suji,bombay rava,upma rava,semolina"),
    ("Idli Rava (Loose)", "Atta, Rice & Grains", "Flours & Atta", "kg", "0.25,0.5,1,2", 5000, 0, "1103", "idli rava,rice rava,biyyapu rava"),
    ("Maida (Loose)", "Atta, Rice & Grains", "Flours & Atta", "kg", "0.25,0.5,1,2", 4400, 0, "1101", "maida,refined flour,all purpose flour"),
    ("Rice Flour (Loose)", "Atta, Rice & Grains", "Flours & Atta", "kg", "0.25,0.5,1,2", 5200, 0, "1102", "rice flour,chawal ka atta,biyyam pindi,arisi maavu"),
    ("Ragi Flour (Loose)", "Atta, Rice & Grains", "Flours & Atta", "kg", "0.25,0.5,1,2", 6800, 0, "1102", "ragi flour,ragi pindi,nachni atta,finger millet flour"),
    ("Jowar Flour (Loose)", "Atta, Rice & Grains", "Flours & Atta", "kg", "0.25,0.5,1,2", 6500, 0, "1102", "jowar flour,jonna pindi,jowari atta,sorghum flour"),
    ("Bajra Flour (Loose)", "Atta, Rice & Grains", "Flours & Atta", "kg", "0.25,0.5,1,2", 6200, 0, "1102", "bajra flour,sajja pindi,pearl millet flour"),
    ("Poha (Loose)", "Atta, Rice & Grains", "Flattened & Dry Grains", "kg", "0.25,0.5,1,2", 5600, 0, "1104", "poha,atukulu,aval,avalakki,flattened rice,chivda,thick poha"),
    ("Thin Poha (Loose)", "Atta, Rice & Grains", "Flattened & Dry Grains", "kg", "0.25,0.5,1,2", 6200, 0, "1104", "thin poha,patla poha,sanna atukulu,nylon poha"),
    ("Sabudana (Loose)", "Atta, Rice & Grains", "Flattened & Dry Grains", "kg", "0.25,0.5,1,2", 8500, 0, "1903", "sabudana,saggubiyyam,sago,javvarisi,tapioca pearls"),
    ("Daliya / Broken Wheat (Loose)", "Atta, Rice & Grains", "Flattened & Dry Grains", "kg", "0.25,0.5,1,2", 5400, 0, "1103", "daliya,dalia wheat,godhuma rava,bansi rava,broken wheat,lapsi"),
    ("Vermicelli / Seviyan (Loose)", "Atta, Rice & Grains", "Flattened & Dry Grains", "kg", "0.25,0.5,1,2", 8000, 0, "1902", "seviyan,semiya,vermicelli,roasted semiya"),
    ("Whole Wheat Grains (Loose)", "Atta, Rice & Grains", "Flattened & Dry Grains", "kg", "0.25,0.5,1,2", 3600, 0, "1001", "gehu,wheat,godhumalu,whole wheat"),

    # --- Essentials, Sweeteners, Nuts & Oils (16) ---
    ("Sugar (Loose)", "Salt, Sugar & Jaggery", "Sugar & Jaggery", "kg", "0.25,0.5,1,2", 4600, 5, "1701", "sugar,cheeni,chini,shakkar,panchadara,sakkara,white sugar"),
    ("Jaggery (Loose)", "Salt, Sugar & Jaggery", "Sugar & Jaggery", "kg", "0.25,0.5,1,2", 6800, 0, "1701", "jaggery,gud,gur,bellam,vellam"),
    ("Jaggery Powder (Loose)", "Salt, Sugar & Jaggery", "Sugar & Jaggery", "kg", "0.25,0.5,1,2", 8500, 0, "1701", "jaggery powder,bellam podi,gud powder,shakkar powder"),
    ("Crystal Salt / Kallu Uppu (Loose)", "Salt, Sugar & Jaggery", "Salt", "kg", "0.25,0.5,1,2", 2200, 0, "2501", "rock salt,crystal salt,kallu uppu,dali namak,sea salt"),
    ("Rock Salt / Sendha Namak (Loose)", "Salt, Sugar & Jaggery", "Salt", "kg", "0.25,0.5,1,2", 6000, 0, "2501", "sendha namak,saindhava lavanam,fasting salt,upvas salt"),
    ("Peanuts (Loose)", "Dal, Pulses & Dry Fruits", "Nuts & Dry Fruits", "kg", "0.25,0.5,1,2", 14000, 0, "1202", "peanuts,moongfali,palli,shengdana,groundnuts,verusenaga"),
    ("Tamarind (Loose)", "Spices & Masalas", "Whole Spices", "kg", "0.25,0.5,1,2", 16000, 0, "0813", "tamarind,imli,chintapandu,puli,seedless tamarind"),
    ("Dry Coconut / Copra (Loose)", "Dal, Pulses & Dry Fruits", "Nuts & Dry Fruits", "kg", "0.25,0.5,1,2", 26000, 0, "0801", "dry coconut,copra,kobbari,sukha nariyal,gola"),
    ("Cashew / Kaju (Loose)", "Dal, Pulses & Dry Fruits", "Nuts & Dry Fruits", "kg", "0.25,0.5,1,2", 90000, 5, "0801", "cashew,kaju,jeedipappu,mundhiri"),
    ("Almonds / Badam (Loose)", "Dal, Pulses & Dry Fruits", "Nuts & Dry Fruits", "kg", "0.25,0.5,1,2", 85000, 5, "0802", "almonds,badam,badampappu"),
    ("Raisins / Kishmish (Loose)", "Dal, Pulses & Dry Fruits", "Nuts & Dry Fruits", "kg", "0.25,0.5,1,2", 34000, 5, "0806", "raisins,kishmish,endudraksha,dry grapes,munakka"),
    ("Makhana / Fox Nuts (Loose)", "Dal, Pulses & Dry Fruits", "Nuts & Dry Fruits", "kg", "0.25,0.5,1,2", 110000, 5, "0802", "makhana,fox nuts,lotus seeds,phool makhana"),
    ("Loose Groundnut Oil", "Edible Oils & Ghee", "Cooking Oils", "L", "0.25,0.5,1,2", 17500, 5, "1508", "groundnut oil,peanut oil,moongfali tel,verusenaga nune,loose oil"),
    ("Loose Sunflower Oil", "Edible Oils & Ghee", "Cooking Oils", "L", "0.25,0.5,1,2", 14500, 5, "1512", "sunflower oil,sooryakanti nune,tel,loose oil"),
    ("Loose Mustard Oil", "Edible Oils & Ghee", "Cooking Oils", "L", "0.25,0.5,1,2", 16500, 5, "1514", "mustard oil,sarson tel,kachi ghani,avala nune,loose oil"),
    ("Loose Sesame / Gingelly Oil", "Edible Oils & Ghee", "Cooking Oils", "L", "0.25,0.5,1,2", 28000, 5, "1515", "sesame oil,til oil,gingelly oil,nuvvula nune,nallennai"),

    # --- Whole & Ground Spices (21) ---
    ("Jeera (Loose)", "Spices & Masalas", "Whole Spices", "kg", "0.25,0.5,1,2", 38000, 5, "0909", "jeera,cumin,cumin seeds,jeelakarra,jeeragam"),
    ("Mustard Seeds (Loose)", "Spices & Masalas", "Whole Spices", "kg", "0.25,0.5,1,2", 12000, 5, "1207", "mustard seeds,rai,sarson,avalu,kadugu"),
    ("Turmeric Powder (Loose)", "Spices & Masalas", "Ground Spices", "kg", "0.25,0.5,1,2", 24000, 5, "0910", "turmeric powder,haldi,pasupu,manjal podi"),
    ("Red Chilli Powder (Loose)", "Spices & Masalas", "Ground Spices", "kg", "0.25,0.5,1,2", 32000, 5, "0904", "red chilli powder,mirchi,lal mirch,karam,karappodi"),
    ("Coriander Powder (Loose)", "Spices & Masalas", "Ground Spices", "kg", "0.25,0.5,1,2", 22000, 5, "0909", "coriander powder,dhaniya,dhaniya powder,dhaniyala podi"),
    ("Whole Coriander Seeds (Loose)", "Spices & Masalas", "Whole Spices", "kg", "0.25,0.5,1,2", 18000, 5, "0909", "sabut dhaniya,coriander seeds,dhaniyalu,kothamalli"),
    ("Fenugreek Seeds / Methi (Loose)", "Spices & Masalas", "Whole Spices", "kg", "0.25,0.5,1,2", 14000, 5, "0910", "methi,fenugreek,menthulu,vendhayam"),
    ("Fennel Seeds / Saunf (Loose)", "Spices & Masalas", "Whole Spices", "kg", "0.25,0.5,1,2", 26000, 5, "0909", "saunf,fennel,sopu,sombu"),
    ("Ajwain / Carom Seeds (Loose)", "Spices & Masalas", "Whole Spices", "kg", "0.25,0.5,1,2", 34000, 5, "0910", "ajwain,carom seeds,vamu,omam"),
    ("Black Pepper / Kali Mirch (Loose)", "Spices & Masalas", "Whole Spices", "kg", "0.25,0.5,1,2", 78000, 5, "0904", "black pepper,kali mirch,miriyalu,milagu"),
    ("Dry Red Chillies (Loose)", "Spices & Masalas", "Whole Spices", "kg", "0.25,0.5,1,2", 28000, 5, "0904", "dry red chilli,sukhi lal mirch,endu mirchi,guntur mirchi"),
    ("Sesame Seeds / Til (Loose)", "Spices & Masalas", "Whole Spices", "kg", "0.25,0.5,1,2", 24000, 5, "1207", "sesame,til,nuvvulu,ellu,safed til"),
    ("Poppy Seeds / Khus Khus (Loose)", "Spices & Masalas", "Whole Spices", "kg", "0.25,0.5,1,2", 140000, 5, "1207", "khus khus,poppy seeds,gasagasalu,posto"),
    ("Green Cardamom / Elaichi (Loose)", "Spices & Masalas", "Whole Spices", "kg", "0.25,0.5,1,2", 280000, 5, "0908", "elaichi,cardamom,yalakulu,green cardamom"),
    ("Cloves / Laung (Loose)", "Spices & Masalas", "Whole Spices", "kg", "0.25,0.5,1,2", 110000, 5, "0907", "laung,cloves,lavangalu"),
    ("Cinnamon / Dalchini (Loose)", "Spices & Masalas", "Whole Spices", "kg", "0.25,0.5,1,2", 52000, 5, "0906", "dalchini,cinnamon,chekka,pattai"),
    ("Bay Leaf / Tej Patta (Loose)", "Spices & Masalas", "Whole Spices", "kg", "0.25,0.5,1,2", 26000, 5, "0910", "tej patta,bay leaf,biryani aaku"),
    ("Garam Masala (Loose)", "Spices & Masalas", "Blended Masalas", "kg", "0.25,0.5,1,2", 68000, 5, "0910", "garam masala,whole spice powder"),
    ("Sambar Powder (Loose)", "Spices & Masalas", "Blended Masalas", "kg", "0.25,0.5,1,2", 38000, 5, "0910", "sambar powder,sambar podi,rasam"),
    ("Kasuri Methi (Loose)", "Spices & Masalas", "Whole Spices", "kg", "0.25,0.5,1,2", 54000, 5, "0910", "kasuri methi,dry fenugreek leaves"),
    ("Loose Tea Leaf / Chai Patti", "Tea, Coffee & Health Drinks", "Tea", "kg", "0.25,0.5,1,2", 34000, 5, "0902", "tea,chai patti,teyaku,loose tea,assam tea,dust tea"),

    # --- Daily Counter Loose Produce / Eggs (3) ---
    ("Fresh Onions (Loose)", "Fresh Produce (Daily Kirana)", "Vegetables", "kg", "0.25,0.5,1,2", 4000, 0, "0703", "onion,pyaz,kanda,ullipaya,vengayam"),
    ("Fresh Potatoes (Loose)", "Fresh Produce (Daily Kirana)", "Vegetables", "kg", "0.25,0.5,1,2", 3200, 0, "0701", "potato,aloo,batata,bangaladumpa,urulaikizhangu"),
    ("White Poultry Eggs (Loose)", "Dairy, Bread & Eggs", "Eggs", "pc", "1,6,12,30", 700, 0, "0407", "egg,eggs,anda,ande,guddu,muttai"),
]


def smart_title_word(word: str, is_first: bool) -> str:
    stripped = word.strip("()[]{},./-")
    if not stripped:
        return word
    upper = stripped.upper()
    if upper in PRESERVE_UPPER:
        return word.replace(stripped, upper, 1)
    # Keep pack unit tokens cleanly formatted like "100g", "1kg", "500ml"
    m = PACK_UNIT_TOKEN_RE.match(stripped)
    if m:
        return word.replace(stripped, f"{m.group(1)}{m.group(2).lower()}", 1)
    lower = stripped.lower()
    if not is_first and lower in SMALL_WORDS:
        return word.replace(stripped, lower, 1)
    # Handle hyphenated words like "sugar-free" or "multi-grain"
    if "-" in stripped and not stripped.startswith("-"):
        parts = stripped.split("-")
        fixed = "-".join(smart_title_word(p, i == 0 and is_first) for i, p in enumerate(parts))
        return word.replace(stripped, fixed, 1)
    # Handle apostrophes like "let's" or "haldiram's"
    if "'" in stripped:
        parts = stripped.split("'")
        fixed = "'".join(
            parts[0].capitalize() if idx == 0 else p.lower()
            for idx, p in enumerate(parts)
        )
        return word.replace(stripped, fixed, 1)
    return word.replace(stripped, stripped.capitalize(), 1)


def is_erratic_or_lower(name: str) -> bool:
    if name == name.lower():
        return True
    words = [w.strip("()[]{},./-") for w in name.split() if any(c.isalpha() for c in w)]
    if not words:
        return False
    # All-caps long names (> 1 word, ignoring preserved acronyms)
    alpha_words = [w for w in words if w.upper() not in PRESERVE_UPPER and len(w) >= 3]
    if alpha_words and all(w.isupper() for w in alpha_words):
        return True
    # Mixed: has at least one ALL-CAPS non-acronym word AND at least one all-lower word
    has_caps = any(w.isupper() and len(w) >= 3 and w.upper() not in PRESERVE_UPPER for w in words)
    has_lower = any(w.islower() and len(w) >= 3 and w not in SMALL_WORDS for w in words)
    if has_caps and has_lower:
        return True
    # First alphabetic word starts lowercase
    if words[0][0].islower():
        return True
    return False


def clean_product_name(raw: str | None) -> str:
    if not raw:
        return ""
    name = html.unescape(raw).strip()
    name = TRAILING_PAREN_COUNT_RE.sub("", name)
    name = WHITESPACE_RE.sub(" ", name).strip()
    if is_erratic_or_lower(name):
        tokens = name.split(" ")
        name = " ".join(smart_title_word(tok, i == 0) for i, tok in enumerate(tokens))
    return name


def clean_pack_size(raw: str | None) -> str:
    if not raw:
        return ""
    pack = WHITESPACE_RE.sub(" ", raw).strip()
    if pack.lower() in BOGUS_PACK_SET:
        return ""
    return pack


def fix_category(name: str, category: str) -> str:
    if category not in MISCLASSIFIED_CATS:
        return category
    if category == "Edible Oils & Ghee" and OIL_KEEP_RE.search(name):
        return category
    if SPICE_RE.search(name):
        return "Spices & Masalas"
    if category == "Dal, Pulses & Dry Fruits":
        return category
    if PULSE_RE.search(name) and not PULSE_SWEET_EXCLUDE_RE.search(name):
        return "Dal, Pulses & Dry Fruits"
    if GRAIN_RE.search(name):
        return "Atta, Rice & Grains"
    return category


def row_rank(row: tuple) -> tuple:
    # Tuple layout:
    # (barcode, barcode_verified, product_name, brand, category, sub_category,
    #  item_type, pack_size, billing_unit, quick_qty_presets, mrp_paise,
    #  selling_price_paise, estimated_purchase_cost_paise, is_cost_estimated,
    #  gst_slab_pct, hsn_code, search_aliases_en_hi, source)
    barcode_verified = 1 if row[1] else 0
    mrp_paise = row[10] or 0
    has_mrp = 1 if mrp_paise > 0 else 0
    has_pack = 1 if (row[7] or "").strip() else 0
    has_brand = 1 if (row[3] or "").strip() else 0
    has_barcode = 1 if (row[0] or "").strip() else 0
    is_loose = 1 if row[17] == "KIRANA_LOOSE_STAPLE" else 0
    return (
        is_loose,
        1 if (barcode_verified and has_mrp) else 0,
        has_mrp,
        barcode_verified,
        has_pack,
        has_brand,
        has_barcode,
        mrp_paise,
    )


def main() -> None:
    if not ASSET_GZ.exists():
        raise FileNotFoundError(f"Asset not found: {ASSET_GZ}")

    orig_size = ASSET_GZ.stat().st_size
    with tempfile.NamedTemporaryFile(suffix=".sqlite", delete=False) as tf_in:
        in_db_path = tf_in.name
        with gzip.open(ASSET_GZ, "rb") as gz:
            tf_in.write(gz.read())

    out_db_path = in_db_path + ".clean"
    try:
        src = sqlite3.connect(in_db_path)
        cur = src.cursor()

        orig_rows = cur.execute(
            """
            SELECT barcode, barcode_verified, product_name, brand, category, sub_category,
                   item_type, pack_size, billing_unit, quick_qty_presets,
                   mrp_paise, selling_price_paise, estimated_purchase_cost_paise,
                   is_cost_estimated, gst_slab_pct, hsn_code, search_aliases_en_hi, source
            FROM global_catalog
            """
        ).fetchall()
        src.close()

        print(f"Input rows: {len(orig_rows)} (gz size: {orig_size:,} bytes)")

        removed_imperial = 0
        removed_junk = 0
        cleared_bogus_pack = 0
        cleaned_names = 0
        reclassified = 0
        removed_dupes = 0

        deduped: dict[tuple[str, str, str], tuple] = {}

        for row in orig_rows:
            (
                barcode, barcode_verified, raw_name, brand, category, sub_category,
                item_type, raw_pack, billing_unit, quick_qty_presets,
                mrp_paise, selling_price_paise, est_cost_paise,
                is_cost_estimated, gst_slab_pct, hsn_code, aliases, source,
            ) = row

            # Replace old 25 loose staples wholesale with our curated 75
            if source == "KIRANA_LOOSE_STAPLE":
                continue

            pack_str = (raw_pack or "").strip()
            name_str = html.unescape((raw_name or "")).strip()
            barcode_clean = (barcode or "").strip() or None

            # Filter dummy test barcodes (123456789*)
            if barcode_clean and DUMMY_BARCODE_RE.match(barcode_clean):
                removed_junk += 1
                continue

            # Remove foreign imperial pack rows
            if (pack_str and IMPERIAL_PACK_RE.search(pack_str)) or (
                not pack_str and IMPERIAL_NAME_RE.search(name_str)
            ):
                removed_imperial += 1
                continue
            if IMPERIAL_NAME_RE.search(name_str) and not (mrp_paise and mrp_paise > 0):
                removed_imperial += 1
                continue

            # Clear bogus pack sizes
            pack_clean = clean_pack_size(pack_str)
            if pack_str and not pack_clean:
                cleared_bogus_pack += 1

            # Clean product name (also runs html.unescape)
            name_clean = clean_product_name(name_str)
            if not name_clean:
                removed_junk += 1
                continue

            # Filter junk product names
            name_trimmed = name_clean.strip()
            if (
                name_trimmed.isdigit()
                or len(name_trimmed) <= 2
                or len(name_trimmed) > MAX_PRODUCT_NAME_LEN
                or OCR_BOILERPLATE_RE.search(name_trimmed)
            ):
                removed_junk += 1
                continue

            if name_clean != name_str:
                cleaned_names += 1

            # Clean brand HTML entities & whitespace
            brand_clean = WHITESPACE_RE.sub(" ", html.unescape((brand or ""))).strip()

            # Fix blatant category misclassifications
            cat_clean = fix_category(name_clean, category or "General Grocery & Kirana")
            if cat_clean != category:
                reclassified += 1

            cleaned_row = (
                barcode_clean,
                1 if barcode_verified else 0,
                name_clean,
                brand_clean,
                cat_clean,
                sub_category or "",
                item_type or "PACKED",
                pack_clean,
                billing_unit or "pc",
                quick_qty_presets or "1,2,5",
                mrp_paise if (mrp_paise and mrp_paise > 0) else None,
                selling_price_paise if (selling_price_paise and selling_price_paise > 0) else None,
                est_cost_paise if (est_cost_paise and est_cost_paise > 0) else None,
                1 if is_cost_estimated else 0,
                gst_slab_pct if gst_slab_pct is not None else 0,
                hsn_code or "",
                aliases or "",
                source or "PACKSENSE_OFF_INDIA",
            )

            key = (name_clean.lower(), brand_clean.lower(), pack_clean.lower())
            prev = deduped.get(key)
            if prev is None:
                deduped[key] = cleaned_row
            else:
                removed_dupes += 1
                if row_rank(cleaned_row) > row_rank(prev):
                    deduped[key] = cleaned_row

        # Insert all 75 curated Indian kirana loose staples
        loose_rows = []
        for (name, cat, sub_cat, unit, presets, mrp_paise, gst, hsn, aliases) in LOOSE_STAPLES:
            pack_label = f"Loose / {unit}"
            est_cost = int(round(mrp_paise * 0.85))
            loose_rows.append((
                None,
                0,
                name,
                "Loose / Local",
                cat,
                sub_cat,
                "LOOSE",
                pack_label,
                unit,
                presets,
                mrp_paise,
                mrp_paise,
                est_cost,
                1,
                gst,
                hsn,
                aliases,
                "KIRANA_LOOSE_STAPLE",
            ))

        final_rows = list(deduped.values()) + loose_rows

        if os.path.exists(out_db_path):
            os.remove(out_db_path)
        dst = sqlite3.connect(out_db_path)
        dcur = dst.cursor()
        dcur.execute(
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
            )
            """
        )
        dcur.executemany(
            """
            INSERT INTO global_catalog (
                barcode, barcode_verified, product_name, brand, category, sub_category,
                item_type, pack_size, billing_unit, quick_qty_presets,
                mrp_paise, selling_price_paise, estimated_purchase_cost_paise,
                is_cost_estimated, gst_slab_pct, hsn_code, search_aliases_en_hi, source
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """,
            final_rows,
        )
        dcur.execute("CREATE INDEX idx_global_catalog_barcode ON global_catalog(barcode) WHERE barcode IS NOT NULL")
        dcur.execute("CREATE INDEX idx_global_catalog_name ON global_catalog(product_name)")
        dcur.execute("CREATE INDEX idx_global_catalog_brand ON global_catalog(brand)")
        dcur.execute("CREATE INDEX idx_global_catalog_category ON global_catalog(category)")
        dcur.execute("CREATE INDEX idx_global_catalog_item_type ON global_catalog(item_type)")
        dcur.execute("CREATE INDEX idx_global_catalog_mrp ON global_catalog(mrp_paise)")
        dst.commit()
        dcur.execute("VACUUM")
        dcur.execute("ANALYZE")
        dst.commit()

        # Quick sanity preview for "chana"
        print(f"Removed imperial rows:  {removed_imperial}")
        print(f"Removed junk/OCR rows:  {removed_junk}")
        print(f"Cleared bogus pack:     {cleared_bogus_pack}")
        print(f"Cleaned product names:  {cleaned_names}")
        print(f"Reclassified rows:      {reclassified}")
        print(f"Removed duplicates:     {removed_dupes}")
        print(f"Curated loose staples:  {len(loose_rows)}")
        print(f"Final total rows:       {len(final_rows)}")
        print("\nTop 12 'chana' results (using v2 ranking):")
        chana_preview = dcur.execute(
            """
            SELECT product_name, brand, pack_size, category, mrp_paise, source
            FROM global_catalog
            WHERE product_name LIKE '%chana%' OR brand LIKE '%chana%' OR search_aliases_en_hi LIKE '%chana%'
            ORDER BY
                CASE WHEN source = 'KIRANA_LOOSE_STAPLE' THEN 0 ELSE 1 END,
                CASE WHEN LOWER(product_name) = 'chana' OR LOWER(product_name) LIKE 'chana%' THEN 0
                     WHEN LOWER(search_aliases_en_hi) LIKE 'chana%' THEN 0
                     WHEN LOWER(search_aliases_en_hi) LIKE '%,chana%' THEN 1
                     ELSE 2 END,
                CASE WHEN mrp_paise > 0 THEN 0 ELSE 1 END,
                CASE WHEN pack_size != '' AND brand != '' THEN 0
                     WHEN pack_size != '' OR brand != '' THEN 1
                     ELSE 2 END,
                product_name ASC
            LIMIT 12
            """
        ).fetchall()
        for r in chana_preview:
            print(" ", r)
        dst.close()

        # Write deterministic gzipped asset
        tmp_gz = str(ASSET_GZ) + ".tmp"
        with open(out_db_path, "rb") as fin, open(tmp_gz, "wb") as fout:
            with gzip.GzipFile(filename="", mode="wb", fileobj=fout, mtime=0, compresslevel=9) as gz:
                while True:
                    chunk = fin.read(65536)
                    if not chunk:
                        break
                    gz.write(chunk)
        os.replace(tmp_gz, ASSET_GZ)
        new_size = ASSET_GZ.stat().st_size
        print(f"\nWrote {ASSET_GZ} ({new_size:,} bytes, delta {new_size - orig_size:+,} bytes)")
    finally:
        for p in (in_db_path, out_db_path):
            if os.path.exists(p):
                os.remove(p)


if __name__ == "__main__":
    main()
