#!/usr/bin/env python3
"""
Kirana Catalog V2 Builder
-------------------------
Builds a 2-tier offline SQLite catalog (`global_catalog.sqlite.gz`) for KiranaTap:
  - Tier 1 (`KIRANA_CORE_PACKED` & `KIRANA_CORE_LOOSE`): ~2,000+ curated, real Indian
    big-kirana & general-store SKUs across 24 aisles (Pan-India + Telangana/AP/South +
    North/West/East regional brands, ₹1–₹20 counter packs, Ice Cream & Frozen,
    Stationery & School, OTC Health, Electrical/Hardware/Household, Pooja, Baby/Pet,
    and 200+ Loose kirana staples with NULL prices so shopkeepers set live rates).
    This is the ONLY tier surfaced in text search (`GlobalCatalogRepository.search`).
  - Tier 2 (`BIGBASKET_INDIA`, `PACKSENSE_OFF_INDIA`, `PACKSENSE_PLUS_BIGBASKET_MRP`):
    Preserved strictly for `findByBarcode()` camera scans, hidden from text search.
    Verified EAN barcodes from Tier 2 are also auto-linked onto matching Tier 1 SKUs.
"""

import gzip
import os
import re
import shutil
import sqlite3
from pathlib import Path

REPO_ROOT = Path(__file__).resolve().parent.parent
ASSET_GZ = REPO_ROOT / "app/src/main/assets/catalog/global_catalog.sqlite.gz"
WORK_DB = Path("/tmp/global_catalog_v2_build.sqlite")
BACKUP_SRC_DB = Path("/tmp/global_catalog_v1_src.sqlite")

# Category -> (estimated_margin_pct, default_gst_pct, default_hsn)
CATEGORY_DEFAULTS = {
    "Atta, Rice & Grains": (9, 5, "1101"),
    "Dal, Pulses & Dry Fruits": (10, 5, "0713"),
    "Edible Oils & Ghee": (7, 5, "1512"),
    "Salt, Sugar & Jaggery": (10, 5, "2501"),
    "Spices & Masalas": (16, 5, "0910"),
    "Tea, Coffee & Health Drinks": (11, 5, "0902"),
    "Dairy, Bread & Eggs": (8, 5, "0401"),
    "Noodles, Pasta & Instant Food": (11, 12, "1902"),
    "Biscuits, Cookies & Bakery": (12, 18, "1905"),
    "Snacks, Chips & Namkeen": (14, 12, "2106"),
    "Chocolates & Confectionery": (14, 18, "1806"),
    "Cold Drinks, Water & Juices": (12, 28, "2202"),
    "Sauces, Spreads & Pickles": (14, 12, "2103"),
    "Ice Cream & Frozen": (18, 18, "2105"),
    "Personal Care & Hygiene": (13, 18, "3401"),
    "Home & Laundry Care": (12, 18, "3402"),
    "Baby & Feminine Care": (12, 12, "9619"),
    "Stationery & School Supplies": (20, 12, "4820"),
    "OTC Health & First Aid": (18, 12, "3004"),
    "Pooja & Festival Essentials": (22, 5, "3307"),
    "Household, Electrical & Utility": (18, 18, "8506"),
    "Mouth Fresheners & Counter Impulse": (18, 18, "2106"),
    "Pet Care": (15, 18, "2309"),
    "Fresh & Daily Essentials": (15, 0, "0701"),
}

