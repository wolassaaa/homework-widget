using System;
using System.Collections.Generic;
using System.IO;
using System.Linq;
using System.Net.Http;
using System.Text;
using System.Threading;
using System.Threading.Tasks;
using System.Web.Script.Serialization;
using HomeworkWidget.Core;

namespace HomeworkWidget.App
{
    public class SyncedFileRecord
    {
        public string LocalPath { get; set; }
        public long TimeModified { get; set; }
        public long FileSize { get; set; }
    }

    public class FileSyncStatus
    {
        public bool Running { get; set; }
        public long? LastSyncAt { get; set; }
        public int TotalFiles { get; set; }
        public int DownloadedThisRun { get; set; }
        public int SkippedThisRun { get; set; }
        public int FailedThisRun { get; set; }
        public string LastError { get; set; }
    }

    /// <summary>
    /// Low-memory incremental read-only downloader for Moodle course files.
    /// Streams directly to disk with an 8 KB buffer and skips unchanged files via a local index.
    /// </summary>
    public class FileSyncService
    {
        private static readonly HttpClient DownloadHttp = new HttpClient(new HttpClientHandler { UseProxy = false })
        {
            Timeout = TimeSpan.FromMinutes(3),
        };
        private static readonly char[] InvalidChars = Path.GetInvalidFileNameChars();
        private readonly string _indexPath;
        private readonly JavaScriptSerializer _json = new JavaScriptSerializer { MaxJsonLength = int.MaxValue };
        private readonly SemaphoreSlim _gate = new SemaphoreSlim(1, 1);

        public FileSyncStatus Status { get; private set; } = new FileSyncStatus();

        public FileSyncService(string dataDir)
        {
            _indexPath = Path.Combine(dataDir, "file-sync-index.json");
        }

        public static string DefaultSyncFolder() =>
            Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.MyDocuments), "MoodleFiles");

        public static string SafeName(string raw, string fallback)
        {
            var s = (raw ?? "").Trim();
            if (s.Length == 0) return fallback;
            var sb = new StringBuilder(s.Length);
            foreach (var ch in s)
                sb.Append(Array.IndexOf(InvalidChars, ch) >= 0 || ch == '/' || ch == '\\' ? '_' : ch);
            var cleaned = sb.ToString().Trim().TrimEnd('.');
            if (cleaned.Length > 80) cleaned = cleaned.Substring(0, 80).Trim().TrimEnd('.');
            return cleaned.Length > 0 ? cleaned : fallback;
        }

        private Dictionary<string, SyncedFileRecord> LoadIndex()
        {
            try
            {
                if (!File.Exists(_indexPath)) return new Dictionary<string, SyncedFileRecord>();
                return _json.Deserialize<Dictionary<string, SyncedFileRecord>>(File.ReadAllText(_indexPath, Encoding.UTF8))
                    ?? new Dictionary<string, SyncedFileRecord>();
            }
            catch { return new Dictionary<string, SyncedFileRecord>(); }
        }

        private void SaveIndex(Dictionary<string, SyncedFileRecord> index)
        {
            try
            {
                var tmp = _indexPath + ".tmp";
                File.WriteAllText(tmp, _json.Serialize(index), Encoding.UTF8);
                if (File.Exists(_indexPath)) File.Replace(tmp, _indexPath, null);
                else File.Move(tmp, _indexPath);
            }
            catch { }
        }

        public async Task<FileSyncStatus> Sync(
            IEnumerable<CourseFile> files,
            string token,
            string targetRoot,
            int maxFileSizeMb,
            bool demoMode,
            Action onChanged = null)
        {
            if (string.IsNullOrWhiteSpace(targetRoot) || string.IsNullOrWhiteSpace(token))
                return Status;
            if (!await _gate.WaitAsync(0).ConfigureAwait(false))
                return Status;

            var fileList = (files ?? Enumerable.Empty<CourseFile>()).ToList();
            Status = new FileSyncStatus { Running = true, TotalFiles = fileList.Count, LastSyncAt = Status.LastSyncAt };
            onChanged?.Invoke();

            var downloaded = 0;
            var skipped = 0;
            var failed = 0;
            string lastErr = null;
            var maxBytes = Math.Max(1, maxFileSizeMb) * 1024L * 1024L;

            try
            {
                Directory.CreateDirectory(targetRoot);
                var index = LoadIndex();

                foreach (var f in fileList)
                {
                    if (f.FileSize > maxBytes) { skipped++; continue; }
                    var courseDir = SafeName(f.Course, "Course");
                    var sectionDir = SafeName(f.SectionName, "General");
                    var safeFile = SafeName(f.FileName, "file");
                    var dir = Path.Combine(targetRoot, courseDir, sectionDir);
                    var dest = Path.Combine(dir, safeFile);

                    if (index.TryGetValue(f.Id, out var prev)
                        && prev.TimeModified == f.TimeModified
                        && prev.FileSize == f.FileSize
                        && File.Exists(dest))
                    {
                        skipped++;
                        continue;
                    }

                    try
                    {
                        Directory.CreateDirectory(dir);
                        var tmp = dest + ".part";
                        if (demoMode)
                        {
                            File.WriteAllText(tmp, $"Demo Moodle file: {f.Course} / {f.SectionName} / {f.FileName}", Encoding.UTF8);
                        }
                        else
                        {
                            var sep = f.FileUrl.Contains("?") ? "&" : "?";
                            var authedUrl = f.FileUrl + sep + "token=" + Uri.EscapeDataString(token);
                            using (var resp = await DownloadHttp.GetAsync(authedUrl, HttpCompletionOption.ResponseHeadersRead).ConfigureAwait(false))
                            {
                                resp.EnsureSuccessStatusCode();
                                using (var src = await resp.Content.ReadAsStreamAsync().ConfigureAwait(false))
                                using (var dst = new FileStream(tmp, FileMode.Create, FileAccess.Write, FileShare.None, 8192, true))
                                {
                                    await src.CopyToAsync(dst, 8192).ConfigureAwait(false);
                                }
                            }
                        }
                        if (File.Exists(dest)) File.Delete(dest);
                        File.Move(tmp, dest);
                        index[f.Id] = new SyncedFileRecord { LocalPath = dest, TimeModified = f.TimeModified, FileSize = f.FileSize };
                        downloaded++;
                    }
                    catch
                    {
                        failed++;
                        lastErr = "download_failed"; // never echo URL/token
                    }
                }

                SaveIndex(index);
            }
            catch (Exception ex)
            {
                lastErr = ex.GetType().Name;
            }
            finally
            {
                Status = new FileSyncStatus
                {
                    Running = false,
                    LastSyncAt = DateTimeOffset.UtcNow.ToUnixTimeSeconds(),
                    TotalFiles = fileList.Count,
                    DownloadedThisRun = downloaded,
                    SkippedThisRun = skipped,
                    FailedThisRun = failed,
                    LastError = lastErr,
                };
                _gate.Release();
                onChanged?.Invoke();
            }
            return Status;
        }
    }
}
