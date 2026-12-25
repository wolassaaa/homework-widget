using System;
using System.Collections.Generic;
using System.Globalization;
using System.Linq;

namespace HomeworkWidget.Core
{
    public class GradeBand
    {
        public string Letter { get; set; }
        public double Gpa { get; set; }
        public GradeBand(string letter, double gpa) { Letter = letter; Gpa = gpa; }
    }

    public class WeightedItemImpact
    {
        public GradeRecord Record { get; set; }
        public double? Percent { get; set; }
        public double WeightPercent { get; set; }
        public double EarnedPoints { get; set; }
        public double LostPoints { get; set; }
        public double? DeltaFromCourseAvg { get; set; }
    }

    public class CourseGpaEstimate
    {
        public string Course { get; set; }
        public string CourseName { get; set; }
        public int GradedCount { get; set; }
        public int TotalCount { get; set; }
        public double GradedWeightPercent { get; set; }
        public double RemainingWeightPercent { get; set; }
        public double EarnedPoints { get; set; }
        public double LostPoints { get; set; }
        public double? NeededForAPercent { get; set; }
        public double? CurrentPercent { get; set; }
        public double? ProjectedPercent { get; set; }
        public string Letter { get; set; }
        public double? Gpa { get; set; }
        public double? OptimisticGpa { get; set; }
        public double? ConservativeGpa { get; set; }
        public List<WeightedItemImpact> Impacts { get; set; } = new List<WeightedItemImpact>();
    }

    public class GradeTrendPoint
    {
        public string Label { get; set; }
        public string Course { get; set; }
        public double Percent { get; set; }
        public double? WeightPercent { get; set; }
        public long? GradedAt { get; set; }
    }

    public class DeadlineLoadPoint
    {
        public int DayOffset { get; set; }
        public string DateLabel { get; set; }
        public int Count { get; set; }
        public bool HasExam { get; set; }
    }

    public class GpaSummary
    {
        public string ScaleCode { get; set; }
        public double AThreshold { get; set; }
        public double? EstimatedGpa { get; set; }
        public double? OptimisticGpa { get; set; }
        public double? ConservativeGpa { get; set; }
        public double? AveragePercent { get; set; }
        public string OverallLetter { get; set; } = "—";
        public int GradedItemCount { get; set; }
        public List<CourseGpaEstimate> Courses { get; set; } = new List<CourseGpaEstimate>();
        public List<GradeTrendPoint> Trend { get; set; } = new List<GradeTrendPoint>();
    }

    public static class GpaAnalytics
    {
        public const string ScaleHkbu85 = "hkbu_85";
        public const string ScaleHkbu90 = "hkbu_90";

        public static double ThresholdFor(string scaleCode) => scaleCode == ScaleHkbu90 ? 90.0 : 85.0;

        public static GradeBand LetterAndGpa(double percent, string scaleCode)
        {
            if (scaleCode == ScaleHkbu90)
            {
                if (percent >= 90.0) return new GradeBand("A", 4.00);
                if (percent >= 85.0) return new GradeBand("A-", 3.67);
                if (percent >= 80.0) return new GradeBand("B+", 3.33);
                if (percent >= 76.0) return new GradeBand("B", 3.00);
                if (percent >= 72.0) return new GradeBand("B-", 2.67);
                if (percent >= 68.0) return new GradeBand("C+", 2.33);
                if (percent >= 64.0) return new GradeBand("C", 2.00);
                if (percent >= 60.0) return new GradeBand("C-", 1.67);
                if (percent >= 50.0) return new GradeBand("D", 1.00);
                return new GradeBand("F", 0.00);
            }
            if (percent >= 85.0) return new GradeBand("A", 4.00);
            if (percent >= 80.0) return new GradeBand("A-", 3.67);
            if (percent >= 75.0) return new GradeBand("B+", 3.33);
            if (percent >= 70.0) return new GradeBand("B", 3.00);
            if (percent >= 65.0) return new GradeBand("B-", 2.67);
            if (percent >= 60.0) return new GradeBand("C+", 2.33);
            if (percent >= 55.0) return new GradeBand("C", 2.00);
            if (percent >= 50.0) return new GradeBand("C-", 1.67);
            if (percent >= 40.0) return new GradeBand("D", 1.00);
            return new GradeBand("F", 0.00);
        }

