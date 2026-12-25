using System;
using System.Collections;
using System.Collections.Generic;
using System.Web.Script.Serialization;

namespace HomeworkWidget.Core
{
    /// <summary>Loose access to JSON parsed by JavaScriptSerializer (objects are dictionaries, arrays are object[]).</summary>
    public static class J
    {
        private static JavaScriptSerializer NewSerializer() => new JavaScriptSerializer { MaxJsonLength = int.MaxValue, RecursionLimit = 256 };

        public static object Parse(string json) => NewSerializer().DeserializeObject(json);

        public static string Write(object value) => NewSerializer().Serialize(value);

        public static IDictionary<string, object> Obj(object value) => value as IDictionary<string, object>;

        public static IEnumerable<object> Arr(object value)
        {
            if (value is string || !(value is IEnumerable list)) yield break;
            foreach (var item in list) yield return item;
        }

        public static object Get(object value, string key)
        {
            var obj = Obj(value);
            return obj != null && obj.TryGetValue(key, out var v) ? v : null;
        }

        public static bool Has(object value, string key) => Obj(value)?.ContainsKey(key) == true;

        public static long? Long(object value)
        {
            switch (value)
            {
                case int i: return i;
                case long l: return l;
                case decimal d when d == Math.Floor(d): return (long)d;
                case double f when f == Math.Floor(f): return (long)f;
                default: return null;
            }
        }

        public static double? Dbl(object value)
        {
            switch (value)
            {
                case double f: return f;
                case float fl: return fl;
                case decimal d: return (double)d;
                case int i: return i;
                case long l: return l;
                case string s when double.TryParse(s, System.Globalization.NumberStyles.Float, System.Globalization.CultureInfo.InvariantCulture, out var parsed): return parsed;
                default: return null;
            }
        }

        public static string Str(object value) => value as string;
    }
}