# Format for packed families:
# (category, sub_category, brand, base_name, aliases, [(pack_size, mrp_rs), ...], optional_gst_override)
PACKED_FAMILIES = [
    # ==================== 1. ATTA, RICE & GRAINS ====================
    ("Atta, Rice & Grains", "Atta", "Aashirvaad", "Aashirvaad Shudh Chakki Atta", "atta,aata,wheat flour,gehu,godhuma pindi", [("1 kg", 65), ("2 kg", 125), ("5 kg", 295), ("10 kg", 560)], 5),
    ("Atta, Rice & Grains", "Atta", "Aashirvaad", "Aashirvaad Select Sharbati Atta", "sharbati atta,mp atta,aashirvaad", [("1 kg", 75), ("5 kg", 345), ("10 kg", 660)], 5),
    ("Atta, Rice & Grains", "Atta", "Aashirvaad", "Aashirvaad Atta with Multigrains", "multigrain atta,healthy atta", [("1 kg", 80), ("5 kg", 365)], 5),
    ("Atta, Rice & Grains", "Atta", "Pillsbury", "Pillsbury Chakki Fresh Atta", "atta,wheat flour,pillsbury", [("1 kg", 64), ("5 kg", 290), ("10 kg", 550)], 5),
    ("Atta, Rice & Grains", "Atta", "Fortune", "Fortune Chakki Fresh Atta", "fortune atta,wheat flour,aata", [("1 kg", 62), ("5 kg", 285), ("10 kg", 540)], 5),
    ("Atta, Rice & Grains", "Atta", "Patanjali", "Patanjali Whole Wheat Chakki Atta", "patanjali atta,aata", [("1 kg", 58), ("5 kg", 265), ("10 kg", 510)], 5),
    ("Atta, Rice & Grains", "Atta", "24 Mantra", "24 Mantra Organic Whole Wheat Atta", "organic atta,24 mantra", [("1 kg", 85), ("5 kg", 395)], 5),
    ("Atta, Rice & Grains", "Basmati Rice", "India Gate", "India Gate Basmati Rice Classic", "basmati,chawal,biyyam,biryani rice", [("1 kg", 225), ("5 kg", 1090)], 5),
    ("Atta, Rice & Grains", "Basmati Rice", "India Gate", "India Gate Basmati Rice Rozana", "rozana basmati,daily rice,chawal", [("1 kg", 115), ("5 kg", 545)], 5),
    ("Atta, Rice & Grains", "Basmati Rice", "India Gate", "India Gate Basmati Rice Feast Rozzana", "basmati,biryani chawal", [("1 kg", 130), ("5 kg", 620)], 5),
    ("Atta, Rice & Grains", "Basmati Rice", "Daawat", "Daawat Traditional Basmati Rice", "daawat,basmati,biryani rice", [("1 kg", 215), ("5 kg", 1040)], 5),
    ("Atta, Rice & Grains", "Basmati Rice", "Daawat", "Daawat Rozana Super Basmati Rice", "daawat rozana,basmati chawal", [("1 kg", 110), ("5 kg", 525)], 5),
    ("Atta, Rice & Grains", "Basmati Rice", "Daawat", "Daawat Biryani Basmati Rice", "biryani rice,daawat,long grain", [("1 kg", 210), ("5 kg", 995)], 5),
    ("Atta, Rice & Grains", "Basmati Rice", "Kohinoor", "Kohinoor Super Silver Basmati Rice", "kohinoor basmati,rice,chawal", [("1 kg", 145), ("5 kg", 695)], 5),
    ("Atta, Rice & Grains", "Basmati Rice", "Fortune", "Fortune Biryani Special Basmati Rice", "fortune basmati,biryani rice", [("1 kg", 165), ("5 kg", 790)], 5),
    ("Atta, Rice & Grains", "Sona Masoori Rice", "Lalitha", "Lalitha Brand Sona Masoori Rice", "sona masoori,biyyam,telugu rice,hyderabad rice", [("5 kg", 340), ("10 kg", 660), ("25 kg", 1580)], 5),
    ("Atta, Rice & Grains", "Sona Masoori Rice", "Bell", "Bell Brand Sona Masoori Steam Rice", "bell rice,sona masoori,biyyam", [("5 kg", 350), ("10 kg", 680), ("25 kg", 1620)], 5),
    ("Atta, Rice & Grains", "Sona Masoori Rice", "Daawat", "Daawat Sona Masoori Rice", "sona masoori,south rice,biyyam", [("1 kg", 85), ("5 kg", 385), ("10 kg", 740)], 5),
    ("Atta, Rice & Grains", "Sona Masoori Rice", "24 Mantra", "24 Mantra Organic Sona Masoori Rice", "organic rice,sona masoori", [("1 kg", 115), ("5 kg", 545)], 5),
    ("Atta, Rice & Grains", "Flours & Suji", "Fortune", "Fortune Besan (Chana Dal Flour)", "besan,senaga pindi,gram flour,chana", [("500 g", 75), ("1 kg", 145)], 5),
    ("Atta, Rice & Grains", "Flours & Suji", "Tata Sampann", "Tata Sampann Fine Besan", "besan,tata besan,senaga pindi,chana", [("500 g", 80), ("1 kg", 155)], 5),
    ("Atta, Rice & Grains", "Flours & Suji", "Rajdhani", "Rajdhani Besan", "rajdhani besan,gram flour,chana", [("500 g", 72), ("1 kg", 140)], 5),
    ("Atta, Rice & Grains", "Flours & Suji", "Swastik", "Swastik Bombay Rava / Sooji", "rava,sooji,suji,upma rava,bombay rava", [("500 g", 42), ("1 kg", 80)], 5),
    ("Atta, Rice & Grains", "Flours & Suji", "Swastik", "Swastik Idli Rava", "idli rava,idly rava,telugu", [("500 g", 44), ("1 kg", 84)], 5),
    ("Atta, Rice & Grains", "Flours & Suji", "Swastik", "Swastik Maida (Refined Wheat Flour)", "maida,all purpose flour", [("500 g", 38), ("1 kg", 72)], 5),
    ("Atta, Rice & Grains", "Flours & Suji", "Swastik", "Swastik Rice Flour (Biyyam Pindi)", "rice flour,chawal atta,biyyam pindi", [("500 g", 45), ("1 kg", 85)], 5),
    ("Atta, Rice & Grains", "Flours & Suji", "Aashirvaad", "Aashirvaad Ragi Flour", "ragi,finger millet,ragi pindi,nachni", [("500 g", 55), ("1 kg", 105)], 5),
    ("Atta, Rice & Grains", "Flours & Suji", "Aashirvaad", "Aashirvaad Svasti Suji / Rava", "suji,sooji,rava", [("500 g", 45), ("1 kg", 85)], 5),
    ("Atta, Rice & Grains", "Poha & Sabudana", "Tata Sampann", "Tata Sampann Thick Poha", "poha,atukulu,aval,flattened rice", [("500 g", 58), ("1 kg", 110)], 5),
    ("Atta, Rice & Grains", "Poha & Sabudana", "Rajdhani", "Rajdhani Thick Poha", "poha,atukulu,chivda", [("500 g", 52), ("1 kg", 98)], 5),
    ("Atta, Rice & Grains", "Poha & Sabudana", "Rajdhani", "Rajdhani Sabudana (Sago)", "sabudana,saggubiyyam,sago,tapioca", [("500 g", 68), ("1 kg", 130)], 5),
    ("Atta, Rice & Grains", "Oats & Breakfast", "Quaker", "Quaker Oats", "oats,breakfast,healthy", [("200 g", 45), ("400 g", 95), ("1 kg", 199), ("1.5 kg", 285)], 5),
    ("Atta, Rice & Grains", "Oats & Breakfast", "Saffola", "Saffola Rolled Oats", "saffola oats,breakfast", [("400 g", 95), ("1 kg", 199)], 5),
    ("Atta, Rice & Grains", "Oats & Breakfast", "Saffola", "Saffola Masala Oats Classic Masala", "masala oats,saffola,instant", [("38 g", 20), ("400 g", 185), ("500 g", 220)], 12),
    ("Atta, Rice & Grains", "Oats & Breakfast", "Kellogg's", "Kellogg's Corn Flakes Original", "cornflakes,breakfast,cereal", [("25 g", 10), ("250 g", 115), ("475 g", 205), ("875 g", 345)], 18),
    ("Atta, Rice & Grains", "Oats & Breakfast", "Kellogg's", "Kellogg's Chocos", "chocos,kids cereal,chocolate", [("22 g", 10), ("125 g", 65), ("385 g", 195), ("700 g", 340)], 18),

    # ==================== 2. DAL, PULSES & DRY FRUITS ====================
    ("Dal, Pulses & Dry Fruits", "Dal", "Tata Sampann", "Tata Sampann Unpolished Toor Dal", "toor dal,arhar dal,kandi pappu,dal", [("500 g", 110), ("1 kg", 215)], 5),
    ("Dal, Pulses & Dry Fruits", "Dal", "Tata Sampann", "Tata Sampann Unpolished Moong Dal", "moong dal,pesara pappu,yellow dal", [("500 g", 95), ("1 kg", 185)], 5),
    ("Dal, Pulses & Dry Fruits", "Dal", "Tata Sampann", "Tata Sampann Unpolished Chana Dal", "chana dal,senaga pappu,bengal gram", [("500 g", 78), ("1 kg", 150)], 5),
    ("Dal, Pulses & Dry Fruits", "Dal", "Tata Sampann", "Tata Sampann Unpolished Masoor Dal", "masoor dal,red lentil,erra pappu", [("500 g", 82), ("1 kg", 160)], 5),
    ("Dal, Pulses & Dry Fruits", "Dal", "Tata Sampann", "Tata Sampann Unpolished Urad Dal Split", "urad dal,minapa pappu,dosa dal", [("500 g", 105), ("1 kg", 205)], 5),
    ("Dal, Pulses & Dry Fruits", "Dal", "Tata Sampann", "Tata Sampann Unpolished Urad Gota (Whole)", "urad gota,minapa gullu,idli dal", [("500 g", 110), ("1 kg", 215)], 5),
    ("Dal, Pulses & Dry Fruits", "Dal", "Tata Sampann", "Tata Sampann Kabuli Chana", "kabuli chana,chole,chickpeas,senagalu", [("500 g", 115), ("1 kg", 225)], 5),
    ("Dal, Pulses & Dry Fruits", "Dal", "Tata Sampann", "Tata Sampann Kala Chana", "kala chana,brown chana,senagalu", [("500 g", 78), ("1 kg", 150)], 5),
    ("Dal, Pulses & Dry Fruits", "Dal", "Tata Sampann", "Tata Sampann Rajma Chitra", "rajma,kidney beans", [("500 g", 115), ("1 kg", 220)], 5),
    ("Dal, Pulses & Dry Fruits", "Dal", "Tenali Double Horse", "Tenali Double Horse Urad Gota", "tenali double horse,minapa gullu,urad dal,idli", [("500 g", 112), ("1 kg", 218)], 5),
    ("Dal, Pulses & Dry Fruits", "Dal", "Tenali Double Horse", "Tenali Double Horse Toor Dal", "tenali double horse,kandi pappu,toor dal", [("500 g", 108), ("1 kg", 210)], 5),
    ("Dal, Pulses & Dry Fruits", "Dal", "Tenali Double Horse", "Tenali Double Horse Moong Dal", "tenali double horse,pesara pappu,moong", [("500 g", 96), ("1 kg", 188)], 5),
    ("Dal, Pulses & Dry Fruits", "Dal", "Tenali Double Horse", "Tenali Double Horse Chana Dal", "tenali double horse,senaga pappu,chana", [("500 g", 76), ("1 kg", 148)], 5),
    ("Dal, Pulses & Dry Fruits", "Dal", "Tenali Double Horse", "Tenali Double Horse Minapa Pappu Split", "minapa pappu,urad split,tenali", [("500 g", 108), ("1 kg", 210)], 5),
    ("Dal, Pulses & Dry Fruits", "Dry Fruits", "Happilo", "Happilo Premium California Almonds (Badam)", "badam,almonds,dry fruit", [("100 g", 135), ("200 g", 265), ("500 g", 620)], 12),
    ("Dal, Pulses & Dry Fruits", "Dry Fruits", "Happilo", "Happilo Premium Whole Cashews (Kaju)", "kaju,cashew,jeedipappu,dry fruit", [("100 g", 145), ("200 g", 285), ("500 g", 680)], 12),
    ("Dal, Pulses & Dry Fruits", "Dry Fruits", "Happilo", "Happilo Premium Raisins (Kishmish)", "kishmish,raisins,draksha", [("100 g", 65), ("250 g", 155)], 12),
    ("Dal, Pulses & Dry Fruits", "Dry Fruits", "Happilo", "Happilo Roasted & Salted Pistachios (Pista)", "pista,pistachio,dry fruit", [("100 g", 175), ("200 g", 340)], 12),
    ("Dal, Pulses & Dry Fruits", "Dry Fruits", "Lion", "Lion Seedless Dates (Khajoor)", "dates,khajoor,kharjura,lion", [("250 g", 105), ("500 g", 195), ("1 kg", 370)], 12),
    ("Dal, Pulses & Dry Fruits", "Dry Fruits", "Tata Sampann", "Tata Sampann California Almonds", "badam,almonds,tata", [("200 g", 255), ("500 g", 595)], 12),
    ("Dal, Pulses & Dry Fruits", "Dry Fruits", "Tata Sampann", "Tata Sampann Whole Cashews", "kaju,cashew,tata", [("200 g", 275), ("500 g", 650)], 12),
    ("Dal, Pulses & Dry Fruits", "Soya", "Nutrela", "Nutrela Soya Chunks", "soya chunks,meal maker,nutrela", [("45 g", 10), ("200 g", 55), ("1 kg", 210)], 5),
    ("Dal, Pulses & Dry Fruits", "Soya", "Fortune", "Fortune Soya Chunks (Meal Maker)", "soya,meal maker,fortune", [("45 g", 10), ("200 g", 52)], 5),

    # ==================== 3. EDIBLE OILS & GHEE ====================
    ("Edible Oils & Ghee", "Sunflower Oil", "Freedom", "Freedom Refined Sunflower Oil", "freedom oil,sunflower oil,cooking oil,nune", [("500 ml", 88), ("1 L", 170), ("2 L", 340), ("5 L", 880), ("15 L", 2600)], 5),
    ("Edible Oils & Ghee", "Groundnut Oil", "Freedom", "Freedom Refined Groundnut Oil", "groundnut oil,peanut oil,palli nune,freedom", [("1 L", 215), ("5 L", 1090)], 5),
    ("Edible Oils & Ghee", "Rice Bran Oil", "Freedom", "Freedom Physically Refined Rice Bran Oil", "rice bran oil,freedom", [("1 L", 165), ("5 L", 830)], 5),
    ("Edible Oils & Ghee", "Sunflower Oil", "Gold Drop", "Gold Drop Refined Sunflower Oil", "gold drop,sunflower oil,hyderabad oil", [("500 ml", 86), ("1 L", 168), ("5 L", 860)], 5),
    ("Edible Oils & Ghee", "Sunflower Oil", "Gold Winner", "Gold Winner Refined Sunflower Oil", "gold winner,sunflower oil,south oil", [("500 ml", 88), ("1 L", 172), ("5 L", 890)], 5),
    ("Edible Oils & Ghee", "Sunflower Oil", "Fortune", "Fortune Sunlite Refined Sunflower Oil", "fortune oil,sunflower oil,cooking oil", [("500 ml", 88), ("1 L", 172), ("5 L", 890)], 5),
    ("Edible Oils & Ghee", "Mustard Oil", "Fortune", "Fortune Kachi Ghani Pure Mustard Oil", "mustard oil,sarso tel,fortune", [("500 ml", 98), ("1 L", 190), ("2 L", 380), ("5 L", 940)], 5),
    ("Edible Oils & Ghee", "Soyabean Oil", "Fortune", "Fortune Soyabean Oil", "soyabean oil,soya oil,fortune", [("1 L", 155), ("5 L", 790)], 5),
    ("Edible Oils & Ghee", "Blended Oil", "Saffola", "Saffola Gold Blended Edible Oil", "saffola gold,heart oil,cooking oil", [("1 L", 195), ("5 L", 980)], 5),
    ("Edible Oils & Ghee", "Blended Oil", "Saffola", "Saffola Active Edible Oil", "saffola active,oil", [("1 L", 180), ("5 L", 910)], 5),
    ("Edible Oils & Ghee", "Sunflower Oil", "Sunpure", "Sunpure Refined Sunflower Oil", "sunpure,sunflower oil", [("1 L", 170), ("5 L", 875)], 5),
    ("Edible Oils & Ghee", "Sesame Oil", "Idhayam", "Idhayam Gingelly (Sesame) Oil", "idhayam,til oil,nuvvula nune,gingelly oil", [("200 ml", 95), ("500 ml", 225), ("1 L", 440)], 5),
    ("Edible Oils & Ghee", "Mustard Oil", "Dhara", "Dhara Kachi Ghani Mustard Oil", "dhara,mustard oil,sarso tel", [("1 L", 188)], 5),
    ("Edible Oils & Ghee", "Groundnut Oil", "Dhara", "Dhara Filtered Groundnut Oil", "dhara,groundnut oil,moongfali tel", [("1 L", 220)], 5),
    ("Edible Oils & Ghee", "Palm Oil", "Ruchi Gold", "Ruchi Gold Refined Palmolein Oil", "ruchi gold,palm oil,palmolein,tel", [("500 ml", 68), ("1 L", 132)], 5),
    ("Edible Oils & Ghee", "Coconut Oil", "Parachute", "Parachute 100% Pure Coconut Oil (Edible)", "coconut oil,nariyal tel,kobbari nune", [("100 ml", 48), ("200 ml", 95), ("500 ml", 230), ("1 L", 445)], 5),
    ("Edible Oils & Ghee", "Ghee", "Amul", "Amul Pure Ghee", "amul ghee,deshi ghee,neyyi", [("100 ml", 72), ("200 ml", 142), ("500 ml", 340), ("1 L", 665)], 12),
    ("Edible Oils & Ghee", "Ghee", "Amul", "Amul Cow Ghee", "cow ghee,gai ghee,amul", [("200 ml", 148), ("500 ml", 355), ("1 L", 695)], 12),
    ("Edible Oils & Ghee", "Ghee", "Heritage", "Heritage Cow Ghee", "heritage ghee,neyyi,cow ghee,hyderabad", [("100 ml", 75), ("200 ml", 145), ("500 ml", 350), ("1 L", 680)], 12),
    ("Edible Oils & Ghee", "Ghee", "Vijaya", "Vijaya Pure Cow Ghee", "vijaya ghee,telangana ghee,neyyi", [("200 ml", 140), ("500 ml", 340), ("1 L", 660)], 12),
    ("Edible Oils & Ghee", "Ghee", "GRB", "GRB Pure Ghee", "grb ghee,neyyi,south ghee", [("100 ml", 82), ("200 ml", 160), ("500 ml", 385), ("1 L", 750)], 12),
    ("Edible Oils & Ghee", "Ghee", "Aashirvaad", "Aashirvaad Svasti Pure Cow Ghee", "aashirvaad ghee,cow ghee", [("200 ml", 150), ("500 ml", 365), ("1 L", 710)], 12),
    ("Edible Oils & Ghee", "Ghee", "Patanjali", "Patanjali Cow's Ghee", "patanjali ghee,cow ghee", [("200 ml", 145), ("500 ml", 345), ("1 L", 670)], 12),
    ("Edible Oils & Ghee", "Ghee", "Mother Dairy", "Mother Dairy Pure Ghee", "mother dairy ghee", [("500 ml", 345), ("1 L", 675)], 12),
    ("Edible Oils & Ghee", "Vanaspati", "Dalda", "Dalda Vanaspati", "dalda,vanaspati ghee", [("500 ml", 92), ("1 L", 180)], 5),

    # ==================== 4. SALT, SUGAR & JAGGERY ====================
    ("Salt, Sugar & Jaggery", "Salt", "Tata Salt", "Tata Salt Vacuum Evaporated Iodised", "namak,salt,uppu,tata salt", [("500 g", 15), ("1 kg", 28), ("2 kg", 55)], 0),
    ("Salt, Sugar & Jaggery", "Salt", "Tata Salt", "Tata Salt Lite (Low Sodium)", "low sodium salt,tata lite,bp salt", [("1 kg", 48)], 0),
    ("Salt, Sugar & Jaggery", "Salt", "Tata Salt", "Tata Salt Rock Salt (Sendha Namak)", "sendha namak,rock salt,vrat salt", [("1 kg", 120)], 0),
    ("Salt, Sugar & Jaggery", "Salt", "Aashirvaad", "Aashirvaad Iodised Salt", "aashirvaad salt,namak,uppu", [("1 kg", 26)], 0),
    ("Salt, Sugar & Jaggery", "Salt", "Saffola", "Saffola Salt Plus", "saffola salt,namak", [("1 kg", 32)], 0),
    ("Salt, Sugar & Jaggery", "Salt", "Catch", "Catch Table Salt Sprinkler", "table salt,sprinkler,catch", [("100 g", 25), ("200 g", 42)], 0),
    ("Salt, Sugar & Jaggery", "Salt", "Catch", "Catch Black Salt (Kala Namak) Sprinkler", "kala namak,black salt,catch", [("100 g", 35), ("200 g", 55)], 0),
    ("Salt, Sugar & Jaggery", "Sugar", "Madhur", "Madhur Pure & Hygienic Sugar", "sugar,cheeni,chakkar,panchadara,madhur", [("1 kg", 58), ("5 kg", 280)], 5),
    ("Salt, Sugar & Jaggery", "Sugar", "Trust", "Trust Classic Sulphurless Sugar", "trust sugar,cheeni,panchadara", [("1 kg", 60), ("5 kg", 290)], 5),
    ("Salt, Sugar & Jaggery", "Sugar", "Parry's", "Parry's White Label Sugar", "parrys sugar,cheeni,panchadara", [("1 kg", 58), ("5 kg", 280)], 5),
    ("Salt, Sugar & Jaggery", "Sugar", "Parry's", "Parry's Amrit Natural Brown Sugar", "brown sugar,parrys", [("500 g", 60), ("1 kg", 115)], 5),
    ("Salt, Sugar & Jaggery", "Jaggery", "24 Mantra", "24 Mantra Organic Jaggery Powder", "jaggery,gud,bellam,organic", [("500 g", 85)], 5),
    ("Salt, Sugar & Jaggery", "Jaggery", "Dhampur", "Dhampur Green Natural Jaggery Powder", "gud,jaggery,bellam", [("500 g", 75), ("1 kg", 140)], 5),
    ("Salt, Sugar & Jaggery", "Sugar Free", "Sugar Free", "Sugar Free Gold Pellets", "sugar free,diabetic,sweetener", [("100 pellets", 75), ("300 pellets", 195), ("500 pellets", 310)], 18),

    # ==================== 5. SPICES & MASALAS ====================
    ("Spices & Masalas", "Blended Masala", "Everest", "Everest Garam Masala", "garam masala,everest,spice", [("15 g", 10), ("50 g", 48), ("100 g", 94)], 5),
    ("Spices & Masalas", "Blended Masala", "Everest", "Everest Chicken Masala", "chicken masala,everest", [("15 g", 10), ("50 g", 44), ("100 g", 86)], 5),
    ("Spices & Masalas", "Blended Masala", "Everest", "Everest Meat Masala", "mutton masala,meat masala,everest", [("15 g", 10), ("50 g", 46), ("100 g", 90)], 5),
    ("Spices & Masalas", "Blended Masala", "Everest", "Everest Pav Bhaji Masala", "pav bhaji masala,everest", [("15 g", 10), ("50 g", 45), ("100 g", 88)], 5),
    ("Spices & Masalas", "Blended Masala", "Everest", "Everest Chhole Masala", "chole masala,chana masala,everest", [("15 g", 10), ("50 g", 44), ("100 g", 86)], 5),
    ("Spices & Masalas", "Blended Masala", "Everest", "Everest Sambhar Masala", "sambar masala,sambhar,everest", [("15 g", 10), ("50 g", 42), ("100 g", 82)], 5),
    ("Spices & Masalas", "Blended Masala", "Everest", "Everest Kitchen King Masala", "kitchen king,everest,sabji masala", [("50 g", 44), ("100 g", 86)], 5),
    ("Spices & Masalas", "Blended Masala", "Everest", "Everest Chaat Masala", "chaat masala,everest", [("15 g", 10), ("50 g", 42), ("100 g", 82)], 5),
    ("Spices & Masalas", "Blended Masala", "Everest", "Everest Shahi Biryani Masala", "biryani masala,everest", [("50 g", 78)], 5),
    ("Spices & Masalas", "Blended Masala", "Everest", "Everest Tikhalal Chilli Powder", "mirchi powder,lal mirch,karam,chilli", [("50 g", 35), ("100 g", 68), ("200 g", 132), ("500 g", 315)], 5),
    ("Spices & Masalas", "Blended Masala", "Everest", "Everest Kashmiri Lal Chilli Powder", "kashmiri mirch,red chilli,everest", [("50 g", 48), ("100 g", 94), ("200 g", 185)], 5),
    ("Spices & Masalas", "Straight Spice", "Everest", "Everest Turmeric Powder (Haldi)", "haldi,pasupu,turmeric,everest", [("50 g", 24), ("100 g", 45), ("200 g", 88), ("500 g", 210)], 5),
    ("Spices & Masalas", "Straight Spice", "Everest", "Everest Coriander Powder (Dhania)", "dhania,dhaniyala podi,coriander", [("50 g", 22), ("100 g", 42), ("200 g", 82)], 5),
    ("Spices & Masalas", "Straight Spice", "Everest", "Everest Cumin Powder (Jeera)", "jeera powder,jeelakarra,cumin", [("50 g", 48), ("100 g", 92)], 5),
    ("Spices & Masalas", "Straight Spice", "Everest", "Everest Black Pepper Powder (Kali Mirch)", "kali mirch,miriyalu,pepper", [("50 g", 68), ("100 g", 132)], 5),
    ("Spices & Masalas", "Blended Masala", "MDH", "MDH Chana Masala", "mdh,chana masala,chole", [("100 g", 86)], 5),
    ("Spices & Masalas", "Blended Masala", "MDH", "MDH Kitchen King Masala", "mdh,kitchen king,sabzi", [("100 g", 88)], 5),
    ("Spices & Masalas", "Blended Masala", "MDH", "MDH Garam Masala", "mdh,garam masala", [("100 g", 96)], 5),
    ("Spices & Masalas", "Blended Masala", "MDH", "MDH Deggi Mirch", "deggi mirch,mdh,lal mirch", [("100 g", 96)], 5),
    ("Spices & Masalas", "Blended Masala", "MDH", "MDH Chunky Chat Masala", "mdh chaat masala", [("100 g", 84)], 5),
    ("Spices & Masalas", "Blended Masala", "MDH", "MDH Pav Bhaji Masala", "mdh pav bhaji", [("100 g", 86)], 5),
    ("Spices & Masalas", "Blended Masala", "MDH", "MDH Rajma Masala", "mdh rajma masala", [("100 g", 84)], 5),
    ("Spices & Masalas", "Blended Masala", "MDH", "MDH Meat Masala", "mdh meat masala,mutton", [("100 g", 88)], 5),
    ("Spices & Masalas", "South Masala", "Aachi", "Aachi Chicken Masala", "aachi,chicken masala,south", [("20 g", 10), ("50 g", 38), ("100 g", 74)], 5),
    ("Spices & Masalas", "South Masala", "Aachi", "Aachi Mutton Masala", "aachi,mutton masala", [("20 g", 10), ("50 g", 40), ("100 g", 78)], 5),
    ("Spices & Masalas", "South Masala", "Aachi", "Aachi Sambar Powder", "aachi,sambar podi,sambar masala", [("20 g", 10), ("50 g", 36), ("100 g", 70), ("200 g", 135)], 5),
    ("Spices & Masalas", "South Masala", "Aachi", "Aachi Rasam Powder", "aachi,rasam podi,charu podi", [("20 g", 10), ("50 g", 38), ("100 g", 74)], 5),
    ("Spices & Masalas", "South Masala", "Aachi", "Aachi Chilli Powder (Karam)", "aachi,chilli powder,karam,mirchi", [("50 g", 32), ("100 g", 62), ("200 g", 120), ("500 g", 285)], 5),
    ("Spices & Masalas", "South Masala", "Aachi", "Aachi Turmeric Powder (Pasupu)", "aachi,turmeric,pasupu,haldi", [("50 g", 22), ("100 g", 42), ("200 g", 80)], 5),
    ("Spices & Masalas", "South Masala", "Aachi", "Aachi Garam Masala", "aachi,garam masala", [("20 g", 10), ("50 g", 42)], 5),
    ("Spices & Masalas", "South Masala", "Aachi", "Aachi Fish Curry Masala", "aachi,fish masala,chepala pulusu", [("50 g", 38)], 5),
    ("Spices & Masalas", "South Masala", "Aachi", "Aachi Kulambu Chilli Masala", "aachi,kulambu masala", [("50 g", 36), ("100 g", 70)], 5),
    ("Spices & Masalas", "South Masala", "MTR", "MTR Sambar Powder", "mtr,sambar powder,sambar podi", [("50 g", 42), ("100 g", 80), ("200 g", 155)], 5),
    ("Spices & Masalas", "South Masala", "MTR", "MTR Rasam Powder", "mtr,rasam podi", [("50 g", 44), ("100 g", 85)], 5),
    ("Spices & Masalas", "South Masala", "MTR", "MTR Puliogare Powder", "mtr,pulihora,tamarind rice", [("100 g", 75), ("200 g", 140)], 5),
    ("Spices & Masalas", "South Masala", "MTR", "MTR Bisibele Bath Powder", "mtr,bisibelebath", [("100 g", 82)], 5),
    ("Spices & Masalas", "South Masala", "MTR", "MTR Chana Masala", "mtr,chana masala", [("100 g", 80)], 5),
    ("Spices & Masalas", "South Masala", "Eastern", "Eastern Sambar Powder", "eastern,sambar masala", [("100 g", 76)], 5),
    ("Spices & Masalas", "South Masala", "Eastern", "Eastern Chicken Masala", "eastern,chicken masala", [("100 g", 78)], 5),
    ("Spices & Masalas", "South Masala", "Eastern", "Eastern Meat Masala", "eastern,meat masala", [("100 g", 80)], 5),
    ("Spices & Masalas", "South Masala", "Swastik", "Swastik Mirchi Powder (Guntur Karam)", "swastik,karam,mirchi,guntur chilli,hyderabad", [("100 g", 64), ("200 g", 125), ("500 g", 295)], 5),
    ("Spices & Masalas", "South Masala", "Swastik", "Swastik Haldi Powder (Pasupu)", "swastik,haldi,pasupu,turmeric", [("100 g", 42), ("200 g", 82)], 5),
    ("Spices & Masalas", "South Masala", "Swastik", "Swastik Dhania Powder", "swastik,dhania,coriander", [("100 g", 40), ("200 g", 78)], 5),
    ("Spices & Masalas", "Seasoning", "Maggi", "Maggi Masala-ae-Magic Sachet", "maggi masala,magic masala,sachet,sabzi", [("6 g (₹5)", 5), ("72 g (12x6g)", 60)], 12),
    ("Spices & Masalas", "Hing", "LG", "LG Compounded Asafoetida (Hing) Powder", "lg hing,inguva,asafoetida", [("50 g", 92), ("100 g", 178)], 5),
    ("Spices & Masalas", "Hing", "Everest", "Everest Yellow Hing Powder", "hing,inguva,everest", [("50 g", 98), ("100 g", 190)], 5),
    ("Spices & Masalas", "Paste", "Dabur", "Dabur Hommade Ginger Garlic Paste", "ginger garlic paste,adrak lahsun,allam vellulli", [("25 g (₹5)", 5), ("100 g", 35), ("200 g", 60)], 12),
    ("Spices & Masalas", "Paste", "Smith & Jones", "Smith & Jones Ginger Garlic Paste", "ginger garlic paste,adrak lahsun", [("25 g (₹5)", 5), ("200 g", 58)], 12),
    ("Spices & Masalas", "Paste", "Dabur", "Dabur Hommade Tomato Puree", "tomato puree,dabur", [("200 g", 35)], 12),
    ("Spices & Masalas", "Paste", "Priya", "Priya Ginger Garlic Paste", "priya,ginger garlic,allam vellulli,hyderabad", [("100 g", 36), ("300 g", 95)], 12),

    # ==================== 6. TEA, COFFEE & HEALTH DRINKS ====================
    ("Tea, Coffee & Health Drinks", "Tea", "Red Label", "Brooke Bond Red Label Tea", "chai,tea,tea powder,red label", [("25 g (₹10)", 10), ("100 g", 55), ("250 g", 140), ("500 g", 275), ("1 kg", 535)], 5),
    ("Tea, Coffee & Health Drinks", "Tea", "Red Label", "Brooke Bond Red Label Natural Care Tea", "natural care,red label,chai", [("250 g", 155), ("500 g", 305), ("1 kg", 595)], 5),
    ("Tea, Coffee & Health Drinks", "Tea", "Taj Mahal", "Brooke Bond Taj Mahal Tea", "taj mahal,tea,chai", [("100 g", 72), ("250 g", 185), ("500 g", 365), ("1 kg", 720)], 5),
    ("Tea, Coffee & Health Drinks", "Tea", "3 Roses", "Brooke Bond 3 Roses Dust Tea", "3 roses,three roses,chai,south tea,hyderabad", [("25 g (₹10)", 10), ("100 g", 65), ("250 g", 168), ("500 g", 330), ("1 kg", 650)], 5),
    ("Tea, Coffee & Health Drinks", "Tea", "Tata Tea", "Tata Tea Gold", "tata tea gold,chai", [("100 g", 64), ("250 g", 158), ("500 g", 310), ("1 kg", 605)], 5),
    ("Tea, Coffee & Health Drinks", "Tea", "Tata Tea", "Tata Tea Premium", "tata tea,chai,patti", [("100 g", 54), ("250 g", 135), ("500 g", 265), ("1 kg", 515)], 5),
    ("Tea, Coffee & Health Drinks", "Tea", "Tata Tea", "Tata Tea Chakra Gold", "chakra gold,south tea,hyderabad tea", [("100 g", 60), ("250 g", 150), ("500 g", 295)], 5),
    ("Tea, Coffee & Health Drinks", "Tea", "Tata Tea", "Tata Tea Agni", "agni tea,budget chai", [("25 g (₹10)", 10), ("250 g", 95), ("500 g", 185), ("1 kg", 360)], 5),
    ("Tea, Coffee & Health Drinks", "Tea", "Wagh Bakri", "Wagh Bakri Premium Leaf Tea", "wagh bakri,chai,tea", [("250 g", 145), ("500 g", 285), ("1 kg", 560)], 5),
    ("Tea, Coffee & Health Drinks", "Tea", "Gemini", "Gemini Tea", "gemini tea,telangana tea,chai", [("25 g (₹10)", 10), ("250 g", 130), ("500 g", 255)], 5),
    ("Tea, Coffee & Health Drinks", "Green Tea", "Lipton", "Lipton Pure & Light Green Tea Bags", "green tea,lipton,weight loss", [("10 bags", 65), ("25 bags", 160), ("100 bags", 540)], 5),
    ("Tea, Coffee & Health Drinks", "Coffee", "Bru", "Bru Instant Coffee", "bru,coffee,sachet", [("1.5 g (₹2)", 2), ("4 g (₹5)", 5), ("8 g (₹10)", 10), ("25 g", 65), ("50 g", 130), ("100 g", 255), ("200 g", 485)], 18),
    ("Tea, Coffee & Health Drinks", "Coffee", "Bru", "Bru Green Label Filter Coffee", "filter coffee,bru green,south coffee", [("100 g", 78), ("200 g", 150), ("500 g", 360)], 5),
    ("Tea, Coffee & Health Drinks", "Coffee", "Nescafe", "Nescafe Classic Instant Coffee", "nescafe,coffee,sachet", [("1.5 g (₹2)", 2), ("3.5 g (₹5)", 5), ("9 g (₹10)", 10), ("24 g", 82), ("45 g", 165), ("90 g", 325), ("190 g", 640)], 18),
    ("Tea, Coffee & Health Drinks", "Coffee", "Nescafe", "Nescafe Sunrise Instant Coffee", "sunrise,nescafe,coffee", [("1.5 g (₹2)", 2), ("8 g (₹10)", 10), ("50 g", 135), ("100 g", 260), ("200 g", 495)], 18),
    ("Tea, Coffee & Health Drinks", "Coffee", "Continental", "Continental Xtra Instant Coffee", "continental coffee,hyderabad", [("2 g (₹2)", 2), ("10 g (₹10)", 10), ("50 g", 125), ("100 g", 240)], 18),
    ("Tea, Coffee & Health Drinks", "Health Drink", "Horlicks", "Horlicks Classic Malt", "horlicks,health drink,milk mix", [("18 g (₹10)", 10), ("200 g", 135), ("500 g", 285), ("750 g", 395), ("1 kg", 495)], 18),
    ("Tea, Coffee & Health Drinks", "Health Drink", "Boost", "Boost Health & Nutrition Drink", "boost,chocolate milk,energy", [("15 g (₹5)", 5), ("30 g (₹10)", 10), ("200 g", 130), ("450 g", 265), ("750 g", 395)], 18),
    ("Tea, Coffee & Health Drinks", "Health Drink", "Bournvita", "Cadbury Bournvita Chocolate Health Drink", "bournvita,chocolate drink", [("15 g (₹5)", 5), ("30 g (₹10)", 10), ("200 g", 125), ("500 g", 265), ("750 g", 365), ("1 kg", 470)], 18),
    ("Tea, Coffee & Health Drinks", "Health Drink", "Complan", "Complan Royale Chocolate", "complan,kids drink", [("200 g", 145), ("500 g", 325)], 18),
    ("Tea, Coffee & Health Drinks", "Glucose", "Glucon-D", "Glucon-D Instant Energy Regular", "glucon d,glucose,summer energy", [("75 g", 35), ("200 g", 85), ("500 g", 165), ("1 kg", 295)], 18),
    ("Tea, Coffee & Health Drinks", "Glucose", "Glucon-D", "Glucon-D Tangy Orange", "glucon d orange,glucose", [("75 g", 38), ("200 g", 95), ("450 g", 185)], 18),
    ("Tea, Coffee & Health Drinks", "Drink Mix", "Tang", "Tang Orange Instant Drink Mix", "tang,orange juice powder,sharbat", [("18 g (₹5)", 5), ("75 g", 30), ("500 g", 165)], 18),
    ("Tea, Coffee & Health Drinks", "Drink Mix", "Rasna", "Rasna Native Haat Orange", "rasna,sharbat,summer drink", [("30 g (₹10)", 10), ("500 g", 150)], 18),
    ("Tea, Coffee & Health Drinks", "Sharbat", "Rooh Afza", "Hamdard Rooh Afza Sharbat", "rooh afza,sharbat,rose syrup,ramzan", [("750 ml", 175)], 18),

    # ==================== 7. DAIRY, BREAD & EGGS ====================
    ("Dairy, Bread & Eggs", "Milk", "Heritage", "Heritage Toned Milk", "heritage milk,doodh,paalu,hyderabad", [("200 ml", 14), ("500 ml", 30), ("1 L", 58)], 0),
    ("Dairy, Bread & Eggs", "Milk", "Heritage", "Heritage Full Cream Milk", "heritage full cream,doodh,paalu", [("500 ml", 36), ("1 L", 70)], 0),
    ("Dairy, Bread & Eggs", "Milk", "Heritage", "Heritage Daily Health Curd (Dahi)", "heritage curd,dahi,perugu", [("200 g", 22), ("400 g", 42), ("500 g", 50), ("1 kg", 95)], 5),
    ("Dairy, Bread & Eggs", "Milk", "Heritage", "Heritage Fresh Paneer", "heritage paneer,cottage cheese", [("200 g", 98)], 5),
    ("Dairy, Bread & Eggs", "Milk", "Vijaya", "Vijaya Toned Milk", "vijaya milk,telangana milk,paalu,doodh", [("500 ml", 28), ("1 L", 56)], 0),
    ("Dairy, Bread & Eggs", "Milk", "Vijaya", "Vijaya Full Cream Milk", "vijaya full cream,paalu", [("500 ml", 35), ("1 L", 68)], 0),
    ("Dairy, Bread & Eggs", "Milk", "Vijaya", "Vijaya Curd (Dahi)", "vijaya curd,perugu,dahi", [("200 g", 20), ("500 g", 48)], 5),
    ("Dairy, Bread & Eggs", "Milk", "Jersey", "Jersey Toned Milk", "jersey milk,paalu,doodh,hyderabad", [("500 ml", 29), ("1 L", 57)], 0),
    ("Dairy, Bread & Eggs", "Milk", "Jersey", "Jersey Curd (Dahi)", "jersey curd,perugu,dahi", [("200 g", 22), ("500 g", 48)], 5),
    ("Dairy, Bread & Eggs", "Milk", "Dodla", "Dodla Toned Milk", "dodla milk,paalu,doodh", [("500 ml", 29), ("1 L", 57)], 0),
    ("Dairy, Bread & Eggs", "Milk", "Dodla", "Dodla Curd (Dahi)", "dodla curd,perugu,dahi", [("200 g", 22), ("500 g", 48)], 5),
    ("Dairy, Bread & Eggs", "Milk", "Amul", "Amul Taaza Toned Milk Tetra Pack", "amul taaza,milk,doodh,tetra", [("200 ml", 16), ("500 ml", 38), ("1 L", 74)], 0),
    ("Dairy, Bread & Eggs", "Milk", "Amul", "Amul Gold Full Cream Milk Tetra Pack", "amul gold,milk,doodh", [("500 ml", 42), ("1 L", 80)], 0),
    ("Dairy, Bread & Eggs", "Milk", "Mother Dairy", "Mother Dairy Toned Milk", "mother dairy milk,doodh", [("500 ml", 28), ("1 L", 56)], 0),
    ("Dairy, Bread & Eggs", "Butter", "Amul", "Amul Pasteurised Salted Butter", "amul butter,makkhan,butter", [("10 g (Chiplets)", 10), ("100 g", 60), ("200 g", 118), ("500 g", 285)], 12),
    ("Dairy, Bread & Eggs", "Cheese", "Amul", "Amul Processed Cheese Slices", "cheese slices,amul cheese", [("100 g (5 slices)", 85), ("200 g (10 slices)", 145)], 12),
    ("Dairy, Bread & Eggs", "Cheese", "Amul", "Amul Processed Cheese Cubes", "cheese cubes,amul", [("200 g (8 cubes)", 135)], 12),
    ("Dairy, Bread & Eggs", "Cheese", "Amul", "Amul Diced Mozzarella Cheese", "pizza cheese,mozzarella,amul", [("200 g", 130)], 12),
    ("Dairy, Bread & Eggs", "Paneer", "Amul", "Amul Malai Fresh Paneer", "amul paneer,paneer", [("200 g", 95)], 5),
    ("Dairy, Bread & Eggs", "Curd", "Amul", "Amul Masti Dahi", "amul dahi,curd,perugu", [("200 g", 24), ("400 g", 44), ("1 kg", 95)], 5),
    ("Dairy, Bread & Eggs", "Buttermilk", "Amul", "Amul Masti Spiced Buttermilk (Chaas)", "chaas,buttermilk,majjiga,amul", [("200 ml", 15), ("1 L", 65)], 0),
    ("Dairy, Bread & Eggs", "Lassi", "Amul", "Amul Lassi Sweet", "lassi,amul,sweet lassi", [("200 ml", 20), ("1 L", 85)], 0),
    ("Dairy, Bread & Eggs", "Flavoured Milk", "Amul", "Amul Kool Badam / Elaichi / Kesar Milk", "amul kool,badam milk,flavoured milk", [("180 ml", 25)], 12),
    ("Dairy, Bread & Eggs", "Flavoured Milk", "Heritage", "Heritage Badam Flavoured Milk", "heritage badam milk", [("180 ml", 30)], 12),
    ("Dairy, Bread & Eggs", "Cream", "Amul", "Amul Fresh Cream", "fresh cream,malai,amul", [("250 ml", 70), ("1 L", 230)], 5),
    ("Dairy, Bread & Eggs", "Condensed Milk", "Nestle", "Nestle Milkmaid Sweetened Condensed Milk", "milkmaid,condensed milk,sweet", [("380 g", 148)], 12),
    ("Dairy, Bread & Eggs", "Milk Powder", "Nestle", "Nestle Everyday Dairy Whitener", "milk powder,dairy whitener,everyday", [("20 g (₹10)", 10), ("200 g", 125), ("400 g", 240), ("1 kg", 560)], 18),
    ("Dairy, Bread & Eggs", "Milk Powder", "Amul", "Amulya Dairy Whitener", "amulya,milk powder", [("20 g (₹10)", 10), ("500 g", 255), ("1 kg", 495)], 18),
    ("Dairy, Bread & Eggs", "Bread", "Britannia", "Britannia Daily Fresh White Bread", "bread,white bread,britannia,pav", [("400 g", 45)], 0),
    ("Dairy, Bread & Eggs", "Bread", "Britannia", "Britannia 100% Whole Wheat Brown Bread", "brown bread,wheat bread,britannia", [("400 g", 55)], 0),
    ("Dairy, Bread & Eggs", "Bread", "Modern", "Modern White Sandwich Bread", "modern bread,white bread,hyderabad", [("400 g", 45)], 0),
    ("Dairy, Bread & Eggs", "Bread", "Modern", "Modern Milk Bread", "milk bread,sweet bread,modern", [("400 g", 50)], 0),
    ("Dairy, Bread & Eggs", "Bread", "Harvest Gold", "Harvest Gold White Bread", "harvest gold,bread", [("400 g", 45)], 0),
    ("Dairy, Bread & Eggs", "Bread", "Britannia", "Britannia Pav (6 pcs)", "pav,bun,vada pav,pav bhaji", [("250 g (6 pcs)", 35)], 0),
    ("Dairy, Bread & Eggs", "Eggs", "Local Farm", "White Farm Eggs (Pack of 6)", "eggs,anda,gudlu,6 eggs", [("6 pcs", 48)], 0),
    ("Dairy, Bread & Eggs", "Eggs", "Local Farm", "White Farm Eggs (Pack of 12)", "eggs,anda,gudlu,dozen", [("12 pcs", 92)], 0),
    ("Dairy, Bread & Eggs", "Eggs", "Local Farm", "White Farm Eggs (Tray of 30)", "egg tray,30 eggs,anda tray,gudlu", [("30 pcs", 220)], 0),

    # ==================== 8. NOODLES, PASTA & INSTANT FOOD ====================
    ("Noodles, Pasta & Instant Food", "Noodles", "Maggi", "Maggi 2-Minute Masala Noodles", "maggi,maggie,noodles,masala", [("70 g (1 Pack)", 14), ("140 g (2 Pack)", 28), ("280 g (4 Pack)", 56), ("420 g (6 Pack)", 84), ("560 g (8 Pack)", 110), ("840 g (12 Pack)", 160)], 12),
    ("Noodles, Pasta & Instant Food", "Noodles", "Maggi", "Maggi 2-Minute Special Masala Noodles", "maggi special masala,noodles", [("70 g", 18), ("280 g (4 Pack)", 72)], 12),
    ("Noodles, Pasta & Instant Food", "Noodles", "Maggi", "Maggi Nutri-licious Masala Veg Atta Noodles", "atta maggi,atta noodles", [("72.5 g", 25), ("290 g (4 Pack)", 96)], 12),
    ("Noodles, Pasta & Instant Food", "Noodles", "Maggi", "Maggi Cuppa Masala Cup Noodles", "cup noodles,maggi cuppa", [("70 g", 50)], 12),
    ("Noodles, Pasta & Instant Food", "Noodles", "YiPPee!", "Sunfeast YiPPee! Magic Masala Noodles", "yippee,noodles,sunfeast", [("60 g (1 Pack)", 14), ("240 g (4 Pack)", 56), ("480 g (8 Pack)", 108)], 12),
    ("Noodles, Pasta & Instant Food", "Noodles", "Top Ramen", "Top Ramen Curry / Masala Noodles", "top ramen,noodles", [("70 g", 14), ("280 g (4 Pack)", 56)], 12),
    ("Noodles, Pasta & Instant Food", "Noodles", "Ching's Secret", "Ching's Secret Veg Hakka Noodles", "hakka noodles,chings,chinese", [("140 g", 35), ("600 g", 130)], 12),
    ("Noodles, Pasta & Instant Food", "Noodles", "Ching's Secret", "Ching's Secret Schezwan Instant Noodles", "schezwan noodles,chings", [("60 g", 15), ("240 g (4 Pack)", 60)], 12),
    ("Noodles, Pasta & Instant Food", "Noodles", "Wai Wai", "Wai Wai Ready to Eat Masala Noodles", "wai wai,noodles", [("70 g", 15)], 12),
    ("Noodles, Pasta & Instant Food", "Pasta", "Maggi", "Maggi Pazzta Masala Penne", "pazzta,pasta,maggi", [("65 g", 30)], 12),
    ("Noodles, Pasta & Instant Food", "Pasta", "Maggi", "Maggi Pazzta Cheese Macaroni", "cheese pasta,macaroni,maggi", [("70 g", 32)], 12),
    ("Noodles, Pasta & Instant Food", "Pasta", "Bambino", "Bambino Roasted Vermicelli (Semiya)", "bambino,semiya,vermicelli,seviyan,hyderabad", [("150 g", 24), ("400 g", 60), ("850 g", 118)], 5),
    ("Noodles, Pasta & Instant Food", "Pasta", "Bambino", "Bambino Macaroni / Elbow Pasta", "bambino,macaroni,pasta", [("200 g", 42), ("400 g", 78)], 12),
    ("Noodles, Pasta & Instant Food", "Pasta", "MTR", "MTR Roasted Vermicelli (Semiya)", "mtr semiya,vermicelli", [("400 g", 58), ("850 g", 115)], 5),
    ("Noodles, Pasta & Instant Food", "Soup", "Knorr", "Knorr Classic Thick Tomato Soup", "knorr soup,tomato soup", [("15 g (Cup-a-Soup)", 10), ("53 g", 65)], 12),
    ("Noodles, Pasta & Instant Food", "Soup", "Knorr", "Knorr Hot & Sour Veg Soup", "hot and sour soup,knorr", [("15 g (Cup-a-Soup)", 10), ("43 g", 65)], 12),
    ("Noodles, Pasta & Instant Food", "Soup", "Knorr", "Knorr Sweet Corn Veg Soup", "sweet corn soup,knorr", [("15 g (Cup-a-Soup)", 10), ("42 g", 65)], 12),
    ("Noodles, Pasta & Instant Food", "Soup", "Ching's Secret", "Ching's Secret Manchow Instant Soup", "manchow soup,chings", [("15 g (₹10)", 10), ("55 g", 60)], 12),
    ("Noodles, Pasta & Instant Food", "Instant Mix", "MTR", "MTR Rava Idli Mix", "mtr rava idli,instant mix", [("200 g", 65), ("500 g", 145)], 12),
    ("Noodles, Pasta & Instant Food", "Instant Mix", "MTR", "MTR Dosa Mix", "mtr dosa mix", [("200 g", 62), ("500 g", 140)], 12),
    ("Noodles, Pasta & Instant Food", "Instant Mix", "MTR", "MTR Gulab Jamun Mix", "gulab jamun,mtr,sweet mix", [("175 g", 110), ("500 g", 265)], 18),
    ("Noodles, Pasta & Instant Food", "Instant Mix", "Gits", "Gits Gulab Jamun Mix", "gits,gulab jamun", [("200 g", 115), ("500 g", 270)], 18),
    ("Noodles, Pasta & Instant Food", "Instant Mix", "iD Fresh", "iD Fresh Idly & Dosa Batter", "id batter,dosa batter,idli pindi,hyderabad", [("1 kg", 95)], 5),
    ("Noodles, Pasta & Instant Food", "Papad", "Lijjat", "Lijjat Udad Papad Plain", "lijjat papad,appadam,papad", [("200 g", 75), ("500 g", 180)], 0),
    ("Noodles, Pasta & Instant Food", "Papad", "Lijjat", "Lijjat Punjabi Masala Papad", "masala papad,lijjat", [("200 g", 78)], 0),
    ("Noodles, Pasta & Instant Food", "Popcorn", "ACT II", "ACT II Instant Popcorn Golden Sizzle", "popcorn,act 2,act ii", [("30 g (₹10)", 10), ("60 g", 20), ("90 g", 35)], 12),

    # ==================== 9. BISCUITS, COOKIES & BAKERY ====================
    ("Biscuits, Cookies & Bakery", "Glucose Biscuit", "Parle", "Parle-G Original Gluco Biscuits", "parle g,parleg,biscuit,chai biscuit", [("50 g (₹5)", 5), ("100 g (₹10)", 10), ("250 g", 25), ("800 g (Family Pack)", 90)], 18),
    ("Biscuits, Cookies & Bakery", "Glucose Biscuit", "Parle", "Parle-G Gold Biscuits", "parle g gold,biscuit", [("100 g (₹10)", 10), ("200 g (₹20)", 20), ("1 kg", 130)], 18),
    ("Biscuits, Cookies & Bakery", "Cracker", "Parle", "Parle Monaco Salted Biscuits", "monaco,salted biscuit,parle", [("35 g (₹5)", 5), ("70 g (₹10)", 10), ("200 g", 35)], 18),
    ("Biscuits, Cookies & Bakery", "Cracker", "Parle", "Parle Krackjack Sweet & Salty Biscuits", "krackjack,crackjack,parle", [("35 g (₹5)", 5), ("70 g (₹10)", 10), ("200 g", 35)], 18),
    ("Biscuits, Cookies & Bakery", "Cookie", "Parle", "Parle Hide & Seek Chocolate Chip Cookies", "hide and seek,choco chip,parle", [("33 g (₹10)", 10), ("100 g", 30), ("200 g", 60)], 18),
    ("Biscuits, Cookies & Bakery", "Cookie", "Parle", "Parle 20-20 Butter / Cashew Cookies", "20-20,parle cookie", [("35 g (₹5)", 5), ("75 g (₹10)", 10), ("200 g", 30)], 18),
    ("Biscuits, Cookies & Bakery", "Cookie", "Britannia", "Britannia Good Day Butter Cookies", "good day,butter cookie,britannia", [("35 g (₹5)", 5), ("72 g (₹10)", 10), ("150 g (₹25)", 25), ("250 g", 45), ("600 g", 110)], 18),
    ("Biscuits, Cookies & Bakery", "Cookie", "Britannia", "Britannia Good Day Cashew Cookies", "good day cashew,kaju biscuit", [("35 g (₹5)", 5), ("72 g (₹10)", 10), ("200 g", 40), ("600 g", 120)], 18),
    ("Biscuits, Cookies & Bakery", "Marie", "Britannia", "Britannia Marie Gold Biscuits", "marie gold,marie,tea biscuit", [("40 g (₹5)", 5), ("80 g (₹10)", 10), ("250 g", 40), ("950 g (Family Pack)", 145)], 18),
    ("Biscuits, Cookies & Bakery", "Cream Biscuit", "Britannia", "Britannia Bourbon Chocolate Cream", "bourbon,chocolate biscuit,britannia", [("50 g (₹10)", 10), ("120 g", 30), ("150 g", 40)], 18),
    ("Biscuits, Cookies & Bakery", "Cream Biscuit", "Britannia", "Britannia Jim Jam Cream Biscuits", "jim jam,jam biscuit,britannia", [("50 g (₹10)", 10), ("138 g", 35)], 18),
    ("Biscuits, Cookies & Bakery", "Cream Biscuit", "Britannia", "Britannia Treat Croissant / Creme Wafers", "treat,britannia cream", [("50 g (₹10)", 10), ("100 g", 20)], 18),
    ("Biscuits, Cookies & Bakery", "Cracker", "Britannia", "Britannia 50-50 Maska Chaska", "50-50,maska chaska,salted", [("35 g (₹5)", 5), ("70 g (₹10)", 10), ("120 g", 30)], 18),
    ("Biscuits, Cookies & Bakery", "Digestive", "Britannia", "Britannia NutriChoice Digestive Biscuits", "nutrichoice,digestive,sugar free", [("50 g (₹10)", 10), ("250 g", 60), ("1 kg", 210)], 18),
    ("Biscuits, Cookies & Bakery", "Glucose Biscuit", "Britannia", "Britannia Tiger Glucose / Krunch", "tiger biscuit,britannia", [("40 g (₹5)", 5), ("80 g (₹10)", 10)], 18),
    ("Biscuits, Cookies & Bakery", "Milk Biscuit", "Britannia", "Britannia Milk Bikis", "milk bikis,kids biscuit,south", [("40 g (₹5)", 5), ("80 g (₹10)", 10), ("200 g", 35)], 18),
    ("Biscuits, Cookies & Bakery", "Rusk", "Britannia", "Britannia Toastea Premium Bake Rusk", "rusk,toast,chai toast,britannia", [("63 g (₹10)", 10), ("182 g", 35), ("273 g", 50), ("546 g", 95)], 5),
    ("Biscuits, Cookies & Bakery", "Cake", "Britannia", "Britannia Gobbles Fruity Fun / Choco Chill Cake", "britannia cake,cup cake,bar cake", [("25 g (₹10)", 10), ("60 g (₹20)", 20), ("110 g", 35)], 18),
    ("Biscuits, Cookies & Bakery", "Cream Biscuit", "Sunfeast", "Sunfeast Dark Fantasy Choco Fills", "dark fantasy,choco fills,sunfeast", [("25 g (₹10)", 10), ("75 g", 35), ("150 g", 75), ("300 g", 145)], 18),
    ("Biscuits, Cookies & Bakery", "Cookie", "Sunfeast", "Sunfeast Mom's Magic Cashew & Almond", "moms magic,sunfeast cookie", [("35 g (₹5)", 5), ("75 g (₹10)", 10), ("200 g", 35)], 18),
    ("Biscuits, Cookies & Bakery", "Cream Biscuit", "Sunfeast", "Sunfeast Bounce Cream (Orange / Choco / Elaichi)", "bounce,cream biscuit,₹5", [("35 g (₹5)", 5), ("75 g (₹10)", 10)], 18),
    ("Biscuits, Cookies & Bakery", "Cream Biscuit", "Oreo", "Cadbury Oreo Original Vanilla Creme", "oreo,chocolate biscuit,cadbury", [("43.75 g (₹10)", 10), ("120 g", 35), ("288 g", 80)], 18),
    ("Biscuits, Cookies & Bakery", "Cream Biscuit", "Oreo", "Cadbury Oreo Chocolate Creme", "oreo chocolate", [("43.75 g (₹10)", 10), ("120 g", 35)], 18),
    ("Biscuits, Cookies & Bakery", "Local Bakery", "Karachi Bakery", "Karachi Bakery Fruit Biscuits", "karachi bakery,osmania,hyderabad biscuit,fruit biscuit", [("200 g", 110), ("400 g", 210)], 18),
    ("Biscuits, Cookies & Bakery", "Local Bakery", "Karachi Bakery", "Karachi Bakery Osmania Biscuits", "osmania biscuit,hyderabad,karachi", [("200 g", 95), ("400 g", 180)], 18),
    ("Biscuits, Cookies & Bakery", "Cookie", "Unibic", "Unibic Choco Chip / Fruit & Nut Cookies", "unibic,cookies", [("75 g", 25), ("150 g", 50)], 18),
    ("Biscuits, Cookies & Bakery", "Choco Pie", "Lotte", "Lotte Choco Pie", "choco pie,lotte,cake", [("28 g (1 pc)", 15), ("168 g (6 pcs)", 90), ("336 g (12 pcs)", 170)], 18),

    # ==================== 10. SNACKS, CHIPS & NAMKEEN ====================
    ("Snacks, Chips & Namkeen", "Chips", "Lay's", "Lay's Classic Salted Potato Chips", "lays,chips,salted,potato chips", [("12 g (₹5)", 5), ("24 g (₹10)", 10), ("48 g (₹20)", 20), ("82 g (₹50)", 50)], 12),
    ("Snacks, Chips & Namkeen", "Chips", "Lay's", "Lay's India's Magic Masala (Blue)", "lays blue,magic masala,chips", [("12 g (₹5)", 5), ("24 g (₹10)", 10), ("48 g (₹20)", 20), ("82 g (₹50)", 50)], 12),
    ("Snacks, Chips & Namkeen", "Chips", "Lay's", "Lay's American Style Cream & Onion (Green)", "lays green,cream onion,chips", [("12 g (₹5)", 5), ("24 g (₹10)", 10), ("48 g (₹20)", 20), ("82 g (₹50)", 50)], 12),
    ("Snacks, Chips & Namkeen", "Chips", "Lay's", "Lay's Spanish Tomato Tango (Red)", "lays red,tomato chips", [("24 g (₹10)", 10), ("48 g (₹20)", 20), ("82 g (₹50)", 50)], 12),
    ("Snacks, Chips & Namkeen", "Chips", "Lay's", "Lay's Sizzling Hot / West Indies Hot n Sweet", "lays sizzling hot,spicy chips", [("24 g (₹10)", 10), ("48 g (₹20)", 20)], 12),
    ("Snacks, Chips & Namkeen", "Puffs & Tedhe", "Kurkure", "Kurkure Masala Munch", "kurkure,masala munch,snacks", [("18 g (₹5)", 5), ("36 g (₹10)", 10), ("75 g (₹20)", 20), ("130 g (₹50)", 50)], 12),
    ("Snacks, Chips & Namkeen", "Puffs & Tedhe", "Kurkure", "Kurkure Green Chutney Rajasthani Style", "kurkure green,chutney", [("36 g (₹10)", 10), ("75 g (₹20)", 20)], 12),
    ("Snacks, Chips & Namkeen", "Puffs & Tedhe", "Kurkure", "Kurkure Solid Masti / Chilli Chatka", "kurkure,chilli chatka", [("36 g (₹10)", 10), ("75 g (₹20)", 20)], 12),
    ("Snacks, Chips & Namkeen", "Chips", "Bingo!", "Bingo! Mad Angles Achaari Masti", "bingo,mad angles,triangle chips", [("18 g (₹5)", 5), ("36 g (₹10)", 10), ("72 g (₹20)", 20)], 12),
    ("Snacks, Chips & Namkeen", "Chips", "Bingo!", "Bingo! Tedhe Medhe Masala Tadka", "tedhe medhe,bingo", [("18 g (₹5)", 5), ("36 g (₹10)", 10), ("75 g (₹20)", 20)], 12),
    ("Snacks, Chips & Namkeen", "Chips", "Bingo!", "Bingo! Original Style Chilli Sprinkled / Salted", "bingo chips,potato chips", [("24 g (₹10)", 10), ("48 g (₹20)", 20)], 12),
    ("Snacks, Chips & Namkeen", "Chips", "Balaji", "Balaji Simply Salted / Masala Masti Wafers", "balaji,chips,wafers,₹5,₹10", [("18 g (₹5)", 5), ("35 g (₹10)", 10), ("135 g (₹40)", 40)], 12),
    ("Snacks, Chips & Namkeen", "Namkeen", "Haldiram's", "Haldiram's Aloo Bhujia", "haldiram,aloo bhujia,sev,namkeen,mixture", [("22 g (₹5)", 5), ("42 g (₹10)", 10), ("200 g", 58), ("400 g", 112), ("1 kg", 265)], 12),
    ("Snacks, Chips & Namkeen", "Namkeen", "Haldiram's", "Haldiram's Bhujia Sev", "bhujia sev,haldiram,namkeen", [("42 g (₹10)", 10), ("200 g", 58), ("400 g", 112)], 12),
    ("Snacks, Chips & Namkeen", "Namkeen", "Haldiram's", "Haldiram's Khatta Meetha", "khatta meetha,mixture,haldiram", [("42 g (₹10)", 10), ("200 g", 55), ("400 g", 105)], 12),
    ("Snacks, Chips & Namkeen", "Namkeen", "Haldiram's", "Haldiram's Moong Dal", "moong dal namkeen,haldiram", [("22 g (₹5)", 5), ("42 g (₹10)", 10), ("200 g", 62)], 12),
    ("Snacks, Chips & Namkeen", "Namkeen", "Haldiram's", "Haldiram's All In One Mixture", "all in one,mixture,haldiram", [("42 g (₹10)", 10), ("200 g", 58)], 12),
    ("Snacks, Chips & Namkeen", "Namkeen", "Haldiram's", "Haldiram's Salted Peanuts / Nut Cracker", "peanuts,sing bhujia,nut cracker,haldiram", [("22 g (₹5)", 5), ("42 g (₹10)", 10), ("200 g", 60)], 12),
    ("Snacks, Chips & Namkeen", "Namkeen", "Bikaji", "Bikaji Bikaneri Bhujia", "bikaji,bhujia,namkeen", [("40 g (₹10)", 10), ("200 g", 62), ("400 g", 120), ("1 kg", 285)], 12),
    ("Snacks, Chips & Namkeen", "Namkeen", "Bikaji", "Bikaji Tana Tan Aloo Bhujia", "bikaji aloo bhujia", [("40 g (₹10)", 10), ("200 g", 58)], 12),
    ("Snacks, Chips & Namkeen", "Namkeen", "Balaji", "Balaji Sev Murmura / Ratlami Sev", "balaji namkeen,sev", [("45 g (₹10)", 10), ("200 g", 50)], 12),
    ("Snacks, Chips & Namkeen", "Nachos", "Doritos", "Doritos Nacho Cheese / Sweet Chilli", "doritos,nachos,chips", [("44 g (₹20)", 20), ("82.5 g (₹50)", 50)], 12),
    ("Snacks, Chips & Namkeen", "Chips", "Pringles", "Pringles Original / Sour Cream & Onion", "pringles,can chips", [("42 g", 55), ("107 g", 115)], 12),

    # ==================== 11. CHOCOLATES & CONFECTIONERY ====================
    ("Chocolates & Confectionery", "Chocolate", "Cadbury", "Cadbury Dairy Milk Chocolate", "dairy milk,cadbury,chocolate", [("13.2 g (₹10)", 10), ("23 g (₹20)", 20), ("50 g (₹45)", 45), ("110 g (Family Pack)", 100)], 18),
    ("Chocolates & Confectionery", "Chocolate", "Cadbury", "Cadbury Dairy Milk Silk Plain / Bubbly", "silk,dairy milk silk,gift chocolate", [("60 g", 90), ("150 g", 205)], 18),
    ("Chocolates & Confectionery", "Chocolate", "Cadbury", "Cadbury Dairy Milk Silk Oreo / Roast Almond", "silk oreo,silk almond,cadbury", [("130 g", 210)], 18),
    ("Chocolates & Confectionery", "Chocolate", "Cadbury", "Cadbury 5 Star", "5 star,five star,chocolate", [("10.1 g (₹5)", 5), ("21.5 g (₹10)", 10), ("40 g (₹20)", 20)], 18),
    ("Chocolates & Confectionery", "Chocolate", "Cadbury", "Cadbury Perk Home Treats / Bar", "perk,wafer chocolate,cadbury", [("13 g (₹5)", 5), ("28 g (₹10)", 10)], 18),
    ("Chocolates & Confectionery", "Chocolate", "Cadbury", "Cadbury Gems", "gems,kids chocolate,cadbury", [("8.9 g (₹5)", 5), ("17.4 g (₹10)", 10), ("23.7 g (₹20)", 20)], 18),
    ("Chocolates & Confectionery", "Chocolate", "Cadbury", "Cadbury Celebrations Assorted Gift Pack", "celebrations,gift pack,festival", [("118 g", 110), ("180 g", 200)], 18),
    ("Chocolates & Confectionery", "Chocolate", "Nestle", "Nestle KitKat Crispy Wafer Chocolate", "kitkat,nestle,wafer chocolate", [("12.8 g (₹10)", 10), ("28.5 g (₹20)", 20), ("38.5 g (₹35)", 35), ("50 g (4 Finger)", 45)], 18),
    ("Chocolates & Confectionery", "Chocolate", "Nestle", "Nestle Munch Chocolate Wafer", "munch,nestle,₹5,₹10", [("8.9 g (₹5)", 5), ("18 g (₹10)", 10), ("36 g (₹20)", 20)], 18),
    ("Chocolates & Confectionery", "Chocolate", "Nestle", "Nestle Milkybar White Chocolate", "milkybar,white chocolate", [("5 g (₹5)", 5), ("12.5 g (₹10)", 10), ("25 g (₹20)", 20)], 18),
    ("Chocolates & Confectionery", "Chocolate", "Mars", "Snickers Peanut Chocolate Bar", "snickers,peanut chocolate", [("22 g (₹20)", 20), ("45 g (₹50)", 50)], 18),
    ("Chocolates & Confectionery", "Chocolate", "Ferrero", "Kinder Joy Boys / Girls", "kinder joy,kids egg,toy chocolate", [("20 g (1 pc)", 45)], 18),
    ("Chocolates & Confectionery", "Chocolate", "Amul", "Amul Dark Chocolate (55%)", "amul dark chocolate,dark", [("40 g", 40), ("150 g", 130)], 18),

    # ==================== 12. COLD DRINKS, WATER & JUICES ====================
    ("Cold Drinks, Water & Juices", "Soft Drink", "Thums Up", "Thums Up Soft Drink", "thums up,thumbs up,cold drink,cola", [("200 ml (Glass)", 15), ("250 ml (PET)", 20), ("600 ml", 40), ("750 ml", 45), ("1.25 L", 70), ("2.25 L", 100)], 28),
    ("Cold Drinks, Water & Juices", "Soft Drink", "Coca-Cola", "Coca-Cola Original Taste", "coke,coca cola,cold drink", [("250 ml", 20), ("600 ml", 40), ("750 ml", 45), ("1.25 L", 70), ("2.25 L", 100)], 28),
    ("Cold Drinks, Water & Juices", "Soft Drink", "Sprite", "Sprite Lime-Lemon Soft Drink", "sprite,lemon drink,cold drink", [("250 ml", 20), ("600 ml", 40), ("750 ml", 45), ("1.25 L", 70), ("2.25 L", 100)], 28),
    ("Cold Drinks, Water & Juices", "Soft Drink", "Limca", "Limca Lime 'N' Lemoni", "limca,lemon,cold drink", [("250 ml", 20), ("750 ml", 45), ("2 L", 95)], 28),
    ("Cold Drinks, Water & Juices", "Soft Drink", "Fanta", "Fanta Orange Soft Drink", "fanta,orange drink", [("250 ml", 20), ("750 ml", 45), ("2 L", 95)], 28),
    ("Cold Drinks, Water & Juices", "Soft Drink", "Pepsi", "Pepsi Cola Soft Drink", "pepsi,cold drink,cola", [("250 ml", 20), ("750 ml", 40), ("1.25 L", 65), ("2.25 L", 95)], 28),
    ("Cold Drinks, Water & Juices", "Soft Drink", "Mountain Dew", "Mountain Dew Soft Drink", "mountain dew,dew,cold drink", [("250 ml", 20), ("750 ml", 40), ("1.25 L", 65), ("2.25 L", 95)], 28),
    ("Cold Drinks, Water & Juices", "Soft Drink", "7UP", "7UP Lemon Soft Drink", "7up,seven up,cold drink", [("250 ml", 20), ("750 ml", 40), ("2.25 L", 95)], 28),
    ("Cold Drinks, Water & Juices", "Soft Drink", "Mirinda", "Mirinda Orange Soft Drink", "mirinda,orange cold drink", [("250 ml", 20), ("750 ml", 40), ("2.25 L", 95)], 28),
    ("Cold Drinks, Water & Juices", "Soft Drink", "Campa", "Campa Cola / Orange / Lemon", "campa cola,reliance drink,₹10", [("200 ml (₹10)", 10), ("500 ml (₹20)", 20), ("1 L", 40)], 28),
    ("Cold Drinks, Water & Juices", "Energy Drink", "Sting", "Sting Energy Drink (Red)", "sting,energy drink,₹20", [("250 ml", 20)], 28),
    ("Cold Drinks, Water & Juices", "Energy Drink", "Red Bull", "Red Bull Energy Drink Can", "red bull,energy drink", [("250 ml Can", 125)], 28),
    ("Cold Drinks, Water & Juices", "Energy Drink", "Monster", "Monster Energy Drink Can", "monster,energy drink", [("350 ml Can", 125)], 28),
    ("Cold Drinks, Water & Juices", "Energy Drink", "Appy Fizz", "Appy Fizz Sparkling Apple Drink", "appy fizz,apple drink", [("160 ml (₹10)", 10), ("250 ml", 20), ("600 ml", 40)], 28),
    ("Cold Drinks, Water & Juices", "Mango Drink", "Maaza", "Maaza Mango Drink", "maaza,mango juice,cold drink", [("125 ml (Tetra ₹10)", 10), ("250 ml", 20), ("600 ml", 42), ("1.2 L", 75)], 12),
    ("Cold Drinks, Water & Juices", "Mango Drink", "Frooti", "Frooti Mango Drink", "frooti,mango,tetra", [("125 ml (Tetra ₹10)", 10), ("250 ml", 20), ("600 ml", 40), ("1.2 L", 75)], 12),
    ("Cold Drinks, Water & Juices", "Mango Drink", "Slice", "Slice Thickest Mango Drink", "slice,mango juice", [("250 ml", 20), ("600 ml", 42), ("1.2 L", 75)], 12),
    ("Cold Drinks, Water & Juices", "Juice", "Real", "Real Fruit Power Mixed Fruit Juice", "real juice,mixed fruit,dabur", [("180 ml", 20), ("1 L", 130)], 12),
    ("Cold Drinks, Water & Juices", "Juice", "Real", "Real Fruit Power Orange / Guava / Pomegranate", "real juice,orange,guava", [("180 ml", 20), ("1 L", 130)], 12),
    ("Cold Drinks, Water & Juices", "Juice", "Tropicana", "Tropicana 100% Mixed Fruit / Orange", "tropicana,juice", [("180 ml", 25), ("1 L", 145)], 12),
    ("Cold Drinks, Water & Juices", "Juice", "Paper Boat", "Paper Boat Aamras / Jaljeera / Aam Panna", "paper boat,aamras,jaljeera", [("180 ml", 20), ("200 ml", 35)], 12),
    ("Cold Drinks, Water & Juices", "Water", "Bisleri", "Bisleri Packaged Drinking Water", "bisleri,water bottle,paani,neellu", [("250 ml", 6), ("500 ml", 10), ("1 L", 20), ("2 L", 30), ("5 L", 70)], 18),
    ("Cold Drinks, Water & Juices", "Water", "Kinley", "Kinley Packaged Drinking Water", "kinley,water bottle,paani", [("500 ml", 10), ("1 L", 20), ("2 L", 30)], 18),
    ("Cold Drinks, Water & Juices", "Water", "Aquafina", "Aquafina Packaged Drinking Water", "aquafina,water bottle", [("500 ml", 10), ("1 L", 20)], 18),
    ("Cold Drinks, Water & Juices", "Soda", "Kinley", "Kinley Club Soda", "soda,kinley soda,club soda", [("750 ml", 20)], 18),
    ("Cold Drinks, Water & Juices", "Soda", "Bisleri", "Bisleri Club Soda", "bisleri soda,soda", [("750 ml", 20)], 18),

    # ==================== 13. SAUCES, SPREADS & PICKLES ====================
    ("Sauces, Spreads & Pickles", "Ketchup", "Kissan", "Kissan Fresh Tomato Ketchup", "ketchup,sauce,tomato sauce,kissan", [("15 g (₹2 Sachet)", 2), ("90 g (₹15)", 15), ("200 g", 45), ("500 g", 95), ("850 g", 135), ("1.1 kg", 160)], 12),
    ("Sauces, Spreads & Pickles", "Ketchup", "Maggi", "Maggi Rich Tomato Ketchup", "maggi sauce,tomato ketchup", [("200 g", 50), ("500 g", 105), ("900 g", 145)], 12),
    ("Sauces, Spreads & Pickles", "Ketchup", "Maggi", "Maggi Hot & Sweet Tomato Chilli Sauce", "hot and sweet,maggi sauce", [("500 g", 125), ("900 g", 185)], 12),
    ("Sauces, Spreads & Pickles", "Chinese Sauce", "Ching's Secret", "Ching's Secret Dark Soy Sauce", "soya sauce,soy sauce,chings", [("90 g", 35), ("200 g", 60)], 12),
    ("Sauces, Spreads & Pickles", "Chinese Sauce", "Ching's Secret", "Ching's Secret Red Chilli Sauce", "red chilli sauce,chings", [("90 g", 35), ("200 g", 60)], 12),
    ("Sauces, Spreads & Pickles", "Chinese Sauce", "Ching's Secret", "Ching's Secret Green Chilli Sauce", "green chilli sauce,chings", [("90 g", 35), ("190 g", 60)], 12),
    ("Sauces, Spreads & Pickles", "Chinese Sauce", "Ching's Secret", "Ching's Secret Schezwan Chutney", "schezwan chutney,chings", [("25 g (₹10)", 10), ("250 g", 95)], 12),
    ("Sauces, Spreads & Pickles", "Chinese Sauce", "Ching's Secret", "Ching's Secret Chilli Vinegar", "vinegar,sirka,chings", [("180 g", 55)], 12),
    ("Sauces, Spreads & Pickles", "Mayonnaise", "FunFoods", "Dr. Oetker FunFoods Veg Mayonnaise", "mayo,mayonnaise,sandwich spread", [("100 g", 45), ("250 g", 99), ("500 g", 175)], 12),
    ("Sauces, Spreads & Pickles", "Jam", "Kissan", "Kissan Mixed Fruit Jam", "jam,fruit jam,kissan", [("100 g", 40), ("200 g", 75), ("500 g", 170), ("700 g", 230)], 12),
    ("Sauces, Spreads & Pickles", "Peanut Butter", "Pintola", "Pintola Classic Peanut Butter Creamy / Crunchy", "peanut butter,pintola", [("350 g", 145), ("1 kg", 365)], 12),
    ("Sauces, Spreads & Pickles", "Peanut Butter", "Kissan", "Kissan Peanut Butter Creamy", "kissan peanut butter", [("200 g", 85), ("500 g", 185)], 12),
    ("Sauces, Spreads & Pickles", "Honey", "Dabur", "Dabur 100% Pure Honey", "honey,shahad,thene,dabur", [("50 g", 35), ("100 g", 68), ("250 g", 135), ("500 g", 245), ("1 kg", 445)], 5),
    ("Sauces, Spreads & Pickles", "Honey", "Saffola", "Saffola Pure Honey", "saffola honey,shahad", [("250 g", 135), ("500 g", 240)], 5),
    ("Sauces, Spreads & Pickles", "Pickle", "Priya", "Priya Mango Avakaya Pickle (With Garlic)", "priya pickle,avakaya,mango pickle,achar,pachadi,hyderabad", [("100 g", 48), ("300 g", 118), ("500 g", 190)], 12),
    ("Sauces, Spreads & Pickles", "Pickle", "Priya", "Priya Gongura Pickle", "gongura,priya pickle,pachadi,telugu", [("300 g", 118)], 12),
    ("Sauces, Spreads & Pickles", "Pickle", "Priya", "Priya Tomato Pickle", "tomato pickle,priya,pachadi", [("300 g", 115)], 12),
    ("Sauces, Spreads & Pickles", "Pickle", "Priya", "Priya Lime / Lemon Pickle", "lemon pickle,nimbu achar,priya", [("300 g", 110)], 12),
    ("Sauces, Spreads & Pickles", "Pickle", "Mother's Recipe", "Mother's Recipe Mango Pickle", "mothers recipe,mango achar,pickle", [("200 g", 78), ("400 g", 140)], 12),
    ("Sauces, Spreads & Pickles", "Pickle", "Mother's Recipe", "Mother's Recipe Mixed Pickle", "mixed achar,mothers recipe", [("200 g", 75), ("400 g", 135)], 12),

    # ==================== 14. ICE CREAM & FROZEN ====================
    ("Ice Cream & Frozen", "Ice Cream Cone", "Kwality Wall's", "Kwality Wall's Cornetto Double Chocolate Cone", "cornetto,ice cream,cone,chocolate,kwality walls", [("105 ml", 40)], 18),
    ("Ice Cream & Frozen", "Ice Cream Cone", "Kwality Wall's", "Kwality Wall's Cornetto Butterscotch Cone", "cornetto,butterscotch,cone,ice cream", [("105 ml", 40)], 18),
    ("Ice Cream & Frozen", "Ice Cream Cone", "Kwality Wall's", "Kwality Wall's Cornetto Choco Vanilla Cone", "cornetto,vanilla cone,ice cream", [("105 ml", 35)], 18),
    ("Ice Cream & Frozen", "Ice Cream Cone", "Kwality Wall's", "Kwality Wall's Cornetto Oreo / Choco Brownie Cone", "cornetto oreo,brownie cone,ice cream", [("110 ml", 60)], 18),
    ("Ice Cream & Frozen", "Ice Cream Stick", "Kwality Wall's", "Kwality Wall's Chocobar", "chocobar,ice cream stick,kwality walls", [("60 ml", 20)], 18),
    ("Ice Cream & Frozen", "Ice Cream Stick", "Kwality Wall's", "Kwality Wall's Feast Chocolate Bar", "feast,chocolate bar,ice cream", [("70 ml", 40)], 18),
    ("Ice Cream & Frozen", "Ice Cream Stick", "Kwality Wall's", "Kwality Wall's Paddle Pop Rainbow / Twister", "paddle pop,kids ice cream,stick", [("55 ml", 25)], 18),
    ("Ice Cream & Frozen", "Ice Cream Stick", "Kwality Wall's", "Kwality Wall's Magnum Classic / Almond", "magnum,premium ice cream", [("80 ml", 90)], 18),
    ("Ice Cream & Frozen", "Ice Cream Cup", "Kwality Wall's", "Kwality Wall's Vanilla Cup", "vanilla cup,ice cream cup", [("55 ml", 15), ("100 ml", 25)], 18),
    ("Ice Cream & Frozen", "Ice Cream Tub", "Kwality Wall's", "Kwality Wall's Creamy Vanilla Party Pack Tub", "vanilla tub,family pack,ice cream", [("700 ml", 160)], 18),
    ("Ice Cream & Frozen", "Ice Cream Tub", "Kwality Wall's", "Kwality Wall's Butterscotch Party Pack Tub", "butterscotch tub,family pack,ice cream", [("700 ml", 190)], 18),
    ("Ice Cream & Frozen", "Ice Cream Tub", "Kwality Wall's", "Kwality Wall's Choco Chip Party Pack Tub", "chocochip tub,chocolate tub,ice cream", [("700 ml", 220)], 18),
    ("Ice Cream & Frozen", "Ice Cream Tub", "Kwality Wall's", "Kwality Wall's Tutti Frutti / Kesar Pista Tub", "tutti frutti,kesar pista,tub", [("700 ml", 210)], 18),
    ("Ice Cream & Frozen", "Ice Cream Cone", "Arun", "Arun iCone Vanilla / Butterscotch / Chocolate", "arun ice cream,icone,cone,hyderabad,south", [("50 ml", 25), ("100 ml", 45)], 18),
    ("Ice Cream & Frozen", "Ice Cream Stick", "Arun", "Arun Chocobar / Mini Chocobar", "arun chocobar,ice cream stick", [("35 ml (Mini)", 12), ("60 ml", 20)], 18),
    ("Ice Cream & Frozen", "Ice Cream Stick", "Arun", "Arun Likstick Orange / Grape / Mango Bar", "arun bar,orange bar,ice lolly,₹10", [("45 ml", 10)], 18),
    ("Ice Cream & Frozen", "Ice Cream Stick", "Arun", "Arun iBar Belgian Chocolate / Almond", "arun ibar,chocolate stick", [("65 ml", 35)], 18),
    ("Ice Cream & Frozen", "Ice Cream Cup", "Arun", "Arun Vanilla / Strawberry Cup", "arun cup,ice cream cup", [("60 ml", 15), ("100 ml", 25)], 18),
    ("Ice Cream & Frozen", "Ice Cream Cup", "Arun", "Arun Butterscotch / Chocolate Cup", "arun butterscotch cup", [("85 ml", 25), ("130 ml", 35)], 18),
    ("Ice Cream & Frozen", "Ice Cream Sandwich", "Arun", "Arun Ice Cream Sandwich Vanilla / Caramel", "ice cream sandwich,arun", [("60 ml", 35)], 18),
    ("Ice Cream & Frozen", "Ice Cream Tub", "Arun", "Arun Vanilla / Butterscotch Tub", "arun tub,family ice cream", [("250 ml", 75), ("500 ml", 145), ("1 L", 260)], 18),
    ("Ice Cream & Frozen", "Ice Cream Cone", "Amul", "Amul Tricone Butterscotch / Choco Crunch Cone", "amul cone,tricone,ice cream", [("120 ml", 40)], 18),
    ("Ice Cream & Frozen", "Ice Cream Stick", "Amul", "Amul Chocobar", "amul chocobar,ice cream", [("60 ml", 20)], 18),
    ("Ice Cream & Frozen", "Ice Cream Stick", "Amul", "Amul Frostik Chocolate Almond Bar", "amul frostik,almond bar", [("70 ml", 40)], 18),
    ("Ice Cream & Frozen", "Ice Cream Stick", "Amul", "Amul Punjabi Kulfi / Shahi Kulfi", "kulfi,amul kulfi,matka kulfi", [("60 ml", 25)], 18),
    ("Ice Cream & Frozen", "Ice Cream Cup", "Amul", "Amul Vanilla / Strawberry Cup", "amul cup,ice cream", [("65 ml", 15), ("125 ml", 30)], 18),
    ("Ice Cream & Frozen", "Ice Cream Tub", "Amul", "Amul Real Milk Vanilla Tub", "amul vanilla tub,ice cream brick", [("750 ml", 155), ("1 L", 200)], 18),
    ("Ice Cream & Frozen", "Ice Cream Tub", "Amul", "Amul Butterscotch / Chocolate Brownie Tub", "amul tub,ice cream", [("750 ml", 195), ("1 L", 240)], 18),
    ("Ice Cream & Frozen", "Ice Cream", "Cream Bell", "Cream Bell Choco Bar / Butterscotch Cone", "cream bell,ice cream", [("60 ml (Bar)", 20), ("110 ml (Cone)", 40)], 18),
    ("Ice Cream & Frozen", "Ice Cream", "Havmor", "Havmor Chocobar / Zulubar / Cone", "havmor,ice cream", [("60 ml (Chocobar)", 20), ("110 ml (Cone)", 45)], 18),
    ("Ice Cream & Frozen", "Frozen Snacks", "McCain", "McCain French Fries", "mccain,french fries,frozen", [("200 g", 75), ("420 g", 135), ("750 g", 225)], 12),
    ("Ice Cream & Frozen", "Frozen Snacks", "McCain", "McCain Smiles / Aloo Tikki", "mccain smiles,aloo tikki,frozen", [("175 g", 75), ("400 g", 145)], 12),
    ("Ice Cream & Frozen", "Frozen Veg", "Safal", "Safal Frozen Green Peas (Matar)", "frozen peas,matar,safal", [("200 g", 55), ("500 g", 125), ("1 kg", 230)], 5),

    # ==================== 15. PERSONAL CARE & HYGIENE ====================
    ("Personal Care & Hygiene", "Bath Soap", "Lifebuoy", "Lifebuoy Total 10 Bath Soap", "lifebuoy,soap,sabun", [("50 g (₹10)", 10), ("125 g", 34), ("4x125 g", 128)], 18),
    ("Personal Care & Hygiene", "Bath Soap", "Dettol", "Dettol Original / Cool Bath Soap", "dettol soap,sabun", [("45 g (₹10)", 10), ("75 g", 32), ("125 g", 52), ("4x125 g", 195)], 18),
    ("Personal Care & Hygiene", "Bath Soap", "Lux", "Lux International Creamy Perfection / Soft Glow", "lux soap,sabun", [("50 g (₹10)", 10), ("100 g", 34), ("4x100 g", 130)], 18),
    ("Personal Care & Hygiene", "Bath Soap", "Santoor", "Santoor Sandal & Turmeric Soap", "santoor,soap,sabun,hyderabad,south", [("50 g (₹10)", 10), ("100 g", 34), ("4x100 g", 128), ("8x100 g", 245)], 18),
    ("Personal Care & Hygiene", "Bath Soap", "Dove", "Dove Cream Beauty Bathing Bar", "dove soap,sabun", [("25 g (₹10)", 10), ("50 g", 28), ("100 g", 62), ("3x100 g", 178)], 18),
    ("Personal Care & Hygiene", "Bath Soap", "Pears", "Pears Pure & Gentle Soap", "pears soap,glycerine soap", [("75 g", 44), ("125 g", 68), ("3x125 g", 195)], 18),
    ("Personal Care & Hygiene", "Bath Soap", "Cinthol", "Cinthol Original / Cool / Lime Soap", "cinthol,soap,sabun", [("50 g (₹10)", 10), ("100 g", 40), ("4x100 g", 150)], 18),
    ("Personal Care & Hygiene", "Bath Soap", "Godrej No.1", "Godrej No.1 Sandal / Lime Soap", "godrej no 1,soap,sabun", [("50 g (₹10)", 10), ("4x100 g", 95)], 18),
    ("Personal Care & Hygiene", "Bath Soap", "Medimix", "Medimix Ayurvedic 18 Herbs Soap", "medimix,ayurvedic soap,green soap", [("75 g", 32), ("125 g", 48), ("4x125 g", 180)], 18),
    ("Personal Care & Hygiene", "Bath Soap", "Mysore Sandal", "Mysore Sandal Soap", "mysore sandal,chandan soap,south", [("75 g", 48), ("150 g", 92), ("3x150 g", 265)], 18),
    ("Personal Care & Hygiene", "Handwash", "Dettol", "Dettol Original Liquid Handwash", "handwash,dettol,pouch", [("175 ml Pouch", 45), ("200 ml Pump", 99), ("675 ml Pouch", 119)], 18),
    ("Personal Care & Hygiene", "Handwash", "Lifebuoy", "Lifebuoy Total 10 Handwash", "lifebuoy handwash", [("175 ml Pouch", 39), ("200 ml Pump", 89), ("750 ml Pouch", 115)], 18),
    ("Personal Care & Hygiene", "Toothpaste", "Colgate", "Colgate Strong Teeth Toothpaste", "colgate,toothpaste,paste,manjan", [("22 g (₹10)", 10), ("46 g (₹20)", 20), ("100 g", 68), ("200 g", 132), ("500 g", 290)], 18),
    ("Personal Care & Hygiene", "Toothpaste", "Colgate", "Colgate MaxFresh Spicy Fresh (Red / Blue)", "maxfresh,colgate gel,paste", [("22 g (₹10)", 10), ("45 g (₹20)", 20), ("75 g", 62), ("150 g", 115)], 18),
    ("Personal Care & Hygiene", "Toothpaste", "Colgate", "Colgate Active Salt / Vedshakti", "active salt,colgate", [("100 g", 72), ("200 g", 138)], 18),
    ("Personal Care & Hygiene", "Toothpaste", "Dabur", "Dabur Red Ayurvedic Paste", "dabur red,toothpaste,paste", [("25 g (₹10)", 10), ("50 g (₹20)", 20), ("100 g", 62), ("200 g", 115)], 18),
    ("Personal Care & Hygiene", "Toothpaste", "Patanjali", "Patanjali Dant Kanti Toothpaste", "dant kanti,patanjali,paste", [("25 g (₹10)", 10), ("100 g", 55), ("200 g", 105)], 18),
    ("Personal Care & Hygiene", "Toothpaste", "Close-Up", "Close-Up Ever Fresh Red Hot Gel", "closeup,red gel,paste", [("22 g (₹10)", 10), ("45 g (₹20)", 20), ("150 g", 105)], 18),
    ("Personal Care & Hygiene", "Toothpaste", "Pepsodent", "Pepsodent Germicheck Toothpaste", "pepsodent,paste", [("25 g (₹10)", 10), ("150 g", 99)], 18),
    ("Personal Care & Hygiene", "Toothpaste", "Sensodyne", "Sensodyne Fresh Mint / Rapid Relief", "sensodyne,sensitive teeth,paste", [("40 g", 115), ("80 g", 195)], 18),
    ("Personal Care & Hygiene", "Toothbrush", "Colgate", "Colgate ZigZag / Super Flexi Toothbrush", "toothbrush,brush,colgate", [("1 pc (₹20)", 20), ("1 pc (ZigZag)", 35), ("4 pcs Pack", 115)], 18),
    ("Personal Care & Hygiene", "Toothbrush", "Oral-B", "Oral-B Cavity Defense / Criss Cross Brush", "oral b,toothbrush,brush", [("1 pc (₹20)", 20), ("1 pc (CrissCross)", 45)], 18),
    ("Personal Care & Hygiene", "Shampoo", "Clinic Plus", "Clinic Plus Strong & Long Shampoo", "clinic plus,shampoo,sachet", [("6 ml (₹1 Sachet)", 1), ("12 ml (₹2 Sachet)", 2), ("175 ml", 115), ("340 ml", 210), ("650 ml", 365)], 18),
    ("Personal Care & Hygiene", "Shampoo", "Head & Shoulders", "Head & Shoulders Anti-Dandruff Shampoo", "head and shoulders,dandruff shampoo,sachet", [("6 ml (₹2 Sachet)", 2), ("180 ml", 185), ("340 ml", 340), ("650 ml", 580)], 18),
    ("Personal Care & Hygiene", "Shampoo", "Sunsilk", "Sunsilk Stunning Black Shine Shampoo", "sunsilk,shampoo,sachet", [("6 ml (₹1 Sachet)", 1), ("12 ml (₹2 Sachet)", 2), ("180 ml", 145), ("340 ml", 265)], 18),
    ("Personal Care & Hygiene", "Shampoo", "Dove", "Dove Intense Repair / Hair Fall Rescue Shampoo", "dove shampoo,sachet", [("6 ml (₹2 Sachet)", 2), ("180 ml", 185), ("340 ml", 335), ("650 ml", 590)], 18),
    ("Personal Care & Hygiene", "Shampoo", "Pantene", "Pantene Hair Fall Control Shampoo", "pantene,shampoo,sachet", [("6 ml (₹2 Sachet)", 2), ("180 ml", 175), ("340 ml", 320)], 18),
    ("Personal Care & Hygiene", "Shampoo", "Meera", "Meera Herbal Hairwash Shampoo", "meera shampoo,herbal,south,sachet", [("6 ml (₹1 Sachet)", 1), ("180 ml", 125), ("340 ml", 225)], 18),
    ("Personal Care & Hygiene", "Shampoo", "Chik", "Chik Black / Egg White Shampoo", "chik shampoo,₹1 sachet", [("6 ml (₹1 Sachet)", 1), ("180 ml", 105)], 18),
    ("Personal Care & Hygiene", "Hair Oil", "Parachute", "Parachute Advansed Coconut Hair Oil", "parachute,hair oil,tel,nariyal tel", [("50 ml", 24), ("100 ml", 46), ("200 ml", 92), ("300 ml", 135), ("600 ml", 255)], 18),
    ("Personal Care & Hygiene", "Hair Oil", "Dabur", "Dabur Amla Hair Oil", "dabur amla,hair oil", [("90 ml", 52), ("180 ml", 99), ("450 ml", 225)], 18),
    ("Personal Care & Hygiene", "Hair Oil", "Bajaj", "Bajaj Almond Drops Hair Oil", "bajaj almond,hair oil", [("50 ml", 35), ("100 ml", 68), ("200 ml", 132), ("475 ml", 295)], 18),
    ("Personal Care & Hygiene", "Hair Oil", "Navratna", "Navratna Cool Ayurvedic Hair Oil", "navratna,thanda tel,cool oil,sachet", [("2.5 ml (₹1 Sachet)", 1), ("100 ml", 82), ("200 ml", 155)], 18),
    ("Personal Care & Hygiene", "Face & Skin", "Glow & Lovely", "Glow & Lovely Advanced Multi Vitamin Cream", "fair and lovely,glow and lovely,face cream", [("9 g (₹10)", 10), ("25 g", 62), ("50 g", 118), ("80 g", 178)], 18),
    ("Personal Care & Hygiene", "Face & Skin", "Pond's", "Pond's Dreamflower Talcum Powder", "ponds powder,talc", [("50 g", 55), ("100 g", 105), ("200 g", 190)], 18),
    ("Personal Care & Hygiene", "Face & Skin", "Pond's", "Pond's Cold Cream / Light Moisturiser", "ponds cream,moisturiser", [("25 ml", 45), ("55 ml", 110), ("100 ml", 195)], 18),
    ("Personal Care & Hygiene", "Face & Skin", "Vaseline", "Vaseline Intensive Care Body Lotion", "vaseline,body lotion,winter", [("100 ml", 99), ("200 ml", 195), ("400 ml", 345)], 18),
    ("Personal Care & Hygiene", "Face & Skin", "Vaseline", "Vaseline Original Petroleum Jelly", "vaseline jelly,lip balm,cracked heels", [("21 g (₹20)", 20), ("42 g", 45), ("85 g", 85)], 18),
    ("Personal Care & Hygiene", "Face & Skin", "Nivea", "Nivea Soft Light Moisturising Cream", "nivea,cream,moisturiser", [("50 ml", 110), ("100 ml", 195), ("200 ml", 345)], 18),
    ("Personal Care & Hygiene", "Face & Skin", "Himalaya", "Himalaya Purifying Neem Face Wash", "himalaya face wash,neem", [("15 ml (₹20)", 20), ("50 ml", 75), ("100 ml", 145), ("150 ml", 199)], 18),
    ("Personal Care & Hygiene", "Face & Skin", "Garnier", "Garnier Men AcnoFight / PowerWhite Face Wash", "garnier men,face wash", [("50 g", 99), ("100 g", 185)], 18),
    ("Personal Care & Hygiene", "Talc", "Dermicool", "Dermicool / Nycil Prickly Heat Powder", "nycil,dermicool,ghamori powder,summer", [("50 g", 65), ("150 g", 145)], 18),
    ("Personal Care & Hygiene", "Deodorant", "Fogg", "Fogg Marco / Napoleon Body Spray", "fogg,deo,perfume,spray", [("120 ml", 230), ("150 ml", 265)], 18),
    ("Personal Care & Hygiene", "Deodorant", "Nivea", "Nivea Fresh Active / Whitening Roll-On", "nivea roll on,deo", [("50 ml", 215)], 18),
    ("Personal Care & Hygiene", "Deodorant", "Wild Stone", "Wild Stone Edge / Ultra Sensual Deo", "wild stone,deo,spray", [("150 ml", 225)], 18),
    ("Personal Care & Hygiene", "Shaving", "Gillette", "Gillette Guard Razor", "gillette,razor,shaving", [("1 pc", 25)], 18),
    ("Personal Care & Hygiene", "Shaving", "Gillette", "Gillette Guard Cartridge Blades (Pack of 6)", "gillette blade,cartridge", [("6 pcs", 130)], 18),
    ("Personal Care & Hygiene", "Shaving", "Gillette", "Gillette 7 O'Clock Super Platinum Blades", "shaving blade,7 oclock", [("5 pcs", 35), ("10 pcs", 68)], 18),
    ("Personal Care & Hygiene", "Shaving", "Gillette", "Gillette Regular Shaving Foam / Gel", "shaving foam,shaving cream", [("50 g (Cream)", 55), ("196 g (Foam)", 225)], 18),
    ("Personal Care & Hygiene", "Hair Colour", "Godrej", "Godrej Expert Rich Creme Hair Colour", "hair dye,godrej,hair colour,sachet", [("1 pack (₹30)", 30)], 18),
    ("Personal Care & Hygiene", "Hair Colour", "Garnier", "Garnier Color Naturals Hair Colour", "garnier hair colour,dye", [("1 pack (Mini)", 99), ("1 pack (Full)", 209)], 18),

    # ==================== 16. HOME & LAUNDRY CARE ====================
    ("Home & Laundry Care", "Detergent Powder", "Surf Excel", "Surf Excel Easy Wash Detergent Powder", "surf excel,surf,detergent,washing powder", [("75 g (₹10)", 10), ("500 g", 68), ("1 kg", 135), ("1.5 kg", 198), ("3 kg", 385)], 18),
    ("Home & Laundry Care", "Detergent Powder", "Surf Excel", "Surf Excel Quick Wash Detergent Powder", "surf excel quick wash,detergent", [("500 g", 112), ("1 kg", 215)], 18),
    ("Home & Laundry Care", "Detergent Powder", "Surf Excel", "Surf Excel Matic Front / Top Load Powder", "surf matic,washing machine powder", [("1 kg", 240), ("2 kg", 460)], 18),
    ("Home & Laundry Care", "Detergent Liquid", "Surf Excel", "Surf Excel Matic Liquid Detergent", "liquid detergent,surf liquid,matic", [("500 ml", 125), ("1 L", 230), ("2 L", 435)], 18),
    ("Home & Laundry Care", "Detergent Powder", "Tide", "Tide Plus Double Power Detergent", "tide,detergent,washing powder", [("80 g (₹10)", 10), ("500 g", 50), ("1 kg", 98), ("2 kg", 190)], 18),
    ("Home & Laundry Care", "Detergent Powder", "Ariel", "Ariel Complete / Matic Detergent Powder", "ariel,detergent", [("75 g (₹10)", 10), ("500 g", 68), ("1 kg", 145)], 18),
    ("Home & Laundry Care", "Detergent Powder", "Rin", "Rin Refresh Lemon & Rose Detergent Powder", "rin,detergent,washing powder", [("100 g (₹10)", 10), ("500 g", 35), ("1 kg", 68)], 18),
    ("Home & Laundry Care", "Detergent Powder", "Wheel", "Active Wheel 2-in-1 Detergent Powder", "wheel,detergent,budget powder", [("120 g (₹10)", 10), ("500 g", 28), ("1 kg", 55)], 18),
    ("Home & Laundry Care", "Detergent Powder", "Ghadi", "Ghadi Detergent Powder", "ghadi,ghari,detergent,washing powder", [("130 g (₹10)", 10), ("500 g", 30), ("1 kg", 58), ("3 kg", 170)], 18),
    ("Home & Laundry Care", "Detergent Powder", "Nirma", "Nirma Washing Powder", "nirma,detergent", [("130 g (₹10)", 10), ("500 g", 32), ("1 kg", 62)], 18),
    ("Home & Laundry Care", "Detergent Bar", "Rin", "Rin Detergent Bar", "rin bar,kapde ka sabun,washing soap", [("75 g (₹5)", 5), ("140 g (₹10)", 10), ("250 g", 22), ("4x250 g", 85)], 18),
    ("Home & Laundry Care", "Detergent Bar", "Surf Excel", "Surf Excel Stain Eraser Bar", "surf bar,washing soap", [("95 g (₹10)", 10), ("200 g", 25), ("4x200 g", 96)], 18),
    ("Home & Laundry Care", "Detergent Bar", "Wheel", "Wheel Green Detergent Bar", "wheel bar,soap", [("75 g (₹5)", 5), ("130 g (₹10)", 10)], 18),
    ("Home & Laundry Care", "Detergent Bar", "Ghadi", "Ghadi Detergent Cake / Bar", "ghadi bar,ghadi sabun", [("80 g (₹5)", 5), ("150 g (₹10)", 10)], 18),
    ("Home & Laundry Care", "Fabric Care", "Comfort", "Comfort After Wash Fabric Conditioner", "comfort,fabric softener,sachet", [("18 ml (₹5 Sachet)", 5), ("220 ml", 60), ("860 ml", 225)], 18),
    ("Home & Laundry Care", "Fabric Care", "Ujala", "Ujala Supreme Liquid Fabric Whitener", "ujala,neel,white clothes", [("30 ml", 12), ("75 ml", 32), ("250 ml", 82)], 18),
    ("Home & Laundry Care", "Fabric Care", "Vanish", "Vanish Oxi Action Stain Remover", "vanish,stain remover", [("180 ml", 65), ("400 ml", 135)], 18),
    ("Home & Laundry Care", "Dishwash", "Vim", "Vim Dishwash Bar", "vim bar,bartan sabun,dishwash", [("65 g (₹5)", 5), ("130 g (₹10)", 10), ("200 g", 20), ("3x200 g", 58), ("500 g Tub", 65)], 18),
    ("Home & Laundry Care", "Dishwash", "Vim", "Vim Lemon Dishwash Liquid Gel", "vim liquid,vim gel,dishwash", [("125 ml (₹20)", 20), ("250 ml", 55), ("500 ml", 115), ("750 ml", 185)], 18),
    ("Home & Laundry Care", "Dishwash", "Exo", "Exo Touch & Shine Dishwash Bar", "exo bar,bartan sabun", [("65 g (₹5)", 5), ("130 g (₹10)", 10), ("250 g", 30), ("500 g Round", 62)], 18),
    ("Home & Laundry Care", "Dishwash", "Pril", "Pril Lime Dishwash Liquid", "pril,dishwash liquid", [("225 ml", 50), ("425 ml", 105), ("750 ml", 165)], 18),
    ("Home & Laundry Care", "Toilet Cleaner", "Harpic", "Harpic Power Plus Toilet Cleaner (Blue)", "harpic,toilet cleaner,bathroom", [("200 ml", 42), ("500 ml", 98), ("1 L", 195)], 18),
    ("Home & Laundry Care", "Toilet Cleaner", "Harpic", "Harpic Bathroom Cleaner (Red)", "harpic red,bathroom cleaner", [("500 ml", 105), ("1 L", 199)], 18),
    ("Home & Laundry Care", "Floor Cleaner", "Lizol", "Lizol Disinfectant Surface & Floor Cleaner", "lizol,floor cleaner,pocha", [("200 ml", 48), ("500 ml", 112), ("1 L", 210), ("2 L", 385)], 18),
    ("Home & Laundry Care", "Floor Cleaner", "Domex", "Domex Fresh Guard Floor & Toilet Cleaner", "domex,bleach,floor cleaner", [("500 ml", 99), ("1 L", 185)], 18),
    ("Home & Laundry Care", "Floor Cleaner", "Gainda", "Gainda / Doctor Black & White Phenyl", "phenyl,phenyle,floor cleaner", [("500 ml", 45), ("1 L", 85)], 18),
    ("Home & Laundry Care", "Glass Cleaner", "Colin", "Colin Glass & Surface Cleaner Spray", "colin,glass cleaner,mirror", [("250 ml", 58), ("500 ml", 105)], 18),
    ("Home & Laundry Care", "Air Freshener", "Odonil", "Odonil Bathroom Air Freshener Block", "odonil,bathroom freshener,room fresh", [("48 g (1 pc)", 42), ("3x48 g", 118)], 18),
    ("Home & Laundry Care", "Air Freshener", "Godrej Aer", "Godrej Aer Pocket Bathroom Fragrance", "aer pocket,godrej aer,freshener", [("10 g (1 pc)", 55)], 18),
    ("Home & Laundry Care", "Pest Control", "Good Knight", "Good Knight Gold Flash Liquid Refill", "good knight,mosquito refill,all out", [("45 ml (Refill)", 82), ("Machine + Refill", 105)], 18),
    ("Home & Laundry Care", "Pest Control", "Good Knight", "Good Knight Fast Card Mosquito Paper", "fast card,mosquito paper,₹10", [("10 cards", 10)], 18),
    ("Home & Laundry Care", "Pest Control", "Good Knight", "Good Knight Low Smoke Mosquito Coils", "coil,mosquito coil,machhar", [("10 coils", 42)], 18),
    ("Home & Laundry Care", "Pest Control", "All Out", "All Out Ultra Liquid Mosquito Refill", "all out,mosquito refill", [("45 ml (Refill)", 84), ("Machine + Refill", 108)], 18),
    ("Home & Laundry Care", "Pest Control", "Hit", "Godrej Kala Hit (Mosquito Spray)", "kala hit,black hit,mosquito spray", [("200 ml", 115), ("400 ml", 215), ("625 ml", 295)], 18),
    ("Home & Laundry Care", "Pest Control", "Hit", "Godrej Lal Hit (Cockroach Spray)", "lal hit,red hit,cockroach spray", [("200 ml", 120), ("400 ml", 225)], 18),
    ("Home & Laundry Care", "Pest Control", "Mortein", "Mortein Rat Kill Cake", "rat kill,chuha dawai,mortein", [("50 g", 38), ("100 g", 68)], 18),
    ("Home & Laundry Care", "Pest Control", "Lakshman Rekha", "Lakshman Rekha Cockroach Chalk", "cockroach chalk,lakshman rekha", [("1 pc", 25)], 18),

    # ==================== 17. BABY & FEMININE CARE ====================
    ("Baby & Feminine Care", "Diapers", "Pampers", "Pampers All Round Protection Pants (S/M/L/XL)", "pampers,diaper,baby diaper", [("1 pc (Loose Counter)", 12), ("4 pcs (Small Pack)", 55), ("20 pcs (Medium)", 299), ("50 pcs (Jumbo)", 699)], 12),
    ("Baby & Feminine Care", "Diapers", "MamyPoko", "MamyPoko Pants Extra Absorb (S/M/L/XL)", "mamypoko,mamy poko,diaper,baby", [("1 pc (Loose Counter)", 11), ("5 pcs (Trial)", 59), ("24 pcs", 315), ("56 pcs", 699)], 12),
    ("Baby & Feminine Care", "Diapers", "Huggies", "Huggies Wonder Pants (S/M/L/XL)", "huggies,diaper", [("5 pcs", 59), ("24 pcs", 310), ("50 pcs", 649)], 12),
    ("Baby & Feminine Care", "Baby Care", "Johnson's", "Johnson's Baby Powder", "johnsons,baby powder", [("50 g", 48), ("100 g", 95), ("200 g", 175)], 18),
    ("Baby & Feminine Care", "Baby Care", "Johnson's", "Johnson's Baby Soap", "johnsons soap,baby soap", [("75 g", 55), ("100 g", 78)], 18),
    ("Baby & Feminine Care", "Baby Care", "Johnson's", "Johnson's Baby Oil", "johnsons oil,baby oil", [("50 ml", 60), ("100 ml", 115), ("200 ml", 220)], 18),
    ("Baby & Feminine Care", "Baby Care", "Himalaya", "Himalaya Gentle Baby Wipes", "baby wipes,himalaya", [("24 wipes", 75), ("72 wipes", 180)], 18),
    ("Baby & Feminine Care", "Baby Food", "Nestle", "Nestle Cerelac Wheat Apple (Stage 1)", "cerelac,baby food,nestle", [("300 g", 285)], 18),
    ("Baby & Feminine Care", "Baby Food", "Nestle", "Nestle Lactogen 1 Infant Formula", "lactogen,baby milk", [("400 g", 435)], 5),
    ("Baby & Feminine Care", "Sanitary Pads", "Whisper", "Whisper Choice Ultra XL Wings", "whisper,pads,sanitary pad", [("6 pads", 45), ("15 pads", 105), ("30 pads", 199)], 0),
    ("Baby & Feminine Care", "Sanitary Pads", "Whisper", "Whisper Ultra Clean XL+", "whisper ultra,pads", [("7 pads", 85), ("15 pads", 175), ("30 pads", 335)], 0),
    ("Baby & Feminine Care", "Sanitary Pads", "Stayfree", "Stayfree Secure Cottony Regular / XL", "stayfree,sanitary pad,pads", [("6 pads", 38), ("18 pads", 98), ("40 pads", 195)], 0),
    ("Baby & Feminine Care", "Sanitary Pads", "Sofy", "Sofy Bodyfit AntiBacteria XL", "sofy,sanitary pad", [("6 pads", 45), ("15 pads", 110)], 0),

    # ==================== 18. STATIONERY & SCHOOL SUPPLIES ====================
    ("Stationery & School Supplies", "Notebooks", "Classmate", "Classmate Long Notebook Single Line (172 Pages)", "classmate,notebook,copy,book,long book", [("1 pc (172p)", 55)], 12),
    ("Stationery & School Supplies", "Notebooks", "Classmate", "Classmate Long Notebook Unruled (172 Pages)", "classmate,unruled,long book,notebook", [("1 pc (172p)", 55)], 12),
    ("Stationery & School Supplies", "Notebooks", "Classmate", "Classmate King Size Notebook (172 Pages)", "classmate,king size,notebook,copy", [("1 pc (172p)", 48)], 12),
    ("Stationery & School Supplies", "Notebooks", "Classmate", "Classmate A4 Notebook Single Line (240 Pages)", "classmate,a4 notebook,register", [("1 pc (240p)", 100)], 12),
    ("Stationery & School Supplies", "Notebooks", "Classmate", "Classmate A4 Notebook Single Line (300 Pages)", "classmate,300 pages,thick notebook", [("1 pc (300p)", 180)], 12),
    ("Stationery & School Supplies", "Notebooks", "Classmate", "Classmate Spiral Notebook (160 Pages)", "spiral notebook,classmate", [("1 pc (160p)", 85)], 12),
    ("Stationery & School Supplies", "Notebooks", "Classmate", "Classmate Four Line / Square Box Notebook", "four line,maths book,kids copy", [("1 pc (172p)", 48)], 12),
    ("Stationery & School Supplies", "Notebooks", "Classmate", "Classmate Drawing Book Unruled (36 Pages)", "drawing book,art book,classmate", [("1 pc (36p)", 30)], 12),
    ("Stationery & School Supplies", "Notebooks", "Classmate", "Classmate Graph Book (32 Pages)", "graph book,maths,classmate", [("1 pc (32p)", 20)], 12),
    ("Stationery & School Supplies", "Notebooks", "Local / Navneet", "Economy School Notebook (100 Pages)", "rough copy,notebook,₹20 book", [("1 pc (100p)", 25), ("1 pc (200p)", 45)], 12),
    ("Stationery & School Supplies", "Pens", "Cello", "Cello Gripper Ball Pen (Blue / Black)", "cello pen,ball pen,blue pen,₹10", [("1 pc", 10), ("5 pcs Pack", 50)], 18),
    ("Stationery & School Supplies", "Pens", "Cello", "Cello Butterflow Ball Pen", "butterflow,cello pen,smooth pen", [("1 pc", 15)], 18),
    ("Stationery & School Supplies", "Pens", "Cello", "Cello Pinpoint / Finegrip Ball Pen", "pinpoint,cello pen,₹10", [("1 pc", 10)], 18),
    ("Stationery & School Supplies", "Pens", "Reynolds", "Reynolds 045 Fine Carbure Ball Pen", "reynolds,ball pen,₹7", [("1 pc", 10)], 18),
    ("Stationery & School Supplies", "Pens", "Reynolds", "Reynolds Trimax Gel Pen (Blue / Black)", "trimax,gel pen,reynolds", [("1 pc", 50)], 18),
    ("Stationery & School Supplies", "Pens", "Linc", "Linc Pentonic Ball Pen (Blue / Black)", "pentonic,linc pen,₹10", [("1 pc", 10)], 18),
    ("Stationery & School Supplies", "Pens", "Linc", "Linc Glyser / Starline Ball Pen", "linc pen,₹5 pen", [("1 pc", 5)], 18),
    ("Stationery & School Supplies", "Pens", "Hauser", "Hauser XO Ball Pen (Blue / Black)", "hauser xo,ball pen,₹10", [("1 pc", 10)], 18),
    ("Stationery & School Supplies", "Pens", "Classmate", "Classmate Octane Gel Pen (Blue / Black)", "octane,gel pen,classmate,₹10", [("1 pc", 10), ("5 pcs Pack", 50)], 18),
    ("Stationery & School Supplies", "Pens", "Rorito", "Rorito Fanta Glide / Flymax Gel Pen", "rorito,gel pen", [("1 pc", 10)], 18),
    ("Stationery & School Supplies", "Pencils", "Nataraj", "Nataraj 621 HB Pencils", "nataraj pencil,pencil,₹5", [("1 pc", 5), ("10 pcs Box", 50)], 12),
    ("Stationery & School Supplies", "Pencils", "Apsara", "Apsara Platinum Extra Dark Pencils", "apsara pencil,dark pencil", [("1 pc", 7), ("10 pcs Box", 65)], 12),
    ("Stationery & School Supplies", "Eraser & Sharpener", "Apsara", "Apsara Non-Dust Eraser", "eraser,rubber,apsara,₹5", [("1 pc", 5)], 12),
    ("Stationery & School Supplies", "Eraser & Sharpener", "Nataraj", "Nataraj Sharpener", "sharpener,cutter,nataraj,₹5", [("1 pc", 5)], 12),
    ("Stationery & School Supplies", "Geometry", "Camlin", "Camlin Scholar / Classmate Octane Geometry Box", "geometry box,compass box,school", [("1 Set", 110)], 12),
    ("Stationery & School Supplies", "Scale", "Nataraj", "Nataraj Plastic Scale / Ruler", "scale,ruler,15cm,30cm", [("15 cm (6 inch)", 5), ("30 cm (12 inch)", 15)], 12),
    ("Stationery & School Supplies", "Colours", "Camlin", "Camlin Wax Crayons (12 Shades)", "crayons,colour,kids art,camlin", [("12 Shades", 25), ("24 Shades", 55)], 12),
    ("Stationery & School Supplies", "Colours", "Camlin", "Camlin Sketch Pens (12 Shades)", "sketch pens,colours,camlin", [("12 Shades", 45)], 12),
    ("Stationery & School Supplies", "Colours", "Doms", "Doms Colour Pencils (12 Shades)", "colour pencil,doms,drawing", [("12 Shades", 60)], 12),
    ("Stationery & School Supplies", "Markers", "Camlin", "Camlin Permanent / Whiteboard Marker", "marker,permanent marker,whiteboard", [("1 pc", 25)], 18),
    ("Stationery & School Supplies", "Adhesives", "Fevicol", "Fevicol MR White Glue Squeeze Bottle", "fevicol,glue,gum,craft", [("22.5 g (₹10)", 10), ("50 g", 25), ("100 g", 45)], 18),
    ("Stationery & School Supplies", "Adhesives", "Fevistick", "Fevistick Super Glue Stick", "fevistick,glue stick", [("8 g", 25), ("15 g", 45)], 18),
    ("Stationery & School Supplies", "Adhesives", "Fevikwik", "Fevikwik Instant Adhesive", "fevikwik,super glue,instant glue,₹5", [("0.5 g (₹5)", 5), ("1 g (₹10)", 10)], 18),
    ("Stationery & School Supplies", "Tapes & Office", "Wonder", "Transparent Cello Tape (0.5 inch / 1 inch)", "cello tape,tape,scotch tape", [("0.5 inch", 15), ("1 inch", 25)], 18),
    ("Stationery & School Supplies", "Tapes & Office", "Wonder", "Brown Packing Tape (2 inch)", "brown tape,packing tape", [("2 inch", 45)], 18),
    ("Stationery & School Supplies", "Tapes & Office", "Kangaro", "Kangaro No.10 Stapler", "stapler,kangaro,office", [("1 pc", 65)], 18),
    ("Stationery & School Supplies", "Tapes & Office", "Kangaro", "Kangaro No.10 Stapler Pins", "stapler pins,pins", [("1 Box (1000 pins)", 18)], 18),
    ("Stationery & School Supplies", "Paper", "JK Copier", "JK Copier A4 Paper (Loose 10 Sheets / Ream)", "a4 paper,xerox paper,sheets", [("10 Sheets", 10), ("500 Sheets Ream", 310)], 12),
    ("Stationery & School Supplies", "School Utility", "Local", "Chart Paper (White / Colour)", "chart paper,project,school", [("1 Sheet", 10)], 12),
    ("Stationery & School Supplies", "School Utility", "Local", "Exam Writing Pad / Clipboard", "exam pad,clipboard,school", [("1 pc", 55)], 18),
    ("Stationery & School Supplies", "School Utility", "Local", "Brown Book Cover Roll", "book cover,brown paper,school", [("1 Roll", 25)], 12),
    ("Stationery & School Supplies", "Correction", "Faber-Castell", "Correction Pen / Whitener", "whitener,correction pen", [("1 pc", 25)], 18),

    # ==================== 19. OTC HEALTH & FIRST AID ====================
    ("OTC Health & First Aid", "Cold & Cough", "Vicks", "Vicks VapoRub Balm", "vicks,vaporub,cold,balm,zukaam", [("5 ml (₹22)", 22), ("10 ml", 48), ("25 ml", 105), ("50 ml", 185)], 12),
    ("OTC Health & First Aid", "Cold & Cough", "Vicks", "Vicks Inhaler", "vicks inhaler,blocked nose", [("1 pc", 65)], 12),
    ("OTC Health & First Aid", "Cold & Cough", "Vicks", "Vicks Cough Drops (Menthol / Ginger / Honey)", "vicks goli,cough drop,₹1,₹2", [("1 pc (₹1)", 1), ("1 pc (₹2)", 2), ("20 pcs Pouch", 38)], 12),
    ("OTC Health & First Aid", "Cold & Cough", "Halls", "Halls Mentho-Lyptus Cough Drops", "halls,cough candy,throat", [("1 pc (₹2)", 2)], 18),
    ("OTC Health & First Aid", "Cold & Cough", "Strepsils", "Strepsils Throat Lozenges (Strip of 8)", "strepsils,sore throat,gala", [("8 Lozenges", 36)], 12),
    ("OTC Health & First Aid", "Digestion", "Eno", "Eno Fruit Salt Sachet (Regular / Lemon)", "eno,acidity,gas,pait dard,sachet", [("5 g Sachet", 10), ("100 g Bottle", 145)], 12),
    ("OTC Health & First Aid", "Digestion", "Dabur", "Dabur Pudin Hara Pearls", "pudin hara,gas,stomach", [("10 Pearls", 30)], 12),
    ("OTC Health & First Aid", "Digestion", "Dabur", "Dabur Hajmola Regular / Imli", "hajmola,digestion,sachet", [("1 Sachet (₹2)", 2), ("120 Tablets Bottle", 72)], 12),
    ("OTC Health & First Aid", "Digestion", "Digene", "Digene Acidity & Gas Relief Tablets (Mint)", "digene,acidity,gas tablet", [("15 Tablets", 26)], 12),
    ("OTC Health & First Aid", "Pain Relief", "Zandu", "Zandu Balm", "zandu balm,headache,sir dard", [("8 ml", 45), ("25 ml", 108)], 12),
    ("OTC Health & First Aid", "Pain Relief", "Amrutanjan", "Amrutanjan Strong Pain Balm (Yellow / Red)", "amrutanjan,balm,headache,south", [("8 ml", 45), ("27.5 ml", 110)], 12),
    ("OTC Health & First Aid", "Pain Relief", "Moov", "Moov Pain Relief Cream / Spray", "moov,back pain,joint pain", [("15 g Cream", 72), ("30 g Cream", 128), ("80 g Spray", 265)], 12),
    ("OTC Health & First Aid", "Pain Relief", "Volini", "Volini Pain Relief Gel / Spray", "volini,pain spray,sprain", [("15 g Gel", 75), ("60 g Spray", 215)], 12),
    ("OTC Health & First Aid", "Pain Relief", "Iodex", "Iodex Pain Relief Balm", "iodex,balm,sprain", [("16 g", 72), ("40 g", 155)], 12),
    ("OTC Health & First Aid", "First Aid", "Dettol", "Dettol Antiseptic Disinfectant Liquid", "dettol liquid,antiseptic,cut,wound", [("60 ml", 38), ("125 ml", 72), ("250 ml", 138), ("550 ml", 245)], 12),
    ("OTC Health & First Aid", "First Aid", "Savlon", "Savlon Antiseptic Liquid", "savlon,antiseptic", [("100 ml", 58), ("200 ml", 108)], 12),
    ("OTC Health & First Aid", "First Aid", "Band-Aid", "Band-Aid Washproof Plaster Strips", "band aid,bandaid,plaster,cut", [("1 Strip (₹3)", 3), ("10 Strips", 28), ("100 Strips Box", 240)], 12),
    ("OTC Health & First Aid", "First Aid", "Boroline", "Boroline Antiseptic Ayurvedic Cream", "boroline,lip cream,cut,winter", [("20 g Tube", 45), ("40 g Tube", 82)], 12),
    ("OTC Health & First Aid", "First Aid", "Boroplus", "Boroplus Antiseptic Cream", "boroplus,winter cream", [("19 ml", 42), ("40 ml", 82)], 12),
    ("OTC Health & First Aid", "Hydration", "Electral", "Electral ORS Powder Sachet", "ors,electral,dehydration,loose motion", [("21.8 g Sachet", 22)], 12),
    ("OTC Health & First Aid", "Hydration", "ORSL", "ORSL Apple / Orange Ready-to-Drink Tetra", "orsl,ors drink,energy", [("200 ml", 42)], 12),
    ("OTC Health & First Aid", "Immunity", "Dabur", "Dabur Chyawanprash", "chyawanprash,dabur,winter", [("250 g", 115), ("500 g", 215), ("1 kg", 395)], 12),
    ("OTC Health & First Aid", "First Aid", "Local", "Absorbent Surgical Cotton Roll", "cotton,rui,first aid", [("50 g", 30), ("100 g", 55)], 12),

    # ==================== 20. POOJA & FESTIVAL ESSENTIALS ====================
    ("Pooja & Festival Essentials", "Agarbatti", "Cycle", "Cycle Three in One Agarbatti (Incense Sticks)", "cycle agarbatti,agarbatti,incense,pooja,oodbatti", [("15 Sticks (₹10)", 10), ("35 Sticks (₹20)", 20), ("108 Sticks (₹55)", 55), ("240 g Economy", 115)], 5),
    ("Pooja & Festival Essentials", "Agarbatti", "Cycle", "Cycle Lia / Woods Agarbatti", "lia agarbatti,cycle,incense", [("₹20 Pack", 20), ("₹50 Pack", 50)], 5),
    ("Pooja & Festival Essentials", "Agarbatti", "Mangaldeep", "Mangaldeep Sandal / Treya Agarbatti", "mangaldeep,agarbatti,pooja", [("₹10 Pack", 10), ("₹20 Pack", 20), ("₹50 Pack", 50)], 5),
    ("Pooja & Festival Essentials", "Agarbatti", "Zed Black", "Zed Black 3-in-1 Agarbatti", "zed black,agarbatti", [("₹15 Pack", 15), ("₹50 Pack", 50)], 5),
    ("Pooja & Festival Essentials", "Dhoop", "Cycle", "Cycle Dhoop Cones / Sambrani Cups", "dhoop,sambrani,cup dhoop,pooja", [("12 Cups", 65), ("20 Cones", 35)], 5),
    ("Pooja & Festival Essentials", "Camphor", "Cycle", "Pure Camphor Tablets (Kapoor / Karpooram)", "kapoor,camphor,karpooram,pooja", [("10 g (₹20)", 20), ("50 g", 85), ("100 g", 160)], 5),
    ("Pooja & Festival Essentials", "Puja Oil", "Deepam", "Deepam Lamp Oil (Puja Oil)", "pooja oil,deepam oil,diya oil,til oil", [("500 ml", 115), ("1 L", 220)], 5),
    ("Pooja & Festival Essentials", "Puja Items", "Local", "Cotton Wicks (Batti — Long / Round)", "batti,cotton wicks,diya batti,vathulu", [("1 Pack (₹10)", 10), ("1 Pack (₹20)", 20)], 5),
    ("Pooja & Festival Essentials", "Puja Items", "Local", "Kumkum / Haldi / Vibhuti Puja Pack", "kumkum,pasupu,haldi,tilak,pooja", [("50 g", 20), ("100 g", 35)], 5),
    ("Pooja & Festival Essentials", "Puja Items", "Dabur", "Dabur Gulabari Rose Water", "gulab jal,rose water,pooja,face", [("59 ml", 30), ("120 ml", 52), ("250 ml", 88)], 18),
    ("Pooja & Festival Essentials", "Matchbox", "Home Lite", "Home Lite / Ship Safety Matchbox", "matchbox,machis,aggipetta,₹2", [("1 Box (₹2)", 2), ("10 Boxes Bundle", 20)], 12),
    ("Pooja & Festival Essentials", "Matchbox", "Aim", "Aim Long Puja Matchbox", "puja matchbox,long machis", [("1 Box", 5)], 12),

    # ==================== 21. HOUSEHOLD, ELECTRICAL & UTILITY ====================
    ("Household, Electrical & Utility", "Batteries", "Eveready", "Eveready Red Heavy Duty AA Battery", "battery,cell,aa battery,eveready,remote", [("1 pc", 18), ("4 pcs Pack", 70)], 18),
    ("Household, Electrical & Utility", "Batteries", "Eveready", "Eveready Red Heavy Duty AAA Battery", "aaa battery,remote cell,eveready", [("1 pc", 18), ("4 pcs Pack", 70)], 18),
    ("Household, Electrical & Utility", "Batteries", "Duracell", "Duracell Ultra Alkaline AA / AAA Battery", "duracell,alkaline battery", [("2 pcs Pack", 85), ("4 pcs Pack", 165)], 18),
    ("Household, Electrical & Utility", "Batteries", "Eveready", "Eveready 9V Transistor Battery", "9v battery,square battery", [("1 pc", 55)], 18),
    ("Household, Electrical & Utility", "LED Bulbs", "Philips", "Philips Ace Saver LED Bulb Cool Day Light", "led bulb,bulb,philips,light", [("9 W", 95), ("12 W", 145), ("15 W", 195)], 12),
    ("Household, Electrical & Utility", "LED Bulbs", "Syska", "Syska LED Bulb Cool Day Light", "syska bulb,led bulb", [("9 W", 85), ("12 W", 130)], 12),
    ("Household, Electrical & Utility", "Scrubbers", "Scotch-Brite", "Scotch-Brite Scrub Pad (Green)", "scotch brite,scrubber,bartan juna", [("1 pc (₹15)", 15), ("3 pcs Pack", 42)], 18),
    ("Household, Electrical & Utility", "Scrubbers", "Scotch-Brite", "Scotch-Brite Stainless Steel Scrubber", "steel scrubber,juna,tar", [("1 pc", 25)], 18),
    ("Household, Electrical & Utility", "Scrubbers", "Scotch-Brite", "Scotch-Brite Sponge Wipe", "sponge wipe,kitchen wipe", [("1 pc", 65), ("3 pcs Pack", 175)], 18),
    ("Household, Electrical & Utility", "Cleaning", "Gala", "Gala No Dust Broom (Jhadu)", "jhadu,broom,cheepuru,gala", [("1 pc", 165)], 5),
    ("Household, Electrical & Utility", "Cleaning", "Gala", "Gala Cotton / Microfiber Floor Mop Refill", "mop,pocha,gala", [("1 pc", 130)], 18),
    ("Household, Electrical & Utility", "Kitchen Wrap", "Freshwrapp", "Hindalco Freshwrapp Aluminium Foil", "aluminium foil,roti wrap,foil", [("9 m", 85), ("18 m", 155), ("72 m", 495)], 18),
    ("Household, Electrical & Utility", "Kitchen Wrap", "Oddy", "Oddy Uniwraps Food Wrapping Paper", "butter paper,roti paper,oddy", [("11 m", 95), ("25 m", 195)], 12),
    ("Household, Electrical & Utility", "Garbage Bags", "Shalimar", "Shalimar Garbage Bags (Medium / Large)", "garbage bag,dustbin cover,trash bag", [("30 Bags (Medium)", 85), ("15 Bags (Large)", 85)], 18),
    ("Household, Electrical & Utility", "Disposables", "Local", "Paper Tea Cups (Pack of 50)", "paper cup,disposable cup,chai cup", [("50 pcs", 45)], 18),
    ("Household, Electrical & Utility", "Disposables", "Local", "Disposable Paper Plates (Pack of 25)", "paper plate,disposable plate,party", [("25 pcs", 40)], 18),
    ("Household, Electrical & Utility", "Disposables", "Local", "Tissue Paper Napkins (Pack of 50 / 100)", "tissue,napkin,paper napkin", [("50 Pulls", 35), ("100 Pulls", 60)], 18),
    ("Household, Electrical & Utility", "Candles & Utility", "Local", "White Wax Candles (Pack of 6)", "candle,mombatti,power cut", [("6 pcs", 30)], 12),
    ("Household, Electrical & Utility", "Candles & Utility", "Local", "Gas Lighter (Stainless Steel)", "gas lighter,kitchen lighter", [("1 pc", 95)], 18),
    ("Household, Electrical & Utility", "Candles & Utility", "Local", "Plastic Cloth Clips (Pack of 12)", "cloth clips,laundry clips", [("12 pcs", 45)], 18),
    ("Household, Electrical & Utility", "Shoe Care", "Cherry Blossom", "Cherry Blossom Black Shoe Polish Wax", "shoe polish,cherry blossom", [("15 g", 38), ("40 g", 78)], 18),
    ("Household, Electrical & Utility", "Shoe Care", "Cherry Blossom", "Cherry Blossom Liquid Shoe Polish", "liquid shoe polish", [("75 ml", 99)], 18),

    # ==================== 22. MOUTH FRESHENERS & COUNTER IMPULSE ====================
    ("Mouth Fresheners & Counter Impulse", "Gum", "Center Fresh", "Center Fresh Mint Chewing Gum", "center fresh,gum,chewing gum,₹1", [("1 pc (₹1)", 1), ("10 pcs Pack", 10)], 18),
    ("Mouth Fresheners & Counter Impulse", "Gum", "Center Fruit", "Center Fruit Strawberry / Tutti Frutti Gum", "center fruit,gum,₹1", [("1 pc (₹1)", 1)], 18),
    ("Mouth Fresheners & Counter Impulse", "Gum", "Happydent", "Happydent White Xylitol Gum", "happydent,mint gum,₹1,₹10", [("1 pc (₹1)", 1), ("10 pcs Blister", 10)], 18),
    ("Mouth Fresheners & Counter Impulse", "Gum", "Boomer", "Boomer Strawberry Bubble Gum", "boomer,bubble gum,₹1", [("1 pc (₹1)", 1)], 18),
    ("Mouth Fresheners & Counter Impulse", "Gum", "Orbit", "Orbit Sugarfree Spearmint / Sweetmint Gum", "orbit,sugarfree gum,₹5,₹10", [("4 pcs (₹5)", 5), ("8 pcs (₹10)", 10)], 18),
    ("Mouth Fresheners & Counter Impulse", "Mint", "Mentos", "Mentos Mint / Fruit Roll", "mentos,mint,₹10", [("1 pc (₹1)", 1), ("Roll (₹10)", 10)], 18),
    ("Mouth Fresheners & Counter Impulse", "Mint", "Polo", "Nestle Polo Mint Ring Roll", "polo,mint,₹10", [("15 g (₹10)", 10)], 18),
    ("Mouth Fresheners & Counter Impulse", "Candy", "Pulse", "Pass Pass Pulse Kachcha Aam Candy", "pulse,candy,toffee,₹1", [("1 pc (₹1)", 1)], 18),
    ("Mouth Fresheners & Counter Impulse", "Candy", "Parle", "Parle Melody Chocolaty Toffee", "melody,toffee,candy,₹1", [("1 pc (₹1)", 1)], 18),
    ("Mouth Fresheners & Counter Impulse", "Candy", "Parle", "Parle Mango Bite / Kaccha Mango Bite", "mango bite,kaccha mango,toffee,₹1", [("1 pc (₹1)", 1)], 18),
    ("Mouth Fresheners & Counter Impulse", "Candy", "Cadbury", "Cadbury Choclairs Gold", "eclairs,choclairs,toffee,₹2", [("1 pc (₹2)", 2)], 18),
    ("Mouth Fresheners & Counter Impulse", "Candy", "Alpenliebe", "Alpenliebe Caramel / Juzt Jelly", "alpenliebe,toffee,jelly,₹1", [("1 pc (₹1)", 1)], 18),
    ("Mouth Fresheners & Counter Impulse", "Candy", "Kopiko", "Kopiko Cappuccino / Coffee Candy", "kopiko,coffee candy,₹1", [("1 pc (₹1)", 1)], 18),
    ("Mouth Fresheners & Counter Impulse", "Mouth Freshener", "Pass Pass", "Pass Pass Natural Mouth Freshener", "pass pass,mukhwas,saunf,₹2", [("1 Sachet (₹2)", 2), ("100 g Jar", 95)], 18),
    ("Mouth Fresheners & Counter Impulse", "Mouth Freshener", "Rajnigandha", "Rajnigandha Silver Pearls Elaichi", "silver pearls,elaichi,mouth freshener", [("1 Sachet (₹5)", 5), ("6 g Tin", 65)], 18),

    # ==================== 23. PET CARE ====================
    ("Pet Care", "Dog Food", "Pedigree", "Pedigree Adult Chicken & Vegetables Dry Dog Food", "pedigree,dog food,pet food", [("100 g (₹30)", 30), ("370 g", 110), ("1.2 kg", 320), ("3 kg", 760)], 18),
    ("Pet Care", "Dog Food", "Pedigree", "Pedigree Puppy Chicken & Milk Dry Dog Food", "pedigree puppy,dog food", [("100 g (₹30)", 30), ("370 g", 115), ("1.2 kg", 335)], 18),
    ("Pet Care", "Dog Food", "Pedigree", "Pedigree Adult Chicken & Liver Gravy Pouch", "pedigree gravy,wet dog food", [("70 g Pouch", 45)], 18),
    ("Pet Care", "Cat Food", "Whiskas", "Whiskas Adult Ocean Fish / Tuna Gravy Pouch", "whiskas,cat food,pouch", [("80 g Pouch", 50)], 18),
    ("Pet Care", "Cat Food", "Whiskas", "Whiskas Adult Ocean Fish Dry Cat Food", "whiskas dry,cat food", [("450 g", 220), ("1.2 kg", 525)], 18),
    ("Pet Care", "Dog Food", "Drools", "Drools Adult Chicken & Egg Dog Food", "drools,dog food", [("400 g", 105), ("1.2 kg", 295)], 18),
]

