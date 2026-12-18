#!/usr/bin/env python3
"""Creates (or updates) a custom product page of the App Store listing, with its own iPhone 6.9" and
iPad 13" screenshots, then sends it to App Review. A custom product page needs no new app version:
it has its own link (…?ppid=…) to use as the destination of an ad campaign.

Usage: asc_cpp.py KEY_ID ISSUER_ID KEY_PATH BUNDLE_ID PAGE_NAME IPHONE_DIR IPAD_DIR [--submit]
Screenshots are the .png files of each folder, in name order. Without --submit the page is filled
but stays a draft. Running it again replaces the screenshots of the draft: it is safe to repeat.
"""
import base64, hashlib, json, os, sys, time, urllib.error, urllib.parse, urllib.request
from cryptography.hazmat.primitives import hashes, serialization
from cryptography.hazmat.primitives.asymmetric import ec
from cryptography.hazmat.primitives.asymmetric.utils import decode_dss_signature

key_id, issuer, key_path, bundle, page_name, iphone_dir, ipad_dir = sys.argv[1:8]
submit = '--submit' in sys.argv[8:]
API = 'https://api.appstoreconnect.apple.com'
LOCALE = 'fr-FR'
SETS = [('APP_IPHONE_67', iphone_dir), ('APP_IPAD_PRO_3GEN_129', ipad_dir)]


def b64(data):
    return base64.urlsafe_b64encode(data).rstrip(b'=').decode()


def token():
    key = serialization.load_pem_private_key(open(key_path, 'rb').read(), password=None)
    head = b64(json.dumps({'alg': 'ES256', 'kid': key_id, 'typ': 'JWT'}).encode())
    now = int(time.time())
    body = b64(json.dumps({'iss': issuer, 'iat': now, 'exp': now + 1100, 'aud': 'appstoreconnect-v1'}).encode())
    r, s = decode_dss_signature(key.sign(f'{head}.{body}'.encode(), ec.ECDSA(hashes.SHA256())))
    return f'{head}.{body}.' + b64(r.to_bytes(32, 'big') + s.to_bytes(32, 'big'))


AUTH = token()


def call(method, path, body=None):
    url = path if path.startswith('http') else API + urllib.parse.quote(path, safe='/?=&[],')
    data = json.dumps(body).encode() if body is not None else None
    req = urllib.request.Request(url, data=data, method=method,
                                 headers={'Authorization': f'Bearer {AUTH}', 'Content-Type': 'application/json'})
    try:
        with urllib.request.urlopen(req, timeout=60) as res:
            raw = res.read()
            return json.loads(raw) if raw else {}
    except urllib.error.HTTPError as err:
        errors = json.loads(err.read() or b'{}').get('errors', [])
        detail = '; '.join(f"{e.get('code')} {e.get('title')} {e.get('detail', '')}" for e in errors)
        sys.exit(f'::error::{method} {path} -> {err.code} {detail}')


apps = call('GET', f'/v1/apps?filter[bundleId]={bundle}')['data']
if not apps:
    sys.exit(f'::error::Aucune app {bundle} dans App Store Connect.')
app = apps[0]

# The page: reuse the one with this name, else create it with a first version and a fr-FR localization.
pages = call('GET', f"/v1/apps/{app['id']}/appCustomProductPages?limit=50")['data']
page = next((p for p in pages if p['attributes'].get('name') == page_name), None)
if page is None:
    page = call('POST', '/v1/appCustomProductPages', {
        'data': {'type': 'appCustomProductPages', 'attributes': {'name': page_name},
                 'relationships': {'app': {'data': {'type': 'apps', 'id': app['id']}},
                                   'appCustomProductPageVersions': {'data': [
                                       {'type': 'appCustomProductPageVersions', 'id': '${version}'}]}}},
        'included': [
            {'type': 'appCustomProductPageVersions', 'id': '${version}',
             'relationships': {'appCustomProductPageLocalizations': {'data': [
                 {'type': 'appCustomProductPageLocalizations', 'id': '${loc}'}]}}},
            {'type': 'appCustomProductPageLocalizations', 'id': '${loc}', 'attributes': {'locale': LOCALE}}]})['data']
    print(f"Page « {page_name} » créée.")
else:
    print(f"Page « {page_name} » déjà là : mise à jour.")

versions = call('GET', f"/v1/appCustomProductPages/{page['id']}/appCustomProductPageVersions")['data']
version = next((v for v in versions if v['attributes'].get('state') in
                ('PREPARE_FOR_SUBMISSION', 'REJECTED', 'DEVELOPER_REJECTED')), None)
