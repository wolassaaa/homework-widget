using System;
using System.Collections.Generic;
using System.Drawing;
using System.Drawing.Drawing2D;
using System.Globalization;
using System.IO;
using System.Linq;
using System.Windows.Forms;
using HomeworkWidget.Core;

namespace HomeworkWidget.App
{
    /// <summary>
    /// Modern Material Design 3 wide-screen dashboard for Windows.
    /// Pure WinForms + GDI+ with immersive dark/light title bar, rounded pills, and zero WebView overhead.
    /// </summary>
    public class DashboardForm : Form
    {
        private readonly AppHost _host;
        private readonly Action<string> _snapWidgetCorner;
        private readonly Action _toggleWidgetVisible;
        private readonly Action _applyWidgetPinMode;
        private readonly float _s;
        private Theme _t = Theme.Current();
        private string _tab = "tasks"; // "tasks" | "grades" | "files" | "settings"
        private string _taskFilter = "dated"; // "dated" | "pending" | "all"
        private bool _sortByCourse;
        private bool _simulateOn;
        private int _simulatedScore = 85;
        private string _searchQuery = "";
        private int _hoverTask = -1;
        private string _hoverNav = null;

        private const string UiFont = "Microsoft YaHei UI";
        private readonly Font _fTitle, _fHero, _fH2, _fName, _fBody, _fSmall, _fIcon;

        private readonly DoubleBufferedPanel _sidebar = new DoubleBufferedPanel { Dock = DockStyle.Left };
        private readonly Panel _mainArea = new Panel { Dock = DockStyle.Fill };
        private readonly List<KeyValuePair<Rectangle, string>> _navHits = new List<KeyValuePair<Rectangle, string>>();
        private Rectangle _refreshPillRect;

        // Tasks tab
        private readonly Panel _tasksPage = new Panel { Dock = DockStyle.Fill, Visible = false };
        private readonly DoubleBufferedPanel _tasksCanvas = new DoubleBufferedPanel { Dock = DockStyle.Fill };
        private readonly TextBox _searchBox = new TextBox { BorderStyle = BorderStyle.None };
        private readonly List<KeyValuePair<Rectangle, Item>> _taskHits = new List<KeyValuePair<Rectangle, Item>>();
        private readonly List<KeyValuePair<Rectangle, CourseAnnouncement>> _annHits = new List<KeyValuePair<Rectangle, CourseAnnouncement>>();
        private readonly List<KeyValuePair<Rectangle, Action>> _taskActions = new List<KeyValuePair<Rectangle, Action>>();
        private int _tasksScroll, _tasksContentH;

        // Grades tab
        private readonly Panel _gradesPage = new Panel { Dock = DockStyle.Fill, Visible = false };
        private readonly TrackBar _simSlider = new TrackBar { Minimum = 50, Maximum = 100, Value = 85, TickFrequency = 5, AutoSize = false, Visible = false };
        private readonly DoubleBufferedPanel _gradesCanvas = new DoubleBufferedPanel { Dock = DockStyle.Fill };
        private readonly List<KeyValuePair<Rectangle, GradeRecord>> _gradeHits = new List<KeyValuePair<Rectangle, GradeRecord>>();
        private readonly List<KeyValuePair<Rectangle, Action>> _gradeActions = new List<KeyValuePair<Rectangle, Action>>();
        private int _gradesRightScroll, _gradesRightH;

        // Files tab
        private readonly FlowLayoutPanel _filesPage = new FlowLayoutPanel { Dock = DockStyle.Fill, FlowDirection = FlowDirection.TopDown, WrapContents = false, AutoScroll = true, Visible = false };
        private readonly CheckBox _autoSyncCheck = new CheckBox { Text = "每 15 分钟定时增量抓取新课件到本地文件夹（8 KB 流式写盘，低内存）", AutoSize = true };
        private readonly TextBox _syncFolderBox = new TextBox { BorderStyle = BorderStyle.FixedSingle, ReadOnly = true };
        private readonly Button _browseFolderBtn = new Button { Text = "选择文件夹", AutoSize = true, FlatStyle = FlatStyle.Flat };
        private readonly Button _syncNowBtn = new Button { Text = "立即抓取文件", AutoSize = true, FlatStyle = FlatStyle.Flat };
        private readonly Button _openFolderBtn = new Button { Text = "打开文件夹", AutoSize = true, FlatStyle = FlatStyle.Flat };
        private readonly Label _syncStatusLabel = new Label { AutoSize = true };
        private readonly ListBox _filesList = new ListBox { BorderStyle = BorderStyle.None, IntegralHeight = false };

        // Settings tab
        private readonly FlowLayoutPanel _settingsPage = new FlowLayoutPanel { Dock = DockStyle.Fill, FlowDirection = FlowDirection.TopDown, WrapContents = false, AutoScroll = true, Visible = false };
        private readonly RadioButton _pinDesktop = new RadioButton { Text = "贴在桌面底层（推荐 · 类似游戏加加，不挡正常窗口）", AutoSize = true };
        private readonly RadioButton _pinNormal = new RadioButton { Text = "普通窗口模式", AutoSize = true };
        private readonly RadioButton _pinTopmost = new RadioButton { Text = "始终置顶（悬浮在其他窗口上方）", AutoSize = true };
        private readonly CheckBox _lockPosCheck = new CheckBox { Text = "锁定桌面挂件位置与大小（防误拖、防误缩放）", AutoSize = true };
        private readonly Button _snapTopRightBtn = new Button { Text = "归位右上角", AutoSize = true, FlatStyle = FlatStyle.Flat };
        private readonly Button _snapBottomRightBtn = new Button { Text = "归位右下角", AutoSize = true, FlatStyle = FlatStyle.Flat };
        private readonly Button _toggleWidgetBtn = new Button { Text = "显示 / 隐藏桌面挂件", AutoSize = true, FlatStyle = FlatStyle.Flat };
        private readonly Button _schoolLoginBtn = new Button { Text = "用学校账号登录 Moodle", AutoSize = true, FlatStyle = FlatStyle.Flat };
        private readonly TextBox _tokenBox = new TextBox { UseSystemPasswordChar = true, BorderStyle = BorderStyle.FixedSingle };
        private readonly Button _saveTokenBtn = new Button { Text = "保存令牌并刷新", AutoSize = true, FlatStyle = FlatStyle.Flat };
        private readonly CheckBox _hideLateCheck = new CheckBox { Text = "隐藏迟交箱（Late Submission）", AutoSize = true };
        private readonly CheckBox _showGradesCheck = new CheckBox { Text = "显示成绩与 GPA 页面（关闭可一键隐私隐藏）", AutoSize = true };
        private readonly CheckBox _bootCheck = new CheckBox { Text = "开机静默启动（仅贴桌面挂件，不弹大窗）", AutoSize = true };
        private readonly Button _permBtn = new Button { Text = "查看 Moodle Key 只读权限清单", AutoSize = true, FlatStyle = FlatStyle.Flat };
        private readonly Label _settingsNote = new Label { AutoSize = true };

