# 作业小组件

一眼看到 Moodle（HKBU buelearning）上还剩哪些作业和考试、交了没、离截止还有多久。只看，不提醒、不提交。

| 端 | 状态 | 位置 |
|---|---|---|
| Windows | 可用：常驻桌面小窗口 | `win/`（C# WinForms，.NET Framework 4.8） |
| iPad | 可用：Scriptable 脚本小组件（待真机验证） | `ipad/`（复用 `core/`，打包成 `dist/作业.js`） |
| 安卓 | 可用：两个桌面小组件 + 两页 app（待真机验证） | `android/`（Kotlin，Compose + Glance） |

## 界面语言

三端都跟随系统语言：系统是中文（简体、繁体都算）就显示中文，其他语言一律显示英文。课程名和作业名是 Moodle 上的原文，不翻译。想在 Windows 上临时看另一种语言，可以先设置环境变量 `HW_LANG=en`（或 `zh`）再启动。

## Windows

- 安装包 `dist\HomeworkWidget-0.1.5-win.zip`。资源占用（演示数据、空闲时实测）：私有内存约 24–25 MB，单个约 90 KB 的 exe，无需另装运行时。对比：同样功能的 Electron 版约 168 MB。
- 连接 Moodle：设置页“用学校账号登录”（和 Academic OS 同一种学校网页登录），或手动粘贴令牌。见 [docs/安装与令牌.md](docs/安装与令牌.md)。

构建与测试（SDK 装在 `G:\devtools\dotnet-sdk`）：

```powershell
$env:NUGET_PACKAGES = "G:\devtools\nuget-packages"
G:\devtools\dotnet-sdk\dotnet.exe test win\HomeworkWidget.Tests
G:\devtools\dotnet-sdk\dotnet.exe build win\HomeworkWidget\HomeworkWidget.csproj -c Release
```

产物：`win\HomeworkWidget\bin\Release\net48\HomeworkWidget.exe` 和 `.exe.config`。

演示模式（不连 Moodle，用测试样本）：Debug 构建后设 `HW_FAKE=1` 再运行；`HW_DATA_DIR` 可指定数据目录。

## 安卓

- 安装包 `dist\HomeworkWidget-0.1.7-android.apk`，约 2.3 MB。权限包含联网、本地截止提醒通知（`POST_NOTIFICATIONS`）、后台保活（`REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`）、兼容荣耀/华为桌面添加小组件的“创建桌面快捷方式”（`INSTALL_SHORTCUT`），加上后台刷新库 WorkManager 自带的几项（保持唤醒、查网络状态、开机后恢复刷新）。安装、连接 Moodle、放小组件、荣耀后台设置：见 [docs/安卓安装.md](docs/安卓安装.md)。
- `android/core`：纯 Kotlin（不依赖 Android），与 C# 版同一套规则：分流、Moodle 只读客户端、抓取合并、倒计时、令牌存储、刷新状态机、学校登录、小组件和列表要显示什么。共 71 个测试。
- `android/app`：两个 Compose 页面（按科目列表、设置），两个 Glance 小组件（4×2、2×2），用 Android Keystore 加密令牌，WorkManager 每 30 分钟刷新一次。
- 截图测试：Paparazzi 在电脑上直接渲染两个页面和两个小组件，共 14 张，存放在 `android/app/src/test/snapshots/images`，时间固定，可以用来做回归对比。

工具链都装在 `G:\devtools`：JDK 21 `G:\devtools\jdk21`（Gradle 和 Paparazzi 用，字节码目标仍是 17）、Android SDK `G:\devtools\android-sdk`（编译用 37.1 平台）、Gradle 缓存 `G:\devtools\gradle-home`。`android\local.properties`（不进 git）里写着 `sdk.dir`。签名密钥仍在 `D:\android-keys`。

```powershell
cd android
$env:JAVA_HOME = "G:\devtools\jdk21"; $env:GRADLE_USER_HOME = "G:\devtools\gradle-home"; $env:ANDROID_USER_HOME = "G:\devtools\android-home"
.\gradlew :core:test                 # 逻辑测试
.\gradlew :app:verifyPaparazziDebug  # 截图对比（改了界面后用 recordPaparazziDebug 重录，再看图）
.\gradlew :app:assembleRelease       # 签名的 release APK（签名密钥在 D:\android-keys，不在仓库里）
```

这台电脑的内存比较紧，`android/gradle.properties` 把 Gradle 守护进程限制在 1.5 GB，Kotlin 在同一进程里编译。如果构建时提示 "daemon disappeared"，先关掉一些程序再重试。

演示数据：debug 版的设置页底部有"用演示数据"开关（release 版没有），用的是与 JS、C# 共用的测试样本。改了样本后要同步：`node core/test/export-fixtures.js android/core/src/test/resources/fixtures.json`，再把它复制到 `android/app/src/debug/assets/`。

## iPad

- 脚本 `dist\作业.js`，是一个约 34 KB 的单文件，放进免费 App Scriptable 里运行，小组件支持中号、大号、超大号和小号。安装、粘贴令牌、放小组件：见 [docs/iPad安装.md](docs/iPad安装.md)。
- `ipad/src`：`model.js`（小组件要显示什么，与安卓同一套规则）、`refresh.js`（令牌存钥匙串、缓存、刷新状态机）、`render.js`（拼出 Scriptable 小组件）、`main.js`（入口：在小组件里刷新并绘制，在 app 里弹出粘贴令牌或刷新的菜单）。
- `ipad/build.js` 把 `core/src` 和 `ipad/src` 打包成一个文件，并把 `EXAM_KEYWORDS` 放在最上面，方便改。

```powershell
cd ipad
npm test        # 43 个测试，包括在 node 的 vm 里模拟 Scriptable，把打包好的脚本完整跑一遍
npm run build   # 生成 dist\作业.js
```

## core/（JS）

与 C# 版同一套规则的纯 JS 实现（分流、Moodle 只读客户端、抓取合并、倒计时），留给 iPad 的 Scriptable 用。`cd core; npm test`。测试样本 `core/test/fixtures.js` 是两种语言共用的来源：改了样本后运行 `node core/test/export-fixtures.js win/HomeworkWidget.Tests/fixtures.json`。
