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

        public static string FormatRemaining(long dueAt, long now)
        {
            var diff = dueAt - now;
            var abs = Math.Abs(diff);
            if (diff < 0)
            {
                if (abs < Hour) return "已过期 " + abs / Min + " 分钟";
                if (abs < Day) return "已过期 " + abs / Hour + " 小时";
                return "已过期 " + abs / Day + " 天";
            }
            if (diff < Hour) return diff / Min + " 分钟";
            if (diff < Day) return diff / Hour + " 小时";
            var days = diff / Day;
            var hours = diff % Day / Hour;
            return diff < 3 * Day && hours > 0 ? days + " 天 " + hours + " 时" : days + " 天";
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

        public static string Bucket(long dueAt, long now, int tzOffsetMinutes)
        {
            if (dueAt < now) return "已过期";
            if (LocalDay(dueAt, tzOffsetMinutes) == LocalDay(now, tzOffsetMinutes)) return "今天";
            if (dueAt - now <= 7 * Day) return "本周";
            return "之后";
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
