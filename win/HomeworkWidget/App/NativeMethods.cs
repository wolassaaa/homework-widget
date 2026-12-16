using System;
using System.Runtime.InteropServices;

namespace HomeworkWidget.App
{
    internal static class NativeMethods
    {
        public const int WM_NCHITTEST = 0x84, WM_NCLBUTTONDOWN = 0xA1;
        public const int HTCLIENT = 1, HTCAPTION = 2, HTLEFT = 10, HTRIGHT = 11, HTTOP = 12, HTTOPLEFT = 13, HTTOPRIGHT = 14, HTBOTTOM = 15, HTBOTTOMLEFT = 16, HTBOTTOMRIGHT = 17;

        [DllImport("user32.dll")] public static extern bool SetProcessDPIAware();
        [DllImport("user32.dll")] public static extern bool ReleaseCapture();
        [DllImport("user32.dll")] public static extern IntPtr SendMessage(IntPtr hWnd, int msg, IntPtr wParam, IntPtr lParam);
        [DllImport("user32.dll")] public static extern bool DestroyIcon(IntPtr hIcon);
        [DllImport("dwmapi.dll")] public static extern int DwmSetWindowAttribute(IntPtr hwnd, int attr, ref int value, int size);
        [DllImport("psapi.dll")] public static extern bool EmptyWorkingSet(IntPtr hProcess);

        public static void RoundCorners(IntPtr hwnd)
        {
            var round = 2; // DWMWCP_ROUND, Windows 11 only; ignored elsewhere
            try { DwmSetWindowAttribute(hwnd, 33, ref round, sizeof(int)); } catch (Exception) { }
        }
    }
}
