using System;
using System.Collections.Generic;
using System.Linq;
using HomeworkWidget.Core;
using Xunit;

public class PresentTests
{
    private const long H = 3600, D = 86400, Now = 1765872000;

    [Fact]
    public void RemainingText()
    {
        Assert.Equal("45 分钟", Present.FormatRemaining(Now + 45 * 60, Now));
        Assert.Equal("5 小时", Present.FormatRemaining(Now + 5 * H, Now));
        Assert.Equal("1 天 6 时", Present.FormatRemaining(Now + D + 6 * H, Now));
        Assert.Equal("2 天", Present.FormatRemaining(Now + 2 * D, Now));
        Assert.Equal("4 天", Present.FormatRemaining(Now + 4 * D + 3 * H, Now));
        Assert.Equal("已过期 2 小时", Present.FormatRemaining(Now - 2 * H, Now));
        Assert.Equal("已过期 3 天", Present.FormatRemaining(Now - 3 * D, Now));
        Assert.Equal("已过期 10 分钟", Present.FormatRemaining(Now - 10 * 60, Now));
    }

    private static Item It(long dt, string status = "not_submitted") => new Item { DueAt = Now + dt, Status = status };

    [Fact]
    public void UrgencyThresholds()
    {
        Assert.Equal("red", Present.Urgency(It(23 * H), Now));
        Assert.Equal("red", Present.Urgency(It(-1 * H), Now));
        Assert.Equal("amber", Present.Urgency(It(71 * H), Now));
        Assert.Equal("normal", Present.Urgency(It(73 * H), Now));
        Assert.Equal("done", Present.Urgency(It(5 * H, "submitted"), Now));
        Assert.Equal("normal", Present.Urgency(new Item { DueAt = null, Status = "not_submitted" }, Now));
    }

    [Fact]
    public void LateEveningDeadlineStillCountsAsToday()
    {
        const int hk = 480;
        var tenPm = (long)(new DateTime(2026, 12, 16, 14, 0, 0, DateTimeKind.Utc) - new DateTime(1970, 1, 1, 0, 0, 0, DateTimeKind.Utc)).TotalSeconds;
        Assert.Equal("today", Present.Bucket(tenPm + 90 * 60, tenPm, hk));
        Assert.Equal("1 小时", Present.FormatRemaining(tenPm + 90 * 60, tenPm));
        Assert.Equal("week", Present.Bucket(tenPm + 3 * H, tenPm, hk));
        Assert.Equal("later", Present.Bucket(tenPm + 8 * D, tenPm, hk));
        Assert.Equal("overdue", Present.Bucket(tenPm - H, tenPm, hk));
    }

    [Fact]
    public void SortAndGroup()
    {
        var items = new List<Item>
        {
            new Item { Id = "a", Course = "X", DueAt = Now + 9 * D, Status = "not_submitted" },
            new Item { Id = "b", Course = "Y", DueAt = Now + 1 * D, Status = "submitted" },
            new Item { Id = "c", Course = "Y", DueAt = Now + 2 * D, Status = "unknown" },
            new Item { Id = "d", Course = "Z", DueAt = Now + 1 * D, Status = "submitted" },
        };
        Assert.Equal(new[] { "c", "a", "b", "d" }, Present.SortItems(items).Select(i => i.Id));
        Assert.Equal(new[] { "Y", "X", "Z" }, Present.GroupByCourse(items).Select(g => g.Course));
        Assert.Equal(new[] { "c", "b" }, Present.GroupByCourse(items)[0].Items.Select(i => i.Id));
    }

    [Fact]
    public void ItemsWithoutADueDateSortAfterDatedOnes()
    {
        var items = new List<Item>
        {
            new Item { Id = "n", Course = "X", DueAt = null, Status = "not_submitted" },
            new Item { Id = "a", Course = "X", DueAt = Now + D, Status = "not_submitted" },
        };
        Assert.Equal(new[] { "a", "n" }, Present.SortItems(items).Select(i => i.Id));
    }

    [Fact]
    public void TimeGroupsKeepItemsWithoutADueDateInTheirOwnLastGroup()
    {
        var items = new List<Item>
        {
            new Item { Id = "n1", Course = "X", DueAt = null, Status = "unknown" },
            new Item { Id = "w", Course = "X", DueAt = Now + 3 * D, Status = "not_submitted" },
            new Item { Id = "n2", Course = "Y", DueAt = null, Status = "not_submitted" },
            new Item { Id = "o", Course = "Y", DueAt = Now - H, Status = "not_submitted" },
        };
        var groups = Present.GroupByTime(items, Now, 480);
        Assert.Equal(new[] { "overdue", "week", "none" }, groups.Select(g => g.Code));
        Assert.Equal(new[] { "n2", "n1" }.OrderBy(x => x), groups.Last().Items.Select(i => i.Id).OrderBy(x => x));
        Assert.Equal(4, groups.Sum(g => g.Items.Count));
    }

    [Fact]
    public void OnlyUndatedItemsStillMakeAGroup()
    {
        var items = new List<Item> { new Item { Id = "n", Course = "X", DueAt = null, Status = "unknown" } };
        var groups = Present.GroupByTime(items, Now, 480);
        Assert.Single(groups);
        Assert.Equal("none", groups[0].Code);
        Assert.Empty(Present.GroupByTime(new List<Item>(), Now, 480));
    }
}
