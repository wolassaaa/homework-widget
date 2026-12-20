using System;
using System.Collections.Generic;
using System.Linq;
using System.Threading.Tasks;

namespace HomeworkWidget.Core
{
    public static class Collector
    {
        /// <summary>At most this many Moodle requests in flight; MoodleClient still spaces their starts.</summary>
        public const int MaxConcurrent = 4;
        private const long Day = 86400;
        private const long PastWindow = 7 * Day;
        private const long FutureWindow = 30 * Day;
        private static readonly HashSet<string> AssessModules = new HashSet<string> { "assign", "quiz", "turnitintooltwo", "lesson", "workshop", "choice", "feedback", "h5pactivity" };
        private static readonly HashSet<string> DueLabels = new HashSet<string> { "due", "due date", "closes", "close", "closing date", "截止日期", "截止时间", "到期日" };

        private static long? ValidTimestamp(object value) => J.Long(value) is long t && t > 0 ? t : (long?)null;

        public static long? ModuleDue(object module)
        {
            var found = new HashSet<long>();
            foreach (var entry in J.Arr(J.Get(module, "dates")))
            {
                var label = (J.Str(J.Get(entry, "label")) ?? "").Trim().TrimEnd(':', '：').Trim().ToLowerInvariant();
                if (DueLabels.Contains(label) && ValidTimestamp(J.Get(entry, "timestamp")) is long ts) found.Add(ts);
            }
            return found.Count == 1 ? found.First() : (long?)null;
        }

        private static async Task<T[]> InParallel<T>(IEnumerable<Func<Task<T>>> jobs)
        {
            var gate = new System.Threading.SemaphoreSlim(MaxConcurrent);
            return await Task.WhenAll(jobs.Select(async job =>
            {
                await gate.WaitAsync().ConfigureAwait(false);
                try { return await job().ConfigureAwait(false); }
                finally { gate.Release(); }
            })).ConfigureAwait(false);
        }

