using System;
using System.Threading.Tasks;
using HomeworkWidget.Core;

namespace HomeworkWidget.App
{
    public class RefreshResult
    {
        public string State { get; set; }
        public Snapshot Snapshot { get; set; }
        public long? StaleSince { get; set; }
    }

    public class Refresher
    {
        private readonly Store _store;
        private readonly Func<string, Task<Snapshot>> _collectWithToken;
        private readonly Func<long> _now;
        private readonly object _gate = new object();
        private Task<RefreshResult> _running;

        public Refresher(Store store, Func<string, Task<Snapshot>> collectWithToken, Func<long> now)
        {
            _store = store; _collectWithToken = collectWithToken; _now = now;
        }

        public Task<RefreshResult> Refresh()
        {
            lock (_gate)
            {
                if (_running == null) _running = RunAndClear();
                return _running;
            }
        }

        private async Task<RefreshResult> RunAndClear()
        {
            try { return await Run().ConfigureAwait(false); }
            finally { lock (_gate) _running = null; }
        }

        private async Task<RefreshResult> Run()
        {
            await Task.Yield();
            var token = _store.GetToken();
            var previous = _store.LoadSnapshot();
            if (string.IsNullOrEmpty(token)) return new RefreshResult { State = "no_token", Snapshot = previous };
            try
            {
                var snapshot = await _collectWithToken(token).ConfigureAwait(false);
                _store.SaveSnapshot(snapshot);
                _store.LogToken("ok", _now());
                return new RefreshResult { State = "ok", Snapshot = snapshot };
            }
            catch (TokenInvalidException)
            {
                _store.LogToken("invalid", _now());
                return new RefreshResult { State = "token_invalid", Snapshot = previous };
            }
            catch (Exception)
            {
                return new RefreshResult { State = "stale", Snapshot = previous, StaleSince = previous?.FetchedAt };
            }
        }
    }
}
