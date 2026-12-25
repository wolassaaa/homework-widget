package app.homeworkwidget.core

/**
 * Every word the app and widgets show, in Simplified Chinese, Traditional Chinese, and English.
 * Keeping all three on one call site ensures none can be forgotten.
 */
class Strings private constructor(private val lang: Lang) {
    private enum class Lang { ZH_HANS, ZH_HANT, EN }

    private fun t(hans: String, hant: String, en: String) = when (lang) {
        Lang.ZH_HANS -> hans
        Lang.ZH_HANT -> hant
        Lang.EN -> en
    }

    // remaining time (pills)
    fun minutes(n: Long) = t("$n 分钟", "$n 分鐘", "$n min")
    fun hours(n: Long) = t("$n 小时", "$n 小時", "$n h")
    fun days(n: Long) = t("$n 天", "$n 天", "$n d")
    fun daysHours(d: Long, h: Long) = t("$d 天 $h 时", "$d 天 $h 時", "$d d $h h")
    fun overdue(span: String) = t("已过期 $span", "已逾期 $span", "$span overdue")
    val noDate get() = t("未定", "未定", "No date")
    val unitMin get() = t("分钟", "分鐘", "min")
    val unitHour get() = t("小时", "小時", "h")
    val unitDay get() = t("天", "天", "d")
    fun unitDayPlusHours(h: Long) = t("天 ${h}时", "天 ${h}時", "d ${h}h")
    fun overdueUnit(unit: String) = t("$unit · 已过期", "$unit · 已逾期", "$unit overdue")
    fun dueClockToday(hm: String) = t("今天 $hm", "今天 $hm", "Today $hm")
    fun dueClockTomorrow(hm: String) = t("明天 $hm", "明天 $hm", "Tomorrow $hm")
    val labelToday get() = t("今天", "今天", "Today")
    val labelTomorrow get() = t("明天", "明天", "Tmrw")

    // items
    fun kind(kind: String) = when (kind) {
        "quiz" -> t("测验", "測驗", "Quiz")
        "exam" -> t("考试", "考試", "Exam")
        else -> t("作业", "功課", "Assignment")
    }
    val exam get() = t("考试", "考試", "Exam")
    val statusUnknown get() = t("状态未知", "狀態未知", "Status unknown")
    val statusUnknownLong get() = t("交没交：状态未知", "交了嗎：狀態未知", "Handed in? Unknown")
    val submitted get() = t("已交", "已交", "Handed in")
    fun leftCount(n: Int) = t("$n 项没交", "$n 項未交", "$n left")
    val allHandedIn get() = t("都交了", "全交了", "All handed in")
    fun dataFrom(clock: String) = t("$clock 的数据", "$clock 的資料", "Data from $clock")
    fun fetchedAt(stamp: String) = t("$stamp 读取", "$stamp 讀取", "Fetched $stamp")

    // list page
    val appName get() = t("作业", "功課", "Homework")
    val settings get() = t("设置", "設定", "Settings")
    val done get() = t("完成", "完成", "Done")
    val notConnected get() = t("还没连接 Moodle", "尚未連接 Moodle", "Moodle isn't connected yet")
    val goToSettings get() = t("去设置", "前往設定", "Open settings")
    val loading get() = t("正在读取…", "正在讀取…", "Loading…")
    val noDataPull get() = t("还没有数据，下拉刷新", "還沒有資料，下拉重新整理", "No data yet. Pull down to refresh")
    val nothingSoon get() = t("最近 30 天没有作业", "最近 30 天沒有功課", "Nothing due in the next 30 days")
    val searchPlaceholder get() = t("搜索作业或课程", "搜尋功課或課程", "Search homework or course")
    val clearSearch get() = t("清空", "清除", "Clear")
    fun filterAll(n: Int) = t("全部 $n", "全部 $n", "All $n")
    fun filterPending(n: Int) = t("未交 $n", "未交 $n", "Pending $n")
    fun filterSubmitted(n: Int) = t("已交 $n", "已交 $n", "Done $n")
    fun filterHidden(n: Int) = t("已隐藏 $n", "已隱藏 $n", "Hidden $n")
    val noMatches get() = t("没有符合条件的作业", "沒有符合條件的功課", "No matching items")
    val hiddenLabel get() = t("已隐藏", "已隱藏", "Hidden")
    val manualTag get() = t("手动设置", "手動設定", "Manual")
    val detailCourse get() = t("课程", "課程", "Course")
    val detailType get() = t("类型", "類型", "Type")
    val detailWeight get() = t("总评占比", "總評佔比", "Weight")
    val detailCategory get() = t("成绩册分类", "成績冊分類", "Grade category")
    val detailDue get() = t("截止时间", "截止時間", "Due")
    val detailDueTbd get() = t("未定（TBD）", "未定（TBD）", "TBD (no due date)")
    val detailStatus get() = t("当前状态", "目前狀態", "Status")
    val detailMoodleStatus get() = t("学校读取", "學校讀取", "From Moodle")
    val statusNotSubmitted get() = t("未交", "未交", "Not handed in")
    val markSubmitted get() = t("标为已交", "標為已交", "Mark as done")
    val markNotSubmitted get() = t("标为未交", "標為未交", "Mark as pending")
    val hideItem get() = t("隐藏 / 移除", "隱藏 / 移除", "Hide")
    val restoreAuto get() = t("恢复自动状态", "恢復自動狀態", "Use Moodle status")
    val openInBrowser get() = t("在浏览器打开 Moodle", "在瀏覽器開啟 Moodle", "Open in Moodle")
    val close get() = t("关闭", "關閉", "Close")

