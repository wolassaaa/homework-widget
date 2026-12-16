using HomeworkWidget.Core;
using Xunit;

public class ClassifyTests
{
    [Fact]
    public void ExamKeywordWinsOverModname()
    {
        Assert.Equal("exam", Classify.Kind("quiz", "Midterm Exam"));
        Assert.Equal("exam", Classify.Kind("assign", "COMP3015 期末项目"));
        Assert.Equal("quiz", Classify.Kind("quiz", "Weekly quiz 4"));
        Assert.Equal("assignment", Classify.Kind("assign", "Essay draft"));
        Assert.Equal("exam", Classify.Kind("turnitintooltwo", "Final report"));
        Assert.Equal("assignment", Classify.Kind("workshop", "Peer review"));
    }

    [Fact]
    public void KeywordsAreCaseInsensitiveAndOverridable()
    {
        Assert.Equal("exam", Classify.Kind("assign", "MIDTERM"));
        Assert.Equal("assignment", Classify.Kind("assign", "Midterm", new[] { "quizzz" }));
        Assert.Contains("期中", Classify.DefaultExamKeywords);
    }

    [Fact]
    public void AssignStatusMapping()
    {
        Assert.Equal("submitted", Classify.AssignStatus(J.Parse("{\"lastattempt\":{\"submission\":{\"status\":\"submitted\"}}}")));
        foreach (var s in new[] { "draft", "new", "reopened" })
            Assert.Equal("not_submitted", Classify.AssignStatus(J.Parse("{\"lastattempt\":{\"submission\":{\"status\":\"" + s + "\"}}}")));
        Assert.Equal("not_submitted", Classify.AssignStatus(J.Parse("{\"lastattempt\":null}")));
        Assert.Equal("unknown", Classify.AssignStatus(J.Parse("{\"lastattempt\":{\"submission\":{\"status\":\"weird\"}}}")));
        Assert.Equal("unknown", Classify.AssignStatus(null));
    }

    [Fact]
    public void QuizStatusMapping()
    {
        Assert.Equal("submitted", Classify.QuizStatus(J.Parse("{\"attempts\":[{\"state\":\"finished\"}]}")));
        Assert.Equal("not_submitted", Classify.QuizStatus(J.Parse("{\"attempts\":[{\"state\":\"inprogress\"}]}")));
        Assert.Equal("not_submitted", Classify.QuizStatus(J.Parse("{\"attempts\":[]}")));
        Assert.Equal("unknown", Classify.QuizStatus(J.Parse("{}")));
        Assert.Equal("unknown", Classify.QuizStatus(null));
    }
}
