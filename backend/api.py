"""
api.py — Unified PhonePe Finance API  v5.0
===========================================

SETUP (one-time):
  1. Extract your PhonePe PDF:
       python bank_statement_extractor.py PhonePe_Statement.pdf all_transactions.csv
  2. Drop all_transactions.csv next to api.py
     (debit_transactions.csv is auto-generated on startup)

ALL STORAGE IS CSV — no database, no SQLite.
  • Finance data    → all_transactions.csv   (you provide)
  • Debit only      → debit_transactions.csv (auto-generated)
  • Sleep records   → sleep_records.csv      (auto-created)
  • Finance backups → finance_backups.csv    (auto-created)

─────────────────────────────────────────
START THE SERVER:
    pip install fastapi uvicorn pandas httpx scikit-learn python-dateutil rapidfuzz
    uvicorn api:app --reload --port 8000
    open index.html in browser to test all endpoints

─────────────────────────────────────────
USE FROM TERMINAL (no server needed):
    python api.py load
    python api.py categories
    python api.py categories --range 3m
    python api.py trends
    python api.py trends --range 6m
    python api.py predict
    python api.py classify "Zomato" 250
    python api.py sleep-history user123
─────────────────────────────────────────
"""

# ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━
# IMPORTS
# ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━

import os
import re
import sys
import unicodedata
from contextlib import asynccontextmanager
from datetime import datetime
from pathlib import Path
from typing import List, Optional, Tuple

import httpx
from dotenv import load_dotenv

# Load environment variables from .env file if it exists
load_dotenv()
import numpy as np
import pandas as pd
from dateutil.relativedelta import relativedelta
from fastapi import FastAPI, File, HTTPException, Query, UploadFile
from fastapi.middleware.cors import CORSMiddleware
from pydantic import BaseModel
from sklearn.linear_model import LinearRegression

try:
    from rapidfuzz import fuzz, process as fuzz_process
    FUZZY_AVAILABLE = True
except ImportError:
    FUZZY_AVAILABLE = False

# ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━
#  ▼▼▼  EDIT THESE TWO PATHS TO POINT AT YOUR CSV FILES  ▼▼▼
# ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━

DEBIT_CSV_PATH    = "anu_categorized.csv"   # auto-generated from all_transactions.csv on startup
COMPLETE_CSV_PATH = "anu_transactions.csv"     # output of bank_statement_extractor.py

# ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━
# CONFIG
# ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━

GROQ_API_KEY = os.getenv("GROQ_API_KEY")  # Read from .env or environment
GROQ_API_URL = "https://api.groq.com/openai/v1/chat/completions"
GROQ_MODEL   = "llama-3.3-70b-versatile"

EXCLUDE_FROM_SPENDING = {"Personal Transfer"}

# CSV files used as persistent storage (auto-created if missing)
SLEEP_CSV_PATH  = "sleep_records.csv"
BACKUP_CSV_PATH = "finance_backups.csv"

SLEEP_CSV_COLS  = ["userId","date","startTime","endTime","duration",
                   "qualityScore","deepSleepMinutes","lightSleepMinutes",
                   "remSleepMinutes","lastUpdated"]
BACKUP_CSV_COLS = ["userId","encryptedBlob","lastUpdated"]


# ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━
# CSV STORAGE HELPERS  (replaces SQLite — all data lives in .csv files)
# ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━

def _ensure_csv(path: str, columns: list):
    if not Path(path).exists():
        pd.DataFrame(columns=columns).to_csv(path, index=False)


def _read_csv_store(path: str, columns: list) -> pd.DataFrame:
    _ensure_csv(path, columns)
    try:
        return pd.read_csv(path, dtype=str).fillna("")
    except Exception:
        return pd.DataFrame(columns=columns)


def _write_csv_store(path: str, df: pd.DataFrame):
    df.to_csv(path, index=False)


# Finance backup (one row per user, overwritten on update)
def backup_save(user_id: str, blob: str):
    df  = _read_csv_store(BACKUP_CSV_PATH, BACKUP_CSV_COLS)
    now = datetime.utcnow().isoformat()
    mask = df["userId"] == user_id
    if mask.any():
        df.loc[mask, "encryptedBlob"] = blob
        df.loc[mask, "lastUpdated"]   = now
    else:
        df = pd.concat([df, pd.DataFrame([{"userId": user_id,
                                            "encryptedBlob": blob,
                                            "lastUpdated": now}])],
                       ignore_index=True)
    _write_csv_store(BACKUP_CSV_PATH, df)


def backup_load(user_id: str) -> dict:
    df   = _read_csv_store(BACKUP_CSV_PATH, BACKUP_CSV_COLS)
    rows = df[df["userId"] == user_id]
    if rows.empty:
        return {"userId": user_id, "encryptedBlob": None, "lastUpdated": None}
    r = rows.iloc[-1]
    return {"userId": user_id, "encryptedBlob": r["encryptedBlob"],
            "lastUpdated": r["lastUpdated"]}


# Sleep records (one row per userId+date)
def sleep_upsert(user_id: str, records: list):
    df  = _read_csv_store(SLEEP_CSV_PATH, SLEEP_CSV_COLS)
    now = datetime.utcnow().isoformat()
    for r in records:
        mask = (df["userId"] == user_id) & (df["date"] == r["date"])
        row  = {**r, "userId": user_id, "lastUpdated": now}
        if mask.any():
            for k, v in row.items():
                df.loc[mask, k] = str(v)
        else:
            df = pd.concat([df, pd.DataFrame([row])], ignore_index=True)
    _write_csv_store(SLEEP_CSV_PATH, df)


def sleep_history(user_id: str) -> list:
    df   = _read_csv_store(SLEEP_CSV_PATH, SLEEP_CSV_COLS)
    rows = df[df["userId"] == user_id].sort_values("date", ascending=False)
    cols = ["date","startTime","endTime","duration","qualityScore",
            "deepSleepMinutes","lightSleepMinutes","remSleepMinutes"]
    return rows[cols].to_dict(orient="records")


# ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━
# ██████████████████████  CATEGORIZER ENGINE (12-layer)  ██████████████████████
# ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━

CATEGORIES = {
    "Food & Dining":"🍕","Groceries":"🛒","Shopping":"🛍️","Transport":"🚌",
    "Health & Medical":"💊","Fitness":"💪","Education":"🎓","Bills & Utilities":"💡",
    "Entertainment":"🎉","Personal Care":"💈","Home & Hardware":"🏠","Dairy & Milk":"🥛",
    "Sweets & Bakery":"🍰","Personal Transfer":"💸","Investment":"📈","Fuel":"⛽",
    "Clothing":"👕","Electronics":"📱","Travel":"✈️","Charity / Religion":"🙏",
    "Rent & Housing":"🏡","Online Services":"🌐","Other":"❓",
}

