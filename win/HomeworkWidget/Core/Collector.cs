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
        private static readonly System.Text.RegularExpressions.Regex WeightNumberRegex = new System.Text.RegularExpressions.Regex(@"(\d+(?:\.\d+)?)");
        private static readonly System.Text.RegularExpressions.Regex HtmlTagRegex = new System.Text.RegularExpressions.Regex(@"<[^>]+>");

        public static string StripHtml(string raw)
        {
            if (string.IsNullOrWhiteSpace(raw)) return null;
            var s = System.Text.RegularExpressions.Regex.Replace(raw, @"(?i)<br\s*/?>", "\n");
            s = System.Text.RegularExpressions.Regex.Replace(s, @"(?i)</p>|</div>|</li>", "\n");
            s = HtmlTagRegex.Replace(s, "")
                .Replace("&nbsp;", " ").Replace("&amp;", "&").Replace("&lt;", "<")
                .Replace("&gt;", ">").Replace("&quot;", "\"").Replace("&#39;", "'");
            var lines = s.Split('\n').Select(l => System.Text.RegularExpressions.Regex.Replace(l, @"[ \t\u00A0]+", " ").Trim());
            var cleaned = System.Text.RegularExpressions.Regex.Replace(string.Join("\n", lines), @"\n{3,}", "\n\n").Trim();
            return cleaned.Length > 0 ? cleaned : null;
        }

        private static double? ParsePercentNumber(string raw)
        {
            if (string.IsNullOrWhiteSpace(raw)) return null;
            var m = WeightNumberRegex.Match(raw);
            if (!m.Success) return null;
            if (!double.TryParse(m.Groups[1].Value, System.Globalization.NumberStyles.Float, System.Globalization.CultureInfo.InvariantCulture, out var num)) return null;
            return num >= 0.0 && num <= 100.0 ? num : (double?)null;
        }

        private static double? ParseWeightPercent(object gradeItem)
        {
            var raw = J.Dbl(J.Get(gradeItem, "weightraw"));
            if (raw.HasValue && raw.Value > 0.0)
            {
                if (raw.Value <= 1.0) return raw.Value * 100.0;
                if (raw.Value <= 100.0) return raw.Value;
            }
            var parsed = ParsePercentNumber(J.Str(J.Get(gradeItem, "weightformatted")));
            return parsed.HasValue && parsed.Value > 0.0 ? parsed : (double?)null;
        }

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

            var collectedFiles = new List<CourseFile>();
            var contents = await InParallel(courseIds.Select(courseId => (Func<Task<(object body, string errorCode)>>)(() =>
                TryRead("core_course_get_contents", new Dictionary<string, object> { ["courseid"] = courseId })))).ConfigureAwait(false);
            for (var ci = 0; ci < courseIds.Count; ci++)
            {
                var courseId = courseIds[ci];
                if (contents[ci].errorCode != null) RecordError("contents:" + courseId, contents[ci].errorCode);
                var sections = contents[ci].body;
                courseById.TryGetValue(courseId, out var courseObj);
                var cShort = J.Str(J.Get(courseObj, "shortname")) ?? "";
                var cFull = J.Str(J.Get(courseObj, "fullname")) ?? "";
                foreach (var section in J.Arr(sections))
                {
                    var secName = (J.Str(J.Get(section, "name")) ?? "").Trim();
                    foreach (var m in J.Arr(J.Get(section, "modules")))
                    {
                        var modname = J.Str(J.Get(m, "modname"));
                        var name = J.Str(J.Get(m, "name"));
                        var cmidVal = J.Long(J.Get(m, "id"));

                        // Collect downloadable course files (PDF/PPT/DOC/etc.) from module contents[]
                        foreach (var f in J.Arr(J.Get(m, "contents")))
                        {
                            if (J.Str(J.Get(f, "type")) != "file") continue;
                            var fileUrl = J.Str(J.Get(f, "fileurl"));
                            var fileName = J.Str(J.Get(f, "filename"));
                            if (string.IsNullOrWhiteSpace(fileUrl) || string.IsNullOrWhiteSpace(fileName)) continue;
                            if (!fileUrl.StartsWith(site + "/", StringComparison.OrdinalIgnoreCase)) continue;
                            collectedFiles.Add(new CourseFile
                            {
                                Id = courseId + ":" + (cmidVal ?? 0) + ":" + fileName,
                                Course = cShort,
                                CourseName = cFull,
                                SectionName = secName,
                                ModuleName = name ?? "",
                                FileName = fileName,
                                FileUrl = fileUrl,
                                FileSize = J.Long(J.Get(f, "filesize")) ?? 0L,
                                TimeModified = J.Long(J.Get(f, "timemodified")) ?? 0L,
                            });
                        }

                        if (modname == null || !AssessModules.Contains(modname) || name == null || !(cmidVal is long cmid)) continue;
                        Put(modname, cmid, name, courseId, ModuleDue(m), J.Str(J.Get(m, "url")));
                        if (J.Long(J.Get(m, "instance")) is long inst)
                        {
                            cmidOfInstance[modname + ":" + inst] = cmid;
                            if (!instanceOf.ContainsKey(modname + ":" + cmid)) instanceOf[modname + ":" + cmid] = inst;
                        }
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

            // Read-only gradebook items: weights, categories, scores, feedback, class average, official contribution
            var userId = J.Long(J.Get(info, "userid"));
            var collectedGrades = new List<GradeRecord>();
            if (userId.HasValue && courseIds.Count > 0)
            {
                var gradeReports = await InParallel(courseIds.Select(cid => (Func<Task<(object body, string errorCode)>>)(() =>
                    TryRead("gradereport_user_get_grade_items", new Dictionary<string, object> { ["courseid"] = cid, ["userid"] = userId.Value })))).ConfigureAwait(false);
                for (var giIdx = 0; giIdx < courseIds.Count; giIdx++)
                {
                    var body = gradeReports[giIdx].body;
                    if (body == null) continue;
                    var cid = courseIds[giIdx];
                    courseById.TryGetValue(cid, out var cEl);
                    var cShort = J.Str(J.Get(cEl, "shortname")) ?? "";
                    var cFull = J.Str(J.Get(cEl, "fullname")) ?? "";
                    foreach (var ug in J.Arr(J.Get(body, "usergrades")))
                    {
                        var gradeItems = J.Arr(J.Get(ug, "gradeitems")).ToList();
                        var catNames = new Dictionary<long, string>();
                        foreach (var gi in gradeItems)
                        {
                            if (J.Str(J.Get(gi, "itemtype")) == "category")
                            {
                                var catId = J.Long(J.Get(gi, "iteminstance")) ?? J.Long(J.Get(gi, "categoryid"));
                                var catName = (J.Str(J.Get(gi, "itemname")) ?? "").Trim();
                                if (catId.HasValue && catName.Length > 0) catNames[catId.Value] = catName;
                            }
                        }
                        foreach (var gi in gradeItems)
                        {
                            var itemType = J.Str(J.Get(gi, "itemtype"));
                            if (itemType != "mod" && itemType != "manual") continue;
                            var weight = ParseWeightPercent(gi);
                            var catId = J.Long(J.Get(gi, "categoryid"));
                            string catName = null;
                            if (catId.HasValue) catNames.TryGetValue(catId.Value, out catName);
                            var rawScore = J.Dbl(J.Get(gi, "graderaw"));
                            var maxScore = J.Dbl(J.Get(gi, "grademax"));
                            var maxVal = maxScore.HasValue && maxScore.Value > 0.0 ? maxScore.Value : 100.0;
                            var gradedAt = ValidTimestamp(J.Get(gi, "gradedategraded"));
                            var title = (J.Str(J.Get(gi, "itemname")) ?? "").Trim();
                            var giId = J.Long(J.Get(gi, "id"));

                            if (itemType == "mod")
                            {
                                var mod = J.Str(J.Get(gi, "itemmodule"));
                                var cmid = J.Long(J.Get(gi, "cmid"));
                                if (!cmid.HasValue && mod != null && J.Long(J.Get(gi, "iteminstance")) is long instVal && cmidOfInstance.TryGetValue(mod + ":" + instVal, out var mapped))
                                    cmid = mapped;
                                if (mod != null && cmid.HasValue && records.TryGetValue(mod + ":" + cmid.Value, out var rec))
                                {
                                    if (weight.HasValue) rec.WeightPercent = weight;
                                    if (catName != null) rec.GradeCategory = catName;
                                }
                            }

                            if (rawScore.HasValue || weight.HasValue)
                            {
                                var avgPct = ParsePercentNumber(J.Str(J.Get(gi, "averageformatted")));
                                if (!avgPct.HasValue && J.Dbl(J.Get(gi, "average")) is double avgRaw && avgRaw <= maxVal)
                                    avgPct = Math.Max(0.0, Math.Min(100.0, avgRaw / maxVal * 100.0));
                                var letter = (J.Str(J.Get(gi, "lettergradeformatted")) ?? "").Trim();
                                collectedGrades.Add(new GradeRecord
                                {
                                    Id = giId.HasValue ? $"grade:{cid}:{giId.Value}" : $"grade:{cid}:{collectedGrades.Count}",
                                    Course = cShort, CourseName = cFull,
                                    Title = title.Length > 0 ? title : (catName ?? cShort),
                                    Category = catName, Score = rawScore, MaxScore = maxVal,
                                    WeightPercent = weight, GradedAt = gradedAt,
                                    Feedback = StripHtml(J.Str(J.Get(gi, "feedback"))),
                                    LetterGrade = letter.Length > 0 && letter != "-" ? letter : null,
                                    ClassAveragePercent = avgPct,
                                    ContributionPercent = ParsePercentNumber(J.Str(J.Get(gi, "contributiontocoursetotal"))),
                                });
                            }
                        }
                    }
                }
            }

            // Best-effort read-only official course total grades
            var officialGrades = new Dictionary<string, string>();
            if (userId.HasValue)
            {
                var (overviewEl, _) = await TryRead("gradereport_overview_get_course_grades", new Dictionary<string, object> { ["userid"] = userId.Value }).ConfigureAwait(false);
                foreach (var g in J.Arr(J.Get(overviewEl, "grades")))
                {
                    if (!(J.Long(J.Get(g, "courseid")) is long cid) || !courseById.TryGetValue(cid, out var cEl)) continue;
                    var cShort = J.Str(J.Get(cEl, "shortname"));
                    var gradeStr = (J.Str(J.Get(g, "grade")) ?? "").Trim();
                    if (!string.IsNullOrWhiteSpace(cShort) && gradeStr.Length > 0 && gradeStr != "-")
                        officialGrades[cShort] = gradeStr;
                }
            }

            // Best-effort read-only course announcements (news forums)
            var announcements = new List<CourseAnnouncement>();
            if (courseIds.Count > 0)
            {
                var (forumsEl, _) = await TryRead("mod_forum_get_forums_by_courses", new Dictionary<string, object> { ["courseids"] = courseIds }).ConfigureAwait(false);
                var newsForums = J.Arr(forumsEl).Where(f => J.Str(J.Get(f, "type")) == "news").ToList();
                var discRes = await InParallel(newsForums.Select(f => (Func<Task<(object body, string errorCode)>>)(() =>
                {
                    var fid = J.Long(J.Get(f, "id"));
                    return fid.HasValue
                        ? TryRead("mod_forum_get_forum_discussions", new Dictionary<string, object> { ["forumid"] = fid.Value, ["perpage"] = 3 })
                        : Task.FromResult<(object, string)>((null, null));
                }))).ConfigureAwait(false);
                var cutoff = now - 30 * Day;
                for (var fi = 0; fi < newsForums.Count; fi++)
                {
                    var cid = J.Long(J.Get(newsForums[fi], "course"));
                    object cEl = null;
                    if (cid.HasValue) courseById.TryGetValue(cid.Value, out cEl);
                    var cShort = J.Str(J.Get(cEl, "shortname")) ?? "";
                    var cFull = J.Str(J.Get(cEl, "fullname")) ?? "";
                    foreach (var d in J.Arr(J.Get(discRes[fi].body, "discussions")))
                    {
                        var posted = ValidTimestamp(J.Get(d, "timemodified")) ?? ValidTimestamp(J.Get(d, "created"));
                        if (!posted.HasValue || posted.Value < cutoff) continue;
                        var did = J.Long(J.Get(d, "discussion")) ?? J.Long(J.Get(d, "id"));
                        if (!did.HasValue) continue;
                        var subj = (J.Str(J.Get(d, "subject")) ?? J.Str(J.Get(d, "name")) ?? "").Trim();
                        if (subj.Length == 0) continue;
                        announcements.Add(new CourseAnnouncement
                        {
                            Id = "ann:" + did.Value,
                            Course = cShort, CourseName = cFull, Title = subj,
                            Message = StripHtml(J.Str(J.Get(d, "message"))) ?? "",
                            Author = (J.Str(J.Get(d, "userfullname")) ?? "").Trim(),
                            PostedAt = posted.Value,
                            Url = site + "/mod/forum/discuss.php?d=" + did.Value,
                        });
                    }
                }
            }

            // Best-effort read-only activity completion status to resolve "unknown" items
            if (userId.HasValue && courseIds.Count > 0 && items.Any(i => i.Status == "unknown"))
            {
                var compRes = await InParallel(courseIds.Select(cid => (Func<Task<(object body, string errorCode)>>)(() =>
                    TryRead("core_completion_get_activities_completion_status", new Dictionary<string, object> { ["courseid"] = cid, ["userid"] = userId.Value })))).ConfigureAwait(false);
                var doneCmids = new HashSet<long>();
                foreach (var (body, _) in compRes)
                {
                    foreach (var st in J.Arr(J.Get(body, "statuses")))
                    {
                        var state = J.Long(J.Get(st, "state"));
                        if ((state == 1L || state == 2L) && J.Long(J.Get(st, "cmid")) is long cmidDone)
                            doneCmids.Add(cmidDone);
                    }
                }
                if (doneCmids.Count > 0)
                {
                    foreach (var it in items)
                    {
                        if (it.Status == "unknown")
                        {
                            var sep = it.Id.IndexOf(':');
                            if (sep >= 0 && long.TryParse(it.Id.Substring(sep + 1), out var cmidParsed) && doneCmids.Contains(cmidParsed))
                                it.Status = "submitted";
                        }
                    }
                }
            }

            return new Snapshot
            {
                FetchedAt = now,
                Items = items.Where(i => !(i.Status == "submitted" && i.DueAt != null && i.DueAt < now)).ToList(),
                Errors = errors,
                ErrorDetails = errorDetails,
                Grades = collectedGrades,
                Announcements = announcements.GroupBy(a => a.Id).Select(g => g.First()).OrderByDescending(a => a.PostedAt).Take(12).ToList(),
                CourseOfficialGrades = officialGrades,
                Files = collectedFiles.GroupBy(f => f.Id).Select(g => g.First()).ToList(),
            };
        }
    }
}
