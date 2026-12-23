# 净广 AdPurge · 通用 LSPosed 去广告模块（Modern Xposed API 102）

**v2.0.0 已迁移到 Modern Xposed API 102**：管理器里不再出现 `legacy` 标签和
「此模块使用了已废弃且即将移除的功能」黄色警告。规则开源、单一事实来源、七层拦截、
154 个推荐应用，配置通过框架 Remote Preferences 实时生效。

- 包名：`io.github.lyu323.adpurge`，versionCode 2000
- 框架：LSPosed 2.x / Vector 等支持 **libxposed API 101+** 的框架（`minApiVersion=101` / `targetApiVersion=102`）
- 系统：Android 7.0+（minSdk 24）
- 下载：[Release v2.0.0](https://github.com/lyu323/AdPurge-LSPosed/releases/tag/v2.0.0) ·
  [直接下载 APK](https://github.com/lyu323/AdPurge-LSPosed/releases/download/v2.0.0/AdPurge_v2.0.0.apk) ·
  仓库内 `dist/AdPurge_v2.0.0_Modern_API102.apk`（v2 签名，约 130 KB）
- 旧框架兼容版（仍标 legacy，仅给 API ≤ 100 的框架）：`dist/AdPurge_v1.0.0_LSPosed模块.apk` 与 [v1.0.0 Release](https://github.com/lyu323/AdPurge-LSPosed/releases/tag/v1.0.0)

## v2 修了什么

截图里管理器给 v1 打上 `legacy` 并提示「已废弃且即将移除的功能」，根因是
`de.robv.android.xposed:api:82` + `assets/xposed_init` + 4 个 `xposed*` meta-data 这套旧身份。
v2 按 LSPosed 官方 Modern API 规范整体迁移：

| | v1（legacy） | v2（modern） |
|---|---|---|
| 坐标 | `de.robv.android.xposed:api:82` | `io.github.libxposed:api:102.0.0`（compileOnly stub） |
| 入口 | `assets/xposed_init` + `IXposedHookLoadPackage` | `META-INF/xposed/java_init.list` + `XposedModule` |
| Hook 模型 | `XC_MethodHook` before/after | OkHttp 式 `Hooker.intercept(Chain)`，保护模式 |
| 元数据 | Manifest 的 4 个 `xposed*` | `META-INF/xposed/module.prop` + `scope.list` + `android:description` |
| 配置通道 | XSharedPreferences（将被移除） | **Remote Preferences**（框架数据库，设置页写 / Hook 侧读） |
| 反射工具 | XposedHelpers | 自建 `HookKit`（Class.forName + getDeclaredMethods） |

产物里 **`assets/xposed_init` 与任何 `xposed*` meta-data 都不存在**（构建期与单测双重断言），
所以管理器不会再弹废弃警告。`targetApiVersion=102` 的模块在 classloader 层被禁止访问 legacy 包，
本模块已零引用。

## 七层拦截

```
ModernEntry (XposedModule)
 ├─ onModuleLoaded  框架名/版本/API、远程偏好初始化
 ├─ onPackageReady  按包名分流，七层逐一安装，逐层失败隔离
 ├─ Cfg / HookKit   Remote Preferences 配置 + 拦截器链封装
 ├─ Matcher / Rules 纯逻辑判据 + rules.json 生成的规则常量
 ├─ ① SdkBlocker    广告 SDK 入口 + 就绪态 false + 广告 Activity finish
 ├─ ② ViewBlocker   ViewGroup.addView / View.setVisibility
 ├─ ③ NetBlocker    WebView / WebViewClient / X5 / OkHttp 域名改写
 ├─ ④ SplashHelper  6 秒开屏窗口，点跳过 / 隐藏广告层
 ├─ ⑤ ShakeBlocker  调用栈含广告 SDK 才拦传感器
 ├─ ⑥ DialogBlocker 营销词弹窗判定，基础服务弹窗放行（v2 新增）
 └─ ⑦ FeedBlocker   Gson / fastjson 解析结果剔除 ad 标记项（v2 新增，默认关）
```

配套能力：`App` + 精简 `libxposed/service` 子集（手写 AIDL 客户端，事务号与官方一致），
设置页显示框架版本 / 作用域数量，并把逐层开关、黑白名单、模式写进 Remote Preferences，
Hook 侧实时读取；再切到目标 App 即生效。

## 规则与作用域（"更多的应用"）

`app/assets/rules.json` 是唯一事实来源，`app/gen_rules.py` 生成 `Rules.java`，
`app/build_v2.py` 生成 `META-INF/xposed/scope.list`：

- **107 组 SDK 规则**（穿山甲/GroMore/Pangle、优量汇、百度、快手、Mintegral、TopOn、
  AppLovin、Unity、ironSource、Vungle、Facebook、InMobi、Chartboost、AdColony、华为、小米、
  Sigmob、Beizi、ADSuyi、TradPlus、Bigo、Moloco、AdMob、Amazon、Tapjoy、Fyber…）
- **161 条广告域名** + 30 个域关键字 + 19 条统计域（默认关）+ 7 条白名单域
- **64 个视图关键字** / 30 条资源 id 关键字 / 25 条跳过文案 / 22 个广告 Activity
- 29 个营销词 / 21 个基础服务排除词 / 16 个信息流字段特征 / 12 个就绪态方法
- **154 个推荐应用**写进 `scope.list`，`staticScope=false`，管理器里仍可自行增减

`domain_whitelist` 优先于一切广告规则，明确排除 `imasdk.googleapis.com`（IMA 播放器）、
`mmstat.com`（淘宝验证）、`pgdt.gtimg.cn`（朋友圈裂图）、`volces.com`（通用 APM）等；
单测专门校验白名单与广告域无自相矛盾。

## 安装使用

1. 安装 v2 APK（先卸载 v1 或保留亦可，两个包名相同需覆盖安装）
2. LSPosed 管理器 → 模块 → 启用「净广 AdPurge」，勾选作用域（推荐列表 154 项）
3. 打开模块 App，状态区应显示框架名与 API 版本；按需关闭某一层、切黑白名单模式
4. **强制停止**目标 App 后重新打开；LSPosed 日志搜 `[AdPurge] install begin pkg=...`

详见 `docs/使用说明.md`；调研来源见 `docs/调研记录.md`。

## 构建与测试

纯命令行工具链（ecj + D8 + aapt2 + 自写 v2 签名），不依赖 Android Studio / Gradle：

```bash
python3 app/gen_rules.py      # rules.json -> Rules.java
python3 app/build_v2.py       # libxposed stub -> ecj -> aapt2 -> D8 -> v2 签名 -> 强校验
# 单测（75 项）
java -cp app/test/classes:app/classes:$TOOLS/android-all.jar:app/libxposed_api_stub.jar \
     io.github.lyu323.adpurge.TestAdPurge
```

构建期强校验：zip / v2 签名 / 4 字节对齐、Modern 三件套内容、
`minApiVersion=101`/`targetApiVersion=102`/`staticScope=false`、scope.list 行数与去重、
**零 legacy 标记**、15 个自有类在 dex 中、**libxposed stub 绝不进 dex**（框架运行时提供）、
规则文件随包逐字节一致。

`app/legacy/` 保留 v1 源码与 `app/build.py`，用于给老框架出兼容版；与 v2 产物互不混用。

## 边界与免责

- 仅供自己拥有或获授权的设备学习研究使用；GPL-3.0 开源
- 建议**不要**把银行、支付、系统框架、桌面、System UI 加入作用域
- 广告由服务端下发、SDK 随时换版本，规则需要自己维护；**不保证拦掉所有广告**
- 启发式判定可能漏拦或误拦：设置页可逐层关闭、按应用排除；信息流数据层默认关
- 统计域名默认关；详细日志会刷屏
- 真机效果需在支持 libxposed API 101+ 的框架上验证；本仓库只做静态构建与纯逻辑单测

## 致谢

LSPosed / Vector、libxposed API & service、MinMinGuard / Next、AdClose、Ads Kill、FuckApp、
XLR8 Guard、Rain、Package、AdGuard Filters、BanAD.list 等开源项目与公开规则清单的维护者。
代码为独立实现，仅参考上述项目的公开思路与规则条目。
