using System;
using System.Collections.Generic;
using System.Drawing;
using System.Drawing.Drawing2D;
using System.Globalization;
using System.IO;
using System.Linq;
using System.Windows.Forms;
using HomeworkWidget.Core;
using Microsoft.Win32;

namespace HomeworkWidget.App
{
    public class WidgetForm : Form
    {
        private static readonly Strings Tx = Strings.Current;
        private const long RedFull = 72 * 3600;

        private readonly AppHost _host;
        private readonly float _s;
        private Theme _t = Theme.Current();
        private string _view = "tasks"; // "tasks" | "courses" | "grades" | "files" | "settings"
        private bool _exiting;
        private int _scroll, _contentHeight, _hover = -1;
        private bool _simulateOn;
        private int _simulatedScore = 85;

        private readonly List<KeyValuePair<Rectangle, Item>> _rows = new List<KeyValuePair<Rectangle, Item>>();
        private readonly List<KeyValuePair<Rectangle, CourseAnnouncement>> _annHits = new List<KeyValuePair<Rectangle, CourseAnnouncement>>();
        private readonly List<KeyValuePair<Rectangle, GradeRecord>> _gradeHits = new List<KeyValuePair<Rectangle, GradeRecord>>();
        private readonly List<KeyValuePair<Rectangle, Action>> _actionHits = new List<KeyValuePair<Rectangle, Action>>();
        private readonly List<KeyValuePair<Rectangle, string>> _tabHits = new List<KeyValuePair<Rectangle, string>>();
        private Rectangle _titleRect, _bannerRect, _contentRect, _navRect;
        private readonly Rectangle[] _icons = new Rectangle[5];
        private DashboardForm _dashboard;

        private const string UiFont = "Microsoft YaHei UI";
        private readonly Font _fTitle, _fName, _fMeta, _fTime, _fSmall, _fIcon, _fHero;
        private readonly NotifyIcon _tray;
        private readonly ToolStripMenuItem _pinItem;
        private readonly ToolStripMenuItem _desktopPinItem;
        private readonly ToolStripMenuItem _lockPosItem;
        private readonly Timer _refreshTimer = new Timer { Interval = 15 * 60 * 1000 };
        private readonly Timer _tickTimer = new Timer { Interval = 60 * 1000 };
        private readonly IntPtr _iconHandle;
        private readonly System.Threading.EventWaitHandle _showEvent = new System.Threading.EventWaitHandle(false, System.Threading.EventResetMode.AutoReset, Program.ShowWindowEventName);
        private readonly System.Threading.RegisteredWaitHandle _showWait;

        // Settings panel controls
        private readonly FlowLayoutPanel _settings = new FlowLayoutPanel { FlowDirection = FlowDirection.TopDown, WrapContents = false, AutoScroll = true, Visible = false };
        private readonly TextBox _token = new TextBox { UseSystemPasswordChar = true, BorderStyle = BorderStyle.FixedSingle };
        private readonly TextBox _keywords = new TextBox { BorderStyle = BorderStyle.FixedSingle };
        private readonly CheckBox _showGradesCheck = new CheckBox { Text = "显示成绩折线与预估 GPA", AutoSize = true };
        private readonly CheckBox _boot = new CheckBox { Text = Tx.OpenAtLogin, AutoSize = true };
        private readonly Label _log = new Label { AutoSize = true };
        private readonly Button _schoolLogin = new Button { Text = Tx.SchoolLogin, AutoSize = true, FlatStyle = FlatStyle.Flat };
        private readonly Label _loginStatus = new Label { AutoSize = true, Tag = "wrap" };
        private readonly Button _saveToken = new Button { Text = Tx.SaveAndRefresh, AutoSize = true, FlatStyle = FlatStyle.Flat };
        private readonly Button _saveOther = new Button { Text = Tx.SaveSettings, AutoSize = true, FlatStyle = FlatStyle.Flat };
        private readonly Button _checkPerms = new Button { Text = "查看 Moodle Key 只读权限清单", AutoSize = true, FlatStyle = FlatStyle.Flat };
        private readonly List<Label> _labels = new List<Label>();

        // Files sync panel controls
        private readonly FlowLayoutPanel _filesPanel = new FlowLayoutPanel { FlowDirection = FlowDirection.TopDown, WrapContents = false, AutoScroll = true, Visible = false };
        private readonly CheckBox _autoSyncCheck = new CheckBox { Text = "每 15 分钟定时增量抓取新课件到本地", AutoSize = true };
        private readonly TextBox _syncFolderBox = new TextBox { BorderStyle = BorderStyle.FixedSingle, ReadOnly = true };
        private readonly Button _browseFolderBtn = new Button { Text = "选择文件夹", AutoSize = true, FlatStyle = FlatStyle.Flat };
        private readonly Button _syncNowBtn = new Button { Text = "立即抓取文件", AutoSize = true, FlatStyle = FlatStyle.Flat };
        private readonly Button _openFolderBtn = new Button { Text = "打开文件夹", AutoSize = true, FlatStyle = FlatStyle.Flat };
        private readonly Label _syncStatusLabel = new Label { AutoSize = true, Tag = "wrap" };
        private readonly ListBox _filesList = new ListBox { BorderStyle = BorderStyle.FixedSingle, IntegralHeight = false };
        private readonly List<Label> _fileLabels = new List<Label>();

