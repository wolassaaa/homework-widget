using System.Collections.Generic;

namespace HomeworkWidget.Core
{
    public class Item
    {
        public string Id { get; set; }
        public string Modname { get; set; }
        public string Kind { get; set; }
        public string Title { get; set; }
        public string Course { get; set; }
        public string CourseName { get; set; }
        public long? DueAt { get; set; }
        public string Status { get; set; }
        public string Url { get; set; }
        public double? WeightPercent { get; set; }
        public string GradeCategory { get; set; }
    }

    public class GradeRecord
    {
        public string Id { get; set; }
        public string Course { get; set; }
        public string CourseName { get; set; }
        public string Title { get; set; }
        public string Category { get; set; }
        public double? Score { get; set; }
        public double MaxScore { get; set; } = 100.0;
        public double? WeightPercent { get; set; }
        public long? GradedAt { get; set; }
        public string Feedback { get; set; }
        public string LetterGrade { get; set; }
        public double? ClassAveragePercent { get; set; }
        public double? ContributionPercent { get; set; }

        public double? Percent
        {
            get
            {
                if (!Score.HasValue || MaxScore <= 0.0) return null;
                var pct = Score.Value / MaxScore * 100.0;
                if (pct < 0.0) return 0.0;
                if (pct > 100.0) return 100.0;
                return pct;
            }
        }
    }

    public class CourseAnnouncement
    {
        public string Id { get; set; }
        public string Course { get; set; }
        public string CourseName { get; set; }
        public string Title { get; set; }
        public string Message { get; set; }
        public string Author { get; set; }
        public long PostedAt { get; set; }
        public string Url { get; set; }
    }

    public class CourseFile
    {
        public string Id { get; set; }
        public string Course { get; set; }
        public string CourseName { get; set; }
        public string SectionName { get; set; }
        public string ModuleName { get; set; }
        public string FileName { get; set; }
        public string FileUrl { get; set; }
        public long FileSize { get; set; }
        public long TimeModified { get; set; }
    }

    public class Snapshot
    {
        public long FetchedAt { get; set; }
        public List<Item> Items { get; set; } = new List<Item>();
        public List<string> Errors { get; set; } = new List<string>();
        public Dictionary<string, string> ErrorDetails { get; set; } = new Dictionary<string, string>();
        public List<GradeRecord> Grades { get; set; } = new List<GradeRecord>();
        public List<CourseAnnouncement> Announcements { get; set; } = new List<CourseAnnouncement>();
        public Dictionary<string, string> CourseOfficialGrades { get; set; } = new Dictionary<string, string>();
        public List<CourseFile> Files { get; set; } = new List<CourseFile>();
    }
}
