using System;
using System.Threading.Tasks;
using Windows.Media.Control;

namespace LidoxIsland;

/// <summary>
/// What is playing, and the four transport commands, through Windows' System
/// Media Transport Controls. This is the same information the phone app reads
/// from its media session: title, artist, play state.
///
/// Every call is best-effort. Machines without media components (some Windows N
/// editions) simply report nothing, and the island falls back to the clock.
/// </summary>
public sealed class NowPlaying
{
    private GlobalSystemMediaTransportControlsSessionManager? _manager;

    /// <summary>Raised on a background thread whenever the track or play state changes.</summary>
    public event EventHandler? Changed;

    public string? Title { get; private set; }
    public string? Artist { get; private set; }
    public bool IsPlaying { get; private set; }

    public async void Start()
    {
        try
        {
            _manager = await GlobalSystemMediaTransportControlsSessionManager.RequestAsync();
            _manager.CurrentSessionChanged += (_, _) => Hook();
            Hook();
        }
        catch
        {
            // No media session support: the island stays a clock.
        }
    }

    private void Hook()
    {
        var session = _manager?.GetCurrentSession();
        if (session == null)
        {
            Title = null;
            Artist = null;
            IsPlaying = false;
            Changed?.Invoke(this, EventArgs.Empty);
            return;
        }

        session.MediaPropertiesChanged += (_, _) => _ = ReadAsync();
        session.PlaybackInfoChanged += (_, _) => _ = ReadAsync();
        _ = ReadAsync();
    }

    private async Task ReadAsync()
    {
        try
        {
            var session = _manager?.GetCurrentSession();
            if (session == null)
            {
                Title = null;
                Artist = null;
                IsPlaying = false;
            }
            else
            {
                var props = await session.TryGetMediaPropertiesAsync();
                Title = string.IsNullOrWhiteSpace(props?.Title) ? null : props!.Title;
                Artist = string.IsNullOrWhiteSpace(props?.Artist) ? null : props!.Artist;
                IsPlaying = session.GetPlaybackInfo()?.PlaybackStatus
                    == GlobalSystemMediaTransportControlsSessionPlaybackStatus.Playing;
            }
        }
        catch
        {
            Title = null;
            Artist = null;
            IsPlaying = false;
        }
        Changed?.Invoke(this, EventArgs.Empty);
    }

    public async Task ToggleAsync()
    {
        var session = _manager?.GetCurrentSession();
        if (session == null) return;
        try
        {
            if (IsPlaying) await session.TryPauseAsync();
            else await session.TryPlayAsync();
        }
        catch { /* the app may have closed between the click and the call */ }
    }

    public async Task NextAsync()
    {
        try { await (_manager?.GetCurrentSession())?.TrySkipNextAsync()!; } catch { }
    }

    public async Task PreviousAsync()
    {
        try { await (_manager?.GetCurrentSession())?.TrySkipPreviousAsync()!; } catch { }
    }
}
