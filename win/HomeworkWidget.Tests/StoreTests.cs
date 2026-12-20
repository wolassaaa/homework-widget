using System;
using System.IO;
using System.Linq;
using System.Text;
using System.Threading.Tasks;
using HomeworkWidget.Core;
using HomeworkWidget.App;
using Xunit;

public class XorProtector : IProtector
{
    public byte[] Protect(byte[] data) => data.Reverse().Select(b => (byte)(b ^ 0x5a)).ToArray();
    public byte[] Unprotect(byte[] data) => data.Select(b => (byte)(b ^ 0x5a)).Reverse().ToArray();
}

public class StoreTests
{
    public static string TempDir()
    {
        var dir = Path.Combine(Path.GetTempPath(), "hw-store-" + Guid.NewGuid().ToString("N"));
        Directory.CreateDirectory(dir);
        return dir;
    }

    [Fact]
    public void TokenRoundTripsAndNeverHitsDiskInPlainText()
    {
        var dir = TempDir();
        var s = new Store(dir, new XorProtector());
        Assert.Null(s.GetToken());
        s.SetToken("  SECRET123 ");
        Assert.Equal("SECRET123", s.GetToken());
        foreach (var f in Directory.GetFiles(dir))
            Assert.DoesNotContain("SECRET123", Encoding.GetEncoding("ISO-8859-1").GetString(File.ReadAllBytes(f)));
    }

    [Fact]
    public void TokenLogKeepsFirstSetLastOkAndInvalid()
    {
        var s = new Store(TempDir(), new XorProtector());
        s.LogToken("set", 100); s.LogToken("ok", 200); s.LogToken("ok", 300); s.LogToken("invalid", 400);
        var log = s.TokenLog();
        Assert.Equal(100, log.SetAt); Assert.Equal(300, log.LastOkAt); Assert.Equal(400, log.InvalidAt);
        s.LogToken("set", 500);
        log = s.TokenLog();
        Assert.Equal(500, log.SetAt); Assert.Null(log.LastOkAt); Assert.Null(log.InvalidAt);
    }

    [Fact]
    public void TokenLogAndSnapshotSurviveRestart()
    {
        var dir = TempDir();
        var s = new Store(dir, new XorProtector());
        s.SaveSnapshot(new Snapshot { FetchedAt = 1, Items = { new Item { Id = "assign:1", Title = "数据库", DueAt = 5 } } });
        s.LogToken("set", 7);
        var again = new Store(dir, new XorProtector());
        Assert.Equal(1, again.LoadSnapshot().FetchedAt);
        Assert.Equal("数据库", again.LoadSnapshot().Items[0].Title);
        Assert.Equal(7, again.TokenLog().SetAt);
    }

    [Fact]
    public void SettingsDefaultAndPersist()
    {
        var dir = TempDir();
        var s = new Store(dir, new XorProtector());
        Assert.Equal(new[] { "exam", "midterm" }, s.GetSettings().Keywords.Take(2));
        Assert.True(s.GetSettings().OpenAtLogin);
        var settings = s.GetSettings();
        settings.Keywords = new System.Collections.Generic.List<string> { "quiz9" };
        settings.OpenAtLogin = false;
        s.SaveSettings(settings);
        var loaded = new Store(dir, new XorProtector()).GetSettings();
        Assert.Equal(new[] { "quiz9" }, loaded.Keywords);
        Assert.False(loaded.OpenAtLogin);
    }

    [Fact]
    public void CorruptSnapshotReadsAsNull()
    {
        var dir = TempDir();
        File.WriteAllText(Path.Combine(dir, "snapshot.json"), "{not json");
        Assert.Null(new Store(dir, new XorProtector()).LoadSnapshot());
    }