        public DashboardForm(
            AppHost host,
            string initialTab,
            Action<string> snapWidgetCorner,
            Action toggleWidgetVisible,
            Action applyWidgetPinMode)
        {
            _host = host;
            _snapWidgetCorner = snapWidgetCorner;
            _toggleWidgetVisible = toggleWidgetVisible;
            _applyWidgetPinMode = applyWidgetPinMode;
            _tab = string.IsNullOrEmpty(initialTab) ? "tasks" : initialTab;

            using (var g = CreateGraphics()) _s = g.DpiX / 96f;
            Text = "Homework Widget";
            StartPosition = FormStartPosition.CenterScreen;
            MinimumSize = Px(860, 580);
            Size = Px(1060, 700);
            Font = new Font(UiFont, 9.5f);
            _fTitle = new Font(UiFont, 15f, FontStyle.Bold);
            _fHero = new Font(UiFont, 28f, FontStyle.Bold);
            _fH2 = new Font(UiFont, 10.5f, FontStyle.Bold);
            _fName = new Font(UiFont, 9.5f, FontStyle.Bold);
            _fBody = new Font(UiFont, 9f);
            _fSmall = new Font(UiFont, 8.2f);
            _fIcon = new Font("Segoe MDL2 Assets", 10.5f);

            BuildSidebar();
            BuildTasksPage();
            BuildGradesPage();
            BuildFilesPage();
            BuildSettingsPage();

            _mainArea.Controls.Add(_tasksPage);
            _mainArea.Controls.Add(_gradesPage);
            _mainArea.Controls.Add(_filesPage);
            _mainArea.Controls.Add(_settingsPage);
            Controls.Add(_mainArea);
            Controls.Add(_sidebar);

            _host.StateChanged += OnHostChanged;
            ApplyTheme();
            SwitchTab(_tab);
            SyncControlsFromState();
        }

        protected override void OnHandleCreated(EventArgs e)
        {
            base.OnHandleCreated(e);
            NativeMethods.ApplyDarkTitleBar(Handle, Theme.SystemIsDark());
            NativeMethods.RoundCorners(Handle);
        }

        private Size Px(int w, int h) => new Size((int)(w * _s), (int)(h * _s));
        private int P(float v) => (int)(v * _s);

        private void OnHostChanged()
        {
            if (!IsHandleCreated || IsDisposed) return;
            BeginInvoke(new Action(() =>
            {
                if (_tab == "grades" && !_host.Settings.ShowGrades) SwitchTab("tasks");
                SyncControlsFromState();
                _sidebar.Invalidate();
                _tasksCanvas.Invalidate();
                _gradesCanvas.Invalidate();
            }));
        }

        // ---------- Modern GDI+ Sidebar ----------

        private void BuildSidebar()
        {
            _sidebar.Width = P(204);
            _sidebar.Paint += PaintSidebar;
            _sidebar.MouseMove += (o, e) =>
            {
                string hit = null;
                foreach (var nav in _navHits) if (nav.Key.Contains(e.Location)) { hit = nav.Value; break; }
                var overRef = _refreshPillRect.Contains(e.Location);
                _sidebar.Cursor = hit != null || overRef ? Cursors.Hand : Cursors.Default;
                if (hit != _hoverNav) { _hoverNav = hit; _sidebar.Invalidate(); }
            };
            _sidebar.MouseLeave += (o, e) => { if (_hoverNav != null) { _hoverNav = null; _sidebar.Invalidate(); } };
            _sidebar.MouseClick += async (o, e) =>
            {
                if (e.Button != MouseButtons.Left) return;
                if (_refreshPillRect.Contains(e.Location)) { await _host.Refresh(); return; }
                foreach (var nav in _navHits) if (nav.Key.Contains(e.Location)) { SwitchTab(nav.Value); return; }
            };
        }

        private void PaintSidebar(object sender, PaintEventArgs e)
        {
            var g = e.Graphics;
            g.Clear(_t.Card);
            using (var border = new Pen(_t.Line)) g.DrawLine(border, _sidebar.Width - 1, 0, _sidebar.Width - 1, _sidebar.Height);

            // Brand header
            var dotR = new Rectangle(P(20), P(24), P(10), P(10));
            using (var b = new SolidBrush(_t.Primary))
            {
                g.SmoothingMode = SmoothingMode.AntiAlias;
                g.FillEllipse(b, dotR);
                g.SmoothingMode = SmoothingMode.None;
            }
            TextRenderer.DrawText(g, "作业工作台", _fTitle, new Rectangle(P(36), P(14), _sidebar.Width - P(44), P(30)), _t.Text, TextFormatFlags.Left | TextFormatFlags.VerticalCenter | TextFormatFlags.NoPrefix);
            var snap = _host.Current.Snapshot;
            var sub = _host.IsRefreshing ? "正在同步 Moodle…"
                : snap != null ? $"已同步 {DateTimeOffset.FromUnixTimeSeconds(snap.FetchedAt).ToLocalTime():HH:mm}"
                : "未连接 Moodle";
            TextRenderer.DrawText(g, sub, _fSmall, new Rectangle(P(20), P(46), _sidebar.Width - P(32), P(18)), _t.Muted, TextFormatFlags.Left | TextFormatFlags.NoPrefix);

            // Nav pills
            _navHits.Clear();
            var items = new List<(string id, string icon, string label)>
            {
                ("tasks", "\uE73A", "待办与公告"),
            };
            if (_host.Settings.ShowGrades) items.Add(("grades", "\uE9D9", "成绩与 GPA"));
            items.Add(("files", "\uE8B7", "课件同步"));
            items.Add(("settings", "\uE713", "挂件与设置"));

            var y = P(84);
            foreach (var (id, icon, label) in items)
            {
                var r = new Rectangle(P(14), y, _sidebar.Width - P(28), P(42));
                _navHits.Add(new KeyValuePair<Rectangle, string>(r, id));
                var active = _tab == id;
                var hover = _hoverNav == id;
                if (active) DrawCard(g, r, _t.PrimarySoft, Color.Empty, P(14));
                else if (hover) DrawCard(g, r, _t.Hover, Color.Empty, P(14));

                var fg = active ? _t.Primary : _t.Text;
                TextRenderer.DrawText(g, icon, _fIcon, new Rectangle(r.Left + P(12), r.Top, P(24), r.Height), fg, TextFormatFlags.HorizontalCenter | TextFormatFlags.VerticalCenter | TextFormatFlags.NoPrefix);
                TextRenderer.DrawText(g, label, active ? _fName : _fBody, new Rectangle(r.Left + P(42), r.Top, r.Width - P(48), r.Height), fg, TextFormatFlags.Left | TextFormatFlags.VerticalCenter | TextFormatFlags.NoPrefix);
                y += P(48);
            }

            // Bottom pill refresh button
            _refreshPillRect = new Rectangle(P(14), _sidebar.Height - P(58), _sidebar.Width - P(28), P(38));
            DrawCard(g, _refreshPillRect, _t.Primary, Color.Empty, P(19));
            TextRenderer.DrawText(g, _host.IsRefreshing ? "正在刷新…" : "立即刷新数据", _fName, _refreshPillRect, Color.White, TextFormatFlags.HorizontalCenter | TextFormatFlags.VerticalCenter | TextFormatFlags.NoPrefix);
        }

        // ---------- Tasks Page ----------

