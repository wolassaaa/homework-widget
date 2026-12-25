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
        private static readonly Stopwatch Clock = Stopwatch.StartNew();

        private readonly Store _store;
        private readonly Refresher _refresher;
        private readonly FileSyncService _fileSync;
        private readonly string _fixturePath;
        private int _refreshingCount;

        public AppHost(string dataDir, IProtector protector, string fixturePath = null)
        {
            _store = new Store(dataDir, protector);
            _fixturePath = fixturePath;
            _refresher = new Refresher(_store, CollectWithToken, NowSeconds);
            _fileSync = new FileSyncService(dataDir);
            var snapshot = _store.LoadSnapshot();
            Current = new RefreshResult
            {
                State = string.IsNullOrEmpty(_store.GetToken()) ? "no_token" : "loading", // until the first refresh says otherwise
                Snapshot = snapshot, StaleSince = snapshot?.FetchedAt,
            };
        }

        public bool DemoMode => _fixturePath != null;
        public bool IsRefreshing { get; private set; }
        public RefreshResult Current { get; private set; }
        public FileSyncStatus FileSync => _fileSync.Status;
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
                : new MoodleClient(Site, token, Post, ms => Task.Delay(ms), () => Clock.ElapsedMilliseconds);
            return Collector.Collect(caller, Site, NowSeconds(), keywords);
        }

        public async Task Refresh()
        {
            System.Threading.Interlocked.Increment(ref _refreshingCount);
            IsRefreshing = true;
            StateChanged?.Invoke();
            try
            {
                Current = await _refresher.Refresh();
                var st = _store.GetSettings();
                if (st.AutoSyncFiles && Current.Snapshot?.Files != null && Current.Snapshot.Files.Count > 0)
                {
                    _ = SyncFilesNow();
                }
            }
            finally
            {
                var remaining = System.Threading.Interlocked.Decrement(ref _refreshingCount);
                IsRefreshing = remaining > 0;
                StateChanged?.Invoke();
            }
        }

        public Task<FileSyncStatus> SyncFilesNow()
        {
            var st = _store.GetSettings();
            var token = _store.GetToken();
            var files = Current.Snapshot?.Files;
            var folder = string.IsNullOrWhiteSpace(st.SyncFolder) ? FileSyncService.DefaultSyncFolder() : st.SyncFolder;
            return _fileSync.Sync(files, token, folder, st.MaxFileSizeMb, DemoMode, () => StateChanged?.Invoke());
        }

        public async Task<PermissionReport> InspectPermissions()
        {
            var token = _store.GetToken();
            if (string.IsNullOrEmpty(token)) throw new InvalidOperationException("No token");
            IMoodleCaller caller = DemoMode
                ? (IMoodleCaller)new FixtureCaller(_fixturePath, NowSeconds())
                : new MoodleClient(Site, token, Post, ms => Task.Delay(ms), () => Clock.ElapsedMilliseconds);
            var info = await caller.Call("core_webservice_get_site_info").ConfigureAwait(false);
            return MoodlePermissions.Parse(info);
        }

        public void OpenSyncFolder()
        {
            var st = _store.GetSettings();
            var folder = string.IsNullOrWhiteSpace(st.SyncFolder) ? FileSyncService.DefaultSyncFolder() : st.SyncFolder;
            Directory.CreateDirectory(folder);
            Process.Start(new ProcessStartInfo(folder) { UseShellExecute = true });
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
        public bool LoginConnected { get; private set; }
        private static readonly Strings Tx = Strings.Current;

        /// <summary>School login through Moodle's mobile launch page; the person signs in themselves in the browser window.</summary>
        public async Task BeginSchoolLogin()
        {
            if (_loginFlow != null) { if (!DemoMode) SchoolLoginHost.OpenBrowser(_loginFlow.LaunchUrl); return; }
            var flow = _loginFlow = new SchoolLoginFlow(Site, DemoMode ? "demo-passport" : SchoolLoginFlow.NewPassport(), NowSeconds());
            LoginConnected = false;
            LoginStatus = Tx.LoginOpened;
            StateChanged?.Invoke();
            try
            {
                if (!DemoMode) SchoolLoginHost.RegisterScheme(System.Windows.Forms.Application.ExecutablePath);
                var receiving = SchoolLoginHost.Receive(TimeSpan.FromSeconds(SchoolLoginFlow.LifetimeSeconds));
                if (!DemoMode) SchoolLoginHost.OpenBrowser(flow.LaunchUrl);
                var uri = await receiving;
                if (uri == null)
                {
                    LoginStatus = Tx.LoginTimeout;
                    return;
                }
                var token = flow.Complete(uri, NowSeconds());
                _loginFlow = null;
                LoginStatus = Tx.LoginReading;
                StateChanged?.Invoke();
                await SetToken(token);
                LoginConnected = Current.State == "ok";
                LoginStatus = Current.State == "ok" ? Tx.LoginConnected
                    : Current.State == "token_invalid" ? Tx.LoginRejected
                    : Tx.LoginOffline;
            }
            catch (SchoolLoginException e)
            {
                LoginStatus = e.Code == "invalid_callback" ? Tx.LoginUnreadable : Tx.LoginExpired;
            }
            catch (Exception)
            {
                LoginStatus = Tx.LoginFailed;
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
            try
            {
                using (var key = Registry.CurrentUser.OpenSubKey(RunKey, writable: true) ?? Registry.CurrentUser.CreateSubKey(RunKey))
                {
                    if (key == null) return;
                    if (enabled) key.SetValue("HomeworkWidget", "\"" + System.Windows.Forms.Application.ExecutablePath + "\" --silent");
                    else if (key.GetValue("HomeworkWidget") != null) key.DeleteValue("HomeworkWidget");
                }
            }
            catch (Exception)
            {
                // Security software or restricted profiles may block HKCU\...\Run writes; never crash on startup.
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
