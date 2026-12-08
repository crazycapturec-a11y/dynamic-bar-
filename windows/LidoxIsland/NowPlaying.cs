using System;
using System.IO;
using System.Threading;
using System.Threading.Tasks;
using System.Windows.Media;
using System.Windows.Media.Imaging;
using Windows.Media.Control;
using Windows.Storage.Streams;

namespace LidoxIsland;

/// <summary>
/// What is playing, artwork, accent colour, progress and transport commands
/// via Windows' System Media Transport Controls (SMTC).
/// Every call is best-effort so machines without media components stay clean.
/// </summary>
public sealed class NowPlaying
{
    private static readonly Color DefaultAccent = Color.FromRgb(184, 156, 245);

    private GlobalSystemMediaTransportControlsSessionManager? _manager;
    private GlobalSystemMediaTransportControlsSession? _session;
    private readonly SemaphoreSlim _readLock = new(1, 1);
    private string? _lastArtKey;
    private bool _hasReadArtForKey;

    public event EventHandler? Changed;

    public string? Title { get; private set; }
    public string? Artist { get; private set; }
    public string? Album { get; private set; }
    public string? SourceApp { get; private set; }
    public bool IsPlaying { get; private set; }
    public TimeSpan Position { get; private set; }
    public TimeSpan Duration { get; private set; }
    public DateTimeOffset TimelineUpdatedAt { get; private set; }
    public BitmapSource? Artwork { get; private set; }
    public Color AccentColor { get; private set; } = DefaultAccent;

    public bool HasTrack => !string.IsNullOrWhiteSpace(Title);

    /// <summary>Real-time interpolated position while playing.</summary>
    public TimeSpan LivePosition
    {
        get
        {
            var p = Position;
            if (IsPlaying && TimelineUpdatedAt != default)
            {
                p += DateTimeOffset.UtcNow - TimelineUpdatedAt;
            }
            if (p < TimeSpan.Zero) p = TimeSpan.Zero;
            if (Duration > TimeSpan.Zero && p > Duration) p = Duration;
            return p;
        }
    }

    public async void Start()
    {
        try
        {
            _manager = await GlobalSystemMediaTransportControlsSessionManager.RequestAsync();
            _manager.CurrentSessionChanged += OnCurrentSessionChanged;
            Hook();
        }
        catch
        {
            // No media session support: island stays a clock.
        }
    }

    private void OnCurrentSessionChanged(GlobalSystemMediaTransportControlsSessionManager sender, CurrentSessionChangedEventArgs args)
    {
        Hook();
    }

    private void Hook()
    {
        if (_session != null)
        {
            try
            {
                _session.MediaPropertiesChanged -= OnMediaPropertiesChanged;
                _session.PlaybackInfoChanged -= OnPlaybackInfoChanged;
                _session.TimelinePropertiesChanged -= OnTimelinePropertiesChanged;
            }
            catch { }
        }

        _session = _manager?.GetCurrentSession();
        if (_session == null)
        {
            ClearState();
            Changed?.Invoke(this, EventArgs.Empty);
            return;
        }

        SourceApp = _session.SourceAppUserModelId;
        _session.MediaPropertiesChanged += OnMediaPropertiesChanged;
        _session.PlaybackInfoChanged += OnPlaybackInfoChanged;
        _session.TimelinePropertiesChanged += OnTimelinePropertiesChanged;
        _ = ReadAsync(refreshArt: true);
    }

    private void OnMediaPropertiesChanged(GlobalSystemMediaTransportControlsSession sender, MediaPropertiesChangedEventArgs args)
        => _ = ReadAsync(refreshArt: true);

    private void OnPlaybackInfoChanged(GlobalSystemMediaTransportControlsSession sender, PlaybackInfoChangedEventArgs args)
        => _ = ReadAsync(refreshArt: false);

    private void OnTimelinePropertiesChanged(GlobalSystemMediaTransportControlsSession sender, TimelinePropertiesChangedEventArgs args)
        => _ = ReadAsync(refreshArt: false);

    private void ClearState()
    {
        Title = null;
        Artist = null;
        Album = null;
        SourceApp = null;
        IsPlaying = false;
        Position = TimeSpan.Zero;
        Duration = TimeSpan.Zero;
        TimelineUpdatedAt = default;
        Artwork = null;
        AccentColor = DefaultAccent;
        _lastArtKey = null;
        _hasReadArtForKey = false;
    }