# Additional single/multi-SKU packed staples to round out every major Indian kirana aisle
EXTRA_PACKED = [
    # More regional South/Hyderabad & North/West staples
    ("Noodles, Pasta & Instant Food", "Vermicelli", "MTR", "MTR Bambino / Seviyan Payasam Mix", "payasam,kheer mix,mtr", [("180 g", 75)], 18),
    ("Snacks, Chips & Namkeen", "South Snacks", "Cycle / Local", "Banana Chips (Kerala Style Salted)", "banana chips,arati kaya chips,south", [("100 g", 50), ("200 g", 95)], 12),
    ("Snacks, Chips & Namkeen", "South Snacks", "Haldiram's", "Haldiram's Murukku / Chakli", "murukku,chakli,janthikalu,south snack", [("150 g", 60)], 12),
    ("Snacks, Chips & Namkeen", "Makhana", "Farmley", "Farmley Roasted Peri Peri / Cream Onion Makhana", "makhana,fox nuts,healthy snack", [("30 g", 45), ("65 g", 99)], 12),
    ("Snacks, Chips & Namkeen", "Namkeen", "Gopal", "Gopal Gathiya / Chavana", "gopal,gathiya,namkeen,west", [("45 g (₹10)", 10), ("200 g", 48)], 12),
    ("Dairy, Bread & Eggs", "Sweet", "Chitale", "Chitale Bandhu Bakarwadi", "chitale,bakarwadi,pune snack", [("200 g", 95)], 12),
    ("Dairy, Bread & Eggs", "Sweets", "Haldiram's", "Haldiram's Soan Papdi", "soan papdi,sweet,diwali,mithai", [("250 g", 95), ("500 g", 175)], 5),
    ("Dairy, Bread & Eggs", "Sweets", "Haldiram's", "Haldiram's Rasgulla / Gulab Jamun Tin", "rasgulla,gulab jamun,tin,mithai", [("500 g", 135), ("1 kg", 250)], 5),
    ("Dairy, Bread & Eggs", "Sweets", "Amul", "Amul Mithai Mate Condensed Milk", "mithai mate,condensed milk,amul", [("200 g", 68), ("400 g", 132)], 12),
    ("Spices & Masalas", "Coconut Milk", "Dabur", "Dabur Hommade Coconut Milk", "coconut milk,kobbari paalu,curry", [("200 ml", 75)], 12),
    ("Spices & Masalas", "Baking", "Weikfield", "Weikfield Baking Powder / Baking Soda", "baking powder,baking soda,cake,weikfield", [("50 g", 25), ("100 g", 45)], 18),
    ("Spices & Masalas", "Baking", "Weikfield", "Weikfield Cornflour", "cornflour,corn starch,weikfield", [("100 g", 35), ("250 g", 72)], 12),
    ("Spices & Masalas", "Baking", "Weikfield", "Weikfield Custard Powder Vanilla", "custard powder,vanilla,dessert", [("100 g", 45), ("300 g", 110)], 18),
    ("Spices & Masalas", "Baking", "Blue Bird", "Blue Bird Instant Dry Yeast", "yeast,baking,bread yeast", [("25 g", 45)], 12),
    ("Spices & Masalas", "Baking", "Hershey's", "Hershey's Chocolate Syrup", "chocolate syrup,hersheys,milkshake", [("200 g", 105), ("623 g", 235)], 18),
    ("Spices & Masalas", "Tamarind", "Dabur", "Dabur Hommade Tamarind Paste", "imli paste,tamarind,chintapandu", [("200 g", 70)], 12),
    ("Personal Care & Hygiene", "Lip Care", "Nivea", "Nivea Original / Cherry Lip Balm", "lip balm,nivea,winter", [("4.8 g", 165)], 18),
    ("Personal Care & Hygiene", "Hand Sanitizer", "Dettol", "Dettol Instant Hand Sanitizer", "sanitizer,dettol", [("50 ml", 35), ("200 ml", 110)], 18),
    ("Personal Care & Hygiene", "Hair Gel", "Set Wet", "Set Wet Cool Hold / Vertical Hold Hair Gel", "set wet,hair gel,sachet", [("10 ml (₹10 Sachet)", 10), ("50 ml", 55), ("100 ml", 99)], 18),
    ("Personal Care & Hygiene", "Cotton & Earbuds", "Johnson's", "Johnson's / Tulip Cotton Ear Buds", "earbuds,cotton buds,qtip", [("50 Stems", 35), ("100 Stems", 60)], 12),
    ("Home & Laundry Care", "Shoe / Clothes", "Naphthalene", "Naphthalene Moth Balls (Phenol Goli)", "naphthalene,moth balls,kapda goli", [("100 g", 35), ("200 g", 65)], 18),
    ("Home & Laundry Care", "Drain Cleaner", "Drainex", "Kiwi Drainex Drain Cleaner Powder", "drainex,sink block,drain cleaner", [("50 g", 38)], 18),
    ("Cold Drinks, Water & Juices", "Electrolyte", "Gatorade", "Gatorade Blue Bolt / Lemon Sports Drink", "gatorade,sports drink,electrolyte", [("500 ml", 50)], 28),
    ("Cold Drinks, Water & Juices", "Coconut Water", "Real", "Real Activ 100% Tender Coconut Water", "coconut water,nariyal paani,real", [("200 ml", 40), ("1 L", 130)], 12),
    ("Cold Drinks, Water & Juices", "Iced Tea", "Lipton", "Lipton Lemon Iced Tea", "iced tea,lipton", [("250 ml", 25), ("350 ml", 40)], 18),
    ("Cold Drinks, Water & Juices", "Cold Coffee", "Nescafe", "Nescafe Chilled Latte / Intense Cafe Can", "cold coffee,nescafe can", [("180 ml", 45)], 18),
    ("Cold Drinks, Water & Juices", "Milkshake", "Cavins", "Cavin's Chocolate / Strawberry / Vanilla Milkshake", "cavins,milkshake,south", [("180 ml", 35)], 12),
    ("Cold Drinks, Water & Juices", "Milkshake", "Hershey's", "Hershey's Chocolate / Cookies n Creme Milkshake", "hersheys milkshake", [("180 ml", 40)], 12),
    ("Cold Drinks, Water & Juices", "Probiotic", "Yakult", "Yakult Probiotic Health Drink (Pack of 5)", "yakult,probiotic,gut health", [("5x65 ml", 90)], 18),
    ("Biscuits, Cookies & Bakery", "Wafers", "Pickwick", "Pickwick / Dukes Waffy Cream Wafers", "waffy,wafers,dukes,cream wafer", [("60 g", 20), ("75 g", 30)], 18),
    ("Biscuits, Cookies & Bakery", "Toast", "Parle", "Parle Real Elaichi Premium Rusk", "parle rusk,elaichi toast", [("182 g", 35), ("300 g", 55)], 5),
    ("Chocolates & Confectionery", "Chocolate", "Ferrero", "Ferrero Rocher Premium Chocolates", "ferrero rocher,gift chocolate", [("4 pcs", 175), ("16 pcs", 580)], 18),
    ("Chocolates & Confectionery", "Chocolate", "Cadbury", "Cadbury Fuse Peanut & Caramel Bar", "fuse,cadbury,peanut bar", [("24 g (₹20)", 20), ("45 g (₹40)", 40)], 18),
    ("Chocolates & Confectionery", "Chocolate", "Cadbury", "Cadbury Nutties", "nutties,chocolate nuts", [("30 g", 45)], 18),
    ("Chocolates & Confectionery", "Chocolate", "Nestle", "Nestle BarOne / Crispello", "barone,crispello,nestle", [("25 g (₹20)", 20), ("35 g (₹35)", 35)], 18),
    ("Chocolates & Confectionery", "Marshmallow & Candy", "Chupa Chups", "Chupa Chups Lollipop / Sour Belt", "chupa chups,lollipop,sour belt,₹10", [("1 pc (₹10)", 10)], 18),
]

