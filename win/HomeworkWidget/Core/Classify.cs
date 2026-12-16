using System.Collections.Generic;
using System.Linq;

namespace HomeworkWidget.Core
{
    public static class Classify
    {
        public static readonly string[] DefaultExamKeywords = { "exam", "midterm", "mid-term", "final", "test", "考试", "期中", "期末" };

        public static string Kind(string modname, string title, IEnumerable<string> keywords = null)
        {
            var name = (title ?? "").ToLowerInvariant();
            if ((keywords ?? DefaultExamKeywords).Any(k => !string.IsNullOrEmpty(k) && name.Contains(k.ToLowerInvariant()))) return "exam";
            return modname == "quiz" ? "quiz" : "assignment";
        }

        public static string AssignStatus(object response)
        {
            if (J.Obj(response) == null) return "unknown";
            var attempt = J.Get(response, "lastattempt");
            if (attempt == null) return "not_submitted";
            if (J.Obj(attempt) == null) return "unknown";
            var submission = J.Get(attempt, "submission");
            if (submission == null) return "not_submitted";
            if (J.Obj(submission) == null) return "unknown";
            switch ((J.Str(J.Get(submission, "status")) ?? "").ToLowerInvariant())
            {
                case "submitted": return "submitted";
                case "draft":
                case "new":
                case "reopened": return "not_submitted";
                default: return "unknown";
            }
        }

        public static string QuizStatus(object response)
        {
            if (J.Obj(response) == null) return "unknown";
            var attempts = J.Get(response, "attempts");
            if (!(attempts is object[] list)) return "unknown";
            if (list.Length == 0) return "not_submitted";
            var states = new HashSet<string>(list.Select(a => J.Str(J.Get(a, "state"))).Where(s => s != null));
            if (states.Contains("finished")) return "submitted";
            if (states.Contains("inprogress") || states.Contains("overdue")) return "not_submitted";
            return "unknown";
        }
    }
}
