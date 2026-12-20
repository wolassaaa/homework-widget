using System;
using System.IO;
using System.Text;
using HomeworkWidget.App;
using HomeworkWidget.Core;
using Xunit;

namespace HomeworkWidget.Tests
{
    public class SchoolLoginTests
    {
        private const string Site = "https://buelearning.hkbu.edu.hk";
        private const long Now = 1765872000;

        private static SchoolLoginFlow Flow(string passport = "pass-123", long now = Now) =>
            new SchoolLoginFlow(Site, passport, now);

        private static string Callback(string decoded, string suffix = "") =>
            "homeworkwidget://token=" + Convert.ToBase64String(Encoding.UTF8.GetBytes(decoded)) + suffix;

        [Fact]
        public void LaunchUrlUsesMoodleMobileServiceAndOurScheme()
        {
            Assert.Equal(
                "https://buelearning.hkbu.edu.hk/admin/tool/mobile/launch.php?service=moodle_mobile_app&passport=pass-123&urlscheme=homeworkwidget",
                Flow().LaunchUrl);
        }

        [Fact]
        public void FingerprintIsMd5OfSiteAndPassport()
        {
            Assert.Equal("cf50f1506e6b7d990c322cc8c531090d", Flow().Fingerprint);
        }

        [Fact]
        public void NewPassportsAreRandomAndUrlSafe()
        {
            var a = SchoolLoginFlow.NewPassport();
            var b = SchoolLoginFlow.NewPassport();
            Assert.NotEqual(a, b);
            Assert.True(a.Length >= 32);
            Assert.Matches("^[A-Za-z0-9_-]+$", a);
        }

        [Fact]
        public void ValidCallbackReturnsToken()
        {
            var flow = Flow();
            Assert.Equal("tok123", flow.Complete(Callback(flow.Fingerprint + ":::tok123:::private"), Now + 60));
        }

        [Fact]
        public void CallbackWithoutPrivateTokenIsAccepted()
        {
            var flow = Flow();
            Assert.Equal("tok123", flow.Complete(Callback(flow.Fingerprint + ":::tok123"), Now + 60));
        }

        [Fact]
        public void TrailingSlashAddedByWindowsIsIgnored()
        {
            var flow = Flow();
            var uri = Callback(flow.Fingerprint + ":::tok123");
            Assert.Equal("tok123", flow.Complete(uri + "/", Now + 60));
        }

        [Fact]
        public void PercentEncodedPayloadIsAccepted()
        {
            var flow = Flow();
            var uri = Callback(flow.Fingerprint + ":::tok12").Replace("=", "%3D").Replace("token%3D", "token=");
            Assert.Equal("tok12", flow.Complete(uri, Now + 60));
        }

        [Fact]
        public void WrongFingerprintIsRejected()
        {
            var ex = Assert.Throws<SchoolLoginException>(() => Flow().Complete(Callback("0000:::tok123"), Now + 60));
            Assert.Equal("wrong_flow", ex.Code);
        }

        [Fact]
        public void SlowSignInWithinHalfAnHourIsAccepted()
        {
            var flow = new SchoolLoginFlow(Site, "passport-1", Now);
            Assert.Equal("tok123", flow.Complete(Callback(flow.Fingerprint + ":::tok123"), Now + 25 * 60));
        }

        [Fact]
        public void ExpiredFlowIsRejected()
        {
            var flow = Flow();
            var ex = Assert.Throws<SchoolLoginException>(() => flow.Complete(Callback(flow.Fingerprint + ":::tok123"), Now + SchoolLoginFlow.LifetimeSeconds + 1));
            Assert.Equal("expired_flow", ex.Code);
        }

        [Fact]
        public void FlowCanOnlyBeUsedOnce()
        {
            var flow = Flow();
            var uri = Callback(flow.Fingerprint + ":::tok123");
            flow.Complete(uri, Now + 1);
            var ex = Assert.Throws<SchoolLoginException>(() => flow.Complete(uri, Now + 2));
            Assert.Equal("expired_flow", ex.Code);
        }

        [Theory]
        [InlineData("academicos://token=YWJj")]
        [InlineData("homeworkwidget://token=")]
        [InlineData("homeworkwidget://token=!!!not-base64!!!")]
        [InlineData("homeworkwidget://other=YWJj")]
        [InlineData("")]
        [InlineData(null)]
        public void MalformedCallbacksAreRejected(string uri)
        {
            var ex = Assert.Throws<SchoolLoginException>(() => Flow().Complete(uri, Now + 60));
            Assert.Equal("invalid_callback", ex.Code);
        }

        [Fact]
        public void EmptyTokenIsRejected()
        {
            var flow = Flow();
            var ex = Assert.Throws<SchoolLoginException>(() => flow.Complete(Callback(flow.Fingerprint + ":::"), Now + 60));
            Assert.Equal("invalid_callback", ex.Code);
        }

        [Fact]
        public void OverlongCallbackIsRejected()
        {
            var ex = Assert.Throws<SchoolLoginException>(() => Flow().Complete("homeworkwidget://token=" + new string('A', 9000), Now + 60));
            Assert.Equal("invalid_callback", ex.Code);
        }

        [Fact]
        public void ErrorsNeverContainTheToken()
        {
            var flow = Flow();
            var ex = Assert.Throws<SchoolLoginException>(() => flow.Complete(Callback("0000:::secret-token-xyz"), Now + 60));
            Assert.DoesNotContain("secret-token-xyz", ex.ToString());
        }

        [Fact]
        public void CleanProfileCreatesFirstRunSentinels()
        {
            var dir = Path.Combine(Path.GetTempPath(), "hw-profile-" + Guid.NewGuid().ToString("N"));
            try
            {
                SchoolLoginHost.EnsureCleanProfile(dir);
                Assert.True(File.Exists(Path.Combine(dir, "First Run")));
                Assert.True(File.Exists(Path.Combine(dir, "FirstLaunchAfterInstallation")));
            }
            finally { try { Directory.Delete(dir, true); } catch (IOException) { } }
        }

        [Fact]
        public void BrowserArgsUsePrivateModeAndDisableSync()
        {
            var edgeArgs = SchoolLoginHost.BuildBrowserArgs(@"C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe", @"C:\p", "https://example.com");
            Assert.Contains("--inprivate", edgeArgs);
            Assert.Contains("--disable-sync", edgeArgs);
            Assert.Contains("--no-first-run", edgeArgs);
            Assert.Contains("--user-data-dir=\"C:\\p\"", edgeArgs);

            var chromeArgs = SchoolLoginHost.BuildBrowserArgs(@"C:\Program Files\Google\Chrome\Application\chrome.exe", @"C:\p", "https://example.com");
            Assert.Contains("--incognito", chromeArgs);
            Assert.Contains("--disable-sync", chromeArgs);
            Assert.Contains("--no-first-run", chromeArgs);
        }
    }
}