# ==================== LOOSE KIRANA STAPLES (NULL PRICES — OWNER SETS RATE) ====================
# Format: (category, sub_category, product_name, billing_unit, quick_qty_presets, aliases, gst_pct)
LOOSE_STAPLES = [
    # --- Rice & Grains (Loose) ---
    ("Atta, Rice & Grains", "Loose Rice", "Sona Masoori Rice (Old)", "kg", "0.5,1,2,5", "sona masoori,biyyam,rice,chawal,old rice", 0),
    ("Atta, Rice & Grains", "Loose Rice", "Sona Masoori Rice (New)", "kg", "0.5,1,2,5", "sona masoori,new rice,biyyam,chawal", 0),
    ("Atta, Rice & Grains", "Loose Rice", "HMT Kolam Rice", "kg", "0.5,1,2,5", "hmt,kolam,rice,chawal,biyyam", 0),
    ("Atta, Rice & Grains", "Loose Rice", "Wada Kolam Rice", "kg", "0.5,1,2,5", "wada kolam,kolam rice,chawal", 0),
    ("Atta, Rice & Grains", "Loose Rice", "Basmati Rice (Long Grain)", "kg", "0.5,1,2,5", "basmati,biryani rice,chawal,biyyam", 0),
    ("Atta, Rice & Grains", "Loose Rice", "Basmati Rice (Tibar / Dubar)", "kg", "0.5,1,2,5", "basmati,tibar,dubar,broken basmati,chawal", 0),
    ("Atta, Rice & Grains", "Loose Rice", "Basmati Tukda (Broken Rice)", "kg", "0.5,1,2,5", "tukda,kanki,broken rice,khichdi rice", 0),
    ("Atta, Rice & Grains", "Loose Rice", "Idli Rice (Parboiled)", "kg", "0.5,1,2,5", "idli rice,idly biyyam,dosa rice,boiled rice", 0),
    ("Atta, Rice & Grains", "Loose Rice", "Boiled Rice (Uppudu Biyyam)", "kg", "0.5,1,2,5", "boiled rice,uppudu biyyam,ponni,parboiled", 0),
    ("Atta, Rice & Grains", "Loose Rice", "Ponni Boiled Rice", "kg", "0.5,1,2,5", "ponni rice,south rice,tamil rice", 0),
    ("Atta, Rice & Grains", "Loose Rice", "Brown Rice", "kg", "0.5,1,2", "brown rice,healthy rice,biyyam", 0),
    ("Atta, Rice & Grains", "Loose Rice", "Ration / Regular Raw Rice", "kg", "1,2,5,10", "raw rice,chawal,biyyam,daily rice", 0),
    ("Atta, Rice & Grains", "Loose Grains", "Whole Wheat (Sharbati Gehu)", "kg", "1,2,5,10", "wheat,gehu,godhumalu,sharbati", 0),
    ("Atta, Rice & Grains", "Loose Grains", "Whole Wheat (Lokwan Gehu)", "kg", "1,2,5,10", "wheat,lokwan,gehu,godhumalu", 0),
    ("Atta, Rice & Grains", "Loose Grains", "Jowar (Sorghum / Jonnalu)", "kg", "0.5,1,2", "jowar,jonnalu,millet,bhakri", 0),
    ("Atta, Rice & Grains", "Loose Grains", "Bajra (Pearl Millet / Sajjalu)", "kg", "0.5,1,2", "bajra,sajjalu,millet", 0),
    ("Atta, Rice & Grains", "Loose Grains", "Ragi (Finger Millet / Ragulu)", "kg", "0.5,1,2", "ragi,ragulu,nachni,millet", 0),
    ("Atta, Rice & Grains", "Loose Grains", "Foxtail Millet (Korralu / Kangni)", "kg", "0.5,1", "korralu,foxtail millet,millet", 0),
    ("Atta, Rice & Grains", "Loose Grains", "Barley (Jau)", "kg", "0.25,0.5,1", "barley,jau,yavalu", 0),
    ("Atta, Rice & Grains", "Loose Flours", "Chakki Fresh Wheat Atta", "kg", "1,2,5", "atta,aata,wheat flour,godhuma pindi", 0),
    ("Atta, Rice & Grains", "Loose Flours", "Besan (Chana Dal Flour)", "kg", "0.25,0.5,1", "besan,chana flour,senaga pindi,gram flour", 0),
    ("Atta, Rice & Grains", "Loose Flours", "Maida (Refined Flour)", "kg", "0.25,0.5,1", "maida,refined flour", 0),
    ("Atta, Rice & Grains", "Loose Flours", "Bombay Rava (Sooji / Fine)", "kg", "0.25,0.5,1", "rava,sooji,suji,bombay rava,upma rava", 0),
    ("Atta, Rice & Grains", "Loose Flours", "Bansi Rava (Wheat Rava / Lapsi)", "kg", "0.25,0.5,1", "bansi rava,godhuma rava,dalia,broken wheat", 0),
    ("Atta, Rice & Grains", "Loose Flours", "Idli Rava", "kg", "0.5,1,2", "idli rava,idly rava", 0),
    ("Atta, Rice & Grains", "Loose Flours", "Rice Flour (Biyyam Pindi)", "kg", "0.5,1", "rice flour,chawal atta,biyyam pindi", 0),
    ("Atta, Rice & Grains", "Loose Flours", "Jowar Flour (Jonna Pindi)", "kg", "0.5,1", "jowar atta,jonna pindi,bhakri", 0),
    ("Atta, Rice & Grains", "Loose Flours", "Ragi Flour (Ragi Pindi)", "kg", "0.5,1", "ragi flour,ragi pindi,nachni atta", 0),
    ("Atta, Rice & Grains", "Loose Flours", "Makki Atta (Corn Flour)", "kg", "0.5,1", "makki atta,maize flour,mokka jonna", 0),
    ("Atta, Rice & Grains", "Loose Flours", "Dalia (Broken Wheat)", "kg", "0.5,1", "dalia,daliya,godhuma rava", 0),
    ("Atta, Rice & Grains", "Loose Poha", "Thick Poha (Dappa Atukulu)", "kg", "0.25,0.5,1", "poha,thick poha,atukulu,aval", 0),
    ("Atta, Rice & Grains", "Loose Poha", "Thin Poha (Paper Poha / Patla)", "kg", "0.25,0.5,1", "thin poha,paper poha,chivda,atukulu", 0),
    ("Atta, Rice & Grains", "Loose Poha", "Murmura (Puffed Rice / Borugulu)", "kg", "0.25,0.5,1", "murmura,borugulu,puffed rice,mandakki,uggani", 0),
    ("Atta, Rice & Grains", "Loose Poha", "Sabudana (Sago / Saggubiyyam)", "kg", "0.25,0.5,1", "sabudana,saggubiyyam,sago,vrat", 0),
    ("Atta, Rice & Grains", "Loose Poha", "Nylon Sabudana (Small)", "kg", "0.25,0.5,1", "nylon sabudana,small sago", 0),
    ("Atta, Rice & Grains", "Loose Poha", "Roasted Vermicelli (Semiya)", "kg", "0.25,0.5,1", "semiya,vermicelli,seviyan", 0),

    # --- Dal & Pulses (Loose) ---
    ("Dal, Pulses & Dry Fruits", "Loose Dal", "Toor Dal (Arhar / Kandi Pappu)", "kg", "0.25,0.5,1,2", "toor dal,arhar dal,kandi pappu,tuvar,dal", 0),
    ("Dal, Pulses & Dry Fruits", "Loose Dal", "Toor Dal (Unpolished Desi)", "kg", "0.25,0.5,1,2", "desi toor dal,unpolished kandi pappu", 0),
    ("Dal, Pulses & Dry Fruits", "Loose Dal", "Moong Dal Yellow (Pesara Pappu)", "kg", "0.25,0.5,1", "moong dal,pesara pappu,yellow dal,mung", 0),
    ("Dal, Pulses & Dry Fruits", "Loose Dal", "Green Moong Whole (Pesarlu)", "kg", "0.25,0.5,1", "green moong,pesarlu,sabut moong,pesarattu", 0),
    ("Dal, Pulses & Dry Fruits", "Loose Dal", "Moong Dal Chilka (Green Split)", "kg", "0.25,0.5,1", "chilka moong,split green moong", 0),
    ("Dal, Pulses & Dry Fruits", "Loose Dal", "Chana Dal (Senaga Pappu)", "kg", "0.25,0.5,1", "chana dal,senaga pappu,bengal gram", 0),
    ("Dal, Pulses & Dry Fruits", "Loose Dal", "Urad Dal Split (Minapa Pappu)", "kg", "0.25,0.5,1", "urad dal,minapa pappu,white urad", 0),
    ("Dal, Pulses & Dry Fruits", "Loose Dal", "Urad Gota Whole (Minapa Gullu)", "kg", "0.25,0.5,1,2", "urad gota,minapa gullu,idli dal,dosa dal", 0),
    ("Dal, Pulses & Dry Fruits", "Loose Dal", "Black Urad Whole (Sabut Urad)", "kg", "0.25,0.5,1", "black urad,kali dal,dal makhani,minumulu", 0),
    ("Dal, Pulses & Dry Fruits", "Loose Dal", "Black Urad Split (Chilka Urad)", "kg", "0.25,0.5,1", "kali urad dal,chilka urad,black minapa", 0),
    ("Dal, Pulses & Dry Fruits", "Loose Dal", "Masoor Dal Red (Erra Pappu)", "kg", "0.25,0.5,1", "masoor dal,red dal,erra pappu,mysore dal", 0),
    ("Dal, Pulses & Dry Fruits", "Loose Dal", "Whole Masoor Brown (Sabut Masoor)", "kg", "0.25,0.5,1", "sabut masoor,brown masoor,akkha masoor", 0),
    ("Dal, Pulses & Dry Fruits", "Loose Pulses", "Kabuli Chana (White Chole)", "kg", "0.25,0.5,1", "kabuli chana,chole,white chana,senagalu", 0),
    ("Dal, Pulses & Dry Fruits", "Loose Pulses", "Kala Chana (Desi Brown Chana)", "kg", "0.25,0.5,1", "kala chana,desi chana,nalla senagalu", 0),
    ("Dal, Pulses & Dry Fruits", "Loose Pulses", "Roasted Chana Dal (Putnalu / Dalia)", "kg", "0.25,0.5,1", "putnalu,roasted chana,dalia,chutney dal,pottukadalai", 0),
    ("Dal, Pulses & Dry Fruits", "Loose Pulses", "Roasted Chana Whole (Bhuna Chana)", "kg", "0.25,0.5,1", "bhuna chana,roasted gram,snack", 0),
    ("Dal, Pulses & Dry Fruits", "Loose Pulses", "Rajma Chitra (Light)", "kg", "0.25,0.5,1", "rajma,chitra rajma,kidney beans", 0),
    ("Dal, Pulses & Dry Fruits", "Loose Pulses", "Rajma Red (Jammu / Kashmiri)", "kg", "0.25,0.5,1", "red rajma,jammu rajma,kidney beans", 0),
    ("Dal, Pulses & Dry Fruits", "Loose Pulses", "Lobia (Black Eyed Peas / Alasandalu)", "kg", "0.25,0.5,1", "lobia,chawli,alasandalu,bobbarlu", 0),
    ("Dal, Pulses & Dry Fruits", "Loose Pulses", "Dry Green Peas (Hara Vatana / Batani)", "kg", "0.25,0.5,1", "green peas,vatana,batani,dry matar", 0),
    ("Dal, Pulses & Dry Fruits", "Loose Pulses", "Dry White Peas (Safed Vatana / Ragda)", "kg", "0.25,0.5,1", "white peas,safed matar,vatana,batani,chaat", 0),
    ("Dal, Pulses & Dry Fruits", "Loose Pulses", "Horse Gram (Kulthi / Ulavalu)", "kg", "0.25,0.5,1", "ulavalu,kulthi,horse gram,ulavacharu", 0),
    ("Dal, Pulses & Dry Fruits", "Loose Pulses", "Moth Beans (Matki)", "kg", "0.25,0.5,1", "matki,moth beans,misal", 0),
    ("Dal, Pulses & Dry Fruits", "Loose Pulses", "Raw Peanuts (Mungfali / Pallilu)", "kg", "0.25,0.5,1", "peanuts,groundnut,mungfali,pallilu,shengdana", 0),
    ("Dal, Pulses & Dry Fruits", "Loose Pulses", "Soya Chunks (Meal Maker)", "kg", "0.25,0.5,1", "soya chunks,meal maker,soya vadi", 0),

    # --- Dry Fruits & Seeds (Loose) ---
    ("Dal, Pulses & Dry Fruits", "Loose Dry Fruits", "California Almonds (Badam)", "kg", "0.1,0.25,0.5,1", "badam,almonds,dry fruits", 12),
    ("Dal, Pulses & Dry Fruits", "Loose Dry Fruits", "Whole Cashews W320 (Kaju)", "kg", "0.1,0.25,0.5,1", "kaju,cashew,jeedipappu,whole", 12),
    ("Dal, Pulses & Dry Fruits", "Loose Dry Fruits", "Broken Cashews (Kaju Tukda)", "kg", "0.1,0.25,0.5", "kaju tukda,broken cashew,jeedipappu", 12),
    ("Dal, Pulses & Dry Fruits", "Loose Dry Fruits", "Green Raisins (Kishmish)", "kg", "0.1,0.25,0.5", "kishmish,raisins,draksha,endu draksha", 12),
    ("Dal, Pulses & Dry Fruits", "Loose Dry Fruits", "Black Raisins (Kali Kishmish)", "kg", "0.1,0.25,0.5", "black raisins,kali kishmish", 12),
    ("Dal, Pulses & Dry Fruits", "Loose Dry Fruits", "Roasted Salted Pistachios (Pista)", "kg", "0.1,0.25,0.5", "pista,pistachio", 12),
    ("Dal, Pulses & Dry Fruits", "Loose Dry Fruits", "Walnut Kernels (Akhrot Giri)", "kg", "0.1,0.25,0.5", "akhrot,walnut,dry fruits", 12),
    ("Dal, Pulses & Dry Fruits", "Loose Dry Fruits", "Dry Figs (Anjeer)", "kg", "0.1,0.25,0.5", "anjeer,figs,dry fruit", 12),
    ("Dal, Pulses & Dry Fruits", "Loose Dry Fruits", "Dry Dates (Chhuhara / Endu Kharjura)", "kg", "0.25,0.5,1", "chhuhara,dry dates,endu kharjura", 12),
    ("Dal, Pulses & Dry Fruits", "Loose Dry Fruits", "Dry Coconut Copra (Endu Kobbari)", "kg", "0.25,0.5,1", "copra,dry coconut,khopra,endu kobbari,gola", 5),
    ("Dal, Pulses & Dry Fruits", "Loose Dry Fruits", "Desiccated Coconut Powder", "kg", "0.1,0.25,0.5", "coconut powder,kobbari podi,nariyal burada", 5),
    ("Dal, Pulses & Dry Fruits", "Loose Dry Fruits", "Phool Makhana (Fox Nuts)", "kg", "0.1,0.25,0.5", "makhana,fox nuts,lotus seeds", 5),
    ("Dal, Pulses & Dry Fruits", "Loose Dry Fruits", "Chironji (Charoli / Sarapappu)", "kg", "0.05,0.1,0.25", "chironji,charoli,sarapappu,kheer", 12),
    ("Dal, Pulses & Dry Fruits", "Loose Dry Fruits", "Watermelon Seeds (Magaj)", "kg", "0.1,0.25,0.5", "magaj,char magaj,melon seeds,gravy", 5),
    ("Dal, Pulses & Dry Fruits", "Loose Dry Fruits", "Chia Seeds", "kg", "0.1,0.25,0.5", "chia seeds,sabja,weight loss", 5),
    ("Dal, Pulses & Dry Fruits", "Loose Dry Fruits", "Sabja Seeds (Basil Seeds)", "kg", "0.1,0.25,0.5", "sabja,tukmaria,basil seeds,summer", 5),
    ("Dal, Pulses & Dry Fruits", "Loose Dry Fruits", "Flax Seeds (Alsi)", "kg", "0.1,0.25,0.5", "flax seeds,alsi,avisa ginjalu", 5),

    # --- Whole Spices & Masalas (Loose) ---
    ("Spices & Masalas", "Whole Spices", "Cumin Seeds (Jeera / Jeelakarra)", "kg", "0.1,0.25,0.5", "jeera,cumin,jeelakarra", 5),
    ("Spices & Masalas", "Whole Spices", "Mustard Seeds Small (Rai / Avalu)", "kg", "0.1,0.25,0.5", "rai,mustard,avalu,sarso", 5),
    ("Spices & Masalas", "Whole Spices", "Coriander Seeds (Sabut Dhania / Dhaniyalu)", "kg", "0.1,0.25,0.5", "dhania,coriander seeds,dhaniyalu", 5),
    ("Spices & Masalas", "Whole Spices", "Fenugreek Seeds (Methi / Menthulu)", "kg", "0.1,0.25,0.5", "methi,fenugreek,menthulu", 5),
    ("Spices & Masalas", "Whole Spices", "Fennel Seeds (Saunf / Sompu)", "kg", "0.1,0.25,0.5", "saunf,fennel,sompu,mukhwas", 5),
    ("Spices & Masalas", "Whole Spices", "Carom Seeds (Ajwain / Vamu)", "kg", "0.05,0.1,0.25", "ajwain,vamu,carom seeds", 5),
    ("Spices & Masalas", "Whole Spices", "Black Pepper Whole (Kali Mirch / Miriyalu)", "kg", "0.05,0.1,0.25", "kali mirch,black pepper,miriyalu", 5),
    ("Spices & Masalas", "Whole Spices", "Green Cardamom (Choti Elaichi / Yalukulu)", "kg", "0.05,0.1,0.25", "elaichi,cardamom,yalukulu,biryani", 5),
    ("Spices & Masalas", "Whole Spices", "Black Cardamom (Badi Elaichi)", "kg", "0.05,0.1,0.25", "badi elaichi,black cardamom,garam masala", 5),
    ("Spices & Masalas", "Whole Spices", "Cloves (Laung / Lavangalu)", "kg", "0.05,0.1,0.25", "laung,cloves,lavangalu,biryani", 5),
    ("Spices & Masalas", "Whole Spices", "Cinnamon Sticks (Dalchini / Chakke)", "kg", "0.05,0.1,0.25", "dalchini,cinnamon,dalchina chekka", 5),
    ("Spices & Masalas", "Whole Spices", "Bay Leaf (Tej Patta / Biryani Aaku)", "kg", "0.05,0.1,0.25", "tej patta,bay leaf,biryani aaku", 5),
    ("Spices & Masalas", "Whole Spices", "Shah Jeera (Caraway Seeds)", "kg", "0.05,0.1,0.25", "shah jeera,shahi jeera,biryani", 5),
    ("Spices & Masalas", "Whole Spices", "Star Anise (Chakri Phool / Anasa Puvvu)", "kg", "0.05,0.1,0.25", "star anise,chakri phool,anasa puvvu,biryani", 5),
    ("Spices & Masalas", "Whole Spices", "Mace (Javitri)", "kg", "0.05,0.1", "javitri,mace,biryani masala", 5),
    ("Spices & Masalas", "Whole Spices", "Nutmeg Whole (Jaiphal / Jajikaya)", "pc", "1,2,5", "jaiphal,nutmeg,jajikaya", 5),
    ("Spices & Masalas", "Whole Spices", "Poppy Seeds (Khus Khus / Gasagasalu)", "kg", "0.05,0.1,0.25", "khus khus,poppy seeds,gasagasalu", 5),
    ("Spices & Masalas", "Whole Spices", "White Sesame Seeds (Safed Til / Nuvvulu)", "kg", "0.1,0.25,0.5", "til,sesame,nuvvulu,white til", 5),
    ("Spices & Masalas", "Whole Spices", "Black Sesame Seeds (Kala Til / Nalla Nuvvulu)", "kg", "0.1,0.25,0.5", "kala til,black sesame,nalla nuvvulu", 5),
    ("Spices & Masalas", "Whole Spices", "Nigella Seeds (Kalonji)", "kg", "0.05,0.1,0.25", "kalonji,nigella,onion seeds", 5),
    ("Spices & Masalas", "Whole Spices", "Dry Red Chilli Whole (Guntur Mirchi)", "kg", "0.1,0.25,0.5,1", "dry chilli,endu mirchi,guntur mirchi,lal mirch", 5),
    ("Spices & Masalas", "Whole Spices", "Kashmiri / Byadgi Dry Red Chilli", "kg", "0.1,0.25,0.5", "byadgi mirchi,kashmiri chilli,dry chilli", 5),
    ("Spices & Masalas", "Whole Spices", "Tamarind Seedless (Imli / Chintapandu)", "kg", "0.25,0.5,1", "imli,tamarind,chintapandu,pulusu", 5),
    ("Spices & Masalas", "Whole Spices", "Dry Mango Powder (Amchur)", "kg", "0.1,0.25", "amchur,dry mango powder", 5),
    ("Spices & Masalas", "Whole Spices", "Kasuri Methi (Dry Fenugreek Leaves)", "kg", "0.05,0.1,0.25", "kasuri methi,dry methi", 5),
    ("Spices & Masalas", "Whole Spices", "Whole Garam Masala Mix (Biryani Pack)", "kg", "0.05,0.1,0.25", "khada masala,garam masala,biryani spice", 5),
    ("Spices & Masalas", "Loose Powders", "Loose Red Chilli Powder (Karam)", "kg", "0.25,0.5,1", "karam,mirchi powder,lal mirch", 5),
    ("Spices & Masalas", "Loose Powders", "Loose Turmeric Powder (Haldi / Pasupu)", "kg", "0.25,0.5,1", "haldi,pasupu,turmeric", 5),
    ("Spices & Masalas", "Loose Powders", "Loose Coriander Powder (Dhania)", "kg", "0.25,0.5,1", "dhania powder,dhaniyala podi", 5),

    # --- Sugar, Jaggery, Salt, Oil, Tea (Loose) ---
    ("Salt, Sugar & Jaggery", "Loose Sugar", "White Crystal Sugar (Cheeni / Panchadara)", "kg", "0.5,1,2,5", "sugar,cheeni,shakkar,panchadara", 5),
    ("Salt, Sugar & Jaggery", "Loose Sugar", "Bura / Powdered Sugar (Tagar)", "kg", "0.25,0.5,1", "bura,powdered sugar,laddu sugar", 5),
    ("Salt, Sugar & Jaggery", "Loose Sugar", "Mishri / Rock Sugar (Kallu Sakkara)", "kg", "0.25,0.5,1", "mishri,rock sugar,patika bellam,dhaga mishri", 5),
    ("Salt, Sugar & Jaggery", "Loose Jaggery", "Jaggery Block (Desi Gud / Bellam)", "kg", "0.5,1,2", "gud,jaggery,bellam,organic bellam", 0),
    ("Salt, Sugar & Jaggery", "Loose Jaggery", "Palm Jaggery (Karupatti / Taati Bellam)", "kg", "0.25,0.5,1", "taati bellam,karupatti,palm jaggery", 0),
    ("Salt, Sugar & Jaggery", "Loose Salt", "Crystal Rock Salt (Kallu Uppu / Doda Namak)", "kg", "0.5,1,2", "kallu uppu,crystal salt,sea salt,doda namak", 0),
    ("Salt, Sugar & Jaggery", "Loose Salt", "Sendha Namak (Pink Rock Salt)", "kg", "0.25,0.5,1", "sendha namak,pink salt,vrat", 0),
    ("Salt, Sugar & Jaggery", "Loose Salt", "Black Salt (Kala Namak)", "kg", "0.25,0.5,1", "kala namak,black salt", 0),
    ("Edible Oils & Ghee", "Loose Oil", "Loose Groundnut Oil (Cold Pressed / Ghani)", "L", "0.5,1,2,5", "loose oil,groundnut oil,palli nune,ghani", 5),
    ("Edible Oils & Ghee", "Loose Oil", "Loose Sunflower Oil", "L", "0.5,1,2", "loose oil,sunflower oil,nune", 5),
    ("Edible Oils & Ghee", "Loose Oil", "Loose Mustard Oil (Kachi Ghani)", "L", "0.5,1,2", "loose mustard oil,sarso tel", 5),
    ("Edible Oils & Ghee", "Loose Oil", "Loose Sesame / Gingelly Oil (Nuvvula Nune)", "L", "0.25,0.5,1", "til oil,nuvvula nune,sesame oil", 5),
    ("Edible Oils & Ghee", "Loose Oil", "Loose Coconut Oil", "L", "0.25,0.5,1", "coconut oil,kobbari nune,nariyal tel", 5),
    ("Tea, Coffee & Health Drinks", "Loose Tea", "Assam CTC Dust Tea (Loose)", "kg", "0.1,0.25,0.5,1", "loose tea,chai patti,assam tea,dust tea", 5),
    ("Tea, Coffee & Health Drinks", "Loose Tea", "Assam Leaf Tea (Loose)", "kg", "0.1,0.25,0.5", "leaf tea,chai patti,loose chai", 5),

    # --- Daily Fresh & Kirana Counter Loose Items ---
    ("Fresh & Daily Essentials", "Daily Veg", "Onions (Pyaaz / Ullipayalu)", "kg", "0.5,1,2,5", "onion,pyaaz,kanda,ullipayalu", 0),
    ("Fresh & Daily Essentials", "Daily Veg", "Potatoes (Aloo / Bangaladumpa)", "kg", "0.5,1,2,5", "potato,aloo,batata,bangaladumpa", 0),
    ("Fresh & Daily Essentials", "Daily Veg", "Tomatoes (Tamatar)", "kg", "0.5,1,2", "tomato,tamatar,tamata", 0),
    ("Fresh & Daily Essentials", "Daily Veg", "Garlic (Lahsun / Vellulli)", "kg", "0.1,0.25,0.5", "garlic,lahsun,vellulli", 0),
    ("Fresh & Daily Essentials", "Daily Veg", "Ginger (Adrak / Allam)", "kg", "0.1,0.25,0.5", "ginger,adrak,allam", 0),
    ("Fresh & Daily Essentials", "Daily Veg", "Green Chillies (Hari Mirch / Pachi Mirchi)", "kg", "0.1,0.25,0.5", "green chilli,hari mirch,pachi mirchi", 0),
    ("Fresh & Daily Essentials", "Daily Veg", "Fresh Coconut (Nariyal / Kobbari Kaya)", "pc", "1,2,3,5", "coconut,nariyal,kobbari kaya,puja coconut", 0),
    ("Fresh & Daily Essentials", "Daily Veg", "Lemons (Nimbu / Nimmakaya)", "pc", "2,4,6,12", "lemon,nimbu,nimmakaya", 0),
    ("Fresh & Daily Essentials", "Daily Veg", "Bananas (Kela / Arati Pandu)", "dozen", "0.5,1,2", "banana,kela,arati pandu,dozen", 0),
    ("Dairy, Bread & Eggs", "Loose Eggs", "Farm Eggs (Loose)", "pc", "2,4,6,12", "egg,anda,guddu,loose egg", 0),
    ("Dairy, Bread & Eggs", "Loose Dairy", "Fresh Loose Paneer", "kg", "0.2,0.25,0.5,1", "loose paneer,paneer,cottage cheese", 0),
    ("Dairy, Bread & Eggs", "Loose Dairy", "Fresh Loose Curd (Dahi / Perugu)", "kg", "0.25,0.5,1", "loose curd,dahi,perugu", 0),
    ("Dairy, Bread & Eggs", "Loose Dairy", "Fresh Buffalo / Cow Milk (Loose)", "L", "0.5,1,2", "loose milk,doodh,paalu", 0),
    ("Snacks, Chips & Namkeen", "Loose Namkeen", "Loose Mixture / Farsan", "kg", "0.25,0.5,1", "loose mixture,farsan,namkeen,karasev", 5),
    ("Snacks, Chips & Namkeen", "Loose Namkeen", "Loose Sev / Gathiya", "kg", "0.25,0.5,1", "loose sev,gathiya,namkeen", 5),
    ("Snacks, Chips & Namkeen", "Loose Namkeen", "Loose Fryums / Papad / Vadiyalu", "kg", "0.25,0.5,1", "fryums,vadiyalu,papad,challa mirchi", 5),
    ("Snacks, Chips & Namkeen", "Loose Bakery", "Loose Khar / Toast / Bakery Biscuits", "kg", "0.25,0.5,1", "khari,toast,bakery biscuit,osmania", 5),
    ("Pooja & Festival Essentials", "Loose Pooja", "Loose Betel Nut (Supari / Vakka)", "kg", "0.1,0.25,0.5", "supari,betel nut,vakka,pooja", 5),
    ("Pooja & Festival Essentials", "Loose Pooja", "Loose Rock Camphor (Bhimseni Kapoor)", "kg", "0.05,0.1,0.25", "bhimseni kapoor,camphor,karpooram", 5),
    ("Household, Electrical & Utility", "Loose Utility", "Loose Carry Bags / Packaging Covers", "kg", "0.25,0.5,1", "carry bag,cover,packaging", 18),
]