EXACT_MAP = {
    "ramesh masala dosa":"Food & Dining","av madhuram sandwich bk":"Food & Dining",
    "chai leela":"Food & Dining","parag bakery & fast food":"Food & Dining",
    "parag bakery and fast food":"Food & Dining","pepper 11cafe restaurant":"Food & Dining",
    "the horrors cafe":"Food & Dining","the kunafa sushi":"Food & Dining",
    "indori pizza circle":"Food & Dining","ranjeet cafe":"Food & Dining",
    "mahesh chinese point":"Food & Dining","paplz n restaurant and cafe":"Food & Dining",
    "ambika resturant":"Food & Dining","s a r fast food":"Food & Dining",
    "jangeet canteen":"Food & Dining","v panwar restaurant":"Food & Dining",
    "vikas sweets restaurant":"Food & Dining","the meeras restaurant & cafe":"Food & Dining",
    "the meeras restaurant and cafe":"Food & Dining","the bro s point":"Food & Dining",
    "venue food plaza pvt ltd":"Food & Dining","avenue food plaza pvt ltd":"Food & Dining",
    "banti chat center":"Food & Dining","guru kripa momos":"Food & Dining",
    "k.d momos":"Food & Dining","kd momos":"Food & Dining",
    "indore jamun shot":"Food & Dining","scoops and smiles":"Food & Dining",
    "shri sai nashta point":"Food & Dining","utsah taaza taiyar express 03":"Food & Dining",
    "mr sandwich":"Food & Dining","vijay chaat house":"Food & Dining",
    "vijay chat house":"Food & Dining","gigus sandwich":"Food & Dining",
    "balaji momos & rolls":"Food & Dining","balaji momos and rolls":"Food & Dining",
    "m k momos":"Food & Dining","mk momos":"Food & Dining",
    "ramkeval snacks":"Food & Dining","mahankal pan palace":"Food & Dining",
    "bherunath snacks":"Food & Dining","nikhil fish centre":"Food & Dining",
    "nikhil fish center":"Food & Dining","anantram furit store":"Groceries",
    "sawariya bakery 2":"Sweets & Bakery","sawariya sweets namkeen":"Sweets & Bakery",
    "shri sawariya sweets namkeen":"Sweets & Bakery","shree nath sweets and bakery":"Sweets & Bakery",
    "shree sawariya kachori":"Sweets & Bakery","jhhannat kachori":"Sweets & Bakery",
    "bherunath namkin":"Sweets & Bakery","the like s bakery":"Sweets & Bakery",
    "sukrit bakers":"Sweets & Bakery","vikash namkean and sweet":"Sweets & Bakery",
    "lathi foods and beverages":"Sweets & Bakery","devnarayan milk and sweets":"Sweets & Bakery",
    "devnarayan milk sweets":"Sweets & Bakery","vikas sweets":"Sweets & Bakery",
    "riddhi siddhi kirana":"Groceries","kriti kirana":"Groceries",
    "aryan kirana store":"Groceries","dhanraj kirana":"Groceries",
    "jyoti kirana":"Groceries","manish kirana":"Groceries",
    "gatiman kirana":"Groceries","new joshi kirana store":"Groceries",
    "savariya kirana":"Groceries","shree shidhi vinayak kirana":"Groceries",
    "shivani kirana evam everfresh":"Groceries","shri ambe everfresh and kirana":"Groceries",
    "gurukripa kerana sto":"Groceries","maa sharda stores":"Groceries",
    "vishwakarma kirana store":"Groceries","chouhan kiran store 2":"Groceries",
    "ravishree dipartmental store":"Groceries","best one":"Groceries",
    "lucky everfresh":"Groceries","patidar everfesh":"Groceries",
    "buddy everfresh":"Groceries","arjun vegetable":"Groceries",
    "shyam vegetables":"Groceries","bajrang fruits bhandar":"Groceries",
    "parveen fruit shop":"Groceries","mahek fruts center":"Groceries",
    "avenue supermarts ltd":"Groceries","avenue supermarts limited":"Groceries",
    "gopikishan chhogalal":"Groceries","kishandas":"Groceries",
    "shriji kiran and dudh dahi":"Groceries","new prihar traders":"Groceries",
    "bijasan traders":"Groceries","uday traders":"Groceries",
    "kamal genral store":"Groceries","kamal general store":"Groceries",
    "mukati provision":"Groceries","shree ram fruit":"Groceries",
    "raj traders":"Groceries","mahakal enterprises":"Groceries",
    "dira enterprises":"Groceries","yati traders":"Groceries","super traders":"Groceries",
    "mahankal dudh dairy":"Dairy & Milk","shree ganesh dudh diary":"Dairy & Milk",
    "shri mahakal dhudh dairy":"Dairy & Milk","vaibhav dairy":"Dairy & Milk",
    "shri annapurna dairy centre":"Dairy & Milk","patidar dudh dairy center":"Dairy & Milk",
    "dwarkadhish dudhdahi":"Dairy & Milk","shri ambe dairy":"Dairy & Milk",
    "apollo pharmacy":"Health & Medical","roshni medical store":"Health & Medical",
    "bharat medical":"Health & Medical","jain medical":"Health & Medical",
    "manish medicos":"Health & Medical","new arpit chemist":"Health & Medical",
    "neha chemist":"Health & Medical","ocean remedies":"Health & Medical",
    "om sai medical stores":"Health & Medical","payal medical store":"Health & Medical",
    "priyanshi medical store":"Health & Medical","swastik medical stor":"Health & Medical",
    "samarpan polyclinic":"Health & Medical","vedica medical stores":"Health & Medical",
    "gurjar medical store":"Health & Medical","the health care pharmacy":"Health & Medical",
    "sagar opticals eye care clinic":"Health & Medical","sagar opticals":"Health & Medical",
    "muscle fusion gym":"Fitness",
    "devik photocopy and cyber":"Education","devik photocopy & cyber":"Education",
    "devik photocopy and stationery":"Education","vitm indore":"Education",
    "sir xerox":"Education","shubham shree stationery":"Education",
    "jaiswal stationery mart":"Education","maheshwari stationery":"Education",
    "sheretha stationery":"Education","shyam stationary":"Education",
    "saraswati books and stationers":"Education","books plaza":"Education",
    "b3 books":"Education","b3 books store":"Education",
    "saraswati gifts":"Education","agrawal uniform":"Education",
    "shivam computer and graphics":"Education",
    "be10x":"Online Services","netguru online services":"Online Services",
    "shree online services":"Online Services","balaji online services":"Online Services",
    "unstop":"Online Services",
    "flipkart":"Shopping","blinkit":"Groceries","zudio":"Clothing",
    "the box and label co":"Shopping","agrawal gift & toys":"Shopping",
    "agrawal gift and toys":"Shopping","shrangarika gift and watch":"Shopping",
    "tony watch care center":"Shopping","vision expert":"Shopping",
    "shri ganesh optix":"Shopping","rupalesport&giftcenter":"Shopping",
    "sunil bag house":"Shopping","doll doll cosmetic mini mart":"Personal Care",
    "gaurav collection":"Clothing","ahmad rings":"Shopping",
    "ganesh cap mart":"Clothing","ratan shree fashion store":"Clothing",
    "maahi collection":"Clothing","new rathore tailors":"Clothing",
    "ege shop":"Shopping","awesome beauty collection":"Shopping",
    "reetu garba dress":"Clothing","jb fancy cover":"Shopping",
    "vicky daswani shop":"Shopping","aakruti enterprises":"Shopping",
    "ansh collection":"Clothing","bagheli mohalla":"Shopping",
    "redbus":"Travel","rapido":"Transport","chanana logistics":"Transport",
    "balaji tayar service":"Transport","d d zone":"Transport",
    "indian railways":"Travel","xpressbees":"Transport",
    "gayatri petroleum":"Fuel","ramji fuel station":"Fuel",
    "rau fuel station":"Fuel","mehar fuels":"Fuel",
    "sampat fuels":"Fuel","sampat fuel station":"Fuel",
    "airtel":"Bills & Utilities","airtel payments bank limited":"Bills & Utilities",
    "usharaj urja":"Bills & Utilities","commissioner imc vividh":"Bills & Utilities",
    "eternal limited":"Bills & Utilities",
    "zomato online order":"Food & Dining","swiggy limited":"Food & Dining",
    "swiggy ltd":"Food & Dining","swiggy":"Food & Dining","zomato":"Food & Dining",
    "hike":"Entertainment","the potters house":"Entertainment",
    "m s blue globe ventures llp":"Entertainment",
    "raj saloon":"Personal Care","smart look":"Personal Care",
    "virendra hair vcare studio":"Personal Care","evergreen beauty salon":"Personal Care",
    "balajee hardware":"Home & Hardware","purohit hardware":"Home & Hardware",
    "savitri hardware":"Home & Hardware","ganesh electricals 2":"Home & Hardware",
    "pratham kisan sewa kendra":"Home & Hardware",
    "shree mahamaya pooja samagri":"Charity / Religion",
    "jar gold":"Investment","jar":"Investment",
    "amitesh bhaiya atrangi":"Personal Transfer","9244911987ptyes":"Personal Transfer",
    "owner uncle p":"Personal Transfer","dharmendra bhaye jiii 1":"Personal Transfer",
    "manoharlal parveen khandelwal":"Personal Transfer",
    "manoharlal praveen kumar":"Personal Transfer",
    "j j sharma and company":"Personal Transfer",
}

