package app.homeworkwidget.core

/**
 * Every word the app and widgets show. Chinese when the phone's language is Chinese (any region or script),
 * English otherwise. Each text keeps both languages on one line so neither can be forgotten.
 */
class Strings private constructor(private val zh: Boolean) {
    private fun t(chinese: String, english: String) = if (zh) chinese else english

    // remaining time (pills)
    fun minutes(n: Long) = t("$n 分钟", "$n min")
    fun hours(n: Long) = t("$n 小时", "$n h")
    fun days(n: Long) = t("$n 天", "$n d")
    fun daysHours(d: Long, h: Long) = t("$d 天 $h 时", "$d d $h h")
    fun overdue(span: String) = t("已过期 $span", "$span overdue")
    val noDate get() = t("未定", "No date")

    // items
    fun kind(kind: String) = when (kind) {
        "quiz" -> t("测验", "Quiz")
        "exam" -> t("考试", "Exam")
        else -> t("作业", "Assignment")
    }
    val exam get() = t("考试", "Exam")
    val statusUnknown get() = t("状态未知", "Status unknown")
    val statusUnknownLong get() = t("交没交：状态未知", "Handed in? Unknown")
    val submitted get() = t("已交", "Handed in")
    fun leftCount(n: Int) = t("$n 项没交", "$n left")
    val allHandedIn get() = t("都交了", "All handed in")
    fun dataFrom(clock: String) = t("$clock 的数据", "Data from $clock")
    fun fetchedAt(stamp: String) = t("$stamp 读取", "Fetched $stamp")

    // list page
    val appName get() = t("作业", "Homework")
    val settings get() = t("设置", "Settings")
    val done get() = t("完成", "Done")
    val notConnected get() = t("还没连接 Moodle", "Moodle isn't connected yet")
    val goToSettings get() = t("去设置", "Open settings")
    val loading get() = t("正在读取…", "Loading…")
    val noDataPull get() = t("还没有数据，下拉刷新", "No data yet. Pull down to refresh")
    val nothingSoon get() = t("最近 30 天没有作业", "Nothing due in the next 30 days")

    // settings page
    val connectHeading get() = t("连接 Moodle", "Connect Moodle")
    val connectHelp get() = t(
        "推荐用学校账号登录：在浏览器里登录学校账号，完成后选“打开作业”。",
        "Best: sign in with your school account in the browser, then choose to open Homework when asked.",
    )
    val schoolLogin get() = t("用学校账号登录", "Sign in with school account")
    val schoolLoginReopen get() = t("重新打开登录页", "Reopen sign-in page")
    val pasteHeading get() = t("或者手动粘贴令牌", "Or paste a token")
    val pasteHelp get() = t(
        "电脑上打开 Moodle →右上角头像→偏好设置→安全密钥，复制 “Moodle mobile web service” 那一行。",
        "On a computer, open Moodle → avatar (top right) → Preferences → Security keys, and copy the \"Moodle mobile web service\" row.",
    )
    val pastePlaceholder get() = t("粘贴令牌", "Paste token")
    val saveAndRefresh get() = t("保存并刷新", "Save and refresh")
    val keywordsHeading get() = t("考试关键词", "Exam keywords")
    val keywordsHelp get() = t("名字里有这些词的算考试，标紫色。用逗号隔开。", "Names containing these words count as exams (purple). Separate with commas.")
    val saveKeywords get() = t("保存关键词", "Save keywords")
    val widgetHeading get() = t("放到桌面", "Put it on your home screen")
    val widgetHelp get() = t(
        "点下面的按钮，系统会弹出放置窗口。如果没有弹出：双指在桌面上捏合 → 桌面卡片 → 底部“经典小工具” → 作业。",
        "Tap a button below and your phone offers to place it. If nothing appears: pinch the home screen → Home screen cards → Classic widgets at the bottom → Homework.",
    )
    val addListWidget get() = t("放 4×2 列表小组件", "Add the 4×2 list widget")
    val addNextWidget get() = t("放 2×2 最近截止小组件", "Add the 2×2 due-next widget")
    val pinUnsupported get() = t("这个桌面不支持一键放置，请按上面的路径手动添加。", "This home screen can't place widgets for apps. Add it by hand as described above.")
    val loginNoReturnHelp get() = t(
        "登录页很慢？学校登录要经过美国的 Duo，手机不开 VPN 可能要等很久，开了再点上面的按钮会快很多。30 分钟内哪个页面登录完都算。登录完没跳回来，也再点一次上面的按钮。还不行就用下面的手动粘贴。",
        "Sign-in page slow? School sign-in goes through Duo in the US; without a VPN it can take a long time, so turn one on and tap the button above again. Finishing in any tab within 30 minutes counts. Signed in but not back here? Tap the button again too. If not, paste a token below.",
    )
    val backgroundHeading get() = t("让小组件按时刷新", "Keep the widget refreshing")
    val backgroundHelp get() = t(
        "荣耀手机会关掉后台的 app。打开下面的页面，把“自启动”和“后台活动”都允许，电池优化选“不允许”。",
        "Honor phones close apps in the background. On the page below, allow auto-launch and background activity, and turn battery optimization off.",
    )
    val openSystemSettings get() = t("打开系统设置", "Open system settings")
    val tokenLogHeading get() = t("令牌记录", "Token log")
    fun tokenLog(setAt: String, lastOkAt: String, invalidAt: String?) = t(
        "开始使用 $setAt　最近成功 $lastOkAt　失效 ${invalidAt ?: "未失效"}",
        "First used $setAt · Last success $lastOkAt · Expired ${invalidAt ?: "not yet"}",
    )
    val developerHeading get() = t("开发用", "Developer")
    val useDemoData get() = t("用演示数据", "Use demo data")

