using System.Collections.Generic;
using System.Linq;
using System.Text;

namespace HomeworkWidget.Core
{
    public class PermissionGroup
    {
        public string Id { get; set; }
        public List<string> ReadOnlyFunctions { get; set; } = new List<string>();
        public List<string> UsedByApp { get; set; } = new List<string>();
    }

    public class PermissionReport
    {
        public string SiteName { get; set; }
        public int TotalFunctions { get; set; }
        public int ReadOnlyTotal { get; set; }
        public List<PermissionGroup> Groups { get; set; } = new List<PermissionGroup>();

        public string ToSummaryText()
        {
            var sb = new StringBuilder();
            sb.AppendLine("Moodle Site: " + SiteName);
            sb.AppendLine($"Total functions: {TotalFunctions} (read-only: {ReadOnlyTotal})");
            foreach (var g in Groups)
            {
                if (g.ReadOnlyFunctions.Count == 0) continue;
                sb.AppendLine($"\n[{g.Id}] ({g.ReadOnlyFunctions.Count} read-only, {g.UsedByApp.Count} used)");
                foreach (var fn in g.ReadOnlyFunctions)
                    sb.AppendLine((g.UsedByApp.Contains(fn) ? "  * " : "  - ") + fn);
            }
            return sb.ToString().Trim();
        }
    }

    public static class MoodlePermissions
    {
        private static readonly string[] ReadPatterns = { "_get_", "_view_", "_search_", "_list_", "_fetch_", "_check_", "_can_" };

        public static bool IsReadOnly(string name)
        {
            var lower = (name ?? "").ToLowerInvariant();
            return ReadPatterns.Any(p => lower.Contains(p));
        }

        private static string GroupOf(string fn)
        {
            if (fn.StartsWith("gradereport_") || fn.StartsWith("core_grades_")) return "grades";
            if (fn.StartsWith("mod_assign_") || fn.StartsWith("mod_quiz_") || fn.StartsWith("mod_workshop_") ||
                fn.StartsWith("mod_lesson_") || fn.StartsWith("mod_turnitin")) return "assessments";
            if (fn.StartsWith("core_course_") || fn.StartsWith("core_enrol_") || fn.StartsWith("core_completion_")) return "courses";
            if (fn.StartsWith("core_calendar_") || fn.StartsWith("mod_forum_") || fn.StartsWith("message_")) return "notices";
            return "other";
        }

        public static PermissionReport Parse(object siteInfo)
        {
            var siteName = J.Str(J.Get(siteInfo, "sitename"));
            if (string.IsNullOrWhiteSpace(siteName)) siteName = "Moodle";
            var all = J.Arr(J.Get(siteInfo, "functions"))
                .Select(f => (J.Str(J.Get(f, "name")) ?? "").Trim())
                .Where(n => n.Length > 0)
                .Distinct()
                .OrderBy(n => n)
                .ToList();
            var ro = all.Where(IsReadOnly).ToList();
            var order = new[] { "grades", "assessments", "courses", "notices", "other" };
            var grouped = ro.GroupBy(GroupOf).ToDictionary(g => g.Key, g => g.ToList());
            return new PermissionReport
            {
                SiteName = siteName,
                TotalFunctions = all.Count,
                ReadOnlyTotal = ro.Count,
                Groups = order.Select(id =>
                {
                    grouped.TryGetValue(id, out var fns);
                    fns = fns ?? new List<string>();
                    return new PermissionGroup
                    {
                        Id = id,
                        ReadOnlyFunctions = fns,
                        UsedByApp = fns.Where(f => MoodleClient.AllowedFunctions.Contains(f)).ToList(),
                    };
                }).ToList(),
            };
        }
    }
}
