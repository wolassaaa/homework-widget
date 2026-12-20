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
    }

    public class Snapshot
    {
        public long FetchedAt { get; set; }
        public List<Item> Items { get; set; } = new List<Item>();
        public List<string> Errors { get; set; } = new List<string>();
        public Dictionary<string, string> ErrorDetails { get; set; } = new Dictionary<string, string>();
    }
}