        public static GpaSummary Summarize(IEnumerable<GradeRecord> allGrades, string scaleCode, double? hypotheticalRemainingPercent = null)
        {
            var code = scaleCode == ScaleHkbu90 ? ScaleHkbu90 : ScaleHkbu85;
            var aThreshold = ThresholdFor(code);
            var list = (allGrades ?? Enumerable.Empty<GradeRecord>()).ToList();

            var courses = new List<CourseGpaEstimate>();
            foreach (var grp in list.GroupBy(g => !string.IsNullOrWhiteSpace(g.Course) ? g.Course : (g.CourseName ?? "Course")).OrderBy(g => g.Key))
            {
                var recs = grp.ToList();
                var graded = recs.Where(r => r.Percent.HasValue).ToList();
                var hasWeights = graded.Any(r => (r.WeightPercent ?? 0.0) > 0.0);
                double? currentPct = null;
                if (graded.Count > 0)
                {
                    if (hasWeights)
                    {
                        var wSum = graded.Sum(r => Math.Max(0.0, r.WeightPercent ?? 0.0));
                        currentPct = wSum > 0.0
                            ? graded.Sum(r => r.Percent.Value * Math.Max(0.0, r.WeightPercent ?? 0.0)) / wSum
                            : graded.Average(r => r.Percent.Value);
                    }
                    else currentPct = graded.Average(r => r.Percent.Value);
                }

                var gradedW = Math.Min(100.0, graded.Sum(r => Math.Max(0.0, r.WeightPercent ?? 0.0)));
                var remW = Math.Max(0.0, 100.0 - gradedW);
                var earned = Math.Min(100.0, graded.Sum(r => Math.Max(0.0, r.WeightPercent ?? 0.0) * r.Percent.Value / 100.0));
                var lost = Math.Max(0.0, gradedW - earned);
                double? neededForA = remW > 0.0 && gradedW > 0.0 ? (aThreshold - earned) / remW * 100.0 : (double?)null;

                double? projectedPct = currentPct;
                if (hypotheticalRemainingPercent.HasValue)
                {
                    if (remW > 0.0 && gradedW > 0.0 && currentPct.HasValue)
                        projectedPct = (currentPct.Value * gradedW + hypotheticalRemainingPercent.Value * remW) / 100.0;
                    else if (!currentPct.HasValue)
                        projectedPct = hypotheticalRemainingPercent.Value;
                }

                var baseBand = projectedPct.HasValue ? LetterAndGpa(projectedPct.Value, code) : null;
                var spread = remW > 0.0 ? 8.0 * (remW / 100.0) : 0.0;
                var optBand = projectedPct.HasValue ? LetterAndGpa(Math.Min(100.0, projectedPct.Value + spread), code) : null;
                var conBand = projectedPct.HasValue ? LetterAndGpa(Math.Max(0.0, projectedPct.Value - spread), code) : null;

                var impacts = recs.Select(r =>
                {
                    var w = Math.Max(0.0, r.WeightPercent ?? 0.0);
                    var p = r.Percent;
                    var e = p.HasValue ? w * p.Value / 100.0 : 0.0;
                    var l = p.HasValue ? Math.Max(0.0, w - e) : 0.0;
                    return new WeightedItemImpact
                    {
                        Record = r, Percent = p, WeightPercent = w, EarnedPoints = e, LostPoints = l,
                        DeltaFromCourseAvg = p.HasValue && currentPct.HasValue ? p.Value - currentPct.Value : (double?)null,
                    };
                }).OrderByDescending(i => i.Percent.HasValue).ThenByDescending(i => i.Percent ?? -1.0).ThenByDescending(i => i.WeightPercent).ToList();

                courses.Add(new CourseGpaEstimate
                {
                    Course = grp.Key,
                    CourseName = recs.FirstOrDefault(r => !string.IsNullOrWhiteSpace(r.CourseName))?.CourseName ?? grp.Key,
                    GradedCount = graded.Count, TotalCount = recs.Count,
                    GradedWeightPercent = gradedW, RemainingWeightPercent = remW,
                    EarnedPoints = earned, LostPoints = lost, NeededForAPercent = neededForA,
                    CurrentPercent = currentPct, ProjectedPercent = projectedPct,
                    Letter = baseBand?.Letter ?? "—",
                    Gpa = baseBand?.Gpa, OptimisticGpa = optBand?.Gpa, ConservativeGpa = conBand?.Gpa,
                    Impacts = impacts,
                });
            }

            var valid = courses.Where(c => c.Gpa.HasValue).ToList();
            double? estGpa = valid.Count > 0 ? valid.Average(c => c.Gpa.Value) : (double?)null;
            double? optGpa = valid.Count > 0 ? valid.Average(c => c.OptimisticGpa.Value) : (double?)null;
            double? conGpa = valid.Count > 0 ? valid.Average(c => c.ConservativeGpa.Value) : (double?)null;
            double? avgPct = valid.Count > 0 ? valid.Average(c => c.ProjectedPercent.Value) : (double?)null;

            var trend = list.Where(r => r.Percent.HasValue)
                .OrderBy(r => r.GradedAt ?? long.MaxValue).ThenBy(r => r.Id)
                .Select(r => new GradeTrendPoint
                {
                    Label = r.Title, Course = r.Course, Percent = r.Percent.Value,
                    WeightPercent = r.WeightPercent, GradedAt = r.GradedAt,
                }).ToList();

            return new GpaSummary
            {
                ScaleCode = code, AThreshold = aThreshold,
                EstimatedGpa = estGpa, OptimisticGpa = optGpa, ConservativeGpa = conGpa,
                AveragePercent = avgPct,
                OverallLetter = avgPct.HasValue ? LetterAndGpa(avgPct.Value, code).Letter : "—",
                GradedItemCount = trend.Count, Courses = courses, Trend = trend,
            };
        }

