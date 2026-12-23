# 净广 AdPurge · 通用 LSPosed 去广告模块（Modern Xposed API 102）

**v2.2.0**：重点解决「打开应用就闪退」「勾了作用域却没效果」「不够流畅」，并把适配面继续铺开。
管理器里不再出现 `legacy` 标签和「已废弃且即将移除的功能」黄色警告。

- 包名：`io.github.lyu323.adpurge`，versionCode 2200
- 框架：LSPosed 2.x / Vector 等支持 **libxposed API 101+** 的框架（`minApiVersion=101` / `targetApiVersion=102`）
- 系统：Android 7.0+（minSdk 24）
- 下载：[Release v2.2.0](https://github.com/lyu323/AdPurge-LSPosed/releases/tag/v2.2.0) ·
  [直接下载 APK](https://github.com/lyu323/AdPurge-LSPosed/releases/download/v2.2.0/AdPurge_v2.2.0.apk) ·
  仓库内 `dist/AdPurge_v2.2.0_Modern_API102.apk`（v2 签名，约 210 KB）
- 历史版本：v2.1.0（修未连接框架）、v2.0.0（Modern API 首版）、v1.0.0（legacy 兼容版）

## v2.2 修了什么

### 1. 打开应用就闪退（不只酷狗，全部适配）

根因是 **v2.1 对所有被 hook 方法一律返回 `null`**：广告 SDK 的 `TTAdConfig.build()`、
`AppLovinSdk.getInstance()` 这类方法返回自定义对象，宿主紧接着解引用就 NPE；
`addView` 被跳过导致宿主访问子 View 的 parent 时崩；`Toast.makeText` 改参数数量也可能不匹配。

- **`SafeHooker` 崩溃隔离层**（`HookKit`）：所有 hooker 统一包装。
  hooker 抛异常 → 自动回退原方法；返回值类型不匹配 → 自动回退；
  用 `BLOCK` 哨兵按**被 hook 方法的返回类型**生成类型安全空值
  （boolean→false、int→0、String→""、List/Map/Set→空容器、void→null）；
  **返回自定义对象类型时绝不返回 null，改为放行原方法**。
- `ViewBlocker` 不再跳过 `addView`，改为正常入树后立刻设 `GONE`，宿主引用链完整。
- `SdkBlocker` 的"就绪态 false"只 hook 返回 boolean 的方法；`app-specific` 不再强改 `setVisibility` 参数。
- `Toast` 层不再 `proceed(args)` 改参数，改为拿到 Toast 后清空文案。
- **按应用档位自动降级**（`app_profiles`）：
  `off` 24 个（系统/支付/风控/桌面/框架类，完全不注入）、
  `safe` 72 个（酷狗、微信、抖音、B站、淘宝、网易云等大厂加固 App，强制只用低风险层），
  其余跟随"安全模式"开关。安全模式**默认开**。

### 2. 没有效果

- 去掉 v2.1 的「进程名必须等于包名」过滤 —— 多进程 / 自定义进程名的 App 因此完全没被注入。
- 开屏层重做：窗口按**每个 Activity 首次 onResume** 计时 10 秒（原来用模块加载时刻，冷启动慢就过期）；
  跳过文案支持 `跳过 5` / `跳过5` / `Skip Ad 3`；新增 **32 个跳过按钮资源 id**（`tt_splash_skip_btn` 等，
  来自 GKD 社区快照）；点击失败向上找 clickable 父 View，再不行隐藏广告层；
  `扭一扭或点击查看更多` 等 24 个互动引导文案与容器一并隐藏；250ms 间隔延迟重扫 8 次覆盖异步广告。
- 摇一摇层补 hook **真实实现类 `android.hardware.SystemSensorManager.registerListenerImpl`**
  （原来只 hook 抽象 `SensorManager.registerListener`，很多机型没命中）；调用栈线索放宽到 `.ad.`/`splashad`/`twist` 等精确片段。
- 广告 Activity 名单扩到 49 个（含 `Stub_Standard_Portrait_Activity`、`com.luna.biz.ad.AdActivity`）。
- 状态页不再显示 `null LSPosed · 框架 API 0`：新增 `FrameworkInfo` 做返回值合理性校验与错位修正；
  `getScope()` 返回空时改显示"由管理器维护（以管理器勾选为准）"；新增**一键复制诊断信息**。
- 使用说明里补了「64 位设备 + NeoZygisk v2.2 起不注入纯 32 位应用」这类静默失败排查。

### 3. 更流畅

- `Matcher` 加**有界缓存**（4096 条）：域名/视图类名/id/Activity/隐私键/数据层类名判定不再每次 hook 调用遍历数百条规则。
- `FeedBlocker` 去掉对 `org.json.JSONObject.opt` / `JSONArray.getJSONObject` 的高频 hook（每次 JSON 读取都触发），
  只保留 Gson/fastjson/fastjson2/Moshi/Jackson 顶层解析出口；反射深度与列表规模收紧。
- `ShakeBlocker` 只在进程启动 12 秒窗口内做调用栈分析，之后直接放行，不再拖慢计步/横竖屏。
- `HookKit` 加 hook 数上限 420，跳过 abstract/native/synthetic 方法。

## 八层拦截

```
ModernEntry (XposedModule)
 ├─ onModuleLoaded  框架名/版本/API、远程偏好初始化
 ├─ onPackageReady  Application.onCreate 加载配置兜底；按包名分流、档位降级、逐层失败隔离、自检汇总
 ├─ HookKit          SafeHooker 类型安全包装 / BLOCK 哨兵 / SafeChain / 有上限的 hookAll
 ├─ Cfg / LocalCfg / FallbackCfg / FrameworkInfo   远端偏好 + 本地兜底 + 框架信息防御
 ├─ Matcher / Rules 纯逻辑判据（有界缓存）+ rules.json 生成的规则常量
 ├─ ① SdkBlocker    183 组 SDK 规则 + boolean 就绪态 false + 广告 Activity finish + 43 个应用私有规则
 ├─ ② ViewBlocker   addView 后折叠 GONE / setVisibility 保持 GONE
 ├─ ③ NetBlocker    WebView / shouldInterceptRequest 空响应 / X5 / OkHttp
 ├─ ④ SplashHelper  倒计时数字 / 按钮 id / 扭一摇 / 延迟重扫
 ├─ ⑤ ShakeBlocker  SystemSensorManager + 开屏窗口内按调用栈拦
 ├─ ⑥ DialogBlocker 营销词弹窗判定，基础服务弹窗放行
 ├─ ⑦ FeedBlocker   顶层 JSON 解析结果剔除 ad 标记项（安全模式下关闭）
 └─ ⑧ InAppBlocker  RecyclerView/BaseAdapter 条目折叠、ListView 头尾、收紧后的隐私键、
                    广告落地页（默认关）、广告 Toast（默认关）
```

## 规则与作用域

`app/assets/rules.json` 是唯一事实来源，`app/gen_rules.py` 生成 `Rules.java`，
`app/build_v2.py` 生成 `META-INF/xposed/scope.list`：

| 项目 | v2.0 | v2.1 | v2.2 |
|---|---|---|---|
| 推荐应用（scope.list） | 154 | 334 | **406** |
| SDK 规则 | 107 | 164 | **183** |
| 广告域名 | 161 | 298 | **370** |
| 视图 / id 关键字 | 64 / 30 | 116 / 53 | **123 / 61** |
| 广告 Activity / 跳过文案 | 22 / 25 | 37 / 35 | **49 / 50** |
| 应用私有广告类名 | — | 15 个 App | **43 个 App** |
| 应用内开关键 / 排除项 | — | 35 / — | **35 / 36** |
| 开屏按钮 id / 扭一摇文案 / 栈线索 | — | — | **32 / 24 / 30** |
| 按应用档位 | — | — | **96 项（24 off + 72 safe）** |

`domain_whitelist` 优先于一切广告规则（IMA 播放器、淘宝验证、朋友圈裂图、通用 APM 等）；
单测专门校验白名单与广告域无自相矛盾。

## 安装使用

1. 安装 v2.2 APK（覆盖安装即可）
2. LSPosed 管理器 → 模块 → 启用「净广 AdPurge」，勾选作用域（推荐列表 406 项）
3. 打开模块 App，按需关闭某一层、切黑白名单模式；**开关写入即生效，不依赖框架 binder**
4. **强制停止**目标 App 后重新打开；LSPosed 日志搜 `[AdPurge] install begin` / `install done`

状态页若显示"框架服务未连接"，按提示强制停止模块 App 再打开 / 重启手机；
**不影响拦截与开关生效**。详见 `docs/使用说明.md`；调研来源见 `docs/调研记录_v2.md`。

## 构建与测试

纯命令行工具链（ecj + D8 + aapt2 + 自写 v2 签名），不依赖 Android Studio / Gradle：

```bash
python3 app/gen_rules.py      # rules.json -> Rules.java
python3 app/build_v2.py       # libxposed stub -> ecj -> aapt2 -> D8 -> v2 签名 -> 强校验
# 单测：126 项冒烟 + 11 项 SafeHooker 防闪退验证
java -cp app/test/classes:app/classes:$TOOLS/android-all.jar:app/libxposed_api_stub.jar \
     io.github.lyu323.adpurge.TestAdPurge
java -cp app/test/classes:app/classes:$TOOLS/android-all.jar:app/libxposed_api_stub.jar \
     io.github.lyu323.adpurge.TestSafeHooker
```

构建期强校验：zip / v2 签名 / 4 字节对齐、Modern 三件套内容、
`minApiVersion=101`/`targetApiVersion=102`/`staticScope=false`、scope.list 406 行去重、
**零 legacy 标记**、provider `directBootAware`、19 个自有类在 dex、
**libxposed stub 绝不进 dex**、规则文件逐字节一致。

## 边界与免责

- 仅供自己拥有或获授权的设备学习研究使用；GPL-3.0 开源
- 建议**不要**把银行、支付、系统框架、桌面、System UI 加入作用域（已列入 off 档）
- 广告由服务端下发、SDK 随时换版本、混淆后类名变化，规则需要自己维护；**不保证拦掉所有广告**
- 部分加固 App 自带注入防护；自绘广告与聚合 SDK 混用环境下通用启发式效果有限
- 落地页拦截 / Toast 抑制 / 激进模式 / 统计域名默认关；安全模式默认开
- 真机效果需在支持 libxposed API 101+ 的框架上验证；本仓库只做静态构建与纯逻辑单测

## 致谢

LSPosed / Vector、libxposed API & service、Ads Kill、AdClose、李田所、HeHook、GKD 规则库、
KugouHook、AdSkip(BiliAdSkip)、ServiceConnectionFix、MinMinGuard / Next、XLR8 Guard、
Rain、Package、AdGuard Filters、BanAD.list 等开源项目与公开规则清单的维护者。
代码为独立实现，仅参考上述项目的公开思路与规则条目。
