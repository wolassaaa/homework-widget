using System;
using System.Globalization;

namespace HomeworkWidget.Core
{
    /// <summary>Every word the widget shows. Chinese when the Windows display language is Chinese, English otherwise.</summary>
    public sealed class Strings
    {
        public static Strings For(string cultureName) =>
            cultureName != null && cultureName.StartsWith("zh", StringComparison.OrdinalIgnoreCase) ? Chinese : English;

        /// <summary>HW_LANG (zh / en) overrides the Windows display language, for checking the other language.</summary>
        public static Strings Current => For(Environment.GetEnvironmentVariable("HW_LANG") ?? CultureInfo.CurrentUICulture.Name);

        public string AppName { get; private set; }
        public string Settings { get; private set; }
        public string ConnectHeading { get; private set; }
        public string ConnectHelp { get; private set; }
        public string SchoolLogin { get; private set; }
        public string SchoolLoginReopen { get; private set; }
        public string PasteHeading { get; private set; }
        public string PasteHelp { get; private set; }
        public string SaveAndRefresh { get; private set; }
        public string Connecting { get; private set; }
        public string KeywordsHeading { get; private set; }
        public string KeywordsHelp { get; private set; }
        public string OpenAtLogin { get; private set; }
        public string SaveSettings { get; private set; }
        public string Saved { get; private set; }
        public string TokenLogHeading { get; private set; }
        public string Back { get; private set; }
        public string Pin { get; private set; }
        public string ShowHide { get; private set; }
        public string Refresh { get; private set; }
        public string Refreshing { get; private set; }
        public string Quit { get; private set; }
        public string StaleRetry { get; private set; }
        public string TokenInvalidBanner { get; private set; }
        public string NothingDue { get; private set; }
        public string AllHandedIn { get; private set; }
        public string NoDueDate { get; private set; }
        public string Submitted { get; private set; }
        public string StatusUnknown { get; private set; }
        public string NotInvalid { get; private set; }
        public string LoginOpened { get; private set; }
        public string LoginTimeout { get; private set; }
        public string LoginReading { get; private set; }
        public string LoginConnected { get; private set; }
        public string LoginRejected { get; private set; }
        public string LoginOffline { get; private set; }
        public string LoginUnreadable { get; private set; }
        public string LoginExpired { get; private set; }
        public string LoginFailed { get; private set; }
        public string OpenWidgetFirst { get; private set; }
        public string SchemeName { get; private set; }

        private Func<long, string> _minutes, _hours, _days, _leftTitle, _coursesTitle, _courseLeft;
        private Func<long, long, string> _daysHours;
        private Func<string, string> _overdue, _updated, _staleSince, _bucket, _kind;
        private Func<string, string, string, string> _tokenLog;

        public string Minutes(long n) => _minutes(n);
        public string Hours(long n) => _hours(n);
        public string Days(long n) => _days(n);
        public string DaysHours(long d, long h) => _daysHours(d, h);
        public string Overdue(string span) => _overdue(span);
        /// <summary>overdue / today / week / later (Present.BucketOrder).</summary>
        public string Bucket(string code) => _bucket(code);
        public string Kind(string kind) => _kind(kind ?? "");
        public string LeftTitle(long n) => _leftTitle(n);
        public string CoursesTitle(long n) => _coursesTitle(n);
        public string CourseLeft(long n) => _courseLeft(n);
        public string UpdatedAt(long fetchedAt) => _updated(Clock(fetchedAt));
        public string Banner(long? staleSince) => staleSince.HasValue ? _staleSince(Clock(staleSince.Value)) : StaleRetry;
        public string TokenLog(long? setAt, long? lastOkAt, long? invalidAt) =>
            _tokenLog(Stamp(setAt), Stamp(lastOkAt), invalidAt.HasValue ? Stamp(invalidAt) : NotInvalid);

