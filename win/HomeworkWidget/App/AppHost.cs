using System;
using System.Collections.Generic;
using System.Diagnostics;
using System.IO;
using System.Net.Http;
using System.Threading.Tasks;
using HomeworkWidget.Core;
using Microsoft.Win32;

namespace HomeworkWidget.App
{
    /// <summary>Owns the store, refresher and current state; the form only renders it.</summary>
    public class AppHost
    {
        public const string Site = "https://buelearning.hkbu.edu.hk";
        private const string RunKey = @"Software\Microsoft\Windows\CurrentVersion\Run";
        private static readonly HttpClient Http = new HttpClient(new HttpClientHandler { UseProxy = false }) { Timeout = TimeSpan.FromSeconds(30) };

        private readonly Store _store;
        private readonly Refresher _refresher;
        private readonly string _fixturePath;

        public AppHost(string dataDir, IProtector protector, string fixturePath = null)
        {
            _store = new Store(dataDir, protector);
            _fixturePath = fixturePath;
            _refresher = new Refresher(_store, CollectWithToken, NowSeconds);
            var snapshot = _store.LoadSnapshot();
            Current = new RefreshResult
            {
                State = string.IsNullOrEmpty(_store.GetToken()) ? "no_token" : "stale",
                Snapshot = snapshot, StaleSince = snapshot?.FetchedAt,
            };
        }

        public bool DemoMode => _fixturePath != null;
        public RefreshResult Current { get; private set; }
        public Settings Settings => _store.GetSettings();
        public TokenLogEntry TokenLog => _store.TokenLog();
        public event Action StateChanged;

        public static long NowSeconds() => DateTimeOffset.UtcNow.ToUnixTimeSeconds();

        private static async Task<object> Post(string url, IDictionary<string, string> form)
        {
            using (var content = new FormUrlEncodedContent(form))
            using (var response = await Http.PostAsync(url, content).ConfigureAwait(false))
            {
                response.EnsureSuccessStatusCode();
                return J.Parse(await response.Content.ReadAsStringAsync().ConfigureAwait(false));
            }
        }

        private Task<Snapshot> CollectWithToken(string token)
        {
            var keywords = _store.GetSettings().Keywords;
            IMoodleCaller caller = DemoMode
                ? (IMoodleCaller)new FixtureCaller(_fixturePath, NowSeconds())
                : new MoodleClient(Site, token, Post, ms => Task.Delay(ms), () => Environment.TickCount);
            return Collector.Collect(caller, Site, NowSeconds(), keywords);
        }

        public async Task Refresh()
        {
            Current = await _refresher.Refresh();
            StateChanged?.Invoke();
        }

        public Task SetToken(string token)
        {
            var value = (token ?? "").Trim();
            if (value.Length == 0) return Task.CompletedTask;
            _store.SetToken(value);
            _store.LogToken("set", NowSeconds());
            return Refresh();
        }

        private SchoolLoginFlow _loginFlow;
        public bool LoginPending => _loginFlow != null;
        public string LoginStatus { get; private set; }

        /// <summary>School login through Moodle's mobile launch page; the person signs in themselves in the browser window.</summary>
        public async Task BeginSchoolLogin()
        {
            if (_loginFlow != null) { if (!DemoMode) SchoolLoginHost.OpenBrowser(_loginFlow.LaunchUrl); return; }
            var flow = _loginFlow = new SchoolLoginFlow(Site, DemoMode ? "demo-passport" : SchoolLoginFlow.NewPassport(), NowSeconds());
            LoginStatus = "已打开学校登录窗口。登录完成后浏览器会问要不要打开作业小组件，选“打开”。10 分钟内有效。";
            StateChanged?.Invoke();
            try
            {
                if (!DemoMode) SchoolLoginHost.RegisterScheme(System.Windows.Forms.Application.ExecutablePath);
                var receiving = SchoolLoginHost.Receive(TimeSpan.FromSeconds(SchoolLoginFlow.LifetimeSeconds));
                if (!DemoMode) SchoolLoginHost.OpenBrowser(flow.LaunchUrl);
                var uri = await receiving;
                if (uri == null)
                {
                    LoginStatus = "10 分钟内没有收到学校的回传，请重新点“用学校账号登录”。";
                    return;
                }
                var token = flow.Complete(uri, NowSeconds());
                _loginFlow = null;
                await SetToken(token);
                LoginStatus = Current.State == "ok" ? "学校账号已连接。"
                    : Current.State == "token_invalid" ? "学校登录完成，但 Moodle 不接受这个令牌。请再试一次，或改用下面的手动粘贴。"
                    : "已拿到令牌，但暂时连不上 Moodle，稍后会自动重试。";
            }
            catch (SchoolLoginException e)
            {
                LoginStatus = e.Code == "invalid_callback" ? "学校回传的内容无法识别，请重试。" : "这次登录已过期，或不是从这里发起的，请重新点“用学校账号登录”。";
            }
            catch (Exception)
            {
                LoginStatus = "学校登录没有完成，请重试。";
            }
            finally
            {
                _loginFlow = null;
                StateChanged?.Invoke();
            }
        }

        public void SaveSettings(Settings settings, bool refresh)
        {
            _store.SaveSettings(settings);
            ApplyLogin(settings.OpenAtLogin);
            if (refresh) _ = Refresh();
            else StateChanged?.Invoke();
        }

        public void ApplyLogin(bool enabled)
        {
            if (DemoMode) return;
            using (var key = Registry.CurrentUser.CreateSubKey(RunKey))
            {
                if (enabled) key.SetValue("HomeworkWidget", "\"" + System.Windows.Forms.Application.ExecutablePath + "\"");
                else if (key.GetValue("HomeworkWidget") != null) key.DeleteValue("HomeworkWidget");
            }
        }

        public static void OpenUrl(string url)
        {
            if (url != null && url.StartsWith(Site + "/", StringComparison.Ordinal))
                Process.Start(new ProcessStartInfo(url) { UseShellExecute = true });
        }

        public static string DefaultDataDir() =>
            Environment.GetEnvironmentVariable("HW_DATA_DIR")
            ?? Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.ApplicationData), "HomeworkWidget");
    }
}
