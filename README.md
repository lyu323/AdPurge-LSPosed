# 净广 AdPurge · 通用 LSPosed 去广告模块（Modern Xposed API 102）

**v2.4.0**：全新卡片式主题 UI + 自定义规则 / 预设方案 / 配置导入导出 / 应用搜索，并把适配面继续铺开。

**v2.3.0**（本版基础上保留）：解决「当前版本不安全 请在正规应用市场下载」这类检测页与「一直进不去 App 卡在界面」，并继续适配更多应用。

**v2.2.0**（本版基础上保留）：重点解决「打开应用就闪退」「勾了作用域却没效果」「不够流畅」，并把适配面继续铺开。
管理器里不再出现 `legacy` 标签和「已废弃且即将移除的功能」黄色警告。

- 包名：`io.github.lyu323.adpurge`，versionCode 2400
- 框架：LSPosed 2.x / Vector 等支持 **libxposed API 101+** 的框架（`minApiVersion=101` / `targetApiVersion=102`）
- 系统：Android 7.0+（minSdk 24）
- 下载：[Release v2.4.0](https://github.com/lyu323/AdPurge-LSPosed/releases/tag/v2.4.0) ·
  [直接下载 APK](https://github.com/lyu323/AdPurge-LSPosed/releases/download/v2.4.0/AdPurge_v2.4.0.apk) ·
  仓库内 `dist/AdPurge_v2.4.0_Modern_API102.apk`（v2 签名，约 275 KB）
- 历史版本：v2.3.0（反检测/卡界面）、v2.2.0（防闪退）、v2.1.0（修未连接框架）、v2.0.0（Modern API 首版）、v1.0.0（legacy 兼容版）

## v2.4 新增了什么（本轮重点）

### 美化 UI 主题效果

`SettingsActivity` 从老式 `PreferenceActivity` 重写为**纯原生 View 的卡片式界面**
（不引入 AndroidX / Material 库，保持 275 KB 小体积）：

- **主题模式**：跟随系统 / 浅色 / 深色，即时切换；状态栏、导航栏、图标亮度同步适配
- **5 种强调色**：青碧（默认）/ 晴蓝 / 暮紫 / 珊瑚 / 青柠，影响徽章、导航胶囊、开关选中态、淡色底
- **视觉层**：渐变背景、20dp 圆角卡片 + 细描边 + 轻阴影、彩色状态圆点、双列数字网格、
  底部胶囊导航（状态 / 拦截层 / 应用 / 规则 / 关于）
- **动效**：分页淡入 + 轻微上移（320ms），可在设置里一键关闭；主题切换即时重建
- 框架连接变化只刷新内容不重建窗口，输入焦点不丢失；应用列表限制 80 行 + 搜索，避免枚举卡顿

### 其他新功能

| 功能 | 说明 |
|---|---|
| **自定义规则** | 6 类可编辑：广告域名 / 开屏跳过文案 / 跳过按钮 id / 广告 View 类名关键字 / 资源 id 关键字 / 安全提示页文案。经 `GetConfig` / Remote Preferences 下发 Hook 进程，`Matcher.setCustom` 注入并让判定缓存失效 |
| **预设方案** | 保守 / 均衡 / 激进，一键切换 16 个层开关；激进模式才启用 landing/toast/tracking/反检测全覆盖 |
| **配置导入导出** | `AdPurgeCfg/1` 纯文本经剪贴板导出/导入，键名白名单校验、500 项上限 |
| **应用搜索与档位筛选** | 按名称/包名搜索，all / hide / safe / off / auto 筛选，行内黑白名单开关 + 档位标签 |
| **规则检索** | 585 个推荐应用可按包名搜索，点击复制 |
| **一键诊断 / 生效模式** | 状态页快捷操作集中入口 |

### 继续适配更多应用

推荐应用 410→**585**、SDK 规则 183→**206 组**、广告域名 370→**385 条**、
视图关键字 127→**140**、id 关键字 66→**72**、开屏按钮 id 32→**39**、
安全检测页 28→**37**、正规市场包名 18→**22**、应用私有广告位规则 74→**121 个 App**。

## v2.3 修了什么（本轮重点）

### 1. 「当前版本不安全 请在正规应用市场下载」

这类全屏页是**应用完整性 / 环境检测拦截页**（同类：Pairip 的 "Get this app from Play"、
Rikka Apps 的"启动后立刻退出"）。App 检测到注入痕迹后用一个独立 Activity 拦住后续流程，
于是"一直卡在这个界面、进不去 App"。

新增 **⑨ AntiDetect 反检测 / 环境净化层**，覆盖五类常见检测（参照 XposedHider / AdClose /
Privacy Space 的公开思路）：

| 检测手法 | ⑨ 层处理 |
|---|---|
| 应用列表里有 LSPosed 管理器 / 检测工具 | `getInstalledPackages` / `getInstalledApplications` 结果过滤框架包名 |
| 自造异常查栈里有没有 Xposed | `Throwable.getStackTrace` 过滤框架痕迹帧 |
| `Class.forName` / `loadClass` 探测 XposedBridge | 命中框架类名时**受控抛 ClassNotFoundException**（新增 `THROW_CNF` 哨兵） |
| 探测 `su` / `magisk` / `lspd` 等文件 | `File.exists` 对敏感路径返回 false |
| 校验安装来源 `getInstallerPackageName` | 返回正规市场包名（18 个市场包名规则） |

再加上**不让检测页启动**：`startActivity` / `startActivityForResult` / `ContextImpl.startActivity`
命中 28 类安全检测 Activity 时直接不启动；兜底 `onResume` 里**只有非 task root 才 finish**
（绝不把 launcher 干掉导致 App 退出），task root 只隐藏"当前版本不安全"文案容器并禁用
"去下载"按钮。20 个安全提示文案判据覆盖截图里的两行字。

### 2. 一直进不去 / 卡在 App 界面

- **代码级根因**：v2.1/v2.2 在 `Application.onCreate` 的**主线程**里做
  `ContentResolver.call("GetConfig")` 跨进程调用；模块 App 进程没起来或系统繁忙时会阻塞数秒以上，
  表现就是黑屏/白屏卡启动。v2.3 改为**独立低优先级后台线程**加载配置，主线程零等待。
- 设置页 `onResume` 不再每次全量重建屏幕（枚举 400 个应用是设置页卡顿主因），只在框架连接状态
  变化或强制刷新时重建。
- ⑨ 层默认**只给 hide 档**（119 个已知有完整性/环境检测的 App）安装；需要全覆盖时再手动开
  「对所有应用启用反检测」，避免 `ClassLoader.loadClass` 等高频 hook 拖慢所有应用。
- 档位从 `off/safe` 扩到 `off/safe/hide` 共 150 项；**hide 隐式包含 safe**，关掉安全模式也不闪退。

### 3. 继续完善 & 适配更多应用

推荐作用域 406→**410**、应用私有广告位规则 43→**74 个 App**、视图关键字 123→**127**、
id 关键字 61→**66**、广告 Activity 49→**52**；新增 `security_activities` / `security_texts` /
`detect_class_keywords` / `detect_path_keywords` / `trace_keywords` / `installer_packages` 六组规则。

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

## 九层拦截

```
ModernEntry (XposedModule)
 ├─ onModuleLoaded  框架名/版本/API、远程偏好初始化
 ├─ onPackageReady  Application.onCreate 加载配置兜底；按包名分流、档位降级、逐层失败隔离、自检汇总
 ├─ HookKit          SafeHooker 类型安全包装 / BLOCK 哨兵 / SafeChain / 有上限的 hookAll
 ├─ Cfg / LocalCfg / FallbackCfg / FrameworkInfo   远端偏好 + 本地兜底 + 框架信息防御
 ├─ Matcher / Rules 纯逻辑判据（有界缓存）+ rules.json 生成的规则常量
 ├─ ⑨ AntiDetect  安全检测页拦截 / 框架痕迹隐藏 / 栈净化 / 安装来源归一化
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

| 项目 | v2.2 | v2.3 | v2.4 |
|---|---|---|---|
| 推荐应用（scope.list） | 406 | 410 | **585** |
| SDK 规则 | 183 | 183 | **206** |
| 广告域名 | 370 | 370 | **385** |
| 视图 / id 关键字 | 123 / 61 | 127 / 66 | **140 / 72** |
| 开屏按钮 id / 跳过文案 | 32 / 50 | 39 / 57 | **39 / 57** |
| 应用私有广告类名 | 43 App | 74 App | **121 App** |
| 安全检测页 / 正规市场包名 | — | 28 / 18 | **37 / 22** |
| 按应用档位 | 96 | 150 | **150（24 off + 7 safe + 119 hide）** |

`domain_whitelist` 优先于一切广告规则（IMA 播放器、淘宝验证、朋友圈裂图、通用 APM 等）；
单测专门校验白名单与广告域无自相矛盾。

## 安装使用

1. 安装 v2.2 APK（覆盖安装即可）
2. LSPosed 管理器 → 模块 → 启用「净广 AdPurge」，勾选作用域（推荐列表 585 项）
3. 打开模块 App，在卡片式界面选主题/强调色、按需关闭某一层、编辑自定义规则或选预设方案；**开关写入即生效，不依赖框架 binder**
4. **强制停止**目标 App 后重新打开；LSPosed 日志搜 `[AdPurge] install begin` / `install done`

状态页若显示"框架服务未连接"，按提示强制停止模块 App 再打开 / 重启手机；
**不影响拦截与开关生效**。详见 `docs/使用说明.md`；调研来源见 `docs/调研记录_v2.md`。

## 构建与测试

纯命令行工具链（ecj + D8 + aapt2 + 自写 v2 签名），不依赖 Android Studio / Gradle：

```bash
python3 app/gen_rules.py      # rules.json -> Rules.java
python3 app/build_v2.py       # libxposed stub -> ecj -> aapt2 -> D8 -> v2 签名 -> 强校验
# 单测：192 项冒烟 + 12 项防闪退 + 13 项主题配色
java -cp app/test/classes:app/classes:$TOOLS/android-all.jar:app/libxposed_api_stub.jar \
     io.github.lyu323.adpurge.TestAdPurge
java -cp app/test/classes:app/classes:$TOOLS/android-all.jar:app/libxposed_api_stub.jar \
     io.github.lyu323.adpurge.TestSafeHooker
java -cp app/test/classes:app/classes:$TOOLS/android-all.jar:app/libxposed_api_stub.jar \
     io.github.lyu323.adpurge.TestUi
```

构建期强校验：zip / v2 签名 / 4 字节对齐、Modern 三件套内容、
`minApiVersion=101`/`targetApiVersion=102`/`staticScope=false`、scope.list 585 行去重、
**零 legacy 标记**、provider `directBootAware`、21 个自有类在 dex、
**libxposed stub 绝不进 dex**、规则文件逐字节一致。

## 边界与免责

- 仅供自己拥有或获授权的设备学习研究使用；GPL-3.0 开源
- 建议**不要**把银行、支付、系统框架、桌面、System UI 加入作用域（已列入 off 档）
- 广告由服务端下发、SDK 随时换版本、混淆后类名变化，规则需要自己维护；**不保证拦掉所有广告**
- 部分加固 App 自带注入防护；自绘广告与聚合 SDK 混用环境下通用启发式效果有限
- 落地页拦截 / Toast 抑制 / 激进模式 / 统计域名默认关；安全模式默认开
- 自定义规则保存后需**强制停止目标 App** 才会在新进程生效（配置经通道下发，非热重载）
- UI 主题/强调色/动效只影响模块自己的界面，不改变 Hook 侧行为
- ⑨ 反检测仅做 Java 层痕迹处理，不覆盖 native/ART 内存特征检测（看雪已有基于 ClassLoader 链表的完美检测方案）；`getInstallSourceInfo` 等返回自定义对象的接口不伪造
- 银行 / 支付 / 风控类已列入 off 档，**请勿对这类应用开启「对所有应用启用反检测」**
- 真机效果需在支持 libxposed API 101+ 的框架上验证；本仓库只做静态构建与纯逻辑单测

## 致谢

LSPosed / Vector、libxposed API & service、XposedHider、Privacy Space、SkipParip / pairipfix、
Rikka Apps、Ads Kill、AdClose、李田所、HeHook、GKD 规则库、
KugouHook、AdSkip(BiliAdSkip)、ServiceConnectionFix、MinMinGuard / Next、XLR8 Guard、
Rain、Package、AdGuard Filters、BanAD.list 等开源项目与公开规则清单的维护者。
代码为独立实现，仅参考上述项目的公开思路与规则条目。