def normalize_token_str(s: str) -> str:
    return re.sub(r"[^a-z0-9]+", " ", (s or "").lower()).strip()


def normalize_pack(p: str) -> str:
    p = (p or "").lower().strip()
    p = re.sub(r"\(.*?\)", "", p).strip()
    p = p.replace("gms", "g").replace("gm", "g").replace("ltr", "l").replace("litre", "l").replace("liter", "l")
    return re.sub(r"\s+", "", p)


STOP_WORDS = {"the", "and", "with", "of", "for", "pack", "in"}

FLAVOR_VARIANT_WORDS = {
    "chocolate", "choco", "vanilla", "strawberry", "mango", "orange", "lemon", "lime",
    "mint", "pudina", "masala", "salted", "unsalted", "spicy", "hot", "sweet", "sour",
    "cheese", "butter", "cream", "creamy", "garlic", "onion", "tomato", "chilli", "chili",
    "pepper", "ginger", "elaichi", "cardamom", "kesar", "saffron", "badam", "almond",
    "cashew", "kaju", "pista", "pistachio", "honey", "caramel", "coffee", "tea", "rose",
    "coconut", "pineapple", "apple", "grape", "berry", "blueberry", "raspberry", "banana",
    "peach", "cola", "jeera", "cumin", "curry", "tangy", "classic", "original", "gold",
    "lite", "light", "diet", "zero", "sugarfree", "dark", "milk", "white", "black",
    "red", "green", "yellow", "pink", "brown", "blue", "herbal", "neem", "aloe", "tulsi",
    "turmeric", "haldi", "sandal", "jasmine", "lavender", "charcoal", "fresh", "cool",
    "active", "advance", "advanced", "pro", "plus", "extra", "super", "premium", "royal",
    "special", "veg", "nonveg", "chicken", "mutton", "egg", "fish", "prawn", "beef",
    "schezwan", "tandoori", "biryani", "pav", "bhaji", "sambar", "rasam", "chana", "rajma",
    "multigrain", "brown", "whole", "roasted", "fried", "baked", "crunchy", "crispy",
    "puff", "puffed", "instant", "ready", "raw", "organic", "natural", "pure",
    "kashmiri", "punjabi", "south", "indian", "desi", "spicy", "mild", "strong",
}


