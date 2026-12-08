using System;
using System.Runtime.InteropServices;
using System.Timers;
using Microsoft.Win32;

namespace LidoxIsland;

/// <summary>
/// Watches Windows Focus / Quiet Time state so the island flashes a brief
/// "Focus On / Off" pill when Do Not Disturb or Quiet Hours changes.
/// </summary>
public sealed class FocusService : IDisposable
{
    private const int QUNS_QUIET_TIME = 7;

    [DllImport("shell32.dll")]
    private static extern int SHQueryUserNotificationState(out int pquns);

    private readonly Timer _poll = new(2000);
    private bool? _last;
    private bool _disposed;

    public event EventHandler<bool>? FocusChanged;

    public bool IsFocusOn { get; private set; }

    public FocusService()
    {
        _poll.Elapsed += (_, _) => Poll();
        Poll();
        _poll.Start();
    }

    private void Poll()
    {
        bool current = ReadFocusState();
        IsFocusOn = current;
        if (_last.HasValue && _last.Value != current)
        {
            FocusChanged?.Invoke(this, current);
        }
        _last = current;
    }

    private static bool ReadFocusState()
    {
        try
        {
            if (SHQueryUserNotificationState(out int state) == 0 && state == QUNS_QUIET_TIME)
                return true;

            using var key = Registry.CurrentUser.OpenSubKey(
                @"SOFTWARE\Microsoft\Windows\CurrentVersion\Notifications\Settings");
            if (key?.GetValue("NOC_GLOBAL_SETTING_TOASTS_ENABLED") is int enabled && enabled == 0)
                return true;
        }
        catch { }
        return false;
    }

    public void Dispose()
    {
        if (_disposed) return;
        _disposed = true;
        _poll.Dispose();
    }
}
