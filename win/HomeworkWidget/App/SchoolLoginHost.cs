using System;
using System.Diagnostics;
using System.IO;
using System.IO.Pipes;
using System.Security.AccessControl;
using System.Security.Principal;
using System.Text;
using System.Threading.Tasks;
using HomeworkWidget.Core;
using Microsoft.Win32;

namespace HomeworkWidget.App
{
    /// <summary>
    /// Windows side of the school login: the homeworkwidget:// protocol, a direct (no proxy) Edge/Chrome window,
    /// and a per-user pipe that carries the callback from the protocol process to the running widget.
    /// The callback URI holds the token: it is never written to disk or to a log.
    /// </summary>
    public static class SchoolLoginHost
    {
        private static readonly string PipeName = "HomeworkWidget.Login." + WindowsIdentity.GetCurrent().User.Value;

        public static bool IsCallback(string arg) =>
            arg != null && arg.StartsWith(SchoolLoginFlow.Scheme + ":", StringComparison.OrdinalIgnoreCase);

        public static void RegisterScheme(string exePath)
        {
            using (var key = Registry.CurrentUser.CreateSubKey(@"Software\Classes\" + SchoolLoginFlow.Scheme))
            {
                key.SetValue("", Core.Strings.Current.SchemeName);
                key.SetValue("URL Protocol", "");
            }
            using (var key = Registry.CurrentUser.CreateSubKey(@"Software\Classes\" + SchoolLoginFlow.Scheme + @"\shell\open\command"))
                key.SetValue("", "\"" + exePath + "\" \"%1\"");
        }

        public static void EnsureCleanProfile(string profileDir)
        {
            Directory.CreateDirectory(profileDir);
            foreach (var name in new[] { "First Run", "FirstLaunchAfterInstallation" })
            {
                var sentinel = Path.Combine(profileDir, name);
                if (!File.Exists(sentinel)) File.WriteAllBytes(sentinel, new byte[0]);
            }
        }

        public static string BuildBrowserArgs(string browserPath, string profileDir, string url)
        {
            var name = Path.GetFileName(browserPath ?? "");
            var privateFlag = name.IndexOf("msedge", StringComparison.OrdinalIgnoreCase) >= 0 ? "--inprivate" : "--incognito";
            return "--user-data-dir=\"" + profileDir + "\" " + privateFlag +
                " --no-proxy-server --no-first-run --no-default-browser-check --disable-sync --new-window \"" + url + "\"";
        }

        /// <summary>Opens the school login in its own Edge/Chrome profile with no proxy, like Academic OS; else the default browser.</summary>
        public static void OpenBrowser(string url)
        {
            string browser = null;
            foreach (var root in new[] { "ProgramFiles", "ProgramFiles(x86)", "LOCALAPPDATA" })
            {
                var dir = Environment.GetEnvironmentVariable(root);
                if (string.IsNullOrEmpty(dir)) continue;
                foreach (var rel in new[] { @"Microsoft\Edge\Application\msedge.exe", @"Google\Chrome\Application\chrome.exe" })
                    if (browser == null && File.Exists(Path.Combine(dir, rel))) browser = Path.Combine(dir, rel);
            }
            if (browser == null)
            {
                Process.Start(new ProcessStartInfo(url) { UseShellExecute = true });
                return;
            }
            var profile = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "HomeworkWidget", "SchoolBrowser");
            EnsureCleanProfile(profile);
            var args = BuildBrowserArgs(browser, profile, url);
            Process.Start(new ProcessStartInfo(browser, args) { UseShellExecute = false });
        }

        /// <summary>Called by the protocol process: hands the callback to the running widget. False if none is listening.</summary>
        public static bool Send(string uri)
        {
            try
            {
                using (var pipe = new NamedPipeClientStream(".", PipeName, PipeDirection.Out))
                {
                    pipe.Connect(3000);
                    var bytes = Encoding.UTF8.GetBytes(uri);
                    pipe.Write(bytes, 0, bytes.Length);
                    pipe.Flush();
                    return true;
                }
            }
            catch (Exception e) when (e is TimeoutException || e is IOException || e is UnauthorizedAccessException)
            {
                return false;
            }
        }

        /// <summary>Listens until one callback arrives or the deadline passes; null on timeout.</summary>
        public static async Task<string> Receive(TimeSpan wait)
        {
            var security = new PipeSecurity();
            security.AddAccessRule(new PipeAccessRule(WindowsIdentity.GetCurrent().User, PipeAccessRights.FullControl, AccessControlType.Allow));
            using (var server = new NamedPipeServerStream(PipeName, PipeDirection.In, 1, PipeTransmissionMode.Byte, PipeOptions.Asynchronous, 0, 0, security))
            {
                var connect = Task.Factory.FromAsync(server.BeginWaitForConnection, server.EndWaitForConnection, null);
                if (await Task.WhenAny(connect, Task.Delay(wait)).ConfigureAwait(false) != connect) return null;
                await connect.ConfigureAwait(false);
                var buffer = new byte[8193];
                var total = 0;
                int read;
                while (total < buffer.Length && (read = await server.ReadAsync(buffer, total, buffer.Length - total).ConfigureAwait(false)) > 0) total += read;
                return Encoding.UTF8.GetString(buffer, 0, total);
            }
        }
    }
}
