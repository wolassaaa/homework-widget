using System;
using System.Linq;
using System.Reflection;
using System.Text.RegularExpressions;
using HomeworkWidget.Core;
using Xunit;

public class StringsTests
{
    private const long H = 3600, D = 86400, Now = 1765872000;

    [Theory]
    [InlineData("zh-CN", true)]
    [InlineData("zh-HK", true)]
    [InlineData("zh-Hant-TW", true)]
    [InlineData("ZH", true)]
    [InlineData("en-US", false)]
    [InlineData("en-HK", false)]
    [InlineData("ja-JP", false)]
    [InlineData("", false)]
    [InlineData(null, false)]
    public void ChineseOnlyWhenTheSystemLanguageIsChinese(string culture, bool chinese)
    {
        Assert.Same(chinese ? Strings.Chinese : Strings.English, Strings.For(culture));
    }

    [Fact]
    public void EnglishRemainingText()
    {
        var en = Strings.English;
        Assert.Equal("45 min", Present.FormatRemaining(Now + 45 * 60, Now, en));
        Assert.Equal("5 h", Present.FormatRemaining(Now + 5 * H, Now, en));
        Assert.Equal("1 d 6 h", Present.FormatRemaining(Now + D + 6 * H, Now, en));
        Assert.Equal("4 d", Present.FormatRemaining(Now + 4 * D + 3 * H, Now, en));
        Assert.Equal("2 h overdue", Present.FormatRemaining(Now - 2 * H, Now, en));
        Assert.Equal("3 d overdue", Present.FormatRemaining(Now - 3 * D, Now, en));
        Assert.Equal("10 min overdue", Present.FormatRemaining(Now - 10 * 60, Now, en));
    }

    [Fact]
    public void BucketNamesInBothLanguages()
    {
        Assert.Equal(new[] { "已过期", "今天", "本周", "之后" }, Present.BucketOrder.Select(Strings.Chinese.Bucket));
        Assert.Equal(new[] { "Overdue", "Today", "This week", "Later" }, Present.BucketOrder.Select(Strings.English.Bucket));
        Assert.Equal("无截止时间", Strings.Chinese.Bucket("none"));
        Assert.Equal("No due date", Strings.English.Bucket("none"));
    }

    [Fact]
    public void CountsAndStatusesInEnglish()
    {
        var en = Strings.English;
        Assert.Equal("3 to hand in", en.LeftTitle(3));
        Assert.Equal("1 to hand in", en.LeftTitle(1));
        Assert.Equal("By course · 2 left", en.CoursesTitle(2));
        Assert.Equal("Quiz", en.Kind("quiz"));
        Assert.Equal("Assignment", en.Kind("something-new"));
        Assert.Equal("还剩 3 项未交", Strings.Chinese.LeftTitle(3));
        Assert.Equal("测验", Strings.Chinese.Kind("quiz"));
    }

    [Fact]
    public void EveryTextExistsInBothLanguagesAndEnglishHasNoChinese()
    {
        var cjk = new Regex(@"[\u4e00-\u9fff\u3000-\u303f\uff01-\uff5e]");
        foreach (var p in typeof(Strings).GetProperties(BindingFlags.Public | BindingFlags.Instance).Where(p => p.PropertyType == typeof(string)))
        {
            var zh = (string)p.GetValue(Strings.Chinese);
            var en = (string)p.GetValue(Strings.English);
            Assert.False(string.IsNullOrWhiteSpace(zh), p.Name + " zh");
            Assert.False(string.IsNullOrWhiteSpace(en), p.Name + " en");
            Assert.False(cjk.IsMatch(en), p.Name + ": " + en);
        }
        Assert.False(cjk.IsMatch(Strings.English.Banner(1765872000)));
        Assert.False(cjk.IsMatch(Strings.English.TokenLog(1765872000, null, null)));
    }
}