        private void BuildTasksPage()
        {
            _searchBox.Font = _fBody;
            _searchBox.TextChanged += (o, e) => { _searchQuery = _searchBox.Text.Trim(); _tasksScroll = 0; _tasksCanvas.Invalidate(); };
            _tasksCanvas.Controls.Add(_searchBox);

            _tasksCanvas.Paint += PaintTasksCanvas;
            _tasksCanvas.MouseWheel += (o, e) =>
            {
                var max = Math.Max(0, _tasksContentH - _tasksCanvas.Height + P(24));
                _tasksScroll = Math.Max(0, Math.Min(max, _tasksScroll - e.Delta / 2));
                _tasksCanvas.Invalidate();
            };
            _tasksCanvas.MouseMove += (o, e) =>
            {
                var pt = new Point(e.X, e.Y + _tasksScroll);
                var idx = _taskHits.FindIndex(r => r.Key.Contains(pt));
                var overAction = _taskActions.Any(a => a.Key.Contains(e.Location)) || _annHits.Any(a => a.Key.Contains(e.Location));
                _tasksCanvas.Cursor = idx >= 0 || overAction ? Cursors.Hand : Cursors.Default;
                if (idx != _hoverTask) { _hoverTask = idx; _tasksCanvas.Invalidate(); }
            };
            _tasksCanvas.MouseLeave += (o, e) => { if (_hoverTask != -1) { _hoverTask = -1; _tasksCanvas.Invalidate(); } };
            _tasksCanvas.MouseClick += (o, e) =>
            {
                if (e.Button != MouseButtons.Left) return;
                foreach (var act in _taskActions) if (act.Key.Contains(e.Location)) { act.Value(); return; }
                foreach (var a in _annHits)
                {
                    if (a.Key.Contains(e.Location))
                    {
                        var dt = DateTimeOffset.FromUnixTimeSeconds(a.Value.PostedAt).ToLocalTime().ToString("yyyy-MM-dd HH:mm", CultureInfo.InvariantCulture);
                        var res = MessageBox.Show($"{a.Value.Course} · {a.Value.Author} · {dt}\n\n{a.Value.Message}\n\n点击「是」在浏览器打开原帖。", a.Value.Title, MessageBoxButtons.YesNo, MessageBoxIcon.Information);
                        if (res == DialogResult.Yes) AppHost.OpenUrl(a.Value.Url);
                        return;
                    }
                }
                var pt = new Point(e.X, e.Y + _tasksScroll);
                foreach (var r in _taskHits) if (r.Key.Contains(pt)) { AppHost.OpenUrl(r.Value.Url); return; }
            };
            _tasksPage.Controls.Add(_tasksCanvas);
        }

