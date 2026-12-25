<div align="center">

# 📚 Homework Widget · 作业小组件

**100% 纯只读 · Moodle（HKBU buelearning）作业倒计时、课程公告、课件自动同步与 HKBU 4.0 绩点估算助手**

[![Latest Release](https://img.shields.io/github/v/release/wolassaaa/homework-widget?style=for-the-badge&color=1A73E8&label=Download)](https://github.com/wolassaaa/homework-widget/releases/latest)
[![Android](https://img.shields.io/badge/Android-Kotlin%20%2B%20Material%203-3DDC84?style=for-the-badge&logo=android&logoColor=white)](android/)
[![Windows](https://img.shields.io/badge/Windows-C%23%20.NET%204.8%20(~25MB)-0078D4?style=for-the-badge&logo=windows&logoColor=white)](win/)
[![Read-Only](https://img.shields.io/badge/Moodle%20API-100%25%20Read--Only-137333?style=for-the-badge)](#安全与纯只读承诺)

[⬇️ 下载 Android 正式版 APK (v0.4.0)](https://github.com/wolassaaa/homework-widget/releases/download/v0.5.0/app-release.apk) · [💻 下载 Windows 轻量版 ZIP (v0.5.0 · 85 KB)](https://github.com/wolassaaa/homework-widget/releases/download/v0.5.0/HomeworkWidget-0.5.0-win.zip) · [📖 安卓安装指引](docs/安卓安装.md) · [🔑 令牌获取说明](docs/安装与令牌.md)

</div>

---

## ✨ 实机界面预览（Material Design 3 · 浅色 / 深色自适应）

<table>
  <tr>
    <td align="center" width="33%">
      <img src="docs/screenshots/widgets-dual-light.png" alt="Material 3 桌面小组件浅色" width="240" /><br />
      <sub><b>桌面小组件（浅色）</b><br/>4×1 横条 + 2×2 考试卡 + 4×2 倒计时双卡</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/widgets-dual-dark.png" alt="Material 3 桌面小组件深色" width="240" /><br />
      <sub><b>桌面小组件（深色）</b><br/>紧迫度动态变色 + 5 格进度条</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/widget-gpa-light.png" alt="4×2 成绩折线与预估 GPA 小组件" width="240" /><br />
      <sub><b>4×2 成绩折线 & 预估 GPA</b><br/>支持隐私模式一键隐藏分数</sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="33%">
      <img src="docs/screenshots/app-grades-trend.png" alt="成绩与 GPA 折线页" width="240" /><br />
      <sub><b>HKBU 4.0 预估 GPA</b><br/>85/90 起 A 切换 + 走势折线 + 期末模拟</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/app-weight-breakdown.png" alt="单科三段权重拆解" width="240" /><br />
      <sub><b>单科权重深度拆解</b><br/>官方总评 + 三段权重条 + 提分/丢分项</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/app-teacher-feedback.png" alt="老师评语与班均分对比" width="240" /><br />
      <sub><b>老师评语 & 班均分对比</b><br/>点击单科成绩项直读 Feedback</sub>
    </td>
  </tr>
</table>

---

## 🎯 核心功能一览

| 模块 | 核心能力 |
|---|---|
| **📋 待办与课程公告** | 按课程 / 按截止时间一键切换、搜索与筛选、手动标记已交/隐藏、自动读取 **Moodle 活动完成度**（减少状态未知 `?`）、顶部紧凑展示 **最新课程公告（Announcements）**、本地 24h/6h/1h 截止提醒 |
| **📈 成绩与 HKBU GPA** | **HKBU 4.0 预估绩点**（支持 `85 分起 A` / `90 分起 A` 切换 + 保守~乐观分布区间）、成绩走势折线、未来 14 天截止负荷折线、**期末假设模拟滑块**、三段权重条（已到手/已丢分/未评）、`↑提分 / ↓丢分` 拆解、拿 A 均分反推、**官方总评 / 老师评语 / 班均分对比** |
| **🧩 5 款精选桌面小组件** | `4×1 紧凑横条`、`4×2 倒计时双卡`、`4×2 日程时间轴`、`4×4 全览仪表盘`、`4×2 成绩折线 & 预估 GPA`；点击全部直达 App 对应详情页 |
| **🛡️ 隐私与权限自检** | 一键隐藏成绩与 GPA（主界面隐藏入口 + 桌面小组件自动遮罩）、支持单科隐藏；内置 **Moodle Key 只读权限自检**，一键查看学校开放的全部只读接口 |
| **🌐 三语即时切换** | **简体中文 / 繁體中文 / English** 一键切换，App 与全部桌面小组件同步刷新 |
| **💻 多端协同** | **Android**（Kotlin + Jetpack Compose + Glance）、**Windows**（C# .NET Framework 4.8，约 25 MB 极低内存占用，支持托盘后台与定时增量同步课件到本地文件夹）、**iPad**（Scriptable 轻量脚本） |

---

## 🔒 安全与纯只读承诺

- **严格白名单只读**：客户端代码内置 `ALLOWED_FUNCTIONS` 白名单，**绝不调用任何提交、修改、发帖或删除类 Moodle API**。
- **零中转服务器**：App / 桌面端直接与学校 Moodle（`buelearning.hkbu.edu.hk`）通信，不经过任何第三方服务器。
- **本机加密存储**：Android 端使用 Android Keystore 加密存储令牌；Windows 端使用 Windows DPAPI（`ProtectedData`）加密存储；签发证书与密钥文件不进入仓库。

---

## 📱 多端状态与构建说明

| 平台 | 技术栈 | 当前状态 | 路径 |
|---|---|---|---|
| **Android** | Kotlin · Jetpack Compose · Material 3 · Glance | ✅ `v0.4.0` 正式签名可用 | [`android/`](android/) |
| **Windows** | C# · WinForms · .NET Framework 4.8（~204 KB / ~25 MB 内存） | ✅ `v0.5.0` 桌面底层挂件 + 宽屏大窗工作台 + 定时课件同步 | [`win/`](win/) |
| **iPad** | JavaScript · Scriptable（~34 KB 单文件） | ✅ 可用 | [`ipad/`](ipad/) |

### Android 构建与测试

```powershell
cd android
.\gradlew :core:test              # 运行 98 项核心逻辑单元测试
.\gradlew :app:assembleRelease    # 构建正式签名 APK（签名配置位于本地，不入库）
```

### Windows 构建与测试

```powershell
dotnet test win\HomeworkWidget.Tests
dotnet build win\HomeworkWidget\HomeworkWidget.csproj -c Release
```

### iPad (Scriptable) 构建与测试

```powershell
cd ipad
npm test
npm run build   # 生成 dist\作业.js
```