        public WidgetForm(AppHost host)
        {
            _host = host;
            using (var g = CreateGraphics()) _s = g.DpiX / 96f;
            Text = Tx.AppName;
            FormBorderStyle = FormBorderStyle.None;
            ShowInTaskbar = false;
            StartPosition = FormStartPosition.Manual;
            SetStyle(ControlStyles.OptimizedDoubleBuffer | ControlStyles.AllPaintingInWmPaint | ControlStyles.UserPaint | ControlStyles.ResizeRedraw, true);
            MinimumSize = Px(340, 420);
            Font = new Font(UiFont, 9f);
            _fTitle = new Font(UiFont, 10.5f, FontStyle.Bold);
            _fHero = new Font(UiFont, 22f, FontStyle.Bold);
            _fName = new Font(UiFont, 9.5f, FontStyle.Bold);
            _fMeta = new Font(UiFont, 8f);
            _fTime = new Font(UiFont, 10f, FontStyle.Bold);
            _fSmall = new Font(UiFont, 8f);
            _fIcon = new Font("Segoe MDL2 Assets", 9f);

            var st = host.Settings;
            var area = Screen.PrimaryScreen.WorkingArea;
            Size = st.Width.HasValue && st.Height.HasValue ? new Size(st.Width.Value, st.Height.Value) : Px(390, 580);
            Location = st.X.HasValue && st.Y.HasValue && SystemInformation.VirtualScreen.Contains(st.X.Value + 20, st.Y.Value + 20)
                ? new Point(st.X.Value, st.Y.Value)
                : new Point(area.Right - Width - (int)(16 * _s), area.Bottom - Height - (int)(16 * _s));
            TopMost = st.AlwaysOnTop;

            BuildSettings();
            BuildFilesPanel();
            using (var bmp = TrayBitmap()) _iconHandle = bmp.GetHicon();
            var mode = EffectivePinMode(st);
            _desktopPinItem = new ToolStripMenuItem("挂件贴在桌面底层（不挡窗口）", null, (o, e) => SetPinMode(EffectivePinMode(_host.Settings) == "desktop" ? "normal" : "desktop")) { Checked = mode == "desktop" };
            _pinItem = new ToolStripMenuItem(Tx.Pin, null, (o, e) => SetPinMode(EffectivePinMode(_host.Settings) == "topmost" ? "desktop" : "topmost")) { Checked = mode == "topmost" };
            _lockPosItem = new ToolStripMenuItem("锁定挂件位置（防误拖）", null, (o, e) => ToggleLockPosition()) { Checked = st.LockPosition };
            var menu = new ContextMenuStrip();
            menu.Items.Add("打开控制与分析大窗", null, (o, e) => OpenDashboard("tasks"));
            menu.Items.Add(Tx.ShowHide, null, (o, e) => ToggleVisible());
            menu.Items.Add(new ToolStripSeparator());
            menu.Items.Add(_desktopPinItem);
            menu.Items.Add(_pinItem);
            menu.Items.Add(_lockPosItem);
            menu.Items.Add("挂件归位右上角", null, (o, e) => SnapToCorner("top-right"));
            menu.Items.Add("挂件归位右下角", null, (o, e) => SnapToCorner("bottom-right"));
            menu.Items.Add(new ToolStripSeparator());
            menu.Items.Add(Tx.Refresh, null, async (o, e) => await _host.Refresh());
            menu.Items.Add("立即同步课件", null, async (o, e) => await _host.SyncFilesNow());
            menu.Items.Add("打开课件文件夹", null, (o, e) => _host.OpenSyncFolder());
            menu.Items.Add(new ToolStripSeparator());
            menu.Items.Add(Tx.Quit, null, (o, e) => { _exiting = true; _dashboard?.Close(); Close(); });
            _tray = new NotifyIcon { Icon = Icon.FromHandle(_iconHandle), Text = Tx.AppName, ContextMenuStrip = menu, Visible = true };
            _tray.MouseClick += (o, e) => { if (e.Button == MouseButtons.Left) ToggleVisible(); };
            _tray.MouseDoubleClick += (o, e) => { if (e.Button == MouseButtons.Left) OpenDashboard("tasks"); };
            _showWait = System.Threading.ThreadPool.RegisterWaitForSingleObject(_showEvent, (s, t) =>
            {
                if (IsHandleCreated && !IsDisposed)
                {
                    BeginInvoke(new Action(() =>
                    {
                        if (!Visible)
                        {
                            Show();
                            if (EffectivePinMode(_host.Settings) == "desktop") NativeMethods.SendToDesktopBottom(Handle);
                        }
                        OpenDashboard(_view == "courses" ? "tasks" : _view);
                    }));
                }
            }, null, -1, false);

            _host.StateChanged += () => { if (IsHandleCreated) BeginInvoke(new Action(OnStateChanged)); };
            _refreshTimer.Tick += async (o, e) => await _host.Refresh();
            _tickTimer.Tick += (o, e) => { if (Visible && _view != "settings" && _view != "files") Invalidate(); };
            SystemEvents.UserPreferenceChanged += OnUserPreferenceChanged;
            SystemEvents.PowerModeChanged += OnPowerModeChanged;
            if (_host.Current.State == "no_token") _view = "settings";
            ApplyTheme();
        }

        private Size Px(int w, int h) => new Size((int)(w * _s), (int)(h * _s));
        private int P(float v) => (int)(v * _s);

        protected override async void OnShown(EventArgs e)
        {
            base.OnShown(e);
            NativeMethods.RoundCorners(Handle);
            ApplyPinMode();
            if (_host.Settings.OpenAtLogin) _host.ApplyLogin(true);
            _refreshTimer.Start();
            _tickTimer.Start();
            // Open the wide Dashboard on normal user launch so the app is immediately visible in the taskbar & center screen.
            var silent = Environment.GetCommandLineArgs().Any(a => string.Equals(a, "--silent", StringComparison.OrdinalIgnoreCase));
            if (!silent)
            {
                OpenDashboard(_host.Current.State == "no_token" ? "settings" : "tasks");
            }
            await _host.Refresh();
            NativeMethods.TrimMemory();
        }

        private void OnStateChanged()
        {
            if (_view == "settings" && _host.Current.State != "no_token" && _token.Tag as string == "setup") { _view = "tasks"; _scroll = 0; _token.Tag = null; }
            if (_view == "grades" && !_host.Settings.ShowGrades) { _view = "tasks"; _scroll = 0; }
            UpdateSettingsText();
            UpdateFilesText();
            LayoutPanels();
            Invalidate();
        }

        private void OnUserPreferenceChanged(object sender, UserPreferenceChangedEventArgs e)
        {
            _t = Theme.Current();
            ApplyTheme();
        }

        private async void OnPowerModeChanged(object sender, PowerModeChangedEventArgs e)
        {
            if (e.Mode == PowerModes.Resume) await _host.Refresh();
        }

        // ---------- settings panel ----------

        private Label AddLabel(FlowLayoutPanel panel, List<Label> list, string text, bool heading)
        {
            var label = new Label { Text = text, AutoSize = true, Font = heading ? _fName : _fMeta, Margin = new Padding(0, P(heading ? 12 : 3), 0, P(3)) };
            list.Add(label);
            panel.Controls.Add(label);
            return label;
        }

        private void BuildSettings()
        {
            _settings.Padding = new Padding(P(14), P(4), P(14), P(14));
            AddLabel(_settings, _labels, Tx.ConnectHeading, true);
            AddLabel(_settings, _labels, Tx.ConnectHelp, false).Tag = "wrap";
            _schoolLogin.Margin = new Padding(0, P(6), 0, P(3));
            _settings.Controls.Add(_schoolLogin);
            _loginStatus.Margin = new Padding(0, P(3), 0, P(3));
            _labels.Add(_loginStatus);
            _settings.Controls.Add(_loginStatus);
            AddLabel(_settings, _labels, Tx.PasteHeading, true);
            _settings.Controls.Add(_token);
            AddLabel(_settings, _labels, Tx.PasteHelp, false).Tag = "wrap";
            _settings.Controls.Add(_saveToken);

            AddLabel(_settings, _labels, "成绩与隐私", true);
            _showGradesCheck.Margin = new Padding(0, P(4), 0, P(3));
            _settings.Controls.Add(_showGradesCheck);

            AddLabel(_settings, _labels, "Moodle Key 只读权限自检", true);
            _checkPerms.Margin = new Padding(0, P(4), 0, P(3));
            _settings.Controls.Add(_checkPerms);

            AddLabel(_settings, _labels, Tx.KeywordsHeading, true);
            _settings.Controls.Add(_keywords);
            AddLabel(_settings, _labels, Tx.KeywordsHelp, false).Tag = "wrap";
            _boot.Margin = new Padding(0, P(8), 0, P(3));
            _settings.Controls.Add(_boot);
            _settings.Controls.Add(_saveOther);
            AddLabel(_settings, _labels, Tx.TokenLogHeading, true);
            _settings.Controls.Add(_log);
            Controls.Add(_settings);

            _schoolLogin.Click += async (o, e) =>
            {
                _token.Tag = _host.Current.State == "no_token" ? "setup" : null;
                await _host.BeginSchoolLogin();
                if (_host.Current.State == "ok" && !_host.LoginPending && _host.LoginConnected) { _view = "tasks"; LayoutPanels(); Invalidate(); }
            };
            _saveToken.Click += async (o, e) =>
            {
                if (_token.Text.Trim().Length == 0) { _token.Focus(); return; }
                _saveToken.Text = Tx.Connecting;
                _token.Tag = _host.Current.State == "no_token" ? "setup" : null;
                var value = _token.Text;
                _token.Text = "";
                await _host.SetToken(value);
                _saveToken.Text = Tx.SaveAndRefresh;
                if (_host.Current.State == "ok") { _view = "tasks"; LayoutPanels(); Invalidate(); }
            };
            _showGradesCheck.CheckedChanged += (o, e) =>
            {
                var st = _host.Settings;
                if (st.ShowGrades == _showGradesCheck.Checked) return;
                st.ShowGrades = _showGradesCheck.Checked;
                _host.SaveSettings(st, false);
            };
            _checkPerms.Click += async (o, e) =>
            {
                _checkPerms.Enabled = false;
                _checkPerms.Text = "正在查询学校服务器权限…";
                try
                {
                    var report = await _host.InspectPermissions();
                    var summary = report.ToSummaryText();
                    var res = MessageBox.Show(
                        summary + "\n\n点击「是」复制权限摘要（不含任何令牌）。",
                        "Moodle Key 只读权限自检",
                        MessageBoxButtons.YesNo,
                        MessageBoxIcon.Information);
                    if (res == DialogResult.Yes) Clipboard.SetText(summary);
                }
                catch (Exception ex)
                {
                    MessageBox.Show("查询失败：" + ex.Message, "Moodle Key 权限自检", MessageBoxButtons.OK, MessageBoxIcon.Warning);
                }
                finally
                {
                    _checkPerms.Enabled = true;
                    _checkPerms.Text = "查看 Moodle Key 只读权限清单";
                }
            };
            _keywords.TextChanged += (o, e) => _saveOther.Text = Tx.SaveSettings;
            _boot.CheckedChanged += (o, e) => _saveOther.Text = Tx.SaveSettings;
            _saveOther.Click += (o, e) =>
            {
                var st = _host.Settings;
                st.Keywords = _keywords.Text.Split(',', '，').Select(k => k.Trim()).Where(k => k.Length > 0).ToList();
                st.OpenAtLogin = _boot.Checked;
                st.ShowGrades = _showGradesCheck.Checked;
                _host.SaveSettings(st, true);
                _saveOther.Text = Tx.Saved;
            };
            UpdateSettingsText();
        }