PERSONAL_NAMES = {
    "santosh kumar","amitesh verma","sameer sharma","mr hira lal gurjar",
    "divyanshi rathore","uday gavli","jagdish vaswani","umakant sharma",
    "dipti patel","gajraj pal","himanshu","arun chouhan","amitesh chouhan",
    "samarth","rancho","raju","mahi sharma","shrinivas giri","teena",
    "sanjay singh","dhruv","sitaram panwar","kishan prajapat",
    "triloki nath rajpoot","arsad karamat kha","badriprasad pathak",
    "anushka sisodiya junior","sakshiiiiiii","udit patel","deepika sirpurkar",
    "mohammed mansoor f","dolly yadav","nishad m k","atul joshi",
    "tejkaran katariya so","vansihka mehta","vanshika verma","bhavana pukhwal",
    "anshika bajpai","preety das","usha poorey","mom","dad","mummy","mummy!!",
    "ayushi bhabhi","shubham bhaiya","chameli","pappi metwal",
    "raghuraj","saurabh","mithun","nitesh","vijay","naveen",
    "ritesh monga","rohit jain 9971","neeraj mali","tejas","vikas giri",
    "sanjeev singh","sangita","nitu yadav","priyanka gurjar",
    "hrishabh choudhary","harsh verma","jay joshi","ankit rathor",
    "rajdeep ray","shivansh","shubham chouhan","mahesh","imran",
    "vidhan hupele","vedansh tiwari","utkarsh iist","yashika iist",
    "yashika joshi","meet (real)!!!","divyansh","priyansh cc",
    "shresth singh","ritik sirbaiya","ganesh bidavare","nilesh teekal",
    "ritu sharma","varsha saini","shalendra kumar so munnalal","brajesh sen",
    "dev rai","jaglal","narendra pal","atmaram","deepak","manish",
    "mahesh rathore","satish","lalsingh","sumit gorai","sunil kadambari",
    "surendra kushwah","love ray","hema kumawat","kamal lata sharma",
    "aarti yadav","devendra gupta","pankaj solanki","ravishankar patel",
    "shashank pachori","rupesh kumar kankane","nirmal choudhary",
    "nitesh choudhary","nitya agency","sonu yadav","rajajb alee",
    "raju choudhary","rakesh choudhary","ratanlal gurjar","jitendra jaiswal",
    "jitendra kevat","mangal kumawat","mo shadab qureshi","mohammad ashfaque",
    "neeraj mali so gendalal mali","badami prajapat","veer singh lodhi",
    "suresh fatehchandani","kumawat enterprises","deepakkhare",
    "amit kumar gupta","anand kumar patidar","aditiya kumar prasad",
    "abhinn patel s o om patel","huzefa husain so kezar",
    "kanchan jais wo vikramsingh","kayam singh so ramautar singh",
    "rahul rane so radheshyam rane","mr surinder kumar arora",
    "mr akshat mairal","mr dinesh panchal","mrs anushka sisodiya",
    "mrs madhubai solanki","mrs ruma debnath","mrs urmila lakshman siloiya",
    "mr jaswant singh gehlot","akshat mairal","gourishankar raikhere",
    "asharam hirodiya","ashu chourasiya","amit chorasiya","amit chourasiya",
    "ajay rathore","ajmer","akash jaiswal","aditya nakra","deep singh",
    "team4stitchers","sonu jatav","shubham khanna so raju khanna",
    "deepak singh rajput","girdhari lal","vishal bhaiya phonepe","vishal bhaiya",
    "bheru lal dangi","sunil kumar kharol","satish kumar maheshwari",
    "shiv kumar sonkar","shankar nanuram verma","kuldeep singh sandhu",
    "mr mithun kumavat","tejuram roopchand toplani","dinesh prasad sahu",
    "narendra munnalal pr","brijendra kumar kushwaha","sunil kumar rajput",
    "mr tribhuwan kumar manawat","parabhjeet singh saluja",
    "tanvi patel","tanvi iist","tejas iist","aditya iist","roshni bhabhiji",
    "udit","atul","shika","tani","gini","purvi",
}

PRIORITY_KEYWORD_RULES = [
    ("Health & Medical",["medical store","medical stores","medical hall","medical centre",
                         "health care pharmacy","eye care","eye clinic","eye hospital",
                         "dental clinic","dental care","opticals","optical clinic",
                         "health pharmacy","health store"]),
    ("Dairy & Milk",    ["dudh dairy","dudh dahi","milk dairy","milk center",
                         "dairy centre","dairy center","milk parlour"]),
    ("Fuel",            ["fuel station","petrol pump","filling station",
                         "petrol station","cng station","cng pump"]),
    ("Education",       ["photocopy and cyber","photocopy & cyber",
                         "photocopy and stationery","cyber and stationery",
                         "computer and stationery","books and stationery",
                         "stationery and books","computer graphics"]),
    ("Online Services", ["online services","internet cafe","web services",
                         "digital services","cyber services"]),
    ("Rent & Housing",  ["house rent","flat rent","room rent","pg rent",
                         "hostel rent","monthly rent"]),
]

BRAND_MAP = {
    "zomato":"Food & Dining","swiggy":"Food & Dining","dunzo":"Food & Dining",
    "magicpin":"Food & Dining","blinkit":"Groceries","bigbasket":"Groceries",
    "jiomart":"Groceries","grofers":"Groceries","milkbasket":"Dairy & Milk",
    "redbus":"Travel","rapido":"Transport","irctc":"Travel",
    "indian railways":"Travel","makemytrip":"Travel","goibibo":"Travel",
    "cleartrip":"Travel","yatra":"Travel","abhibus":"Travel",
    "flipkart":"Shopping","amazon":"Shopping","meesho":"Shopping",
    "myntra":"Clothing","ajio":"Clothing","nykaa":"Personal Care",
    "mamaearth":"Personal Care","purplle":"Personal Care",
    "croma":"Electronics","reliance digital":"Electronics","vijay sales":"Electronics",
    "airtel":"Bills & Utilities","jio":"Bills & Utilities","vodafone":"Bills & Utilities",
    "bsnl":"Bills & Utilities","tata sky":"Bills & Utilities","dish tv":"Bills & Utilities",
    "jar ":"Investment","zerodha":"Investment","groww":"Investment","upstox":"Investment",
    "netflix":"Entertainment","hotstar":"Entertainment","spotify":"Entertainment",
    "apollo":"Health & Medical","medplus":"Health & Medical","1mg":"Health & Medical",
    "netmeds":"Health & Medical","pharmeasy":"Health & Medical",
    "dominos":"Food & Dining","domino":"Food & Dining","pizza hut":"Food & Dining",
    "kfc":"Food & Dining","mcdonalds":"Food & Dining","burger king":"Food & Dining",
    "subway":"Food & Dining","starbucks":"Food & Dining",
    "haldirams":"Sweets & Bakery","bikanervala":"Sweets & Bakery",
}

