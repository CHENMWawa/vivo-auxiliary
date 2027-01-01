"""Build the KernelSU ZIP and the two independent, signed Android applications."""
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
framework = sorted(Path('framework').glob('*.java'))
licenses = [Path('LICENSE-TWS.txt'), Path('NOTICE.txt')]


def cmd(*args):
    run(args, check=True)


def compile_java(target, *src):
    classes = build / target
    classes.mkdir()
    cmd('javac', '--release', '17', '-encoding', 'UTF-8', '-cp', android, '-d', classes, *src)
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


def application(target, name, code, label, *sources):
    work = build / (target + '-res')
    work.mkdir()
    unsigned, aligned = work / 'unsigned.apk', work / 'aligned.apk'
    apk = dist / f'{name}-{label}.apk'
    res = ['-S', 'toolkit/res'] if target == 'toolkit' else []
    cmd('aapt', 'package', '-f', '-m', '-J', work, '-M', target + '/AndroidManifest.xml', *res,
        '-S', 'app/res', '-I', env.get('RES_JAR', android), '--version-code', code,
        '--version-name', label.lstrip('v'), '-F', unsigned)
    app_dex = dex(target, *framework, *sources, *sorted(Path(target, 'src').glob('*.java')), *work.rglob('R.java'))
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
    print(apk)


checks = compile_java('tests', *shared, *framework, Path('app/src/AnimationZip.java'), Path('app/src/CpuConfig.java'),
                      Path('toolkit/src/WindowDecompiler.java'), *sorted(Path('tests').glob('*.java')))
for test in ('CpuConfigTest', 'DirectPolicyTest', 'AnimationZipTest', 'WindowPlanTest', 'DrmPlanTest'):
    cmd('java', '-cp', checks, package + '.' + test)
if env.get('TEST_SERVICES_JAR'):
    cmd('java', '-cp', checks, package + '.InstallerPatchTest', env['TEST_SERVICES_JAR'])
application('app', 'vivo_Auxiliary', prop['versionCode'], version, *shared)
application('toolkit', 'vivo_Auxiliary_Toolkit', '10200', 'v1.2.0', Path('app/src/Screen.java'), Path('app/src/ToolkitLink.java'))
payload = dex('bluetooth', *shared, *sorted(Path('bluetooth').glob('*.java'))).read_bytes()
(build / 'bluetooth.inc').write_text('alignas(4) static const unsigned char dex[] = {' +
                                     ','.join(map(str, payload)) + '};\n')
libraries = []
for abi, compiler in [('arm64-v8a', 'CXX'), ('armeabi-v7a', 'CXX32')]:
    so = build / (abi + '.so')
    cmd(env[compiler], '-std=c++17', '-Os', '-fPIC', '-shared', '-fno-exceptions', '-fno-rtti',
        '-fvisibility=hidden', '-fno-threadsafe-statics', '-nostdlib++', '-Wl,-z,defs,-z,max-page-size=16384',
        '-s', '-Ibuild', 'native/module.cpp', '-o', so)
    libraries.append(so)
iris = dex('iris', Path('iris/IrisPatch.java'))
installer = dex('installer', *sorted(Path('installer').glob('*.java')), Path('framework/InstallerPatch.java'),
                Path('framework/WindowDex.java'), Path('framework/WindowPlan.java'))
output = dist / f"{prop['id']}-{version}.zip"
with ZipFile(output, 'w') as archive:
    for path in [module / 'module.prop', *sorted(module.glob('*.sh'))]:
        put(archive, path, path.name)
    put(archive, iris, 'iris.dex')
    put(archive, installer, 'installer.dex')
    for so in libraries:
        put(archive, so, 'zygisk/' + so.name)
    for path in licenses:
        put(archive, path, path.name)
print(output)
