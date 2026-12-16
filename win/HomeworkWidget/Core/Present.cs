using System;
using System.Collections.Generic;
using System.Linq;

namespace HomeworkWidget.Core
{
    public class CourseGroup
    {
        public string Course { get; set; }
        public string CourseName { get; set; }
        public List<Item> Items { get; set; } = new List<Item>();
    }

    public static class Present
    {
        private const long Min = 60, Hour = 3600, Day = 86400;

        public static string FormatRemaining(long dueAt, long now, Strings text = null)
        {
            var t = text ?? Strings.Chinese;
            var diff = dueAt - now;
            var abs = Math.Abs(diff);
            if (diff < 0)
            {
                if (abs < Hour) return t.Overdue(t.Minutes(abs / Min));
                if (abs < Day) return t.Overdue(t.Hours(abs / Hour));
                return t.Overdue(t.Days(abs / Day));
            }
            if (diff < Hour) return t.Minutes(diff / Min);
            if (diff < Day) return t.Hours(diff / Hour);
            var days = diff / Day;
            var hours = diff % Day / Hour;
            return diff < 3 * Day && hours > 0 ? t.DaysHours(days, hours) : t.Days(days);
        }

        public static bool IsPending(Item item) => item.Status != "submitted";

        public static string Urgency(Item item, long now)
        {
            if (!IsPending(item)) return "done";
            if (item.DueAt == null) return "normal";
            var diff = item.DueAt.Value - now;
            if (diff < Day) return "red";
            if (diff < 3 * Day) return "amber";
            return "normal";
        }

        private static long LocalDay(long t, int tzOffsetMinutes)
        {
            var shifted = t + tzOffsetMinutes * Min;
            return shifted >= 0 ? shifted / Day : (shifted - Day + 1) / Day;
        }

        /// <summary>Group codes in display order; Strings.Bucket names them.</summary>
        public static readonly string[] BucketOrder = { "overdue", "today", "week", "later" };

        public static string Bucket(long dueAt, long now, int tzOffsetMinutes)
        {
            if (dueAt < now) return "overdue";
            if (LocalDay(dueAt, tzOffsetMinutes) == LocalDay(now, tzOffsetMinutes)) return "today";
            if (dueAt - now <= 7 * Day) return "week";
            return "later";
        }

        private static long DueKey(Item item) => item.DueAt ?? long.MaxValue;

        public static List<Item> SortItems(IEnumerable<Item> items) =>
            items.Select((item, index) => new { item, index })
                .OrderBy(x => IsPending(x.item) ? 0 : 1).ThenBy(x => DueKey(x.item)).ThenBy(x => x.index)
                .Select(x => x.item).ToList();

        public static List<CourseGroup> GroupByCourse(IEnumerable<Item> items)
        {
            var groups = new List<CourseGroup>();
            foreach (var item in SortItems(items))
            {
                var group = groups.FirstOrDefault(g => g.Course == item.Course);
                if (group == null) groups.Add(group = new CourseGroup { Course = item.Course, CourseName = item.CourseName });
                group.Items.Add(item);
            }
            return groups.Select((g, index) => new { g, index })
                .OrderBy(x => x.g.Items.Any(IsPending) ? 0 : 1)
                .ThenBy(x => x.g.Items.Any(IsPending) ? x.g.Items.Where(IsPending).Min(DueKey) : x.g.Items.Min(DueKey))
                .ThenBy(x => x.index)
                .Select(x => x.g).ToList();
        }
    }
}
