using System;
using System.IO;
using System.Text.Json;
using Microsoft.Win32;

namespace LidoxIsland;

/// <summary>
/// Settings, saved as JSON under %LocalAppData%\LidoxIsland\prefs.json.
/// Every change applies straight away, matching Mac Prefs.
/// </summary>
public sealed class Prefs
{
    private static readonly string Folder =
        Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "LidoxIsland");
    private static readonly string FilePath = Path.Combine(Folder, "prefs.json");
    private const string RunKey = @"Software\Microsoft\Windows\CurrentVersion\Run";
    private const string RunValue = "LidoxIsland";

    public event EventHandler? Changed;

    public bool StartWithWindows { get; set; }
    public string IslandLook { get; set; } = "glass"; // "glass" | "black"
    public double GlassTint { get; set; } = 0.35;
    public string MotionStyle { get; set; } = "ios";  // "smooth" | "ios" | "bouncy"
    public string MotionSpeed { get; set; } = "normal"; // "slow" | "normal" | "fast"

    public bool Music { get; set; } = true;
    public bool Charging { get; set; } = true;
    public bool Hud { get; set; } = true;
    public bool Shelf { get; set; } = true;
    public bool Headphones { get; set; } = true;
    public bool PrivacyDots { get; set; } = true;
    public bool Focus { get; set; } = true;

    public bool HoverToOpen { get; set; } = true;
    public bool HideWhenIdle { get; set; } = false;
    public bool TimerSound { get; set; } = true;
    public bool CheckUpdates { get; set; } = true;

    public string BackgroundKind { get; set; } = "off"; // "off" | "artwork" | "image"
    public string BackgroundPath { get; set; } = "";
    public double BackgroundDim { get; set; } = 0.4;
    public string BackgroundWhen { get; set; } = "open"; // "open" | "always"

    public double SpeedFactor => MotionSpeed switch
    {
        "slow" => 0.65,
        "fast" => 1.5,
        _ => 1.0,
    };

    public Prefs()
    {
        Load();
        StartWithWindows = ReadRunKey();
    }

    private void Load()
    {
        try
        {
            if (!File.Exists(FilePath)) return;
            var json = File.ReadAllText(FilePath);
            using var doc = JsonDocument.Parse(json);
            var r = doc.RootElement;
            if (r.TryGetProperty("islandLook", out var il) && il.ValueKind == JsonValueKind.String) IslandLook = il.GetString() ?? "glass";
            if (r.TryGetProperty("glassTint", out var gt) && gt.ValueKind == JsonValueKind.Number) GlassTint = Math.Clamp(gt.GetDouble(), 0, 1);
            if (r.TryGetProperty("motionStyle", out var ms) && ms.ValueKind == JsonValueKind.String) MotionStyle = ms.GetString() ?? "ios";
            if (r.TryGetProperty("motionSpeed", out var msp) && msp.ValueKind == JsonValueKind.String) MotionSpeed = msp.GetString() ?? "normal";

            if (r.TryGetProperty("music", out var m) && m.ValueKind is JsonValueKind.True or JsonValueKind.False) Music = m.GetBoolean();
            if (r.TryGetProperty("charging", out var c) && c.ValueKind is JsonValueKind.True or JsonValueKind.False) Charging = c.GetBoolean();
            if (r.TryGetProperty("hud", out var h) && h.ValueKind is JsonValueKind.True or JsonValueKind.False) Hud = h.GetBoolean();
            if (r.TryGetProperty("shelf", out var sh) && sh.ValueKind is JsonValueKind.True or JsonValueKind.False) Shelf = sh.GetBoolean();
            if (r.TryGetProperty("headphones", out var hp) && hp.ValueKind is JsonValueKind.True or JsonValueKind.False) Headphones = hp.GetBoolean();
            if (r.TryGetProperty("privacyDots", out var pd) && pd.ValueKind is JsonValueKind.True or JsonValueKind.False) PrivacyDots = pd.GetBoolean();
            if (r.TryGetProperty("focus", out var fc) && fc.ValueKind is JsonValueKind.True or JsonValueKind.False) Focus = fc.GetBoolean();

            if (r.TryGetProperty("hoverToOpen", out var ho) && ho.ValueKind is JsonValueKind.True or JsonValueKind.False) HoverToOpen = ho.GetBoolean();
            if (r.TryGetProperty("hideWhenIdle", out var hi) && hi.ValueKind is JsonValueKind.True or JsonValueKind.False) HideWhenIdle = hi.GetBoolean();
            if (r.TryGetProperty("timerSound", out var ts) && ts.ValueKind is JsonValueKind.True or JsonValueKind.False) TimerSound = ts.GetBoolean();
            if (r.TryGetProperty("checkUpdates", out var cu) && cu.ValueKind is JsonValueKind.True or JsonValueKind.False) CheckUpdates = cu.GetBoolean();

            if (r.TryGetProperty("backgroundKind", out var bk) && bk.ValueKind == JsonValueKind.String) BackgroundKind = bk.GetString() ?? "off";
            if (r.TryGetProperty("backgroundPath", out var bp) && bp.ValueKind == JsonValueKind.String) BackgroundPath = bp.GetString() ?? "";
            if (r.TryGetProperty("backgroundDim", out var bd) && bd.ValueKind == JsonValueKind.Number) BackgroundDim = Math.Clamp(bd.GetDouble(), 0, 0.85);
            if (r.TryGetProperty("backgroundWhen", out var bw) && bw.ValueKind == JsonValueKind.String) BackgroundWhen = bw.GetString() ?? "open";
        }
        catch
        {
            // Corrupt prefs: keep defaults, next Save rewrites cleanly.
        }
    }

    public void Save()
    {
        try
        {
            Directory.CreateDirectory(Folder);
            var json = JsonSerializer.Serialize(new
            {
                islandLook = IslandLook,
                glassTint = GlassTint,
                motionStyle = MotionStyle,
                motionSpeed = MotionSpeed,
                music = Music,
                charging = Charging,
                hud = Hud,
                shelf = Shelf,
                headphones = Headphones,
                privacyDots = PrivacyDots,
                focus = Focus,
                hoverToOpen = HoverToOpen,
                hideWhenIdle = HideWhenIdle,
                timerSound = TimerSound,
                checkUpdates = CheckUpdates,
                backgroundKind = BackgroundKind,
                backgroundPath = BackgroundPath,
                backgroundDim = BackgroundDim,
                backgroundWhen = BackgroundWhen,
            });
            File.WriteAllText(FilePath, json);
        }
        catch { }
        Changed?.Invoke(this, EventArgs.Empty);
    }

    private static bool ReadRunKey()
    {
        try
        {
            using var key = Registry.CurrentUser.OpenSubKey(RunKey);
            return key?.GetValue(RunValue) != null;
        }
        catch { return false; }
    }

    /// <summary>Writes or removes the Run-key entry for this exe.</summary>
    public void ApplyStartWithWindows()
    {
        try
        {
            using var key = Registry.CurrentUser.OpenSubKey(RunKey, writable: true)
                ?? Registry.CurrentUser.CreateSubKey(RunKey);
            if (StartWithWindows)
            {
                var exe = Environment.ProcessPath ?? "";
                if (!string.IsNullOrWhiteSpace(exe))
                    key.SetValue(RunValue, $"\"{exe}\"");
            }
            else
            {
                key.DeleteValue(RunValue, throwOnMissingValue: false);
            }
        }
        catch { }
    }
}
