# -*- coding: utf-8 -*-
"""构建 AdPurge v2.4.0（Modern Xposed API 102）：
规则生成 → libxposed stub → ecj → D8 → aapt2 → v2 签名 → 强校验。

关键：产物不含任何 legacy 标记（assets/xposed_init 与 4 个 xposed* meta-data 全部移除），
改用 META-INF/xposed/{java_init.list,module.prop,scope.list} 三件套。
libxposed API 由框架运行时提供，stub 只进 classpath，绝不进 dex。
"""
import io, os, json, shutil, struct, subprocess, sys, zipfile, hashlib
from PIL import Image, ImageDraw, ImageFont

sys.path.insert(0, '/data/workspace/neo8')  # 命令行工具链（见 README）
from build_v2 import build_zip, make_v2_block
from axml_inject import Axml, find_subtree

ROOT = os.path.dirname(os.path.abspath(__file__))
TOOLS = '/data/workspace/neo8/tools'
OUT = os.path.join(os.path.dirname(ROOT), 'dist', 'AdPurge_v2.4.0_Modern_API102.apk')
PKG = 'io.github.lyu323.adpurge'
ENTRY = PKG + '.ModernEntry'
LINKRES = os.path.join(ROOT, 'link', 'res')
MANIFEST = os.path.join(ROOT, 'link', 'AndroidManifest.xml')
SRC = os.path.join(ROOT, 'src')
STUB2 = os.path.join(ROOT, 'stub2')
CLASSES = os.path.join(ROOT, 'classes')
STUB_CLASSES = os.path.join(ROOT, 'stub_classes')
DEXDIR = os.path.join(ROOT, 'dex')
FLATA = os.path.join(ROOT, 'compiled.zip')
BASE = os.path.join(ROOT, 'base.apk')
STUB_JAR = os.path.join(ROOT, 'libxposed_api_stub.jar')
RULES = os.path.join(ROOT, 'assets', 'rules.json')
FONTPATH = '/usr/share/fonts/truetype/wqy/wqy-microhei.ttc'

MODULE_PROP = ("minApiVersion=101\n"
               "targetApiVersion=102\n"
               "staticScope=false\n"
               "exceptionMode=protective\n"
               "autoHotReload=false\n")


def run(cmd):
    print('+', ' '.join(cmd[:5]) + (' ...' if len(cmd) > 5 else ''))
    subprocess.check_call(cmd)