    [Fact]
    public async Task ConcurrentWritesDoNotThrow()
    {
        var s = new Store(TempDir(), new XorProtector());
        var tasks = Enumerable.Range(0, 20).Select(i => Task.Run(() =>
        {
            var st = new Settings { AlwaysOnTop = i % 2 == 0 };
            s.SaveSettings(st);
            s.LogToken(i == 0 ? "set" : "ok", 100 + i);
            _ = s.GetSettings();
            _ = s.TokenLog();
        }));
        await Task.WhenAll(tasks);
        Assert.NotNull(s.GetSettings());
        Assert.NotNull(s.TokenLog());
    }

    [Fact]
    public async Task AppHostIsRefreshingTogglesAroundRefresh()
    {
        var dir = TempDir();
        try
        {
            var fixtures = Path.Combine(AppDomain.CurrentDomain.BaseDirectory, "fixtures.json");
            var host = new AppHost(dir, new XorProtector(), fixtures);
            var seen = new System.Collections.Generic.List<bool>();
            host.StateChanged += () => { lock (seen) seen.Add(host.IsRefreshing); };
            Assert.False(host.IsRefreshing);
            await host.SetToken("FAKE-TOKEN");
            Assert.False(host.IsRefreshing);
            Assert.Contains(true, seen);
            Assert.Contains(false, seen);
            Assert.True(seen.IndexOf(true) < seen.LastIndexOf(false));
        }
        finally { try { Directory.Delete(dir, true); } catch (IOException) { } }
    }
}

public class RefresherTests
{
    private static Store NewStore() => new Store(StoreTests.TempDir(), new XorProtector());
    private static Snapshot Snap(long at) => new Snapshot { FetchedAt = at, Items = { new Item { Id = "assign:1" } } };

    [Fact]
    public async Task NoTokenGivesNoTokenWithoutCallingMoodle()
    {
        var called = false;
        var r = new Refresher(NewStore(), t => { called = true; return Task.FromResult(Snap(1)); }, () => 10);
        Assert.Equal("no_token", (await r.Refresh()).State);
        Assert.False(called);
    }

    [Fact]
    public async Task SuccessSavesSnapshotAndLogsOk()
    {
        var s = NewStore();
        s.SetToken("T");
        var r = new Refresher(s, t => { Assert.Equal("T", t); return Task.FromResult(Snap(20)); }, () => 20);
        var res = await r.Refresh();
        Assert.Equal("ok", res.State);
        Assert.Equal(20, s.LoadSnapshot().FetchedAt);
        Assert.Equal(20, s.TokenLog().LastOkAt);
    }

    [Fact]
    public async Task InvalidTokenKeepsOldSnapshotAndLogsInvalid()
    {
        var s = NewStore();
        s.SetToken("T");
        s.SaveSnapshot(Snap(5));
        var r = new Refresher(s, t => throw new TokenInvalidException(), () => 30);
        var res = await r.Refresh();
        Assert.Equal("token_invalid", res.State);
        Assert.Equal(5, res.Snapshot.FetchedAt);
        Assert.Equal(30, s.TokenLog().InvalidAt);
    }

    [Fact]
    public async Task NetworkFailureIsStaleWithOldFetchTime()
    {
        var s = NewStore();
        s.SetToken("T");
        s.SaveSnapshot(Snap(5));
        var r = new Refresher(s, t => throw new MoodleException("x", "network"), () => 40);
        var res = await r.Refresh();
        Assert.Equal("stale", res.State);
        Assert.Equal(5, res.StaleSince);
        Assert.Single(res.Snapshot.Items);
    }

    [Fact]
    public async Task UnexpectedErrorsAreStaleNeverThrown()
    {
        var s = NewStore();
        s.SetToken("T");
        var r = new Refresher(s, t => throw new InvalidCastException("bad"), () => 40);
        var res = await r.Refresh();
        Assert.Equal("stale", res.State);
        Assert.Null(res.Snapshot);
    }

    [Fact]
    public async Task OverlappingRefreshesShareOneRun()
    {
        var s = NewStore();
        s.SetToken("T");
        var runs = 0;
        var r = new Refresher(s, async t => { runs++; await Task.Delay(30); return Snap(1); }, () => 1);
        await Task.WhenAll(r.Refresh(), r.Refresh());
        Assert.Equal(1, runs);
    }
}
