using System;
using System.Collections;
using System.Collections.Generic;
using System.Globalization;
using System.Threading.Tasks;

namespace HomeworkWidget.Core
{
    public class MoodleException : Exception
    {
        public MoodleException(string fn, string code) : base(fn + " failed: " + code) { Fn = fn; Code = code; }
        public string Fn { get; }
        public string Code { get; }
    }

    public class TokenInvalidException : MoodleException
    {
        public TokenInvalidException(string fn = "moodle") : base(fn, "invalidtoken") { }
    }

    public class NotAllowedException : Exception
    {
        public NotAllowedException(string fn) : base("Moodle function not allowed: " + fn) { }
    }

    public interface IMoodleCaller
    {
        Task<object> Call(string fn, IDictionary<string, object> parameters = null);
    }

    public class MoodleClient : IMoodleCaller
    {
        public static readonly HashSet<string> AllowedFunctions = new HashSet<string>
        {
            "core_webservice_get_site_info", "core_enrol_get_users_courses", "core_course_get_contents",
            "core_completion_get_activities_completion_status",
            "core_calendar_get_action_events_by_timesort", "mod_assign_get_assignments", "mod_quiz_get_quizzes_by_courses",
            "mod_assign_get_submission_status", "mod_quiz_get_user_attempts", "gradereport_user_get_grade_items",
            "gradereport_overview_get_course_grades", "mod_forum_get_forums_by_courses", "mod_forum_get_forum_discussions",
        };
        private const int MinIntervalMs = 150;

        private readonly string _endpoint;
        private readonly string _token;
        private readonly Func<string, IDictionary<string, string>, Task<object>> _post;
        private readonly Func<int, Task> _sleep;
        private readonly Func<long> _nowMs;
        private long? _next;
        private readonly object _gate = new object();

        public MoodleClient(string siteUrl, string token, Func<string, IDictionary<string, string>, Task<object>> post, Func<int, Task> sleep, Func<long> nowMs)
        {
            _endpoint = siteUrl.TrimEnd('/') + "/webservice/rest/server.php";
            _token = token; _post = post; _sleep = sleep; _nowMs = nowMs;
        }

        public async Task<object> Call(string fn, IDictionary<string, object> parameters = null)
        {
            if (!AllowedFunctions.Contains(fn)) throw new NotAllowedException(fn);
            long wait;
            lock (_gate)
            {
                // Each call books its start time, so calls made at once still go out MinIntervalMs apart.
                var now = _nowMs();
                var start = _next.HasValue ? Math.Max(now, _next.Value) : now;
                _next = start + MinIntervalMs;
                wait = start - now;
            }
            if (wait > 0) await _sleep((int)wait).ConfigureAwait(false);
            var form = new Dictionary<string, string> { ["wstoken"] = _token, ["wsfunction"] = fn, ["moodlewsrestformat"] = "json" };
            if (parameters != null) foreach (var kv in parameters) Flatten(kv.Key, kv.Value, form);
            object body;
            try
            {
                body = await _post(_endpoint, form).ConfigureAwait(false);
            }
            catch (Exception)
            {
                throw new MoodleException(fn, "network"); // never chain: the inner error may echo the token
            }
            var exception = J.Get(body, "exception");
            if (exception != null)
            {
                var code = J.Str(J.Get(body, "errorcode")) ?? "unknown_error";
                if (code == "invalidtoken") throw new TokenInvalidException(fn);
                throw new MoodleException(fn, code);
            }
            return body;
        }

        private static void Flatten(string prefix, object value, IDictionary<string, string> form)
        {
            switch (value)
            {
                case null: return;
                case string s: form[prefix] = s; return;
                case bool b: form[prefix] = b ? "1" : "0"; return;
                case IDictionary<string, object> obj:
                    foreach (var kv in obj) Flatten(prefix + "[" + kv.Key + "]", kv.Value, form);
                    return;
                case IEnumerable list:
                    var i = 0;
                    foreach (var item in list) Flatten(prefix + "[" + i++ + "]", item, form);
                    return;
                case IFormattable f: form[prefix] = f.ToString(null, CultureInfo.InvariantCulture); return;
                default: form[prefix] = value.ToString(); return;
            }
        }
    }
}
