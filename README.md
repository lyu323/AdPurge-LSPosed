# 净广 AdPurge · 通用 LSPosed 去广告模块（Modern Xposed API 102）

**v2.1.0**：修掉「未连接框架 / 远程偏好暂不可用」，并把重心从"跳过开屏"扩到**应用内广告**
（信息流、Banner、插屏、激励、原生广告、弹窗、WebView 广告资源、落地页、个性化广告开关）。
管理器里不再出现 `legacy` 标签和「已废弃且即将移除的功能」黄色警告。

- 包名：`io.github.lyu323.adpurge`，versionCode 2100
- 框架：LSPosed 2.x / Vector 等支持 **libxposed API 101+** 的框架（`minApiVersion=101` / `targetApiVersion=102`）
- 系统：Android 7.0+（minSdk 24）
- 下载：[Release v2.1.0](https://github.com/lyu323/AdPurge-LSPosed/releases/tag/v2.1.0) ·
  [直接下载 APK](https://github.com/lyu323/AdPurge-LSPosed/releases/download/v2.1.0/AdPurge_v2.1.0.apk) ·
  仓库内 `dist/AdPurge_v2.1.0_Modern_API102.apk`（v2 签名，约 177 KB）
- 历史版本：v2.0.0（Modern API 首版）、v1.0.0（legacy 兼容版，仅给 API ≤ 100 的框架）

## v2.1 修了什么（截图里的"未连接框架"）

管理器里模块已启用、作用域也勾了「推荐应用」，但设置页显示
「未连接框架」「远程偏好暂不可用」。根因是模块 App 拿不到框架推来的 `IXposedService` binder。

按 LSPosed daemon 源码 `LSPModuleService.uidStarts → sendBinder`：守护进程用
`ActivityManagerService.getContentProvider("<包名>.XposedService")` 取 provider，再
`call("SendBinder")` 把 binder 塞进 `Bundle("binder")`。官方 `libxposed/service` 的
manifest 要求 **`android:directBootAware="true"`**，v2.0 的实现漏了这一条 →
provider 获取失败（daemon 里 "no service provider" / "no provider after 3 attempts" 静默路径）。

v2.1 三层修复：

1. **对齐官方 provider 声明**：`android:directBootAware="true"` + `android:exported="true"`，
   去掉多余的 `multiprocess`；App / 配置仓库走 device-protected 存储（Direct Boot 安全）。
2. **本地兜底配置通道（关键）**：设置页开关先写 DE 本地暂存（`LocalCfg`），框架 binder 连上时
   自动迁移到 Remote Preferences；同时 `XposedProvider.call("GetConfig")` 把配置暴露给
   Hook 进程，`FallbackCfg` 经 `ContentResolver` 读取 → **即使框架 binder 一直没送达，开关照样生效**。
   状态页会明确写「本地 Provider 兜底已生效」，不再是吓人的"暂不可用"。
3. **连接状态实时刷新**：`App` 广播连接变化、`SettingsActivity.onResume` 重建屏幕（binder 常在
   页面打开后才送达）；并给出覆盖安装后"强制停止模块 App 再打开 / 重启框架或手机"的明确指引。

另外所有拦截层的开关改为**运行时判定**（每次 hook 调用读 `Cfg.on`），因此配置在 Application
就绪后才加载也能立刻生效；`Cfg` 优先级 = 远端已写值 > 本地暂存 > 安全默认值。

## 八层拦截（v2.1：应用内广告是重点）

```
ModernEntry (XposedModule)
 ├─ onModuleLoaded  框架名/版本/API、远程偏好初始化
 ├─ onPackageReady  Application.onCreate 时加载配置兜底；按包名分流，八层逐一安装、逐层失败隔离
 ├─ Cfg / HookKit / LocalCfg / FallbackCfg   远端偏好 + 本地兜底 + 拦截器链封装
 ├─ Matcher / Rules 纯逻辑判据 + rules.json 生成的规则常量
 ├─ ① SdkBlocker    164 组 SDK 规则 + 17 个就绪态 false + 广告 Activity finish + 15 个应用私有规则
 ├─ ② ViewBlocker   ViewGroup.addView / View.setVisibility
 ├─ ③ NetBlocker    WebView / WebViewClient / shouldInterceptRequest 空响应 / X5 / OkHttp
 ├─ ④ SplashHelper  6 秒开屏窗口，点跳过 / 隐藏广告层
 ├─ ⑤ ShakeBlocker  调用栈含广告 SDK 才拦传感器
 ├─ ⑥ DialogBlocker 营销词弹窗判定，基础服务弹窗放行
 ├─ ⑦ FeedBlocker   Gson/fastjson/fastjson2/Moshi/Jackson/org.json 解析结果剔除 ad 标记项（默认开）
 └─ ⑧ InAppBlocker  RecyclerView/BaseAdapter 广告条目折叠、ListView header/footer、
                    SharedPreferencesImpl 把 personalized_ad/ad_recommend 等读成关闭、
                    广告落地页跳转（默认关）、广告 Toast（默认关）
```

## 规则与作用域

`app/assets/rules.json` 是唯一事实来源，`app/gen_rules.py` 生成 `Rules.java`，
`app/build_v2.py` 生成 `META-INF/xposed/scope.list`：

| 项目 | v2.0 | v2.1 |
|---|---|---|
| 推荐应用（scope.list） | 154 | **334**（`staticScope=false`，可自行增减） |
| SDK 规则 | 107 组 | **164 组**（补齐 PAG/优量汇/快手/Mintegral/TopOn/AppLovin/Unity/ironSource 等**应用内广告位**） |
| 广告域名 | 161 条 | **298 条** + 41 个域关键字 |
| 视图关键字 / id 关键字 | 64 / 30 | **116 / 53**（NativeAdView、FeedAdView、AdCardView、AdPendantView、AdEndCardView…） |
| 广告 Activity / 跳过文案 | 22 / 25 | **37 / 35** |
| 应用内广告开关键 | — | **35 个**（`privacy_keys`） |
| 按应用定制私有广告类名 | — | **15 个 App**（`app_rules`，如抖音/小红书/微信/网盘/B站/知乎） |

`domain_whitelist` 优先于一切广告规则（IMA 播放器、淘宝验证、朋友圈裂图、通用 APM 等）；
单测专门校验白名单与广告域无自相矛盾。

## 安装使用

1. 安装 v2.1 APK（覆盖安装即可）
2. LSPosed 管理器 → 模块 → 启用「净广 AdPurge」，勾选作用域（推荐列表 334 项）
3. 打开模块 App，按需关闭某一层、切黑白名单模式；**开关写入即生效，不依赖框架 binder**
4. **强制停止**目标 App 后重新打开；LSPosed 日志搜 `[AdPurge] install begin`

状态页若仍显示"框架服务未连接"，按提示强制停止模块 App 再打开 / 重启手机；
**不影响拦截与开关生效**。详见 `docs/使用说明.md`；调研来源见 `docs/调研记录_v2.md`。

## 构建与测试

纯命令行工具链（ecj + D8 + aapt2 + 自写 v2 签名），不依赖 Android Studio / Gradle：

```bash
python3 app/gen_rules.py      # rules.json -> Rules.java
python3 app/build_v2.py       # libxposed stub -> ecj -> aapt2 -> D8 -> v2 签名 -> 强校验
# 单测（92 项）
java -cp app/test/classes:app/classes:$TOOLS/android-all.jar:app/libxposed_api_stub.jar \
     io.github.lyu323.adpurge.TestAdPurge
```

构建期强校验：zip / v2 签名 / 4 字节对齐、Modern 三件套内容、
`minApiVersion=101`/`targetApiVersion=102`/`staticScope=false`、scope.list 334 行去重、
**零 legacy 标记**、provider `directBootAware`、18 个自有类在 dex、
**libxposed stub 绝不进 dex**、规则文件逐字节一致。

## 边界与免责

- 仅供自己拥有或获授权的设备学习研究使用；GPL-3.0 开源
- 建议**不要**把银行、支付、系统框架、桌面、System UI 加入作用域
- 广告由服务端下发、SDK 随时换版本、混淆后类名变化，规则需要自己维护；**不保证拦掉所有广告**
- 启发式判定可能漏拦或误拦：设置页可逐层关闭、按应用排除；落地页拦截 / Toast 抑制 / 激进模式默认关
- 统计域名默认关；详细日志会刷屏
- 真机效果需在支持 libxposed API 101+ 的框架上验证；本仓库只做静态构建与纯逻辑单测

## 致谢

LSPosed / Vector、libxposed API & service、MinMinGuard / Next、AdClose、Ads Kill、FuckApp、
XLR8 Guard、Rain、Package、AdGuard Filters、BanAD.list 等开源项目与公开规则清单的维护者。
代码为独立实现，仅参考上述项目的公开思路与规则条目。
