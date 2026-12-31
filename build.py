"""Build the paired Android manager and KernelSU ZIP. No installed module required."""
import os
from pathlib import Path
from shutil import copyfileobj, rmtree
from subprocess import run
from zipfile import ZIP_DEFLATED, ZipFile, ZipInfo

os.chdir(Path(__file__).resolve().parent)
env = os.environ
module = Path('module')
prop = dict(line.split('=', 1) for line in (module / 'module.prop').read_text().splitlines() if '=' in line)
version = prop['version']
dist = Path('dist')
dist.mkdir(exist_ok=True)
build = Path('build')
if build.exists():
    rmtree(build)
build.mkdir()
android = env['ANDROID_JAR']
signer = ['java', '-jar', env['APK_SIGNER']]
package = 'io.github.chenmwawa.vivoauxiliary'
shared = sorted(Path('shared').glob('*.java'))


def cmd(*args):
    run(args, check=True)


def compile_java(target, *src):
    classes = build / target
    classes.mkdir()
    cmd('javac', '--release', '17', '-encoding', 'UTF-8', '-cp', android, '-d', classes, *shared, *src)
    return classes


def dex(target, *src):
    classes = compile_java(target, *src)
    out = build / (target + '-dex')
    out.mkdir()
    cmd('java', '-cp', env['D8_JAR'], 'com.android.tools.r8.D8', '--release', '--min-api', '34',
        '--lib', android, '--output', out, *sorted(classes.rglob('*.class')))
    return out / 'classes.dex'


def put(archive, path, name):
    entry = ZipInfo(name)
    entry.external_attr = 0o100644 << 16
    entry.compress_type = ZIP_DEFLATED
    with path.open('rb') as src, archive.open(entry, 'w') as dst:
        copyfileobj(src, dst)


checks = compile_java('tests', Path('app/src/AnimationZip.java'), *Path('tests').glob('*.java'))
for test in ('DirectPolicyTest', 'AnimationZipTest'):
    cmd('java', '-cp', checks, package + '.' + test)
licenses = [Path('LICENSE-TWS.txt'), Path('NOTICE.txt')]
unsigned = build / 'unsigned.apk'
aligned = build / 'aligned.apk'
apk = dist / f'vivo_Auxiliary-{version}.apk'
cmd('aapt', 'package', '-f', '-m', '-J', build, '-M', 'app/AndroidManifest.xml', '-S', 'app/res',
    '-I', env.get('RES_JAR', android), '--version-code', prop['versionCode'],
    '--version-name', version.lstrip('v'), '-F', unsigned)
app_dex = dex('app', *sorted(Path('app/src').glob('*.java')), *build.rglob('R.java'))
with ZipFile(unsigned, 'a') as archive:
    archive.writestr(ZipInfo('classes.dex'), app_dex.read_bytes())
    for path in licenses:
        put(archive, path, 'assets/' + path.name)
cmd('zipalign', '-f', '4', unsigned, aligned)
cmd(*signer, 'sign', '--ks', env['APK_KEYSTORE'], '--ks-pass', 'file:' + env['APK_PASS_FILE'],
    '--v1-signing-enabled', 'false', '--v2-signing-enabled', 'true', '--v3-signing-enabled', 'true',
    '--v4-signing-enabled', 'false', '--out', apk, aligned)
cmd(*signer, 'verify', '--verbose', '--print-certs', apk)
cmd('zipalign', '-c', '4', apk)

payload = dex('bluetooth', *sorted(Path('bluetooth').glob('*.java'))).read_bytes()
(build / 'bluetooth.inc').write_text('alignas(4) static const unsigned char dex[] = {' +
                                     ','.join(map(str, payload)) + '};\n')
so = build / 'arm64-v8a.so'
cmd(env['CXX'], '-std=c++17', '-Os', '-fPIC', '-shared', '-fno-exceptions', '-fno-rtti',
    '-fvisibility=hidden', '-fno-threadsafe-statics', '-nostdlib++', '-Wl,-z,defs,-z,max-page-size=16384',
    '-s', '-Ibuild', 'native/module.cpp', '-o', so)
output = dist / f"{prop['id']}-{version}.zip"
with ZipFile(output, 'w') as archive:
    for path in [module / 'module.prop', *sorted(module.glob('*.sh'))]:
        put(archive, path, path.name)
    put(archive, so, 'zygisk/arm64-v8a.so')
    for path in licenses:
        put(archive, path, path.name)
print(apk, output, sep='\n')