def load_barcode_index(conn: sqlite3.Connection) -> dict:
    """Build a lookup index of verified barcodes from existing Tier-2 DB."""
    cur = conn.cursor()
    rows = cur.execute(
        """
        SELECT id, barcode, barcode_verified, brand, product_name, pack_size
        FROM global_catalog
        WHERE barcode IS NOT NULL AND TRIM(barcode) != '' AND length(TRIM(barcode)) IN (8, 12, 13)
        ORDER BY barcode_verified DESC, id ASC
        """
    ).fetchall()
    by_brand = {}
    for row_id, bc, bc_ver, brand, pname, psize in rows:
        bkey = normalize_token_str(brand)
        if not bkey:
            continue
        by_brand.setdefault(bkey, []).append(
            (row_id, bc.strip(), bc_ver, normalize_token_str(pname), normalize_pack(psize))
        )
    return by_brand


def find_matching_barcode(
    by_brand: dict,
    brand: str,
    product_name: str,
    pack_size: str,
    excluded_barcodes: set | None = None,
):
    bkey = normalize_token_str(brand)
    candidates = by_brand.get(bkey)
    if not candidates:
        return None, 0, None

    target_tokens = set(normalize_token_str(product_name).split()) - STOP_WORDS
    target_pack = normalize_pack(pack_size)
    if not target_tokens or not target_pack:
        return None, 0, None

    target_variants = target_tokens & FLAVOR_VARIANT_WORDS
    best = None
    best_score = -1.0

    for row_id, bc, bc_ver, cname, cpack in candidates:
        if excluded_barcodes and bc in excluded_barcodes:
            continue
        # Require exact normalized pack size
        if not cpack or cpack != target_pack:
            continue

        ctokens = set(cname.split()) - STOP_WORDS
        if not ctokens:
            continue

        # Require zero conflicting flavor/variant words
        cvariants = ctokens & FLAVOR_VARIANT_WORDS
        if (target_variants ^ cvariants):
            continue

        union = target_tokens | ctokens
        if not union:
            continue
        jaccard = len(target_tokens & ctokens) / len(union)
        if jaccard < 0.85:
            continue

        score = jaccard * 100.0 + (5.0 if bc_ver else 0.0)
        if score > best_score:
            best_score = score
            best = (bc, bc_ver, row_id)

    return best if best else (None, 0, None)


