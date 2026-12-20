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
    val searchPlaceholder get() = t("搜索作业或课程", "Search homework or course")
    val clearSearch get() = t("清空", "Clear")
    fun filterAll(n: Int) = t("全部 $n", "All $n")
    fun filterPending(n: Int) = t("未交 $n", "Pending $n")
    fun filterSubmitted(n: Int) = t("已交 $n", "Done $n")
    fun filterHidden(n: Int) = t("已隐藏 $n", "Hidden $n")
    val noMatches get() = t("没有符合条件的作业", "No matching items")
    val hiddenLabel get() = t("已隐藏", "Hidden")
    val manualTag get() = t("手动设置", "Manual")
    val detailCourse get() = t("课程", "Course")
    val detailType get() = t("类型", "Type")
    val detailDue get() = t("截止时间", "Due")
    val detailDueTbd get() = t("未定（TBD）", "TBD (no due date)")
    val detailStatus get() = t("当前状态", "Status")
    val detailMoodleStatus get() = t("学校读取", "From Moodle")
    val statusNotSubmitted get() = t("未交", "Not handed in")
    val markSubmitted get() = t("标为已交", "Mark as done")
    val markNotSubmitted get() = t("标为未交", "Mark as pending")
    val hideItem get() = t("隐藏 / 移除", "Hide")
    val restoreAuto get() = t("恢复自动状态", "Use Moodle status")
    val openInBrowser get() = t("在浏览器打开 Moodle", "Open in Moodle")
    val close get() = t("关闭", "Close")
    val lateFilterHeading get() = t("迟交箱（Late Submission）", "Late submission dropboxes")
    val hideLateLabel get() = t("默认隐藏迟交箱", "Hide Late Submission items")
    val hideLateHelp get() = t(
        "开启后，名字含 Late Submission 的迟交箱会默认归到“已隐藏”，不会出现在小组件和未交总数里；同课程正常作业已交时，对应的迟交箱也会自动隐藏。",
        "When on, items named Late Submission move to Hidden and stay out of the widget and pending count. If the matching regular item in the same course is handed in, its late dropbox is hidden automatically.",
    )
    val remindersHeading get() = t("本地截止提醒", "Local deadline reminders")
    val remindersToggle get() = t("未交作业到期前发本地通知", "Notify before due dates")
    val remindersHelp get() = t(
        "只在手机本地发通知，不上传也不推送到外部应用。会在截止前 24 小时、6 小时、1 小时提醒有明确截止时间的未交作业；已交、已隐藏和迟交箱不会打扰你。",
        "Local notifications only—nothing is sent to external apps. Reminds you 24 h, 6 h, and 1 h before deadlines for open items with a due date. Handed-in, hidden, and Late Submission items stay quiet.",
    )
    val notificationPermissionOk get() = t("通知权限：已允许", "Notifications: Allowed")
    val notificationPermissionMissing get() = t("通知权限：未开启（收不到提醒）", "Notifications: Off (reminders won't show)")
    val allowNotifications get() = t("允许通知", "Allow notifications")
    val batteryOk get() = t("后台保活（忽略电池优化）：已加入白名单", "Battery optimization: Exempt (keep-alive active)")
    val batteryMissing get() = t("后台保活（忽略电池优化）：未开启，可能被系统休眠杀掉", "Battery optimization: Restricted (may delay refresh)")
    val allowBattery get() = t("加入电池优化白名单", "Exempt from battery optimization")
    val testReminderButton get() = t("发一条测试提醒", "Send test reminder")
    val testReminderSent get() = t("已发送测试通知", "Test reminder sent")
    val reminderChannelName get() = t("作业截止提醒", "Deadline reminders")
    val reminderChannelDesc get() = t("作业或考试快截止但还没交时在手机本地提醒", "Local alerts before open homework or exams are due")
    fun reminderTitle(remaining: String) = t("作业快截止 · 剩 $remaining", "Due soon · $remaining left")
    val testReminderTitle get() = t("作业提醒测试", "Homework reminder test")
    val testReminderBody get() = t("本地通知已就绪，未交作业到期前会在这里提醒你。", "Local notifications are ready. You'll be alerted here before deadlines.")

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
    fun widgetStatus(listCount: Int, nextCount: Int) = t(
        "桌面状态：4×2 列表已放 $listCount 个 · 2×2 倒计时已放 $nextCount 个",
        "On home screen: $listCount list (4×2) · $nextCount due-next (2×2)",
    )
    val pinRequested get() = t(
        "已向桌面发送添加请求。荣耀手机如果没有弹出确认窗，多半是被“创建桌面快捷方式”权限拦截了——点下方看荣耀手动添加步骤，或先去系统设置打开该权限。",
        "Sent the request to your home screen. If no prompt appeared (common on Honor phones), tap the guide below to add it by hand or enable the \"Create home screen shortcuts\" permission.",
    )
    val pinUnsupported get() = t("这个桌面不支持一键放置，请按上面的路径手动添加。", "This home screen can't place widgets for apps. Add it by hand as described above.")
    val widgetGuideButton get() = t("荣耀 / 华为找不到小组件？点这里看步骤", "Can't find the widget on Honor? See steps")
    val widgetGuideTitle get() = t("荣耀手机添加小组件步骤", "Adding the widget on Honor (MagicOS)")
    val widgetGuideSteps get() = t(
        "1. 最稳的手动路径（经典小工具）：\n回到桌面 → 双指捏合（两指向中间聚拢）→ 点底部「桌面卡片」→ 一路滑到最底部 → 点「经典小工具」（部分版本叫「窗口小工具」）→ 找到「作业」并拖到桌面空白处。\n\n2. 让“一键放置”生效：\n点下方「打开系统设置」→ 权限 → 开启「创建桌面快捷方式」，再回来点一键放置按钮。\n\n3. 列表里还是看不到？\n检查桌面是否开启了“锁定布局”、当前桌面是否有 4×2 空白格；刚装完 App 时锁屏再解锁或重启手机可刷新荣耀桌面缓存。",
        "1. Most reliable manual path (Classic widgets):\nGo to your home screen → pinch two fingers together → tap \"Home screen cards\" → scroll all the way down → tap \"Classic widgets\" → find \"Homework\" and drag it onto an empty spot.\n\n2. Make the one-tap buttons work:\nTap \"Open system settings\" below → Permissions → turn on \"Create home screen shortcuts\", then come back and tap the button again.\n\n3. Still missing from the list?\nCheck that home screen layout isn't locked and there is a 4×2 empty space. Locking/unlocking or rebooting after installing refreshes Honor's launcher cache.",
    )
    val gotIt get() = t("知道了", "Got it")
    val widgetPinnedToast get() = t("已添加到桌面", "Added to home screen")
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
