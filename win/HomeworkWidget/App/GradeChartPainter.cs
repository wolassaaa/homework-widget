using System;
using System.Collections.Generic;
using System.Drawing;
using System.Drawing.Drawing2D;
using System.Linq;
using System.Windows.Forms;
using HomeworkWidget.Core;

namespace HomeworkWidget.App
{
    /// <summary>GDI+ Material Design 3 charts for Windows (grade trend line & 14-day workload line).</summary>
    internal static class GradeChartPainter
    {
        public static void PaintGradeTrend(Graphics g, Rectangle rect, List<GradeTrendPoint> points, double aThreshold, Theme t, Font labelFont)
        {
            if (points == null || points.Count == 0 || rect.Width < 40 || rect.Height < 40) return;
            var padL = 14;
            var padR = 14;
            var padT = 20;
            var padB = 14;
            var w = rect.Width - padL - padR;
            var h = rect.Height - padT - padB;
            const double minY = 50.0, maxY = 100.0;

            float YFor(double pct)
            {
                var c = Math.Max(minY, Math.Min(maxY, pct));
                return rect.Top + padT + (float)(h * (1.0 - (c - minY) / (maxY - minY)));
            }

            g.SmoothingMode = SmoothingMode.AntiAlias;
            using (var gridPen = new Pen(t.Line, 1f))
            {
                foreach (var lvl in new[] { 60.0, 75.0, 100.0 })
                {
                    var gy = YFor(lvl);
                    g.DrawLine(gridPen, rect.Left + padL, gy, rect.Left + padL + w, gy);
                }
            }

            // Dashed A-threshold reference line
            using (var refPen = new Pen(Color.FromArgb(180, t.Green), 1.5f) { DashStyle = DashStyle.Dash })
            {
                var ay = YFor(aThreshold);
                g.DrawLine(refPen, rect.Left + padL, ay, rect.Left + padL + w, ay);
            }

            var coords = new PointF[points.Count];
            for (var i = 0; i < points.Count; i++)
            {
                var x = points.Count == 1 ? rect.Left + padL + w / 2f : rect.Left + padL + w * i / (float)(points.Count - 1);
                coords[i] = new PointF(x, YFor(points[i].Percent));
            }

            if (coords.Length >= 2)
            {
                using (var path = new GraphicsPath())
                {
                    path.StartFigure();
                    for (var i = 1; i < coords.Length; i++)
                    {
                        var midX = (coords[i - 1].X + coords[i].X) / 2f;
                        path.AddBezier(coords[i - 1], new PointF(midX, coords[i - 1].Y), new PointF(midX, coords[i].Y), coords[i]);
                    }
                    using (var fillPath = (GraphicsPath)path.Clone())
                    {
                        fillPath.AddLine(coords[coords.Length - 1], new PointF(coords[coords.Length - 1].X, rect.Top + padT + h));
                        fillPath.AddLine(new PointF(coords[coords.Length - 1].X, rect.Top + padT + h), new PointF(coords[0].X, rect.Top + padT + h));
                        fillPath.CloseFigure();
                        using (var brush = new LinearGradientBrush(
                            new RectangleF(rect.Left, rect.Top + padT, rect.Width, Math.Max(1, h)),
                            Color.FromArgb(72, t.Primary), Color.FromArgb(0, t.Primary), LinearGradientMode.Vertical))
                        {
                            g.FillPath(brush, fillPath);
                        }
                    }
                    using (var linePen = new Pen(t.Primary, 2.5f) { LineJoin = LineJoin.Round, StartCap = LineCap.Round, EndCap = LineCap.Round })
                    {
                        g.DrawPath(linePen, path);
                    }
                }
            }

            using (var outerBrush = new SolidBrush(t.Primary))
            using (var innerBrush = new SolidBrush(t.Card))
            {
                for (var i = 0; i < coords.Length; i++)
                {
                    g.FillEllipse(outerBrush, coords[i].X - 4.5f, coords[i].Y - 4.5f, 9f, 9f);
                    g.FillEllipse(innerBrush, coords[i].X - 2f, coords[i].Y - 2f, 4f, 4f);
                    var num = ((int)Math.Round(points[i].Percent)).ToString();
                    TextRenderer.DrawText(g, num, labelFont,
                        new Rectangle((int)coords[i].X - 18, (int)coords[i].Y - 18, 36, 15),
                        t.Primary, TextFormatFlags.HorizontalCenter | TextFormatFlags.NoPrefix);
                }
            }
            g.SmoothingMode = SmoothingMode.None;
        }