        // ---------- files sync panel ----------

        private void BuildFilesPanel()
        {
            _filesPanel.Padding = new Padding(P(14), P(4), P(14), P(14));
            AddLabel(_filesPanel, _fileLabels, "定时抓取 Moodle 课件到本地文件夹", true);
            AddLabel(_filesPanel, _fileLabels, "纯只读流式下载（8 KB 缓冲，极低内存），按「课程 / 章节」自动归档，未修改文件自动跳过。", false).Tag = "wrap";
            _autoSyncCheck.Margin = new Padding(0, P(8), 0, P(6));
            _filesPanel.Controls.Add(_autoSyncCheck);

            AddLabel(_filesPanel, _fileLabels, "同步文件夹", true);
            _filesPanel.Controls.Add(_syncFolderBox);

            var btnRow = new FlowLayoutPanel { FlowDirection = FlowDirection.LeftToRight, AutoSize = true, Margin = new Padding(0, P(6), 0, P(6)) };
            btnRow.Controls.Add(_browseFolderBtn);
            btnRow.Controls.Add(_syncNowBtn);
            btnRow.Controls.Add(_openFolderBtn);
            _filesPanel.Controls.Add(btnRow);

            _syncStatusLabel.Margin = new Padding(0, P(4), 0, P(8));
            _fileLabels.Add(_syncStatusLabel);
            _filesPanel.Controls.Add(_syncStatusLabel);

            AddLabel(_filesPanel, _fileLabels, "已发现课程文件（双击打开本地文件）", true);
            _filesList.Height = P(210);
            _filesPanel.Controls.Add(_filesList);
            Controls.Add(_filesPanel);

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
                        UpdateFilesText();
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
            UpdateFilesText();
        }

        private void UpdateSettingsText()
        {
            var st = _host.Settings;
            if (!_keywords.Focused) _keywords.Text = string.Join(", ", st.Keywords);
            _boot.Checked = st.OpenAtLogin;
            _showGradesCheck.Checked = st.ShowGrades;
            var log = _host.TokenLog;
            _log.Text = Tx.TokenLog(log.SetAt, log.LastOkAt, log.InvalidAt);
            _loginStatus.Text = _host.LoginStatus ?? "";
            _loginStatus.Visible = !string.IsNullOrEmpty(_host.LoginStatus);
            _schoolLogin.Text = _host.LoginPending ? Tx.SchoolLoginReopen : Tx.SchoolLogin;
            _checkPerms.Visible = _host.Current.State != "no_token";
        }

        private void UpdateFilesText()
        {
            var st = _host.Settings;
            _autoSyncCheck.Checked = st.AutoSyncFiles;
            _syncFolderBox.Text = string.IsNullOrWhiteSpace(st.SyncFolder) ? FileSyncService.DefaultSyncFolder() : st.SyncFolder;
            var fs = _host.FileSync;
            _syncNowBtn.Enabled = !fs.Running && _host.Current.State != "no_token";
            _syncNowBtn.Text = fs.Running ? "正在同步…" : "立即抓取文件";
            var files = _host.Current.Snapshot?.Files ?? new List<CourseFile>();
            if (fs.Running)
                _syncStatusLabel.Text = $"正在增量同步 {fs.TotalFiles} 个文件…";
            else if (fs.LastSyncAt.HasValue)
            {
                var tm = DateTimeOffset.FromUnixTimeSeconds(fs.LastSyncAt.Value).ToLocalTime().ToString("HH:mm", CultureInfo.InvariantCulture);
                _syncStatusLabel.Text = $"上次同步 {tm} · 共 {files.Count} 个文件（新增 {fs.DownloadedThisRun}，跳过 {fs.SkippedThisRun}）";
            }
            else
                _syncStatusLabel.Text = $"已发现 {files.Count} 个可下载课件，点击「立即抓取文件」开始同步。";

            _filesList.BeginUpdate();
            _filesList.Items.Clear();
            foreach (var f in files)
            {
                var sizeKb = f.FileSize > 0 ? $" ({Math.Max(1, f.FileSize / 1024)} KB)" : "";
                _filesList.Items.Add($"[{f.Course}] {f.FileName}{sizeKb}");
            }
            _filesList.EndUpdate();
        }

        private void ApplyTheme()
        {
            BackColor = _t.Back;
            foreach (var panel in new[] { _settings, _filesPanel })
            {
                panel.BackColor = _t.Back;
                foreach (Control c in panel.Controls)
                {
                    c.ForeColor = _t.Text;
                    c.BackColor = _t.Back;
                    if (c is FlowLayoutPanel sub)
                    {
                        sub.BackColor = _t.Back;
                        foreach (Control sc in sub.Controls) { sc.ForeColor = _t.Text; sc.BackColor = _t.Card; }
                    }
                }
            }
            foreach (var l in _labels.Concat(_fileLabels).Where(l => l.Font == _fMeta)) l.ForeColor = _t.Muted;
            _log.ForeColor = _t.Muted;
            _syncStatusLabel.ForeColor = _t.Primary;
            foreach (var box in new[] { _token, _keywords, _syncFolderBox }) { box.BackColor = _t.Card; box.ForeColor = _t.Text; }
            _filesList.BackColor = _t.Card; _filesList.ForeColor = _t.Text;
            foreach (var b in new[] { _saveToken, _saveOther, _checkPerms, _browseFolderBtn, _openFolderBtn })
            {
                b.FlatAppearance.BorderColor = _t.Line; b.BackColor = _t.Card; b.ForeColor = _t.Text;
            }
            foreach (var primaryBtn in new[] { _schoolLogin, _syncNowBtn })
            {
                primaryBtn.FlatAppearance.BorderColor = _t.Primary;
                primaryBtn.BackColor = _t.Primary;
                primaryBtn.ForeColor = Color.White;
            }
            _loginStatus.ForeColor = _t.Text;
            Invalidate(true);
        }

        private void LayoutPanels()
        {
            var top = HeaderHeight + BannerHeight;
            var h = Math.Max(0, ClientSize.Height - top - NavHeight);
            var inner = Math.Max(120, ClientSize.Width - P(28) - SystemInformation.VerticalScrollBarWidth);

            _settings.Bounds = new Rectangle(0, top, ClientSize.Width, h);
            _token.Width = _keywords.Width = inner;
            foreach (var l in _labels.Where(l => (l.Tag as string) == "wrap")) l.MaximumSize = new Size(inner, 0);
            _settings.Visible = _view == "settings";

            _filesPanel.Bounds = new Rectangle(0, top, ClientSize.Width, h);
            _syncFolderBox.Width = inner;
            _filesList.Width = inner;
            foreach (var l in _fileLabels.Where(l => (l.Tag as string) == "wrap")) l.MaximumSize = new Size(inner, 0);
            _filesPanel.Visible = _view == "files";
        }

