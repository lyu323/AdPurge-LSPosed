# -*- coding: utf-8 -*-
"""构建 AdPurge LSPosed 模块 APK：规则生成 → stub → ecj → D8 → aapt2 → v2 签名 → 强校验。

Xposed API 由框架运行时提供，stub 只进 classpath，绝不进 dex。
"""
import io, os, shutil, struct, subprocess, sys, zipfile, hashlib
from PIL import Image, ImageDraw, ImageFont

sys.path.insert(0, '/data/workspace/neo8')  # 命令行工具链（见 README）
from build_v2 import build_zip, make_v2_block
from axml_inject import Axml, find_subtree

ROOT = os.path.dirname(os.path.abspath(__file__))
TOOLS = '/data/workspace/neo8/tools'
OUT = os.path.join(os.path.dirname(ROOT), 'dist', 'AdPurge_v1.0.0_LSPosed模块.apk')
PKG = 'io.github.lyu323.adpurge'
ENTRY = PKG + '.MainHook'
LINKRES = os.path.join(ROOT, 'link', 'res')
MANIFEST = os.path.join(ROOT, 'link', 'AndroidManifest.xml')
SRC = os.path.join(ROOT, 'src')
STUB = os.path.join(ROOT, 'stub')
CLASSES = os.path.join(ROOT, 'classes')
STUB_CLASSES = os.path.join(ROOT, 'stub_classes')
DEXDIR = os.path.join(ROOT, 'dex')
FLATA = os.path.join(ROOT, 'compiled.zip')
BASE = os.path.join(ROOT, 'base.apk')
STUB_JAR = os.path.join(ROOT, 'xposed_api_stub.jar')
XPOSED_INIT = os.path.join(ROOT, 'assets', 'xposed_init')
RULES = os.path.join(ROOT, 'assets', 'rules.json')
FONTPATH = '/usr/share/fonts/truetype/wqy/wqy-microhei.ttc'

SCOPE = [
    'io.github.lyu323.adpurge',   # 模块自身：用于检测激活状态
    'com.tencent.mm', 'com.tencent.mobileqq', 'com.ss.android.ugc.aweme',
    'com.smile.gifmaker', 'com.kuaishou.nebula', 'tv.danmaku.bili',
    'com.zhihu.android', 'com.sina.weibo', 'com.coolapk.market',
    'com.netease.cloudmusic', 'com.tencent.qqlive', 'com.qiyi.video',
    'com.youku.phone', 'com.xingin.xhs', 'com.baidu.searchbox',
    'com.autonavi.minimap', 'cn.wps.moffice_eng', 'com.sohu.inputmethod.sogou',
    'com.netease.newsreader.activity', 'com.tencent.news', 'com.ximalaya.ting.android',
    'com.douban.frodo', 'com.hupu.games', 'com.taptap', 'com.jingdong.app.mall',
    'com.taobao.taobao', 'com.eg.android.AlipayGphone', 'com.baidu.BaiduMap',
    'com.tencent.qqmusic', 'com.mt.mtxx.mtxx', 'com.ss.android.article.news',
    'com.netease.news', 'com.qihoo.smart', 'com.cqcsy.ifvod',
    'cn.wenyu.bodian', 'com.xingin.xhs', 'com.zhihu.android'
]


def run(cmd):
    print('+', ' '.join(cmd[:5]) + (' ...' if len(cmd) > 5 else ''))
    subprocess.check_call(cmd)