        public static void PaintWorkload(Graphics g, Rectangle rect, List<DeadlineLoadPoint> points, Theme t, Font labelFont)
        {
            if (points == null || points.Count < 2 || rect.Width < 40 || rect.Height < 36) return;
            var padL = 10;
            var padR = 10;
            var padT = 10;
            var padB = 18;
            var w = rect.Width - padL - padR;
            var h = rect.Height - padT - padB;
            var maxCount = Math.Max(2, points.Max(p => p.Count));

            float YFor(int c) => rect.Top + padT + h * (1f - c / (float)maxCount);

            g.SmoothingMode = SmoothingMode.AntiAlias;
            using (var gridPen = new Pen(t.Line, 1f))
            {
                g.DrawLine(gridPen, rect.Left + padL, rect.Top + padT + h, rect.Left + padL + w, rect.Top + padT + h);
                g.DrawLine(gridPen, rect.Left + padL, rect.Top + padT + h / 2f, rect.Left + padL + w, rect.Top + padT + h / 2f);
            }

            var coords = new PointF[points.Count];
            for (var i = 0; i < points.Count; i++)
                coords[i] = new PointF(rect.Left + padL + w * i / (float)(points.Count - 1), YFor(points[i].Count));

            using (var path = new GraphicsPath())
            {
                path.AddLines(coords);
                using (var fillPath = (GraphicsPath)path.Clone())
                {
                    fillPath.AddLine(coords[coords.Length - 1], new PointF(coords[coords.Length - 1].X, rect.Top + padT + h));
                    fillPath.AddLine(new PointF(coords[coords.Length - 1].X, rect.Top + padT + h), new PointF(coords[0].X, rect.Top + padT + h));
                    fillPath.CloseFigure();
                    using (var brush = new LinearGradientBrush(
                        new RectangleF(rect.Left, rect.Top + padT, rect.Width, Math.Max(1, h)),
                        Color.FromArgb(65, t.Amber), Color.FromArgb(0, t.Amber), LinearGradientMode.Vertical))
                    {
                        g.FillPath(brush, fillPath);
                    }
                }
                using (var linePen = new Pen(t.Amber, 2f) { LineJoin = LineJoin.Round })
                    g.DrawPath(linePen, path);
            }

            using (var amberB = new SolidBrush(t.Amber))
            using (var examB = new SolidBrush(t.Purple))
            {
                for (var i = 0; i < points.Count; i++)
                {
                    if (points[i].Count <= 0) continue;
                    var r = points[i].HasExam ? 4.5f : 3.5f;
                    g.FillEllipse(points[i].HasExam ? examB : amberB, coords[i].X - r, coords[i].Y - r, r * 2, r * 2);
                }
            }
            g.SmoothingMode = SmoothingMode.None;

            TextRenderer.DrawText(g, points[0].DateLabel, labelFont, new Rectangle(rect.Left + padL, rect.Bottom - 16, 48, 15), t.Muted, TextFormatFlags.Left | TextFormatFlags.NoPrefix);
            TextRenderer.DrawText(g, points[points.Count / 2].DateLabel, labelFont, new Rectangle(rect.Left + rect.Width / 2 - 24, rect.Bottom - 16, 48, 15), t.Muted, TextFormatFlags.HorizontalCenter | TextFormatFlags.NoPrefix);
            TextRenderer.DrawText(g, points[points.Count - 1].DateLabel, labelFont, new Rectangle(rect.Right - padR - 48, rect.Bottom - 16, 48, 15), t.Muted, TextFormatFlags.Right | TextFormatFlags.NoPrefix);
        }
    }
}
