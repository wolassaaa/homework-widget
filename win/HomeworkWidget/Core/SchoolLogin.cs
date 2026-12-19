using System;
using System.Linq;
using System.Security.Cryptography;
using System.Text;

namespace HomeworkWidget.Core
{
    /// <summary>A login error whose message names only the kind of failure, never the token.</summary>
    public class SchoolLoginException : Exception
    {
        public SchoolLoginException(string code) : base("school login failed: " + code) { Code = code; }
        public string Code { get; }
    }

    /// <summary>
    /// One school login through Moodle's official mobile launch page (the same protocol as Academic OS):
    /// the person signs in in a browser, Moodle calls homeworkwidget://token=base64(md5(site+passport):::token[:::private]).
    /// </summary>
    public sealed class SchoolLoginFlow
    {
        public const string Scheme = "homeworkwidget";
        /// <summary>Long enough for Duo on a slow network; the one-time passport is what keeps it safe.</summary>
        public const long LifetimeSeconds = 1800;
        private const string Prefix = Scheme + "://token=";
        private bool _used;

        public SchoolLoginFlow(string site, string passport, long now)
        {
            Site = site.TrimEnd('/');
            Passport = passport;
            ExpiresAt = now + LifetimeSeconds;
            using (var md5 = MD5.Create())
                Fingerprint = string.Concat(md5.ComputeHash(Encoding.UTF8.GetBytes(Site + passport)).Select(b => b.ToString("x2")));
        }

        public string Site { get; }
        public string Passport { get; }
        public string Fingerprint { get; }
        public long ExpiresAt { get; }

        public string LaunchUrl =>
            Site + "/admin/tool/mobile/launch.php?service=moodle_mobile_app&passport=" + Uri.EscapeDataString(Passport) + "&urlscheme=" + Scheme;

        public static string NewPassport()
        {
            var bytes = new byte[32];
            using (var rng = RandomNumberGenerator.Create()) rng.GetBytes(bytes);
            return Convert.ToBase64String(bytes).TrimEnd('=').Replace('+', '-').Replace('/', '_');
        }

        /// <summary>Checks the callback against this flow and returns the token; the flow is spent afterwards.</summary>
        public string Complete(string uri, long now)
        {
            string fingerprint, token;
            try
            {
                if (uri == null || uri.Length > 8192 || !uri.StartsWith(Prefix, StringComparison.Ordinal)) throw new FormatException();
                var payload = Uri.UnescapeDataString(uri.Substring(Prefix.Length));
                // Windows may append a path slash after the Base64 authority; a real trailing '/' keeps the length a multiple of 4.
                if (payload.Length % 4 == 1 && payload.EndsWith("/")) payload = payload.Substring(0, payload.Length - 1);
                if (payload.Length == 0 || payload.Any(char.IsWhiteSpace)) throw new FormatException();
                var parts = Encoding.UTF8.GetString(Convert.FromBase64String(payload)).Split(new[] { ":::" }, StringSplitOptions.None);
                if (parts.Length < 2 || parts[1].Length == 0) throw new FormatException();
                fingerprint = parts[0];
                token = parts[1];
            }
            catch (Exception e) when (e is FormatException || e is ArgumentException || e is UriFormatException)
            {
                throw new SchoolLoginException("invalid_callback");
            }
            if (!SameText(fingerprint, Fingerprint)) throw new SchoolLoginException("wrong_flow");
            if (_used || now > ExpiresAt) throw new SchoolLoginException("expired_flow");
            _used = true;
            return token;
        }

        private static bool SameText(string a, string b)
        {
            if (a.Length != b.Length) return false;
            var diff = 0;
            for (var i = 0; i < a.Length; i++) diff |= a[i] ^ b[i];
            return diff == 0;
        }
    }
}
