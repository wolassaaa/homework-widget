using System;
using System.IO;
using HomeworkWidget.App;
using Xunit;

namespace HomeworkWidget.Tests
{
    public class StartupStateTests
    {
        [Fact]
        public void WithASavedTokenTheFirstStateIsLoadingNotOffline()
        {
            var dir = Path.Combine(Path.GetTempPath(), "hw-start-" + Guid.NewGuid().ToString("N"));
            try
            {
                new Store(dir, new XorProtector()).SetToken("FAKE-TOKEN-2");
                var host = new AppHost(dir, new XorProtector());
                Assert.Equal("loading", host.Current.State);
                Assert.Equal("no_token", new AppHost(dir + "-empty", new XorProtector()).Current.State);
            }
            finally
            {
                foreach (var d in new[] { dir, dir + "-empty" }) try { Directory.Delete(d, true); } catch (IOException) { }
            }
        }
    }
}
