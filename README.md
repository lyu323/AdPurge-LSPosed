# 净广 AdPurge · 通用 LSPosed 去广告模块

一个从零写的 **Xposed API 82/93 兼容** 去广告模块：不修改 APK、不装 VPN、不走无障碍，
在 LSPosed 注入的目标进程里，用五层拦截把广告 SDK 调用、广告 View、广告请求、
开屏跳过和摇一摇广告分别处理掉。规则全部开源、单一事实来源、可自己维护。

- 包名：`io.github.lyu323.adpurge`
- 版本：1.0.0（versionCode 1000）
- 框架：LSPosed（API 93+ 推荐，兼容传统 Xposed API 82 运行时）/ Vector / EdXposed
- 系统：Android 7.0+（minSdk 24，targetSdk 34）
- 下载：[Release v1.0.0](https://github.com/lyu323/AdPurge-LSPosed/releases/download/v1.0.0/AdPurge_v1.0.0.apk) · [Releases 页](https://github.com/lyu323/AdPurge-LSPosed/releases) · 仓库内 `dist/AdPurge_v1.0.0_LSPosed模块.apk`（v2 签名，84,777 B）

## 为什么要自己做一个

调研了一圈同类项目后，发现各有取舍：MinMinGuard 系是经典但老 SDK 表多、
AdClose 功能强但规则在云端、Ads Kill 用现代 API 102、FuckApp 偏单 App 适配、
XLR8 Guard / Rain 偏闭源或专项目标。**没有一个是"纯 legacy API + 规则随包开源 +
五层通用拦截 + 应用级黑白名单"的最小可用组合**，于是按它们的公开思路重做一个。

调研来源（详见 `docs/调研记录.md`）：

| 来源 | 借鉴点 |
|---|---|
| MinMinGuard / MinMinGuard Next（GPL-3.0） | api-based / name-based / URL blocking 三层策略、Blocker 架构 |
| AdClose（GitHub + LSPosed 模块仓库） | 阻止 SDK 初始化、自动检测广告 SDK、请求层拦截思路 |
| Ads Kill（LSPosed 模块仓库） | 6 秒开屏窗口、域名改写为 127.0.0.1、摇一摇调用栈判定 |
| FuckApp（GitHub） | 通用 SDK 前缀表、网络层/WebView 层拆分、多进程安全 |
| XLR8 Guard / Rain / Package / 360智慧生活去广告 | 作用域建议、规则文件化、弹窗与视图层边界 |
| AdGuard Mobile Ads filter、BanAD.list、Advertising.list、OpenWrt 清单 | 广告/统计域名与必须排除的白名单域 |
| 穿山甲 / 腾讯优量汇接入文档 | SDK 入口类名、广告位与广告类型术语 |
| LSPosed Wiki（Module Scope / New XSharedPreferences） | `xposedscope` 推荐作用域、跨进程配置通道 |

## 五层架构

```
MainHook (IXposedHookLoadPackage)
 ├─ Cfg           XSharedPreferences 配置通道 + auto/blacklist/whitelist
 ├─ Matcher       纯逻辑匹配（域名 / 类名 / id / 文案 / 调用栈），可 JVM 单测
 ├─ Rules         由 assets/rules.json 生成，52 组 SDK 规则 / 101 条广告域名
 ├─ ① SdkBlocker  广告 SDK 加载/展示方法 → 返回空结果，App 走"无广告"分支
 ├─ ② ViewBlocker ViewGroup.addView / View.setVisibility → 摘除广告 View、折叠空位
 ├─ ③ NetBlocker  WebView.loadUrl / okhttp3.Request.Builder.url → URL 改写，不掐断调用链
 ├─ ④ SplashHelper 启动 6s 窗口内点"跳过"、隐藏广告层（次数/深度上限）
 ├─ ⑤ ShakeBlocker 仅当调用栈含广告 SDK 前缀时拦传感器注册
 └─ SettingsActivity 开关 / 模式 / 应用黑白名单（world-readable config.xml）
```

关键设计：
- **只 hook 框架公开 API + 明确存在的 SDK 类**，类不存在就跳过，不猜、不刷屏、不崩
- **域名拦截用"改写"而非"返回 null"**：WebView 改 `about:blank`，OkHttp 改 `http://127.0.0.1:1/`
- **白名单优先**：`imasdk.googleapis.com`（IMA 播放器）、`mmstat.com`（淘宝验证）、
  `pgdt.gtimg.cn`（朋友圈裂图）、`volces.com`（通用 APM）等明确排除
- **多进程安全**：跳过非本包进程；模块自身进程 hook `isModuleActive()` 显示激活状态
- 所有日志统一 `[AdPurge]` TAG，在 LSPosed 日志页可搜

## 规则库

`app/assets/rules.json` 是唯一事实来源，`app/gen_rules.py` 由它生成 `Rules.java`
（Java 侧不手抄常量）。当前包含：

- 52 组 SDK 规则（穿山甲/GroMore/Pangle、优量汇、百度、快手、Mintegral、TopOn、
  AppLovin、Unity、ironSource、Vungle、Facebook、InMobi、Chartboost、AdColony、
  华为、小米、Sigmob、Beizi、ADSuyi、TradPlus、Bigo、Moloco、AdMob…）
- 28 个 SDK 包前缀（摇一摇 / 日志归类）
- 101 条广告域名 + 12 个域关键字 + 11 条统计域（默认关）+ 7 条白名单域
- 33 个广告视图关键字 / 13 条资源 id 关键字 / 13 条跳过文案 / 10 个广告 Activity 名

加一条新 SDK：往 `rules.json` 的 `sdk` 数组加
`["名称", "完整类名", "返回模式", "方法名"...]`，重跑 `gen_rules.py && build.py`。

## 安装使用

1. 安装 `dist/` 里的 APK（需已装 LSPosed / Vector 等 Xposed 框架）
2. LSPosed 管理器 → 模块 → 启用「净广 AdPurge」
3. 作用域里勾选**需要去广告的 App**（列表已给出 36 个常见推荐项；
   建议把模块自身也勾上，用于显示激活状态）
4. 打开模块 App，按需关闭某一层、切到黑名单/白名单模式并勾选应用
5. **强制停止**目标 App 后重新打开；LSPosed 日志搜 `[AdPurge] install begin pkg=...` 确认注入

详见 `docs/使用说明.md`。

## 构建与测试

纯命令行工具链（ecj + D8 + aapt2 + 自写 v2 签名），不依赖 Android Studio / Gradle：

```bash
python3 app/gen_rules.py     # rules.json -> Rules.java
python3 app/build.py         # stub -> ecj -> aapt2 -> D8 -> v2 签名 -> 强校验
java -cp ... io.github.lyu323.adpurge.TestAdPurge   # 54 项冒烟
```

构建期强校验：zip 完整性、v2 签名、4 字节对齐、`xposed_init` 指向入口、
Manifest 的 5 个 xposed meta-data、11 个自有类都在 dex 里、
**Xposed stub 绝不进 dex**（运行时由框架提供）、规则文件随包逐字节一致。

## 边界与免责

- 仅供自己拥有或获授权的设备学习研究使用；GPL-3.0 开源
- 建议**不要**把银行、支付、系统框架、桌面、System UI 加入作用域
- 广告形式由服务端下发且随时变化，规则需要自己维护；本模块不保证拦掉所有广告
- 域名/视图判定是启发式的，可能出现漏拦或误拦；设置页可逐层关闭、按应用排除
- 统计域名默认关闭，打开后可能影响推送/统计
- 打开「详细日志」会逐条刷屏，排障完请关掉

## 致谢

MinMinGuard（fatminmin / chiehmin）、MinMinGuard Next、AdClose、Ads Kill、FuckApp、
LSPosed / Vector、AdGuard Filters、BanAD.list 等开源项目与公开规则清单的维护者。
本仓库代码为独立实现，仅参考上述项目的公开思路与规则条目。