        private void PaintTasksCanvas(object sender, PaintEventArgs e)
        {
            var g = e.Graphics;
            g.Clear(_t.Back);
            _taskHits.Clear();
            _annHits.Clear();
            _taskActions.Clear();

            var now = AppHost.NowSeconds();
            var visibleAll = Present.FilterVisible(_host.Current.Snapshot?.Items, _host.Settings.HideLateSubmissions);
            var datedPending = visibleAll.Where(i => Present.IsPending(i) && i.DueAt.HasValue).ToList();
            var allPending = visibleAll.Where(Present.IsPending).ToList();

            var pad = P(20);
            // Header row + rounded search bar + filter chips
            TextRenderer.DrawText(g, "待办与课程公告", _fTitle, new Rectangle(pad, P(16), P(260), P(30)), _t.Text, TextFormatFlags.Left | TextFormatFlags.NoPrefix);

            var searchPill = new Rectangle(_tasksCanvas.Width - pad - P(250), P(16), P(250), P(34));
            DrawCard(g, searchPill, _t.Card, _t.Line, P(17));
            _searchBox.Bounds = new Rectangle(searchPill.Left + P(14), searchPill.Top + P(8), searchPill.Width - P(28), P(20));
            _searchBox.BackColor = _t.Card;
            _searchBox.ForeColor = _t.Text;
            if (string.IsNullOrEmpty(_searchBox.Text) && !_searchBox.Focused)
                TextRenderer.DrawText(g, "搜索作业或课程…", _fSmall, new Rectangle(searchPill.Left + P(14), searchPill.Top, searchPill.Width - P(28), searchPill.Height), _t.Muted, TextFormatFlags.Left | TextFormatFlags.VerticalCenter | TextFormatFlags.NoPrefix);

            // Filter chips row
            var fy = P(58);
            var c1 = new Rectangle(pad, fy, P(96), P(28));
            var c2 = new Rectangle(c1.Right + P(8), fy, P(96), P(28));
            var c3 = new Rectangle(c2.Right + P(8), fy, P(76), P(28));
            var c4 = new Rectangle(c3.Right + P(14), fy, P(92), P(28));
            DrawTaskChip(g, c1, $"有截止 ({datedPending.Count})", _taskFilter == "dated", () => { _taskFilter = "dated"; _tasksScroll = 0; _tasksCanvas.Invalidate(); });
            DrawTaskChip(g, c2, $"全部未交 ({allPending.Count})", _taskFilter == "pending", () => { _taskFilter = "pending"; _tasksScroll = 0; _tasksCanvas.Invalidate(); });
            DrawTaskChip(g, c3, $"全部 ({visibleAll.Count})", _taskFilter == "all", () => { _taskFilter = "all"; _tasksScroll = 0; _tasksCanvas.Invalidate(); });
            DrawTaskChip(g, c4, _sortByCourse ? "按课程分组" : "按截止排序", _sortByCourse, () => { _sortByCourse = !_sortByCourse; _tasksScroll = 0; _tasksCanvas.Invalidate(); });

            var bodyTop = P(100);
            var rightW = Math.Max(P(260), (int)((_tasksCanvas.Width - pad * 3) * 0.34));
            var leftW = Math.Max(P(340), _tasksCanvas.Width - rightW - pad * 3);
            var rx = pad * 2 + leftW;

            // Right column: Dual KPI mini cards + Announcements card
            var kpiW = (rightW - P(10)) / 2;
            var kpi1 = new Rectangle(rx, bodyTop, kpiW, P(82));
            var kpi2 = new Rectangle(rx + kpiW + P(10), bodyTop, rightW - kpiW - P(10), P(82));
            DrawCard(g, kpi1, _t.PrimarySoft, Color.Empty, P(16));
            TextRenderer.DrawText(g, datedPending.Count.ToString(), _fTitle, new Rectangle(kpi1.Left + P(14), kpi1.Top + P(12), kpi1.Width - P(20), P(30)), _t.Primary, TextFormatFlags.Left | TextFormatFlags.NoPrefix);
            TextRenderer.DrawText(g, "近期有截止", _fSmall, new Rectangle(kpi1.Left + P(14), kpi1.Top + P(48), kpi1.Width - P(20), P(18)), _t.Text, TextFormatFlags.Left | TextFormatFlags.NoPrefix);

            var examsCount = allPending.Count(i => i.Kind == "exam");
            DrawCard(g, kpi2, examsCount > 0 ? _t.PurpleSoft : _t.Card, examsCount > 0 ? Color.Empty : _t.Line, P(16));
            TextRenderer.DrawText(g, examsCount.ToString(), _fTitle, new Rectangle(kpi2.Left + P(14), kpi2.Top + P(12), kpi2.Width - P(20), P(30)), examsCount > 0 ? _t.Purple : _t.Muted, TextFormatFlags.Left | TextFormatFlags.NoPrefix);
            TextRenderer.DrawText(g, "待考考试", _fSmall, new Rectangle(kpi2.Left + P(14), kpi2.Top + P(48), kpi2.Width - P(20), P(18)), _t.Text, TextFormatFlags.Left | TextFormatFlags.NoPrefix);

            var anns = _host.Current.Snapshot?.Announcements ?? new List<CourseAnnouncement>();
            var annTop = kpi1.Bottom + P(14);
            var annH = Math.Max(P(110), P(44) + Math.Min(5, anns.Count) * P(60) + P(10));
            var annCard = new Rectangle(rx, annTop, rightW, annH);
            DrawCard(g, annCard, _t.Card, _t.Line, P(16));
            TextRenderer.DrawText(g, "最新课程公告", _fH2, new Rectangle(annCard.Left + P(16), annCard.Top + P(12), annCard.Width - P(32), P(22)), _t.Text, TextFormatFlags.Left | TextFormatFlags.NoPrefix);
            var ay = annCard.Top + P(42);
            if (anns.Count == 0)
                TextRenderer.DrawText(g, "近 30 天暂无新公告", _fSmall, new Rectangle(annCard.Left + P(16), ay + P(12), annCard.Width - P(32), P(22)), _t.Muted, TextFormatFlags.Left | TextFormatFlags.NoPrefix);
            else
            {
                foreach (var a in anns.Take(5))
                {
                    var row = new Rectangle(annCard.Left + P(12), ay, annCard.Width - P(24), P(52));
                    _annHits.Add(new KeyValuePair<Rectangle, CourseAnnouncement>(row, a));
                    DrawCard(g, row, _t.Tile, Color.Empty, P(12));
                    TextRenderer.DrawText(g, a.Title, _fName, new Rectangle(row.Left + P(12), row.Top + P(7), row.Width - P(24), P(20)), _t.Text, TextFormatFlags.SingleLine | TextFormatFlags.EndEllipsis | TextFormatFlags.NoPrefix);
                    var dt = DateTimeOffset.FromUnixTimeSeconds(a.PostedAt).ToLocalTime().ToString("M/d", CultureInfo.InvariantCulture);
                    TextRenderer.DrawText(g, $"{a.Course} · {a.Author} · {dt}", _fSmall, new Rectangle(row.Left + P(12), row.Top + P(28), row.Width - P(24), P(18)), _t.Muted, TextFormatFlags.SingleLine | TextFormatFlags.EndEllipsis | TextFormatFlags.NoPrefix);
                    ay += P(58);
                }
            }

            // Left column: Filtered & sorted list
            IEnumerable<Item> src = _taskFilter == "dated" ? datedPending : _taskFilter == "pending" ? allPending : visibleAll;
            if (!string.IsNullOrEmpty(_searchQuery))
                src = src.Where(i => (i.Title ?? "").IndexOf(_searchQuery, StringComparison.OrdinalIgnoreCase) >= 0 || (i.Course ?? "").IndexOf(_searchQuery, StringComparison.OrdinalIgnoreCase) >= 0);
            var sorted = (_sortByCourse
                ? src.OrderBy(i => i.Course).ThenBy(i => !Present.IsPending(i)).ThenBy(i => i.DueAt ?? long.MaxValue)
                : src.OrderBy(i => !Present.IsPending(i)).ThenBy(i => i.DueAt ?? long.MaxValue)).ToList();

            g.SetClip(new Rectangle(0, bodyTop, pad + leftW + P(4), Math.Max(0, _tasksCanvas.Height - bodyTop)));
            var y = bodyTop - _tasksScroll;
            var rowH = P(58);
            var listCardH = Math.Max(P(120), sorted.Count * rowH + P(16));
            var listCard = new Rectangle(pad, y, leftW, listCardH);
            DrawCard(g, listCard, _t.Card, _t.Line, P(18));

            var iy = listCard.Top + P(8);
            if (sorted.Count == 0)
            {
                var emptyMsg = _taskFilter == "dated" && allPending.Count > 0
                    ? $"暂无带明确截止时间的作业（可切到「全部未交」查看 {allPending.Count} 项无截止任务）"
                    : "太棒了，当前没有匹配的待办项";
                TextRenderer.DrawText(g, emptyMsg, _fBody, new Rectangle(listCard.Left + P(20), iy + P(34), listCard.Width - P(40), P(44)), _t.Muted, TextFormatFlags.HorizontalCenter | TextFormatFlags.WordBreak | TextFormatFlags.NoPrefix);
            }
            else
            {
                for (var idx = 0; idx < sorted.Count; idx++)
                {
                    var item = sorted[idx];
                    var r = new Rectangle(listCard.Left + P(10), iy, listCard.Width - P(20), rowH - P(4));
                    var hitIndex = _taskHits.Count;
                    _taskHits.Add(new KeyValuePair<Rectangle, Item>(new Rectangle(r.X, r.Y + _tasksScroll, r.Width, r.Height), item));
                    if (hitIndex == _hoverTask) DrawCard(g, r, _t.Hover, Color.Empty, P(12));

                    var pend = Present.IsPending(item);
                    var urg = Present.Urgency(item, now);
                    var hasDue = item.DueAt.HasValue;
                    var pillBg = !hasDue ? _t.Tile : urg == "red" ? _t.RedSoft : urg == "amber" ? _t.AmberSoft : urg == "done" ? _t.GreenSoft : _t.PrimarySoft;
                    var pillFg = !hasDue ? _t.Muted : urg == "red" ? _t.Red : urg == "amber" ? _t.Amber : urg == "done" ? _t.Green : _t.Primary;
                    var rem = hasDue ? Present.FormatRemaining(item.DueAt.Value, now, Strings.Current) : "无截止";
                    var pW = Math.Max(P(64), TextRenderer.MeasureText(g, rem, _fSmall).Width + P(18));
                    var pR = new Rectangle(r.Right - pW - P(8), r.Top + (r.Height - P(24)) / 2, pW, P(24));
                    DrawCard(g, pR, pillBg, Color.Empty, P(12));
                    TextRenderer.DrawText(g, rem, _fSmall, pR, pillFg, TextFormatFlags.HorizontalCenter | TextFormatFlags.VerticalCenter | TextFormatFlags.NoPrefix);

                    // Left status circle
                    var cx = r.Left + P(18);
                    var cy = r.Top + r.Height / 2;
                    var rad = P(7);
                    var dot = new Rectangle(cx - rad, cy - rad, rad * 2, rad * 2);
                    g.SmoothingMode = SmoothingMode.AntiAlias;
                    if (!pend)
                    {
                        using (var b = new SolidBrush(_t.Green)) g.FillEllipse(b, dot);
                        TextRenderer.DrawText(g, "✓", _fSmall, dot, Color.White, TextFormatFlags.HorizontalCenter | TextFormatFlags.VerticalCenter | TextFormatFlags.NoPadding);
                    }
                    else
                    {
                        var sc = item.Status == "unknown" ? _t.Muted : item.Kind == "exam" ? _t.Purple : urg == "red" ? _t.Red : _t.Primary;
                        using (var pen = new Pen(sc, 1.8f)) g.DrawEllipse(pen, dot);
                        if (item.Status == "unknown") TextRenderer.DrawText(g, "?", _fSmall, dot, _t.Muted, TextFormatFlags.HorizontalCenter | TextFormatFlags.VerticalCenter | TextFormatFlags.NoPadding);
                    }
                    g.SmoothingMode = SmoothingMode.None;

                    var wStr = item.WeightPercent.HasValue ? $" · 占比 {(int)Math.Round(item.WeightPercent.Value)}%" : "";
                    TextRenderer.DrawText(g, item.Title, pend ? _fName : _fBody, new Rectangle(r.Left + P(38), r.Top + P(8), pR.Left - r.Left - P(48), P(20)), pend ? _t.Text : _t.Done, TextFormatFlags.SingleLine | TextFormatFlags.EndEllipsis | TextFormatFlags.NoPrefix);
                    TextRenderer.DrawText(g, $"{item.Course} · {Strings.Current.Kind(item.Kind)}{wStr}", _fSmall, new Rectangle(r.Left + P(38), r.Top + P(30), pR.Left - r.Left - P(48), P(18)), _t.Muted, TextFormatFlags.SingleLine | TextFormatFlags.EndEllipsis | TextFormatFlags.NoPrefix);

                    if (idx < sorted.Count - 1)
                        using (var div = new Pen(Color.FromArgb(40, _t.Muted))) g.DrawLine(div, r.Left + P(38), iy + rowH - P(2), r.Right - P(8), iy + rowH - P(2));
                    iy += rowH;
                }
            }
            _tasksContentH = listCard.Bottom + _tasksScroll;
            g.ResetClip();
        }

        private void DrawTaskChip(Graphics g, Rectangle r, string text, bool selected, Action onClick)
        {
            _taskActions.Add(new KeyValuePair<Rectangle, Action>(r, onClick));
            DrawCard(g, r, selected ? _t.PrimarySoft : _t.Card, selected ? _t.Primary : _t.Line, P(14));
            TextRenderer.DrawText(g, text, _fSmall, r, selected ? _t.Primary : _t.Muted, TextFormatFlags.HorizontalCenter | TextFormatFlags.VerticalCenter | TextFormatFlags.NoPrefix);
        }

