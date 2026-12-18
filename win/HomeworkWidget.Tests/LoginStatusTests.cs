using System;
using System.Collections.Generic;
using System.IO;
using System.Text;
using System.Threading.Tasks;
using HomeworkWidget.App;
using HomeworkWidget.Core;
using Xunit;

namespace HomeworkWidget.Tests
{
    public class LoginStatusTests
    {
        [Fact]
        public async Task AfterTheCallbackArrivesTheWidgetSaysItIsReadingBeforeItIsDone()
        {
            var dir = Path.Combine(Path.GetTempPath(), "hw-login-" + Guid.NewGuid().ToString("N"));
            try
            {
                var fixtures = Path.Combine(AppDomain.CurrentDomain.BaseDirectory, "fixtures.json");
                var host = new AppHost(dir, new XorProtector(), fixtures);
                var seen = new List<string>();
                host.StateChanged += () => { lock (seen) seen.Add(host.LoginStatus); };

                var login = host.BeginSchoolLogin();
                var flow = new SchoolLoginFlow(AppHost.Site, "demo-passport", AppHost.NowSeconds());
                var uri = "homeworkwidget://token=" + Convert.ToBase64String(Encoding.UTF8.GetBytes(flow.Fingerprint + ":::FAKE-TOKEN-1"));
                var sent = false;
                for (var i = 0; i < 50 && !sent; i++) { sent = SchoolLoginHost.Send(uri); if (!sent) await Task.Delay(100); }
                Assert.True(sent);
                await login;

                var reading = Strings.Current.LoginReading;
                Assert.Contains(reading, seen);
                Assert.True(seen.IndexOf(reading) < seen.LastIndexOf(Strings.Current.LoginConnected), string.Join(" | ", seen));
                Assert.Equal(Strings.Current.LoginConnected, host.LoginStatus);
            }
            finally { try { Directory.Delete(dir, true); } catch (IOException) { } }
        }
    }
}
