#!/usr/bin/env python3
"""Prints the next build number: one above the highest build already sent to Apple for the app
(any version, TestFlight or App Store), never below FLOOR. Same rule as Scripts/codemagic/testflight.sh,
so builds from GitHub and from Codemagic never collide.
Usage: asc_build_number.py KEY_ID ISSUER_ID KEY_PATH APP_ID FLOOR
"""
import base64, json, sys, time, urllib.request
from cryptography.hazmat.primitives import hashes, serialization
from cryptography.hazmat.primitives.asymmetric import ec
from cryptography.hazmat.primitives.asymmetric.utils import decode_dss_signature

key_id, issuer, key_path, app_id, floor = sys.argv[1:6]


def b64(data):
    return base64.urlsafe_b64encode(data).rstrip(b'=').decode()


key = serialization.load_pem_private_key(open(key_path, 'rb').read(), password=None)
head = b64(json.dumps({'alg': 'ES256', 'kid': key_id, 'typ': 'JWT'}).encode())
now = int(time.time())
body = b64(json.dumps({'iss': issuer, 'iat': now, 'exp': now + 600, 'aud': 'appstoreconnect-v1'}).encode())
r, s = decode_dss_signature(key.sign(f'{head}.{body}'.encode(), ec.ECDSA(hashes.SHA256())))
auth = f'{head}.{body}.' + b64(r.to_bytes(32, 'big') + s.to_bytes(32, 'big'))

highest = 0
url = f'https://api.appstoreconnect.apple.com/v1/builds?filter%5Bapp%5D={app_id}&limit=200&fields%5Bbuilds%5D=version'
while url:
    with urllib.request.urlopen(urllib.request.Request(url, headers={'Authorization': f'Bearer {auth}'}), timeout=30) as res:
        page = json.load(res)
    for build in page.get('data', []):
        version = str(build.get('attributes', {}).get('version', '')).split('.')[0]
        if version.isdigit():
            highest = max(highest, int(version))
    url = page.get('links', {}).get('next')
print(max(highest + 1, int(floor)))