        private static string Clock(long t) => DateTimeOffset.FromUnixTimeSeconds(t).ToLocalTime().ToString("HH:mm", CultureInfo.InvariantCulture);
        private static string Stamp(long? t) => t.HasValue ? DateTimeOffset.FromUnixTimeSeconds(t.Value).ToLocalTime().ToString("M/d HH:mm", CultureInfo.InvariantCulture) : "—";

        private Strings() { }

        public static readonly Strings Chinese = new Strings
        {
            AppName = "作业小组件",
            Settings = "设置",
            ConnectHeading = "连接 Moodle",
            ConnectHelp = "会打开一个单独的 Edge 窗口，你在里面自己登录学校账号。登录完成后浏览器会问要不要打开作业小组件，选“打开”。",
            SchoolLogin = "用学校账号登录",
            SchoolLoginReopen = "重新打开登录窗口",
            PasteHeading = "或者手动粘贴令牌",
            PasteHelp = "在 buelearning.hkbu.edu.hk 点右上角头像 → 偏好设置 → 安全密钥，复制 “Moodle mobile web service” 那一行的密钥。令牌只加密保存在这台电脑上。",
            SaveAndRefresh = "保存并刷新",
            Connecting = "正在连接…",
            KeywordsHeading = "考试关键词",
            KeywordsHelp = "名称里含这些词的作业或测验会标成考试（紫圈），用逗号分隔。",
            OpenAtLogin = "开机自动启动",
            SaveSettings = "保存设置",
            Saved = "已保存",
            TokenLogHeading = "令牌记录",
            Back = "返回",
            Pin = "置顶",
            ShowHide = "显示 / 隐藏",
            Refresh = "刷新",
            Refreshing = "刷新中…",
            Quit = "退出",
            StaleRetry = "连不上 Moodle，稍后会自动重试",
            TokenInvalidBanner = "令牌失效，请重新粘贴（点这里）",
            NothingDue = "没有要交的作业",
            AllHandedIn = "都交了",
            NoDueDate = "无截止时间",
            Submitted = "已交",
            StatusUnknown = "状态未知",
            NotInvalid = "未失效",
            LoginOpened = "已打开学校登录窗口。登录完成后浏览器会问要不要打开作业小组件，选“打开”。30 分钟内有效。",
            LoginTimeout = "30 分钟内没有收到学校的回传，请重新点“用学校账号登录”。",
            LoginReading = "已收到学校登录，正在读取作业，第一次大约要一分钟。浏览器窗口可以关掉了，里面如果显示错误页也不用管。",
            LoginConnected = "学校账号已连接。",
            LoginRejected = "学校登录完成，但 Moodle 不接受这个令牌。请再试一次，或改用下面的手动粘贴。",
            LoginOffline = "已拿到令牌，但暂时连不上 Moodle，稍后会自动重试。",
            LoginUnreadable = "学校回传的内容无法识别，请重试。",
            LoginExpired = "这次登录已过期，或不是从这里发起的，请重新点“用学校账号登录”。",
            LoginFailed = "学校登录没有完成，请重试。",
            OpenWidgetFirst = "请先打开作业小组件，在设置里点“用学校账号登录”，再登录一次。",
            SchemeName = "URL:作业小组件 学校登录",
            _minutes = n => n + " 分钟",
            _hours = n => n + " 小时",
            _days = n => n + " 天",
            _daysHours = (d, h) => d + " 天 " + h + " 时",
            _overdue = span => "已过期 " + span,
            _bucket = code => code == "overdue" ? "已过期" : code == "today" ? "今天" : code == "week" ? "本周" : code == "none" ? "无截止时间" : "之后",
            _kind = kind => kind == "quiz" ? "测验" : kind == "exam" ? "考试" : "作业",
            _leftTitle = n => "还剩 " + n + " 项未交",
            _coursesTitle = n => "按科目 · " + n + " 项未交",
            _courseLeft = n => n + " 项未交",
            _updated = clock => "更新于 " + clock,
            _staleSince = clock => "连不上 Moodle，显示的是 " + clock + " 的旧数据",
            _tokenLog = (set, ok, invalid) => "首次使用：" + set + "\n最近成功：" + ok + "\n失效时间：" + invalid,
        };

