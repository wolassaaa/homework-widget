using System;
using System.IO;
using HomeworkWidget.App;

/// <summary>The shared fixtures with the constants the tests use.</summary>
public class FakeCaller : FixtureCaller
{
    public const long Now = 1765872000;
    public const long H = 3600, D = 86400;
    public const string Site = "https://buelearning.hkbu.edu.hk";

    public FakeCaller(long now = Now) : base(Path.Combine(AppDomain.CurrentDomain.BaseDirectory, "fixtures.json"), now) { }
}