SUFFIX_RULES = [
    (["pharmacy","chemist","medicos","medical","clinic","hospital","polyclinic",
       "dispensary","health care","healthcare","opticals","optical","eye care",
       "nursing home","pathology"],"Health & Medical"),
    (["dairy","dudh dairy","milk centre","milk center","dudhdahi","milk parlour",
       "dairy centre","dairy center"],"Dairy & Milk"),
    (["fuel station","petrol pump","fuels","petroleum","filling station",
       "gas station","cng pump"],"Fuel"),
    (["restaurant","cafe","canteen","dhaba","eatery","fast food","food point",
       "food centre","food center","tiffin","nashta point","nashta","pan sadan",
       "pan palace","food house","food corner"],"Food & Dining"),
    (["sweets","sweet house","mithai","namkeen","bakery","bakers","kachori",
       "halwai","namkin"],"Sweets & Bakery"),
    (["kirana","kiryana","kirana store","departmental store","general store",
       "genral store","provision store","provisions","grocery","supermart",
       "supermarket","everfresh","sabzi","fruits","vegetables"],"Groceries"),
    (["stationery","stationary","books","book store","book shop","library",
       "photocopy","xerox","computer centre","study centre","coaching","tuition"],"Education"),
    (["hardware","electricals","electrical","plumbing","sanitary","tiles",
       "cement","furniture","interior"],"Home & Hardware"),
    (["salon","saloon","parlour","parlor","beauty","spa","barber","hair studio",
       "grooming","nail art"],"Personal Care"),
    (["tailor","tailors","fashion store","garments","clothing","dress","saree",
       "lehenga","boutique","readymade","textile","collection"],"Clothing"),
    (["tyres","tyre","tyar","motors","garage","workshop","auto works",
       "auto repair","service centre"],"Transport"),
    (["gym","fitness","yoga","crossfit","sports club"],"Fitness"),
]

PREFIX_RULES = [
    (["dr ","dr.","doctor "],"Health & Medical"),
]

PATTERN_RULES = [
    (re.compile(r'\b(s\s*/?s*o|w\s*/?s*o|d\s*/?s*o)\b',re.I),"Personal Transfer"),
    (re.compile(r'\biist\b',re.I),"Education"),
    (re.compile(r'\b\d{10}(?:\w+)?\b'),"Personal Transfer"),
    (re.compile(r'\b(medical|medicos|chemist|pharma(?:cy)?|clinic|hospital)\b',re.I),"Health & Medical"),
    (re.compile(r'\b(fuel|petrol|diesel|petroleum|cng|pump)\b',re.I),"Fuel"),
    (re.compile(r'\b(dudh|dairy|milk|dahi)\b',re.I),"Dairy & Milk"),
    (re.compile(r'\b(hardware|electricals?)\b',re.I),"Home & Hardware"),
    (re.compile(r'\b(emi|home loan|car loan|salary|payroll|stipend)\b',re.I),"Bills & Utilities"),
    (re.compile(r'\b(mandir|temple|masjid|church|gurudwara|seva|prasad)\b',re.I),"Charity / Religion"),
    (re.compile(r'\brent\b',re.I),"Rent & Housing"),
    (re.compile(r'\brailways?\b',re.I),"Travel"),
    (re.compile(r'^(mr\.?\s|mrs\.?\s|ms\.?\s|shri\s|smt\.?\s).{3,}',re.I),"Personal Transfer"),
]

KEYWORD_RULES = [
    ("Health & Medical", ["medical","pharmacy","chemist","medicos","clinic","hospital","doctor","health","pharma","dispensary","polyclinic","remedies","lab","diagnostic","optician","opticals","dental"]),
    ("Dairy & Milk",     ["dairy","dudh","milk","dahi","paneer","ghee","dudhdahi"]),
    ("Fuel",             ["fuel","petrol","diesel","petroleum","cng","iocl","bpcl","hpcl"]),
    ("Food & Dining",    ["restaurant","cafe","dosa","momos","pizza","sandwich","biryani","burger","food","dining","nashta","kachori","jalebi","chaat","dhaba","canteen","thali","chinese","fast food","juice","chai","snack","tiffin","paratha","roll","noodles"]),
    ("Sweets & Bakery",  ["bakery","sweets","sweet","namkeen","mithai","halwai","cake","bakers","ladoo","barfi","halwa","namkin"]),
    ("Groceries",        ["kirana","everfresh","departmental","dipartmental","grocery","supermart","vegetables","vegetable","fruits","fruit","general store","provisions","provision","sabzi","kiryana"]),
    ("Education",        ["stationery","stationary","books","book","library","school","college","university","institute","xerox","photocopy","tuition","coaching","education","uniform","notebook","iist"]),
    ("Clothing",         ["fashion","clothes","clothing","garments","tailor","boutique","saree","lehenga","dress","textile","readymade","apparel"]),
    ("Shopping",         ["mart","mall","optics","optician","watches","gift","toys","footwear","shoes","bag","luggage","accessories"]),
    ("Electronics",      ["mobile","phone","electronics","computer","laptop","tablet","gadget","earphone","charger","cable"]),
    ("Transport",        ["bus","train","ticket","booking","cab","auto","logistics","courier","transport","cycle","tyre","tyar","bike rental"]),
    ("Travel",           ["irctc","railway","railways","flight","airline","airport","hotel booking","resort","lodge","hostel","redbus"]),
    ("Bills & Utilities",["airtel","jio","vodafone","bsnl","electricity","water bill","gas bill","internet","broadband","recharge","utility","urja","bijli","imc","municipal","nagar palika","dth"]),
    ("Fitness",          ["gym","fitness","yoga","crossfit","workout","sports club"]),
    ("Online Services",  ["online services","cyber cafe","internet cafe","web services"]),
    ("Entertainment",    ["cinema","movie","theater","theatre","gaming","game","event","concert","club","lounge","pub","bar"]),
    ("Personal Care",    ["salon","saloon","parlour","parlor","hair","beauty","spa","grooming","barber","nails","cosmetic","skin care","makeup"]),
    ("Home & Hardware",  ["hardware","electricals","plumber","construction","cement","tiles","paint","furniture","interiors"]),
    ("Charity / Religion",["temple","mandir","masjid","church","gurudwara","donation","charity","ngo","trust","seva","prasad"]),
    ("Investment",       ["gold","silver","mutual fund","sip","shares","investment","savings","piggy","chit fund"]),
    ("Rent & Housing",   ["rent","lease","house rent","flat rent","pg rent","accommodation","hostel fees","society"]),
]

COMMON_SURNAMES = {
    "kumar","sharma","verma","gupta","singh","patel","jain","agarwal","agrawal",
    "yadav","mishra","tiwari","pandey","dubey","shukla","soni","joshi","chauhan",
    "chouhan","rathore","mathur","saxena","trivedi","bajpai","kulkarni","desai",
    "rao","nair","reddy","iyer","menon","pillai","chandra","bose","ghosh",
    "banerjee","chatterjee","mukherjee","sen","das","dey","roy","hussain","khan",
    "ansari","siddiqui","qureshi","sheikh","solanki","gurjar","meena","kumawat",
    "rajput","lodhi","patidar",
}
COMMON_FIRST_NAMES = {
    "amit","rahul","raj","vijay","sunil","ramesh","suresh","mahesh","ravi","anil",
    "ajay","sanjay","deepak","rakesh","naresh","dinesh","priya","neha","pooja",
    "sneha","anita","sunita","kavita","rekha","rohit","mohit","sumit","vikas",
    "nitin","sachin","arjun","karan","ankita","divya","swati","preeti","nisha",
    "asha","usha","geeta","rahim","salim","raju","balu","golu","sonu","monu",
    "rinku","pappu","bunty","bablu","munna","chotu","pintu","lucky","happy",
    "shubham","tushar","gaurav","abhishek","akash","aman","ankit","himanshu",
    "varun","yash","harsh","kartik","kunal","dhruv",
}
BIZ_WORD_SET = {
    "store","mart","shop","house","centre","center","point","cafe","hotel","dairy",
    "stall","junction","hub","corner","palace","studio","clinic","medical","pharma",
    "pharmacy","kirana","hardware","electricals","traders","enterprises","agency",
    "services","solutions","pvt","ltd","llp",
}

