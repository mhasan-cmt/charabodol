"""Small client for the local demo backend (localhost:8080) and Mailpit (localhost:8025)."""
import json, re, time, urllib.request, urllib.parse
B = 'http://localhost:8080/api/v1'
import os
ACCOUNTS = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'dev-accounts.local.md')

def call(m, path, body=None, tok=None, raw=None, ctype='application/json', hdr=None):
    data = raw if raw is not None else (json.dumps(body).encode() if body is not None else None)
    r = urllib.request.Request(B + path, data=data, method=m)
    if data is not None: r.add_header('Content-Type', ctype)
    if tok: r.add_header('Authorization', 'Bearer ' + tok)
    for k, v in (hdr or {}).items(): r.add_header(k, v)
    try:
        with urllib.request.urlopen(r) as x:
            b = x.read(); return x.status, (json.loads(b) if b else None)
    except urllib.error.HTTPError as e:
        b = e.read(); return e.code, (json.loads(b) if b else None)

def clear_mail(email):
    """Drop old Mailpit messages for a demo address so otp() can't pick up a stale code."""
    q = urllib.parse.urlencode({'query': f'to:"{email}"'})
    urllib.request.urlopen(urllib.request.Request(f'http://localhost:8025/api/v1/search?{q}', method='DELETE'))

def otp(email):
    for _ in range(20):
        q = urllib.parse.urlencode({'query': f'to:"{email}"'})
        msgs = json.load(urllib.request.urlopen(f'http://localhost:8025/api/v1/search?{q}'))['messages']
        if msgs:
            text = json.load(urllib.request.urlopen(f"http://localhost:8025/api/v1/message/{msgs[0]['ID']}"))['Text']
            m = re.search(r'\b(\d{6})\b', text)
            if m: return m.group(1)
        time.sleep(0.5)
    raise RuntimeError('no OTP for ' + email)

def demo_password():
    m = re.search(r'DEMO_PASSWORD: `([^`]+)`', open(ACCOUNTS, encoding='utf-8').read())
    return m.group(1) if m else None

def login(email):
    s, b = call('POST', '/auth/login', {'email': email, 'password': demo_password()})
    assert s == 200, (s, b); return b['accessToken']

def species_id(q):
    s, b = call('GET', '/species?' + urllib.parse.urlencode({'q': q}))
    return b[0]['id'] if s == 200 and b else None

def upload(tok, lid, path):
    bd = 'DemoBoundary'
    body = (f'--{bd}\r\nContent-Disposition: form-data; name="file"; filename="p.jpg"\r\nContent-Type: image/jpeg\r\n\r\n').encode() \
        + open(path, 'rb').read() + f'\r\n--{bd}--\r\n'.encode()
    s, b = call('POST', f'/listings/{lid}/images', raw=body, tok=tok, ctype=f'multipart/form-data; boundary={bd}')
    assert s == 200, (s, b)
