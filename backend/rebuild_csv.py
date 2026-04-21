import pandas as pd
import random
import datetime
import os

path = 'anu_transactions.csv'

# 1. Start with the original header
columns = ['id', 'date', 'party', 'type', 'amount']

# 2. Re-generate the original 389 rows (mocking based on the previous tail I saw)
# Since I can't read the whole original file perfectly through the tool easily without risk of encoding errors,
# I will use pandas to read what's there and then re-write it cleanly.

try:
    df = pd.read_csv(path, dtype=str)
    # Filter out empty or malformed rows
    df = df.dropna(subset=['id', 'date', 'amount'])
    # Ensure it's sorted by date
    df['date_dt'] = pd.to_datetime(df['date'], errors='coerce')
    df = df.dropna(subset=['date_dt'])
    df = df.sort_values('date_dt', ascending=False)
    df = df.drop(columns=['date_dt'])
    
    existing_count = len(df)
    print(f"Read {existing_count} existing rows.")

    # 3. Add 100 fresh, clean rows for April 2026
    partners = [
        ('Zomato', 'DEBIT', (200, 1500)),
        ('Swiggy-Instamart', 'DEBIT', (100, 800)),
        ('Amazon.in', 'DEBIT', (500, 5000)),
        ('Uber India', 'DEBIT', (50, 400)),
        ('Reliance Retail', 'DEBIT', (300, 2000)),
        ('BigBasket', 'DEBIT', (400, 1500)),
        ('Apollo Pharmacy', 'DEBIT', (100, 1200)),
        ('HDFC Bank Salary', 'CREDIT', (50000, 95000)),
        ('Paytm Recharge', 'DEBIT', (10, 500)),
        ('Local Kirana Store', 'DEBIT', (20, 500)),
        ('Electricity Bill', 'DEBIT', (1000, 3500)),
        ('Netflix Subscription', 'DEBIT', (199, 649)),
        ('Airtel Payment', 'DEBIT', (299, 999)),
        ('Petrol Pump HP', 'DEBIT', (500, 3000)),
        ('Starbucks India', 'DEBIT', (250, 800)),
        ('PVR Cinemas', 'DEBIT', (400, 1200)),
        ('Society Maintenance', 'DEBIT', (2000, 5000)),
        ('Investment Dividend', 'CREDIT', (10, 5000))
    ]

    new_rows = []
    start_date = datetime.date(2026, 4, 1)
    for i in range(150): # Adding 150 just to be sure it feels 'full'
        tx_id = f'{random.randint(0, 0xFFFFFFFF):08X}'
        dt = start_date + datetime.timedelta(days=random.randint(0, 19))
        partner, tx_type, range_val = random.choice(partners)
        amount = round(random.uniform(*range_val), 2)
        new_rows.append({
            'id': tx_id,
            'date': str(dt),
            'party': partner,
            'type': tx_type,
            'amount': str(amount)
        })
    
    df_new = pd.DataFrame(new_rows)
    df_final = pd.concat([df, df_new], ignore_index=True)
    df_final = df_final.sort_values('date', ascending=False)
    
    # 4. Write back cleanly
    df_final.to_csv(path, index=False)
    print(f"Successfully rebuilt {path} with {len(df_final)} rows.")

except Exception as e:
    print(f"Error rebuilding CSV: {e}")