        // ---------- Grades Page ----------

        private void BuildGradesPage()
        {
            _simSlider.Height = P(32);
            _simSlider.ValueChanged += (o, e) => { _simulatedScore = _simSlider.Value; _gradesCanvas.Invalidate(); };

            _gradesCanvas.Controls.Add(_simSlider);
            _gradesCanvas.Paint += PaintGradesCanvas;
            _gradesCanvas.MouseWheel += (o, e) =>
            {
                var max = Math.Max(0, _gradesRightH - _gradesCanvas.Height + P(24));
                _gradesRightScroll = Math.Max(0, Math.Min(max, _gradesRightScroll - e.Delta / 2));
                _gradesCanvas.Invalidate();
            };
            _gradesCanvas.MouseMove += (o, e) =>
            {
                var ptRight = new Point(e.X, e.Y + _gradesRightScroll);
                var over = _gradeActions.Any(a => a.Key.Contains(e.Location)) || _gradeHits.Any(h => h.Key.Contains(ptRight));
                _gradesCanvas.Cursor = over ? Cursors.Hand : Cursors.Default;
            };
            _gradesCanvas.MouseClick += (o, e) =>
            {
                foreach (var act in _gradeActions) if (act.Key.Contains(e.Location)) { act.Value(); return; }
                var ptRight = new Point(e.X, e.Y + _gradesRightScroll);
                foreach (var gr in _gradeHits) if (gr.Key.Contains(ptRight)) { ShowGradeDetail(gr.Value); return; }
            };
            _gradesPage.Controls.Add(_gradesCanvas);
        }