    private async Task ReadAsync(bool refreshArt)
    {
        await _readLock.WaitAsync();
        try
        {
            var session = _manager?.GetCurrentSession();
            if (session == null)
            {
                ClearState();
            }
            else
            {
                SourceApp = session.SourceAppUserModelId;
                var props = await session.TryGetMediaPropertiesAsync();
                var title = string.IsNullOrWhiteSpace(props?.Title) ? null : props!.Title;
                var artist = string.IsNullOrWhiteSpace(props?.Artist) ? null : props!.Artist;
                var album = string.IsNullOrWhiteSpace(props?.AlbumTitle) ? null : props!.AlbumTitle;

                Title = title;
                Artist = artist;
                Album = album;

                var info = session.GetPlaybackInfo();
                IsPlaying = info?.PlaybackStatus
                    == GlobalSystemMediaTransportControlsSessionPlaybackStatus.Playing;

                var timeline = session.GetTimelineProperties();
                Position = timeline?.Position ?? TimeSpan.Zero;
                Duration = timeline?.EndTime ?? TimeSpan.Zero;
                TimelineUpdatedAt = timeline != null && timeline.LastUpdatedTime != default
                    ? timeline.LastUpdatedTime
                    : DateTimeOffset.UtcNow;

                var artKey = $"{SourceApp}|{title}|{artist}|{album}";
                if (refreshArt || artKey != _lastArtKey || !_hasReadArtForKey)
                {
                    _lastArtKey = artKey;
                    _hasReadArtForKey = true;
                    var (art, accent) = await ReadArtworkAsync(props?.Thumbnail);
                    Artwork = art;
                    AccentColor = accent;
                }
            }
        }
        catch
        {
            ClearState();
        }
        finally
        {
            _readLock.Release();
        }
        Changed?.Invoke(this, EventArgs.Empty);
    }

    private static async Task<(BitmapSource?, Color)> ReadArtworkAsync(IRandomAccessStreamReference? thumbRef)
    {
        if (thumbRef == null) return (null, DefaultAccent);
        try
        {
            using var stream = await thumbRef.OpenReadAsync();
            var size = (uint)Math.Min(stream.Size, 4 * 1024 * 1024);
            if (size == 0) return (null, DefaultAccent);

            var bytes = new byte[size];
            using (var reader = new DataReader(stream.GetInputStreamAt(0)))
            {
                await reader.LoadAsync(size);
                reader.ReadBytes(bytes);
            }

            using var ms = new MemoryStream(bytes);
            var bmp = new BitmapImage();
            bmp.BeginInit();
            bmp.CacheOption = BitmapCacheOption.OnLoad;
            bmp.DecodePixelWidth = 180;
            bmp.StreamSource = ms;
            bmp.EndInit();
            bmp.Freeze();

            var accent = ExtractAccent(bytes);
            return (bmp, accent);
        }
        catch
        {
            return (null, DefaultAccent);
        }
    }

    private static Color ExtractAccent(byte[] imageBytes)
    {
        try
        {
            using var ms = new MemoryStream(imageBytes);
            var tiny = new BitmapImage();
            tiny.BeginInit();
            tiny.CacheOption = BitmapCacheOption.OnLoad;
            tiny.DecodePixelWidth = 12;
            tiny.DecodePixelHeight = 12;
            tiny.StreamSource = ms;
            tiny.EndInit();
            tiny.Freeze();

            var bgra = new FormatConvertedBitmap(tiny, PixelFormats.Bgra32, null, 0);
            int w = bgra.PixelWidth;
            int h = bgra.PixelHeight;
            var pixels = new byte[w * h * 4];
            bgra.CopyPixels(pixels, w * 4, 0);

            double rSum = 0, gSum = 0, bSum = 0, total = 0;
            for (int i = 0; i < pixels.Length; i += 4)
            {
                double b = pixels[i] / 255.0;
                double g = pixels[i + 1] / 255.0;
                double r = pixels[i + 2] / 255.0;
                double a = pixels[i + 3] / 255.0;
                if (a < 0.5) continue;
                double hi = Math.Max(r, Math.Max(g, b));
                double lo = Math.Min(r, Math.Min(g, b));
                if (hi <= 0.15) continue;
                double sat = (hi - lo) / hi;
                double weight = sat * sat * hi;
                rSum += r * weight;
                gSum += g * weight;
                bSum += b * weight;
                total += weight;
            }
            if (total <= 0.05) return DefaultAccent;

            double rr = Math.Clamp(rSum / total, 0, 1);
            double gg = Math.Clamp(gSum / total, 0, 1);
            double bb = Math.Clamp(bSum / total, 0, 1);
            // Lift brightness so dark covers still read clearly on black.
            double maxC = Math.Max(rr, Math.Max(gg, bb));
            if (maxC > 0.01 && maxC < 0.85)
            {
                double boost = 0.85 / maxC;
                rr = Math.Min(1, rr * boost);
                gg = Math.Min(1, gg * boost);
                bb = Math.Min(1, bb * boost);
            }
            return Color.FromRgb((byte)(rr * 255), (byte)(gg * 255), (byte)(bb * 255));
        }
        catch
        {
            return DefaultAccent;
        }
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
        catch { }
    }

    public async Task NextAsync()
    {
        var session = _manager?.GetCurrentSession();
        if (session == null) return;
        try { await session.TrySkipNextAsync(); } catch { }
    }

    public async Task PreviousAsync()
    {
        var session = _manager?.GetCurrentSession();
        if (session == null) return;
        try { await session.TrySkipPreviousAsync(); } catch { }
    }

    /// <summary>Drag-to-seek: jump to an absolute position in the track.</summary>
    public async Task SeekAsync(TimeSpan position)
    {
        var session = _manager?.GetCurrentSession();
        if (session == null) return;
        if (position < TimeSpan.Zero) position = TimeSpan.Zero;
        if (Duration > TimeSpan.Zero && position > Duration) position = Duration;
        try
        {
            await session.TryChangePlaybackPositionAsync(position.Ticks);
            Position = position;
            TimelineUpdatedAt = DateTimeOffset.UtcNow;
            Changed?.Invoke(this, EventArgs.Empty);
        }
        catch { }
    }
}
