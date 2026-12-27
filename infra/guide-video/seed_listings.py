import json, os, sys
from demo_api import *
HERE = os.path.dirname(os.path.abspath(__file__))
P = os.path.join(HERE, 'photos')
L = [  # owner, type, title, species query, photos, extra
    ('rakib', 'SWAP', 'লাল গোলাপের চারা', 'Rose', ['rose_0'], {'lookingFor': 'যেকোনো ইনডোর গাছ হলেই চলবে', 'size': 'SMALL', 'careLevel': 'MODERATE', 'light': 'DIRECT',
        'description': 'টবে বসানো দেশি লাল গোলাপ, কলি আসছে। রোদ লাগে এমন বারান্দা বা ছাদে ভালো থাকে।'}),
    ('rakib', 'SWAP', 'স্পাইডার প্ল্যান্ট', 'Spider', ['spider_0'], {'openToOffers': True, 'size': 'MEDIUM',
        'description': 'বড় ঝাড়, টবসহ দেব। ছানা চারাও আছে।', 'potIncluded': True}),
    ('farhana', 'GIVEAWAY', 'অ্যালোভেরার চারা', 'Aloe', ['aloe_0', 'aloe_3'], {'size': 'SMALL',
        'description': 'মা গাছ থেকে বের হওয়া সুস্থ চারা। একটু রোদ আর অল্প পানি, ব্যস।', 'potIncluded': True}),
    ('farhana', 'SWAP', 'পিস লিলি, ফুল ফুটছে', 'Peace', ['peacelily_0'], {'openToOffers': True, 'light': 'LOW', 'potIncluded': True,
        'description': 'কম আলোতেও বেশ ভালো থাকে। এখন তিনটা ফুল আছে।'}),
    ('sadia', 'SELL', 'রাবার প্ল্যান্ট, বড় সাইজ', 'Rubber', ['rubber_2'], {'price': 800, 'homeDelivery': True, 'deliveryCharge': 0, 'size': 'LARGE',
        'description': 'প্রায় তিন ফুট লম্বা, পাতাগুলো চকচকে। গুলশান, বনানী, বারিধারায় ফ্রি ডেলিভারি।', 'potIncluded': True}),
    ('nusrat', 'SELL', 'জেড প্ল্যান্ট', 'Jade', ['jade_1', 'jade_2'], {'price': 250, 'size': 'SMALL',
        'description': 'সাকুলেন্ট, পানি খুব কম লাগে। নিজে এসে নিতে হবে।', 'potIncluded': True}),
    ('tanvir', 'SWAP', 'জেডজেড প্ল্যান্ট', 'ZZ', ['zz_0'], {'openToOffers': True, 'light': 'LOW', 'potIncluded': True,
        'description': 'অফিসের টেবিলের জন্য দারুণ। প্রায় ভুলে গেলেও বেঁচে থাকে।'}),
    ('nusrat', 'SELL', 'স্নেক প্ল্যান্ট, টবসহ', 'Snake', ['snake_4', 'snake_2'], {'price': 350, 'homeDelivery': True, 'deliveryCharge': 60,
        'size': 'MEDIUM', 'light': 'LOW', 'potIncluded': True,
        'description': 'ঘরের বাতাস ভালো রাখে, কম আলোতেও টিকে যায়। সপ্তাহে একবার পানি দিলেই হবে। ধানমন্ডি থেকে বাসায় পৌঁছে দিতে পারব।'}),
]
toks = {}
out = {}
for owner, typ, title, sq, photos, extra in L:
    tok = toks.setdefault(owner, login(f'demo-{owner}@example.com'))
    body = {'type': typ, 'title': title, 'size': 'MEDIUM', 'careLevel': 'EASY', 'light': 'BRIGHT_INDIRECT', **extra}
    sid = species_id(sq)
    if sid: body['speciesId'] = sid
    else: body['speciesText'] = title
    s, b = call('POST', '/listings', body, tok); assert s == 201, (title, s, b)
    for p in photos: upload(tok, b['publicId'], os.path.join(P, p + '.jpg'))
    s2, _ = call('POST', f"/listings/{b['publicId']}/publish", tok=tok)
    out[title] = b['publicId']; print(owner, typ, title, sid, s2)
os.makedirs(os.path.join(HERE, 'work'), exist_ok=True)
json.dump(out, open(os.path.join(HERE, 'work', 'listings.json'), 'w', encoding='utf-8'), ensure_ascii=False, indent=1)