_EMOJI_RE = re.compile("[\U00010000-\U0010ffff]", flags=re.UNICODE)
_PUNCT_RE = re.compile(r"[^\w\s]")
_SPACE_RE = re.compile(r"\s+")


def _normalize(text: str) -> str:
    t = _EMOJI_RE.sub(" ", str(text))
    t = unicodedata.normalize("NFKD", t).lower()
    t = _PUNCT_RE.sub(" ", t)
    t = _SPACE_RE.sub(" ", t).strip()
    return t


def _strip_legal(name: str) -> str:
    for sfx in (r"\bpvt\.?\s*ltd\.?$",r"\bltd\.?$",r"\bllp$",r"\binc\.?$",
                r"\bcorp\.?$",r"\b& co\.?$",r"\benterprises$",
                r"\btraders$",r"\bagency$",r"\bassociates$"):
        name = re.sub(sfx,"",name,flags=re.I).strip()
    return name


_EXACT_TOKENS: dict = {
    frozenset(_normalize(k).split()): v
    for k,v in EXACT_MAP.items() if len(_normalize(k).split()) >= 2
}


def classify(raw_name: str, amount: float = 0.0) -> Tuple[str,str,str,float]:
    """Returns (category, emoji, match_method, confidence)."""
    if not raw_name or str(raw_name).strip() in ("","nan"):
        return ("Other","❓","fallback",0.0)
    raw   = str(raw_name).strip()
    clean = _normalize(raw)
    short = _strip_legal(clean)

    def _r(cat, method, conf):
        return (cat, CATEGORIES.get(cat,"❓"), method, conf)

    for key in (clean,short):
        if key in EXACT_MAP:      return _r(EXACT_MAP[key],"exact",1.0)
    for key in (clean,short):
        if key in PERSONAL_NAMES: return _r("Personal Transfer","personal",0.98)
    for cat, phrases in PRIORITY_KEYWORD_RULES:
        for ph in phrases:
            if ph in clean:       return _r(cat,"priority_kw",0.97)
    for brand,cat in BRAND_MAP.items():
        if brand in clean:        return _r(cat,"brand",0.96)
    for suffixes,cat in SUFFIX_RULES:
        for sfx in suffixes:
            if clean.endswith(sfx) or short.endswith(sfx):
                                  return _r(cat,"suffix",0.93)
    for prefixes,cat in PREFIX_RULES:
        for pfx in prefixes:
            if clean.startswith(pfx): return _r(cat,"prefix",0.92)
    for pattern,cat in PATTERN_RULES:
        if pattern.search(raw):   return _r(cat,"pattern",0.85)
    for cat,keywords in KEYWORD_RULES:
        for kw in keywords:
            if kw in clean:       return _r(cat,"keyword",0.80)
    if amount >= 2000 and amount == int(amount) and amount % 500 == 0:
        return _r("Personal Transfer","amount_heuristic",0.60)
    words = clean.split()
    if len(words) >= 2:
        has_surname = any(w in COMMON_SURNAMES for w in words)
        has_first   = any(w in COMMON_FIRST_NAMES for w in words)
        has_biz     = any(w in BIZ_WORD_SET for w in words)
        if (has_surname or has_first) and not has_biz:
            return _r("Personal Transfer","name_structure",0.65)
    if FUZZY_AVAILABLE and len(clean) >= 4:
        all_known = list(EXACT_MAP.keys()) + list(PERSONAL_NAMES)
        match = fuzz_process.extractOne(clean, all_known, scorer=fuzz.token_sort_ratio)
        if match and match[1] >= 82:
            key = match[0]
            return _r(EXACT_MAP.get(key,"Personal Transfer"),"fuzzy",round(match[1]/100,2))
    tokens = frozenset(clean.split())
    best_overlap, best_cat = 0.0, "Other"
    for known_tokens,cat in _EXACT_TOKENS.items():
        if not tokens or not known_tokens: continue
        overlap = len(tokens & known_tokens) / max(len(tokens),len(known_tokens))
        if overlap > best_overlap:
            best_overlap, best_cat = overlap, cat
    if best_overlap >= 0.60:
        return _r(best_cat,"token_overlap",round(0.50+best_overlap*0.30,2))
    return _r("Other","❓","fallback",0.0)


# ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━
# ██████████████████████  DATA LOADING & STATE  ████████████████████████████████
# ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━

_state: dict = {
    "spend_df": None, "full_df": None,
    "financial_context": None, "raw_summary": None,
    "source": "none",
}


def _parse_df(raw: pd.DataFrame) -> pd.DataFrame:
    df = raw.copy()
    df.columns = [c.lower().strip() for c in df.columns]
    for col in ("date","transaction date","datetime","time"):
        if col in df.columns:
            df["date"] = pd.to_datetime(df[col], errors="coerce"); break
    if "date" not in df.columns:
        df["date"] = pd.NaT
    for col in ("amount","debit","credit","value","price"):
        if col in df.columns:
            df["amount"] = pd.to_numeric(
                df[col].astype(str).str.replace(",","",regex=False)
                .str.replace("₹","",regex=False).str.replace("$","",regex=False),
                errors="coerce").fillna(0); break
    if "amount" not in df.columns:
        df["amount"] = 0.0
    for col in ("type","tx_type","transaction type","txn type"):
        if col in df.columns:
            df["type"] = df[col].astype(str).str.strip().str.upper(); break
    if "type" not in df.columns:
        df["type"] = "DEBIT"
    df["party"] = ""
    for col in ("party","description","desc","merchant","note","details","narration"):
        if col in df.columns:
            df["party"] = df[col].astype(str).str.strip(); break
    df["month"] = df["date"].dt.to_period("M")
    return df


def _build_spend_df(full_df: pd.DataFrame) -> pd.DataFrame:
    debit = full_df[full_df["type"] == "DEBIT"].copy()
    cats,emojis,methods,confs = [],[],[],[]
    for _,row in debit.iterrows():
        cat,emoji,method,conf = classify(row["party"], float(row["amount"]))
        cats.append(cat); emojis.append(emoji)
        methods.append(method); confs.append(conf)
    debit["category"]   = cats
    debit["emoji"]      = emojis
    debit["match_type"] = methods
    debit["confidence"] = confs
    return debit[~debit["category"].isin(EXCLUDE_FROM_SPENDING)].copy()


def _build_chat_context(spend_df: pd.DataFrame, full_df: pd.DataFrame):
    cat_totals = spend_df.groupby("category")["amount"].sum().to_dict()
    top        = sorted(cat_totals.items(), key=lambda x: x[1], reverse=True)[:5]
    monthly    = spend_df.groupby(spend_df["date"].dt.to_period("M").astype(str))["amount"].sum().to_dict()
    sample     = spend_df[["date","amount","category","party"]].head(50).copy()
    sample["date"] = sample["date"].astype(str)
    context = {
        "total_transactions":      len(full_df),
        "total_spent":             round(spend_df["amount"].sum(), 2),
        "category_totals":         {k: round(v,2) for k,v in cat_totals.items()},
        "monthly_totals":          {k: round(v,2) for k,v in monthly.items()},
        "top_spending_categories": [(k, round(v,2)) for k,v in top],
        "transactions_sample":     sample.to_dict(orient="records"),
    }
    summary = (
        f"FINANCIAL DATA SUMMARY:\n"
        f"- Total Transactions : {context['total_transactions']}\n"
        f"- Total Spent        : ₹{context['total_spent']:,.2f}\n"
        f"- Top Categories     : {', '.join(f'{c} (₹{a:,.2f})' for c,a in top)}\n"
        f"- Monthly Breakdown  : {json.dumps(context['monthly_totals'])}\n"
        f"- Category Breakdown : {json.dumps(context['category_totals'])}\n"
        f"- Sample Transactions: {json.dumps(context['transactions_sample'][:20], default=str)}\n"
    )
    return context, summary