if version is None:
    states = ', '.join(v['attributes'].get('state', '?') for v in versions)
    sys.exit(f'::error::Aucune version modifiable de la page (états : {states}). Déjà en vérification ?')
locs = call('GET', f"/v1/appCustomProductPageVersions/{version['id']}/appCustomProductPageLocalizations")['data']
loc = next((l for l in locs if l['attributes'].get('locale') == LOCALE), None)
if loc is None:
    loc = call('POST', '/v1/appCustomProductPageLocalizations', {'data': {
        'type': 'appCustomProductPageLocalizations', 'attributes': {'locale': LOCALE},
        'relationships': {'appCustomProductPageVersion': {'data': {
            'type': 'appCustomProductPageVersions', 'id': version['id']}}}}})['data']


def upload_set(display, folder):
    names = sorted(f for f in os.listdir(folder) if f.endswith('.png'))
    sets = call('GET', f"/v1/appCustomProductPageLocalizations/{loc['id']}/appScreenshotSets")['data']
    shot_set = next((s for s in sets if s['attributes'].get('screenshotDisplayType') == display), None)
    if shot_set is None:
        shot_set = call('POST', '/v1/appScreenshotSets', {'data': {
            'type': 'appScreenshotSets', 'attributes': {'screenshotDisplayType': display},
            'relationships': {'appCustomProductPageLocalization': {'data': {
                'type': 'appCustomProductPageLocalizations', 'id': loc['id']}}}}})['data']
    for old in call('GET', f"/v1/appScreenshotSets/{shot_set['id']}/appScreenshots")['data']:
        call('DELETE', f"/v1/appScreenshots/{old['id']}")
    for name in names:
        data = open(os.path.join(folder, name), 'rb').read()
        shot = call('POST', '/v1/appScreenshots', {'data': {
            'type': 'appScreenshots', 'attributes': {'fileName': name, 'fileSize': len(data)},
            'relationships': {'appScreenshotSet': {'data': {'type': 'appScreenshotSets', 'id': shot_set['id']}}}}})['data']
        for op in shot['attributes']['uploadOperations']:
            part = data[op['offset']:op['offset'] + op['length']]
            headers = {h['name']: h['value'] for h in op.get('requestHeaders', [])}
            urllib.request.urlopen(urllib.request.Request(op['url'], data=part, method=op['method'], headers=headers),
                                   timeout=120).read()
        call('PATCH', f"/v1/appScreenshots/{shot['id']}", {'data': {
            'type': 'appScreenshots', 'id': shot['id'],
            'attributes': {'uploaded': True, 'sourceFileChecksum': hashlib.md5(data).hexdigest()}}})
    for _ in range(24):
        shots = call('GET', f"/v1/appScreenshotSets/{shot_set['id']}/appScreenshots")['data']
        states = [(s['attributes'].get('assetDeliveryState') or {}).get('state') for s in shots]
        if all(st in ('COMPLETE', 'FAILED') for st in states):
            break
        time.sleep(5)
    print(f'Captures {display} : ' + ', '.join(f"{s['attributes']['fileName']} {st}" for s, st in zip(shots, states)))
    if 'FAILED' in states or len(shots) != len(names):
        sys.exit(f'::error::Une capture {display} a été refusée par Apple.')


for display, folder in SETS:
    upload_set(display, folder)

if submit:
    # Reuse a draft submission that is not sent yet, else open one.
    drafts = call('GET', f"/v1/reviewSubmissions?filter[app]={app['id']}&filter[platform]=IOS"
                         f"&filter[state]=READY_FOR_REVIEW")['data']
    sub = drafts[0] if drafts else call('POST', '/v1/reviewSubmissions', {'data': {
        'type': 'reviewSubmissions', 'attributes': {'platform': 'IOS'},
        'relationships': {'app': {'data': {'type': 'apps', 'id': app['id']}}}}})['data']
    call('POST', '/v1/reviewSubmissionItems', {'data': {
        'type': 'reviewSubmissionItems',
        'relationships': {'reviewSubmission': {'data': {'type': 'reviewSubmissions', 'id': sub['id']}},
                          'appCustomProductPageVersion': {'data': {
                              'type': 'appCustomProductPageVersions', 'id': version['id']}}}}})
    call('PATCH', f"/v1/reviewSubmissions/{sub['id']}", {'data': {
        'type': 'reviewSubmissions', 'id': sub['id'], 'attributes': {'submitted': True}}})
    print('Page envoyée en vérification à Apple.')

page = call('GET', f"/v1/appCustomProductPages/{page['id']}")['data']
print(f"Lien de la page (pour la pub) : {page['attributes'].get('url')}")
