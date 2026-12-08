using System;
using System.Management;
using System.Threading;
using System.Threading.Tasks;
using System.Timers;

namespace LidoxIsland;

/// <summary>
/// Built-in / laptop screen brightness via WMI (WmiMonitorBrightness).
/// Desktop monitors without DDC/WMI support cleanly report IsAvailable=false
/// and the slider dims itself, matching Mac.
/// </summary>
public sealed class BrightnessService : IDisposable
{
    private readonly System.Timers.Timer _poll = new(300);
    private int _polling;
    private bool _hasInitialRead;
    private double _lastPolled = -1;
    private DateTimeOffset _ownSetUntil = DateTimeOffset.MinValue;
    private bool _disposed;

    public event EventHandler? Changed;
    public event EventHandler? HudTriggered;

    public bool IsAvailable { get; private set; }
    public double Level { get; private set; } = 0.7;

    public BrightnessService()
    {
        _poll.Elapsed += (_, _) => Poll();
        Poll();
        _poll.Start();
    }

    private void Poll()
    {
        if (Interlocked.Exchange(ref _polling, 1) == 1) return;
        try
        {
            var value = ReadWmiBrightness();
            if (value == null)
            {
                if (IsAvailable)
                {
                    IsAvailable = false;
                    Changed?.Invoke(this, EventArgs.Empty);
                }
                return;
            }

            double next = Math.Clamp(value.Value / 100.0, 0, 1);
            bool availChanged = !IsAvailable;
            IsAvailable = true;

            double step = _lastPolled >= 0 ? Math.Abs(next - _lastPolled) : 0;
            bool changed = availChanged || Math.Abs(next - Level) > 0.005;
            if (changed) Level = next;

            bool triggerHud = _hasInitialRead
                && DateTimeOffset.UtcNow > _ownSetUntil
                && step >= 0.03;

            _lastPolled = next;
            _hasInitialRead = true;

            if (changed) Changed?.Invoke(this, EventArgs.Empty);
            if (triggerHud) HudTriggered?.Invoke(this, EventArgs.Empty);
        }
        finally
        {
            Interlocked.Exchange(ref _polling, 0);
        }
    }

    public void SetBrightness(double value)
    {
        double clamped = Math.Clamp(value, 0.02, 1.0);
        Level = clamped;
        _lastPolled = clamped;
        _ownSetUntil = DateTimeOffset.UtcNow.AddSeconds(1);
        Changed?.Invoke(this, EventArgs.Empty);

        byte pct = (byte)Math.Clamp((int)Math.Round(clamped * 100), 1, 100);
        _ = Task.Run(() => WriteWmiBrightness(pct));
    }

    private static int? ReadWmiBrightness()
    {
        try
        {
            using var searcher = new ManagementObjectSearcher(
                @"root\WMI", "SELECT CurrentBrightness FROM WmiMonitorBrightness");
            using var results = searcher.Get();
            foreach (ManagementObject obj in results)
            {
                using (obj)
                {
                    if (obj["CurrentBrightness"] != null)
                        return Convert.ToInt32(obj["CurrentBrightness"]);
                }
            }
        }
        catch { }
        return null;
    }

    private static void WriteWmiBrightness(byte percent)
    {
        try
        {
            using var searcher = new ManagementObjectSearcher(
                @"root\WMI", "SELECT * FROM WmiMonitorBrightnessMethods");
            using var results = searcher.Get();
            foreach (ManagementObject obj in results)
            {
                using (obj)
                {
                    using var args = obj.GetMethodParameters("WmiSetBrightness");
                    args["Timeout"] = (uint)1;
                    args["Brightness"] = percent;
                    obj.InvokeMethod("WmiSetBrightness", args, null);
                }
            }
        }
        catch { }
    }

    public void Dispose()
    {
        if (_disposed) return;
        _disposed = true;
        _poll.Dispose();
    }
}