def _commit_state(spend_df, full_df, source):
    context, summary = _build_chat_context(spend_df, full_df)
    _state.update({
        "spend_df": spend_df, "full_df": full_df,
        "financial_context": context, "raw_summary": summary,
        "source": source,
    })
    top = context["top_spending_categories"]
    return {
        "source": source,
        "total_transactions": context["total_transactions"],
        "debit_rows": len(spend_df),
        "total_spent": context["total_spent"],
        "top_categories": [{"name": c, "amount": a} for c,a in top],
    }


def _load_from_paths(debit_path: str, complete_path: str) -> dict:
    if not Path(debit_path).exists():
        raise FileNotFoundError(f"Debit CSV not found: {debit_path}")
    if not Path(complete_path).exists():
        raise FileNotFoundError(f"Complete CSV not found: {complete_path}")
    debit_raw    = _parse_df(pd.read_csv(debit_path, dtype=str))
    complete_raw = _parse_df(pd.read_csv(complete_path, dtype=str))
    debit_raw["type"] = "DEBIT"
    result = _commit_state(_build_spend_df(debit_raw), complete_raw,
                           f"hardcoded ({Path(debit_path).name} + {Path(complete_path).name})")
    result["debit_csv"]    = debit_path
    result["complete_csv"] = complete_path
    return result


def _load_from_bytes(debit_bytes: bytes, complete_bytes: bytes) -> dict:
    debit_raw    = _parse_df(pd.read_csv(io.BytesIO(debit_bytes), dtype=str))
    complete_raw = _parse_df(pd.read_csv(io.BytesIO(complete_bytes), dtype=str))
    debit_raw["type"] = "DEBIT"
    return _commit_state(_build_spend_df(debit_raw), complete_raw, "uploaded")


# ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━
# ANALYTICS HELPERS
# ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━

def _cutoff(range_: str, df: pd.DataFrame) -> pd.Timestamp:
    now = df["date"].max()
    if range_ == "3m": return now - relativedelta(months=3)
    if range_ == "6m": return now - relativedelta(months=6)
    return pd.Timestamp.min

def _get_spend(range_: str) -> pd.DataFrame:
    df = _state["spend_df"]
    return df[df["date"] >= _cutoff(range_, df)].copy()

def _get_income(range_: str) -> pd.DataFrame:
    df  = _state["full_df"]
    inc = df[(df["type"]=="CREDIT") & (df["date"] >= _cutoff(range_, df))]
    return inc.groupby("month")["amount"].sum().reset_index().rename(columns={"amount":"income"})

def _predict_category(history: list) -> float:
    n  = len(history)
    lr = LinearRegression().fit(np.arange(n).reshape(-1,1), np.array(history))
    return max(0.0, float(lr.predict([[n]])[0]))

def _trend_label(history: list, predicted: float) -> str:
    if not history or history[-1] == 0: return "stable"
    c = (predicted - history[-1]) / history[-1]
    return "up" if c > 0.05 else "down" if c < -0.05 else "stable"

def _require_data():
    if _state["spend_df"] is None:
        raise HTTPException(400,
            "No data loaded. Set DEBIT_CSV_PATH / COMPLETE_CSV_PATH at the "
            "top of api.py and restart, or POST to /upload-csv.")


# ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━
# APP
# ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━

def _auto_generate_debit_csv():
    """If debit_transactions.csv is missing but all_transactions.csv exists,
    auto-generate the debit-only CSV by filtering type == DEBIT."""
    if Path(DEBIT_CSV_PATH).exists():
        return
    if not Path(COMPLETE_CSV_PATH).exists():
        return
    try:
        df = pd.read_csv(COMPLETE_CSV_PATH, dtype=str).fillna("")
        type_col = next((c for c in df.columns if c.strip().lower() in ("type","tx_type","transaction type","txn type")), None)
        if type_col:
            debit_df = df[df[type_col].str.strip().str.upper() == "DEBIT"]
        else:
            debit_df = df
        debit_df.to_csv(DEBIT_CSV_PATH, index=False)
        print(f"\n✅ Auto-generated {DEBIT_CSV_PATH} ({len(debit_df)} debit rows) from {COMPLETE_CSV_PATH}")
    except Exception as e:
        print(f"\n⚠️  Could not auto-generate debit CSV: {e}")


@asynccontextmanager
async def lifespan(app: FastAPI):
    _ensure_csv(SLEEP_CSV_PATH,  SLEEP_CSV_COLS)
    _ensure_csv(BACKUP_CSV_PATH, BACKUP_CSV_COLS)
    _auto_generate_debit_csv()
    if Path(DEBIT_CSV_PATH).exists() and Path(COMPLETE_CSV_PATH).exists():
        try:
            r = _load_from_paths(DEBIT_CSV_PATH, COMPLETE_CSV_PATH)
            print(f"\n✅ Auto-loaded CSVs:  {DEBIT_CSV_PATH}  +  {COMPLETE_CSV_PATH}")
            print(f"   Transactions: {r['total_transactions']}  |  "
                  f"Debit rows: {r['debit_rows']}  |  "
                  f"Total spent: ₹{r['total_spent']:,.2f}\n")
        except Exception as e:
            print(f"\n⚠️  Could not auto-load CSVs: {e}\n")
    else:
        print(f"\n⚠️  CSV not found. Drop all_transactions.csv next to api.py and restart.")
        print(f"   Expected: {COMPLETE_CSV_PATH!r}\n")
    yield


app = FastAPI(
    title="PhonePe Finance API",
    description="CSV-powered: categories · trends · predictions · AI chat · backup · sleep",
    version="5.0.0",
    lifespan=lifespan,
)
app.add_middleware(CORSMiddleware, allow_origins=["*"],
                   allow_credentials=True, allow_methods=["*"], allow_headers=["*"])


# PYDANTIC MODELS
class ChatRequest(BaseModel):
    message: str
    history: Optional[list] = []

class SyncPayload(BaseModel):
    encryptedBlob: str

class SleepRecord(BaseModel):
    date: str; startTime: str; endTime: str; duration: float
    qualityScore: int; deepSleepMinutes: int
    lightSleepMinutes: int; remSleepMinutes: int


# ── Health ───────────────────────────────────────────────────────────────────
@app.get("/", tags=["Health"])
def root():
    return {
        "status": "ok", "data_source": _state["source"],
        "has_data": _state["spend_df"] is not None,
        "endpoints": [
            "GET  /transactions?limit=200",
            "POST /upload-csv              — upload debit_csv + complete_csv",
            "POST /reload-csv             — reload hardcoded paths",
            "GET  /api/categories?range=3m|6m|all",
            "GET  /api/trends?range=3m|6m|all",
            "GET  /api/predict",
            "GET  /api/categorize-row?party=X&amount=Y",
            "POST /chat",
            "POST /sync/{user_id}",
            "GET  /sync/{user_id}",
            "POST /api/sleep/sync/{user_id}",
            "GET  /api/sleep/history/{user_id}",
        ],
    }