    // language settings
    val languageHeading get() = t("显示语言", "顯示語言", "Language")
    val langSystem get() = t("跟随系统", "跟隨系統", "System")
    val langZhHans get() = "简体中文"
    val langZhHant get() = "繁體中文"
    val langEn get() = "English"

    // late filter & reminders
    val lateFilterHeading get() = t("迟交箱（Late Submission）", "遲交箱（Late Submission）", "Late submission dropboxes")
    val hideLateLabel get() = t("默认隐藏迟交箱", "預設隱藏遲交箱", "Hide Late Submission items")
    val hideLateHelp get() = t(
        "开启后，名字含 Late Submission 的迟交箱会默认归到“已隐藏”，不会出现在小组件和未交总数里；同课程正常作业已交时，对应的迟交箱也会自动隐藏。",
        "開啟後，名稱含 Late Submission 的遲交箱會預設歸到「已隱藏」，不會出現在小工具和未交總數裡；同課程正常功課已交時，對應的遲交箱也會自動隱藏。",
        "When on, items named Late Submission move to Hidden and stay out of the widget and pending count. If the matching regular item in the same course is handed in, its late dropbox is hidden automatically.",
    )
    val remindersHeading get() = t("本地截止提醒", "本機截止提醒", "Local deadline reminders")
    val remindersToggle get() = t("未交作业到期前发本地通知", "未交功課到期前發送本機通知", "Notify before due dates")
    val remindersHelp get() = t(
        "只在手机本地发通知，不上传也不推送到外部应用。会在截止前 24 小时、6 小时、1 小时提醒有明确截止时间的未交作业；已交、已隐藏和迟交箱不会打扰你。",
        "只在手機本機發通知，不上傳也不推送到外部應用。會在截止前 24 小時、6 小時、1 小時提醒有明確截止時間的未交功課；已交、已隱藏和遲交箱不會打擾你。",
        "Local notifications only—nothing is sent to external apps. Reminds you 24 h, 6 h, and 1 h before deadlines for open items with a due date. Handed-in, hidden, and Late Submission items stay quiet.",
    )
    val notificationPermissionOk get() = t("通知权限：已允许", "通知權限：已允許", "Notifications: Allowed")
    val notificationPermissionMissing get() = t("通知权限：未开启（收不到提醒）", "通知權限：未開啟（收不到提醒）", "Notifications: Off (reminders won't show)")
    val allowNotifications get() = t("允许通知", "允許通知", "Allow notifications")
    val batteryOk get() = t("后台保活（忽略电池优化）：已加入白名单", "背景保活（忽略電池最佳化）：已加入白名單", "Battery optimization: Exempt (keep-alive active)")
    val batteryMissing get() = t("后台保活（忽略电池优化）：未开启，可能被系统休眠杀掉", "背景保活（忽略電池最佳化）：未開啟，可能被系統休眠關閉", "Battery optimization: Restricted (may delay refresh)")
    val allowBattery get() = t("加入电池优化白名单", "加入電池最佳化白名單", "Exempt from battery optimization")
    val testReminderButton get() = t("发一条测试提醒", "發一條測試提醒", "Send test reminder")
    val testReminderSent get() = t("已发送测试通知", "已發送測試通知", "Test reminder sent")
    val reminderChannelName get() = t("作业截止提醒", "功課截止提醒", "Deadline reminders")
    val reminderChannelDesc get() = t("作业或考试快截止但还没交时在手机本地提醒", "功課或考試快截止但尚未繳交時在手機本機提醒", "Local alerts before open homework or exams are due")
    fun reminderTitle(remaining: String) = t("作业快截止 · 剩 $remaining", "功課快截止 · 剩 $remaining", "Due soon · $remaining left")
    val testReminderTitle get() = t("作业提醒测试", "功課提醒測試", "Homework reminder test")
    val testReminderBody get() = t("本地通知已就绪，未交作业到期前会在这里提醒你。", "本機通知已就緒，未交功課到期前會在這裡提醒你。", "Local notifications are ready. You'll be alerted here before deadlines.")

