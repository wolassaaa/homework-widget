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
    /// Wide-screen Material Design 3 control & analytics dashboard for Windows.
    /// Pure WinForms + GDI+ (zero WebView/Electron) so memory stays minimal and trims immediately on close.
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
        private bool _sortByCourse;
        private bool _simulateOn;
        private int _simulatedScore = 85;
        private string _searchQuery = "";

        private const string UiFont = "Microsoft YaHei UI";
        private readonly Font _fTitle, _fHero, _fH2, _fName, _fBody, _fSmall;

        private readonly Panel _sidebar = new Panel { Dock = DockStyle.Left };
        private readonly Panel _mainArea = new Panel { Dock = DockStyle.Fill };

        private readonly Button _navTasks = new Button { FlatStyle = FlatStyle.Flat, TextAlign = ContentAlignment.MiddleLeft };
        private readonly Button _navGrades = new Button { FlatStyle = FlatStyle.Flat, TextAlign = ContentAlignment.MiddleLeft };
        private readonly Button _navFiles = new Button { FlatStyle = FlatStyle.Flat, TextAlign = ContentAlignment.MiddleLeft };
        private readonly Button _navSettings = new Button { FlatStyle = FlatStyle.Flat, TextAlign = ContentAlignment.MiddleLeft };
        private readonly Button _refreshBtn = new Button { FlatStyle = FlatStyle.Flat };
        private readonly Label _sideMeta = new Label { AutoSize = false };

        // Tasks tab controls
        private readonly Panel _tasksPage = new Panel { Dock = DockStyle.Fill, Visible = false };
        private readonly TextBox _searchBox = new TextBox { BorderStyle = BorderStyle.FixedSingle };
        private readonly Button _sortBtn = new Button { FlatStyle = FlatStyle.Flat, AutoSize = true };
        private readonly DoubleBufferedPanel _tasksCanvas = new DoubleBufferedPanel { Dock = DockStyle.Fill };
        private readonly List<KeyValuePair<Rectangle, Item>> _taskHits = new List<KeyValuePair<Rectangle, Item>>();
        private readonly List<KeyValuePair<Rectangle, CourseAnnouncement>> _annHits = new List<KeyValuePair<Rectangle, CourseAnnouncement>>();
        private int _tasksScroll, _tasksContentH;

        // Grades tab controls
        private readonly Panel _gradesPage = new Panel { Dock = DockStyle.Fill, Visible = false };
        private readonly TrackBar _simSlider = new TrackBar { Minimum = 50, Maximum = 100, Value = 85, TickFrequency = 5, AutoSize = false, Visible = false };
        private readonly DoubleBufferedPanel _gradesCanvas = new DoubleBufferedPanel { Dock = DockStyle.Fill };
        private readonly List<KeyValuePair<Rectangle, GradeRecord>> _gradeHits = new List<KeyValuePair<Rectangle, GradeRecord>>();
        private readonly List<KeyValuePair<Rectangle, Action>> _gradeActions = new List<KeyValuePair<Rectangle, Action>>();
        private int _gradesRightScroll, _gradesRightH;

        // Files tab controls
        private readonly FlowLayoutPanel _filesPage = new FlowLayoutPanel { Dock = DockStyle.Fill, FlowDirection = FlowDirection.TopDown, WrapContents = false, AutoScroll = true, Visible = false };
        private readonly CheckBox _autoSyncCheck = new CheckBox { Text = "每 15 分钟定时增量抓取新课件到本地文件夹（8 KB 流式写盘，低内存）", AutoSize = true };
        private readonly TextBox _syncFolderBox = new TextBox { BorderStyle = BorderStyle.FixedSingle, ReadOnly = true };
        private readonly Button _browseFolderBtn = new Button { Text = "选择文件夹", AutoSize = true, FlatStyle = FlatStyle.Flat };
        private readonly Button _syncNowBtn = new Button { Text = "立即抓取文件", AutoSize = true, FlatStyle = FlatStyle.Flat };
        private readonly Button _openFolderBtn = new Button { Text = "打开文件夹", AutoSize = true, FlatStyle = FlatStyle.Flat };
        private readonly Label _syncStatusLabel = new Label { AutoSize = true };
        private readonly ListBox _filesList = new ListBox { BorderStyle = BorderStyle.FixedSingle, IntegralHeight = false };

        // Settings tab controls
        private readonly FlowLayoutPanel _settingsPage = new FlowLayoutPanel { Dock = DockStyle.Fill, FlowDirection = FlowDirection.TopDown, WrapContents = false, AutoScroll = true, Visible = false };
        private readonly RadioButton _pinDesktop = new RadioButton { Text = "贴在桌面底层（推荐 · 类似游戏加加，不挡正常窗口）", AutoSize = true };
        private readonly RadioButton _pinNormal = new RadioButton { Text = "普通窗口模式", AutoSize = true };
        private readonly RadioButton _pinTopmost = new RadioButton { Text = "始终置顶（悬浮在其他窗口上方）", AutoSize = true };
        private readonly CheckBox _lockPosCheck = new CheckBox { Text = "锁定桌面挂件位置与大小（防误拖、防误缩放）", AutoSize = true };
        private readonly Button _snapTopRightBtn = new Button { Text = "挂件归位右上角", AutoSize = true, FlatStyle = FlatStyle.Flat };
        private readonly Button _snapBottomRightBtn = new Button { Text = "挂件归位右下角", AutoSize = true, FlatStyle = FlatStyle.Flat };
        private readonly Button _toggleWidgetBtn = new Button { Text = "显示 / 隐藏桌面挂件", AutoSize = true, FlatStyle = FlatStyle.Flat };
        private readonly Button _schoolLoginBtn = new Button { Text = "用学校账号登录 Moodle", AutoSize = true, FlatStyle = FlatStyle.Flat };
        private readonly TextBox _tokenBox = new TextBox { UseSystemPasswordChar = true, BorderStyle = BorderStyle.FixedSingle };
        private readonly Button _saveTokenBtn = new Button { Text = "保存令牌并刷新", AutoSize = true, FlatStyle = FlatStyle.Flat };
        private readonly CheckBox _showGradesCheck = new CheckBox { Text = "显示成绩与 GPA 页面（关闭可一键隐私隐藏）", AutoSize = true };
        private readonly CheckBox _bootCheck = new CheckBox { Text = "开机自动启动（如被安全软件拦截可手动开启）", AutoSize = true };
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
            Text = "Homework Widget · 控制与分析工作台";
            StartPosition = FormStartPosition.CenterScreen;
            MinimumSize = Px(820, 560);
            Size = Px(1020, 680);
            Font = new Font(UiFont, 9.5f);
            _fTitle = new Font(UiFont, 14f, FontStyle.Bold);
            _fHero = new Font(UiFont, 28f, FontStyle.Bold);
            _fH2 = new Font(UiFont, 11f, FontStyle.Bold);
            _fName = new Font(UiFont, 9.5f, FontStyle.Bold);
            _fBody = new Font(UiFont, 9f);
            _fSmall = new Font(UiFont, 8.2f);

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

        private Size Px(int w, int h) => new Size((int)(w * _s), (int)(h * _s));
        private int P(float v) => (int)(v * _s);

        private void OnHostChanged()
        {
            if (!IsHandleCreated || IsDisposed) return;
            BeginInvoke(new Action(() =>
            {
                if (_tab == "grades" && !_host.Settings.ShowGrades) SwitchTab("tasks");
                SyncControlsFromState();
                _tasksCanvas.Invalidate();
                _gradesCanvas.Invalidate();
            }));
        }

        private void BuildSidebar()
        {
            _sidebar.Width = P(184);
            _sidebar.Padding = new Padding(P(12), P(16), P(12), P(16));

            var brand = new Label
            {
                Text = "作业工作台",
                Font = _fTitle,
                Location = new Point(P(14), P(16)),
                Size = new Size(P(156), P(28)),
            };
            _sideMeta.Location = new Point(P(14), P(44));
            _sideMeta.Size = new Size(P(156), P(20));
            _sideMeta.Font = _fSmall;

            var navs = new[]
            {
                (_navTasks, "  待办与公告", "tasks"),
                (_navGrades, "  成绩与 GPA", "grades"),
                (_navFiles, "  课件同步", "files"),
                (_navSettings, "  挂件与设置", "settings"),
            };
            var ny = P(78);
            foreach (var (btn, txt, id) in navs)
            {
                btn.Text = txt;
                btn.Location = new Point(P(12), ny);
                btn.Size = new Size(P(160), P(38));
                btn.FlatAppearance.BorderSize = 0;
                btn.Font = _fName;
                btn.Cursor = Cursors.Hand;
                btn.Click += (o, e) => SwitchTab(id);
                _sidebar.Controls.Add(btn);
                ny += P(44);
            }

            _refreshBtn.Text = "立即刷新数据";
            _refreshBtn.Size = new Size(P(160), P(36));
            _refreshBtn.Location = new Point(P(12), P(270));
            _refreshBtn.FlatAppearance.BorderSize = 1;
            _refreshBtn.Font = _fName;
            _refreshBtn.Cursor = Cursors.Hand;
            _refreshBtn.Click += async (o, e) => await _host.Refresh();

            _sidebar.Controls.Add(brand);
            _sidebar.Controls.Add(_sideMeta);
            _sidebar.Controls.Add(_refreshBtn);
        }

        private void BuildTasksPage()
        {
            var topBar = new Panel { Dock = DockStyle.Top, Height = P(52), Padding = new Padding(P(16), P(10), P(16), P(8)) };
            _searchBox.Location = new Point(P(16), P(13));
            _searchBox.Size = new Size(P(300), P(26));
            _searchBox.TextChanged += (o, e) => { _searchQuery = _searchBox.Text.Trim(); _tasksScroll = 0; _tasksCanvas.Invalidate(); };

            _sortBtn.Text = "当前：按截止时间";
            _sortBtn.Location = new Point(P(326), P(11));
            _sortBtn.Height = P(28);
            _sortBtn.Cursor = Cursors.Hand;
            _sortBtn.Click += (o, e) =>
            {
                _sortByCourse = !_sortByCourse;
                _sortBtn.Text = _sortByCourse ? "当前：按课程分组" : "当前：按截止时间";
                _tasksScroll = 0;
                _tasksCanvas.Invalidate();
            };
            topBar.Controls.Add(_searchBox);
            topBar.Controls.Add(_sortBtn);

            _tasksCanvas.Paint += PaintTasksCanvas;
            _tasksCanvas.MouseWheel += (o, e) =>
            {
                var max = Math.Max(0, _tasksContentH - _tasksCanvas.Height + P(20));
                _tasksScroll = Math.Max(0, Math.Min(max, _tasksScroll - e.Delta / 2));
                _tasksCanvas.Invalidate();
            };
            _tasksCanvas.MouseClick += (o, e) =>
            {
                var pt = new Point(e.X, e.Y + _tasksScroll);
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
                foreach (var r in _taskHits)
                {
                    if (r.Key.Contains(pt)) { AppHost.OpenUrl(r.Value.Url); return; }
                }
            };

            _tasksPage.Controls.Add(_tasksCanvas);
            _tasksPage.Controls.Add(topBar);
        }

        private void BuildGradesPage()
        {
            _simSlider.Height = P(34);
            _simSlider.ValueChanged += (o, e) => { _simulatedScore = _simSlider.Value; _gradesCanvas.Invalidate(); };

            _gradesCanvas.Controls.Add(_simSlider);
            _gradesCanvas.Paint += PaintGradesCanvas;
            _gradesCanvas.MouseWheel += (o, e) =>
            {
                var max = Math.Max(0, _gradesRightH - _gradesCanvas.Height + P(24));
                _gradesRightScroll = Math.Max(0, Math.Min(max, _gradesRightScroll - e.Delta / 2));
                _gradesCanvas.Invalidate();
            };
            _gradesCanvas.MouseClick += (o, e) =>
            {
                foreach (var act in _gradeActions)
                {
                    if (act.Key.Contains(e.Location)) { act.Value(); return; }
                }
                var ptRight = new Point(e.X, e.Y + _gradesRightScroll);
                foreach (var gr in _gradeHits)
                {
                    if (gr.Key.Contains(ptRight))
                    {
                        ShowGradeDetail(gr.Value);
                        return;
                    }
                }
            };
            _gradesPage.Controls.Add(_gradesCanvas);
        }

        private void BuildFilesPage()
        {
            _filesPage.Padding = new Padding(P(20), P(16), P(20), P(20));
            AddHeading(_filesPage, "Moodle 课件定时抓取到本地文件夹");
            AddSub(_filesPage, "后台每 15 分钟自动检查课程课件（PDF / PPTX / DOCX 等），按「课程 / 章节」增量归档，未修改文件自动跳过。");

            _autoSyncCheck.Margin = new Padding(0, P(10), 0, P(10));
            _filesPage.Controls.Add(_autoSyncCheck);

            AddSub(_filesPage, "同步目标文件夹：");
            _syncFolderBox.Width = P(560);
            _syncFolderBox.Margin = new Padding(0, P(4), 0, P(8));
            _filesPage.Controls.Add(_syncFolderBox);

            var row = new FlowLayoutPanel { AutoSize = true, Margin = new Padding(0, 0, 0, P(10)) };
            row.Controls.Add(_browseFolderBtn);
            row.Controls.Add(_syncNowBtn);
            row.Controls.Add(_openFolderBtn);
            _filesPage.Controls.Add(row);

            _syncStatusLabel.Font = _fName;
            _syncStatusLabel.Margin = new Padding(0, P(2), 0, P(12));
            _filesPage.Controls.Add(_syncStatusLabel);

            AddHeading(_filesPage, "已发现课程文件（双击打开本地已同步文件）");
            _filesList.Size = Px(740, 320);
            _filesList.Margin = new Padding(0, P(6), 0, 0);
            _filesPage.Controls.Add(_filesList);

            _autoSyncCheck.CheckedChanged += (o, e) =>
            {
                var st = _host.Settings;
                if (st.AutoSyncFiles == _autoSyncCheck.Checked) return;
                st.AutoSyncFiles = _autoSyncCheck.Checked;
                _host.SaveSettings(st, false);
            };
            _browseFolderBtn.Click += (o, e) =>
            {
                using (var dlg = new FolderBrowserDialog { Description = "选择 Moodle 课件同步文件夹", SelectedPath = _syncFolderBox.Text })
                {
                    if (dlg.ShowDialog(this) == DialogResult.OK && !string.IsNullOrWhiteSpace(dlg.SelectedPath))
                    {
                        var st = _host.Settings;
                        st.SyncFolder = dlg.SelectedPath;
                        _host.SaveSettings(st, false);
                        SyncControlsFromState();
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
            _settingsPage.Padding = new Padding(P(20), P(16), P(20), P(20));
            AddHeading(_settingsPage, "桌面挂件位置与贴桌面设置（类似游戏加加）");
            AddSub(_settingsPage, "选「贴在桌面底层」后，小挂件会安安静静固定在壁纸上方、绝不遮挡你的浏览器和游戏窗口；打开「锁定位置」可防止误拖。");

            var pinGroup = new FlowLayoutPanel { FlowDirection = FlowDirection.TopDown, AutoSize = true, Margin = new Padding(0, P(8), 0, P(6)) };
            pinGroup.Controls.Add(_pinDesktop);
            pinGroup.Controls.Add(_pinNormal);
            pinGroup.Controls.Add(_pinTopmost);
            _settingsPage.Controls.Add(pinGroup);

            _lockPosCheck.Margin = new Padding(0, P(4), 0, P(10));
            _settingsPage.Controls.Add(_lockPosCheck);

            var snapRow = new FlowLayoutPanel { AutoSize = true, Margin = new Padding(0, 0, 0, P(16)) };
            snapRow.Controls.Add(_snapTopRightBtn);
            snapRow.Controls.Add(_snapBottomRightBtn);
            snapRow.Controls.Add(_toggleWidgetBtn);
            _settingsPage.Controls.Add(snapRow);

            AddHeading(_settingsPage, "Moodle 账号与隐私");
            _schoolLoginBtn.Margin = new Padding(0, P(6), 0, P(6));
            _settingsPage.Controls.Add(_schoolLoginBtn);

            var tokRow = new FlowLayoutPanel { AutoSize = true, Margin = new Padding(0, P(4), 0, P(10)) };
            _tokenBox.Width = P(340);
            tokRow.Controls.Add(_tokenBox);
            tokRow.Controls.Add(_saveTokenBtn);
            _settingsPage.Controls.Add(tokRow);

            _showGradesCheck.Margin = new Padding(0, P(4), 0, P(4));
            _bootCheck.Margin = new Padding(0, P(4), 0, P(10));
            _settingsPage.Controls.Add(_showGradesCheck);
            _settingsPage.Controls.Add(_bootCheck);

            _permBtn.Margin = new Padding(0, P(4), 0, P(8));
            _settingsPage.Controls.Add(_permBtn);
            _settingsNote.Margin = new Padding(0, P(4), 0, 0);
            _settingsPage.Controls.Add(_settingsNote);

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
                var val = _tokenBox.Text.Trim();
                _tokenBox.Text = "";
                await _host.SetToken(val);
            };
            _showGradesCheck.Click += (o, e) =>
            {
                var st = _host.Settings;
                st.ShowGrades = _showGradesCheck.Checked;
                _host.SaveSettings(st, false);
            };
            _bootCheck.Click += (o, e) =>
            {
                var st = _host.Settings;
                st.OpenAtLogin = _bootCheck.Checked;
                _host.SaveSettings(st, false);
            };
            _permBtn.Click += async (o, e) =>
            {
                _permBtn.Enabled = false;
                _permBtn.Text = "正在查询学校服务器权限…";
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

        private void AddHeading(FlowLayoutPanel p, string txt)
        {
            p.Controls.Add(new Label { Text = txt, AutoSize = true, Font = _fH2, Margin = new Padding(0, P(8), 0, P(4)) });
        }

        private void AddSub(FlowLayoutPanel p, string txt)
        {
            p.Controls.Add(new Label { Text = txt, AutoSize = true, Font = _fSmall, MaximumSize = new Size(P(720), 0), Tag = "muted", Margin = new Padding(0, 0, 0, P(4)) });
        }

        public void SwitchTab(string tab)
        {
            if (tab == "grades" && !_host.Settings.ShowGrades) tab = "tasks";
            _tab = tab;
            _tasksPage.Visible = _tab == "tasks";
            _gradesPage.Visible = _tab == "grades";
            _filesPage.Visible = _tab == "files";
            _settingsPage.Visible = _tab == "settings";
            UpdateNavStyles();
            SyncControlsFromState();
            _tasksCanvas.Invalidate();
            _gradesCanvas.Invalidate();
        }

        private void UpdateNavStyles()
        {
            _navGrades.Visible = _host.Settings.ShowGrades;
            foreach (var (btn, id) in new[] { (_navTasks, "tasks"), (_navGrades, "grades"), (_navFiles, "files"), (_navSettings, "settings") })
            {
                var active = _tab == id;
                btn.BackColor = active ? _t.PrimarySoft : _t.Card;
                btn.ForeColor = active ? _t.Primary : _t.Text;
            }
        }

        private void SyncControlsFromState()
        {
            var st = _host.Settings;
            var pending = (_host.Current.Snapshot?.Items ?? new List<Item>()).Count(Present.IsPending);
            _sideMeta.Text = _host.IsRefreshing ? "正在刷新…" : $"未交 {pending} 项";

            // Files controls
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

            // Settings controls
            var mode = string.IsNullOrEmpty(st.PinMode) ? (st.AlwaysOnTop ? "topmost" : "desktop") : st.PinMode;
            _pinDesktop.Checked = mode == "desktop";
            _pinNormal.Checked = mode == "normal";
            _pinTopmost.Checked = mode == "topmost";
            _lockPosCheck.Checked = st.LockPosition;
            _showGradesCheck.Checked = st.ShowGrades;
            _bootCheck.Checked = st.OpenAtLogin;
            _settingsNote.Text = _host.LoginStatus ?? "";
            UpdateNavStyles();
        }

        private void ApplyTheme()
        {
            BackColor = _t.Back;
            _sidebar.BackColor = _t.Card;
            _mainArea.BackColor = _t.Back;
            _tasksPage.BackColor = _t.Back;
            _gradesPage.BackColor = _t.Back;
            _filesPage.BackColor = _t.Back;
            _settingsPage.BackColor = _t.Back;
            _simSlider.BackColor = _t.Card;
            _sideMeta.ForeColor = _t.Muted;

            foreach (Control c in _sidebar.Controls)
                if (c is Label l && l != _sideMeta) l.ForeColor = _t.Text;

            StylePanelControls(_filesPage);
            StylePanelControls(_settingsPage);

            _searchBox.BackColor = _t.Card; _searchBox.ForeColor = _t.Text;
            _sortBtn.BackColor = _t.Card; _sortBtn.ForeColor = _t.Text; _sortBtn.FlatAppearance.BorderColor = _t.Line;
            _refreshBtn.BackColor = _t.Card; _refreshBtn.ForeColor = _t.Primary; _refreshBtn.FlatAppearance.BorderColor = _t.Line;
            _syncNowBtn.BackColor = _t.Primary; _syncNowBtn.ForeColor = Color.White; _syncNowBtn.FlatAppearance.BorderColor = _t.Primary;
            _schoolLoginBtn.BackColor = _t.Primary; _schoolLoginBtn.ForeColor = Color.White; _schoolLoginBtn.FlatAppearance.BorderColor = _t.Primary;
            _syncStatusLabel.ForeColor = _t.Primary;
            UpdateNavStyles();
        }

        private void StylePanelControls(Control root)
        {
            foreach (Control c in root.Controls)
            {
                if (c is FlowLayoutPanel fl) { fl.BackColor = _t.Back; StylePanelControls(fl); continue; }
                if (c is TextBox || c is ListBox) { c.BackColor = _t.Card; c.ForeColor = _t.Text; continue; }
                if (c is Button b) { b.BackColor = _t.Card; b.ForeColor = _t.Text; b.FlatAppearance.BorderColor = _t.Line; continue; }
                c.BackColor = _t.Back;
                c.ForeColor = (c.Tag as string) == "muted" ? _t.Muted : _t.Text;
            }
        }

        // ---------- Tasks Canvas (2-column wide layout) ----------

        private void PaintTasksCanvas(object sender, PaintEventArgs e)
        {
            var g = e.Graphics;
            g.Clear(_t.Back);
            _taskHits.Clear();
            _annHits.Clear();

            var now = AppHost.NowSeconds();
            var allItems = _host.Current.Snapshot?.Items ?? new List<Item>();
            var items = string.IsNullOrEmpty(_searchQuery)
                ? allItems
                : allItems.Where(i => (i.Title ?? "").IndexOf(_searchQuery, StringComparison.OrdinalIgnoreCase) >= 0 || (i.Course ?? "").IndexOf(_searchQuery, StringComparison.OrdinalIgnoreCase) >= 0).ToList();

            var pad = P(16);
            var rightW = Math.Max(P(250), (int)(_tasksCanvas.Width * 0.36));
            var leftW = Math.Max(P(300), _tasksCanvas.Width - rightW - pad * 3);

            // Right column (fixed, announcements + KPI)
            var rx = pad * 2 + leftW;
            var ry = P(4);
            var pending = allItems.Count(Present.IsPending);
            var exams = allItems.Count(i => Present.IsPending(i) && i.Kind == "exam");
            var kpi = new Rectangle(rx, ry, rightW, P(76));
            DrawCard(g, kpi, _t.PrimarySoft, Color.Empty, P(16));
            TextRenderer.DrawText(g, $"{pending} 项未交", _fTitle, new Rectangle(kpi.Left + P(14), kpi.Top + P(12), kpi.Width - P(28), P(28)), _t.Primary, TextFormatFlags.Left | TextFormatFlags.NoPrefix);
            TextRenderer.DrawText(g, $"其中 {exams} 场考试 · {Math.Max(0, pending - exams)} 项作业", _fSmall, new Rectangle(kpi.Left + P(14), kpi.Top + P(44), kpi.Width - P(28), P(20)), _t.Text, TextFormatFlags.Left | TextFormatFlags.NoPrefix);
            ry = kpi.Bottom + P(12);

            var anns = _host.Current.Snapshot?.Announcements ?? new List<CourseAnnouncement>();
            var annCardH = P(38) + Math.Max(1, Math.Min(5, anns.Count)) * P(58) + P(8);
            var annCard = new Rectangle(rx, ry, rightW, annCardH);
            DrawCard(g, annCard, _t.Card, _t.Line, P(16));
            TextRenderer.DrawText(g, "最新课程公告", _fH2, new Rectangle(annCard.Left + P(14), annCard.Top + P(10), annCard.Width - P(28), P(24)), _t.Text, TextFormatFlags.Left | TextFormatFlags.NoPrefix);
            var ay = annCard.Top + P(38);
            if (anns.Count == 0)
                TextRenderer.DrawText(g, "近期暂无课程公告", _fSmall, new Rectangle(annCard.Left + P(14), ay + P(10), annCard.Width - P(28), P(24)), _t.Muted, TextFormatFlags.Left | TextFormatFlags.NoPrefix);
            else
            {
                foreach (var a in anns.Take(5))
                {
                    var row = new Rectangle(annCard.Left + P(10), ay, annCard.Width - P(20), P(52));
                    _annHits.Add(new KeyValuePair<Rectangle, CourseAnnouncement>(row, a));
                    DrawCard(g, row, _t.Tile, Color.Empty, P(10));
                    TextRenderer.DrawText(g, a.Title, _fName, new Rectangle(row.Left + P(10), row.Top + P(6), row.Width - P(20), P(20)), _t.Text, TextFormatFlags.SingleLine | TextFormatFlags.EndEllipsis | TextFormatFlags.NoPrefix);
                    var dt = DateTimeOffset.FromUnixTimeSeconds(a.PostedAt).ToLocalTime().ToString("M/d", CultureInfo.InvariantCulture);
                    TextRenderer.DrawText(g, $"{a.Course} · {a.Author} · {dt}", _fSmall, new Rectangle(row.Left + P(10), row.Top + P(28), row.Width - P(20), P(18)), _t.Muted, TextFormatFlags.SingleLine | TextFormatFlags.EndEllipsis | TextFormatFlags.NoPrefix);
                    ay += P(58);
                }
            }

            // Left column (scrollable task list)
            g.SetClip(new Rectangle(0, 0, pad + leftW + P(4), _tasksCanvas.Height));
            var y = P(4) - _tasksScroll;
            var sorted = _sortByCourse
                ? items.OrderBy(i => i.Course).ThenBy(i => !Present.IsPending(i)).ThenBy(i => i.DueAt ?? long.MaxValue).ToList()
                : items.OrderBy(i => !Present.IsPending(i)).ThenBy(i => i.DueAt ?? long.MaxValue).ToList();

            var listCardH = Math.Max(P(80), sorted.Count * P(54) + P(16));
            var listCard = new Rectangle(pad, y, leftW, listCardH);
            DrawCard(g, listCard, _t.Card, _t.Line, P(16));
            var iy = listCard.Top + P(8);
            if (sorted.Count == 0)
                TextRenderer.DrawText(g, "没有匹配的作业或考试", _fBody, new Rectangle(listCard.Left, iy + P(20), listCard.Width, P(24)), _t.Muted, TextFormatFlags.HorizontalCenter | TextFormatFlags.NoPrefix);
            else
            {
                foreach (var item in sorted)
                {
                    var r = new Rectangle(listCard.Left + P(10), iy, listCard.Width - P(20), P(50));
                    _taskHits.Add(new KeyValuePair<Rectangle, Item>(new Rectangle(r.X, r.Y + _tasksScroll, r.Width, r.Height), item));
                    var pend = Present.IsPending(item);
                    var urg = Present.Urgency(item, now);
                    var pillBg = urg == "red" ? _t.RedSoft : urg == "amber" ? _t.AmberSoft : urg == "done" ? _t.Tile : _t.PrimarySoft;
                    var pillFg = urg == "red" ? _t.Red : urg == "amber" ? _t.Amber : urg == "done" ? _t.Done : _t.Primary;
                    var rem = item.DueAt.HasValue ? Present.FormatRemaining(item.DueAt.Value, now, Strings.Current) : "未设截止";
                    var pW = Math.Max(P(64), TextRenderer.MeasureText(g, rem, _fSmall).Width + P(18));
                    var pR = new Rectangle(r.Right - pW - P(6), r.Top + P(12), pW, P(24));
                    DrawCard(g, pR, pillBg, Color.Empty, P(12));
                    TextRenderer.DrawText(g, rem, _fSmall, pR, pillFg, TextFormatFlags.HorizontalCenter | TextFormatFlags.VerticalCenter | TextFormatFlags.NoPrefix);

                    var mark = !pend ? "✓" : item.Status == "unknown" ? "?" : "○";
                    var mColor = !pend ? _t.Green : item.Kind == "exam" ? _t.Purple : _t.Primary;
                    TextRenderer.DrawText(g, mark, _fName, new Rectangle(r.Left + P(6), r.Top, P(22), r.Height), mColor, TextFormatFlags.HorizontalCenter | TextFormatFlags.VerticalCenter | TextFormatFlags.NoPrefix);

                    var wStr = item.WeightPercent.HasValue ? $" · {(int)Math.Round(item.WeightPercent.Value)}%" : "";
                    TextRenderer.DrawText(g, item.Title, pend ? _fName : _fBody, new Rectangle(r.Left + P(32), r.Top + P(6), pR.Left - r.Left - P(40), P(20)), pend ? _t.Text : _t.Done, TextFormatFlags.SingleLine | TextFormatFlags.EndEllipsis | TextFormatFlags.NoPrefix);
                    TextRenderer.DrawText(g, $"{item.Course} · {Strings.Current.Kind(item.Kind)}{wStr}", _fSmall, new Rectangle(r.Left + P(32), r.Top + P(27), pR.Left - r.Left - P(40), P(18)), _t.Muted, TextFormatFlags.SingleLine | TextFormatFlags.EndEllipsis | TextFormatFlags.NoPrefix);
                    iy += P(54);
                }
            }
            _tasksContentH = listCard.Bottom + _tasksScroll;
            g.ResetClip();
        }

        // ---------- Grades Canvas (2-column wide analytics dashboard) ----------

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

            var pad = P(16);
            var leftW = Math.Max(P(340), (int)((_gradesCanvas.Width - pad * 3) * 0.52));
            var rightW = Math.Max(P(300), _gradesCanvas.Width - leftW - pad * 3);
            var rx = pad * 2 + leftW;

            // Left column: Hero GPA + What-if slider + Grade trend chart + 14-day workload chart
            var ly = pad;
            var heroH = _simulateOn ? P(178) : P(130);
            var hero = new Rectangle(pad, ly, leftW, heroH);
            DrawCard(g, hero, _t.PrimarySoft, Color.Empty, P(18));
            TextRenderer.DrawText(g, "预估绩点 · HKBU 4.0", _fName, new Rectangle(hero.Left + P(16), hero.Top + P(12), hero.Width - P(90), P(20)), _t.Text, TextFormatFlags.Left | TextFormatFlags.NoPrefix);
            var lBadge = new Rectangle(hero.Right - P(62), hero.Top + P(12), P(46), P(26));
            DrawCard(g, lBadge, _t.Primary, Color.Empty, P(13));
            TextRenderer.DrawText(g, summary.OverallLetter, _fName, lBadge, Color.White, TextFormatFlags.HorizontalCenter | TextFormatFlags.VerticalCenter | TextFormatFlags.NoPrefix);

            TextRenderer.DrawText(g, $"{GpaAnalytics.FormatGpa(summary.EstimatedGpa)} / 4.00", _fHero, new Rectangle(hero.Left + P(16), hero.Top + P(34), hero.Width - P(32), P(44)), _t.Primary, TextFormatFlags.Left | TextFormatFlags.NoPrefix);
            var rng = summary.ConservativeGpa.HasValue && summary.OptimisticGpa.HasValue
                ? $"分布区间：{GpaAnalytics.FormatGpa(summary.ConservativeGpa)} ~ {GpaAnalytics.FormatGpa(summary.OptimisticGpa)}   ·   已出分 {summary.GradedItemCount} 项"
                : $"已出分 {summary.GradedItemCount} 项";
            TextRenderer.DrawText(g, rng, _fSmall, new Rectangle(hero.Left + P(16), hero.Top + P(78), hero.Width - P(32), P(18)), _t.Text, TextFormatFlags.Left | TextFormatFlags.NoPrefix);

            var c85 = new Rectangle(hero.Left + P(16), hero.Top + P(100), P(84), P(24));
            var c90 = new Rectangle(c85.Right + P(8), hero.Top + P(100), P(84), P(24));
            var cSim = new Rectangle(c90.Right + P(8), hero.Top + P(100), P(116), P(24));
            DrawActionChip(g, c85, "85 分起 A", summary.ScaleCode == GpaAnalytics.ScaleHkbu85, () => { var s = _host.Settings; s.GpaScale = GpaAnalytics.ScaleHkbu85; _host.SaveSettings(s, false); });
            DrawActionChip(g, c90, "90 分起 A", summary.ScaleCode == GpaAnalytics.ScaleHkbu90, () => { var s = _host.Settings; s.GpaScale = GpaAnalytics.ScaleHkbu90; _host.SaveSettings(s, false); });
            DrawActionChip(g, cSim, _simulateOn ? $"期末模拟: {_simulatedScore}%" : "开启期末模拟", _simulateOn, () => { _simulateOn = !_simulateOn; _gradesCanvas.Invalidate(); });

            _simSlider.Visible = _simulateOn;
            if (_simulateOn)
            {
                _simSlider.Location = new Point(hero.Left + P(14), hero.Top + P(132));
                _simSlider.Width = hero.Width - P(28);
            }
            ly = hero.Bottom + P(12);

            var trendCard = new Rectangle(pad, ly, leftW, P(190));
            DrawCard(g, trendCard, _t.Card, _t.Line, P(16));
            TextRenderer.DrawText(g, "成绩走势折线（虚线为 A 线）", _fH2, new Rectangle(trendCard.Left + P(14), trendCard.Top + P(10), trendCard.Width - P(28), P(22)), _t.Text, TextFormatFlags.Left | TextFormatFlags.NoPrefix);
            if (summary.Trend.Count == 0)
                TextRenderer.DrawText(g, "Moodle 成绩册暂无已出分项", _fBody, new Rectangle(trendCard.Left, trendCard.Top + P(84), trendCard.Width, P(24)), _t.Muted, TextFormatFlags.HorizontalCenter | TextFormatFlags.NoPrefix);
            else
                GradeChartPainter.PaintGradeTrend(g, new Rectangle(trendCard.Left + P(8), trendCard.Top + P(34), trendCard.Width - P(16), trendCard.Height - P(42)), summary.Trend, summary.AThreshold, _t, _fSmall);
            ly = trendCard.Bottom + P(12);

            var load = GpaAnalytics.DeadlineLoadSeries(_host.Current.Snapshot?.Items ?? new List<Item>(), AppHost.NowSeconds(), 14);
            var wCard = new Rectangle(pad, ly, leftW, P(150));
            DrawCard(g, wCard, _t.Card, _t.Line, P(16));
            var peak = load.OrderByDescending(p => p.Count).FirstOrDefault();
            TextRenderer.DrawText(g, peak != null && peak.Count > 0 ? $"未来 14 天截止负荷 · 高峰 {peak.DateLabel} ({peak.Count}项)" : "未来 14 天截止负荷",
                _fH2, new Rectangle(wCard.Left + P(14), wCard.Top + P(10), wCard.Width - P(28), P(22)), _t.Text, TextFormatFlags.Left | TextFormatFlags.NoPrefix);
            GradeChartPainter.PaintWorkload(g, new Rectangle(wCard.Left + P(8), wCard.Top + P(34), wCard.Width - P(16), wCard.Height - P(42)), load, _t, _fSmall);

            // Right column: Scrollable per-course weight breakdown
            g.SetClip(new Rectangle(rx - P(4), 0, rightW + P(8), _gradesCanvas.Height));
            var ry = pad - _gradesRightScroll;
            var official = _host.Current.Snapshot?.CourseOfficialGrades ?? new Dictionary<string, string>();
            foreach (var c in summary.Courses)
            {
                official.TryGetValue(c.Course, out var og);
                var h = P(64) + (string.IsNullOrEmpty(og) ? 0 : P(18)) + (c.NeededForAPercent.HasValue ? P(20) : 0) + c.Impacts.Count * P(24) + P(12);
                var card = new Rectangle(rx, ry, rightW, h);
                DrawCard(g, card, _t.Card, _t.Line, P(16));
                var cy = card.Top + P(12);
                TextRenderer.DrawText(g, $"{c.Course}  {c.CourseName}".Trim(), _fH2, new Rectangle(card.Left + P(14), cy, card.Width - P(110), P(22)), _t.Text, TextFormatFlags.SingleLine | TextFormatFlags.EndEllipsis | TextFormatFlags.NoPrefix);
                var pill = new Rectangle(card.Right - P(96), cy, P(84), P(22));
                DrawCard(g, pill, c.Letter.StartsWith("A") ? _t.GreenSoft : _t.PrimarySoft, Color.Empty, P(11));
                TextRenderer.DrawText(g, $"{c.Letter} · {GpaAnalytics.FormatGpa(c.Gpa)}", _fSmall, pill, c.Letter.StartsWith("A") ? _t.Green : _t.Primary, TextFormatFlags.HorizontalCenter | TextFormatFlags.VerticalCenter | TextFormatFlags.NoPrefix);
                cy += P(24);
                if (!string.IsNullOrEmpty(og))
                {
                    TextRenderer.DrawText(g, $"官方总评: {og}", _fSmall, new Rectangle(card.Left + P(14), cy, card.Width - P(28), P(18)), _t.Primary, TextFormatFlags.Left | TextFormatFlags.NoPrefix);
                    cy += P(18);
                }
                TextRenderer.DrawText(g, $"已到手 {c.EarnedPoints:0.0} 分 · 已丢 {c.LostPoints:0.0} 分 · 未评 {(int)Math.Round(c.RemainingWeightPercent)}%",
                    _fSmall, new Rectangle(card.Left + P(14), cy, card.Width - P(28), P(18)), _t.Muted, TextFormatFlags.Left | TextFormatFlags.NoPrefix);
                cy += P(20);
                var bar = new Rectangle(card.Left + P(14), cy, card.Width - P(28), P(8));
                using (var rb = new SolidBrush(_t.Line)) g.FillRectangle(rb, bar);
                var ew = (int)(bar.Width * Math.Min(1.0, c.EarnedPoints / 100.0));
                var lw = (int)(bar.Width * Math.Min(1.0 - c.EarnedPoints / 100.0, c.LostPoints / 100.0));
                if (ew > 0) using (var eb = new SolidBrush(_t.Green)) g.FillRectangle(eb, bar.Left, bar.Top, ew, bar.Height);
                if (lw > 0) using (var lb = new SolidBrush(_t.Red)) g.FillRectangle(lb, bar.Left + ew, bar.Top, lw, bar.Height);
                cy += P(13);
                if (c.NeededForAPercent.HasValue)
                {
                    var n = (int)Math.Round(c.NeededForAPercent.Value);
                    var nTxt = n <= 0 ? $"已提前锁定 A (≥{(int)summary.AThreshold}分)" : n > 100 ? $"剩余拿满也难到 {(int)summary.AThreshold} 分" : $"拿 A ({(int)summary.AThreshold}分) 剩余均分需 ≥ {n}%";
                    TextRenderer.DrawText(g, nTxt, _fSmall, new Rectangle(card.Left + P(14), cy, card.Width - P(28), P(18)), n > 100 ? _t.Red : _t.Primary, TextFormatFlags.Left | TextFormatFlags.NoPrefix);
                    cy += P(20);
                }
                foreach (var imp in c.Impacts)
                {
                    var r = new Rectangle(card.Left + P(14), cy, card.Width - P(28), P(22));
                    _gradeHits.Add(new KeyValuePair<Rectangle, GradeRecord>(new Rectangle(r.X, r.Y + _gradesRightScroll, r.Width, r.Height), imp.Record));
                    var tag = imp.DeltaFromCourseAvg >= 2.0 ? "↑提分 " : imp.DeltaFromCourseAvg <= -2.0 ? "↓丢分 " : "";
                    var rightTxt = imp.Percent.HasValue ? $"{tag}{(int)Math.Round(imp.Percent.Value)}% · {(int)Math.Round(imp.WeightPercent)}%" : $"{(int)Math.Round(imp.WeightPercent)}% · 未出分";
                    var rw = TextRenderer.MeasureText(g, rightTxt, _fSmall).Width + P(6);
                    TextRenderer.DrawText(g, imp.Record.Title, _fSmall, new Rectangle(r.Left, r.Top, Math.Max(40, r.Width - rw), r.Height), _t.Muted, TextFormatFlags.SingleLine | TextFormatFlags.EndEllipsis | TextFormatFlags.VerticalCenter | TextFormatFlags.NoPrefix);
                    TextRenderer.DrawText(g, rightTxt, _fSmall, new Rectangle(r.Right - rw, r.Top, rw, r.Height),
                        imp.DeltaFromCourseAvg >= 2.0 ? _t.Green : imp.DeltaFromCourseAvg <= -2.0 ? _t.Red : _t.Text, TextFormatFlags.Right | TextFormatFlags.VerticalCenter | TextFormatFlags.NoPrefix);
                    cy += P(24);
                }
                ry = card.Bottom + P(12);
            }
            _gradesRightH = ry + _gradesRightScroll;
            g.ResetClip();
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