        private void PaintGradesCanvas(object sender, PaintEventArgs e)
        {
            var g = e.Graphics;
            g.Clear(_t.Back);
            _gradeHits.Clear();
            _gradeActions.Clear();

            var st = _host.Settings;
            var hidden = new HashSet<string>(st.HiddenGradeCourses ?? new List<string>());
            var grades = (_host.Current.Snapshot?.Grades ?? new List<GradeRecord>()).Where(gr => !hidden.Contains(gr.Course)).ToList();
            var summary = GpaAnalytics.Summarize(grades, st.GpaScale, _simulateOn ? (double?)_simulatedScore : null);

            var pad = P(20);
            var leftW = Math.Max(P(360), (int)((_gradesCanvas.Width - pad * 3) * 0.52));
            var rightW = Math.Max(P(300), _gradesCanvas.Width - leftW - pad * 3);
            var rx = pad * 2 + leftW;

            var ly = pad;
            var heroH = _simulateOn ? P(184) : P(136);
            var hero = new Rectangle(pad, ly, leftW, heroH);
            DrawCard(g, hero, _t.PrimarySoft, Color.Empty, P(18));
            TextRenderer.DrawText(g, "预估绩点 · HKBU 4.0", _fName, new Rectangle(hero.Left + P(18), hero.Top + P(14), hero.Width - P(90), P(20)), _t.Text, TextFormatFlags.Left | TextFormatFlags.NoPrefix);
            var lBadge = new Rectangle(hero.Right - P(64), hero.Top + P(14), P(46), P(26));
            DrawCard(g, lBadge, _t.Primary, Color.Empty, P(13));
            TextRenderer.DrawText(g, summary.OverallLetter, _fName, lBadge, Color.White, TextFormatFlags.HorizontalCenter | TextFormatFlags.VerticalCenter | TextFormatFlags.NoPrefix);

            TextRenderer.DrawText(g, $"{GpaAnalytics.FormatGpa(summary.EstimatedGpa)} / 4.00", _fHero, new Rectangle(hero.Left + P(18), hero.Top + P(36), hero.Width - P(36), P(44)), _t.Primary, TextFormatFlags.Left | TextFormatFlags.NoPrefix);
            var rng = summary.ConservativeGpa.HasValue && summary.OptimisticGpa.HasValue
                ? $"分布区间：{GpaAnalytics.FormatGpa(summary.ConservativeGpa)} ~ {GpaAnalytics.FormatGpa(summary.OptimisticGpa)}   ·   已出分 {summary.GradedItemCount} 项"
                : $"已出分 {summary.GradedItemCount} 项";
            TextRenderer.DrawText(g, rng, _fSmall, new Rectangle(hero.Left + P(18), hero.Top + P(82), hero.Width - P(36), P(18)), _t.Text, TextFormatFlags.Left | TextFormatFlags.NoPrefix);

            var c85 = new Rectangle(hero.Left + P(18), hero.Top + P(104), P(84), P(24));
            var c90 = new Rectangle(c85.Right + P(8), hero.Top + P(104), P(84), P(24));
            var cSim = new Rectangle(c90.Right + P(8), hero.Top + P(104), P(116), P(24));
            DrawActionChip(g, c85, "85 分起 A", summary.ScaleCode == GpaAnalytics.ScaleHkbu85, () => { var s = _host.Settings; s.GpaScale = GpaAnalytics.ScaleHkbu85; _host.SaveSettings(s, false); });
            DrawActionChip(g, c90, "90 分起 A", summary.ScaleCode == GpaAnalytics.ScaleHkbu90, () => { var s = _host.Settings; s.GpaScale = GpaAnalytics.ScaleHkbu90; _host.SaveSettings(s, false); });
            DrawActionChip(g, cSim, _simulateOn ? $"期末模拟: {_simulatedScore}%" : "开启期末模拟", _simulateOn, () => { _simulateOn = !_simulateOn; _gradesCanvas.Invalidate(); });

            _simSlider.Visible = _simulateOn;
            if (_simulateOn)
            {
                _simSlider.Location = new Point(hero.Left + P(16), hero.Top + P(138));
                _simSlider.Width = hero.Width - P(32);
            }
            ly = hero.Bottom + P(14);

            var trendCard = new Rectangle(pad, ly, leftW, P(196));
            DrawCard(g, trendCard, _t.Card, _t.Line, P(18));
            TextRenderer.DrawText(g, "成绩走势折线（虚线为 A 线）", _fH2, new Rectangle(trendCard.Left + P(16), trendCard.Top + P(12), trendCard.Width - P(32), P(22)), _t.Text, TextFormatFlags.Left | TextFormatFlags.NoPrefix);
            if (summary.Trend.Count == 0)
                TextRenderer.DrawText(g, "Moodle 成绩册暂无已出分项", _fBody, new Rectangle(trendCard.Left, trendCard.Top + P(86), trendCard.Width, P(24)), _t.Muted, TextFormatFlags.HorizontalCenter | TextFormatFlags.NoPrefix);
            else
                GradeChartPainter.PaintGradeTrend(g, new Rectangle(trendCard.Left + P(10), trendCard.Top + P(36), trendCard.Width - P(20), trendCard.Height - P(44)), summary.Trend, summary.AThreshold, _t, _fSmall);
            ly = trendCard.Bottom + P(14);

            var visibleItems = Present.FilterVisible(_host.Current.Snapshot?.Items, st.HideLateSubmissions);
            var load = GpaAnalytics.DeadlineLoadSeries(visibleItems, AppHost.NowSeconds(), 14);
            var wCard = new Rectangle(pad, ly, leftW, P(154));
            DrawCard(g, wCard, _t.Card, _t.Line, P(18));
            var peak = load.OrderByDescending(p => p.Count).FirstOrDefault();
            TextRenderer.DrawText(g, peak != null && peak.Count > 0 ? $"未来 14 天截止负荷 · 高峰 {peak.DateLabel} ({peak.Count}项)" : "未来 14 天截止负荷",
                _fH2, new Rectangle(wCard.Left + P(16), wCard.Top + P(12), wCard.Width - P(32), P(22)), _t.Text, TextFormatFlags.Left | TextFormatFlags.NoPrefix);
            GradeChartPainter.PaintWorkload(g, new Rectangle(wCard.Left + P(10), wCard.Top + P(36), wCard.Width - P(20), wCard.Height - P(44)), load, _t, _fSmall);

            // Right column: per-course weight breakdown
            g.SetClip(new Rectangle(rx - P(4), 0, rightW + P(8), _gradesCanvas.Height));
            var ry = pad - _gradesRightScroll;
            var official = _host.Current.Snapshot?.CourseOfficialGrades ?? new Dictionary<string, string>();
            foreach (var c in summary.Courses)
            {
                official.TryGetValue(c.Course, out var og);
                var h = P(68) + (string.IsNullOrEmpty(og) ? 0 : P(18)) + (c.NeededForAPercent.HasValue ? P(20) : 0) + c.Impacts.Count * P(26) + P(12);
                var card = new Rectangle(rx, ry, rightW, h);
                DrawCard(g, card, _t.Card, _t.Line, P(18));
                var cy = card.Top + P(14);
                TextRenderer.DrawText(g, $"{c.Course}  {c.CourseName}".Trim(), _fH2, new Rectangle(card.Left + P(16), cy, card.Width - P(114), P(22)), _t.Text, TextFormatFlags.SingleLine | TextFormatFlags.EndEllipsis | TextFormatFlags.NoPrefix);
                var pill = new Rectangle(card.Right - P(98), cy, P(84), P(22));
                DrawCard(g, pill, c.Letter.StartsWith("A") ? _t.GreenSoft : _t.PrimarySoft, Color.Empty, P(11));
                TextRenderer.DrawText(g, $"{c.Letter} · {GpaAnalytics.FormatGpa(c.Gpa)}", _fSmall, pill, c.Letter.StartsWith("A") ? _t.Green : _t.Primary, TextFormatFlags.HorizontalCenter | TextFormatFlags.VerticalCenter | TextFormatFlags.NoPrefix);
                cy += P(24);
                if (!string.IsNullOrEmpty(og))
                {
                    TextRenderer.DrawText(g, $"官方总评: {og}", _fSmall, new Rectangle(card.Left + P(16), cy, card.Width - P(32), P(18)), _t.Primary, TextFormatFlags.Left | TextFormatFlags.NoPrefix);
                    cy += P(18);
                }
                TextRenderer.DrawText(g, $"已到手 {c.EarnedPoints:0.0} 分 · 已丢 {c.LostPoints:0.0} 分 · 未评 {(int)Math.Round(c.RemainingWeightPercent)}%",
                    _fSmall, new Rectangle(card.Left + P(16), cy, card.Width - P(32), P(18)), _t.Muted, TextFormatFlags.Left | TextFormatFlags.NoPrefix);
                cy += P(20);
                var bar = new Rectangle(card.Left + P(16), cy, card.Width - P(32), P(8));
                DrawCard(g, bar, _t.Line, Color.Empty, P(4));
                var ew = (int)(bar.Width * Math.Min(1.0, c.EarnedPoints / 100.0));
                var lw = (int)(bar.Width * Math.Min(1.0 - c.EarnedPoints / 100.0, c.LostPoints / 100.0));
                if (ew > 0) using (var eb = new SolidBrush(_t.Green)) g.FillRectangle(eb, bar.Left, bar.Top, ew, bar.Height);
                if (lw > 0) using (var lb = new SolidBrush(_t.Red)) g.FillRectangle(lb, bar.Left + ew, bar.Top, lw, bar.Height);
                cy += P(14);
                if (c.NeededForAPercent.HasValue)
                {
                    var n = (int)Math.Round(c.NeededForAPercent.Value);
                    var nTxt = n <= 0 ? $"已提前锁定 A (≥{(int)summary.AThreshold}分)" : n > 100 ? $"剩余拿满也难到 {(int)summary.AThreshold} 分" : $"拿 A ({(int)summary.AThreshold}分) 剩余均分需 ≥ {n}%";
                    TextRenderer.DrawText(g, nTxt, _fSmall, new Rectangle(card.Left + P(16), cy, card.Width - P(32), P(18)), n > 100 ? _t.Red : _t.Primary, TextFormatFlags.Left | TextFormatFlags.NoPrefix);
                    cy += P(20);
                }
                foreach (var imp in c.Impacts)
                {
                    var r = new Rectangle(card.Left + P(16), cy, card.Width - P(32), P(24));
                    _gradeHits.Add(new KeyValuePair<Rectangle, GradeRecord>(new Rectangle(r.X, r.Y + _gradesRightScroll, r.Width, r.Height), imp.Record));
                    var tag = imp.DeltaFromCourseAvg >= 2.0 ? "↑提分 " : imp.DeltaFromCourseAvg <= -2.0 ? "↓丢分 " : "";
                    var rightTxt = imp.Percent.HasValue ? $"{tag}{(int)Math.Round(imp.Percent.Value)}% · {(int)Math.Round(imp.WeightPercent)}%" : $"{(int)Math.Round(imp.WeightPercent)}% · 未出分";
                    var rw = TextRenderer.MeasureText(g, rightTxt, _fSmall).Width + P(6);
                    TextRenderer.DrawText(g, imp.Record.Title, _fSmall, new Rectangle(r.Left, r.Top, Math.Max(40, r.Width - rw), r.Height), _t.Muted, TextFormatFlags.SingleLine | TextFormatFlags.EndEllipsis | TextFormatFlags.VerticalCenter | TextFormatFlags.NoPrefix);
                    TextRenderer.DrawText(g, rightTxt, _fSmall, new Rectangle(r.Right - rw, r.Top, rw, r.Height),
                        imp.DeltaFromCourseAvg >= 2.0 ? _t.Green : imp.DeltaFromCourseAvg <= -2.0 ? _t.Red : _t.Text, TextFormatFlags.Right | TextFormatFlags.VerticalCenter | TextFormatFlags.NoPrefix);
                    cy += P(26);
                }
                ry = card.Bottom + P(14);
            }
            _gradesRightH = ry + _gradesRightScroll;
            g.ResetClip();
        }

        // ---------- Files & Settings Pages (clean card sections) ----------

        private Panel CreateSectionCard(FlowLayoutPanel parent, string title, string subtitle)
        {
            var card = new FlowLayoutPanel
            {
                FlowDirection = FlowDirection.TopDown,
                WrapContents = false,
                AutoSize = true,
                MinimumSize = new Size(P(740), 0),
                Padding = new Padding(P(18), P(14), P(18), P(16)),
                Margin = new Padding(0, 0, 0, P(14)),
                Tag = "card",
            };
            card.Controls.Add(new Label { Text = title, AutoSize = true, Font = _fH2, Margin = new Padding(0, 0, 0, P(4)) });
            if (!string.IsNullOrEmpty(subtitle))
                card.Controls.Add(new Label { Text = subtitle, AutoSize = true, Font = _fSmall, MaximumSize = new Size(P(690), 0), Tag = "muted", Margin = new Padding(0, 0, 0, P(8)) });
            parent.Controls.Add(card);
            return card;
        }