def icon(px):
    im = Image.new('RGBA', (px, px), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    for y in range(px):
        t = y / float(px)
        d.line((0, y, px, y), fill=(int(18 + 20 * t), int(22 + 26 * t), int(46 + 62 * t), 255))
    mask = Image.new('L', (px, px), 0)
    ImageDraw.Draw(mask).rounded_rectangle((0, 0, px - 1, px - 1), radius=int(px * 0.22), fill=255)
    im.putalpha(mask)
    m = int(px * 0.22)
    d.rounded_rectangle((m, m, px - m, px - m), radius=int(px * 0.08),
                        outline=(120, 235, 180, 245), width=max(2, int(px * 0.022)))
    # 禁止斜杠
    d.line((int(px * 0.26), int(px * 0.74), int(px * 0.74), int(px * 0.26)),
           fill=(255, 120, 120, 240), width=max(3, int(px * 0.055)))
    try:
        font = ImageFont.truetype(FONTPATH, int(px * 0.26))
    except Exception:
        font = ImageFont.load_default()
    d.text((px / 2, px * 0.68), '净', font=font, fill=(235, 250, 245, 255), anchor='mm')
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
    a = '''<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@color/ic_launcher_background" />
    <foreground android:drawable="@mipmap/ic_launcher_foreground" />
    <monochrome android:drawable="@mipmap/ic_launcher_foreground" />
</adaptive-icon>
'''
    for n in ('ic_launcher.xml', 'ic_launcher_round.xml'):
        open(os.path.join(ad, n), 'w', encoding='utf-8').write(a)
    v = os.path.join(LINKRES, 'values')
    os.makedirs(v, exist_ok=True)
    open(os.path.join(v, 'colors.xml'), 'w', encoding='utf-8').write(
        '<?xml version="1.0" encoding="utf-8"?>\n<resources>\n'
        '  <color name="ic_launcher_background">#FF161E3C</color>\n</resources>\n')
    open(os.path.join(v, 'strings.xml'), 'w', encoding='utf-8').write(
        '<?xml version="1.0" encoding="utf-8"?>\n<resources>\n'
        '  <string name="app_name">净广 AdPurge</string>\n'
        '  <string name="xposed_desc">通用 LSPosed 去广告模块：广告 SDK 入口 / 广告视图 / '
        '广告域名 / 开屏跳过 / 摇一摇五层拦截，按应用黑白名单生效，规则开源可维护</string>\n'
        '</resources>\n')
    items = ''.join('    <item>%s</item>\n' % p for p in dict.fromkeys(SCOPE))
    open(os.path.join(v, 'arrays.xml'), 'w', encoding='utf-8').write(
        '<?xml version="1.0" encoding="utf-8"?>\n<resources>\n'
        '  <string-array name="xposedscope" translatable="false">\n' +
        items + '  </string-array>\n</resources>\n')
    print('resources generated: 5 densities + adaptive + %d scope entries' % len(dict.fromkeys(SCOPE)))


def write_manifest():
    os.makedirs(os.path.dirname(MANIFEST), exist_ok=True)
    open(MANIFEST, 'w', encoding='utf-8').write('''<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android"
    package="io.github.lyu323.adpurge"
    android:versionCode="1000"
    android:versionName="1.0.0">

    <uses-sdk android:minSdkVersion="24" android:targetSdkVersion="34" />
    <uses-permission android:name="android.permission.QUERY_ALL_PACKAGES" />

    <application
        android:label="@string/app_name"
        android:icon="@mipmap/ic_launcher"
        android:roundIcon="@mipmap/ic_launcher_round"
        android:allowBackup="false"
        android:theme="@android:style/Theme.Material.Light">

        <meta-data android:name="xposedmodule" android:value="true" />
        <meta-data android:name="xposeddescription" android:value="@string/xposed_desc" />
        <meta-data android:name="xposedminversion" android:value="93" />
        <meta-data android:name="xposedsharedprefs" android:value="true" />
        <meta-data android:name="xposedscope" android:resource="@array/xposedscope" />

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
    print('manifest written (xposedmodule / minversion=93 / sharedprefs / scope)')


def generate():
    run([sys.executable, os.path.join(ROOT, 'gen_rules.py')])
    open(XPOSED_INIT, 'w', encoding='utf-8').write(ENTRY + '\n')
    print('assets/xposed_init ->', ENTRY)


def compile_apk():
    for d in (CLASSES, STUB_CLASSES, DEXDIR):
        shutil.rmtree(d, ignore_errors=True)
        os.makedirs(d)
    for p in (FLATA, STUB_JAR):
        if os.path.exists(p): os.remove(p)

    stub_srcs = [os.path.join(dp, f) for dp, dn, fn in os.walk(STUB)
                 for f in fn if f.endswith('.java')]
    run(['java', '-jar', os.path.join(TOOLS, 'ecj.jar'), '-source', '1.8', '-target', '1.8',
         '-encoding', 'UTF-8', '-nowarn', '-proc:none',
         '-cp', os.path.join(TOOLS, 'android-all.jar'), '-d', STUB_CLASSES] + stub_srcs)
    with zipfile.ZipFile(STUB_JAR, 'w', zipfile.ZIP_DEFLATED) as z:
        for dp, dn, fn in os.walk(STUB_CLASSES):
            for f in fn:
                p = os.path.join(dp, f)
                z.write(p, os.path.relpath(p, STUB_CLASSES))
    print('xposed api stub jar:', os.path.getsize(STUB_JAR), 'bytes (compileOnly)')

    run([os.path.join(TOOLS, 'aapt2'), 'compile', '--dir', LINKRES, '-o', FLATA])
    print('compiled flats:', len([n for n in zipfile.ZipFile(FLATA).namelist() if n.endswith('.flat')]))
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
    assert not any('de/robv' in p or 'org/lsposed' in p for p in inputs)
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


def sign_and_verify(dex):
    src = zipfile.ZipFile(BASE)
    add = {
        'classes.dex': (dex, zipfile.ZIP_STORED),
        'assets/xposed_init': (open(XPOSED_INIT, 'rb').read(), zipfile.ZIP_DEFLATED),
        'assets/rules.json': (open(RULES, 'rb').read(), zipfile.ZIP_DEFLATED),
    }
    entries, cd, eocd, cd_start = build_zip(src, {}, add)
    block, cert_der = make_v2_block(cd_start, entries, cd, eocd)
    eo = bytearray(eocd)
    struct.pack_into('<I', eo, 16, cd_start + len(block))
    apk = entries + block + cd + bytes(eo)
    open(OUT, 'wb').write(apk)
    print('\noutput:', OUT, '\nsize:', len(apk), 'sha256:', hashlib.sha256(apk).hexdigest())
    print('signer cert sha256:', hashlib.sha256(cert_der).hexdigest()[:24])

    z = zipfile.ZipFile(io.BytesIO(apk))
    assert z.testzip() is None
    assert z.read('classes.dex') == dex
    assert z.read('assets/xposed_init').decode().strip() == ENTRY
    assert z.read('assets/rules.json') == open(RULES, 'rb').read()
    assert b'APK Sig Block 42' in apk
    for i in z.infolist():
        if i.compress_type == zipfile.ZIP_STORED:
            off = i.header_offset + 30 + len(i.filename.encode()) + len(i.extra)
            assert off % 4 == 0, (i.filename, off)
    cls = dex_classes(dex)
    bad = [c for c in cls if c.startswith('Lde/robv/') or c.startswith('Lorg/lsposed/')]
    assert not bad, 'Xposed stub leaked into dex: %s' % bad
    print('dex classes:', len(cls), '| stub class_defs:', bad)
    for name in ('MainHook', 'Cfg', 'AdLog', 'Matcher', 'Rules', 'SdkBlocker',
                 'ViewBlocker', 'NetBlocker', 'SplashHelper', 'ShakeBlocker', 'SettingsActivity'):
        assert ('Lio/github/lyu323/adpurge/%s;' % name) in cls, name
    for k in (b'install begin pkg=', b'install done pkg=', b'[AdPurge] ',
              b'enable_sdk', b'enable_view', b'enable_net',
              b'enable_splash', b'enable_shake', b'enable_tracking', b'mode',
              b'api-access.pangolin-sdk-toutiao.com', b'about:blank',
              b'http://127.0.0.1:1/', b'okhttp3.Request$Builder',
              b'isModuleActive', b'config'):
        assert k in dex, k
    print('feature strings / all 11 classes: present  ✔')

    a = Axml(z.read('AndroidManifest.xml'))
    ns = a.nodes()
    pkg, launchers, metas = None, [], {}
    for i, x in enumerate(ns):
        if x['kind'] != 'START': continue
        if x['sname'] == 'manifest':
            for at in x['attrs']:
                if a.s(at['name']) == 'package': pkg = a.s(at['raw'])
        if x['sname'] == 'meta-data':
            nm, val, has_res = None, None, False
            for at in x['attrs']:
                n = a.s(at['name'])
                if n == 'name': nm = a.s(at['raw'])
                elif n == 'value': val = (a.s(at['raw']), at.get('data', 0))
                elif n == 'resource': has_res = True
            if nm: metas[nm] = (val, has_res)
        if x['sname'] == 'activity':
            e = find_subtree(ns, i)
            vals = [a.s(at['raw']) for k in ns[i:e + 1] for at in k['attrs']
                    if k['sname'] in ('action', 'category') and a.s(at['name']) == 'name']
            if 'android.intent.action.MAIN' in vals and 'android.intent.category.LAUNCHER' in vals:
                launchers.append([a.s(at['raw']) for at in x['attrs'] if a.s(at['name']) == 'name'][0])
    print('package:', pkg, '| launchers:', launchers)
    print('xposed meta-data:', metas)
    assert pkg == PKG
    assert len(launchers) == 1 and launchers[0].endswith('SettingsActivity')
    assert metas['xposedmodule'][0][1] == 0xffffffff
    assert metas['xposedminversion'][0][1] == 93
    assert metas['xposedsharedprefs'][0][1] == 0xffffffff
    assert metas['xposedscope'][1]
    assert metas['xposeddescription'][0][1] & 0x7f000000
    assert z.read('resources.arsc') and 'xposedscope' in z.read('resources.arsc').decode('latin-1')
    print('\nALL CHECKS OK')


if __name__ == '__main__':
    generate()
    prepare_res()
    write_manifest()
    sign_and_verify(compile_apk())
