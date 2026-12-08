using System;
using System.Media;
using System.Timers;

namespace LidoxIsland;

/// <summary>
/// The island countdown (Mac: timer tab, Android: built-in timer).
/// Pure .NET, no Windows API needed. The island shows the countdown in
/// the resting pill; a sound plays when it finishes.
/// </summary>
public sealed class TimerService : IDisposable
{
    private readonly Timer _tick = new(250);
    private DateTimeOffset _endsAt;
    private TimeSpan _pausedLeft;
    private bool _disposed;

    public event EventHandler? Changed;
    public event EventHandler? Finished;

    public bool IsRunning { get; private set; }
    public bool IsPaused { get; private set; }
    public TimeSpan Total { get; private set; }

    public TimeSpan Remaining
    {
        get
        {
            if (!IsRunning) return TimeSpan.Zero;
            if (IsPaused) return _pausedLeft;
            var left = _endsAt - DateTimeOffset.Now;
            return left > TimeSpan.Zero ? left : TimeSpan.Zero;
        }
    }

    public TimerService()
    {
        _tick.Elapsed += (_, _) =>
        {
            if (!IsRunning || IsPaused) return;
            if (Remaining <= TimeSpan.Zero)
            {
                IsRunning = false;
                IsPaused = false;
                _tick.Stop();
                Changed?.Invoke(this, EventArgs.Empty);
                Finished?.Invoke(this, EventArgs.Empty);
            }
            else
            {
                Changed?.Invoke(this, EventArgs.Empty);
            }
        };
    }

    public void Start(TimeSpan duration)
    {
        if (duration <= TimeSpan.Zero) return;
        Total = duration;
        _endsAt = DateTimeOffset.Now + duration;
        IsRunning = true;
        IsPaused = false;
        _tick.Start();
        Changed?.Invoke(this, EventArgs.Empty);
    }

    public void Pause()
    {
        if (!IsRunning || IsPaused) return;
        _pausedLeft = Remaining;
        IsPaused = true;
        Changed?.Invoke(this, EventArgs.Empty);
    }

    public void Resume()
    {
        if (!IsRunning || !IsPaused) return;
        _endsAt = DateTimeOffset.Now + _pausedLeft;
        IsPaused = false;
        Changed?.Invoke(this, EventArgs.Empty);
    }

    public void Cancel()
    {
        IsRunning = false;
        IsPaused = false;
        _tick.Stop();
        Changed?.Invoke(this, EventArgs.Empty);
    }

    /// <summary>Island clock text: 5:00, 12:34, or 1:02:03 over an hour.</summary>
    public static string Clock(TimeSpan value)
    {
        var total = (int)Math.Ceiling(value.TotalSeconds);
        if (total < 0) total = 0;
        var h = total / 3600;
        var m = (total % 3600) / 60;
        var s = total % 60;
        return h > 0 ? $"{h}:{m:D2}:{s:D2}" : $"{m}:{s:D2}";
    }

    public static void PlayFinishedSound()
    {
        try { SystemSounds.Asterisk.Play(); } catch { }
    }

    public void Dispose()
    {
        if (_disposed) return;
        _disposed = true;
        _tick.Dispose();
    }
}
