using System;
using System.Collections.Generic;
using System.IO;
using System.Linq;
using System.Threading.Tasks;
using HomeworkWidget.Core;

/// <summary>Serves the shared fixtures.json (times stored relative to NOW) as a Moodle caller.</summary>
public class FakeCaller : IMoodleCaller
{
    public const long Now = 1765872000;
    public const long H = 3600, D = 86400;
    public const string Site = "https://buelearning.hkbu.edu.hk";
    private static readonly HashSet<string> TimeKeys = new HashSet<string> { "duedate", "timeclose", "timestamp", "timesort", "timemodified" };

    public readonly Dictionary<string, Func<IDictionary<string, object>, object>> Overrides = new Dictionary<string, Func<IDictionary<string, object>, object>>();
    private readonly IDictionary<string, object> _fix;

    public FakeCaller(long now = Now)
    {
        var path = Path.Combine(AppDomain.CurrentDomain.BaseDirectory, "fixtures.json");
        _fix = J.Obj(Absolute(J.Parse(File.ReadAllText(path)), now));
    }

    private static object Absolute(object value, long now)
    {
        if (J.Obj(value) is IDictionary<string, object> obj)
        {
            foreach (var key in obj.Keys.ToList())
                obj[key] = TimeKeys.Contains(key) && J.Long(obj[key]) is long rel ? now + rel : Absolute(obj[key], now);
            return obj;
        }
        if (value is object[] arr) { for (var i = 0; i < arr.Length; i++) arr[i] = Absolute(arr[i], now); return arr; }
        return value;
    }

    public object Fixture(string fn, IDictionary<string, object> p = null)
    {
        if (!_fix.TryGetValue(fn, out var value)) throw new MoodleException(fn, "not_in_fixture");
        var byParam = J.Str(J.Get(value, "byParam"));
        if (byParam == null) return value;
        var key = p != null && p.TryGetValue(byParam, out var v) ? Convert.ToString(v) : null;
        var values = J.Obj(J.Get(value, "values"));
        if (key == null || !values.TryGetValue(key, out var found)) throw new MoodleException(fn, "not_in_fixture");
        return found;
    }

    public Task<object> Call(string fn, IDictionary<string, object> parameters = null)
    {
        try
        {
            return Task.FromResult(Overrides.TryGetValue(fn, out var o) ? o(parameters) : Fixture(fn, parameters));
        }
        catch (Exception e)
        {
            var tcs = new TaskCompletionSource<object>();
            tcs.SetException(e);
            return tcs.Task;
        }
    }
}