        protected override void OnResize(EventArgs e)
        {
            base.OnResize(e);
            if (_settings != null) LayoutPanels();
        }

        protected override void OnResizeEnd(EventArgs e)
        {
            base.OnResizeEnd(e);
            var st = _host.Settings;
            if (st.X == Left && st.Y == Top && st.Width == Width && st.Height == Height) return;
            st.X = Left; st.Y = Top; st.Width = Width; st.Height = Height;
            _host.SaveSettings(st, false);
        }

        // ---------- painting ----------

        private int HeaderHeight => P(42);
        private int NavHeight => P(48);
        private int BannerHeight => BannerText() == null ? 0 : P(28);

        private string BannerText()
        {
            var c = _host.Current;
            if (c.State == "stale") return Tx.Banner(c.StaleSince);
            if (c.State == "token_invalid") return Tx.TokenInvalidBanner;
            return null;
        }

        private List<Item> Items => Present.FilterVisible(_host.Current.Snapshot?.Items, _host.Settings.HideLateSubmissions);

        private const TextFormatFlags Line = TextFormatFlags.SingleLine | TextFormatFlags.NoPrefix | TextFormatFlags.EndEllipsis | TextFormatFlags.VerticalCenter;

        protected override void OnPaint(PaintEventArgs e)
        {
            var g = e.Graphics;
            g.Clear(_t.Back);
            var now = AppHost.NowSeconds();
            var items = Items;
            var left = items.Count(Present.IsPending);

            _settings.Visible = _view == "settings";
            _filesPanel.Visible = _view == "files";
            _rows.Clear();
            _annHits.Clear();
            _gradeHits.Clear();
            _actionHits.Clear();

            if (_view != "settings" && _view != "files")
            {
                _contentRect = new Rectangle(0, HeaderHeight + BannerHeight, ClientSize.Width, Math.Max(0, ClientSize.Height - HeaderHeight - BannerHeight - NavHeight));
                g.SetClip(_contentRect);
                var y = _contentRect.Top + P(8) - _scroll;
                if (_view == "grades") y = PaintGrades(g, items, now, y);
                else if (_view == "courses") y = PaintCourses(g, items, now, y);
                else y = PaintTasks(g, items, now, y);

                _contentHeight = y + _scroll - _contentRect.Top + P(14);
                var maxScroll = Math.Max(0, _contentHeight - _contentRect.Height);
                if (_scroll > maxScroll)
                {
                    _scroll = maxScroll;
                    if (IsHandleCreated && !IsDisposed) BeginInvoke(new Action(Invalidate));
                }
                g.ResetClip();
            }

            PaintChrome(g, left);
            PaintBottomNav(g);
            using (var pen = new Pen(_t.Line)) g.DrawRectangle(pen, 0, 0, ClientSize.Width - 1, ClientSize.Height - 1);
        }

        private void PaintChrome(Graphics g, int left)
        {
            var hh = HeaderHeight;
            using (var ground = new SolidBrush(_t.Back)) g.FillRectangle(ground, 0, 0, ClientSize.Width, hh + BannerHeight);
            using (var seal = new SolidBrush(_t.Primary))
            {
                g.SmoothingMode = SmoothingMode.AntiAlias;
                g.FillEllipse(seal, P(12), hh / 2 - P(5), P(10), P(10));
                g.SmoothingMode = SmoothingMode.None;
            }
            var title = _view == "settings" ? Tx.Settings
                : _view == "files" ? "课件同步"
                : _view == "grades" ? "成绩与 GPA"
                : _view == "courses" ? Tx.CoursesTitle(left)
                : Tx.LeftTitle(left);
            var titleSize = TextRenderer.MeasureText(g, title, _fTitle, Size.Empty, TextFormatFlags.SingleLine | TextFormatFlags.NoPrefix);
            _titleRect = new Rectangle(P(26), 0, titleSize.Width + P(8), hh);
            TextRenderer.DrawText(g, title, _fTitle, _titleRect, _t.Text, Line);

            var snap = _host.Current.Snapshot;
            // Icons: [0]=Expand Dashboard, [1]=Refresh, [2]=Lock Position, [3]=Pin Mode, [4]=Hide to Tray
            var glyphs = new[] { "\uE740", "\uE72C", _host.Settings.LockPosition ? "\uE72E" : "\uE785", "\uE718", "\uE711" };
            var pinMode = EffectivePinMode(_host.Settings);
            for (var i = 0; i < 5; i++)
            {
                _icons[i] = new Rectangle(ClientSize.Width - P(6) - (5 - i) * P(26), hh / 2 - P(14), P(26), P(28));
                var highlight = (i == 2 && _host.Settings.LockPosition) || (i == 3 && pinMode == "topmost") || (i == 0);
                var clr = i == 0 ? _t.Primary : highlight ? _t.Primary : _t.Text;
                TextRenderer.DrawText(g, glyphs[i], _fIcon, _icons[i], clr, TextFormatFlags.HorizontalCenter | TextFormatFlags.VerticalCenter | TextFormatFlags.NoPrefix);
            }
            if (_host.IsRefreshing || snap != null)
            {
                var upd = new Rectangle(_titleRect.Right + P(2), 0, _icons[0].Left - _titleRect.Right - P(4), hh);
                if (upd.Width > P(24))
                    TextRenderer.DrawText(g, _host.IsRefreshing ? Tx.Refreshing : Tx.UpdatedAt(snap.FetchedAt), _fSmall, upd, _t.Muted, Line);
            }
            using (var pen = new Pen(_t.Line)) g.DrawLine(pen, 0, hh - 1, ClientSize.Width, hh - 1);

            var banner = BannerText();
            _bannerRect = banner == null ? Rectangle.Empty : new Rectangle(0, hh, ClientSize.Width, BannerHeight);
            if (banner != null)
            {
                using (var b = new SolidBrush(_t.Banner)) g.FillRectangle(b, _bannerRect);
                TextRenderer.DrawText(g, banner, _fMeta, Rectangle.Inflate(_bannerRect, -P(12), 0), _t.BannerText, Line);
            }
        }

        private void PaintBottomNav(Graphics g)
        {
            var nh = NavHeight;
            _navRect = new Rectangle(0, ClientSize.Height - nh, ClientSize.Width, nh);
            using (var bg = new SolidBrush(_t.Card)) g.FillRectangle(bg, _navRect);
            using (var pen = new Pen(_t.Line)) g.DrawLine(pen, 0, _navRect.Top, ClientSize.Width, _navRect.Top);

            _tabHits.Clear();
            var tabs = new List<(string id, string label)>();
            tabs.Add(("tasks", "待办"));
            if (_host.Settings.ShowGrades) tabs.Add(("grades", "成绩"));
            tabs.Add(("files", "文件"));
            tabs.Add(("settings", "设置"));

            var w = ClientSize.Width / tabs.Count;
            for (var i = 0; i < tabs.Count; i++)
            {
                var r = new Rectangle(i * w, _navRect.Top, i == tabs.Count - 1 ? ClientSize.Width - i * w : w, nh);
                var active = (tabs[i].id == "tasks" && (_view == "tasks" || _view == "courses")) || _view == tabs[i].id;
                _tabHits.Add(new KeyValuePair<Rectangle, string>(r, tabs[i].id));
                if (active)
                {
                    var pill = new Rectangle(r.Left + (r.Width - P(56)) / 2, r.Top + P(8), P(56), nh - P(16));
                    using (var path = Rounded(pill, P(14)))
                    using (var fill = new SolidBrush(_t.PrimarySoft))
                    {
                        g.SmoothingMode = SmoothingMode.AntiAlias;
                        g.FillPath(fill, path);
                        g.SmoothingMode = SmoothingMode.None;
                    }
                }
                TextRenderer.DrawText(g, tabs[i].label, active ? _fName : _fMeta, r, active ? _t.Primary : _t.Muted,
                    TextFormatFlags.HorizontalCenter | TextFormatFlags.VerticalCenter | TextFormatFlags.NoPrefix);
            }
        }

