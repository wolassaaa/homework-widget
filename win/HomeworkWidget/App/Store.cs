using System;
using System.Collections.Generic;
using System.IO;
using System.Linq;
using System.Security.Cryptography;
using System.Text;
using System.Web.Script.Serialization;
using HomeworkWidget.Core;

namespace HomeworkWidget.App
{
    public interface IProtector
    {
        byte[] Protect(byte[] data);
        byte[] Unprotect(byte[] data);
    }

    /// <summary>Windows DPAPI, bound to the current user.</summary>
    public class DpapiProtector : IProtector
    {
        private static readonly byte[] Entropy = Encoding.UTF8.GetBytes("HomeworkWidget.token.v1");
        public byte[] Protect(byte[] data) => ProtectedData.Protect(data, Entropy, DataProtectionScope.CurrentUser);
        public byte[] Unprotect(byte[] data) => ProtectedData.Unprotect(data, Entropy, DataProtectionScope.CurrentUser);
    }

    public class TokenLogEntry
    {
        public long? SetAt { get; set; }
        public long? LastOkAt { get; set; }
        public long? InvalidAt { get; set; }
    }

    public class Settings
    {
        public List<string> Keywords { get; set; } = Classify.DefaultExamKeywords.ToList();
        public bool OpenAtLogin { get; set; } = false;
        public bool AlwaysOnTop { get; set; }
        /** Widget z-order mode: "desktop" (pinned to desktop bottom like GamePP) | "normal" | "topmost". */
        public string PinMode { get; set; } = "desktop";
        /** Lock widget position & size on desktop to prevent accidental drag/resize. */
        public bool LockPosition { get; set; } = false;
        public int? X { get; set; }
        public int? Y { get; set; }
        public int? Width { get; set; }
        public int? Height { get; set; }
        public string Language { get; set; } = "system";
        public string GpaScale { get; set; } = GpaAnalytics.ScaleHkbu85;
        public bool ShowGrades { get; set; } = true;
        public bool HideLateSubmissions { get; set; } = true;
        public List<string> HiddenGradeCourses { get; set; } = new List<string>();
        public bool AutoSyncFiles { get; set; } = true;
        public string SyncFolder { get; set; } = FileSyncService.DefaultSyncFolder();
        public int MaxFileSizeMb { get; set; } = 50;
    }

    public class Store
    {
        private readonly string _dir;
        private readonly IProtector _protector;
        private readonly object _ioLock = new object();
        private readonly JavaScriptSerializer _json = new JavaScriptSerializer { MaxJsonLength = int.MaxValue };
        private Settings _cachedSettings;

        public Store(string dir, IProtector protector)
        {
            _dir = dir;
            _protector = protector;
            try { Directory.CreateDirectory(dir); } catch (Exception) { }
        }

        private string FilePath(string name) => Path.Combine(_dir, name);

        private T Read<T>(string name) where T : class
        {
            lock (_ioLock)
            {
                try { return _json.Deserialize<T>(File.ReadAllText(FilePath(name), Encoding.UTF8)); }
                catch (Exception) { return null; }
            }
        }

        private void Write(string name, object value)
        {
            lock (_ioLock)
            {
                var target = FilePath(name);
                var data = _json.Serialize(value);
                var tmp = FilePath(name + "." + Guid.NewGuid().ToString("N") + ".tmp");
                try
                {
                    Directory.CreateDirectory(_dir);
                    File.WriteAllText(tmp, data, Encoding.UTF8);
                    if (File.Exists(target)) File.Replace(tmp, target, null);
                    else File.Move(tmp, target);
                }
                catch
                {
                    try { if (File.Exists(tmp)) File.Delete(tmp); } catch (Exception) { }
                    try { File.WriteAllText(target, data, Encoding.UTF8); } catch (Exception) { }
                }
            }
        }

        public void SetToken(string token)
        {
            lock (_ioLock)
            {
                try
                {
                    Directory.CreateDirectory(_dir);
                    File.WriteAllBytes(FilePath("token.bin"), _protector.Protect(Encoding.UTF8.GetBytes((token ?? "").Trim())));
                }
                catch (Exception) { }
            }
        }

        public string GetToken()
        {
            lock (_ioLock)
            {
                try { return Encoding.UTF8.GetString(_protector.Unprotect(File.ReadAllBytes(FilePath("token.bin")))); }
                catch (Exception) { return null; }
            }
        }

        public void SaveSnapshot(Snapshot snapshot)
        {
            lock (_ioLock) Write("snapshot.json", snapshot);
        }

        public Snapshot LoadSnapshot() => Read<Snapshot>("snapshot.json");

        public void LogToken(string evt, long at)
        {
            lock (_ioLock)
            {
                var log = evt == "set" ? new TokenLogEntry { SetAt = at } : TokenLog();
                if (evt == "ok") log.LastOkAt = at;
                if (evt == "invalid" && log.InvalidAt == null) log.InvalidAt = at;
                Write("token-log.json", log);
            }
        }

        public TokenLogEntry TokenLog() => Read<TokenLogEntry>("token-log.json") ?? new TokenLogEntry();

        public Settings GetSettings() => _cachedSettings ?? (_cachedSettings = Read<Settings>("settings.json") ?? new Settings());

        public void SaveSettings(Settings settings)
        {
            lock (_ioLock)
            {
                _cachedSettings = settings;
                Write("settings.json", settings);
            }
        }
    }
}
