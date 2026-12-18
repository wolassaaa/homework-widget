using System;
using System.Collections.Generic;
using System.Threading.Tasks;
using HomeworkWidget.Core;
using Xunit;

public class MoodleClientTests
{
    private const string Site = "https://buelearning.hkbu.edu.hk";
    private static Task NoSleep(int ms) => Task.CompletedTask;

    private static MoodleClient Make(Func<string, IDictionary<string, string>, Task<object>> post, string token = "t", Func<int, Task> sleep = null, Func<long> now = null)
        => new MoodleClient(Site, token, post, sleep ?? NoSleep, now ?? (() => 0));

    [Fact]
    public async Task RejectsFunctionsOutsideTheWhitelist()
    {
        var c = Make((u, f) => Task.FromResult<object>(J.Parse("{}")));
        await Assert.ThrowsAsync<NotAllowedException>(() => c.Call("core_user_update_users"));
    }

    [Fact]
    public async Task SendsTokenFunctionAndJsonFormat()
    {
        string url = null; IDictionary<string, string> form = null;
        var c = Make((u, f) => { url = u; form = f; return Task.FromResult<object>(J.Parse("{}")); }, "abc");
        await c.Call("mod_assign_get_assignments", new Dictionary<string, object> { ["courseids"] = new[] { 5, 9 } });
        Assert.Equal(Site + "/webservice/rest/server.php", url);
        Assert.Equal(new Dictionary<string, string>
        {
            ["wstoken"] = "abc", ["wsfunction"] = "mod_assign_get_assignments", ["moodlewsrestformat"] = "json",
            ["courseids[0]"] = "5", ["courseids[1]"] = "9",
        }, form);
    }

    [Fact]
    public async Task SpacesCallsAtLeast150msApart()
    {
        long t = 0; var waits = new List<int>();
        var c = Make((u, f) => Task.FromResult<object>(J.Parse("{}")), sleep: ms => { waits.Add(ms); t += ms; return Task.CompletedTask; }, now: () => t);
        await c.Call("core_webservice_get_site_info");
        t += 40;
        await c.Call("core_webservice_get_site_info");
        Assert.Equal(new[] { 110 }, waits);
    }

    [Fact]
    public async Task CallsMadeAtTheSameTimeStillStart150msApart()
    {
        var waits = new List<int>();
        var c = Make((u, f) => Task.FromResult<object>(J.Parse("{}")), sleep: ms => { lock (waits) waits.Add(ms); return Task.CompletedTask; }, now: () => 1000);
        await Task.WhenAll(c.Call("core_webservice_get_site_info"), c.Call("core_webservice_get_site_info"), c.Call("core_webservice_get_site_info"));
        waits.Sort();
        Assert.Equal(new[] { 150, 300 }, waits);
    }

    [Fact]
    public async Task MapsInvalidTokenAndOtherExceptions()
    {
        var bad = Make((u, f) => Task.FromResult(J.Parse("{\"exception\":\"moodle_exception\",\"errorcode\":\"invalidtoken\"}")));
        await Assert.ThrowsAsync<TokenInvalidException>(() => bad.Call("core_webservice_get_site_info"));
        var other = Make((u, f) => Task.FromResult(J.Parse("{\"exception\":\"x\",\"errorcode\":\"nopermissions\"}")));
        var e = await Assert.ThrowsAsync<MoodleException>(() => other.Call("core_webservice_get_site_info"));
        Assert.Equal("nopermissions", e.Code);
    }

    [Fact]
    public async Task ErrorMessagesNeverContainTheToken()
    {
        var c = Make((u, f) => throw new InvalidOperationException("boom SECRET123"), "SECRET123");
        var e = await Assert.ThrowsAsync<MoodleException>(() => c.Call("core_webservice_get_site_info"));
        Assert.Equal("network", e.Code);
        Assert.DoesNotContain("SECRET123", e.ToString());
    }
}
