using System;
using System.IO;
using System.Windows;
using Microsoft.Win32;

namespace LidoxIsland;

/// <summary>Tabbed settings window matching Mac SettingsView.</summary>
public partial class SettingsWindow : Window
{
    private readonly Prefs _prefs;
    private readonly UpdateChecker _updates;
    private bool _loading = true;

    public SettingsWindow(Prefs prefs, UpdateChecker updates)
    {
        InitializeComponent();
        _prefs = prefs;
        _updates = updates;

        VersionText.Text = $"Version {UpdateChecker.CurrentVersion}";
        UpdateStatusText.Text = _updates.Status;
        _updates.Changed += (_, _) => Dispatcher.Invoke(() =>
        {
            UpdateStatusText.Text = _updates.Status;
            UpdateButton.Content = _updates.HasUpdate
                ? $"Download {_updates.AvailableVersion}"
                : "Check for updates";
        });

        LoadValues();
        WireEvents();
        _loading = false;
    }

    private void LoadValues()
    {
        LookGlassRadio.IsChecked = _prefs.IslandLook == "glass";
        LookBlackRadio.IsChecked = _prefs.IslandLook == "black";
        GlassTintSlider.Value = _prefs.GlassTint;
        GlassTintRow.Visibility = _prefs.IslandLook == "glass" ? Visibility.Visible : Visibility.Collapsed;

        MusicBox.IsChecked = _prefs.Music;
        ChargingBox.IsChecked = _prefs.Charging;
        HudBox.IsChecked = _prefs.Hud;
        ShelfBox.IsChecked = _prefs.Shelf;
        HeadphonesBox.IsChecked = _prefs.Headphones;
        PrivacyBox.IsChecked = _prefs.PrivacyDots;
        FocusBox.IsChecked = _prefs.Focus;
        HoverToOpenBox.IsChecked = _prefs.HoverToOpen;
        HideWhenIdleBox.IsChecked = _prefs.HideWhenIdle;
        TimerSoundBox.IsChecked = _prefs.TimerSound;
        StartWithWindowsBox.IsChecked = _prefs.StartWithWindows;
        CheckUpdatesBox.IsChecked = _prefs.CheckUpdates;

        MotionSmoothRadio.IsChecked = _prefs.MotionStyle == "smooth";
        MotionIosRadio.IsChecked = _prefs.MotionStyle == "ios";
        MotionBouncyRadio.IsChecked = _prefs.MotionStyle == "bouncy";

        SpeedSlowRadio.IsChecked = _prefs.MotionSpeed == "slow";
        SpeedNormalRadio.IsChecked = _prefs.MotionSpeed == "normal";
        SpeedFastRadio.IsChecked = _prefs.MotionSpeed == "fast";

        BgOffRadio.IsChecked = _prefs.BackgroundKind == "off";
        BgArtworkRadio.IsChecked = _prefs.BackgroundKind == "artwork";
        BgImageRadio.IsChecked = _prefs.BackgroundKind == "image";
        BgImageControls.Visibility = _prefs.BackgroundKind == "image" ? Visibility.Visible : Visibility.Collapsed;
        BgPathLabel.Text = string.IsNullOrWhiteSpace(_prefs.BackgroundPath)
            ? "None"
            : Path.GetFileName(_prefs.BackgroundPath);

        BgWhenOpenRadio.IsChecked = _prefs.BackgroundWhen == "open";
        BgWhenAlwaysRadio.IsChecked = _prefs.BackgroundWhen == "always";
        BgDimSlider.Value = _prefs.BackgroundDim;
        BgDimText.Text = $"{(int)Math.Round(_prefs.BackgroundDim * 100)}%";
    }