        public static async Task<Snapshot> Collect(IMoodleCaller client, string siteUrl, long now, IEnumerable<string> keywords)
        {
            var site = siteUrl.TrimEnd('/');
            var kw = (keywords ?? Classify.DefaultExamKeywords).ToList();
            var errors = new List<string>();
            var errorDetails = new Dictionary<string, string>();

            void RecordError(string label, string code)
            {
                errors.Add(label);
                errorDetails[label] = code;
            }

            async Task<object> Read(string fn, IDictionary<string, object> p, string label)
            {
                var (body, errorCode) = await TryRead(fn, p).ConfigureAwait(false);
                if (errorCode != null) RecordError(label, errorCode);
                return body;
            }

            // Run side by side; the caller records failures afterwards, in order, so errors read the same as one by one.
            async Task<(object body, string errorCode)> TryRead(string fn, IDictionary<string, object> p)
            {
                try { return (await client.Call(fn, p).ConfigureAwait(false), null); }
                catch (TokenInvalidException) { throw; }
                catch (MoodleException me) { return (null, string.IsNullOrEmpty(me.Code) ? "moodle_error" : me.Code); }
                catch (Exception ex) { return (null, ex.GetType().Name); }
            }

            var info = await client.Call("core_webservice_get_site_info").ConfigureAwait(false);
            var courses = await client.Call("core_enrol_get_users_courses", new Dictionary<string, object> { ["userid"] = J.Get(info, "userid") }).ConfigureAwait(false);
            var courseById = new Dictionary<long, object>();
            foreach (var c in J.Arr(courses)) if (J.Long(J.Get(c, "id")) is long id) courseById[id] = c;
            var courseIds = courseById.Keys.ToList();

            var records = new Dictionary<string, Item>();
            var order = new List<string>();
            var instanceOf = new Dictionary<string, long>();
            var cmidOfInstance = new Dictionary<string, long>();

            void Put(string modname, long cmid, string title, long? courseId, long? dueAt, string url)
            {
                var id = modname + ":" + cmid;
                if (records.TryGetValue(id, out var existing))
                {
                    if (existing.DueAt == null && dueAt != null) existing.DueAt = dueAt;
                    return;
                }
                object course = null;
                if (courseId is long cid) courseById.TryGetValue(cid, out course);
                records[id] = new Item
                {
                    Id = id, Modname = modname, Kind = Classify.Kind(modname, title, kw), Title = title ?? "",
                    Course = J.Str(J.Get(course, "shortname")) ?? "", CourseName = J.Str(J.Get(course, "fullname")) ?? "",
                    DueAt = dueAt, Status = "unknown",
                    Url = url != null && url.StartsWith(site + "/", StringComparison.Ordinal) ? url : site + "/mod/" + modname + "/view.php?id=" + cmid,
                };
                order.Add(id);
            }

            var assigns = await Read("mod_assign_get_assignments", new Dictionary<string, object> { ["courseids"] = courseIds }, "assignments").ConfigureAwait(false);
            foreach (var course in J.Arr(J.Get(assigns, "courses")))
            foreach (var a in J.Arr(J.Get(course, "assignments")))
            {
                if (!(J.Long(J.Get(a, "cmid")) is long cmid)) continue;
                Put("assign", cmid, J.Str(J.Get(a, "name")), J.Long(J.Get(a, "course")) ?? J.Long(J.Get(course, "id")), ValidTimestamp(J.Get(a, "duedate")), null);
                if (J.Long(J.Get(a, "id")) is long inst) { instanceOf["assign:" + cmid] = inst; cmidOfInstance["assign:" + inst] = cmid; }
            }

            var quizzes = await Read("mod_quiz_get_quizzes_by_courses", new Dictionary<string, object> { ["courseids"] = courseIds }, "quizzes").ConfigureAwait(false);
            foreach (var q in J.Arr(J.Get(quizzes, "quizzes")))
            {
                if (!(J.Long(J.Get(q, "coursemodule")) is long cmid)) continue;
                Put("quiz", cmid, J.Str(J.Get(q, "name")), J.Long(J.Get(q, "course")), ValidTimestamp(J.Get(q, "timeclose")), null);
                if (J.Long(J.Get(q, "id")) is long inst) { instanceOf["quiz:" + cmid] = inst; cmidOfInstance["quiz:" + inst] = cmid; }
            }

            var contents = await InParallel(courseIds.Select(courseId => (Func<Task<(object body, string errorCode)>>)(() =>
                TryRead("core_course_get_contents", new Dictionary<string, object> { ["courseid"] = courseId })))).ConfigureAwait(false);
            for (var ci = 0; ci < courseIds.Count; ci++)
            {
                var courseId = courseIds[ci];
                if (contents[ci].errorCode != null) RecordError("contents:" + courseId, contents[ci].errorCode);
                var sections = contents[ci].body;
                foreach (var section in J.Arr(sections))
                foreach (var m in J.Arr(J.Get(section, "modules")))
                {
                    var modname = J.Str(J.Get(m, "modname"));
                    var name = J.Str(J.Get(m, "name"));
                    if (modname == null || !AssessModules.Contains(modname) || name == null || !(J.Long(J.Get(m, "id")) is long cmid)) continue;
                    Put(modname, cmid, name, courseId, ModuleDue(m), J.Str(J.Get(m, "url")));
                    if (J.Long(J.Get(m, "instance")) is long inst)
                    {
                        cmidOfInstance[modname + ":" + inst] = cmid;
                        if (!instanceOf.ContainsKey(modname + ":" + cmid)) instanceOf[modname + ":" + cmid] = inst;
                    }
                }
            }

            var events = await Read("core_calendar_get_action_events_by_timesort",
                new Dictionary<string, object> { ["timesortfrom"] = now - PastWindow, ["limitnum"] = 50 }, "events").ConfigureAwait(false);
            foreach (var ev in J.Arr(J.Get(events, "events")))
            {
                var key = J.Str(J.Get(ev, "modulename")) + ":" + J.Long(J.Get(ev, "instance"));
                if (cmidOfInstance.TryGetValue(key, out var cmid)
                    && records.TryGetValue(J.Str(J.Get(ev, "modulename")) + ":" + cmid, out var record)
                    && record.DueAt == null)
                    record.DueAt = ValidTimestamp(J.Get(ev, "timesort"));
            }

            var items = order.Select(id => records[id])
                .Where(r => r.DueAt == null || (r.DueAt >= now - PastWindow && r.DueAt <= now + FutureWindow)).ToList();
            var checkable = items.Where(i => instanceOf.ContainsKey(i.Id) && (i.Modname == "assign" || i.Modname == "quiz")).ToList();
            var statuses = await InParallel(checkable.Select(item => (Func<Task<(object body, string errorCode)>>)(() =>
            {
                var inst = instanceOf[item.Id];
                return item.Modname == "assign"
                    ? TryRead("mod_assign_get_submission_status", new Dictionary<string, object> { ["assignid"] = inst })
                    : TryRead("mod_quiz_get_user_attempts", new Dictionary<string, object> { ["quizid"] = inst, ["status"] = "all" });
            }))).ConfigureAwait(false);
            for (var si = 0; si < checkable.Count; si++)
            {
                var item = checkable[si];
                if (statuses[si].errorCode != null) RecordError("status:" + item.Id, statuses[si].errorCode);
                item.Status = item.Modname == "assign" ? Classify.AssignStatus(statuses[si].body) : Classify.QuizStatus(statuses[si].body);
            }

            return new Snapshot
            {
                FetchedAt = now,
                Items = items.Where(i => !(i.Status == "submitted" && i.DueAt != null && i.DueAt < now)).ToList(),
                Errors = errors,
                ErrorDetails = errorDetails,
            };
        }
    }
}
