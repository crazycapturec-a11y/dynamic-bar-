using System;
using System.Diagnostics;
using System.Net.Http;
using System.Reflection;
using System.Text.Json;
using System.Threading.Tasks;
using System.Timers;

namespace LidoxIsland;

/// <summary>
/// Checks GitHub for a newer win-v* release (matching Mac Updater).
/// </summary>
public sealed class UpdateChecker : IDisposable
{
    private const string Repo = "crazycapturec-a11y/dynamic-bar-";
    private static readonly HttpClient Http = new();

    private readonly Timer _every6Hours = new(TimeSpan.FromHours(6).TotalMilliseconds);
    private bool _disposed;

    public event EventHandler? Changed;

    public string? AvailableVersion { get; private set; }
    public string? ReleaseUrl { get; private set; }
    public string Status { get; private set; } = "";
    public bool HasUpdate => !string.IsNullOrWhiteSpace(AvailableVersion);

    public static string CurrentVersion
    {
        get
        {
            var v = Assembly.GetExecutingAssembly().GetName().Version;
            if (v == null) return "0.1";
            return v.Build > 0 ? $"{v.Major}.{v.Minor}.{v.Build}" : $"{v.Major}.{v.Minor}";
        }
    }

    public UpdateChecker()
    {
        Http.DefaultRequestHeaders.UserAgent.ParseAdd("LidoxIsland");
        Http.DefaultRequestHeaders.Accept.ParseAdd("application/vnd.github+json");
        _every6Hours.Elapsed += async (_, _) => await CheckAsync(manual: false);
        _every6Hours.Start();
    }

    public async Task CheckAsync(bool manual = false)
    {
        if (manual)
        {
            Status = "Checking for updates…";
            Changed?.Invoke(this, EventArgs.Empty);
        }

        try
        {
            var url = $"https://api.github.com/repos/{Repo}/releases?per_page=50";
            using var response = await Http.GetAsync(url);
            if (!response.IsSuccessStatusCode)
            {
                if (manual)
                {
                    Status = $"GitHub returned {(int)response.StatusCode}";
                    Changed?.Invoke(this, EventArgs.Empty);
                }
                return;
            }
            var json = await response.Content.ReadAsStringAsync();
            using var doc = JsonDocument.Parse(json);

            string? newest = null;
            string? newestUrl = null;
            foreach (var release in doc.RootElement.EnumerateArray())
            {
                if (release.TryGetProperty("draft", out var draft) && draft.GetBoolean()) continue;
                if (release.TryGetProperty("prerelease", out var pre) && pre.GetBoolean()) continue;
                if (!release.TryGetProperty("tag_name", out var tagEl)) continue;
                var tag = tagEl.GetString() ?? "";
                if (!tag.StartsWith("win-v", StringComparison.OrdinalIgnoreCase)) continue;
                var version = tag.Substring(5);
                if (!IsVersion(version)) continue;
                if (newest == null || Compare(version, newest) > 0)
                {
                    newest = version;
                    newestUrl = release.TryGetProperty("html_url", out var u) ? u.GetString() : null;
                }
            }

            if (newest != null && Compare(newest, CurrentVersion) > 0)
            {
                AvailableVersion = newest;
                ReleaseUrl = newestUrl;
                Status = $"Version {newest} is available";
            }
            else
            {
                AvailableVersion = null;
                ReleaseUrl = newestUrl;
                if (manual) Status = $"You're up to date ({CurrentVersion})";
            }
            Changed?.Invoke(this, EventArgs.Empty);
        }
        catch
        {
            if (manual)
            {
                Status = "Couldn't reach GitHub";
                Changed?.Invoke(this, EventArgs.Empty);
            }
        }
    }

    public void OpenReleasePage()
    {
        var url = ReleaseUrl ?? $"https://github.com/{Repo}/releases";
        try
        {
            Process.Start(new ProcessStartInfo(url) { UseShellExecute = true });
        }
        catch { }
    }

    internal static bool IsVersion(string value)
    {
        if (string.IsNullOrWhiteSpace(value)) return false;
        foreach (var part in value.Split('.'))
        {
            if (part.Length == 0) return false;
            foreach (var c in part)
                if (!char.IsDigit(c)) return false;
        }
        return true;
    }

    internal static int Compare(string a, string b)
    {
        var pa = a.Split('.');
        var pb = b.Split('.');
        var len = Math.Max(pa.Length, pb.Length);
        for (var i = 0; i < len; i++)
        {
            var na = i < pa.Length && int.TryParse(pa[i], out var x) ? x : 0;
            var nb = i < pb.Length && int.TryParse(pb[i], out var y) ? y : 0;
            if (na != nb) return na.CompareTo(nb);
        }
        return 0;
    }

    public void Dispose()
    {
        if (_disposed) return;
        _disposed = true;
        _every6Hours.Dispose();
    }
}
