using System;
using System.IO;
using System.Threading;
using System.Windows.Forms;
using HomeworkWidget.App;

namespace HomeworkWidget
{
    internal static class Program
    {
        internal const string ShowWindowEventName = @"Local\HomeworkWidget.ShowWindow";

        [STAThread]
        private static void Main(string[] args)
        {
            if (args.Length > 0 && SchoolLoginHost.IsCallback(args[0]))
            {
                // Launched by the browser with the school login callback: hand it to the running widget, keep nothing.
                if (!SchoolLoginHost.Send(args[0]))
                    MessageBox.Show(Core.Strings.Current.OpenWidgetFirst, Core.Strings.Current.AppName, MessageBoxButtons.OK, MessageBoxIcon.Information);
                return;
            }
            using (var mutex = new Mutex(true, @"Local\HomeworkWidget.SingleInstance", out var created))
            {
                if (!created)
                {
                    try
                    {
                        using (var showEvent = EventWaitHandle.OpenExisting(ShowWindowEventName))
                            showEvent.Set();
                    }
                    catch (Exception e) when (e is WaitHandleCannotBeOpenedException || e is UnauthorizedAccessException) { }
                    return;
                }
                NativeMethods.SetProcessDPIAware();
                Application.EnableVisualStyles();
                Application.SetCompatibleTextRenderingDefault(false);
                var fixtures = Path.Combine(AppDomain.CurrentDomain.BaseDirectory, "fixtures.json");
                var demo = Environment.GetEnvironmentVariable("HW_FAKE") == "1" && File.Exists(fixtures);
                var host = new AppHost(AppHost.DefaultDataDir(), new DpapiProtector(), demo ? fixtures : null);
                Application.Run(new WidgetForm(host));
                GC.KeepAlive(mutex);
            }
        }
    }
}