        private void BuildFilesPage()
        {
            _filesPage.Padding = new Padding(P(22), P(18), P(22), P(22));
            var c1 = CreateSectionCard(_filesPage, "Moodle 课件定时抓取到本地文件夹", "每 15 分钟随后台刷新自动检查新课件，采用 8 KB 流式写盘（极低内存），按「课程 / 章节」自动归档并跳过未修改文件。");
            _autoSyncCheck.Margin = new Padding(0, P(4), 0, P(10));
            c1.Controls.Add(_autoSyncCheck);
            _syncFolderBox.Width = P(660);
            _syncFolderBox.Margin = new Padding(0, 0, 0, P(10));
            c1.Controls.Add(_syncFolderBox);
            var row = new FlowLayoutPanel { AutoSize = true, Margin = new Padding(0, 0, 0, P(8)), Tag = "card" };
            row.Controls.Add(_browseFolderBtn);
            row.Controls.Add(_syncNowBtn);
            row.Controls.Add(_openFolderBtn);
            c1.Controls.Add(row);
            _syncStatusLabel.Font = _fName;
            c1.Controls.Add(_syncStatusLabel);

            var c2 = CreateSectionCard(_filesPage, "已发现课程文件（双击打开本地文件）", null);
            _filesList.Size = Px(700, 300);
            c2.Controls.Add(_filesList);

            _autoSyncCheck.CheckedChanged += (o, e) => { var st = _host.Settings; if (st.AutoSyncFiles == _autoSyncCheck.Checked) return; st.AutoSyncFiles = _autoSyncCheck.Checked; _host.SaveSettings(st, false); };
            _browseFolderBtn.Click += (o, e) =>
            {
                using (var dlg = new FolderBrowserDialog { Description = "选择 Moodle 课件同步文件夹", SelectedPath = _syncFolderBox.Text })
                {
                    if (dlg.ShowDialog(this) == DialogResult.OK && !string.IsNullOrWhiteSpace(dlg.SelectedPath))
                    {
                        var st = _host.Settings; st.SyncFolder = dlg.SelectedPath; _host.SaveSettings(st, false); SyncControlsFromState();
                    }
                }
            };
            _syncNowBtn.Click += async (o, e) => await _host.SyncFilesNow();
            _openFolderBtn.Click += (o, e) => _host.OpenSyncFolder();
            _filesList.DoubleClick += (o, e) =>
            {
                var idx = _filesList.SelectedIndex;
                var files = _host.Current.Snapshot?.Files;
                if (files == null || idx < 0 || idx >= files.Count) return;
                var f = files[idx];
                var folder = string.IsNullOrWhiteSpace(_host.Settings.SyncFolder) ? FileSyncService.DefaultSyncFolder() : _host.Settings.SyncFolder;
                var local = Path.Combine(folder, FileSyncService.SafeName(f.Course, "Course"), FileSyncService.SafeName(f.SectionName, "General"), FileSyncService.SafeName(f.FileName, "file"));
                if (File.Exists(local)) System.Diagnostics.Process.Start(new System.Diagnostics.ProcessStartInfo(local) { UseShellExecute = true });
                else _host.OpenSyncFolder();
            };
        }

        private void BuildSettingsPage()
        {
            _settingsPage.Padding = new Padding(P(22), P(18), P(22), P(22));
            var c1 = CreateSectionCard(_settingsPage, "桌面挂件行为（游戏加加风格）", "推荐选择「贴在桌面底层」并勾选「锁定位置」，小挂件会静静贴在壁纸上，绝不遮挡你的工作或游戏窗口。");
            c1.Controls.Add(_pinDesktop);
            c1.Controls.Add(_pinNormal);
            c1.Controls.Add(_pinTopmost);
            _lockPosCheck.Margin = new Padding(0, P(8), 0, P(10));
            c1.Controls.Add(_lockPosCheck);
            var snapRow = new FlowLayoutPanel { AutoSize = true, Tag = "card" };
            snapRow.Controls.Add(_snapTopRightBtn);
            snapRow.Controls.Add(_snapBottomRightBtn);
            snapRow.Controls.Add(_toggleWidgetBtn);
            c1.Controls.Add(snapRow);

            var c2 = CreateSectionCard(_settingsPage, "Moodle 账号、过滤与隐私", null);
            _schoolLoginBtn.Margin = new Padding(0, 0, 0, P(8));
            c2.Controls.Add(_schoolLoginBtn);
            var tokRow = new FlowLayoutPanel { AutoSize = true, Margin = new Padding(0, 0, 0, P(10)), Tag = "card" };
            _tokenBox.Width = P(380);
            tokRow.Controls.Add(_tokenBox);
            tokRow.Controls.Add(_saveTokenBtn);
            c2.Controls.Add(tokRow);
            _hideLateCheck.Margin = new Padding(0, P(2), 0, P(4));
            _showGradesCheck.Margin = new Padding(0, P(2), 0, P(4));
            _bootCheck.Margin = new Padding(0, P(2), 0, P(10));
            c2.Controls.Add(_hideLateCheck);
            c2.Controls.Add(_showGradesCheck);
            c2.Controls.Add(_bootCheck);
            c2.Controls.Add(_permBtn);
            c2.Controls.Add(_settingsNote);

            Action savePin = () =>
            {
                var st = _host.Settings;
                st.PinMode = _pinDesktop.Checked ? "desktop" : _pinTopmost.Checked ? "topmost" : "normal";
                st.AlwaysOnTop = st.PinMode == "topmost";
                st.LockPosition = _lockPosCheck.Checked;
                _host.SaveSettings(st, false);
                _applyWidgetPinMode?.Invoke();
            };
            _pinDesktop.Click += (o, e) => savePin();
            _pinNormal.Click += (o, e) => savePin();
            _pinTopmost.Click += (o, e) => savePin();
            _lockPosCheck.Click += (o, e) => savePin();
            _snapTopRightBtn.Click += (o, e) => _snapWidgetCorner?.Invoke("top-right");
            _snapBottomRightBtn.Click += (o, e) => _snapWidgetCorner?.Invoke("bottom-right");
            _toggleWidgetBtn.Click += (o, e) => _toggleWidgetVisible?.Invoke();

            _schoolLoginBtn.Click += async (o, e) => await _host.BeginSchoolLogin();
            _saveTokenBtn.Click += async (o, e) =>
            {
                if (string.IsNullOrWhiteSpace(_tokenBox.Text)) return;
                var val = _tokenBox.Text.Trim(); _tokenBox.Text = "";
                await _host.SetToken(val);
            };
            _hideLateCheck.Click += (o, e) => { var st = _host.Settings; st.HideLateSubmissions = _hideLateCheck.Checked; _host.SaveSettings(st, false); };
            _showGradesCheck.Click += (o, e) => { var st = _host.Settings; st.ShowGrades = _showGradesCheck.Checked; _host.SaveSettings(st, false); };
            _bootCheck.Click += (o, e) => { var st = _host.Settings; st.OpenAtLogin = _bootCheck.Checked; _host.SaveSettings(st, false); };
            _permBtn.Click += async (o, e) =>
            {
                _permBtn.Enabled = false; _permBtn.Text = "正在查询学校服务器权限…";
                try
                {
                    var report = await _host.InspectPermissions();
                    var summary = report.ToSummaryText();
                    var res = MessageBox.Show(summary + "\n\n点击「是」复制权限摘要（不含任何令牌）。", "Moodle Key 只读权限自检", MessageBoxButtons.YesNo, MessageBoxIcon.Information);
                    if (res == DialogResult.Yes) Clipboard.SetText(summary);
                }
                catch (Exception ex) { MessageBox.Show("查询失败：" + ex.Message, "权限自检", MessageBoxButtons.OK, MessageBoxIcon.Warning); }
                finally { _permBtn.Enabled = true; _permBtn.Text = "查看 Moodle Key 只读权限清单"; }
            };
        }

        public void SwitchTab(string tab)
        {
            if (tab == "grades" && !_host.Settings.ShowGrades) tab = "tasks";
            _tab = tab;
            _tasksPage.Visible = _tab == "tasks";
            _gradesPage.Visible = _tab == "grades";
            _filesPage.Visible = _tab == "files";
            _settingsPage.Visible = _tab == "settings";
            SyncControlsFromState();
            _sidebar.Invalidate();
            _tasksCanvas.Invalidate();
            _gradesCanvas.Invalidate();
        }

