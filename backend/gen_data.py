import random
import datetime
import os

path = 'anu_transactions.csv'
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

rows = []
# Start from April 1st 2026
start_date = datetime.date(2026, 4, 1)
for i in range(100):
    tx_id = f'{random.randint(0, 0xFFFFFFFF):08X}'
    dt = start_date + datetime.timedelta(days=random.randint(0, 19))
    partner, tx_type, range_val = random.choice(partners)
    amount = round(random.uniform(*range_val), 2)
    rows.append(f'"{tx_id}","{dt}","{partner}","{tx_type}","{amount}"')

with open(path, 'a', encoding='utf-8') as f:
    f.write('\n' + '\n'.join(rows) + '\n')

print(f"Successfully appended {len(rows)} rows to {path}")