        public static List<DeadlineLoadPoint> DeadlineLoadSeries(IEnumerable<Item> items, long now, int days = 14)
        {
            var today = DateTimeOffset.FromUnixTimeSeconds(now).ToLocalTime().Date;
            var byDay = new Dictionary<int, List<Item>>();
            foreach (var item in (items ?? Enumerable.Empty<Item>()).Where(i => i.Status != "submitted" && i.Status != "hidden" && i.DueAt.HasValue))
            {
                var dueDate = DateTimeOffset.FromUnixTimeSeconds(item.DueAt.Value).ToLocalTime().Date;
                var offset = (int)(dueDate - today).TotalDays;
                if (offset >= 0 && offset < days)
                {
                    if (!byDay.TryGetValue(offset, out var bucket)) byDay[offset] = bucket = new List<Item>();
                    bucket.Add(item);
                }
            }
            var result = new List<DeadlineLoadPoint>();
            for (var d = 0; d < days; d++)
            {
                byDay.TryGetValue(d, out var dayItems);
                result.Add(new DeadlineLoadPoint
                {
                    DayOffset = d,
                    DateLabel = today.AddDays(d).ToString("M/d", CultureInfo.InvariantCulture),
                    Count = dayItems?.Count ?? 0,
                    HasExam = dayItems != null && dayItems.Any(i => i.Kind == "exam"),
                });
            }
            return result;
        }

        public static string FormatGpa(double? gpa) => gpa.HasValue ? gpa.Value.ToString("0.00", CultureInfo.InvariantCulture) : "—";
    }
}