        private int PaintAnnouncementsStrip(Graphics g, int y)
        {
            var anns = _host.Current.Snapshot?.Announcements;
            if (anns == null || anns.Count == 0) return y;
            var shown = anns.Take(2).ToList();
            var cardH = P(28) + shown.Count * P(32) + P(6);
            var card = new Rectangle(P(10), y, ClientSize.Width - P(20), cardH);
            using (var path = Rounded(card, P(12)))
            using (var fill = new SolidBrush(_t.PrimarySoft))
            {
                g.SmoothingMode = SmoothingMode.AntiAlias;
                g.FillPath(fill, path);
                g.SmoothingMode = SmoothingMode.None;
            }
            TextRenderer.DrawText(g, "最新课程公告", _fSmall, new Rectangle(card.Left + P(10), y + P(6), card.Width - P(20), P(18)), _t.Primary, Line);
            var cy = y + P(26);
            foreach (var ann in shown)
            {
                var rowR = new Rectangle(card.Left + P(8), cy, card.Width - P(16), P(28));
                _annHits.Add(new KeyValuePair<Rectangle, CourseAnnouncement>(new Rectangle(rowR.X, rowR.Y + _scroll, rowR.Width, rowR.Height), ann));
                using (var path = Rounded(rowR, P(8)))
                using (var fill = new SolidBrush(_t.Card))
                {
                    g.SmoothingMode = SmoothingMode.AntiAlias;
                    g.FillPath(fill, path);
                    g.SmoothingMode = SmoothingMode.None;
                }
                TextRenderer.DrawText(g, $"[{ann.Course}] {ann.Title}", _fMeta, Rectangle.Inflate(rowR, -P(8), 0), _t.Text, Line);
                cy += P(32);
            }
            return y + cardH + P(6);
        }

        private int PaintTasks(Graphics g, List<Item> items, long now, int y)
        {
            y = PaintAnnouncementsStrip(g, y);
            var tz = (int)TimeZoneInfo.Local.GetUtcOffset(DateTime.UtcNow).TotalMinutes;
            var groups = Present.GroupByTime(items, now, tz);
            if (groups.Count == 0) return PaintEmpty(g, y);
            foreach (var group in groups)
            {
                TextRenderer.DrawText(g, Tx.Bucket(group.Code), _fSmall, new Rectangle(P(12), y, ClientSize.Width, P(24)), _t.Muted, Line | TextFormatFlags.Bottom);
                y += P(26);
                foreach (var item in group.Items) y = PaintRow(g, item, now, P(6), y, ClientSize.Width - P(12));
            }
            return y;
        }

        private int PaintCourses(Graphics g, List<Item> items, long now, int y)
        {
            y = PaintAnnouncementsStrip(g, y);
            var groups = Present.GroupByCourse(items);
            if (groups.Count == 0) return PaintEmpty(g, y);
            foreach (var group in groups)
            {
                y += P(8);
                var cardTop = y;
                var height = P(44) + group.Items.Count * P(48) + P(4);
                var card = new Rectangle(P(10), cardTop, ClientSize.Width - P(20), height);
                DrawCard(g, card, _t.Card, _t.Line, P(12));
                TextRenderer.DrawText(g, (group.Course + " " + group.CourseName).Trim(), _fName, new Rectangle(card.Left + P(10), y + P(6), card.Width - P(20), P(20)), _t.Text, Line);
                var left = group.Items.Count(Present.IsPending);
                TextRenderer.DrawText(g, left > 0 ? Tx.CourseLeft(left) : Tx.AllHandedIn, _fMeta, new Rectangle(card.Left + P(10), y + P(24), card.Width - P(20), P(16)), _t.Primary, Line);
                y += P(44);
                foreach (var item in group.Items) y = PaintRow(g, item, now, card.Left + P(4), y, card.Width - P(8));
                y = cardTop + height;
            }
            return y;
        }

