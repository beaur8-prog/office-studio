"""Package changed Android APKs and update the existing page, without runtime tests or ZIPs."""
from pathlib import Path
import datetime
import hashlib
import json
import os
import re
import shutil
import subprocess
from zoneinfo import ZoneInfo
from apk_basic_checks import verify_apk

s = Path(__file__).resolve().parent.parent
r = s.parent
source = subprocess.check_output(
    ['node', 'scripts/check-release-main.cjs'], cwd=s, text=True).strip()
lock = json.loads((s / 'android/source-lock.json').read_text())
policy = json.loads((s / 'android/distribution-policy.json').read_text())
assert policy['mode'] == 'lithos-local-attachments' and policy['publishGitHubRelease'] is False and policy['uploadAPKsToGitHub'] is False
prior = json.loads((r / 'records/previous-build.json').read_text())
before = json.loads((r / 'records/page-before.json').read_text())
cache = json.loads((r / 'records/build-cache.json').read_text())
changed = lock['changedApps']
assert changed and len(changed) == len(set(changed))
basic = lock['tests']['status'] == 'basic'
assert lock['combinedZIP'] is False
if basic:
    frontend = json.loads((r / 'records/FRONTEND-BUILDS.json').read_text())
    browsers = json.loads((r / 'records/BROWSER-CHECKS.json').read_text())
    assert {result['id'] for result in frontend} == set(changed) and all(result['passed'] for result in frontend)
    assert {result['id'] for result in browsers} == set(changed) and all(result['passed'] for result in browsers)
else:
    assert lock['tests']['executed'] is False and lock['tests']['explicitlyAuthorized'] is True
    assert lock['tests']['status'] == 'skipped'
version = lock['version']
out = s / 'release/android' / version
out.mkdir(parents=True, exist_ok=True)
env = os.environ.copy()
env['JAVA_HOME'] = cache['javaHome']
sdk = Path(cache['androidSDK']) / 'build-tools/36.0.0'


def sha(file):
    with file.open('rb') as stream:
        return hashlib.file_digest(stream, 'sha256').hexdigest()


apps = []
basic_checks = []
asset_manifests = json.loads((out / 'web-assets.json').read_text())
for app_id in changed:
    pin = lock['apps'][app_id]
    manifest = asset_manifests.get(app_id, {})
    if (pin['ref'] != 'main' or pin['sourceCommit'] != pin['upstreamCommit']
            or manifest.get('sourceRef') != 'main' or manifest.get('sourceCommit') != pin['sourceCommit']
            or manifest.get('version') != pin['version']):
        raise SystemExit(f'Prepare exact main web assets before packaging: {app_id}')

for old in prior['apps']:
    id = old['id']
    app = {**old, 'rebuilt': id in changed}
    if id in changed:
        app_source = lock['apps'][id]
        assert app_source['versionCode'] > old['versionCode']
        apk = s / 'android/app/build/outputs/apk' / id / 'release' / f'app-{id}-release.apk'
        certificate = subprocess.check_output(
            [str(sdk / 'apksigner'), 'verify', '--print-certs', str(apk)], env=env, text=True)
        assert 'certificate SHA-256 digest: ' + old['certificateSHA256'] in certificate
        manifest = subprocess.check_output([str(sdk / 'aapt2'), 'dump', 'badging', str(apk)], text=True)
        for field in [f"name='{old['applicationId']}'", f"versionName='{app_source['version']}'",
                      f"versionCode='{app_source['versionCode']}'", "minSdkVersion:'29'", "targetSdkVersion:'36'"]:
            assert field in manifest, field
        assert 'application-debuggable' not in manifest
        checks = verify_apk(apk, id, asset_manifests[id], s / 'android/app/src/main/assets/studio-host.js', sdk)
        if basic:
            basic_checks.append({'id': id, 'version': app_source['version'], 'versionCode': app_source['versionCode'],
                                 'sha256': sha(apk), 'signature': True, 'compiledManifest': True, **checks})
        filename = f"{id.title()}-Studio-{app_source['version']}-Android.apk"
        file = out / filename
        shutil.copy2(apk, file)
        app.update(version=app_source['version'], versionCode=app_source['versionCode'],
                   filename=filename, bytes=file.stat().st_size, sha256=sha(file),
                   sourceCommit=app_source['sourceCommit'], upstreamCommit=app_source['upstreamCommit'],
                   offlineAssetsVerified=True)
        (r / 'records' / (id + '-signature.txt')).write_text(certificate)
        (r / 'records' / (id + '-manifest.txt')).write_text(manifest)
    href = 'attachments/office-studio-android/' + app['filename']
    identifier = hashlib.sha256(('앱/' + href).encode()).hexdigest()[:32]
    app['downloadURL'] = before['url'] + '/download/' + identifier
    app['downloadURL'] = before['url'] + '/download/' + hashlib.sha256(('앱/attachments/office-studio-android/' + app['filename']).encode()).hexdigest()[:32]
    apps.append(app)