        public static readonly Strings English = new Strings
        {
            AppName = "Homework Widget",
            Settings = "Settings",
            ConnectHeading = "Connect Moodle",
            ConnectHelp = "Opens a separate Edge window where you sign in to your school account yourself. When you're done, the browser asks whether to open Homework Widget: choose Open.",
            SchoolLogin = "Sign in with school account",
            SchoolLoginReopen = "Reopen sign-in window",
            PasteHeading = "Or paste a token",
            PasteHelp = "On buelearning.hkbu.edu.hk, click your avatar (top right) → Preferences → Security keys, and copy the key on the \"Moodle mobile web service\" row. The token is stored encrypted on this computer only.",
            SaveAndRefresh = "Save and refresh",
            Connecting = "Connecting…",
            KeywordsHeading = "Exam keywords",
            KeywordsHelp = "Assignments or quizzes whose names contain these words are marked as exams (purple ring). Separate with commas.",
            OpenAtLogin = "Start with Windows",
            SaveSettings = "Save settings",
            Saved = "Saved",
            TokenLogHeading = "Token log",
            Back = "Back",
            Pin = "Always on top",
            ShowHide = "Show / hide",
            Refresh = "Refresh",
            Refreshing = "Refreshing…",
            Quit = "Quit",
            StaleRetry = "Can't reach Moodle. Retrying soon",
            TokenInvalidBanner = "Token expired. Click here to paste a new one",
            NothingDue = "Nothing to hand in",
            AllHandedIn = "All handed in",
            NoDueDate = "No due date",
            Submitted = "Handed in",
            StatusUnknown = "Status unknown",
            NotInvalid = "Still valid",
            LoginOpened = "School sign-in window opened. When you're done, the browser asks whether to open Homework Widget: choose Open. Valid for 30 minutes.",
            LoginTimeout = "Nothing came back from the school within 30 minutes. Click \"Sign in with school account\" again.",
            LoginReading = "Got your school sign-in. Reading your homework; the first time takes about a minute. You can close the browser window, even if it shows an error page.",
            LoginConnected = "School account connected.",
            LoginRejected = "Signed in, but Moodle didn't accept the token. Try again, or paste a token below.",
            LoginOffline = "Got the token, but can't reach Moodle right now. Retrying soon.",
            LoginUnreadable = "The school's reply couldn't be read. Please try again.",
            LoginExpired = "This sign-in expired or didn't start here. Click \"Sign in with school account\" again.",
            LoginFailed = "School sign-in didn't finish. Please try again.",
            OpenWidgetFirst = "Open Homework Widget first, click \"Sign in with school account\" in Settings, and sign in again.",
            SchemeName = "URL:Homework Widget school sign-in",
            _minutes = n => n + " min",
            _hours = n => n + " h",
            _days = n => n + " d",
            _daysHours = (d, h) => d + " d " + h + " h",
            _overdue = span => span + " overdue",
            _bucket = code => code == "overdue" ? "Overdue" : code == "today" ? "Today" : code == "week" ? "This week" : code == "none" ? "No due date" : "Later",
            _kind = kind => kind == "quiz" ? "Quiz" : kind == "exam" ? "Exam" : "Assignment",
            _leftTitle = n => n + " to hand in",
            _coursesTitle = n => "By course · " + n + " left",
            _courseLeft = n => n + " left",
            _updated = clock => "Updated " + clock,
            _staleSince = clock => "Can't reach Moodle. Showing data from " + clock,
            _tokenLog = (set, ok, invalid) => "First used: " + set + "\nLast success: " + ok + "\nExpired: " + invalid,
        };
    }
}
