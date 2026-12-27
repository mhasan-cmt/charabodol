import secrets, sys
from demo_api import *
USERS = [  # fictional people; slug-ish emails on the reserved example.com domain
    ('nusrat', 'নুসরাত জাহান', 27, 'বারান্দা ভরা গাছ। ঘরের গাছ আর সাকুলেন্ট বেশি ভালো লাগে।'),
    ('tanvir', 'তানভীর আহমেদ', 15, 'নতুন নতুন গাছ জমাচ্ছি, মিরপুরের ছাদে।'),
    ('farhana', 'ফারহানা ইসলাম', 1, 'উত্তরায় থাকি। বাড়তি চারা হলে ফ্রিতে দিয়ে দিই।'),
    ('rakib', 'রাকিব হাসান', 22, 'গোলাপ আর ফুলের গাছ নিয়ে পাগলামি।'),
    ('sadia', 'সাদিয়া রহমান', 10, 'ইনডোর প্ল্যান্ট ভালোবাসি।'),
]
pw = demo_password()
if not pw:
    pw = 'demo-' + secrets.token_urlsafe(12)
    with open(ACCOUNTS, 'a', encoding='utf-8') as f:
        f.write('\n## Video demo accounts (database `charabodol_demo` only)\n\n'
                'Run the backend with `DB_URL=jdbc:postgresql://localhost:5432/charabodol_demo` to use them. '
                'Fictional people, all share one password.\n\n'
                f'DEMO_PASSWORD: `{pw}`\n\n| Name | Email | Area |\n|---|---|---|\n')
        for key, name, area, _ in USERS:
            f.write(f'| {name} | demo-{key}@example.com | {area} |\n')
for key, name, area, bio in USERS:
    email = f'demo-{key}@example.com'
    clear_mail(email)
    s, b = call('POST', '/auth/register', {'name': name, 'email': email, 'password': pw, 'areaId': area, 'locale': 'bn'})
    s, b = call('POST', '/auth/verify-email', {'email': email, 'code': otp(email)})
    tok = b['accessToken'] if s == 200 else login(email)
    s2, _ = call('PATCH', '/me', {'bio': bio}, tok)
    print(key, 'verify', s, 'bio', s2)