if basic:
    proof = {'schema': 1, 'level': 'basic', 'passed': True, 'sourceCommit': source,
             'apps': basic_checks, 'frontendChecks': frontend, 'browserChecks': browsers,
             'nativeDeviceTests': False, 'installationTested': False, 'OSPrintingTested': False}
    (out / 'BASIC-VERIFICATION.json').write_text(json.dumps(proof, ensure_ascii=False, indent=2) + '\n')
build = {
    'schema': 1, 'product': 'Office Studio', 'version': version, 'target': 'android',
    'releaseType': 'changed-apps', 'changedApps': changed, 'sourceCommit': source,
    **{key: value for key, value in lock.items() if key.startswith('native') and key.endswith('UpstreamCommit')},
    'builtAt': datetime.datetime.now(datetime.timezone.utc).isoformat(), 'apps': apps,
    'distribution': 'lithos-local-attachments', 'gitHubReleasePublished': False,
    'combinedZIP': False,
    'tests': {'status': 'basic' if basic else 'skipped', 'executed': basic, 'explicitlyAuthorized': True,
              'reason': 'Basic source/browser/APK verification requested' if basic else 'Fast publication with tests omitted per established user instruction',
              'installationTested': False, 'functionalTested': basic, 'browserUITested': basic, 'nativeDeviceTested': False},
    'checks': {'signature': True, 'compiledManifest': True, 'offlineAssets': True, 'launcherIcons': True, 'printBridgeClasses': True, 'basicVerification': basic, 'nativeDeviceTests': False},
    'physicalDeviceTested': False,
}
(out / 'BUILD-android.json').write_text(json.dumps(build, ensure_ascii=False, indent=2) + '\n')
(out / 'SHA256SUMS-android.txt').write_text(
    ''.join(a['sha256'] + '  ' + a['filename'] + '\n' for a in apps) +
    sha(out / 'BUILD-android.json') + '  BUILD-android.json\n' +
    (sha(out / 'BASIC-VERIFICATION.json') + '  BASIC-VERIFICATION.json\n' if basic else ''))

changes = {
    'sheet': '공통 확대·축소와 네이티브 트랙패드 핀치·Ctrl-wheel, 기존 인쇄·PDF 저장 유지',
    'slide': '최신 main으로 재빌드하고 파일 열기·저장, 개체 메뉴·인쇄·PDF 저장 유지',
    'word': '최신 HWP·DOCX 가져오기·저장, 표·열·페이지 배치와 문서 보존 개선 및 기존 Android 기능 유지',
}
day = datetime.datetime.now(ZoneInfo('Asia/Seoul')).strftime('%Y년 %m월 %d일')
summary = ', '.join(a['name'] + ' **' + a['version'] + '**' for a in apps if a['rebuilt'])
unchanged = [a for a in apps if not a['rebuilt']]
body = before['content']
body, count = re.subn(r'\*\*Office Studio Android [^\n]*\*\*',
                     f'**Office Studio Android {version} · {day} · 변경 앱 업데이트**', body, count=1)
assert count == 1
body, count = re.subn(r'^(?:Sheet|Slide|Word) Studio[^\n]*로 갱신했습니다\.[^\n]*$',
                     summary + '로 갱신했습니다.' + (' ' + ', '.join(a['name'] + ' **' + a['version'] + '**' for a in unchanged) + '은 기존 파일을 그대로 제공합니다.' if unchanged else ''),
                     body, count=1, flags=re.M)
assert count == 1
lines = body.splitlines()
for a in apps:
    if not a['rebuilt']:
        continue
    matches = 0
    for i, line in enumerate(lines):
        if line.startswith('| ![' + a['name'] + ' 아이콘]'):
            parts = line.split('|')
            parts[2] = f" **{a['name']} {a['version']}** "
            parts[3] = f" [APK 바로 받기]({a['downloadURL']}) "
            parts[4] = f" {a['bytes'] / 1024 / 1024:.1f} MiB "
            lines[i] = '|'.join(parts)
            matches += 1
    assert matches == 1
body = '\n'.join(lines) + '\n'
for file in ('BUILD-android.json', 'SHA256SUMS-android.txt'):
    body = body.replace('android-v' + prior['version'] + '/' + file, 'android-v' + version + '/' + file)