        private void SyncControlsFromState()
        {
            var st = _host.Settings;
            _autoSyncCheck.Checked = st.AutoSyncFiles;
            _syncFolderBox.Text = string.IsNullOrWhiteSpace(st.SyncFolder) ? FileSyncService.DefaultSyncFolder() : st.SyncFolder;
            var fs = _host.FileSync;
            var files = _host.Current.Snapshot?.Files ?? new List<CourseFile>();
            _syncNowBtn.Enabled = !fs.Running && _host.Current.State != "no_token";
            _syncNowBtn.Text = fs.Running ? "正在同步…" : "立即抓取文件";
            _syncStatusLabel.Text = fs.Running
                ? $"正在流式增量同步 {fs.TotalFiles} 个文件…"
                : fs.LastSyncAt.HasValue
                    ? $"上次同步 {DateTimeOffset.FromUnixTimeSeconds(fs.LastSyncAt.Value).ToLocalTime():HH:mm} · 共 {files.Count} 个课件（本次新增 {fs.DownloadedThisRun}，已跳过 {fs.SkippedThisRun}）"
                    : $"已发现 {files.Count} 个可下载课件";
            _filesList.BeginUpdate();
            _filesList.Items.Clear();
            foreach (var f in files)
                _filesList.Items.Add($"[{f.Course}] {f.SectionName} / {f.FileName}  ({Math.Max(1, f.FileSize / 1024)} KB)");
            _filesList.EndUpdate();

            var mode = string.IsNullOrEmpty(st.PinMode) ? (st.AlwaysOnTop ? "topmost" : "desktop") : st.PinMode;
            _pinDesktop.Checked = mode == "desktop";
            _pinNormal.Checked = mode == "normal";
            _pinTopmost.Checked = mode == "topmost";
            _lockPosCheck.Checked = st.LockPosition;
            _hideLateCheck.Checked = st.HideLateSubmissions;
            _showGradesCheck.Checked = st.ShowGrades;
            _bootCheck.Checked = st.OpenAtLogin;
            _settingsNote.Text = _host.LoginStatus ?? "";
        }

        private void ApplyTheme()
        {
            BackColor = _t.Back;
            _mainArea.BackColor = _t.Back;
            _tasksPage.BackColor = _t.Back;
            _gradesPage.BackColor = _t.Back;
            _filesPage.BackColor = _t.Back;
            _settingsPage.BackColor = _t.Back;
            _simSlider.BackColor = _t.PrimarySoft;

            StyleSectionTree(_filesPage, _t.Back);
            StyleSectionTree(_settingsPage, _t.Back);
            _syncNowBtn.BackColor = _t.Primary; _syncNowBtn.ForeColor = Color.White; _syncNowBtn.FlatAppearance.BorderColor = _t.Primary;
            _schoolLoginBtn.BackColor = _t.Primary; _schoolLoginBtn.ForeColor = Color.White; _schoolLoginBtn.FlatAppearance.BorderColor = _t.Primary;
            _syncStatusLabel.ForeColor = _t.Primary;
        }

        private void StyleSectionTree(Control root, Color parentBg)
        {
            foreach (Control c in root.Controls)
            {
                if (c is FlowLayoutPanel fl)
                {
                    var isCard = (fl.Tag as string) == "card";
                    var bg = isCard ? _t.Card : parentBg;
                    fl.BackColor = bg;
                    StyleSectionTree(fl, bg);
                    continue;
                }
                if (c is TextBox || c is ListBox) { c.BackColor = _t.Tile; c.ForeColor = _t.Text; continue; }
                if (c is Button b) { b.BackColor = _t.Tile; b.ForeColor = _t.Text; b.FlatAppearance.BorderColor = _t.Line; continue; }
                c.BackColor = parentBg;
                c.ForeColor = (c.Tag as string) == "muted" ? _t.Muted : _t.Text;
            }
        }

        private void ShowGradeDetail(GradeRecord rec)
        {
            var lines = new List<string> { $"课程：{rec.Course} {rec.CourseName}".Trim() };
            if (rec.Percent.HasValue) lines.Add($"得分：{rec.Score:0.0} / {rec.MaxScore:0} ({(int)Math.Round(rec.Percent.Value)}%)");
            if (rec.WeightPercent.HasValue) lines.Add($"总评占比：{(int)Math.Round(rec.WeightPercent.Value)}%");
            if (rec.ContributionPercent.HasValue) lines.Add($"官方总评贡献：{rec.ContributionPercent.Value:0.0}%");
            if (!string.IsNullOrEmpty(rec.LetterGrade)) lines.Add($"官方等级：{rec.LetterGrade}");
            if (rec.ClassAveragePercent.HasValue)
            {
                var diff = rec.Percent.HasValue ? (int)Math.Round(rec.Percent.Value - rec.ClassAveragePercent.Value) : 0;
                lines.Add($"班级均分：{(int)Math.Round(rec.ClassAveragePercent.Value)}%（{(diff >= 0 ? "+" : "")}{diff}%）");
            }
            lines.Add("\n老师评语：\n" + (rec.Feedback ?? "老师未填写文字评语"));
            MessageBox.Show(string.Join("\n", lines), rec.Title, MessageBoxButtons.OK, MessageBoxIcon.Information);
        }

        private void DrawCard(Graphics g, Rectangle r, Color fillColor, Color borderColor, int radius)
        {
            using (var path = Rounded(r, radius))
            using (var fill = new SolidBrush(fillColor))
            {
                g.SmoothingMode = SmoothingMode.AntiAlias;
                g.FillPath(fill, path);
                if (borderColor != Color.Empty)
                    using (var pen = new Pen(borderColor)) g.DrawPath(pen, path);
                g.SmoothingMode = SmoothingMode.None;
            }
        }

        private void DrawActionChip(Graphics g, Rectangle r, string text, bool selected, Action onClick)
        {
            _gradeActions.Add(new KeyValuePair<Rectangle, Action>(r, onClick));
            DrawCard(g, r, selected ? _t.Primary : _t.Card, selected ? Color.Empty : _t.Line, P(12));
            TextRenderer.DrawText(g, text, _fSmall, r, selected ? Color.White : _t.Text, TextFormatFlags.HorizontalCenter | TextFormatFlags.VerticalCenter | TextFormatFlags.NoPrefix);
        }

        private static GraphicsPath Rounded(Rectangle r, int radius)
        {
            var path = new GraphicsPath();
            var d = Math.Min(radius * 2, Math.Min(r.Width, r.Height));
            if (d <= 0) { path.AddRectangle(r); return path; }
            path.AddArc(r.Left, r.Top, d, d, 180, 90);
            path.AddArc(r.Right - d, r.Top, d, d, 270, 90);
            path.AddArc(r.Right - d, r.Bottom - d, d, d, 0, 90);
            path.AddArc(r.Left, r.Bottom - d, d, d, 90, 90);
            path.CloseFigure();
            return path;
        }

        protected override void OnFormClosed(FormClosedEventArgs e)
        {
            _host.StateChanged -= OnHostChanged;
            base.OnFormClosed(e);
            NativeMethods.TrimMemory();
        }

        protected override void Dispose(bool disposing)
        {
            if (disposing)
            {
                _fTitle.Dispose();
                _fHero.Dispose();
                _fH2.Dispose();
                _fName.Dispose();
                _fBody.Dispose();
                _fSmall.Dispose();
                _fIcon.Dispose();
            }
            base.Dispose(disposing);
        }
    }

    internal class DoubleBufferedPanel : Panel
    {
        public DoubleBufferedPanel()
        {
            DoubleBuffered = true;
            ResizeRedraw = true;
        }
    }
}