        private int PaintGrades(Graphics g, List<Item> items, long now, int y)
        {
            var st = _host.Settings;
            var hidden = new HashSet<string>(st.HiddenGradeCourses ?? new List<string>());
            var grades = (_host.Current.Snapshot?.Grades ?? new List<GradeRecord>()).Where(gr => !hidden.Contains(gr.Course)).ToList();
            var summary = GpaAnalytics.Summarize(grades, st.GpaScale, _simulateOn ? (double?)_simulatedScore : null);

            // 1. Hero GPA card
            var hero = new Rectangle(P(10), y, ClientSize.Width - P(20), P(116));
            DrawCard(g, hero, _t.PrimarySoft, Color.Empty, P(16));
            TextRenderer.DrawText(g, "预估绩点 (HKBU 4.0)", _fMeta, new Rectangle(hero.Left + P(14), hero.Top + P(10), hero.Width - P(90), P(18)), _t.Text, Line);

            var badgeR = new Rectangle(hero.Right - P(54), hero.Top + P(10), P(40), P(22));
            DrawCard(g, badgeR, _t.Primary, Color.Empty, P(11));
            TextRenderer.DrawText(g, summary.OverallLetter, _fMeta, badgeR, Color.White, TextFormatFlags.HorizontalCenter | TextFormatFlags.VerticalCenter | TextFormatFlags.NoPrefix);

            TextRenderer.DrawText(g, GpaAnalytics.FormatGpa(summary.EstimatedGpa) + " / 4.00", _fHero,
                new Rectangle(hero.Left + P(14), hero.Top + P(28), hero.Width - P(28), P(36)), _t.Primary, Line);

            var rangeTxt = summary.ConservativeGpa.HasValue && summary.OptimisticGpa.HasValue
                ? $"分布区间：{GpaAnalytics.FormatGpa(summary.ConservativeGpa)} ~ {GpaAnalytics.FormatGpa(summary.OptimisticGpa)} · 已出分 {summary.GradedItemCount} 项"
                : $"已出分 {summary.GradedItemCount} 项";
            TextRenderer.DrawText(g, rangeTxt, _fSmall, new Rectangle(hero.Left + P(14), hero.Top + P(66), hero.Width - P(28), P(18)), _t.Text, Line);

            // Scale switcher chips + Simulate toggle chip
            var c85 = new Rectangle(hero.Left + P(14), hero.Top + P(88), P(76), P(22));
            var c90 = new Rectangle(c85.Right + P(6), hero.Top + P(88), P(76), P(22));
            var cSim = new Rectangle(c90.Right + P(6), hero.Top + P(88), P(96), P(22));
            DrawChip(g, c85, "85 分起 A", summary.ScaleCode == GpaAnalytics.ScaleHkbu85, () => { var s = _host.Settings; s.GpaScale = GpaAnalytics.ScaleHkbu85; _host.SaveSettings(s, false); });
            DrawChip(g, c90, "90 分起 A", summary.ScaleCode == GpaAnalytics.ScaleHkbu90, () => { var s = _host.Settings; s.GpaScale = GpaAnalytics.ScaleHkbu90; _host.SaveSettings(s, false); });
            DrawChip(g, cSim, _simulateOn ? $"模拟 {_simulatedScore}%" : "期末模拟", _simulateOn, () => { _simulateOn = !_simulateOn; Invalidate(); });
            y = hero.Bottom + P(10);

            if (_simulateOn)
            {
                var simCard = new Rectangle(P(10), y, ClientSize.Width - P(20), P(36));
                DrawCard(g, simCard, _t.Card, _t.Line, P(10));
                TextRenderer.DrawText(g, $"假设剩余未出分项平均拿 {_simulatedScore}%", _fSmall, new Rectangle(simCard.Left + P(10), simCard.Top, simCard.Width - P(96), simCard.Height), _t.Primary, Line);
                var bMinus = new Rectangle(simCard.Right - P(78), simCard.Top + P(6), P(32), P(24));
                var bPlus = new Rectangle(simCard.Right - P(40), simCard.Top + P(6), P(32), P(24));
                DrawChip(g, bMinus, "-5", false, () => { _simulatedScore = Math.Max(50, _simulatedScore - 5); Invalidate(); });
                DrawChip(g, bPlus, "+5", false, () => { _simulatedScore = Math.Min(100, _simulatedScore + 5); Invalidate(); });
                y = simCard.Bottom + P(8);
            }

            // 2. Grade trend line chart card
            var chartCard = new Rectangle(P(10), y, ClientSize.Width - P(20), P(138));
            DrawCard(g, chartCard, _t.Card, _t.Line, P(14));
            TextRenderer.DrawText(g, "成绩走势折线", _fName, new Rectangle(chartCard.Left + P(12), chartCard.Top + P(8), chartCard.Width - P(24), P(20)), _t.Text, Line);
            if (summary.Trend.Count == 0)
                TextRenderer.DrawText(g, "Moodle 成绩册里还没有已出分项目", _fMeta, new Rectangle(chartCard.Left + P(12), chartCard.Top + P(58), chartCard.Width - P(24), P(24)), _t.Muted, TextFormatFlags.HorizontalCenter | TextFormatFlags.NoPrefix);
            else
                GradeChartPainter.PaintGradeTrend(g, new Rectangle(chartCard.Left + P(4), chartCard.Top + P(28), chartCard.Width - P(8), chartCard.Height - P(34)), summary.Trend, summary.AThreshold, _t, _fSmall);
            y = chartCard.Bottom + P(10);

            // 3. Course weight breakdown cards
            var official = _host.Current.Snapshot?.CourseOfficialGrades ?? new Dictionary<string, string>();
            foreach (var c in summary.Courses)
            {
                official.TryGetValue(c.Course, out var og);
                var rowCount = c.Impacts.Count;
                var extraOg = string.IsNullOrEmpty(og) ? 0 : P(16);
                var extraNeed = c.NeededForAPercent.HasValue ? P(18) : 0;
                var h = P(56) + extraOg + extraNeed + rowCount * P(22) + P(10);
                var card = new Rectangle(P(10), y, ClientSize.Width - P(20), h);
                DrawCard(g, card, _t.Card, _t.Line, P(14));

                var cy = card.Top + P(10);
                TextRenderer.DrawText(g, c.Course, _fName, new Rectangle(card.Left + P(12), cy, card.Width - P(110), P(20)), _t.Text, Line);
                var gPill = new Rectangle(card.Right - P(96), cy, P(84), P(20));
                DrawCard(g, gPill, c.Letter.StartsWith("A") ? _t.GreenSoft : _t.PrimarySoft, Color.Empty, P(10));
                TextRenderer.DrawText(g, $"{c.Letter} · {GpaAnalytics.FormatGpa(c.Gpa)}", _fSmall, gPill, c.Letter.StartsWith("A") ? _t.Green : _t.Primary, TextFormatFlags.HorizontalCenter | TextFormatFlags.VerticalCenter | TextFormatFlags.NoPrefix);
                cy += P(20);

                if (!string.IsNullOrEmpty(og))
                {
                    TextRenderer.DrawText(g, $"官方总评: {og}", _fSmall, new Rectangle(card.Left + P(12), cy, card.Width - P(24), P(16)), _t.Primary, Line);
                    cy += P(16);
                }

                TextRenderer.DrawText(g, $"已到手 {c.EarnedPoints:0.0} 分 · 已丢 {c.LostPoints:0.0} 分 · 未评 {(int)Math.Round(c.RemainingWeightPercent)}%",
                    _fSmall, new Rectangle(card.Left + P(12), cy, card.Width - P(24), P(16)), _t.Muted, Line);
                cy += P(18);

                // 3-segment stacked weight bar
                var bar = new Rectangle(card.Left + P(12), cy, card.Width - P(24), P(7));
                using (var remB = new SolidBrush(_t.Line)) g.FillRectangle(remB, bar);
                var eW = (int)(bar.Width * Math.Min(1.0, c.EarnedPoints / 100.0));
                var lW = (int)(bar.Width * Math.Min(1.0 - c.EarnedPoints / 100.0, c.LostPoints / 100.0));
                if (eW > 0) using (var eb = new SolidBrush(_t.Green)) g.FillRectangle(eb, bar.Left, bar.Top, eW, bar.Height);
                if (lW > 0) using (var lb = new SolidBrush(_t.Red)) g.FillRectangle(lb, bar.Left + eW, bar.Top, lW, bar.Height);
                cy += P(12);

                if (c.NeededForAPercent.HasValue)
                {
                    var n = (int)Math.Round(c.NeededForAPercent.Value);
                    var nTxt = n <= 0 ? $"已提前锁定 A (≥{(int)summary.AThreshold}分)" : n > 100 ? $"剩余项拿满也难到 {(int)summary.AThreshold} 分" : $"拿 A ({(int)summary.AThreshold}分) 剩余均分需 ≥ {n}%";
                    TextRenderer.DrawText(g, nTxt, _fSmall, new Rectangle(card.Left + P(12), cy, card.Width - P(24), P(16)), n > 100 ? _t.Red : _t.Primary, Line);
                    cy += P(18);
                }

                foreach (var imp in c.Impacts)
                {
                    var rRect = new Rectangle(card.Left + P(12), cy, card.Width - P(24), P(20));
                    _gradeHits.Add(new KeyValuePair<Rectangle, GradeRecord>(new Rectangle(rRect.X, rRect.Y + _scroll, rRect.Width, rRect.Height), imp.Record));
                    var tag = imp.DeltaFromCourseAvg >= 2.0 ? "↑提分 " : imp.DeltaFromCourseAvg <= -2.0 ? "↓丢分 " : "";
                    var rightTxt = imp.Percent.HasValue ? $"{tag}{(int)Math.Round(imp.Percent.Value)}% · {(int)Math.Round(imp.WeightPercent)}%" : $"{(int)Math.Round(imp.WeightPercent)}% · 未出分";
                    var rw = TextRenderer.MeasureText(g, rightTxt, _fSmall).Width + P(6);
                    TextRenderer.DrawText(g, imp.Record.Title, _fSmall, new Rectangle(rRect.Left, rRect.Top, Math.Max(40, rRect.Width - rw), rRect.Height), _t.Muted, Line);
                    TextRenderer.DrawText(g, rightTxt, _fSmall, new Rectangle(rRect.Right - rw, rRect.Top, rw, rRect.Height),
                        imp.DeltaFromCourseAvg >= 2.0 ? _t.Green : imp.DeltaFromCourseAvg <= -2.0 ? _t.Red : _t.Text, Line | TextFormatFlags.Right);
                    cy += P(22);
                }
                y = card.Bottom + P(10);
            }

            // 4. 14-day deadline workload line chart
            var load = GpaAnalytics.DeadlineLoadSeries(items, now, 14);
            var wCard = new Rectangle(P(10), y, ClientSize.Width - P(20), P(116));
            DrawCard(g, wCard, _t.Card, _t.Line, P(14));
            var peak = load.OrderByDescending(p => p.Count).FirstOrDefault();
            var wSub = peak != null && peak.Count > 0 ? $"未来 14 天截止负荷 · 高峰 {peak.DateLabel} ({peak.Count}项)" : "未来 14 天截止负荷";
            TextRenderer.DrawText(g, wSub, _fName, new Rectangle(wCard.Left + P(12), wCard.Top + P(8), wCard.Width - P(24), P(20)), _t.Text, Line);
            GradeChartPainter.PaintWorkload(g, new Rectangle(wCard.Left + P(6), wCard.Top + P(28), wCard.Width - P(12), wCard.Height - P(34)), load, _t, _fSmall);
            return wCard.Bottom + P(10);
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

        private void DrawChip(Graphics g, Rectangle r, string text, bool selected, Action onClick)
        {
            _actionHits.Add(new KeyValuePair<Rectangle, Action>(new Rectangle(r.X, r.Y + _scroll, r.Width, r.Height), onClick));
            DrawCard(g, r, selected ? _t.Primary : _t.Card, selected ? Color.Empty : _t.Line, P(11));
            TextRenderer.DrawText(g, text, _fSmall, r, selected ? Color.White : _t.Text, TextFormatFlags.HorizontalCenter | TextFormatFlags.VerticalCenter | TextFormatFlags.NoPrefix);
        }

        private int PaintEmpty(Graphics g, int y)
        {
            TextRenderer.DrawText(g, Tx.NothingDue, Font, new Rectangle(0, y + P(40), ClientSize.Width, P(24)), _t.Muted, TextFormatFlags.HorizontalCenter | TextFormatFlags.NoPrefix);
            return y + P(80);
        }

        private int PaintRow(Graphics g, Item item, long now, int x, int y, int w)
        {
            var h = P(48);
            var rect = new Rectangle(x, y, w, h);
            var index = _rows.Count;
            _rows.Add(new KeyValuePair<Rectangle, Item>(new Rectangle(x, y + _scroll, w, h), item));
            if (index == _hover)
                using (var b = new SolidBrush(_t.Hover)) g.FillRectangle(b, rect);

            var pending = Present.IsPending(item);
            var cx = x + P(14); var cy = y + h / 2; var r = P(7.5f);
            g.SmoothingMode = SmoothingMode.AntiAlias;
            var dot = new Rectangle(cx - r, cy - r, r * 2, r * 2);
            if (!pending)
            {
                using (var b = new SolidBrush(_t.Green)) g.FillEllipse(b, dot);
                TextRenderer.DrawText(g, "✓", _fMeta, dot, Color.White, TextFormatFlags.HorizontalCenter | TextFormatFlags.VerticalCenter | TextFormatFlags.NoPadding);
            }
            else
            {
                var color = item.Status == "unknown" ? _t.Done : item.Kind == "exam" ? _t.Purple : _t.Primary;
                using (var pen = new Pen(color, Math.Max(1.5f, 1.5f * _s))) g.DrawEllipse(pen, dot);
                if (item.Status == "unknown") TextRenderer.DrawText(g, "?", _fMeta, dot, _t.Done, TextFormatFlags.HorizontalCenter | TextFormatFlags.VerticalCenter | TextFormatFlags.NoPadding);
            }
            g.SmoothingMode = SmoothingMode.None;

            var level = Present.Urgency(item, now);
            var timeText = item.DueAt.HasValue ? Present.FormatRemaining(item.DueAt.Value, now, Tx) : Tx.NoDueDate;
            var timeFont = level == "done" ? _fMeta : _fTime;
            var timeColor = level == "red" ? _t.Red : level == "amber" ? _t.Amber : level == "done" ? _t.Done : _t.Primary;
            var timeWidth = TextRenderer.MeasureText(g, timeText, timeFont, Size.Empty, TextFormatFlags.NoPadding).Width;
            var timeRect = new Rectangle(x + w - timeWidth - P(8), y, timeWidth + P(2), h);
            TextRenderer.DrawText(g, timeText, timeFont, timeRect, timeColor, Line | TextFormatFlags.Right | TextFormatFlags.NoPadding);
            if (level == "red" && item.DueAt > now)
            {
                var barW = Math.Max(timeWidth, P(48));
                var bar = new Rectangle(x + w - barW - P(8), y + h / 2 + P(12), barW, Math.Max(2, P(3)));
                using (var soft = new SolidBrush(_t.RedSoft)) g.FillRectangle(soft, bar);
                var fill = Math.Max(0, Math.Min(1, 1 - (item.DueAt.Value - now) / (double)RedFull));
                using (var red = new SolidBrush(_t.Red)) g.FillRectangle(red, bar.Left, bar.Top, (int)(bar.Width * fill), bar.Height);
            }

            var textLeft = x + P(30);
            var textWidth = Math.Max(0, timeRect.Left - textLeft - P(8));
            TextRenderer.DrawText(g, item.Title, pending ? _fName : Font, new Rectangle(textLeft, y + P(6), textWidth, P(20)), pending ? _t.Text : _t.Done, Line);
            var status = item.Status == "submitted" ? Tx.Submitted : item.Status == "unknown" ? Tx.StatusUnknown : null;
            var weightStr = item.WeightPercent.HasValue ? $"{(int)Math.Round(item.WeightPercent.Value)}%" : null;
            var meta = string.Join(" · ", new[] { item.Course, Tx.Kind(item.Kind), weightStr, status }.Where(s => !string.IsNullOrEmpty(s)));
            TextRenderer.DrawText(g, meta, _fMeta, new Rectangle(textLeft, y + P(25), textWidth, P(17)), _t.Muted, Line);
            return y + h;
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

        private static Bitmap TrayBitmap()
        {
            var bmp = new Bitmap(32, 32);
            using (var g = Graphics.FromImage(bmp))
            using (var path = Rounded(new Rectangle(2, 2, 27, 27), 6))
            using (var blue = new SolidBrush(Color.FromArgb(0x1A, 0x73, 0xE8)))
            using (var white = new Pen(Color.White, 3f))
            {
                g.SmoothingMode = SmoothingMode.AntiAlias;
                g.FillPath(blue, path);
                g.DrawLine(white, 9, 12, 23, 12);
                g.DrawLine(white, 9, 19, 19, 19);
            }
            return bmp;
        }

        // ---------- input ----------

        private static string EffectivePinMode(Settings st) =>
            string.IsNullOrEmpty(st.PinMode) ? (st.AlwaysOnTop ? "topmost" : "desktop") : st.PinMode;

        private void ApplyPinMode()
        {
            var st = _host.Settings;
            var mode = EffectivePinMode(st);
            TopMost = mode == "topmost";
            _pinItem.Checked = mode == "topmost";
            _desktopPinItem.Checked = mode == "desktop";
            _lockPosItem.Checked = st.LockPosition;
            if (mode == "desktop" && IsHandleCreated)
                NativeMethods.SendToDesktopBottom(Handle);
            Invalidate();
        }

        private void SetPinMode(string mode)
        {
            var st = _host.Settings;
            st.PinMode = mode;
            st.AlwaysOnTop = mode == "topmost";
            _host.SaveSettings(st, false);
            ApplyPinMode();
        }

        private void ToggleLockPosition()
        {
            var st = _host.Settings;
            st.LockPosition = !st.LockPosition;
            _host.SaveSettings(st, false);
            ApplyPinMode();
        }

        private void SnapToCorner(string corner)
        {
            var area = Screen.PrimaryScreen.WorkingArea;
            var margin = P(16);
            Location = corner == "top-right"
                ? new Point(area.Right - Width - margin, area.Top + margin)
                : new Point(area.Right - Width - margin, area.Bottom - Height - margin);
            var st = _host.Settings;
            st.X = Left; st.Y = Top; st.Width = Width; st.Height = Height;
            _host.SaveSettings(st, false);
            if (EffectivePinMode(st) == "desktop") NativeMethods.SendToDesktopBottom(Handle);
        }

        private void OpenDashboard(string tab)
        {
            if (_dashboard == null || _dashboard.IsDisposed)
            {
                _dashboard = new DashboardForm(_host, tab, SnapToCorner, ToggleVisible, ApplyPinMode);
                _dashboard.FormClosed += (o, e) => { _dashboard = null; NativeMethods.TrimMemory(); };
                _dashboard.Show();
            }
            else
            {
                _dashboard.SwitchTab(tab);
                if (_dashboard.WindowState == FormWindowState.Minimized) _dashboard.WindowState = FormWindowState.Normal;
            }
            // Briefly pulse TopMost so Windows reliably brings the dashboard in front of existing windows on launch.
            _dashboard.TopMost = true;
            _dashboard.Activate();
            _dashboard.TopMost = false;
        }

        private void ToggleVisible()
        {
            if (Visible) { Hide(); NativeMethods.TrimMemory(); }
            else
            {
                Show();
                if (EffectivePinMode(_host.Settings) == "desktop") NativeMethods.SendToDesktopBottom(Handle);
                else Activate();
            }
        }

        protected override void OnMouseDown(MouseEventArgs e)
        {
            base.OnMouseDown(e);
            if (_host.Settings.LockPosition) return;
            var inHeader = e.Y < HeaderHeight;
            if (e.Button == MouseButtons.Left && inHeader && !_titleRect.Contains(e.Location) && !_icons.Any(r => r.Contains(e.Location)))
            {
                NativeMethods.ReleaseCapture();
                NativeMethods.SendMessage(Handle, NativeMethods.WM_NCLBUTTONDOWN, (IntPtr)NativeMethods.HTCAPTION, IntPtr.Zero);
            }
        }

        protected override async void OnMouseClick(MouseEventArgs e)
        {
            base.OnMouseClick(e);
            if (e.Button != MouseButtons.Left) return;

            // Bottom NavigationBar tabs
            foreach (var tab in _tabHits)
            {
                if (tab.Key.Contains(e.Location))
                {
                    _view = tab.Value;
                    _scroll = 0;
                    UpdateSettingsText();
                    UpdateFilesText();
                    LayoutPanels();
                    Invalidate();
                    return;
                }
            }

            if (_icons[0].Contains(e.Location)) { OpenDashboard(_view == "courses" ? "tasks" : _view); return; }
            if (_icons[1].Contains(e.Location)) { await _host.Refresh(); return; }
            if (_icons[2].Contains(e.Location)) { ToggleLockPosition(); return; }
            if (_icons[3].Contains(e.Location))
            {
                var cur = EffectivePinMode(_host.Settings);
                SetPinMode(cur == "desktop" ? "topmost" : "desktop");
                return;
            }
            if (_icons[4].Contains(e.Location)) { Hide(); NativeMethods.TrimMemory(); return; }
            if (_titleRect.Contains(e.Location) && (_view == "tasks" || _view == "courses")) { _view = _view == "tasks" ? "courses" : "tasks"; _scroll = 0; Invalidate(); return; }
            if (_bannerRect.Contains(e.Location) && _host.Current.State == "token_invalid") { _view = "settings"; LayoutPanels(); Invalidate(); return; }

            if (!_contentRect.Contains(e.Location)) return;
            var pt = new Point(e.X, e.Y + _scroll);

            foreach (var act in _actionHits)
            {
                if (act.Key.Contains(pt)) { act.Value(); return; }
            }
            foreach (var ann in _annHits)
            {
                if (ann.Key.Contains(pt))
                {
                    var a = ann.Value;
                    var dt = DateTimeOffset.FromUnixTimeSeconds(a.PostedAt).ToLocalTime().ToString("yyyy-MM-dd HH:mm", CultureInfo.InvariantCulture);
                    var r = MessageBox.Show($"{a.Course} · {a.Author} · {dt}\n\n{a.Message}\n\n点击「是」在浏览器查看原帖。", a.Title, MessageBoxButtons.YesNo, MessageBoxIcon.Information);
                    if (r == DialogResult.Yes) AppHost.OpenUrl(a.Url);
                    return;
                }
            }
            foreach (var gr in _gradeHits)
            {
                if (gr.Key.Contains(pt))
                {
                    var rec = gr.Value;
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
                    return;
                }
            }

            var hit = HitRow(e.Location);
            if (hit >= 0) AppHost.OpenUrl(_rows[hit].Value.Url);
        }

        private int HitRow(Point p)
        {
            if (!_contentRect.Contains(p)) return -1;
            var content = new Point(p.X, p.Y + _scroll);
            return _rows.FindIndex(r => r.Key.Contains(content));
        }

        protected override void OnMouseMove(MouseEventArgs e)
        {
            base.OnMouseMove(e);
            var hit = (_view == "settings" || _view == "files") ? -1 : HitRow(e.Location);
            var overNav = _navRect.Contains(e.Location);
            Cursor = hit >= 0 || overNav || _icons.Any(r => r.Contains(e.Location)) || _titleRect.Contains(e.Location) ? Cursors.Hand : Cursors.Default;
            if (hit != _hover) { _hover = hit; Invalidate(_contentRect); }
        }

        protected override void OnMouseLeave(EventArgs e)
        {
            base.OnMouseLeave(e);
            if (_hover != -1) { _hover = -1; Invalidate(_contentRect); }
        }

        protected override void OnMouseWheel(MouseEventArgs e)
        {
            base.OnMouseWheel(e);
            if (_view == "settings" || _view == "files") return;
            var max = Math.Max(0, _contentHeight - _contentRect.Height);
            _scroll = Math.Max(0, Math.Min(max, _scroll - e.Delta / 2));
            Invalidate();
        }

        protected override void WndProc(ref Message m)
        {
            if (m.Msg == NativeMethods.WM_WINDOWPOSCHANGING && EffectivePinMode(_host.Settings) == "desktop")
            {
                var wp = (NativeMethods.WINDOWPOS)System.Runtime.InteropServices.Marshal.PtrToStructure(m.LParam, typeof(NativeMethods.WINDOWPOS));
                wp.hwndInsertAfter = NativeMethods.HWND_BOTTOM;
                wp.flags &= ~NativeMethods.SWP_NOZORDER;
                System.Runtime.InteropServices.Marshal.StructureToPtr(wp, m.LParam, true);
            }
            base.WndProc(ref m);
            if (m.Msg != NativeMethods.WM_NCHITTEST || (int)m.Result != NativeMethods.HTCLIENT) return;
            if (_host.Settings.LockPosition) return;
            var p = PointToClient(new Point(unchecked((short)(long)m.LParam), unchecked((short)((long)m.LParam >> 16))));
            var edge = P(6);
            bool l = p.X < edge, r = p.X >= ClientSize.Width - edge, t = p.Y < edge, b = p.Y >= ClientSize.Height - edge;
            var code = t && l ? NativeMethods.HTTOPLEFT : t && r ? NativeMethods.HTTOPRIGHT : b && l ? NativeMethods.HTBOTTOMLEFT : b && r ? NativeMethods.HTBOTTOMRIGHT
                : l ? NativeMethods.HTLEFT : r ? NativeMethods.HTRIGHT : t ? NativeMethods.HTTOP : b ? NativeMethods.HTBOTTOM : 0;
            if (code != 0) m.Result = (IntPtr)code;
        }

        protected override void OnFormClosing(FormClosingEventArgs e)
        {
            if (!_exiting && e.CloseReason == CloseReason.UserClosing) { e.Cancel = true; Hide(); return; }
            base.OnFormClosing(e);
        }

        protected override void Dispose(bool disposing)
        {
            if (disposing)
            {
                SystemEvents.UserPreferenceChanged -= OnUserPreferenceChanged;
                SystemEvents.PowerModeChanged -= OnPowerModeChanged;
                _showWait?.Unregister(null);
                _showEvent.Dispose();
                _tray.Visible = false;
                var trayIcon = _tray.Icon;
                _tray.Icon = null;
                trayIcon?.Dispose();
                _tray.Dispose();
                NativeMethods.DestroyIcon(_iconHandle);
                _fTitle.Dispose();
                _fHero.Dispose();
                _fName.Dispose();
                _fMeta.Dispose();
                _fTime.Dispose();
                _fSmall.Dispose();
                _fIcon.Dispose();
                _refreshTimer.Dispose();
                _tickTimer.Dispose();
            }
            base.Dispose(disposing);
        }
    }
}