def icon(px):
    im = Image.new('RGBA', (px, px), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    for y in range(px):
        t = y / float(px)
        d.line((0, y, px, y), fill=(int(12 + 24 * t), int(16 + 26 * t), int(52 + 70 * t), 255))
    mask = Image.new('L', (px, px), 0)
    ImageDraw.Draw(mask).rounded_rectangle((0, 0, px - 1, px - 1), radius=int(px * 0.22), fill=255)
    im.putalpha(mask)
    m = int(px * 0.20)
    d.rounded_rectangle((m, m, px - m, px - m), radius=int(px * 0.08),
                        outline=(110, 240, 210, 245), width=max(2, int(px * 0.022)))
    d.line((int(px * 0.26), int(px * 0.74), int(px * 0.74), int(px * 0.26)),
           fill=(255, 110, 140, 240), width=max(3, int(px * 0.055)))
    try: font = ImageFont.truetype(FONTPATH, int(px * 0.26))
    except Exception: font = ImageFont.load_default()
    d.text((px / 2, px * 0.70), '净', font=font, fill=(235, 250, 245, 255), anchor='mm')
    return im


def prepare_res():
    os.makedirs(LINKRES, exist_ok=True)
    for name in os.listdir(LINKRES):
        x = os.path.join(LINKRES, name)
        shutil.rmtree(x, ignore_errors=True) if os.path.isdir(x) else os.remove(x)
    for name, px in {'mdpi': 48, 'hdpi': 72, 'xhdpi': 96, 'xxhdpi': 144, 'xxxhdpi': 192}.items():
        f = os.path.join(LINKRES, 'mipmap-' + name)
        os.makedirs(f, exist_ok=True)
        for n in ('ic_launcher.png', 'ic_launcher_round.png', 'ic_launcher_foreground.png'):
            icon(px).save(os.path.join(f, n))
    ad = os.path.join(LINKRES, 'mipmap-anydpi-v26')
    os.makedirs(ad, exist_ok=True)
    a = ('<?xml version="1.0" encoding="utf-8"?>\n'
         '<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n'
         '    <background android:drawable="@color/ic_launcher_background" />\n'
         '    <foreground android:drawable="@mipmap/ic_launcher_foreground" />\n'
         '    <monochrome android:drawable="@mipmap/ic_launcher_foreground" />\n'
         '</adaptive-icon>\n')
    for n in ('ic_launcher.xml', 'ic_launcher_round.xml'):
        open(os.path.join(ad, n), 'w', encoding='utf-8').write(a)
    v = os.path.join(LINKRES, 'values')
    os.makedirs(v, exist_ok=True)
    open(os.path.join(v, 'colors.xml'), 'w', encoding='utf-8').write(
        '<?xml version="1.0" encoding="utf-8"?>\n<resources>\n'
        '  <color name="ic_launcher_background">#FF101634</color>\n''  <color name="app_accent">#FF28C7A8</color>\n</resources>\n')
    open(os.path.join(v, 'strings.xml'), 'w', encoding='utf-8').write(
        '<?xml version="1.0" encoding="utf-8"?>\n<resources>\n'
        '  <string name="app_name">净广 AdPurge</string>\n'
        '  <string name="module_description">通用去广告模块（Modern Xposed API 102）：'
        '九层拦截 + 206 组 SDK 规则 + 385 条广告域名 + 585 个推荐应用，'
        '规则随包开源，卡片式主题 UI，远程偏好逐层可关</string>\n'
        '</resources>\n')
    open(os.path.join(v, 'styles.xml'), 'w', encoding='utf-8').write(
        '<?xml version="1.0" encoding="utf-8"?>\n<resources>\n'
        '  <style name="AppTheme" parent="@android:style/Theme.Material.Light.NoActionBar">\n'
        '    <item name="android:windowNoTitle">true</item>\n'
        '    <item name="android:windowBackground">@color/ic_launcher_background</item>\n'
        '    <item name="android:statusBarColor">@color/ic_launcher_background</item>\n'
        '    <item name="android:colorAccent">@color/app_accent</item>\n'
        '  </style>\n</resources>\n')
    print('resources generated (5 densities + adaptive + theme + android:description)')


def write_manifest():
    os.makedirs(os.path.dirname(MANIFEST), exist_ok=True)
    open(MANIFEST, 'w', encoding='utf-8').write('''<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android"
    package="io.github.lyu323.adpurge"
    android:versionCode="2400"
    android:versionName="2.4.0">

    <uses-sdk android:minSdkVersion="24" android:targetSdkVersion="34" />
    <uses-permission android:name="android.permission.QUERY_ALL_PACKAGES" />

    <!-- Modern Xposed API 102 模块：无任何 xposed* meta-data，也不再有 assets/xposed_init -->
    <application
        android:name=".App"
        android:label="@string/app_name"
        android:description="@string/module_description"
        android:icon="@mipmap/ic_launcher"
        android:roundIcon="@mipmap/ic_launcher_round"
        android:allowBackup="false"
        android:theme="@style/AppTheme">

        <provider
            android:name="io.github.libxposed.service.XposedProvider"
            android:authorities="io.github.lyu323.adpurge.XposedService"
            android:directBootAware="true"
            android:exported="true" />

        <activity
            android:name=".SettingsActivity"
            android:exported="true"
            android:configChanges="keyboard|keyboardHidden|orientation|screenSize">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>
    </application>
</manifest>
''')
    print('manifest written (modern: android:description + service provider, zero legacy meta-data)')


def generate():
    run([sys.executable, os.path.join(ROOT, 'gen_rules.py')])
    d = json.load(open(RULES, encoding='utf-8'))
    pkgs = list(dict.fromkeys(d['scope_packages']))
    assert len(pkgs) >= 400 and all('.' in p and ' ' not in p for p in pkgs)
    return {
        'META-INF/xposed/java_init.list': (ENTRY + '\n').encode(),
        'META-INF/xposed/module.prop': MODULE_PROP.encode(),
        'META-INF/xposed/scope.list': ('\n'.join(pkgs) + '\n').encode(),
    }, len(pkgs)


def compile_apk():
    for d in (CLASSES, STUB_CLASSES, DEXDIR):
        shutil.rmtree(d, ignore_errors=True)
        os.makedirs(d)
    for p in (FLATA, STUB_JAR):
        if os.path.exists(p): os.remove(p)

    stub_srcs = [os.path.join(dp, f) for dp, dn, fn in os.walk(STUB2)
                 for f in fn if f.endswith('.java')]
    run(['java', '-jar', os.path.join(TOOLS, 'ecj.jar'), '-source', '1.8', '-target', '1.8',
         '-encoding', 'UTF-8', '-nowarn', '-proc:none',
         '-cp', os.path.join(TOOLS, 'android-all.jar'), '-d', STUB_CLASSES] + stub_srcs)
    with zipfile.ZipFile(STUB_JAR, 'w', zipfile.ZIP_DEFLATED) as z:
        for dp, dn, fn in os.walk(STUB_CLASSES):
            for f in fn:
                p = os.path.join(dp, f)
                z.write(p, os.path.relpath(p, STUB_CLASSES))
    print('libxposed API 102 stub jar:', os.path.getsize(STUB_JAR), 'bytes (compileOnly)')

    run([os.path.join(TOOLS, 'aapt2'), 'compile', '--dir', LINKRES, '-o', FLATA])
    if os.path.exists(BASE): os.remove(BASE)
    run([os.path.join(TOOLS, 'aapt2'), 'link', '-o', BASE, '-I', os.path.join(TOOLS, 'android-all.jar'),
         '--manifest', MANIFEST, '--min-sdk-version', '24', '--target-sdk-version', '34', FLATA])

    srcs = sorted(os.path.join(dp, f) for dp, dn, fn in os.walk(SRC)
                  for f in fn if f.endswith('.java'))
    print('sources:', len(srcs))
    run(['java', '-jar', os.path.join(TOOLS, 'ecj.jar'), '-source', '1.8', '-target', '1.8',
         '-encoding', 'UTF-8', '-nowarn', '-proc:none',
         '-cp', os.path.join(TOOLS, 'android-all.jar') + ':' + STUB_JAR, '-d', CLASSES] + srcs)
    inputs = [os.path.join(dp, f) for dp, dn, fn in os.walk(CLASSES)
              for f in fn if f.endswith('.class')]
    assert not any('de/robv' in p or 'io/github/libxposed/api/' in p or
                   'androidx/annotation/' in p for p in inputs)
    print('module classes:', len(inputs))
    run(['java', '-cp', os.path.join(TOOLS, 'r8.jar'), 'com.android.tools.r8.D8',
         '--lib', os.path.join(TOOLS, 'android-all.jar'), '--classpath', STUB_JAR,
         '--min-api', '24', '--output', DEXDIR] + inputs)
    return open(os.path.join(DEXDIR, 'classes.dex'), 'rb').read()


def dex_classes(d):
    ssz, soff = struct.unpack_from('<II', d, 0x38)
    tsz, toff = struct.unpack_from('<II', d, 0x40)
    csz, coff = struct.unpack_from('<II', d, 0x60)
    sids = struct.unpack_from('<%dI' % ssz, d, soff)
    tids = struct.unpack_from('<%dI' % tsz, d, toff)
    out = []
    for i in range(csz):
        ci = struct.unpack_from('<I', d, coff + i * 32)[0]
        q = sids[tids[ci]]
        while d[q] & 0x80: q += 1
        e = d.find(b'\0', q + 1)
        out.append(d[q + 1:e].decode(errors='replace'))
    return out


def sign_and_verify(dex, meta, nscope):
    src = zipfile.ZipFile(BASE)
    add = {'classes.dex': (dex, zipfile.ZIP_STORED),
           'assets/rules.json': (open(RULES, 'rb').read(), zipfile.ZIP_DEFLATED)}
    for k, v in meta.items(): add[k] = (v, zipfile.ZIP_DEFLATED)
    entries, cd, eocd, cd_start = build_zip(src, {}, add)
    block, cert_der = make_v2_block(cd_start, entries, cd, eocd)
    eo = bytearray(eocd)
    struct.pack_into('<I', eo, 16, cd_start + len(block))
    apk = entries + block + cd + bytes(eo)
    open(OUT, 'wb').write(apk)
    print('\noutput:', OUT, '\nsize:', len(apk), 'sha256:', hashlib.sha256(apk).hexdigest())
    print('signer cert sha256:', hashlib.sha256(cert_der).hexdigest()[:24])

    z = zipfile.ZipFile(io.BytesIO(apk))
    assert z.testzip() is None and z.read('classes.dex') == dex
    assert z.read('assets/rules.json') == open(RULES, 'rb').read()
    assert b'APK Sig Block 42' in apk
    for i in z.infolist():
        if i.compress_type == zipfile.ZIP_STORED:
            off = i.header_offset + 30 + len(i.filename.encode()) + len(i.extra)
            assert off % 4 == 0, (i.filename, off)

    # ===== Modern 三件套 =====
    for k, v in meta.items():
        assert z.read(k) == v, k
    assert z.read('META-INF/xposed/java_init.list').decode().strip() == ENTRY
    prop = dict(x.split('=', 1) for x in z.read('META-INF/xposed/module.prop')
                .decode().strip().splitlines())
    assert prop['minApiVersion'] == '101' and prop['targetApiVersion'] == '102'
    assert prop['staticScope'] == 'false' and prop['exceptionMode'] == 'protective'
    scope = z.read('META-INF/xposed/scope.list').decode().strip().splitlines()
    assert len(scope) == nscope == len(set(scope)) and len(scope) >= 400
    assert PKG in scope
    print('modern meta: min=101 target=102 staticScope=false | scope.list =', len(scope), 'apps')

    # ===== 必须彻底没有 legacy 标记（这就是用户截图里的黄色警告来源）=====
    names = z.namelist()
    assert 'assets/xposed_init' not in names, 'legacy xposed_init still present'
    mf = z.read('AndroidManifest.xml')
    a = Axml(mf)
    ns = a.nodes()
    metas, providers, launchers, pkg, desc = [], [], [], None, False
    attrs = set()
    for i, x in enumerate(ns):
        if x['kind'] != 'START': continue
        for at in x['attrs']:
            try: attrs.add(a.s(at['name']))
            except (KeyError, IndexError, TypeError): pass
        if x['sname'] == 'manifest':
            for at in x['attrs']:
                if a.s(at['name']) == 'package': pkg = a.s(at['raw'])
                if a.s(at['name']) == 'versionCode': assert at['data'] == 2400
        if x['sname'] == 'application':
            for at in x['attrs']:
                if a.s(at['name']) == 'description': desc = True
        if x['sname'] == 'meta-data':
            for at in x['attrs']:
                if a.s(at['name']) == 'name': metas.append(a.s(at['raw']))
        if x['sname'] == 'provider':
            for at in x['attrs']:
                if a.s(at['name']) == 'name': providers.append(a.s(at['raw']))
        if x['sname'] == 'activity':
            e = find_subtree(ns, i)
            vals = [a.s(at['raw']) for k in ns[i:e + 1] for at in k['attrs']
                    if k['sname'] in ('action', 'category') and a.s(at['name']) == 'name']
            if 'android.intent.action.MAIN' in vals and 'android.intent.category.LAUNCHER' in vals:
                launchers.append([a.s(at['raw']) for at in x['attrs'] if a.s(at['name']) == 'name'][0])
    legacy = [m for m in metas if m.startswith('xposed')]
    print('package:', pkg, '| meta-data:', metas, '| providers:', providers, '| launchers:', launchers)
    print('attrs:', len(attrs), '| directBootAware:', 'directBootAware' in attrs)
    assert pkg == PKG and desc and len(launchers) == 1
    assert launchers[0].endswith('SettingsActivity')
    assert not legacy, 'legacy xposed meta-data present: %s' % legacy
    assert 'io.github.libxposed.service.XposedProvider' in providers
    assert 'directBootAware' in attrs, 'XposedService provider must be directBootAware'
    assert not any(n.lower().startswith('xposed') for n in attrs), 'legacy xposed attr in manifest'
    print('ZERO legacy marks  ✔  (no xposed_init / no xposed* meta-data)')

    cls = dex_classes(dex)
    bad = [c for c in cls if c.startswith('Lde/robv/') or c.startswith('Lio/github/libxposed/api/')
           or c.startswith('Landroidx/annotation/')]
    assert not bad, 'API stub leaked into dex: %s' % bad
    print('dex classes:', len(cls), '| stub class_defs:', bad)
    for name in ('ModernEntry', 'Cfg', 'AdLog', 'Matcher', 'Rules', 'HookKit',
                 'SdkBlocker', 'ViewBlocker', 'NetBlocker', 'SplashHelper',
                 'ShakeBlocker', 'DialogBlocker', 'FeedBlocker', 'InAppBlocker',
                 'FallbackCfg', 'LocalCfg', 'FrameworkInfo', 'AntiDetect', 'Ui', 'SettingsActivity', 'App'):
        assert ('Lio/github/lyu323/adpurge/%s;' % name) in cls, name
    for k in (b'install begin pkg=', b'install done pkg=', b'[AdPurge] ',
              b'getRemotePreferences', b'updateRemotePreferences', b'config',
              b'GetConfig', b'enable_inapp', b'enable_data', b'enable_privacy',
              b'safe_mode', b'SafeHooker', b'guard ', b'tt_splash_skip_btn', b'com.luna.music',
              b'enable_antidetect', b'antidetect_all', b'antidetect ', b'THROW_CNF',
              b'ui_theme', b'ui_accent', b'ui_anim', b'custom_domains', b'AdPurgeCfg/1', b'preset',
              b'app-specific ', b'XposedProvider: binder received',
              b'api-access.pangolin-sdk-toutiao.com',
              b'com.bytedance.sdk.openadsdk.TTAdSdk', b'META-INF/xposed'):
        assert k in dex, k
    print('feature strings / all 21 own classes: present  ✔')
    print('\nALL CHECKS OK')


if __name__ == '__main__':
    meta, nscope = generate()
    prepare_res()
    write_manifest()
    sign_and_verify(compile_apk(), meta, nscope)
