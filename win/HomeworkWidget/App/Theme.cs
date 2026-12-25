using System.Drawing;
using Microsoft.Win32;

namespace HomeworkWidget.App
{
    public class Theme
    {
        public Color Back, Card, Tile, Text, Muted, Line;
        public Color Primary, PrimarySoft, Red, RedSoft, Amber, AmberSoft, Green, GreenSoft, Purple, PurpleSoft;
        public Color Done, Banner, BannerText, Hover;

        public static bool SystemIsDark()
        {
            using (var key = Registry.CurrentUser.OpenSubKey(@"Software\Microsoft\Windows\CurrentVersion\Themes\Personalize"))
                return key?.GetValue("AppsUseLightTheme") is int v && v == 0;
        }

        public static Theme Current() => SystemIsDark() ? Dark : Light;

        // Classic Material Design 3 palette matching the Android app
        public static readonly Theme Light = new Theme
        {
            Back = Color.FromArgb(0xF3, 0xF6, 0xFB),
            Card = Color.White,
            Tile = Color.FromArgb(0xF6, 0xF8, 0xFC),
            Text = Color.FromArgb(0x1F, 0x24, 0x2D),
            Muted = Color.FromArgb(0x5F, 0x67, 0x76),
            Line = Color.FromArgb(0xE2, 0xE7, 0xF0),
            Primary = Color.FromArgb(0x1A, 0x73, 0xE8),
            PrimarySoft = Color.FromArgb(0xE8, 0xF0, 0xFE),
            Red = Color.FromArgb(0xC5, 0x22, 0x1F),
            RedSoft = Color.FromArgb(0xFC, 0xE8, 0xE6),
            Amber = Color.FromArgb(0xB0, 0x60, 0x00),
            AmberSoft = Color.FromArgb(0xFE, 0xF7, 0xE0),
            Green = Color.FromArgb(0x13, 0x73, 0x33),
            GreenSoft = Color.FromArgb(0xE6, 0xF4, 0xEA),
            Purple = Color.FromArgb(0x7B, 0x1F, 0xA2),
            PurpleSoft = Color.FromArgb(0xF3, 0xE8, 0xFD),
            Done = Color.FromArgb(0x8A, 0x92, 0xA0),
            Banner = Color.FromArgb(0xFE, 0xF7, 0xE0),
            BannerText = Color.FromArgb(0x63, 0x38, 0x06),
            Hover = Color.FromArgb(0xEB, 0xF0, 0xF7),
        };

        public static readonly Theme Dark = new Theme
        {
            Back = Color.FromArgb(0x12, 0x15, 0x1B),
            Card = Color.FromArgb(0x1E, 0x22, 0x2B),
            Tile = Color.FromArgb(0x27, 0x2C, 0x37),
            Text = Color.FromArgb(0xE3, 0xE8, 0xF0),
            Muted = Color.FromArgb(0x9A, 0xA3, 0xB2),
            Line = Color.FromArgb(0x2F, 0x35, 0x42),
            Primary = Color.FromArgb(0x8A, 0xB4, 0xF8),
            PrimarySoft = Color.FromArgb(0x1D, 0x2C, 0x44),
            Red = Color.FromArgb(0xF2, 0x8B, 0x82),
            RedSoft = Color.FromArgb(0x47, 0x1E, 0x1D),
            Amber = Color.FromArgb(0xFD, 0xD6, 0x63),
            AmberSoft = Color.FromArgb(0x3E, 0x30, 0x12),
            Green = Color.FromArgb(0x81, 0xC9, 0x95),
            GreenSoft = Color.FromArgb(0x17, 0x36, 0x24),
            Purple = Color.FromArgb(0xD7, 0xAE, 0xFB),
            PurpleSoft = Color.FromArgb(0x32, 0x23, 0x47),
            Done = Color.FromArgb(0x8A, 0x92, 0xA0),
            Banner = Color.FromArgb(0x3E, 0x30, 0x12),
            BannerText = Color.FromArgb(0xFD, 0xD6, 0x63),
            Hover = Color.FromArgb(0x2A, 0x30, 0x3D),
        };
    }
}
