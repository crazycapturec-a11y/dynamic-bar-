using System;
using System.Runtime.InteropServices;
using System.Timers;

namespace LidoxIsland;

/// <summary>
/// Battery level and charging state via Win32 GetSystemPowerStatus.
/// Fires ChargingStarted on plug-in so the island flashes the green pill.
/// </summary>
public sealed class BatteryService : IDisposable
{
    [StructLayout(LayoutKind.Sequential)]
    private struct SYSTEM_POWER_STATUS
    {
        public byte ACLineStatus;
        public byte BatteryFlag;
        public byte BatteryLifePercent;
        public byte SystemStatusFlag;
        public int BatteryLifeTime;
        public int BatteryFullLifeTime;
    }

    [DllImport("kernel32.dll", SetLastError = true)]
    private static extern bool GetSystemPowerStatus(out SYSTEM_POWER_STATUS lpSystemPowerStatus);

    private readonly Timer _poll = new(3000);
    private bool _hasInitialRead;
    private bool _wasPlugged;
    private bool _disposed;

    public event EventHandler? Changed;
    public event EventHandler? ChargingStarted;

    public bool HasBattery { get; private set; }
    /// <summary>0–100, or -1 when unknown.</summary>
    public int Level { get; private set; } = -1;
    public bool IsCharging { get; private set; }
    public bool IsPluggedIn { get; private set; }

    public BatteryService()
    {
        _poll.Elapsed += (_, _) => Refresh();
        Refresh();
        _poll.Start();
    }

    public void Refresh()
    {
        bool triggerFlash = false;
        bool changed = false;

        try
        {
            if (!GetSystemPowerStatus(out var status)) return;
            // BatteryFlag 128 = no battery present (desktop).
            bool hasBat = status.BatteryFlag != 128 && status.BatteryFlag != 255;
            int level = status.BatteryLifePercent == 255 ? -1 : status.BatteryLifePercent;
            bool plugged = status.ACLineStatus == 1;
            bool charging = hasBat && ((status.BatteryFlag & 8) != 0 || plugged);

            if (hasBat != HasBattery || level != Level || plugged != IsPluggedIn || charging != IsCharging)
            {
                HasBattery = hasBat;
                Level = level;
                IsPluggedIn = plugged;
                IsCharging = charging;
                changed = true;
            }

            if (_hasInitialRead && hasBat && plugged && !_wasPlugged)
            {
                triggerFlash = true;
            }
            _wasPlugged = plugged;
            _hasInitialRead = true;
        }
        catch
        {
            HasBattery = false;
            Level = -1;
            IsCharging = false;
            IsPluggedIn = false;
        }

        if (changed) Changed?.Invoke(this, EventArgs.Empty);
        if (triggerFlash) ChargingStarted?.Invoke(this, EventArgs.Empty);
    }

    public void Dispose()
    {
        if (_disposed) return;
        _disposed = true;
        _poll.Dispose();
    }
}