    // settings page
    val connectHeading get() = t("连接 Moodle", "連接 Moodle", "Connect Moodle")
    val connectHelp get() = t(
        "推荐用学校账号登录：在浏览器里登录学校账号，完成后选“打开作业”。",
        "建議用學校帳號登入：在瀏覽器裡登入學校帳號，完成後選「開啟功課」。",
        "Best: sign in with your school account in the browser, then choose to open Homework when asked.",
    )
    val schoolLogin get() = t("用学校账号登录", "用學校帳號登入", "Sign in with school account")
    val schoolLoginReopen get() = t("重新打开登录页", "重新開啟登入頁", "Reopen sign-in page")
    val pasteHeading get() = t("或者手动粘贴令牌", "或者手動貼上權杖", "Or paste a token")
    val pasteHelp get() = t(
        "电脑上打开 Moodle →右上角头像→偏好设置→安全密钥，复制 “Moodle mobile web service” 那一行。",
        "電腦上開啟 Moodle → 右上角頭像 → 偏好設定 → 安全金鑰，複製「Moodle mobile web service」那一行。",
        "On a computer, open Moodle → avatar (top right) → Preferences → Security keys, and copy the \"Moodle mobile web service\" row.",
    )
    val pastePlaceholder get() = t("粘贴令牌", "貼上權杖", "Paste token")
    val saveAndRefresh get() = t("保存并刷新", "儲存並重新整理", "Save and refresh")
    val keywordsHeading get() = t("考试关键词", "考試關鍵字", "Exam keywords")
    val keywordsHelp get() = t(
        "名字或成绩册分类里有这些词的算考试，标紫色。用逗号隔开。",
        "名稱或成績冊分類裡有這些詞的算考試，標紫色。用逗號隔開。",
        "Names or grade categories containing these words count as exams (purple). Separate with commas.",
    )
    val saveKeywords get() = t("保存关键词", "儲存關鍵字", "Save keywords")
    val widgetHeading get() = t("桌面小组件（5 款精选 Material 风格）", "桌面小工具（5 款精選 Material 風格）", "Home widgets (5 Material styles)")
    val widgetHelp get() = t(
        "点下面的按钮，系统会弹出放置窗口。如果没有弹出：双指在桌面上捏合 → 桌面卡片 → 底部“经典小工具” → 作业。",
        "點下面的按鈕，系統會彈出放置視窗。如果沒有彈出：雙指在桌面上捏合 → 桌面卡片 → 底部「經典小工具」→ 功課。",
        "Tap a button below and your phone offers to place it. If nothing appears: pinch the home screen → Home screen cards → Classic widgets at the bottom → Homework.",
    )
    val addMiniWidget get() = t("放 2×1 迷你倒计时胶囊", "放 2×1 迷你倒數膠囊", "Add 2×1 mini countdown")
    val addStripWidget get() = t("放 4×1 紧凑单行横条", "放 4×1 精簡單行橫條", "Add 4×1 compact strip")
    val addSplitWidget get() = t("放 4×2 倒计时双卡并排", "放 4×2 倒數雙卡並排", "Add 4×2 dual countdown")
    val addTimelineWidget get() = t("放 4×2 日程时间轴卡片", "放 4×2 日程時間軸卡片", "Add 4×2 schedule timeline")
    val addListWidget get() = t("放 4×2 列表小组件", "放 4×2 列表小工具", "Add 4×2 list widget")
    val addLargeWidget get() = t("放 4×4 全览大卡片", "放 4×4 全覽大卡片", "Add 4×4 overview card")
    val addNextWidget get() = t("放 2×2 最近截止小组件", "放 2×2 最近截止小工具", "Add 2×2 due-next widget")
    val addExamsWidget get() = t("放 2×2 考试倒计时专卡", "放 2×2 考試倒數專卡", "Add 2×2 exams countdown")
    val addGradeTrendWidget get() = t("放 4×2 成绩折线 & 预估 GPA", "放 4×2 成績折線 & 預估 GPA", "Add 4×2 grade trend & GPA")
    fun widgetStatus(listCount: Int, nextCount: Int) = t(
        "桌面状态：4×2 列表已放 $listCount 个 · 2×2 倒计时已放 $nextCount 个",
        "桌面狀態：4×2 列表已放 $listCount 個 · 2×2 倒數已放 $nextCount 個",
        "On home screen: $listCount list (4×2) · $nextCount due-next (2×2)",
    )
    fun widgetStatusTotal(total: Int) = t(
        "桌面已放置 $total 个作业小组件",
        "桌面已放置 $total 個功課小工具",
        "$total homework widget(s) on home screen",
    )
    val pinRequested get() = t(
        "已向桌面发送添加请求。荣耀手机如果没有弹出确认窗，多半是被“创建桌面快捷方式”权限拦截了——点下方看荣耀手动添加步骤，或先去系统设置打开该权限。",
        "已向桌面發送新增請求。榮耀手機如果沒有彈出確認視窗，多半是被「建立桌面捷徑」權限攔截了——點下方看榮耀手動新增步驟，或先去系統設定開啟該權限。",
        "Sent the request to your home screen. If no prompt appeared (common on Honor phones), tap the guide below to add it by hand or enable the \"Create home screen shortcuts\" permission.",
    )
    val pinUnsupported get() = t(
        "这个桌面不支持一键放置，请按上面的路径手动添加。",
        "這個桌面不支援一鍵放置，請按上面的路徑手動新增。",
        "This home screen can't place widgets for apps. Add it by hand as described above.",
    )
    val widgetGuideButton get() = t("荣耀 / 华为找不到小组件？点这里看步骤", "榮耀 / 華為找不到小工具？點這裡看步驟", "Can't find the widget on Honor? See steps")
    val widgetGuideTitle get() = t("荣耀手机添加小组件步骤", "榮耀手機新增小工具步驟", "Adding the widget on Honor (MagicOS)")
    val widgetGuideSteps get() = t(
        "1. 最稳的手动路径（经典小工具）：\n回到桌面 → 双指捏合（两指向中间聚拢）→ 点底部「桌面卡片」→ 一路滑到最底部 → 点「经典小工具」（部分版本叫「窗口小工具」）→ 找到「作业」并拖到桌面空白处。\n\n2. 让“一键放置”生效：\n点下方「打开系统设置」→ 权限 → 开启「创建桌面快捷方式」，再回来点一键放置按钮。\n\n3. 列表里还是看不到？\n检查桌面是否开启了“锁定布局”、当前桌面是否有空白格；刚装完 App 时锁屏再解锁或重启手机可刷新荣耀桌面缓存。",
        "1. 最穩的手動路徑（經典小工具）：\n回到桌面 → 雙指捏合（兩指向中間聚攏）→ 點底部「桌面卡片」→ 一路滑到最底部 → 點「經典小工具」（部分版本叫「視窗小工具」）→ 找到「功課」並拖到桌面空白處。\n\n2. 讓「一鍵放置」生效：\n點下方「開啟系統設定」→ 權限 → 開啟「建立桌面捷徑」，再回來點一鍵放置按鈕。\n\n3. 列表裡還是看不到？\n檢查桌面是否開啟了「鎖定版面」、目前桌面是否有空白格；剛裝完 App 時鎖屏再解鎖或重開機可重新整理榮耀桌面快取。",
        "1. Most reliable manual path (Classic widgets):\nGo to your home screen → pinch two fingers together → tap \"Home screen cards\" → scroll all the way down → tap \"Classic widgets\" → find \"Homework\" and drag it onto an empty spot.\n\n2. Make the one-tap buttons work:\nTap \"Open system settings\" below → Permissions → turn on \"Create home screen shortcuts\", then come back and tap the button again.\n\n3. Still missing from the list?\nCheck that home screen layout isn't locked and there is empty space. Locking/unlocking or rebooting after installing refreshes Honor's launcher cache.",
    )
    val gotIt get() = t("知道了", "知道了", "Got it")
    val widgetPinnedToast get() = t("已添加到桌面", "已新增到桌面", "Added to home screen")
    val loginNoReturnHelp get() = t(
        "登录页很慢？学校登录要经过美国的 Duo，手机不开 VPN 可能要等很久，开了再点上面的按钮会快很多。30 分钟内哪个页面登录完都算。登录完没跳回来，也再点一次上面的按钮。还不行就用下面的手动粘贴。",
        "登入頁很慢？學校登入要經過美國的 Duo，手機不開 VPN 可能要等很久，開了再點上面的按鈕會快很多。30 分鐘內哪個頁面登入完都算。登入完沒跳回來，也再點一次上面的按鈕。還不行就用下面的手動貼上。",
        "Sign-in page slow? School sign-in goes through Duo in the US; without a VPN it can take a long time, so turn one on and tap the button above again. Finishing in any tab within 30 minutes counts. Signed in but not back here? Tap the button again too. If not, paste a token below.",
    )
    val backgroundHeading get() = t("让小组件按时刷新", "讓小工具按時重新整理", "Keep the widget refreshing")
    val backgroundHelp get() = t(
        "荣耀手机会关掉后台的 app。打开下面的页面，把“自启动”和“后台活动”都允许，电池优化选“不允许”。",
        "榮耀手機會關閉背景的 app。開啟下面的頁面，把「自動啟動」和「背景活動」都允許，電池最佳化選「不允許」。",
        "Honor phones close apps in the background. On the page below, allow auto-launch and background activity, and turn battery optimization off.",
    )
    val openSystemSettings get() = t("打开系统设置", "開啟系統設定", "Open system settings")
    val tokenLogHeading get() = t("令牌记录", "權杖記錄", "Token log")
    fun tokenLog(setAt: String, lastOkAt: String, invalidAt: String?) = t(
        "开始使用 $setAt　最近成功 $lastOkAt　失效 ${invalidAt ?: "未失效"}",
        "開始使用 $setAt　最近成功 $lastOkAt　失效 ${invalidAt ?: "未失效"}",
        "First used $setAt · Last success $lastOkAt · Expired ${invalidAt ?: "not yet"}",
    )
    val developerHeading get() = t("开发用", "開發用", "Developer")
    val useDemoData get() = t("用演示数据", "使用示範資料", "Use demo data")

