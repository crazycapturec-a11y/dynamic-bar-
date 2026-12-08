using System;
using System.Threading;
using System.Threading.Tasks;
using System.Windows;

namespace LidoxIsland;

/// <summary>
/// Entry point. Keeps the app alive in the system tray until Quit is chosen.
/// </summary>
public partial class App : Application
{
    private static Mutex? _mutex;
    private TrayIcon? _tray;
    private IslandWindow? _island;
    private SettingsWindow? _settings;
    private readonly Prefs _prefs = new();
    private readonly ShelfService _shelf = new();
    private readonly UpdateChecker _updates = new();

    protected override void OnStartup(StartupEventArgs e)
    {
        base.OnStartup(e);

        _mutex = new Mutex(initiallyOwned: true, name: @"Global\LidoxIsland", out var createdNew);
        if (!createdNew)
        {
            Shutdown();
            return;
        }

        _island = new IslandWindow(_prefs, _updates, _shelf);
        _island.SettingsRequested += (_, _) => ShowSettings();
        _island.Show();

        _tray = new TrayIcon(_prefs);
        _tray.OpenRequested += (_, _) => _island.Open();
        _tray.StartTimerRequested += (_, _) => _island.StartQuickTimer(5);
        _tray.ClearShelfRequested += (_, _) => _shelf.Clear();
        _tray.SettingsRequested += (_, _) => ShowSettings();
        _tray.UpdateCheckRequested += async (_, _) =>
        {
            await _updates.CheckAsync(manual: true);
            if (_updates.HasUpdate) _updates.OpenReleasePage();
        };
        _tray.QuitRequested += (_, _) => Shutdown();
        _prefs.Changed += (_, _) => _tray.SyncStartWithWindows(_prefs.StartWithWindows);

        if (_prefs.CheckUpdates)
        {
            _ = Task.Run(async () =>
            {
                await Task.Delay(6000);
                await _updates.CheckAsync(manual: false);
            });
        }
    }

    private void ShowSettings()
    {
        if (_settings != null)
        {
            _settings.Activate();
            return;
        }
        _settings = new SettingsWindow(_prefs, _updates);
        _settings.Closed += (_, _) => _settings = null;
        _settings.Show();
    }

    protected override void OnExit(ExitEventArgs e)
    {
        _tray?.Dispose();
        _island?.Dispose();
        _updates.Dispose();
        _mutex?.Dispose();
        base.OnExit(e);
    }
}
