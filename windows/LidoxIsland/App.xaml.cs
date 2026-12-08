using System.Windows;

namespace LidoxIsland;

/// <summary>Entry point. The island is the only window, so closing it ends the app.</summary>
public partial class App : Application
{
    protected override void OnStartup(StartupEventArgs e)
    {
        base.OnStartup(e);
        // One instance only: a second launch just brings the island forward.
        var existing = FindExisting();
        if (existing != null)
        {
            existing.Activate();
            Shutdown();
        }
    }

    private static IslandWindow? FindExisting()
    {
        foreach (Window window in Current.Windows)
        {
            if (window is IslandWindow island) return island;
        }
        return null;
    }
}
