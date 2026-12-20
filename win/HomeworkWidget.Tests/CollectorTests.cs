using System.Linq;
using System.Threading.Tasks;
using HomeworkWidget.Core;
using Xunit;
using static FakeCaller;

public class CollectorTests
{
    private static Task<Snapshot> Run(FakeCaller c, long now = Now) => Collector.Collect(c, Site, now, Classify.DefaultExamKeywords);

    [Fact]
    public async Task MergesSourcesDedupesAndFiltersToWindow()
    {
        var snap = await Run(new FakeCaller());
        Assert.Equal(new[] { "assign:101", "assign:102", "quiz:201", "turnitintooltwo:301", "workshop:302" }, snap.Items.Select(i => i.Id).OrderBy(x => x, System.StringComparer.Ordinal));
        Assert.Single(snap.Items, i => i.Id == "assign:101");
        Assert.Equal(Now, snap.FetchedAt);
    }

    [Fact]
    public async Task FillsKindStatusCourseAndUrl()
    {
        var by = (await Run(new FakeCaller())).Items.ToDictionary(i => i.Id);
        Assert.Equal("submitted", by["assign:101"].Status);
        Assert.Equal("not_submitted", by["assign:102"].Status);
        Assert.Equal("exam", by["quiz:201"].Kind);
        Assert.Equal("not_submitted", by["quiz:201"].Status);
        Assert.Equal("unknown", by["turnitintooltwo:301"].Status);
        Assert.Equal(Now + 6 * D, by["turnitintooltwo:301"].DueAt);
        Assert.Equal("COMP3015", by["assign:102"].Course);
        Assert.Equal("Database Systems", by["assign:102"].CourseName);
        Assert.Equal(Site + "/mod/assign/view.php?id=102", by["assign:102"].Url);
        Assert.Equal("数据库作业 3", by["assign:102"].Title);
    }

    [Fact]
    public async Task ActionEventsFillAMissingDueDate()
    {
        var by = (await Run(new FakeCaller())).Items.ToDictionary(i => i.Id);
        Assert.Equal(Now + 3 * D, by["workshop:302"].DueAt);
        Assert.Equal("unknown", by["workshop:302"].Status);
    }

    [Fact]
    public async Task OneFailedStatusCallMarksOnlyThatItemUnknown()
    {
        var c = new FakeCaller();
        c.Overrides["mod_assign_get_submission_status"] = p =>
        {
            if (System.Convert.ToInt64(p["assignid"]) == 1002) throw new MoodleException("mod_assign_get_submission_status", "network");
            return c.Fixture("mod_assign_get_submission_status", p);
        };
        var snap = await Run(c);
        var by = snap.Items.ToDictionary(i => i.Id);
        Assert.Equal("unknown", by["assign:102"].Status);
        Assert.Equal("submitted", by["assign:101"].Status);
        Assert.Contains("status:assign:102", snap.Errors);
        Assert.Equal("network", snap.ErrorDetails["status:assign:102"]);
    }

    [Fact]
    public async Task QuizStatusErrorRecordsExactMoodleCode()
    {
        var c = new FakeCaller();
        c.Overrides["mod_quiz_get_user_attempts"] = p => throw new MoodleException("mod_quiz_get_user_attempts", "nopermissions");
        var snap = await Run(c);
        Assert.Contains("status:quiz:201", snap.Errors);
        Assert.Equal("nopermissions", snap.ErrorDetails["status:quiz:201"]);
    }

    [Fact]
    public async Task SubmittedLeaveAfterDueUnsubmittedStaySevenDays()
    {
        var ids = (await Run(new FakeCaller(), Now + 2 * D + 3600)).Items.Select(i => i.Id).ToList();
        Assert.DoesNotContain("assign:101", ids);
        Assert.Contains("assign:102", ids);
        var ids2 = (await Run(new FakeCaller(), Now + 8 * D)).Items.Select(i => i.Id).ToList();
        Assert.DoesNotContain("assign:102", ids2);
        Assert.Contains("quiz:201", ids2);
    }

    [Fact]
    public async Task FailedCourseContentsKeepOtherSources()
    {
        var c = new FakeCaller();
        c.Overrides["core_course_get_contents"] = p =>
        {
            if (System.Convert.ToInt64(p["courseid"]) == 9) throw new MoodleException("core_course_get_contents", "network");
            return c.Fixture("core_course_get_contents", p);
        };
        var snap = await Run(c);
        Assert.Contains("quiz:201", snap.Items.Select(i => i.Id));
        Assert.Contains("contents:9", snap.Errors);
        Assert.Equal("network", snap.ErrorDetails["contents:9"]);
    }

    [Fact]
    public async Task TokenInvalidPropagates()
    {
        var c = new FakeCaller();
        c.Overrides["core_webservice_get_site_info"] = p => throw new TokenInvalidException();
        await Assert.ThrowsAsync<TokenInvalidException>(() => Run(c));
        var c2 = new FakeCaller();
        c2.Overrides["mod_assign_get_submission_status"] = p => throw new TokenInvalidException();
        await Assert.ThrowsAsync<TokenInvalidException>(() => Run(c2));
    }

    private sealed class SlowCaller : IMoodleCaller
    {
        private readonly FakeCaller _inner = new FakeCaller();
        private readonly System.Random _random = new System.Random(7);
        private int _inFlight;
        public int MaxInFlight;
        public async Task<object> Call(string fn, System.Collections.Generic.IDictionary<string, object> parameters = null)
        {
            var now = System.Threading.Interlocked.Increment(ref _inFlight);
            lock (this) { if (now > MaxInFlight) MaxInFlight = now; }
            int wait; lock (_random) wait = 20 + _random.Next(40);
            await Task.Delay(wait).ConfigureAwait(false);
            try { return await _inner.Call(fn, parameters).ConfigureAwait(false); }
            finally { System.Threading.Interlocked.Decrement(ref _inFlight); }
        }
    }

    [Fact]
    public async Task ReadsCoursesAndStatusesSeveralAtATimeButNeverMoreThanFour()
    {
        var slow = new SlowCaller();
        await Collector.Collect(slow, Site, Now, Classify.DefaultExamKeywords);
        Assert.InRange(slow.MaxInFlight, 2, Collector.MaxConcurrent);
        Assert.Equal(4, Collector.MaxConcurrent);
    }

    [Fact]
    public async Task SlowAndOutOfOrderRepliesGiveTheSameSnapshot()
    {
        var quick = await Run(new FakeCaller());
        var slow = await Collector.Collect(new SlowCaller(), Site, Now, Classify.DefaultExamKeywords);
        Assert.Equal(quick.Items.Select(i => i.Id + "|" + i.DueAt + "|" + i.Status), slow.Items.Select(i => i.Id + "|" + i.DueAt + "|" + i.Status));
        Assert.Equal(quick.Errors, slow.Errors);
    }
}
