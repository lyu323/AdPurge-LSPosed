# -*- coding: utf-8 -*-
"""由 assets/rules.json（单一事实来源）生成 src/.../Rules.java。

保持规则可维护：改 JSON 后重跑本脚本再构建 APK，Java 侧永不用手写常量抄一遍。
v2 起同时生成 SCOPE_PACKAGES，供设置页展示；scope.list 由 build_v2.py 生成。
"""
import json, os, sys

ROOT = os.path.dirname(os.path.abspath(__file__))
RULES = os.path.join(ROOT, 'assets', 'rules.json')
OUT = os.path.join(ROOT, 'src', 'io', 'github', 'lyu323', 'adpurge', 'Rules.java')


def jstr(s):
    return json.dumps(s, ensure_ascii=False)


def arr(name, values):
    body = ',\n'.join('        ' + jstr(v) for v in values)
    return '    public static final String[] %s = {\n%s\n    };\n' % (name, body)


def main():
    d = json.load(open(RULES, encoding='utf-8'))
    rows = []
    for name, cls, ret, *methods in d['sdk']:
        rows.append('        {' + ', '.join(jstr(x) for x in [name, cls, ret] + methods) + '}')
    s = []
    s.append('package io.github.lyu323.adpurge;\n')
    s.append('/** 自动生成，请勿手改；改 assets/rules.json 后运行 gen_rules.py。 */')
    s.append('public final class Rules {')
    s.append('    public static final int FORMAT = %d;' % d['format'])
    s.append('    public static final String VERSION = %s;' % jstr(d['version']))
    s.append('    /** {名称, 类名, 返回模式, 方法名...}；方法名对目标类所有重载生效。 */')
    s.append('    public static final String[][] SDK = {\n' + ',\n'.join(rows) + '\n    };\n')
    for key, jname in [('sdk_prefixes', 'SDK_PREFIXES'), ('view_keywords', 'VIEW_KEYWORDS'),
                       ('view_whitelist', 'VIEW_WHITELIST'), ('id_keywords', 'ID_KEYWORDS'),
                       ('ad_domains', 'AD_DOMAINS'), ('ad_domain_keywords', 'AD_DOMAIN_KEYWORDS'),
                       ('domain_whitelist', 'DOMAIN_WHITELIST'), ('tracking_domains', 'TRACKING_DOMAINS'),
                       ('skip_texts', 'SKIP_TEXTS'), ('ad_activities', 'AD_ACTIVITIES'),
                       ('marketing_words', 'MARKETING_WORDS'), ('dialog_exclusions', 'DIALOG_EXCLUSIONS'),
                       ('popup_keywords', 'POPUP_KEYWORDS'), ('feed_keywords', 'FEED_KEYWORDS'),
                       ('sdk_ready_methods', 'SDK_READY_METHODS'),
                       ('privacy_keys', 'PRIVACY_KEYS'), ('privacy_exclusions', 'PRIVACY_EXCLUSIONS'),
                       ('landing_keywords', 'LANDING_KEYWORDS'),
                       ('inapp_view_keywords', 'INAPP_VIEW_KEYWORDS'),
                       ('splash_ids', 'SPLASH_IDS'), ('twist_texts', 'TWIST_TEXTS'),
                       ('stack_ad_hints', 'STACK_AD_HINTS'),
                       ('security_activities', 'SECURITY_ACTIVITIES'),
                       ('security_texts', 'SECURITY_TEXTS'),
                       ('detect_class_keywords', 'DETECT_CLASS_KEYWORDS'),
                       ('detect_path_keywords', 'DETECT_PATH_KEYWORDS'),
                       ('trace_keywords', 'TRACE_KEYWORDS'),
                       ('installer_packages', 'INSTALLER_PACKAGES'),
                       ('scope_packages', 'SCOPE_PACKAGES')]:
        s.append(arr(jname, d[key]))
    ar = []
    for pkg, classes in d['app_rules'].items():
        ar.append('        {' + ', '.join(jstr(x) for x in [pkg] + classes) + '}')
    s.append('    /** {包名, 该应用私有广告类名...}：在通用 SDK 规则之外按应用精准追加。 */')
    s.append('    public static final String[][] APP_RULES = {\n' + ',\n'.join(ar) + '\n    };\n')
    pf = []
    for pkg, mode in d['app_profiles'].items():
        pf.append('        {' + ', '.join(jstr(x) for x in [pkg, mode]) + '}')
    s.append('    /** {包名, safe/full/off}：按应用自动降级，解决加固应用打开即闪退。 */')
    s.append('    public static final String[][] APP_PROFILES = {\n' + ',\n'.join(pf) + '\n    };\n')
    s.append('    public static int sdkCount() { return SDK.length; }')
    s.append('    public static int domainCount() { return AD_DOMAINS.length; }')
    s.append('    public static int scopeCount() { return SCOPE_PACKAGES.length; }')
    s.append('    public static int appRuleCount() { return APP_RULES.length; }')
    s.append('    public static int profileCount() { return APP_PROFILES.length; }')
    s.append('    public static int splashIdCount() { return SPLASH_IDS.length; }')
    s.append('    public static int securityActivityCount() { return SECURITY_ACTIVITIES.length; }')
    s.append('    public static int detectClassCount() { return DETECT_CLASS_KEYWORDS.length; }')
    s.append('    public static int installerCount() { return INSTALLER_PACKAGES.length; }')
    s.append('    private Rules() {}')
    s.append('}')
    open(OUT, 'w', encoding='utf-8').write('\n'.join(s) + '\n')
    print('generated', OUT)
    print('  sdk rules =', len(d['sdk']), '| prefixes =', len(d['sdk_prefixes']),
          '| domains =', len(d['ad_domains']), '| view keywords =', len(d['view_keywords']),
          '| scope =', len(d['scope_packages']))
    return 0


if __name__ == '__main__':
    sys.exit(main())