    private void WireEvents()
    {
        LookGlassRadio.Checked += (_, _) => Save(() =>
        {
            _prefs.IslandLook = "glass";
            GlassTintRow.Visibility = Visibility.Visible;
        });
        LookBlackRadio.Checked += (_, _) => Save(() =>
        {
            _prefs.IslandLook = "black";
            GlassTintRow.Visibility = Visibility.Collapsed;
        });
        GlassTintSlider.ValueChanged += (_, _) => Save(() => _prefs.GlassTint = GlassTintSlider.Value);

        MusicBox.Click += (_, _) => Save(() => _prefs.Music = MusicBox.IsChecked == true);
        ChargingBox.Click += (_, _) => Save(() => _prefs.Charging = ChargingBox.IsChecked == true);
        HudBox.Click += (_, _) => Save(() => _prefs.Hud = HudBox.IsChecked == true);
        ShelfBox.Click += (_, _) => Save(() => _prefs.Shelf = ShelfBox.IsChecked == true);
        HeadphonesBox.Click += (_, _) => Save(() => _prefs.Headphones = HeadphonesBox.IsChecked == true);
        PrivacyBox.Click += (_, _) => Save(() => _prefs.PrivacyDots = PrivacyBox.IsChecked == true);
        FocusBox.Click += (_, _) => Save(() => _prefs.Focus = FocusBox.IsChecked == true);
        HoverToOpenBox.Click += (_, _) => Save(() => _prefs.HoverToOpen = HoverToOpenBox.IsChecked == true);
        HideWhenIdleBox.Click += (_, _) => Save(() => _prefs.HideWhenIdle = HideWhenIdleBox.IsChecked == true);
        TimerSoundBox.Click += (_, _) => Save(() => _prefs.TimerSound = TimerSoundBox.IsChecked == true);
        CheckUpdatesBox.Click += (_, _) => Save(() => _prefs.CheckUpdates = CheckUpdatesBox.IsChecked == true);
        StartWithWindowsBox.Click += (_, _) => Save(() =>
        {
            _prefs.StartWithWindows = StartWithWindowsBox.IsChecked == true;
            _prefs.ApplyStartWithWindows();
        });

        MotionSmoothRadio.Checked += (_, _) => Save(() => _prefs.MotionStyle = "smooth");
        MotionIosRadio.Checked += (_, _) => Save(() => _prefs.MotionStyle = "ios");
        MotionBouncyRadio.Checked += (_, _) => Save(() => _prefs.MotionStyle = "bouncy");

        SpeedSlowRadio.Checked += (_, _) => Save(() => _prefs.MotionSpeed = "slow");
        SpeedNormalRadio.Checked += (_, _) => Save(() => _prefs.MotionSpeed = "normal");
        SpeedFastRadio.Checked += (_, _) => Save(() => _prefs.MotionSpeed = "fast");

        BgOffRadio.Checked += (_, _) => Save(() =>
        {
            _prefs.BackgroundKind = "off";
            BgImageControls.Visibility = Visibility.Collapsed;
        });
        BgArtworkRadio.Checked += (_, _) => Save(() =>
        {
            _prefs.BackgroundKind = "artwork";
            BgImageControls.Visibility = Visibility.Collapsed;
        });
        BgImageRadio.Checked += (_, _) => Save(() =>
        {
            _prefs.BackgroundKind = "image";
            BgImageControls.Visibility = Visibility.Visible;
        });
        BgWhenOpenRadio.Checked += (_, _) => Save(() => _prefs.BackgroundWhen = "open");
        BgWhenAlwaysRadio.Checked += (_, _) => Save(() => _prefs.BackgroundWhen = "always");
        BgDimSlider.ValueChanged += (_, _) => Save(() =>
        {
            _prefs.BackgroundDim = BgDimSlider.Value;
            BgDimText.Text = $"{(int)Math.Round(BgDimSlider.Value * 100)}%";
        });
    }

    private void Save(Action update)
    {
        if (_loading) return;
        update();
        _prefs.Save();
    }

    private void OnChooseBgImage(object sender, RoutedEventArgs e)
    {
        var dlg = new OpenFileDialog
        {
            Title = "Choose island background image",
            Filter = "Images|*.png;*.jpg;*.jpeg;*.webp;*.bmp",
        };
        if (dlg.ShowDialog() == true)
        {
            _prefs.BackgroundPath = dlg.FileName;
            _prefs.BackgroundKind = "image";
            BgImageRadio.IsChecked = true;
            BgPathLabel.Text = Path.GetFileName(dlg.FileName);
            _prefs.Save();
        }
    }

    private void OnClearBgImage(object sender, RoutedEventArgs e)
    {
        _prefs.BackgroundPath = "";
        BgPathLabel.Text = "None";
        _prefs.Save();
    }

    private async void OnCheckUpdates(object sender, RoutedEventArgs e)
    {
        if (_updates.HasUpdate)
        {
            _updates.OpenReleasePage();
            return;
        }
        UpdateButton.IsEnabled = false;
        await _updates.CheckAsync(manual: true);
        UpdateButton.IsEnabled = true;
    }

    private void OnQuit(object sender, RoutedEventArgs e) => Application.Current.Shutdown();
    private void OnClose(object sender, RoutedEventArgs e) => Close();
}
