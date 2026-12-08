using System;
using System.Collections.Generic;
using System.Diagnostics;
using System.Runtime.InteropServices;
using System.Timers;

namespace LidoxIsland;

/// <summary>
/// Master output volume, mute and default speaker/headphone detection
/// using Windows Core Audio COM + WinMM (matches Mac HUDWatcher + AudioOutputs).
/// </summary>
public sealed class AudioService : IDisposable
{
    private const int eRender = 0;
    private const int eMultimedia = 1;
    private const int CLSCTX_ALL = 23;
    private const uint WAVE_MAPPER = 0xFFFFFFFF;
    private const uint DRVM_MAPPER = 0x2000;
    private const uint DRVM_MAPPER_PREFERRED_GET = DRVM_MAPPER + 21;

    [ComImport, Guid("BCDE0395-E52F-467C-8E3D-C4579291692E")]
    private class MMDeviceEnumeratorCom { }

    [ComImport, Guid("A95664D2-9614-4F35-A746-DE8DB63617E6"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
    private interface IMMDeviceEnumerator
    {
        [PreserveSig] int EnumAudioEndpoints(int dataFlow, int dwStateMask, out IntPtr ppDevices);
        [PreserveSig] int GetDefaultAudioEndpoint(int dataFlow, int role, out IMMDevice ppEndpoint);
    }

    [ComImport, Guid("D666063F-1587-4E43-81F1-B948E807363F"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
    private interface IMMDevice
    {
        [PreserveSig] int Activate(ref Guid iid, int dwClsCtx, IntPtr pActivationParams, [MarshalAs(UnmanagedType.IUnknown)] out object ppInterface);
        [PreserveSig] int OpenPropertyStore(int stgmAccess, out IntPtr ppProperties);
        [PreserveSig] int GetId([MarshalAs(UnmanagedType.LPWStr)] out string ppstrId);
        [PreserveSig] int GetState(out int pdwState);
    }

    [ComImport, Guid("5CDF2C82-841E-4546-9722-0CF74078229A"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
    private interface IAudioEndpointVolume
    {
        [PreserveSig] int RegisterControlChangeNotify(IntPtr pNotify);
        [PreserveSig] int UnregisterControlChangeNotify(IntPtr pNotify);
        [PreserveSig] int GetChannelCount(out uint pnChannelCount);
        [PreserveSig] int SetMasterVolumeLevel(float fLevelDB, ref Guid pguidEventContext);
        [PreserveSig] int SetMasterVolumeLevelScalar(float fLevel, ref Guid pguidEventContext);
        [PreserveSig] int GetMasterVolumeLevel(out float pfLevelDB);
        [PreserveSig] int GetMasterVolumeLevelScalar(out float pfLevel);
        [PreserveSig] int SetChannelVolumeLevel(uint nChannel, float fLevelDB, ref Guid pguidEventContext);
        [PreserveSig] int SetChannelVolumeLevelScalar(uint nChannel, float fLevel, ref Guid pguidEventContext);
        [PreserveSig] int GetChannelVolumeLevel(uint nChannel, out float pfLevelDB);
        [PreserveSig] int GetChannelVolumeLevelScalar(uint nChannel, out float pfLevel);
        [PreserveSig] int SetMute([MarshalAs(UnmanagedType.Bool)] bool bMute, ref Guid pguidEventContext);
        [PreserveSig] int GetMute([MarshalAs(UnmanagedType.Bool)] out bool pbMute);
    }

    [StructLayout(LayoutKind.Sequential, CharSet = CharSet.Unicode, Pack = 1)]
    private struct WAVEOUTCAPS
    {
        public ushort wMid;
        public ushort wPid;
        public uint vDriverVersion;
        [MarshalAs(UnmanagedType.ByValTStr, SizeConst = 32)]
        public string szPname;
        public uint dwFormats;
        public ushort wChannels;
        public ushort wReserved1;
        public uint dwSupport;
    }

    [DllImport("winmm.dll", CharSet = CharSet.Unicode)]
    private static extern uint waveOutGetNumDevs();

    [DllImport("winmm.dll", CharSet = CharSet.Unicode)]
    private static extern uint waveOutGetDevCapsW(UIntPtr uDeviceID, out WAVEOUTCAPS pwoc, uint cbwoc);

    [DllImport("winmm.dll")]
    private static extern uint waveOutMessage(IntPtr hWaveOut, uint uMsg, out uint dwParam1, out uint dwParam2);

    private readonly Timer _poll = new(160);
    private readonly object _sync = new();
    private IMMDeviceEnumerator? _enumerator;
    private IAudioEndpointVolume? _endpoint;
    private string? _lastDeviceId;
    private DateTimeOffset _quietUntil = DateTimeOffset.UtcNow.AddSeconds(1);
    private DateTimeOffset _ownSetUntil = DateTimeOffset.MinValue;
    private bool _hasInitialRead;
    private bool _disposed;

    public event EventHandler? Changed;
    public event EventHandler? HudTriggered;
    public event EventHandler<string>? HeadphonesConnected;

    public double Volume { get; private set; } = 0.5;
    public bool Muted { get; private set; }
    public string OutputName { get; private set; } = "Speakers";

    public AudioService()
    {
        try
        {
            _enumerator = (IMMDeviceEnumerator)new MMDeviceEnumeratorCom();
        }
        catch { }

        _poll.Elapsed += (_, _) => Poll();
        Poll();
        _poll.Start();
    }

    private void Poll()
    {
        bool changed = false;
        bool hud = false;
        string? newHeadphones = null;

        lock (_sync)
        {
            try
            {
                if (_enumerator == null) return;
                if (_enumerator.GetDefaultAudioEndpoint(eRender, eMultimedia, out var device) != 0 || device == null)
                    return;

                try
                {
                    device.GetId(out var deviceId);
                    if (deviceId != _lastDeviceId)
                    {
                        bool hadPrevious = _lastDeviceId != null;
                        _lastDeviceId = deviceId;
                        _quietUntil = DateTimeOffset.UtcNow.AddMilliseconds(900);
                        ReleaseEndpoint();

                        var iid = typeof(IAudioEndpointVolume).GUID;
                        if (device.Activate(ref iid, CLSCTX_ALL, IntPtr.Zero, out var obj) == 0)
                            _endpoint = obj as IAudioEndpointVolume;

                        var friendly = ReadDefaultOutputName();
                        if (!string.IsNullOrWhiteSpace(friendly))
                        {
                            OutputName = friendly;
                            if (hadPrevious && LooksLikeHeadphones(friendly))
                                newHeadphones = friendly;
                        }
                        changed = true;
                    }
                }
                finally
                {
                    Marshal.ReleaseComObject(device);
                }

                if (_endpoint == null) return;
                if (_endpoint.GetMasterVolumeLevelScalar(out float vol) != 0) return;
                if (_endpoint.GetMute(out bool muted) != 0) return;

                double clamped = Math.Clamp(vol, 0, 1);
                bool valueChanged = Math.Abs(clamped - Volume) > 0.005 || muted != Muted;
                if (valueChanged)
                {
                    Volume = clamped;
                    Muted = muted;
                    changed = true;
                    if (_hasInitialRead
                        && DateTimeOffset.UtcNow > _quietUntil
                        && DateTimeOffset.UtcNow > _ownSetUntil)
                    {
                        hud = true;
                    }
                }
                _hasInitialRead = true;
            }
            catch
            {
                ReleaseEndpoint();
            }
        }

        if (newHeadphones != null) HeadphonesConnected?.Invoke(this, newHeadphones);
        if (changed) Changed?.Invoke(this, EventArgs.Empty);
        if (hud) HudTriggered?.Invoke(this, EventArgs.Empty);
    }

    public void SetVolume(double value)
    {
        double clamped = Math.Clamp(value, 0, 1);
        lock (_sync)
        {
            try
            {
                if (_endpoint == null) return;
                _ownSetUntil = DateTimeOffset.UtcNow.AddMilliseconds(350);
                var ctx = Guid.Empty;
                _endpoint.SetMasterVolumeLevelScalar((float)clamped, ref ctx);
                if (clamped > 0.001 && Muted)
                {
                    _endpoint.SetMute(false, ref ctx);
                    Muted = false;
                }
                Volume = clamped;
            }
            catch { }
        }
        Changed?.Invoke(this, EventArgs.Empty);
    }

    public void ToggleMute()
    {
        lock (_sync)
        {
            try
            {
                if (_endpoint == null) return;
                _ownSetUntil = DateTimeOffset.UtcNow.AddMilliseconds(350);
                bool next = !Muted;
                var ctx = Guid.Empty;
                _endpoint.SetMute(next, ref ctx);
                Muted = next;
            }
            catch { }
        }
        Changed?.Invoke(this, EventArgs.Empty);
    }

    public static List<string> ListOutputNames()
    {
        var names = new List<string>();
        try
        {
            uint count = waveOutGetNumDevs();
            uint sz = (uint)Marshal.SizeOf<WAVEOUTCAPS>();
            for (uint i = 0; i < count; i++)
            {
                if (waveOutGetDevCapsW(new UIntPtr(i), out var caps, sz) == 0
                    && !string.IsNullOrWhiteSpace(caps.szPname))
                {
                    names.Add(caps.szPname.Trim());
                }
            }
        }
        catch { }
        return names;
    }

    public static string ReadDefaultOutputName()
    {
        try
        {
            uint sz = (uint)Marshal.SizeOf<WAVEOUTCAPS>();
            if (waveOutMessage(new IntPtr(unchecked((int)WAVE_MAPPER)), DRVM_MAPPER_PREFERRED_GET, out uint preferredId, out _) == 0
                && preferredId != WAVE_MAPPER
                && waveOutGetDevCapsW(new UIntPtr(preferredId), out var caps, sz) == 0
                && !string.IsNullOrWhiteSpace(caps.szPname))
            {
                return caps.szPname.Trim();
            }
            if (waveOutGetNumDevs() > 0
                && waveOutGetDevCapsW(UIntPtr.Zero, out var first, sz) == 0
                && !string.IsNullOrWhiteSpace(first.szPname))
            {
                return first.szPname.Trim();
            }
        }
        catch { }
        return "Speakers";
    }

    private static bool LooksLikeHeadphones(string name)
    {
        var n = name.ToLowerInvariant();
        return n.Contains("headphone") || n.Contains("headset")
            || n.Contains("airpods") || n.Contains("beats")
            || n.Contains("buds") || n.Contains("earphone")
            || n.Contains("bluetooth");
    }

    public static void OpenSoundSettings()
    {
        try
        {
            Process.Start(new ProcessStartInfo("ms-settings:sound") { UseShellExecute = true });
        }
        catch { }
    }

    private void ReleaseEndpoint()
    {
        if (_endpoint != null)
        {
            try { Marshal.ReleaseComObject(_endpoint); } catch { }
            _endpoint = null;
        }
    }

    public void Dispose()
    {
        if (_disposed) return;
        _disposed = true;
        _poll.Dispose();
        lock (_sync)
        {
            ReleaseEndpoint();
            if (_enumerator != null)
            {
                try { Marshal.ReleaseComObject(_enumerator); } catch { }
                _enumerator = null;
            }
        }
    }
}