    // messages on the list and settings pages
    val tokenInvalidMessage get() = t("令牌失效了，请重新登录", "Token expired. Please sign in again")
    val staleMessage get() = t("这次没连上 Moodle，显示的是上次的数据", "Couldn't reach Moodle. Showing the last data")
    val loginUsed get() = t("这个登录链接已经用过了，需要的话请重新点“用学校账号登录”", "This sign-in link was already used. Tap \"Sign in with school account\" again if needed")
    val loginExpired get() = t("登录超过 30 分钟了，请重新点“用学校账号登录”", "Sign-in took more than 30 minutes. Tap \"Sign in with school account\" again")
    val loginWrongFlow get() = t("这个登录链接不是这台手机发起的，已忽略", "This sign-in link didn't start on this phone, so it was ignored")
    val loginInvalid get() = t("学校返回的登录信息看不懂，可以改用手动粘贴令牌", "The school's sign-in reply couldn't be read. You can paste a token instead")
    val loginStarted get() = t("在浏览器里登录学校账号，完成后选“打开作业”", "Sign in to your school account in the browser, then choose to open Homework")
    val tokenEmpty get() = t("令牌是空的", "The token is empty")
    val savedLoading get() = t("已保存，正在读取…", "Saved. Loading…")
    val keywordsSaved get() = t("考试关键词已保存，下次刷新生效", "Exam keywords saved. They apply from the next refresh")

    // widgets
    val widgetTitle get() = t("作业", "Homework")
    val toHandIn get() = t("项没交", "to hand in")
    val refresh get() = t("刷新", "Refresh")
    val widgetNoToken get() = t("先在 app 里连接 Moodle", "Connect Moodle in the app first")
    val widgetTokenInvalid get() = t("令牌失效，点这里重新登录", "Token expired. Tap to sign in again")
    val widgetTokenInvalidShort get() = t("令牌失效\n点这里重新登录", "Token expired\nTap to sign in")
    val widgetAllDone get() = t("都交完了", "All handed in")
    val dueNext get() = t("最近截止", "Due next")
    fun moreLeft(n: Int) = t("还有 $n 项没交", "$n more to hand in")
    val onlyThisOne get() = t("只剩这一项", "Only this one left")

    companion object {
        val CHINESE = Strings(true)
        val ENGLISH = Strings(false)

        /** BCP 47 tag of the phone's language, e.g. "zh-Hant-HK" or "en-US". */
        fun forLanguage(tag: String?): Strings = if (tag != null && tag.startsWith("zh", ignoreCase = true)) CHINESE else ENGLISH
    }
}
