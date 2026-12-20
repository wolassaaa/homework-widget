using System;
using System.Collections.Generic;
using System.Drawing;
using System.Drawing.Drawing2D;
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
        private string _view = "widget";
        private bool _exiting;
        private int _scroll, _contentHeight, _hover = -1;
        private readonly List<KeyValuePair<Rectangle, Item>> _rows = new List<KeyValuePair<Rectangle, Item>>();
        private Rectangle _titleRect, _bannerRect, _contentRect;
        private readonly Rectangle[] _icons = new Rectangle[4];

        private const string UiFont = "Microsoft YaHei UI";
        private readonly Font _fTitle, _fName, _fMeta, _fTime, _fSmall, _fIcon;
        private readonly NotifyIcon _tray;
        private readonly ToolStripMenuItem _pinItem;
        private readonly Timer _refreshTimer = new Timer { Interval = 15 * 60 * 1000 };
        private readonly Timer _tickTimer = new Timer { Interval = 60 * 1000 };
        private readonly IntPtr _iconHandle;
        private readonly System.Threading.EventWaitHandle _showEvent = new System.Threading.EventWaitHandle(false, System.Threading.EventResetMode.AutoReset, Program.ShowWindowEventName);
        private readonly System.Threading.RegisteredWaitHandle _showWait;

        private readonly FlowLayoutPanel _settings = new FlowLayoutPanel { FlowDirection = FlowDirection.TopDown, WrapContents = false, AutoScroll = true, Visible = false };
        private readonly TextBox _token = new TextBox { UseSystemPasswordChar = true, BorderStyle = BorderStyle.FixedSingle };
        private readonly TextBox _keywords = new TextBox { BorderStyle = BorderStyle.FixedSingle };
        private readonly CheckBox _boot = new CheckBox { Text = Tx.OpenAtLogin, AutoSize = true };
        private readonly Label _log = new Label { AutoSize = true };
        private readonly Button _schoolLogin = new Button { Text = Tx.SchoolLogin, AutoSize = true, FlatStyle = FlatStyle.Flat };
        private readonly Label _loginStatus = new Label { AutoSize = true, Tag = "wrap" };
        private readonly Button _saveToken = new Button { Text = Tx.SaveAndRefresh, AutoSize = true, FlatStyle = FlatStyle.Flat };
        private readonly Button _saveOther = new Button { Text = Tx.SaveSettings, AutoSize = true, FlatStyle = FlatStyle.Flat };
        private readonly Button _back = new Button { Text = Tx.Back, AutoSize = true, FlatStyle = FlatStyle.Flat };
        private readonly List<Label> _labels = new List<Label>();

        public WidgetForm(AppHost host)
        {
            _host = host;
            using (var g = CreateGraphics()) _s = g.DpiX / 96f;
            Text = Tx.AppName;
            FormBorderStyle = FormBorderStyle.None;
            ShowInTaskbar = false;
            StartPosition = FormStartPosition.Manual;
            SetStyle(ControlStyles.OptimizedDoubleBuffer | ControlStyles.AllPaintingInWmPaint | ControlStyles.UserPaint | ControlStyles.ResizeRedraw, true);
            MinimumSize = Px(300, 320);
            Font = new Font(UiFont, 9f);
            _fTitle = new Font(UiFont, 10f, FontStyle.Bold);
            _fName = new Font(UiFont, 9.5f, FontStyle.Bold);
            _fMeta = new Font(UiFont, 8f);
            _fTime = new Font(UiFont, 10.5f, FontStyle.Bold);
            _fSmall = new Font(UiFont, 8f);
            _fIcon = new Font("Segoe MDL2 Assets", 9f);

            var st = host.Settings;
            var area = Screen.PrimaryScreen.WorkingArea;
            Size = st.Width.HasValue && st.Height.HasValue ? new Size(st.Width.Value, st.Height.Value) : Px(360, 520);
            Location = st.X.HasValue && st.Y.HasValue && SystemInformation.VirtualScreen.Contains(st.X.Value + 20, st.Y.Value + 20)
                ? new Point(st.X.Value, st.Y.Value)
                : new Point(area.Right - Width - (int)(16 * _s), area.Bottom - Height - (int)(16 * _s));
            TopMost = st.AlwaysOnTop;

            BuildSettings();
            using (var bmp = TrayBitmap()) _iconHandle = bmp.GetHicon();
            _pinItem = new ToolStripMenuItem(Tx.Pin, null, (o, e) => TogglePin()) { Checked = st.AlwaysOnTop };
            var menu = new ContextMenuStrip();
            menu.Items.Add(Tx.ShowHide, null, (o, e) => ToggleVisible());
            menu.Items.Add(_pinItem);
            menu.Items.Add(Tx.Refresh, null, async (o, e) => await _host.Refresh());
            menu.Items.Add(new ToolStripSeparator());
            menu.Items.Add(Tx.Quit, null, (o, e) => { _exiting = true; Close(); });
            _tray = new NotifyIcon { Icon = Icon.FromHandle(_iconHandle), Text = Tx.AppName, ContextMenuStrip = menu, Visible = true };
            _tray.MouseClick += (o, e) => { if (e.Button == MouseButtons.Left) ToggleVisible(); };
            _showWait = System.Threading.ThreadPool.RegisterWaitForSingleObject(_showEvent, (s, t) =>
            {
                if (IsHandleCreated && !IsDisposed)
                {
                    BeginInvoke(new Action(() =>
                    {
                        Show();
                        if (WindowState == FormWindowState.Minimized) WindowState = FormWindowState.Normal;
                        Activate();
                    }));
                }
            }, null, -1, false);

            _host.StateChanged += () => { if (IsHandleCreated) BeginInvoke(new Action(OnStateChanged)); };
            _refreshTimer.Tick += async (o, e) => await _host.Refresh();
            _tickTimer.Tick += (o, e) => { if (Visible && _view != "settings") Invalidate(); };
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
            _host.ApplyLogin(_host.Settings.OpenAtLogin);
            _refreshTimer.Start();
            _tickTimer.Start();
            await _host.Refresh();
        }

        private void OnStateChanged()
        {
            if (_view == "settings" && _host.Current.State != "no_token" && _token.Tag as string == "setup") { _view = "widget"; _scroll = 0; _token.Tag = null; }
            UpdateSettingsText();
            LayoutSettings();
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

        // ---------- settings view (real controls) ----------

        private Label AddLabel(string text, bool heading)
        {
            var label = new Label { Text = text, AutoSize = true, Font = heading ? _fName : _fMeta, Margin = new Padding(0, P(heading ? 12 : 3), 0, P(3)) };
            _labels.Add(label);
            _settings.Controls.Add(label);
            return label;
        }

        private void BuildSettings()
        {
            _settings.Padding = new Padding(P(12), P(2), P(12), P(12));
            AddLabel(Tx.ConnectHeading, true);
            AddLabel(Tx.ConnectHelp, false).Tag = "wrap";
            _schoolLogin.Margin = new Padding(0, P(6), 0, P(3));
            _settings.Controls.Add(_schoolLogin);
            _loginStatus.Margin = new Padding(0, P(3), 0, P(3));
            _labels.Add(_loginStatus);
            _settings.Controls.Add(_loginStatus);
            AddLabel(Tx.PasteHeading, true);
            _settings.Controls.Add(_token);
            AddLabel(Tx.PasteHelp, false).Tag = "wrap";
            _settings.Controls.Add(_saveToken);
            AddLabel(Tx.KeywordsHeading, true);
            _settings.Controls.Add(_keywords);
            AddLabel(Tx.KeywordsHelp, false).Tag = "wrap";
            _boot.Margin = new Padding(0, P(10), 0, P(3));
            _settings.Controls.Add(_boot);
            _settings.Controls.Add(_saveOther);
            AddLabel(Tx.TokenLogHeading, true);
            _settings.Controls.Add(_log);
            _settings.Controls.Add(_back);
            Controls.Add(_settings);

            _schoolLogin.Click += async (o, e) =>
            {
                _token.Tag = _host.Current.State == "no_token" ? "setup" : null;
                await _host.BeginSchoolLogin();
                if (_host.Current.State == "ok" && !_host.LoginPending && _host.LoginConnected) { _view = "widget"; Invalidate(); }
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
                if (_host.Current.State == "ok") { _view = "widget"; Invalidate(); }
            };
            _keywords.TextChanged += (o, e) => _saveOther.Text = Tx.SaveSettings;
            _boot.CheckedChanged += (o, e) => _saveOther.Text = Tx.SaveSettings;
            _saveOther.Click += (o, e) =>
            {
                var st = _host.Settings;
                st.Keywords = _keywords.Text.Split(',', '，').Select(k => k.Trim()).Where(k => k.Length > 0).ToList();
                st.OpenAtLogin = _boot.Checked;
                _host.SaveSettings(st, true);
                _saveOther.Text = Tx.Saved;
            };
            _back.Click += (o, e) => { _view = "widget"; Invalidate(); };
            UpdateSettingsText();
        }

        private void UpdateSettingsText()
        {
            var st = _host.Settings;
            if (!_keywords.Focused) _keywords.Text = string.Join(", ", st.Keywords);
            _boot.Checked = st.OpenAtLogin;
            var log = _host.TokenLog;
            _log.Text = Tx.TokenLog(log.SetAt, log.LastOkAt, log.InvalidAt);
            _back.Visible = _host.Current.State != "no_token";
            _loginStatus.Text = _host.LoginStatus ?? "";
            _loginStatus.Visible = !string.IsNullOrEmpty(_host.LoginStatus);
            _schoolLogin.Text = _host.LoginPending ? Tx.SchoolLoginReopen : Tx.SchoolLogin;
        }

        private void ApplyTheme()
        {
            BackColor = _t.Back;
            _settings.BackColor = _t.Back;
            foreach (Control c in _settings.Controls) { c.ForeColor = _t.Text; c.BackColor = _t.Back; }
            foreach (var l in _labels.Where(l => l.Font == _fMeta)) l.ForeColor = _t.Muted;
            _log.ForeColor = _t.Muted;
            foreach (var box in new[] { _token, _keywords }) { box.BackColor = _t.Card; box.ForeColor = _t.Text; }
            foreach (var b in new[] { _saveToken, _saveOther, _back }) { b.FlatAppearance.BorderColor = _t.Line; b.BackColor = _t.Card; }
            _schoolLogin.FlatAppearance.BorderColor = Color.FromArgb(0xA3, 0x2D, 0x2D);
            _schoolLogin.BackColor = Color.FromArgb(0xA3, 0x2D, 0x2D);
            _schoolLogin.ForeColor = Color.White;
            _loginStatus.ForeColor = _t.Text;
            Invalidate(true);
        }

        private void LayoutSettings()
        {
            var top = HeaderHeight + BannerHeight;
            _settings.Bounds = new Rectangle(0, top, ClientSize.Width, ClientSize.Height - top);
            var inner = ClientSize.Width - P(24) - SystemInformation.VerticalScrollBarWidth;
            _token.Width = _keywords.Width = inner;
            foreach (var l in _labels.Where(l => (l.Tag as string) == "wrap")) l.MaximumSize = new Size(inner, 0);
            _settings.Visible = _view == "settings";
        }

        protected override void OnResize(EventArgs e)
        {
            base.OnResize(e);
            if (_settings != null) LayoutSettings();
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

        private int HeaderHeight => P(40);
        private int BannerHeight => BannerText() == null ? 0 : P(28);

        private string BannerText()
        {
            var c = _host.Current;
            if (c.State == "stale") return Tx.Banner(c.StaleSince);
            if (c.State == "token_invalid") return Tx.TokenInvalidBanner;
            return null;
        }

        private List<Item> Items => _host.Current.Snapshot?.Items ?? new List<Item>();

        private const TextFormatFlags Line = TextFormatFlags.SingleLine | TextFormatFlags.NoPrefix | TextFormatFlags.EndEllipsis | TextFormatFlags.VerticalCenter;

        protected override void OnPaint(PaintEventArgs e)
        {
            var g = e.Graphics;
            g.Clear(_t.Back);
            var now = AppHost.NowSeconds();
            var items = Items;
            var left = items.Count(Present.IsPending);

            var hh = HeaderHeight;
            _settings.Visible = _view == "settings";
            _rows.Clear();
            if (_view == "settings") { PaintChrome(g, left); return; }

            _contentRect = new Rectangle(0, hh + BannerHeight, ClientSize.Width, ClientSize.Height - hh - BannerHeight);
            g.SetClip(_contentRect);
            var y = _contentRect.Top + P(6) - _scroll;
            if (_view == "courses") y = PaintCourses(g, items, now, y);
            else y = PaintWidget(g, items, now, y);
            _contentHeight = y + _scroll - _contentRect.Top + P(10);
            var maxScroll = Math.Max(0, _contentHeight - _contentRect.Height);
            if (_scroll > maxScroll)
            {
                _scroll = maxScroll;
                if (IsHandleCreated && !IsDisposed) BeginInvoke(new Action(Invalidate));
            }
            g.ResetClip();
            PaintChrome(g, left);
            using (var pen = new Pen(_t.Line)) g.DrawRectangle(pen, 0, 0, ClientSize.Width - 1, ClientSize.Height - 1);
        }

        /// <summary>Header and banner, painted after the list on an opaque ground so scrolled rows never show through.</summary>
        private void PaintChrome(Graphics g, int left)
        {
            var hh = HeaderHeight;
            var now = AppHost.NowSeconds();
            using (var ground = new SolidBrush(_t.Back)) g.FillRectangle(ground, 0, 0, ClientSize.Width, hh + BannerHeight);
            // header
            using (var seal = new SolidBrush(_t.Red)) g.FillRectangle(seal, P(12), hh / 2 - P(4.5f), P(9), P(9));
            var title = _view == "settings" ? Tx.Settings : _view == "courses" ? Tx.CoursesTitle(left) : Tx.LeftTitle(left);
            var titleSize = TextRenderer.MeasureText(g, title, _fTitle, Size.Empty, TextFormatFlags.SingleLine | TextFormatFlags.NoPrefix);
            _titleRect = new Rectangle(P(24), 0, titleSize.Width + P(6), hh);
            TextRenderer.DrawText(g, title, _fTitle, _titleRect, _t.Text, Line | TextFormatFlags.HorizontalCenter);
            var snap = _host.Current.Snapshot;
            var glyphs = new[] { "\uE72C", "\uE718", "\uE713", "\uE711" };
            for (var i = 0; i < 4; i++)
            {
                _icons[i] = new Rectangle(ClientSize.Width - P(8) - (4 - i) * P(28), hh / 2 - P(14), P(28), P(28));
                var on = i == 1 && TopMost;
                TextRenderer.DrawText(g, glyphs[i], _fIcon, _icons[i], on ? _t.Red : _t.Text, TextFormatFlags.HorizontalCenter | TextFormatFlags.VerticalCenter | TextFormatFlags.NoPrefix);
            }
            if (_host.IsRefreshing || snap != null)
            {
                var upd = new Rectangle(_titleRect.Right + P(2), 0, _icons[0].Left - _titleRect.Right - P(4), hh);
                if (upd.Width > P(24))
                    TextRenderer.DrawText(g, _host.IsRefreshing ? Tx.Refreshing : Tx.UpdatedAt(snap.FetchedAt), _fSmall, upd, _t.Muted, Line);
            }
            using (var pen = new Pen(_t.Line)) g.DrawLine(pen, 0, hh - 1, ClientSize.Width, hh - 1);

            // banner
            var banner = BannerText();
            _bannerRect = banner == null ? Rectangle.Empty : new Rectangle(0, hh, ClientSize.Width, BannerHeight);
            if (banner != null)
            {
                using (var b = new SolidBrush(_t.Banner)) g.FillRectangle(b, _bannerRect);
                TextRenderer.DrawText(g, banner, _fMeta, Rectangle.Inflate(_bannerRect, -P(12), 0), _t.BannerText, Line);
            }

        }

        private int PaintEmpty(Graphics g, int y)
        {
            TextRenderer.DrawText(g, Tx.NothingDue, Font, new Rectangle(0, y + P(40), ClientSize.Width, P(24)), _t.Muted, TextFormatFlags.HorizontalCenter | TextFormatFlags.NoPrefix);
            return y + P(80);
        }

        private int PaintWidget(Graphics g, List<Item> items, long now, int y)
        {
            var tz = (int)TimeZoneInfo.Local.GetUtcOffset(DateTime.UtcNow).TotalMinutes;
            var groups = Present.GroupByTime(items, now, tz);
            if (groups.Count == 0) return PaintEmpty(g, y);
            foreach (var group in groups)
            {
                TextRenderer.DrawText(g, Tx.Bucket(group.Code), _fSmall, new Rectangle(P(12), y, ClientSize.Width, P(26)), _t.Muted, Line | TextFormatFlags.Bottom);
                y += P(28);
                foreach (var item in group.Items) y = PaintRow(g, item, now, P(6), y, ClientSize.Width - P(12));
            }
            return y;
        }

        private int PaintCourses(Graphics g, List<Item> items, long now, int y)
        {
            var groups = Present.GroupByCourse(items);
            if (groups.Count == 0) return PaintEmpty(g, y);
            foreach (var group in groups)
            {
                y += P(10);
                var cardTop = y;
                var height = P(44) + group.Items.Count * P(48) + P(4);
                var card = new Rectangle(P(10), cardTop, ClientSize.Width - P(20), height);
                using (var path = Rounded(card, P(8)))
                using (var fill = new SolidBrush(_t.Card))
                using (var pen = new Pen(_t.Line))
                {
                    g.SmoothingMode = SmoothingMode.AntiAlias;
                    g.FillPath(fill, path);
                    g.DrawPath(pen, path);
                    g.SmoothingMode = SmoothingMode.None;
                }
                TextRenderer.DrawText(g, (group.Course + " " + group.CourseName).Trim(), _fName, new Rectangle(card.Left + P(10), y + P(6), card.Width - P(20), P(20)), _t.Text, Line);
                var left = group.Items.Count(Present.IsPending);
                TextRenderer.DrawText(g, left > 0 ? Tx.CourseLeft(left) : Tx.AllHandedIn, _fMeta, new Rectangle(card.Left + P(10), y + P(24), card.Width - P(20), P(16)), _t.Muted, Line);
                y += P(44);
                foreach (var item in group.Items) y = PaintRow(g, item, now, card.Left + P(4), y, card.Width - P(8));
                y = cardTop + height;
            }
            return y;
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
                var color = item.Status == "unknown" ? _t.Done : item.Kind == "exam" ? _t.Purple : _t.Red;
                using (var pen = new Pen(color, Math.Max(1.5f, 1.5f * _s))) g.DrawEllipse(pen, dot);
                if (item.Status == "unknown") TextRenderer.DrawText(g, "?", _fMeta, dot, _t.Done, TextFormatFlags.HorizontalCenter | TextFormatFlags.VerticalCenter | TextFormatFlags.NoPadding);
            }
            g.SmoothingMode = SmoothingMode.None;

            var level = Present.Urgency(item, now);
            var timeText = item.DueAt.HasValue ? Present.FormatRemaining(item.DueAt.Value, now, Tx) : Tx.NoDueDate;
            var timeFont = level == "done" ? _fMeta : _fTime;
            var timeColor = level == "red" ? _t.Red : level == "amber" ? _t.Amber : level == "done" ? _t.Done : _t.Text;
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
            var meta = string.Join(" · ", new[] { item.Course, Tx.Kind(item.Kind), status }.Where(s => !string.IsNullOrEmpty(s)));
            TextRenderer.DrawText(g, meta, _fMeta, new Rectangle(textLeft, y + P(25), textWidth, P(17)), _t.Muted, Line);
            return y + h;
        }

        private static GraphicsPath Rounded(Rectangle r, int radius)
        {
            var path = new GraphicsPath();
            var d = radius * 2;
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
            using (var red = new SolidBrush(Color.FromArgb(0xA3, 0x2D, 0x2D)))
            using (var white = new Pen(Color.White, 3f))
            {
                g.SmoothingMode = SmoothingMode.AntiAlias;
                g.FillPath(red, path);
                g.DrawLine(white, 9, 12, 23, 12);
                g.DrawLine(white, 9, 19, 19, 19);
            }
            return bmp;
        }

        // ---------- input ----------

        private void ToggleVisible()
        {
            if (Visible) Hide();
            else { Show(); Activate(); }
        }

        private void TogglePin()
        {
            var st = _host.Settings;
            st.AlwaysOnTop = !st.AlwaysOnTop;
            TopMost = st.AlwaysOnTop;
            _pinItem.Checked = st.AlwaysOnTop;
            _host.SaveSettings(st, false);
        }

        protected override void OnMouseDown(MouseEventArgs e)
        {
            base.OnMouseDown(e);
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
            if (_icons[0].Contains(e.Location)) { await _host.Refresh(); return; }
            if (_icons[1].Contains(e.Location)) { TogglePin(); Invalidate(); return; }
            if (_icons[2].Contains(e.Location)) { _view = _view == "settings" && _host.Current.State != "no_token" ? "widget" : "settings"; UpdateSettingsText(); LayoutSettings(); Invalidate(); return; }
            if (_icons[3].Contains(e.Location)) { Hide(); return; }
            if (_titleRect.Contains(e.Location) && _view != "settings") { _view = _view == "widget" ? "courses" : "widget"; _scroll = 0; Invalidate(); return; }
            if (_bannerRect.Contains(e.Location) && _host.Current.State == "token_invalid") { _view = "settings"; LayoutSettings(); Invalidate(); return; }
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
            var hit = _view == "settings" ? -1 : HitRow(e.Location);
            Cursor = hit >= 0 || _icons.Any(r => r.Contains(e.Location)) || _titleRect.Contains(e.Location) ? Cursors.Hand : Cursors.Default;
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
            if (_view == "settings") return;
            var max = Math.Max(0, _contentHeight - _contentRect.Height);
            _scroll = Math.Max(0, Math.Min(max, _scroll - e.Delta / 2));
            Invalidate();
        }

        protected override void WndProc(ref Message m)
        {
            base.WndProc(ref m);
            if (m.Msg != NativeMethods.WM_NCHITTEST || (int)m.Result != NativeMethods.HTCLIENT) return;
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