    // messages on the list and settings pages
    val tokenInvalidMessage get() = t("令牌失效了，请重新登录", "權杖已失效，請重新登入", "Token expired. Please sign in again")
    val staleMessage get() = t("这次没连上 Moodle，显示的是上次的数据", "這次沒連上 Moodle，顯示的是上次的資料", "Couldn't reach Moodle. Showing the last data")
    val loginUsed get() = t("这个登录链接已经用过了，需要的话请重新点“用学校账号登录”", "這個登入連結已經用過了，需要的話請重新點「用學校帳號登入」", "This sign-in link was already used. Tap \"Sign in with school account\" again if needed")
    val loginExpired get() = t("登录超过 30 分钟了，请重新点“用学校账号登录”", "登入超過 30 分鐘了，請重新點「用學校帳號登入」", "Sign-in took more than 30 minutes. Tap \"Sign in with school account\" again")
    val loginWrongFlow get() = t("这个登录链接不是这台手机发起的，已忽略", "這個登入連結不是這支手機發起的，已忽略", "This sign-in link didn't start on this phone, so it was ignored")
    val loginInvalid get() = t("学校返回的登录信息看不懂，可以改用手动粘贴令牌", "學校回傳的登入資訊無法辨識，可以改用手動貼上權杖", "The school's sign-in reply couldn't be read. You can paste a token instead")
    val loginStarted get() = t("在浏览器里登录学校账号，完成后选“打开作业”", "在瀏覽器裡登入學校帳號，完成後選「開啟功課」", "Sign in to your school account in the browser, then choose to open Homework")
    val tokenEmpty get() = t("令牌是空的", "權杖是空的", "The token is empty")
    val savedLoading get() = t("已保存，正在读取…", "已儲存，正在讀取…", "Saved. Loading…")
    val keywordsSaved get() = t("考试关键词已保存，下次刷新生效", "考試關鍵字已儲存，下次重新整理生效", "Exam keywords saved. They apply from the next refresh")

