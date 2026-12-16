using System.Drawing;
using Microsoft.Win32;

namespace HomeworkWidget.App
{
    public class Theme
    {
        public Color Back, Card, Text, Muted, Line, Red, RedSoft, Amber, Green, Purple, Done, Banner, BannerText, Hover;

        public static bool SystemIsDark()
        {
            using (var key = Registry.CurrentUser.OpenSubKey(@"Software\Microsoft\Windows\CurrentVersion\Themes\Personalize"))
                return key?.GetValue("AppsUseLightTheme") is int v && v == 0;
        }

        public static Theme Current() => SystemIsDark() ? Dark : Light;

        public static readonly Theme Light = new Theme
        {
            Back = Color.FromArgb(243, 243, 243), Card = Color.White, Text = Color.FromArgb(27, 27, 27), Muted = Color.FromArgb(107, 107, 107),
            Line = Color.FromArgb(222, 222, 222), Red = Color.FromArgb(0xA3, 0x2D, 0x2D), RedSoft = Color.FromArgb(0xF7, 0xC1, 0xC1),
            Amber = Color.FromArgb(0x85, 0x4F, 0x0B), Green = Color.FromArgb(0x3B, 0x6D, 0x11), Purple = Color.FromArgb(0x53, 0x4A, 0xB7),
            Done = Color.FromArgb(138, 138, 138), Banner = Color.FromArgb(0xFA, 0xEE, 0xDA), BannerText = Color.FromArgb(0x63, 0x38, 0x06),
            Hover = Color.FromArgb(232, 232, 232),
        };

        public static readonly Theme Dark = new Theme
        {
            Back = Color.FromArgb(32, 32, 32), Card = Color.FromArgb(43, 43, 43), Text = Color.FromArgb(241, 241, 241), Muted = Color.FromArgb(168, 168, 168),
            Line = Color.FromArgb(55, 55, 55), Red = Color.FromArgb(0xF0, 0x95, 0x95), RedSoft = Color.FromArgb(0x5A, 0x23, 0x23),
            Amber = Color.FromArgb(0xFA, 0xC7, 0x75), Green = Color.FromArgb(0x97, 0xC4, 0x59), Purple = Color.FromArgb(0xAF, 0xA9, 0xEC),
            Done = Color.FromArgb(138, 138, 138), Banner = Color.FromArgb(0x41, 0x24, 0x02), BannerText = Color.FromArgb(0xFA, 0xC7, 0x75),
            Hover = Color.FromArgb(45, 45, 45),
        };
    }
}