def generate_curated_rows(by_brand: dict, existing_barcodes: set | None = None):
    rows = []
    seen_keys = set()
    linked_barcodes = set()
    superseded_tier2_ids = set()
    barcode_matches = 0

    for family in PACKED_FAMILIES + EXTRA_PACKED:
        cat, subcat, brand, base_name, aliases, variants, gst_override = family
        margin_pct, def_gst, hsn = CATEGORY_DEFAULTS[cat]
        gst = gst_override if gst_override is not None else def_gst

        for pack_size, mrp_rs in variants:
            key = (base_name.lower().strip(), brand.lower().strip(), pack_size.lower().strip())
            if key in seen_keys:
                continue
            seen_keys.add(key)

            mrp_paise = int(round(mrp_rs * 100))
            cost_paise = int(round(mrp_paise * (1.0 - margin_pct / 100.0)))

            bc, bc_ver, tier2_id = find_matching_barcode(
                by_brand, brand, base_name, pack_size, excluded_barcodes=linked_barcodes
            )
            if bc and bc not in linked_barcodes:
                if existing_barcodes and bc in existing_barcodes and tier2_id is None:
                    bc, bc_ver = None, 0
                else:
                    linked_barcodes.add(bc)
                    if tier2_id is not None:
                        superseded_tier2_ids.add(tier2_id)
                    barcode_matches += 1
            else:
                bc, bc_ver = None, 0

            # Enrich aliases with brand + pack size tokens
            full_aliases = f"{aliases},{brand.lower()},{pack_size.lower()}"

            rows.append((
                bc,
                bc_ver,
                base_name,
                brand,
                cat,
                subcat,
                "PACKED",
                pack_size,
                "pc",
                "1,2,3,5",
                mrp_paise,
                mrp_paise,
                cost_paise,
                1,  # is_cost_estimated = 1
                gst,
                hsn,
                full_aliases,
                "KIRANA_CORE_PACKED",
            ))

    for cat, subcat, pname, unit, presets, aliases, gst in LOOSE_STAPLES:
        _, _, hsn = CATEGORY_DEFAULTS[cat]
        key = (pname.lower().strip(), "loose", unit.lower().strip())
        if key in seen_keys:
            continue
        seen_keys.add(key)

        pack_label = f"per {unit}"
        rows.append((
            None,
            0,
            pname,
            "",  # clean brand (no "Loose / Local" repetition)
            cat,
            subcat,
            "LOOSE",
            pack_label,
            unit,
            presets,
            None,  # mrp_paise = NULL (owner sets rate)
            None,  # selling_price_paise = NULL
            None,  # estimated_purchase_cost_paise = NULL
            0,
            gst,
            hsn,
            f"{aliases},loose,khulla",
            "KIRANA_CORE_LOOSE",
        ))

    return rows, barcode_matches, superseded_tier2_ids