    // widgets
    val widgetTitle get() = t("作业", "功課", "Homework")
    val toHandIn get() = t("项没交", "項未交", "to hand in")
    val refresh get() = t("刷新", "重新整理", "Refresh")
    val widgetNoToken get() = t("先在 app 里连接 Moodle", "先在 app 裡連接 Moodle", "Connect Moodle in the app first")
    val widgetTokenInvalid get() = t("令牌失效，点这里重新登录", "權杖失效，點這裡重新登入", "Token expired. Tap to sign in again")
    val widgetTokenInvalidShort get() = t("令牌失效\n点这里重新登录", "權杖失效\n點這裡重新登入", "Token expired\nTap to sign in")
    val widgetAllDone get() = t("都交完了", "全交完了", "All handed in")
    val dueNext get() = t("最近截止", "最近截止", "Due next")
    fun moreLeft(n: Int) = t("还有 $n 项没交", "還有 $n 項未交", "$n more to hand in")
    val onlyThisOne get() = t("只剩这一项", "只剩這一項", "Only this one left")
    val examsHeading get() = t("近期考试", "近期考試", "Next exam")
    val timelineHeading get() = t("截止日程", "截止日程", "Deadlines")
    val gradesNav get() = t("成绩与 GPA", "成績與 GPA", "Grades & GPA")
    val gradesShort get() = t("成绩", "成績", "Grades")
    val gpaEstimateTitle get() = t("预估绩点（HKBU 4.0）", "預估績點（HKBU 4.0）", "Estimated GPA (HKBU 4.0)")
    val gpaScale85 get() = t("85 分起 A", "85 分起 A", "A ≥ 85")
    val gpaScale90 get() = t("90 分起 A", "90 分起 A", "A ≥ 90")
    fun gpaRange(low: String, high: String) = t("分布估算区间：$low ~ $high", "分佈估算區間：$low ~ $high", "Estimated range: $low – $high")
    fun gpaAvgLine(avg: String, count: Int) = t("已出分 $count 项 · 加权均分 $avg", "已出分 $count 項 · 加權均分 $avg", "$count graded · weighted avg $avg")
    val gradeTrendTitle get() = t("成绩走势折线", "成績走勢折線", "Grade trend")
    val gradeTrendEmpty get() = t("Moodle 成绩册里还没有已出分项目", "Moodle 成績冊裡還沒有已出分項目", "No graded items in Moodle gradebook yet")
    val whatIfTitle get() = t("期末 / 未出分假设模拟", "期末 / 未出分假設模擬", "What-if final simulator")
    val whatIfToggle get() = t("按滑块预测剩余权重分数", "按滑桿預測剩餘權重分數", "Simulate remaining weight")
    fun whatIfScoreLabel(pct: Int) = t("假设剩余未出分项平均拿 $pct%", "假設剩餘未出分項平均拿 $pct%", "Assume $pct% on remaining weight")
    val courseGpaHeading get() = t("各科预估与分布", "各科預估與分佈", "Course breakdown")
    fun courseWeightMeta(gradedPct: Int, remPct: Int) = t("已评 $gradedPct% · 剩余 $remPct%", "已評 $gradedPct% · 剩餘 $remPct%", "Graded $gradedPct% · left $remPct%")
    val workloadTitle get() = t("未来 14 天截止负荷折线", "未來 14 天截止負荷折線", "14-day deadline load")
    fun workloadPeak(date: String, count: Int) = t("高峰日：$date（$count 项）", "高峰日：$date（$count 項）", "Peak: $date ($count due)")
    val workloadCalm get() = t("未来 14 天暂无截止项", "未來 14 天暫無截止項", "No deadlines in next 14 days")
    val gradeWidgetSubtitle get() = t("走势与预估 GPA", "走勢與預估 GPA", "Trend & Est. GPA")
    val gradesPrivacyHeading get() = t("成绩与 GPA 显示", "成績與 GPA 顯示", "Grades & GPA visibility")
    val showGradesLabel get() = t("显示成绩折线与预估 GPA", "顯示成績折線與預估 GPA", "Show grade trends & GPA")
    val showGradesHelp get() = t(
        "关闭后，主界面会隐藏“成绩”入口，桌面 GPA 小组件也会隐藏具体分数与折线（防旁人看到）。",
        "關閉後，主畫面會隱藏「成績」入口，桌面 GPA 小工具也會隱藏具體分數與折線（防旁人看到）。",
        "When off, the Grades tab is hidden and the GPA widget masks your scores and chart.",
    )
    val gradesHiddenWidget get() = t("成绩与 GPA 已隐藏 · 点此在设置中开启", "成績與 GPA 已隱藏 · 點此在設定中開啟", "Grades hidden · Tap to enable in Settings")
    val hideCourseAction get() = t("隐藏", "隱藏", "Hide")
    val hiddenCoursesHeading get() = t("已隐藏课程（不计入 GPA，点击恢复）", "已隱藏課程（不計入 GPA，點擊恢復）", "Hidden courses (excluded from GPA, tap to restore)")
    val navTasks get() = t("待办", "待辦", "Tasks")
    val navGrades get() = t("成绩", "成績", "Grades")
    val navWidgets get() = t("小组件", "小工具", "Widgets")
    val navSettings get() = t("设置", "設定", "Settings")
    val widgetsPageTitle get() = t("桌面小组件", "桌面小工具", "Widgets")
    val widgetDescStrip get() = t("单行紧迫色条 + 未交数 + 倒计时胶囊，最省桌面空间", "單行緊迫色條 + 未交數 + 倒數膠囊，最省桌面空間", "Compact 1-row bar with urgency stripe and countdown")
    val widgetDescSplit get() = t("左最急作业 + 右最近考试，双卡并排一眼兼顾", "左最急功課 + 右最近考試，雙卡並排一眼兼顧", "Side-by-side cards for nearest task and next exam")
    val widgetDescTimeline get() = t("Google 日历风格日期牌，按天排程一目了然", "Google 日曆風格日期牌，按天排程一目了然", "Calendar-style date chips sorted by deadline")
    val widgetDescLarge get() = t("双 KPI 统计仪表盘 + 完整任务列表，适合主屏大卡", "雙 KPI 統計儀表板 + 完整任務清單，適合主屏大卡", "Full dashboard with KPI cards and scrollable task list")
    val widgetDescGrade get() = t("平滑成绩走势折线 + HKBU 4.0 预估 GPA（支持隐私隐藏）", "平滑成績走勢折線 + HKBU 4.0 預估 GPA（支援隱私隱藏）", "Grade trend line chart & estimated GPA (privacy-aware)")
    fun weightEarnedLost(earned: String, lost: String, rem: Int) = t(
        "已到手 $earned 分 · 已丢 $lost 分 · 未评 $rem%",
        "已到手 $earned 分 · 已丟 $lost 分 · 未評 $rem%",
        "Earned $earned · Lost $lost · Left $rem%",
    )
    fun needForA(targetPct: Int, needed: Int) = when {
        needed <= 0 -> t("已提前锁定 A（≥$targetPct 分）", "已提前鎖定 A（≥$targetPct 分）", "A (≥$targetPct%) already locked in")
        needed > 100 -> t("按当前权重剩余项拿满也难到 $targetPct 分", "按目前權重剩餘項拿滿也難到 $targetPct 分", "A (≥$targetPct%) unreachable with remaining weight")
        else -> t("拿 A（$targetPct 分）剩余项均分需 ≥ $needed%", "拿 A（$targetPct 分）剩餘項均分需 ≥ $needed%", "Need ≥ $needed% on remaining weight for A ($targetPct%)")
    }
    val itemImpactHigh get() = t("提分", "提分", "Boost")
    val itemImpactLow get() = t("丢分", "丟分", "Drag")
    val itemUngraded get() = t("未出分", "未出分", "Pending")
    val permHeading get() = t("Moodle Key 只读权限自检", "Moodle Key 唯讀權限自檢", "Moodle Key permissions")
    val permHelp get() = t(
        "只读查询学校服务器对当前 Key 开放了哪些 Web Service 接口，方便确认还能扩展哪些只读数据（绝不上传令牌）。",
        "唯讀查詢學校伺服器對目前 Key 開放了哪些 Web Service 介面，方便確認還能擴充哪些唯讀資料（絕不上傳權杖）。",
        "Read-only check of which Web Service functions your school server enables for this key (never uploads your token).",
    )
    val permCheckButton get() = t("查看此 Key 的只读权限清单", "查看此 Key 的唯讀權限清單", "Inspect read-only permissions")
    val permChecking get() = t("正在查询学校服务器权限…", "正在查詢學校伺服器權限…", "Checking server permissions…")
    val permCopyButton get() = t("复制权限摘要", "複製權限摘要", "Copy summary")
    val permCopiedToast get() = t("已复制权限清单（不含令牌）", "已複製權限清單（不含權杖）", "Copied permission summary (no token)")
    fun permSummaryLine(total: Int, ro: Int) = t("共开放 $total 个接口 · 其中纯读取 $ro 个", "共開放 $total 個介面 · 其中純讀取 $ro 個", "$total functions total · $ro read-only")
    fun permGroupName(id: String) = when (id) {
        "grades" -> t("成绩与绩点", "成績與績點", "Grades & GPA")
        "assessments" -> t("作业与考试", "功課與考試", "Assignments & Quizzes")
        "courses" -> t("课程与完成度", "課程與完成度", "Courses & Completion")
        "notices" -> t("日历与公告通知", "日曆與公告通知", "Calendar & Notices")
        else -> t("其他只读接口", "其他唯讀介面", "Other read-only")
    }
    val announcementsHeading get() = t("最新课程公告", "最新課程公告", "Course announcements")
    val announcementOpenMoodle get() = t("在浏览器查看原帖", "在瀏覽器查看原帖", "Open post in Moodle")
    val gradeDetailScore get() = t("得分", "得分", "Score")
    val gradeDetailAvg get() = t("班级均分", "班級均分", "Class average")
    val gradeDetailContrib get() = t("总评贡献", "總評貢獻", "Course total contribution")
    val gradeDetailLetter get() = t("官方等级", "官方等級", "Official grade")
    val gradeDetailFeedback get() = t("老师评语", "老師評語", "Teacher feedback")
    val gradeDetailNoFeedback get() = t("老师未填写文字评语", "老師未填寫文字評語", "No written feedback from teacher")
    val officialTotalLabel get() = t("官方总评", "官方總評", "Official total")
    val sortByCourse get() = t("按课程", "按課程", "By course")
    val sortByDue get() = t("按截止", "按截止", "By due date")
    fun gradeVsAvg(diff: Int) = when {
        diff > 0 -> t("高于班均分 +$diff%", "高於班均分 +$diff%", "+$diff% vs class avg")
        diff < 0 -> t("低于班均分 $diff%", "低於班均分 $diff%", "$diff% vs class avg")
        else -> t("与班均分持平", "與班均分持平", "On par with class avg")
    }
    val noExams get() = t("近期无考试", "近期無考試", "No upcoming exams")
    fun moreExams(n: Int) = t("还有 $n 场考试", "還有 $n 場考試", "$n more exams")
    fun summaryBreakdown(exams: Int, others: Int) = when {
        exams > 0 && others > 0 -> t("$exams 场考试 · $others 项作业", "$exams 場考試 · $others 項功課", "$exams exam · $others other")
        exams > 0 -> t("$exams 场考试", "$exams 場考試", "$exams exam")
        else -> t("$others 项作业", "$others 項功課", "$others tasks")
    }

    companion object {
        val CHINESE = Strings(Lang.ZH_HANS)
        val TRADITIONAL = Strings(Lang.ZH_HANT)
        val ENGLISH = Strings(Lang.EN)

        /** BCP 47 tag, e.g. "zh-Hans", "zh-Hant-HK", "zh-TW", "en-US". */
        fun forLanguage(tag: String?): Strings {
            if (tag == null) return ENGLISH
            val lower = tag.lowercase()
            if (!lower.startsWith("zh")) return ENGLISH
            if ("hant" in lower || "-tw" in lower || "-hk" in lower || "-mo" in lower || "_tw" in lower || "_hk" in lower || "_mo" in lower) {
                return TRADITIONAL
            }
            return CHINESE
        }
    }
}