@app.get("/transactions", tags=["Data"])
def get_transactions(limit: int = 200):
    """Returns the most recent transactions for the dashboard."""
    # Use full_df if available to show both Income and Expenses
    df_to_use = _state.get("full_df")
    if df_to_use is None:
        df_to_use = _state.get("spend_df")
        
    if df_to_use is None:
        return {"transactions": []}
    
    df = df_to_use.copy()
    
    # Ensure date is datetime and sort
    df["date"] = pd.to_datetime(df["date"], errors="coerce")
    df = df.dropna(subset=["date"])
    df = df.sort_values("date", ascending=False).head(limit)
    
    records = []
    for _, row in df.iterrows():
        # Map DEBIT/CREDIT/etc to Income/Expenses
        raw_type = str(row.get("type", "DEBIT")).upper()
        # App filters: "Income", "Expenses", "Savings"
        mapped_type = "Income" if "CREDIT" in raw_type or "INCOME" in raw_type else "Expenses"
        
        # Format date as "Apr 20, 2026"
        try:
            formatted_date = row["date"].strftime("%b %d, %Y")
        except:
            formatted_date = "Today"
            
        party = row.get("party", row.get("desc", "Unknown Transaction"))
        amount_val = float(row.get("amount", 0.0))
        
        # CATEGORIZE ON THE FLY
        category, emoji, _, _ = classify(party, amount_val)
            
        records.append({
            "party": party,
            "desc": party,
            "amount": f"{amount_val:.2f}",
            "category": category,
            "date": formatted_date,
            "type": mapped_type,
            "bank": row.get("bank", "PhonePe")
        })
    
    return {"transactions": records}


# ── Data loading ─────────────────────────────────────────────────────────────
@app.post("/upload-csv", tags=["Data"])
async def upload_csv(
    debit_csv:    UploadFile = File(..., description="Debit-only CSV"),
    complete_csv: UploadFile = File(..., description="Full CSV (debit + credit)"),
):
    """Upload two CSV files. Replaces any previously loaded data."""
    if not debit_csv.filename.endswith(".csv") or not complete_csv.filename.endswith(".csv"):
        raise HTTPException(400, "Both files must be .csv")
    try:
        result = _load_from_bytes(await debit_csv.read(), await complete_csv.read())
    except Exception as e:
        raise HTTPException(422, f"Failed to parse CSV: {e}")
    return {"message": "Loaded successfully.", **result}


@app.post("/reload-csv", tags=["Data"])
def reload_csv():
    """Reload from DEBIT_CSV_PATH / COMPLETE_CSV_PATH hardcoded in the file."""
    try:
        result = _load_from_paths(DEBIT_CSV_PATH, COMPLETE_CSV_PATH)
    except FileNotFoundError as e:
        raise HTTPException(404, str(e))
    except Exception as e:
        raise HTTPException(422, str(e))
    return {"message": "Reloaded from hardcoded paths.", **result}


# ── Analytics ────────────────────────────────────────────────────────────────
@app.get("/api/categories", tags=["Analytics"])
def categories(range: str = Query("all", pattern="^(3m|6m|all)$")):
    _require_data()
    df    = _get_spend(range)
    total = df["amount"].sum()
    if total == 0:
        return {"range": range, "total": 0, "categories": []}
    grouped = df.groupby("category")["amount"].sum().sort_values(ascending=False).reset_index()
    return {
        "range": range, "total": round(float(total), 2),
        "categories": [
            {"name": r["category"], "emoji": CATEGORIES.get(r["category"],"❓"),
             "amount": round(float(r["amount"]),2),
             "percentage": round(float(r["amount"])/total*100,1)}
            for _,r in grouped.iterrows()
        ],
    }


@app.get("/api/trends", tags=["Analytics"])
def trends(range: str = Query("all", pattern="^(3m|6m|all)$")):
    _require_data()
    spend_df  = _get_spend(range)
    income_df = _get_income(range)
    monthly_spend = (spend_df.groupby("month")["amount"].sum()
                     .reset_index().rename(columns={"amount":"spending"}))
    merged = pd.merge(income_df, monthly_spend, on="month", how="outer").fillna(0)
    merged = merged.sort_values("month")
    merged["savings"]   = merged["income"] - merged["spending"]
    merged["month_str"] = merged["month"].astype(str)
    return {
        "range": range,
        "months":   merged["month_str"].tolist(),
        "income":   [round(v,2) for v in merged["income"].tolist()],
        "spending": [round(v,2) for v in merged["spending"].tolist()],
        "savings":  [round(v,2) for v in merged["savings"].tolist()],
    }


@app.get("/api/predict", tags=["Analytics"])
def predict():
    _require_data()
    df  = _state["spend_df"].copy()
    cut = df["date"].max() - relativedelta(months=6)
    df  = df[df["date"] >= cut]
    if df.empty:
        return {"predicted_month": "N/A", "total_predicted": 0, "categories": []}
    months = sorted(df["month"].unique())
    pivot  = (df.groupby(["month","category"])["amount"].sum()
               .unstack(fill_value=0).reindex(months, fill_value=0))
    next_month = str(months[-1] + 1)
    results = []
    for cat in pivot.columns:
        history   = pivot[cat].tolist()
        predicted = _predict_category(history)
        results.append({"name": cat, "emoji": CATEGORIES.get(cat,"❓"),
                         "predicted": round(predicted,2),
                         "trend": _trend_label(history, predicted),
                         "history": [round(v,2) for v in history]})
    results.sort(key=lambda x: x["predicted"], reverse=True)
    return {"predicted_month": next_month,
            "total_predicted": round(sum(r["predicted"] for r in results),2),
            "categories": results}


@app.get("/api/categorize-row", tags=["Analytics"])
def categorize_row(
    party:  str   = Query(...),
    amount: float = Query(0.0),
):
    cat, emoji, method, conf = classify(party, amount)
    return {"party": party, "category": cat, "emoji": emoji,
            "match_type": method, "confidence": round(conf,2)}


# ── AI Chat ──────────────────────────────────────────────────────────────────
SYSTEM_PROMPT = (
    "You are a sharp personal finance coach. RULES: Always use ₹. "
    "Be short (3-6 points). Be precise. Use emoji bullets. "
    "No filler. Base all advice on the user's actual data only. "
    "Never mention CSV or system internals."
)

@app.post("/chat", tags=["AI Chat"])
async def chat(req: ChatRequest):
    if not _state["financial_context"]:
        raise HTTPException(400, "No data loaded.")
    messages = [{"role":"system","content":f"{SYSTEM_PROMPT}\n\nData:\n{_state['raw_summary']}"}]
    for h in req.history:
        messages.append({"role": h["role"], "content": h["content"]})
    messages.append({"role":"user","content":req.message})
    try:
        async with httpx.AsyncClient(timeout=30) as client:
            resp = await client.post(
                GROQ_API_URL,
                headers={"Authorization":f"Bearer {GROQ_API_KEY}","Content-Type":"application/json"},
                json={"model":GROQ_MODEL,"messages":messages,"temperature":0.7,"max_tokens":1024},
            )
            resp.raise_for_status()
            return {"reply": resp.json()["choices"][0]["message"]["content"]}
    except httpx.HTTPStatusError as e:
        raise HTTPException(e.response.status_code, f"Groq error: {e.response.text}")
    except Exception as e:
        raise HTTPException(500, str(e))


# ── Cloud Backup (CSV-backed) ─────────────────────────────────────────────────
@app.post("/sync/{user_id}", tags=["Cloud Backup"])
def sync_post(user_id: str, payload: SyncPayload):
    """Save encrypted finance blob → finance_backups.csv"""
    if not payload.encryptedBlob:
        raise HTTPException(400, "encryptedBlob is required.")
    backup_save(user_id, payload.encryptedBlob)
    return {"message": "Backup saved.", "userId": user_id}

@app.get("/sync/{user_id}", tags=["Cloud Backup"])
def sync_get(user_id: str):
    """Retrieve encrypted finance blob from finance_backups.csv"""
    return backup_load(user_id)