body = re.sub(r'\s*·\s*\[GitHub 릴리스\]\([^)]*\)', '', body)
body = body.replace('설치 파일은 GitHub에서도 받을 수 있습니다.', 'APK는 이 페이지의 로컬 첨부 파일로 제공합니다.')
for a in apps:
    if a['rebuilt']:
        old = next(x for x in prior['apps'] if x['id'] == a['id'])
        body = body.replace(old['sha256'] + '  ' + old['filename'], a['sha256'] + '  ' + a['filename'])
usage_updates = {
    'sheet': '공통 확대·축소와 Android 네이티브 트랙패드 핀치·Ctrl-wheel 개선을 포함하며, 현재 시트·선택 영역 인쇄·PDF 저장도 유지합니다.',
    'slide': '최신 main으로 재빌드하고 기존 네이티브 파일 열기·저장, 개체 메뉴·접이식 발표 도구·인쇄·PDF 저장을 유지합니다.',
    'word': '최신 HWP·DOCX 가져오기·저장과 표·페이지 배치 개선을 포함하며, 기존 Android 보기·편집·인쇄·PDF 저장을 유지합니다.',
}
for a in apps:
    if a['rebuilt']:
        prefix = '- **' + a['name'] + ':**'
        lines = body.splitlines()
        for i, line in enumerate(lines):
            if line.startswith(prefix):
                lines[i], count = re.subn(r'\d+\.\d+\.\d+에는[^.\n]*\.', a['version'] + '에는 ' + usage_updates[a['id']], line, count=1)
                assert count == 1, a['id']
        body = '\n'.join(lines) + '\n'
start = body.index('## 7. 이번 배포의 확인 범위')
end = body.index('이 문서는 리토스의 읽기 전용 공유 페이지입니다.', start)
details = '\n'.join(f"- **{a['name']} {a['version']}**: {changes[a['id']]} · versionCode {a['versionCode']}"
                    for a in apps if a['rebuilt'])
verification_text = ('관련 단위 검사와 Android 화면 브라우저 회귀, 빌드·서명·앱 ID·버전·오프라인 웹 자산·아이콘·인쇄 클래스 기본 검증을 통과했습니다. 실기기 설치·Android OS 인쇄 검사는 수행하지 않았습니다.' if basic else '추가 설치·실행·기능 테스트를 생략하고 빌드·서명·앱 ID·버전·SHA-256을 확인했습니다.')
proof_link = '[이번 기본 검증 기록](attachments/office-studio-android/' + version + '/BASIC-VERIFICATION.json)\n\n' if basic else ''
body = body[:start] + f"""## 7. 이번 배포의 확인 범위

**{verification_text}**

{details}

{proof_link}기존 앱 ID·서명 키를 유지하고 versionCode를 올렸습니다. 통합 ZIP은 제공하지 않습니다. 위 1.0.0 검증 기록은 이전 배포 당시 결과입니다.

""" + body[end:]
assert body.split('# 오피스 스튜디오 Android')[0] == before['content'].split('# 오피스 스튜디오 Android')[0]
assert '-APKs.zip' not in body
for a in apps:
    assert a['downloadURL'] in body or 'attachments/office-studio-android/' + a['filename'] in body
previous_publication = json.loads((s / 'publication/android/PUBLISHED.json').read_text())
if (previous_publication['version'] != prior['version']
        or previous_publication['url'] != before['url']
        or previous_publication['contentSHA256'] != before['contentSHA256']):
    raise SystemExit('Refresh the previous Android publication record on main before packaging.')
(out / 'downloads-ready.md').write_text(body)
commits = '\n'.join(f"- {a['name']} {a['version']}: 최신 소스 `{a['upstreamCommit']}`, 배포 소스 `{a['sourceCommit']}`"
                    for a in apps if a['rebuilt'])
(out / 'release-notes.md').write_text(f'''Office Studio Android {version} — 변경 앱 갱신

{details}

{commits}

기존 앱 ID·정식 서명 키를 유지하고 versionCode를 올렸습니다. {verification_text} 통합 ZIP은 생성하지 않습니다. Windows latest·Mac 업데이트 피드와 배포 페이지는 유지합니다.

[Android 다운로드 페이지]({before['url']})
''')
print(json.dumps({'version': version, 'sourceCommit': source,
                  'apps': [{k: a[k] for k in ('id', 'version', 'versionCode', 'bytes', 'sha256')} for a in apps],
                  'testsExecuted': basic, 'validation': 'basic' if basic else 'signature-only', 'combinedZIP': False}, ensure_ascii=False, indent=2))
