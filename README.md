# 作业小组件

一眼看到 Moodle（HKBU buelearning）上还剩哪些作业和考试、交了没、离截止还有多久。只看，不提醒、不提交。

| 端 | 状态 | 位置 |
|---|---|---|
| Windows | 可用：常驻桌面小窗口 | `win/`（C# WinForms，.NET Framework 4.8） |
| iPad | 待做（Scriptable，复用 `core/`） | — |
| 安卓 | 待做（Kotlin + Glance） | — |

## Windows

- 资源占用（演示数据、空闲时实测）：私有内存约 24–25 MB，单个 80 KB 的 exe，无需另装运行时。对比：同样功能的 Electron 版约 168 MB。
- 连接 Moodle：设置页“用学校账号登录”（和 Academic OS 同一种学校网页登录），或手动粘贴令牌。见 [docs/安装与令牌.md](docs/安装与令牌.md)。

构建与测试（SDK 装在 `D:\dotnet-sdk`）：

```powershell
$env:NUGET_PACKAGES = "D:\nuget-packages"
D:\dotnet-sdk\dotnet.exe test win\HomeworkWidget.Tests
D:\dotnet-sdk\dotnet.exe build win\HomeworkWidget\HomeworkWidget.csproj -c Release
```

产物：`win\HomeworkWidget\bin\Release\net48\HomeworkWidget.exe` 和 `.exe.config`。

演示模式（不连 Moodle，用测试样本）：Debug 构建后设 `HW_FAKE=1` 再运行；`HW_DATA_DIR` 可指定数据目录。

## core/（JS）

与 C# 版同一套规则的纯 JS 实现（分流、Moodle 只读客户端、抓取合并、倒计时），留给 iPad 的 Scriptable 用。`cd core; npm test`。测试样本 `core/test/fixtures.js` 是两种语言共用的来源：改了样本后运行 `node core/test/export-fixtures.js win/HomeworkWidget.Tests/fixtures.json`。