# ── Sleep Tracker (CSV-backed) ────────────────────────────────────────────────
@app.post("/api/sleep/sync/{user_id}", tags=["Sleep Tracker"])
def sleep_sync(user_id: str, records: List[SleepRecord]):
    """Upsert sleep records → sleep_records.csv  (one row per user+date)"""
    sleep_upsert(user_id, [r.dict() for r in records])
    return {"message": f"Synced {len(records)} sleep record(s).", "userId": user_id}

@app.get("/api/sleep/history/{user_id}", tags=["Sleep Tracker"])
def sleep_get(user_id: str):
    """Return all sleep records for this user from sleep_records.csv"""
    return sleep_history(user_id)


# ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━
# ██████████████████████  TERMINAL CLI  ███████████████████████████████████████
#
#   python api.py load
#   python api.py categories [--range 3m|6m|all]
#   python api.py trends     [--range 3m|6m|all]
#   python api.py predict
#   python api.py classify "party name" [amount]
#   python api.py sleep-history <user_id>
#
# ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━

def _cli_load():
    print(f"\nLoading CSVs from hardcoded paths...")
    r = _load_from_paths(DEBIT_CSV_PATH, COMPLETE_CSV_PATH)
    print(f"\n✅ Done!")
    print(f"   Debit CSV    : {r['debit_csv']}")
    print(f"   Complete CSV : {r['complete_csv']}")
    print(f"   Transactions : {r['total_transactions']}")
    print(f"   Debit rows   : {r['debit_rows']}")
    print(f"   Total spent  : ₹{r['total_spent']:,.2f}")
    print(f"\n   Top categories:")
    for c in r["top_categories"]:
        print(f"     {CATEGORIES.get(c['name'],'❓')} {c['name']:<28} ₹{c['amount']:>10,.2f}")
    print()


def _cli_categories(range_="all"):
    _load_from_paths(DEBIT_CSV_PATH, COMPLETE_CSV_PATH)
    df    = _get_spend(range_)
    total = df["amount"].sum()
    print(f"\n📊  CATEGORY BREAKDOWN  [{range_}]   Total: ₹{total:,.2f}\n")
    grouped = df.groupby("category")["amount"].sum().sort_values(ascending=False)
    for cat, amt in grouped.items():
        pct   = amt / total * 100 if total else 0
        emoji = CATEGORIES.get(cat,"❓")
        bar   = "█" * int(pct / 2)
        print(f"  {emoji} {cat:<28} ₹{amt:>10,.2f}  {pct:5.1f}%  {bar}")
    print()


def _cli_trends(range_="all"):
    _load_from_paths(DEBIT_CSV_PATH, COMPLETE_CSV_PATH)
    spend_df  = _get_spend(range_)
    income_df = _get_income(range_)
    monthly_spend = (spend_df.groupby("month")["amount"].sum()
                     .reset_index().rename(columns={"amount":"spending"}))
    merged = pd.merge(income_df, monthly_spend, on="month", how="outer").fillna(0)
    merged = merged.sort_values("month")
    merged["savings"]   = merged["income"] - merged["spending"]
    merged["month_str"] = merged["month"].astype(str)
    print(f"\n📈  MONTHLY TRENDS  [{range_}]\n")
    print(f"  {'Month':<10}  {'Income':>12}  {'Spending':>12}  {'Savings':>12}")
    print(f"  {'-'*10}  {'-'*12}  {'-'*12}  {'-'*12}")
    for _,r in merged.iterrows():
        sav = f"₹{r['savings']:,.2f}" if r['savings'] >= 0 else f"-₹{abs(r['savings']):,.2f}"
        print(f"  {r['month_str']:<10}  ₹{r['income']:>11,.2f}  ₹{r['spending']:>11,.2f}  {sav:>12}")
    print()


def _cli_predict():
    _load_from_paths(DEBIT_CSV_PATH, COMPLETE_CSV_PATH)
    df  = _state["spend_df"].copy()
    cut = df["date"].max() - relativedelta(months=6)
    df  = df[df["date"] >= cut]
    if df.empty:
        print("Not enough data to predict."); return
    months = sorted(df["month"].unique())
    pivot  = (df.groupby(["month","category"])["amount"].sum()
               .unstack(fill_value=0).reindex(months, fill_value=0))
    next_month = str(months[-1] + 1)
    results = []
    for cat in pivot.columns:
        h = pivot[cat].tolist()
        p = _predict_category(h)
        results.append((cat, p, _trend_label(h, p)))
    results.sort(key=lambda x: x[1], reverse=True)
    total = sum(r[1] for r in results)
    print(f"\n🔮  NEXT MONTH FORECAST: {next_month}   Total: ₹{total:,.2f}\n")
    arrows = {"up":"📈","down":"📉","stable":"➡️"}
    for cat, pred, trend in results:
        print(f"  {CATEGORIES.get(cat,'❓')} {cat:<28} ₹{pred:>10,.2f}  {arrows[trend]}")
    print()


def _cli_classify(party: str, amount: float = 0.0):
    cat, emoji, method, conf = classify(party, amount)
    print(f"\n  Party      : {party}")
    print(f"  Category   : {emoji} {cat}")
    print(f"  Method     : {method}")
    print(f"  Confidence : {conf:.0%}\n")


def _cli_sleep_history(user_id: str):
    _ensure_csv(SLEEP_CSV_PATH, SLEEP_CSV_COLS)
    records = sleep_history(user_id)
    if not records:
        print(f"\n  No sleep records found for user: {user_id}\n"); return
    print(f"\n😴  SLEEP HISTORY — {user_id}\n")
    print(f"  {'Date':<12}  {'Start':>6}  {'End':>6}  {'Hrs':>5}  {'Score':>5}  {'Deep':>5}  {'REM':>5}")
    print(f"  {'-'*12}  {'-'*6}  {'-'*6}  {'-'*5}  {'-'*5}  {'-'*5}  {'-'*5}")
    for r in records:
        print(f"  {str(r['date']):<12}  {str(r['startTime']):>6}  {str(r['endTime']):>6}  "
              f"{float(r['duration']):>5.1f}  {r['qualityScore']:>5}  "
              f"{r['deepSleepMinutes']:>5}  {r['remSleepMinutes']:>5}")
    print()


def _run_cli():
    parser = argparse.ArgumentParser(prog="python api.py",
        description="PhonePe Finance CLI — query data directly from terminal")
    sub = parser.add_subparsers(dest="cmd")

    sub.add_parser("load", help="Load hardcoded CSVs and show summary")

    p = sub.add_parser("categories", help="Show spending by category")
    p.add_argument("--range", default="all", choices=["3m","6m","all"])

    p = sub.add_parser("trends", help="Show monthly income/spending/savings")
    p.add_argument("--range", default="all", choices=["3m","6m","all"])

    sub.add_parser("predict", help="Forecast next month's spending")

    p = sub.add_parser("classify", help="Classify a party name")
    p.add_argument("party", help='Merchant name (use quotes: "Zomato")')
    p.add_argument("amount", nargs="?", type=float, default=0.0)

    p = sub.add_parser("sleep-history", help="Show sleep history for a user")
    p.add_argument("user_id")

    args = parser.parse_args()
    cmd  = args.cmd

    if   cmd == "load":          _cli_load()
    elif cmd == "categories":    _cli_categories(args.range)
    elif cmd == "trends":        _cli_trends(args.range)
    elif cmd == "predict":       _cli_predict()
    elif cmd == "classify":      _cli_classify(args.party, args.amount)
    elif cmd == "sleep-history": _cli_sleep_history(args.user_id)
    else:                        parser.print_help()


# ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━
# ENTRYPOINT
# ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━

if __name__ == "__main__":
    if len(sys.argv) > 1:
        _run_cli()          # terminal CLI mode
    else:
        import uvicorn
        uvicorn.run("api:app", host="0.0.0.0", port=8000, reload=True)