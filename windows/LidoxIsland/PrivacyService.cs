using System;
using System.Timers;
using Microsoft.Win32;

namespace LidoxIsland;

/// <summary>
/// Camera (green dot) and microphone (orange dot) privacy indicators.
/// Reads Windows' CapabilityAccessManager ConsentStore in HKCU so the camera
/// hardware itself is never touched or locked.
/// </summary>
public sealed class PrivacyService : IDisposable
{
    private const string BaseKey = @"SOFTWARE\Microsoft\Windows\CurrentVersion\CapabilityAccessManager\ConsentStore";

    private readonly Timer _poll = new(1500);
    private bool _disposed;

    public event EventHandler? Changed;

    public bool CameraActive { get; private set; }
    public bool MicActive { get; private set; }
    public bool AnyActive => CameraActive || MicActive;

    public PrivacyService()
    {
        _poll.Elapsed += (_, _) => Poll();
        Poll();
        _poll.Start();
    }

    private void Poll()
    {
        bool cam = IsCapabilityInUse("webcam");
        bool mic = IsCapabilityInUse("microphone");
        if (cam != CameraActive || mic != MicActive)
        {
            CameraActive = cam;
            MicActive = mic;
            Changed?.Invoke(this, EventArgs.Empty);
        }
    }

    private static bool IsCapabilityInUse(string capability)
    {
        try
        {
            using var root = Registry.CurrentUser.OpenSubKey($@"{BaseKey}\{capability}");
            if (root == null) return false;
            foreach (var name in root.GetSubKeyNames())
            {
                if (name.Equals("NonPackaged", StringComparison.OrdinalIgnoreCase))
                {
                    using var np = root.OpenSubKey(name);
                    if (np == null) continue;
                    foreach (var npName in np.GetSubKeyNames())
                    {
                        using var sub = np.OpenSubKey(npName);
                        if (IsEntryActive(sub)) return true;
                    }
                }
                else
                {
                    using var sub = root.OpenSubKey(name);
                    if (IsEntryActive(sub)) return true;
                }
            }
        }
        catch { }
        return false;
    }

    private static bool IsEntryActive(RegistryKey? key)
    {
        if (key == null) return false;
        var startObj = key.GetValue("LastUsedTimeStart");
        var stopObj = key.GetValue("LastUsedTimeStop");
        if (startObj == null || stopObj == null) return false;
        long start = Convert.ToInt64(startObj);
        long stop = Convert.ToInt64(stopObj);
        return start > 0 && stop == 0;
    }

    public void Dispose()
    {
        if (_disposed) return;
        _disposed = true;
        _poll.Dispose();
    }
}