def main():
    if not ASSET_GZ.exists():
        raise FileNotFoundError(f"Source asset not found: {ASSET_GZ}")

    # Decompress existing asset to read Tier-2 barcode DB
    with gzip.open(ASSET_GZ, "rb") as f_in, open(BACKUP_SRC_DB, "wb") as f_out:
        shutil.copyfileobj(f_in, f_out)

    shutil.copy2(BACKUP_SRC_DB, WORK_DB)
    conn = sqlite3.connect(WORK_DB)
    cur = conn.cursor()

    # Standardize empty barcodes to NULL before indexing
    cur.execute("UPDATE global_catalog SET barcode = NULL WHERE barcode IS NOT NULL AND TRIM(barcode) = ''")

    existing_barcodes = {
        r[0].strip()
        for r in cur.execute("SELECT barcode FROM global_catalog WHERE barcode IS NOT NULL")
        if r[0] and r[0].strip()
    }

    # Build barcode index from existing Tier-2 rows
    by_brand = load_barcode_index(conn)
    curated_rows, barcode_matches, superseded_tier2_ids = generate_curated_rows(
        by_brand, existing_barcodes=existing_barcodes
    )

    # Clear barcodes on superseded Tier-2 rows so no duplicate barcode remains
    if superseded_tier2_ids:
        cur.executemany(
            "UPDATE global_catalog SET barcode = NULL, barcode_verified = 0 WHERE id = ?",
            [(tid,) for tid in superseded_tier2_ids],
        )

    # Remove old loose & any previous KIRANA_CORE_* rows (keep all Tier-2 barcode rows intact!)
    cur.execute(
        """
        DELETE FROM global_catalog
        WHERE source IN ('KIRANA_LOOSE_STAPLE', 'KIRANA_CORE_PACKED', 'KIRANA_CORE_LOOSE')
        """
    )

    cur.executemany(
        """
        INSERT INTO global_catalog (
            barcode, barcode_verified, product_name, brand, category, sub_category,
            item_type, pack_size, billing_unit, quick_qty_presets,
            mrp_paise, selling_price_paise, estimated_purchase_cost_paise,
            is_cost_estimated, gst_slab_pct, hsn_code, search_aliases_en_hi, source
        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
        """,
        curated_rows,
    )

    # Ensure helpful non-duplicate indexes exist for fast Tier-1 search & barcode lookup
    cur.execute("DROP INDEX IF EXISTS idx_gc_barcode")
    cur.execute("DROP INDEX IF EXISTS idx_gc_item_type")
    cur.execute("DROP INDEX IF EXISTS idx_global_catalog_barcode")
    cur.execute("CREATE INDEX IF NOT EXISTS idx_gc_source ON global_catalog (source)")
    cur.execute("CREATE INDEX IF NOT EXISTS idx_global_catalog_item_type ON global_catalog (item_type)")
    cur.execute(
        "CREATE UNIQUE INDEX IF NOT EXISTS idx_global_catalog_barcode_unique "
        "ON global_catalog (barcode) WHERE barcode IS NOT NULL"
    )

    conn.commit()
    cur.execute("VACUUM")
    cur.execute("ANALYZE")
    conn.close()

    # Validate the rebuilt DB
    vconn = sqlite3.connect(WORK_DB)
    vcur = vconn.cursor()
    total = vcur.execute("SELECT COUNT(*) FROM global_catalog").fetchone()[0]
    packed_core = vcur.execute("SELECT COUNT(*) FROM global_catalog WHERE source = 'KIRANA_CORE_PACKED'").fetchone()[0]
    loose_core = vcur.execute("SELECT COUNT(*) FROM global_catalog WHERE source = 'KIRANA_CORE_LOOSE'").fetchone()[0]
    tier2 = total - packed_core - loose_core
    bad_pack = vcur.execute("SELECT COUNT(*) FROM global_catalog WHERE source = 'KIRANA_CORE_PACKED' AND (pack_size IS NULL OR pack_size = '' OR mrp_paise IS NULL OR mrp_paise <= 0)").fetchone()[0]
    bad_loose = vcur.execute("SELECT COUNT(*) FROM global_catalog WHERE source = 'KIRANA_CORE_LOOSE' AND (mrp_paise IS NOT NULL OR selling_price_paise IS NOT NULL)").fetchone()[0]
    dup_barcodes = vcur.execute(
        "SELECT COUNT(*) FROM (SELECT barcode FROM global_catalog WHERE barcode IS NOT NULL GROUP BY barcode HAVING COUNT(*) > 1)"
    ).fetchone()[0]
    cats = vcur.execute("SELECT category, COUNT(*) FROM global_catalog WHERE source LIKE 'KIRANA_CORE_%' GROUP BY category ORDER BY COUNT(*) DESC").fetchall()
    vconn.close()

    assert bad_pack == 0, f"Found {bad_pack} invalid packed core rows!"
    assert bad_loose == 0, f"Found {bad_loose} loose core rows with non-null prices!"
    assert dup_barcodes == 0, f"Found {dup_barcodes} duplicate barcodes!"

    # Write deterministic gzipped asset
    tmp_gz = str(ASSET_GZ) + ".tmp"
    with open(WORK_DB, "rb") as f_in, open(tmp_gz, "wb") as fout:
        with gzip.GzipFile(filename="", mode="wb", fileobj=fout, mtime=0, compresslevel=9) as f_out:
            shutil.copyfileobj(f_in, f_out)
    os.replace(tmp_gz, ASSET_GZ)

    print(f"Built Kirana Catalog V2 -> {ASSET_GZ} ({ASSET_GZ.stat().st_size / 1024 / 1024:.2f} MB)")
    print(f"  Total rows:         {total}")
    print(f"  KIRANA_CORE_PACKED: {packed_core} (auto-linked barcodes: {barcode_matches})")
    print(f"  KIRANA_CORE_LOOSE:  {loose_core} (all NULL prices)")
    print(f"  Tier-2 Barcode DB:  {tier2}")
    print("  Curated Core by Category:")
    for c, n in cats:
        print(f"    - {c}: {n}")


if __name__ == "__main__":
    main()
