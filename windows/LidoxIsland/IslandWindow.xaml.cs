using System;
using System.Diagnostics;
using System.IO;
using System.Runtime.InteropServices;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Input;
using System.Windows.Interop;
using System.Windows.Media;
using System.Windows.Media.Animation;
using System.Windows.Media.Imaging;
using System.Windows.Shapes;
using System.Windows.Threading;
using Microsoft.Win32;

namespace LidoxIsland;

/// <summary>
/// Borderless, transparent, always-on-top capsule at the top centre of the
/// primary work area. Mirrors Mac IslandView + IslandPanel:
/// - Click-through when the pointer is outside; interactive immediately on entry.
/// - Compact pill priority: Notice -> Headphones -> HUD -> Focus -> Charging ->
///   Playing Music -> Timer -> Paused Music -> Low Battery -> Privacy Dots -> Clock.
/// - Expanded card with Home (Music + Seek + Volume/Brightness), Timer, and Shelf tabs.
/// </summary>
public partial class IslandWindow : Window, IDisposable
{
    private enum Presentation
    {
        Hidden, Idle, Privacy, LowBattery, Music, Timer, Charging, Focus, Hud, Headphones, Notice, Expanded
    }

    private enum IslandTab
    {
        Home, Timer, Shelf
    }

    private enum HudKind
    {
        Volume, Brightness
    }

    private const int GWL_EXSTYLE = -20;
    private const int WS_EX_TRANSPARENT = 0x20;
    private const int WS_EX_NOACTIVATE = 0x08000000;
    private const int VK_LBUTTON = 0x01;

    [StructLayout(LayoutKind.Sequential)]
    private struct POINT
    {
        public int X;
        public int Y;
    }

    [DllImport("user32.dll", SetLastError = true)]
    private static extern int GetWindowLong(IntPtr hWnd, int nIndex);

    [DllImport("user32.dll", SetLastError = true)]
    private static extern int SetWindowLong(IntPtr hWnd, int nIndex, int dwNewLong);

    [DllImport("user32.dll")]
    private static extern bool GetCursorPos(out POINT lpPoint);

    [DllImport("user32.dll")]
    private static extern short GetAsyncKeyState(int vKey);

    private readonly DispatcherTimer _clock = new() { Interval = TimeSpan.FromMilliseconds(500) };
    private readonly DispatcherTimer _pointerTimer = new() { Interval = TimeSpan.FromMilliseconds(33) };
    private readonly DispatcherTimer _barsTimer = new() { Interval = TimeSpan.FromMilliseconds(55) };

    private readonly NowPlaying _nowPlaying = new();
    private readonly TimerService _timer = new();
    private readonly BatteryService _battery = new();
    private readonly AudioService _audio = new();
    private readonly BrightnessService _brightness = new();
    private readonly PrivacyService _privacy = new();
    private readonly FocusService _focus = new();
    private readonly ShelfService _shelf;
    private readonly Prefs _prefs;
    private readonly UpdateChecker _updates;

    private bool _open;
    private IslandTab _tab = IslandTab.Home;
    private bool _clickThrough = true;
    private double _targetW = 176;
    private double _targetH = 36;

    // Transient pills & banners
    private DateTimeOffset _chargingUntil = DateTimeOffset.MinValue;
    private DateTimeOffset _hudUntil = DateTimeOffset.MinValue;
    private HudKind _hudKind = HudKind.Volume;
    private DateTimeOffset _focusUntil = DateTimeOffset.MinValue;
    private bool _focusState;
    private DateTimeOffset _headphonesUntil = DateTimeOffset.MinValue;
    private string _headphonesName = "";
    private DateTimeOffset _noticeUntil = DateTimeOffset.MinValue;
    private string _noticeTitle = "";
    private string _noticeBody = "";
    private bool _noticeIsUpdate;

    // Pointer hover & slider dragging state
    private bool _pointerInside;
    private DateTimeOffset _hoverEnterAt;
    private DateTimeOffset _hoverLeaveAt;
    private bool _wasLeftDown;
    private bool _contextMenuOpen;
    private string? _dragging; // "seek" | "brightness" | "volume"
    private double _seekPreviewFraction;
    private Point _shelfDragStart;
    private string? _shelfDragPath;
    private string? _cachedBackdropPath;
    private BitmapSource? _cachedBackdropImage;
    private bool _disposed;

    public event EventHandler? SettingsRequested;

    public IslandWindow(Prefs prefs, UpdateChecker updates, ShelfService shelf)
    {
        _prefs = prefs;
        _updates = updates;
        _shelf = shelf;
        InitializeComponent();

        Loaded += (_, _) =>
        {
            Centre();
            ApplyBackdropAndLook();
            RebuildShelfUi();
            Refresh();
            SetClickThrough(true);
            _pointerTimer.Start();
        };

        SizeChanged += (_, _) =>
        {
            Centre();
            RoundAndClip();
        };

        Closed += (_, _) => Dispose();
        SystemEvents.DisplaySettingsChanged += (_, _) => Dispatcher.Invoke(Centre);

        _nowPlaying.Changed += (_, _) => Dispatcher.Invoke(() =>
        {
            UpdateBarsTimer();
            ApplyBackdropAndLook();
            Refresh();
        });
        _nowPlaying.Start();

        _timer.Changed += (_, _) => Dispatcher.Invoke(Refresh);
        _timer.Finished += (_, _) => Dispatcher.Invoke(() =>
        {
            if (_prefs.TimerSound) TimerService.PlayFinishedSound();
            ShowNotice("Timer", "Time's up.", isUpdate: false, seconds: 5.5);
        });

        _battery.Changed += (_, _) => Dispatcher.Invoke(Refresh);
        _battery.ChargingStarted += (_, _) => Dispatcher.Invoke(() =>
        {
            if (!_prefs.Charging) return;
            _chargingUntil = DateTimeOffset.UtcNow.AddSeconds(3.5);
            Refresh();
        });

        _audio.Changed += (_, _) => Dispatcher.Invoke(Refresh);
        _audio.HudTriggered += (_, _) => Dispatcher.Invoke(() =>
        {
            if (!_prefs.Hud || _open) return;
            _hudKind = HudKind.Volume;
            _hudUntil = DateTimeOffset.UtcNow.AddSeconds(1.6);
            Refresh();
        });
        _audio.HeadphonesConnected += (_, name) => Dispatcher.Invoke(() =>
        {
            if (!_prefs.Headphones) return;
            _headphonesName = name;
            _headphonesUntil = DateTimeOffset.UtcNow.AddSeconds(4.5);
            Refresh();
        });

        _brightness.Changed += (_, _) => Dispatcher.Invoke(Refresh);
        _brightness.HudTriggered += (_, _) => Dispatcher.Invoke(() =>
        {
            if (!_prefs.Hud || _open) return;
            _hudKind = HudKind.Brightness;
            _hudUntil = DateTimeOffset.UtcNow.AddSeconds(1.6);
            Refresh();
        });

        _privacy.Changed += (_, _) => Dispatcher.Invoke(Refresh);
        _focus.FocusChanged += (_, on) => Dispatcher.Invoke(() =>
        {
            if (!_prefs.Focus) return;
            _focusState = on;
            _focusUntil = DateTimeOffset.UtcNow.AddSeconds(2.5);
            Refresh();
        });

        _shelf.Changed += (_, _) => Dispatcher.Invoke(RebuildShelfUi);
        _updates.Changed += (_, _) => Dispatcher.Invoke(() =>
        {
            if (_updates.HasUpdate && !string.IsNullOrWhiteSpace(_updates.AvailableVersion))
            {
                ShowNotice("Update ready", $"Lidox Island {_updates.AvailableVersion} is available. Click to download.", isUpdate: true, seconds: 6.0);
            }
            Refresh();
        });

        _prefs.Changed += (_, _) => Dispatcher.Invoke(() =>
        {
            _cachedBackdropPath = null;
            ApplyBackdropAndLook();
            Refresh();
        });

        _clock.Tick += (_, _) => Refresh();
        _clock.Start();

        _pointerTimer.Tick += (_, _) => TrackPointer();
        _barsTimer.Tick += (_, _) => AnimateEqualizerBars();
    }

    public void Open(bool timerTab = false)
    {
        if (timerTab) _tab = IslandTab.Timer;
        SetOpen(true);
    }

    public void StartQuickTimer(int minutes)
    {
        _timer.Start(TimeSpan.FromMinutes(minutes));
        Refresh();
    }

    private void ShowNotice(string title, string body, bool isUpdate, double seconds)
    {
        _noticeTitle = title;
        _noticeBody = body;
        _noticeIsUpdate = isUpdate;
        _noticeUntil = DateTimeOffset.UtcNow.AddSeconds(seconds);
        Refresh();
    }

    private Presentation PickPresentation()
    {
        if (_open) return Presentation.Expanded;
        var now = DateTimeOffset.UtcNow;
        if (_noticeUntil > now) return Presentation.Notice;
        if (_headphonesUntil > now) return Presentation.Headphones;
        if (_hudUntil > now && _prefs.Hud) return Presentation.Hud;
        if (_focusUntil > now && _prefs.Focus) return Presentation.Focus;
        if (_chargingUntil > now && _prefs.Charging && _battery.HasBattery) return Presentation.Charging;
        if (_prefs.Music && _nowPlaying.IsPlaying) return Presentation.Music;
        if (_timer.IsRunning) return Presentation.Timer;
        if (_prefs.Music && _nowPlaying.HasTrack) return Presentation.Music;
        if (_battery.HasBattery && _battery.Level >= 0 && _battery.Level <= 20 && !_battery.IsPluggedIn) return Presentation.LowBattery;
        if (_prefs.PrivacyDots && _privacy.AnyActive) return Presentation.Privacy;
        if (_prefs.HideWhenIdle) return Presentation.Hidden;
        return Presentation.Idle;
    }

    private (double W, double H) SizeFor(Presentation p) => p switch
    {
        Presentation.Hidden => (150, 8),
        Presentation.Idle => (176, 36),
        Presentation.Privacy => (196, 36),
        Presentation.LowBattery => (216, 36),
        Presentation.Music => _timer.IsRunning ? (294, 36) : (254, 36),
        Presentation.Timer => (238, 36),
        Presentation.Charging => (258, 36),
        Presentation.Focus => (240, 36),
        Presentation.Hud => (274, 36),
        Presentation.Headphones => (336, 74),
        Presentation.Notice => (344, 78),
        Presentation.Expanded => (560, 190),
        _ => (176, 36),
    };

    private void Centre()
    {
        var area = SystemParameters.WorkArea;
        double w = ActualWidth > 0 ? ActualWidth : Width;
        Left = area.Left + (area.Width - w) / 2;
        Top = area.Top + 6;
    }

    private void RoundAndClip()
    {
        double h = ActualHeight > 0 ? ActualHeight : Height;
        double w = ActualWidth > 0 ? ActualWidth : Width;
        double radius = Math.Min(h / 2, 26);
        Capsule.CornerRadius = new CornerRadius(radius);
        Rim.CornerRadius = new CornerRadius(radius);
        NoticeOutline.CornerRadius = new CornerRadius(radius);

        if (w > 0 && h > 0)
        {
            ClipRoot.Clip = new RectangleGeometry(new Rect(0, 0, w, h), radius, radius);
        }
    }

    private void ApplyBackdropAndLook()
    {
        bool large = _open || PickPresentation() is Presentation.Headphones or Presentation.Notice;
        bool glassy = large && _prefs.IslandLook == "glass";

        if (glassy)
        {
            byte alpha = (byte)Math.Clamp((int)Math.Round((0.72 + 0.22 * _prefs.GlassTint) * 255), 140, 245);
            Capsule.Background = new SolidColorBrush(Color.FromArgb(alpha, 10, 13, 19));
            Rim.BorderThickness = new Thickness(1.2);
        }
        else
        {
            Capsule.Background = new SolidColorBrush(Color.FromRgb(5, 6, 8));
            Rim.BorderThickness = new Thickness(1.0);
        }

        bool showBg = _prefs.BackgroundKind != "off"
            && (_open || (_prefs.BackgroundWhen == "always" && PickPresentation() != Presentation.Hidden));

        if (!showBg)
        {
            BackdropLayer.Visibility = Visibility.Collapsed;
            return;
        }

        BitmapSource? bgSource = null;
        if (_prefs.BackgroundKind == "artwork")
        {
            bgSource = _nowPlaying.Artwork;
        }
        else if (_prefs.BackgroundKind == "image" && !string.IsNullOrWhiteSpace(_prefs.BackgroundPath))
        {
            bgSource = LoadCustomBackdrop(_prefs.BackgroundPath);
        }

        if (bgSource == null)
        {
            BackdropLayer.Visibility = Visibility.Collapsed;
            return;
        }

        BackdropImage.Source = bgSource;
        byte dimAlpha = (byte)Math.Clamp((int)Math.Round(_prefs.BackgroundDim * 255), 0, 230);
        BackdropDim.Background = new SolidColorBrush(Color.FromArgb(dimAlpha, 0, 0, 0));
        BackdropLayer.Visibility = Visibility.Visible;
    }

    private BitmapSource? LoadCustomBackdrop(string path)
    {
        if (string.Equals(_cachedBackdropPath, path, StringComparison.OrdinalIgnoreCase) && _cachedBackdropImage != null)
            return _cachedBackdropImage;
        try
        {
            if (!File.Exists(path)) return null;
            var bmp = new BitmapImage();
            bmp.BeginInit();
            bmp.CacheOption = BitmapCacheOption.OnLoad;
            bmp.DecodePixelWidth = 560;
            bmp.UriSource = new Uri(path, UriKind.Absolute);
            bmp.EndInit();
            bmp.Freeze();
            _cachedBackdropPath = path;
            _cachedBackdropImage = bmp;
            return bmp;
        }
        catch
        {
            return null;
        }
    }

    private void SetClickThrough(bool enabled)
    {
        if (_clickThrough == enabled) return;
        try
        {
            var handle = new WindowInteropHelper(this).Handle;
            if (handle == IntPtr.Zero) return;
            var ex = GetWindowLong(handle, GWL_EXSTYLE);
            var next = enabled
                ? ex | WS_EX_TRANSPARENT | WS_EX_NOACTIVATE
                : (ex & ~WS_EX_TRANSPARENT) | WS_EX_NOACTIVATE;
            SetWindowLong(handle, GWL_EXSTYLE, next);
            _clickThrough = enabled;
        }
        catch { }
    }

    private void TrackPointer()
    {
        if (PresentationSource.FromVisual(this) == null) return;
        if (!GetCursorPos(out var pt)) return;

        Point local;
        try
        {
            local = PointFromScreen(new Point(pt.X, pt.Y));
        }
        catch
        {
            return;
        }

        double w = ActualWidth > 0 ? ActualWidth : Width;
        double h = ActualHeight > 0 ? ActualHeight : Height;
        bool inside = local.X >= -6 && local.X <= w + 6 && local.Y >= -6 && local.Y <= h + 8;

        bool leftDown = (GetAsyncKeyState(VK_LBUTTON) & 0x8000) != 0;
        bool leftPressedNow = leftDown && !_wasLeftDown;
        _wasLeftDown = leftDown;

        // If dragging files near the top centre, temporarily accept drop hit-testing.
        bool dragDropZone = _prefs.Shelf && leftDown && !_open
            && local.Y >= -10 && local.Y <= 90
            && local.X >= -140 && local.X <= w + 140;

        if (_dragging != null || _contextMenuOpen)
        {
            inside = true;
        }

        SetClickThrough(!(inside || dragDropZone));

        var now = DateTimeOffset.UtcNow;
        if (inside != _pointerInside)
        {
            _pointerInside = inside;
            if (inside)
            {
                _hoverEnterAt = now;
                _hoverLeaveAt = default;
            }
            else
            {
                _hoverLeaveAt = now;
            }
        }

        if (_prefs.HoverToOpen)
        {
            if (!_open && inside && PickPresentation() != Presentation.Notice
                && (now - _hoverEnterAt).TotalMilliseconds >= 180)
            {
                SetOpen(true);
            }
            else if (_open && !inside && _hoverLeaveAt != default
                && (now - _hoverLeaveAt).TotalMilliseconds >= 550)
            {
                SetOpen(false);
            }
        }

        if (_open && !inside && leftPressedNow && !_contextMenuOpen && _dragging == null)
        {
            SetOpen(false);
        }
    }

    private void AnimateSize(double w, double h)
    {
        if (Math.Abs(_targetW - w) < 0.5 && Math.Abs(_targetH - h) < 0.5) return;
        _targetW = w;
        _targetH = h;

        double baseMs = (_open || PickPresentation() is Presentation.Headphones or Presentation.Notice) ? 440 : 340;
        var duration = TimeSpan.FromMilliseconds(baseMs / _prefs.SpeedFactor);

        IEasingFunction ease = _prefs.MotionStyle switch
        {
            "smooth" => new CubicEase { EasingMode = EasingMode.EaseOut },
            "bouncy" => new ElasticEase { Oscillations = 1, Springiness = 3.8, EasingMode = EasingMode.EaseOut },
            _ => new ElasticEase { Oscillations = 1, Springiness = 6.2, EasingMode = EasingMode.EaseOut },
        };

        BeginAnimation(WidthProperty, new DoubleAnimation(w, duration) { EasingFunction = ease });
        BeginAnimation(HeightProperty, new DoubleAnimation(h, duration) { EasingFunction = ease });
    }

    private void SetOpen(bool open)
    {
        if (_open == open) return;
        _open = open;
        if (!open) _tab = IslandTab.Home;
        ApplyBackdropAndLook();
        Refresh();
    }

    private void UpdateBarsTimer()
    {
        if (_nowPlaying.IsPlaying)
        {
            if (!_barsTimer.IsEnabled) _barsTimer.Start();
        }
        else
        {
            _barsTimer.Stop();
        }
    }

    private void AnimateEqualizerBars()
    {
        if (!_nowPlaying.IsPlaying) return;
        double t = DateTimeOffset.UtcNow.ToUnixTimeMilliseconds() / 1000.0;
        SetBarHeights(t, PillBar0, PillBar1, PillBar2, PillBar3);
        SetBarHeights(t, CardBar0, CardBar1, CardBar2, CardBar3);
    }

    private static void SetBarHeights(double t, params Rectangle[] bars)
    {
        for (int i = 0; i < bars.Length; i++)
        {
            double speed = 5.0 + i * 1.15;
            double wave = Math.Abs(Math.Sin(t * speed + i * 1.3));
            bars[i].Height = 4 + 10 * wave;
        }
    }

    private void Refresh()
    {
        var pres = PickPresentation();
        var (w, h) = SizeFor(pres);
        AnimateSize(w, h);

        // Toggle top-level layers
        CompactLayer.Visibility = pres is Presentation.Expanded or Presentation.Headphones or Presentation.Notice or Presentation.Hidden
            ? Visibility.Collapsed
            : Visibility.Visible;
        BannerLayer.Visibility = pres is Presentation.Headphones or Presentation.Notice
            ? Visibility.Visible
            : Visibility.Collapsed;
        CardLayer.Visibility = pres == Presentation.Expanded ? Visibility.Visible : Visibility.Collapsed;
        NoticeOutline.Visibility = pres == Presentation.Notice ? Visibility.Visible : Visibility.Collapsed;
        Capsule.Opacity = pres == Presentation.Hidden ? 0.02 : 1.0;

        if (pres == Presentation.Expanded)
        {
            RefreshCard();
            return;
        }

        if (pres == Presentation.Headphones)
        {
            BannerIconBg.Background = new SolidColorBrush(Color.FromArgb(40, 255, 255, 255));
            BannerGlyph.Text = "🎧";
            BannerTitle.Text = string.IsNullOrWhiteSpace(_headphonesName) ? "Headphones" : _headphonesName;
            BannerBody.Text = "Connected";
            return;
        }

        if (pres == Presentation.Notice)
        {
            BannerIconBg.Background = new SolidColorBrush(Color.FromArgb(55, 255, 159, 10));
            BannerGlyph.Text = _noticeIsUpdate ? "⬇" : "⏱";
            BannerTitle.Text = _noticeTitle;
            BannerBody.Text = _noticeBody;
            return;
        }

        if (pres == Presentation.Hidden) return;

        // Compact pill modes
        PillTimerGrid.Visibility = pres == Presentation.Timer ? Visibility.Visible : Visibility.Collapsed;
        PillStandardGrid.Visibility = pres == Presentation.Timer ? Visibility.Collapsed : Visibility.Visible;

        // Privacy dots in compact pill
        bool showCam = _prefs.PrivacyDots && _privacy.CameraActive;
        bool showMic = _prefs.PrivacyDots && _privacy.MicActive;
        PillCamDot.Visibility = showCam ? Visibility.Visible : Visibility.Collapsed;
        PillMicDot.Visibility = showMic ? Visibility.Visible : Visibility.Collapsed;

        if (pres == Presentation.Timer)
        {
            PillTimerText.Text = TimerService.Clock(_timer.Remaining);
            PillTimerPauseBtn.Content = _timer.IsPaused ? "▶" : "⏸";
            return;
        }

        // Reset optional compact bits
        PillArtBorder.Visibility = Visibility.Collapsed;
        PillGlyph.Visibility = Visibility.Visible;
        PillRightBadge.Visibility = Visibility.Collapsed;
        PillMeter.Visibility = Visibility.Collapsed;
        PillPauseIcon.Visibility = Visibility.Collapsed;
        PillHudTrack.Visibility = Visibility.Collapsed;
        PillGlyph.Foreground = new SolidColorBrush(Color.FromRgb(232, 237, 245));
        PillText.Foreground = new SolidColorBrush(Color.FromRgb(239, 243, 248));

        switch (pres)
        {
            case Presentation.Hud:
                bool isVol = _hudKind == HudKind.Volume;
                double val = isVol ? (_audio.Muted ? 0 : _audio.Volume) : _brightness.Level;
                PillGlyph.Text = isVol
                    ? (_audio.Muted || val <= 0.001 ? "🔇" : val < 0.35 ? "🔉" : "🔊")
                    : (val < 0.4 ? "🔅" : "☀");
                PillText.Text = isVol ? (_audio.Muted ? "Muted" : $"{(int)Math.Round(val * 100)}%") : $"{(int)Math.Round(val * 100)}%";
                PillHudTrack.Visibility = Visibility.Visible;
                PillHudFill.Width = Math.Max(0, 76 * Math.Clamp(val, 0, 1));
                break;

            case Presentation.Focus:
                var indigo = Color.FromRgb(120, 125, 255);
                PillGlyph.Text = "🌙";
                PillGlyph.Foreground = new SolidColorBrush(_focusState ? indigo : Color.FromRgb(170, 178, 190));
                PillText.Text = "Focus";
                PillRightBadge.Text = _focusState ? "On" : "Off";
                PillRightBadge.Foreground = new SolidColorBrush(_focusState ? indigo : Color.FromRgb(150, 160, 175));
                PillRightBadge.Visibility = Visibility.Visible;
                break;

            case Presentation.Charging:
                var green = Color.FromRgb(48, 209, 88);
                PillGlyph.Text = "⚡";
                PillGlyph.Foreground = new SolidColorBrush(green);
                PillText.Text = "Charging";
                PillRightBadge.Text = _battery.Level >= 0 ? $"{_battery.Level}%" : "";
                PillRightBadge.Foreground = new SolidColorBrush(green);
                PillRightBadge.Visibility = _battery.Level >= 0 ? Visibility.Visible : Visibility.Collapsed;
                break;

            case Presentation.Music:
                if (_nowPlaying.Artwork != null)
                {
                    PillArtImage.Source = _nowPlaying.Artwork;
                    PillArtBorder.Visibility = Visibility.Visible;
                    PillGlyph.Visibility = Visibility.Collapsed;
                }
                else
                {
                    PillGlyph.Text = "♪";
                }
                PillText.Text = _nowPlaying.Title ?? "Music";
                var accent = new SolidColorBrush(_nowPlaying.AccentColor);
                PillBar0.Fill = accent;
                PillBar1.Fill = accent;
                PillBar2.Fill = accent;
                PillBar3.Fill = accent;
                PillPauseIcon.Foreground = accent;

                if (_timer.IsRunning)
                {
                    PillRightBadge.Text = TimerService.Clock(_timer.Remaining);
                    PillRightBadge.Foreground = new SolidColorBrush(Color.FromRgb(255, 159, 10));
                    PillRightBadge.Visibility = Visibility.Visible;
                }

                if (_nowPlaying.IsPlaying)
                    PillMeter.Visibility = Visibility.Visible;
                else
                    PillPauseIcon.Visibility = Visibility.Visible;
                break;

            case Presentation.LowBattery:
                var red = Color.FromRgb(255, 69, 58);
                PillGlyph.Text = "🔋";
                PillGlyph.Foreground = new SolidColorBrush(red);
                PillText.Text = $"Low Battery {_battery.Level}%";
                PillText.Foreground = new SolidColorBrush(red);
                break;

            case Presentation.Privacy:
                PillGlyph.Text = _privacy.CameraActive ? "📷" : "🎙";
                PillText.Text = _privacy.CameraActive ? "Camera in use" : "Mic in use";
                break;

            case Presentation.Idle:
            default:
                PillGlyph.Text = "◷";
                PillText.Text = DateTime.Now.ToString("HH:mm");
                break;
        }
    }

    private void RefreshCard()
    {
        // Header tabs
        SetTabStyle(TabHomeBtn, _tab == IslandTab.Home);
        SetTabStyle(TabTimerBtn, _tab == IslandTab.Timer);
        TabShelfBtn.Visibility = _prefs.Shelf ? Visibility.Visible : Visibility.Collapsed;
        SetTabStyle(TabShelfBtn, _tab == IslandTab.Shelf);

        if (_tab == IslandTab.Shelf && !_prefs.Shelf) _tab = IslandTab.Home;

        HomeTabGrid.Visibility = _tab == IslandTab.Home ? Visibility.Visible : Visibility.Collapsed;
        TimerTabGrid.Visibility = _tab == IslandTab.Timer ? Visibility.Visible : Visibility.Collapsed;
        ShelfTabGrid.Visibility = _tab == IslandTab.Shelf ? Visibility.Visible : Visibility.Collapsed;

        // Header right status
        CardUpdateBtn.Visibility = _updates.HasUpdate ? Visibility.Visible : Visibility.Collapsed;
        if (_updates.HasUpdate) CardUpdateBtn.Content = $"Install {_updates.AvailableVersion}";

        CardCamDot.Visibility = _prefs.PrivacyDots && _privacy.CameraActive ? Visibility.Visible : Visibility.Collapsed;
        CardMicDot.Visibility = _prefs.PrivacyDots && _privacy.MicActive ? Visibility.Visible : Visibility.Collapsed;

        CardBatteryPanel.Visibility = _battery.HasBattery && _battery.Level >= 0 ? Visibility.Visible : Visibility.Collapsed;
        if (_battery.HasBattery && _battery.Level >= 0)
        {
            CardBatteryText.Text = $"{_battery.Level}%";
            var batColor = _battery.IsPluggedIn
                ? Color.FromRgb(48, 209, 88)
                : (_battery.Level <= 20 ? Color.FromRgb(255, 69, 58) : Color.FromRgb(242, 245, 249));
            CardBatteryFill.Background = new SolidColorBrush(batColor);
            CardBatteryFill.Width = Math.Max(2, 17 * (_battery.Level / 100.0));
        }

        // Home tab: Music
        if (_nowPlaying.HasTrack)
        {
            CardTitle.Text = _nowPlaying.Title!;
            CardArtist.Text = string.IsNullOrWhiteSpace(_nowPlaying.Artist)
                ? (_nowPlaying.Album ?? "Playing")
                : _nowPlaying.Artist!;
        }
        else
        {
            CardTitle.Text = "Not Playing";
            CardArtist.Text = "Play Spotify, browser or media";
        }

        if (_nowPlaying.Artwork != null)
        {
            CardArtworkImage.Source = _nowPlaying.Artwork;
            CardArtworkImage.Visibility = Visibility.Visible;
            CardArtFallback.Visibility = Visibility.Collapsed;
        }
        else
        {
            CardArtworkImage.Source = null;
            CardArtworkImage.Visibility = Visibility.Collapsed;
            CardArtFallback.Visibility = Visibility.Visible;
        }

        var accent = new SolidColorBrush(_nowPlaying.AccentColor);
        CardBar0.Fill = accent;
        CardBar1.Fill = accent;
        CardBar2.Fill = accent;
        CardBar3.Fill = accent;
        CardMeter.Visibility = _nowPlaying.IsPlaying ? Visibility.Visible : Visibility.Collapsed;

        PlayButton.Content = _nowPlaying.IsPlaying ? "❚❚" : "▶";
        OutputBtn.ToolTip = $"Audio output: {_audio.OutputName}";

        var dur = _nowPlaying.Duration;
        var pos = _dragging == "seek" && dur > TimeSpan.Zero
            ? TimeSpan.FromSeconds(_seekPreviewFraction * dur.TotalSeconds)
            : _nowPlaying.LivePosition;

        double seekFrac = dur > TimeSpan.Zero ? Math.Clamp(pos.TotalSeconds / dur.TotalSeconds, 0, 1) : 0;
        double trackW = SeekTrack.ActualWidth > 0 ? SeekTrack.ActualWidth : 180;
        SeekFill.Width = trackW * seekFrac;
        PosText.Text = TimerService.Clock(pos);
        DurText.Text = dur > TimeSpan.Zero ? "-" + TimerService.Clock(dur - pos) : "-0:00";

        // Home tab: Levels
        BrightnessRow.Opacity = _brightness.IsAvailable ? 1.0 : 0.35;
        BrightnessTrack.IsEnabled = _brightness.IsAvailable;
        BrightnessRow.ToolTip = _brightness.IsAvailable
            ? $"Brightness: {(int)Math.Round(_brightness.Level * 100)}%"
            : "Brightness control is only available on built-in displays";
        double bTrackW = BrightnessTrack.ActualWidth > 0 ? BrightnessTrack.ActualWidth : 120;
        BrightnessFill.Width = Math.Max(6, bTrackW * Math.Clamp(_brightness.Level, 0, 1));
        BrightnessIcon.Text = _brightness.Level < 0.4 ? "🔅" : "☀";

        double volVal = _audio.Muted ? 0 : _audio.Volume;
        double vTrackW = VolumeTrack.ActualWidth > 0 ? VolumeTrack.ActualWidth : 120;
        VolumeFill.Width = Math.Max(0, vTrackW * Math.Clamp(volVal, 0, 1));
        VolumeMuteBtn.Content = (_audio.Muted || volVal <= 0.001) ? "🔇" : (volVal < 0.35 ? "🔉" : "🔊");
        VolumeMuteBtn.ToolTip = _audio.Muted ? "Unmute" : "Mute";

        // Timer tab
        TimerIdlePanel.Visibility = _timer.IsRunning ? Visibility.Collapsed : Visibility.Visible;
        TimerRunningPanel.Visibility = _timer.IsRunning ? Visibility.Visible : Visibility.Collapsed;
        if (_timer.IsRunning)
        {
            TimerStateLabel.Text = _timer.IsPaused ? "Paused" : "Timer";
            TimerBigClock.Text = TimerService.Clock(_timer.Remaining);
            TimerPauseBtn.Content = _timer.IsPaused ? "▶" : "⏸";
            double frac = _timer.Total > TimeSpan.Zero
                ? Math.Clamp(_timer.Remaining.TotalSeconds / _timer.Total.TotalSeconds, 0, 1)
                : 0;
            TimerProgressFill.Width = 280 * frac;
        }
    }

    private static void SetTabStyle(Button btn, bool active)
    {
        btn.Background = new SolidColorBrush(active ? Color.FromArgb(46, 255, 255, 255) : Colors.Transparent);
        btn.Foreground = new SolidColorBrush(active ? Colors.White : Color.FromArgb(145, 255, 255, 255));
    }

    private void RebuildShelfUi()
    {
        ShelfStack.Children.Clear();
        var items = _shelf.Items;
        ShelfEmptyPanel.Visibility = items.Count == 0 ? Visibility.Visible : Visibility.Collapsed;
        ShelfItemsPanel.Visibility = items.Count == 0 ? Visibility.Collapsed : Visibility.Visible;

        foreach (var item in items)
        {
            var card = new Border
            {
                Width = 84,
                Height = 98,
                Margin = new Thickness(0, 0, 10, 0),
                Padding = new Thickness(6),
                CornerRadius = new CornerRadius(12),
                Background = new SolidColorBrush(Color.FromArgb(20, 255, 255, 255)),
                Cursor = Cursors.Hand,
                Tag = item.Path,
                ToolTip = item.Path,
            };

            var sp = new StackPanel { VerticalAlignment = VerticalAlignment.Center };
            if (item.Icon != null)
            {
                sp.Children.Add(new Image
                {
                    Source = item.Icon,
                    Width = 38,
                    Height = 38,
                    Margin = new Thickness(0, 0, 0, 5),
                    HorizontalAlignment = HorizontalAlignment.Center,
                });
            }
            else
            {
                sp.Children.Add(new TextBlock
                {
                    Text = "📄",
                    FontSize = 26,
                    HorizontalAlignment = HorizontalAlignment.Center,
                    Margin = new Thickness(0, 0, 0, 4),
                });
            }

            sp.Children.Add(new TextBlock
            {
                Text = item.Name,
                FontSize = 10.5,
                Foreground = new SolidColorBrush(Color.FromRgb(225, 232, 240)),
                TextWrapping = TextWrapping.Wrap,
                TextTrimming = TextTrimming.CharacterEllipsis,
                MaxHeight = 28,
                TextAlignment = TextAlignment.Center,
                HorizontalAlignment = HorizontalAlignment.Center,
            });

            card.Child = sp;

            string filePath = item.Path;
            card.MouseLeftButtonDown += (_, e) =>
            {
                _shelfDragStart = e.GetPosition(card);
                _shelfDragPath = filePath;
                if (e.ClickCount == 2) OpenFile(filePath);
            };
            card.MouseMove += (_, e) =>
            {
                if (e.LeftButton == MouseButtonState.Pressed && _shelfDragPath == filePath)
                {
                    var pos = e.GetPosition(card);
                    if (Math.Abs(pos.X - _shelfDragStart.X) > SystemParameters.MinimumHorizontalDragDistance
                        || Math.Abs(pos.Y - _shelfDragStart.Y) > SystemParameters.MinimumVerticalDragDistance)
                    {
                        _shelfDragPath = null;
                        _dragging = "shelf";
                        try
                        {
                            DragDrop.DoDragDrop(card, new DataObject(DataFormats.FileDrop, new[] { filePath }), DragDropEffects.Copy);
                        }
                        finally
                        {
                            _dragging = null;
                        }
                    }
                }
            };
            card.MouseRightButtonUp += (_, e) =>
            {
                e.Handled = true;
                ShowShelfItemMenu(card, filePath);
            };

            ShelfStack.Children.Add(card);
        }
    }

    private void ShowShelfItemMenu(FrameworkElement target, string path)
    {
        var menu = new ContextMenu();
        var openItem = new MenuItem { Header = "Open" };
        openItem.Click += (_, _) => OpenFile(path);
        var revealItem = new MenuItem { Header = "Show in Explorer" };
        revealItem.Click += (_, _) =>
        {
            try { Process.Start("explorer.exe", $"/select,\"{path}\""); } catch { }
        };
        var removeItem = new MenuItem { Header = "Remove from Shelf" };
        removeItem.Click += (_, _) => _shelf.Remove(path);

        menu.Items.Add(openItem);
        menu.Items.Add(revealItem);
        menu.Items.Add(new Separator());
        menu.Items.Add(removeItem);
        AttachContextMenuTracking(menu, target);
    }

    private static void OpenFile(string path)
    {
        try { Process.Start(new ProcessStartInfo(path) { UseShellExecute = true }); } catch { }
    }

    private void AttachContextMenuTracking(ContextMenu menu, FrameworkElement target)
    {
        _contextMenuOpen = true;
        menu.Closed += (_, _) => _contextMenuOpen = false;
        menu.PlacementTarget = target;
        menu.IsOpen = true;
    }

    // --- Window click, drag-drop and context menu ---

    private void OnWindowMouseLeftButtonDown(object sender, MouseButtonEventArgs e)
    {
        if (_open) return;

        var pres = PickPresentation();
        if (pres == Presentation.Notice)
        {
            _noticeUntil = DateTimeOffset.MinValue;
            if (_noticeIsUpdate) _updates.OpenReleasePage();
            Refresh();
            return;
        }

        if (pres == Presentation.Headphones)
        {
            _headphonesUntil = DateTimeOffset.MinValue;
            SetOpen(true);
            return;
        }

        SetOpen(true);
    }

    private void OnWindowMouseRightButtonUp(object sender, MouseButtonEventArgs e)
    {
        var menu = new ContextMenu();
        var toggle = new MenuItem { Header = _open ? "Close Island" : "Open Island" };
        toggle.Click += (_, _) => SetOpen(!_open);

        var timer5 = new MenuItem { Header = "Start a 5-Minute Timer" };
        timer5.Click += (_, _) => StartQuickTimer(5);

        var settings = new MenuItem { Header = "Settings…" };
        settings.Click += (_, _) => SettingsRequested?.Invoke(this, EventArgs.Empty);

        var updates = new MenuItem { Header = "Check for Updates" };
        updates.Click += async (_, _) =>
        {
            await _updates.CheckAsync(manual: true);
            if (_updates.HasUpdate) _updates.OpenReleasePage();
        };

        var quit = new MenuItem { Header = "Quit Lidox Island" };
        quit.Click += (_, _) => Application.Current.Shutdown();

        menu.Items.Add(toggle);
        menu.Items.Add(timer5);
        menu.Items.Add(new Separator());
        menu.Items.Add(settings);
        menu.Items.Add(updates);
        menu.Items.Add(new Separator());
        menu.Items.Add(quit);

        AttachContextMenuTracking(menu, this);
    }

    private void OnWindowDragEnter(object sender, DragEventArgs e)
    {
        if (!_prefs.Shelf || !e.Data.GetDataPresent(DataFormats.FileDrop))
        {
            e.Effects = DragDropEffects.None;
            return;
        }
        e.Effects = DragDropEffects.Copy;
        _tab = IslandTab.Shelf;
        SetOpen(true);
    }

    private void OnWindowDragOver(object sender, DragEventArgs e)
    {
        e.Effects = (_prefs.Shelf && e.Data.GetDataPresent(DataFormats.FileDrop))
            ? DragDropEffects.Copy
            : DragDropEffects.None;
        e.Handled = true;
    }

    private void OnWindowDrop(object sender, DragEventArgs e)
    {
        if (!_prefs.Shelf || !e.Data.GetDataPresent(DataFormats.FileDrop)) return;
        if (e.Data.GetData(DataFormats.FileDrop) is string[] files && files.Length > 0)
        {
            _shelf.AddFiles(files);
            _tab = IslandTab.Shelf;
            SetOpen(true);
            RefreshCard();
        }
    }

    // --- Tabs & Header Actions ---

    private void OnTabHome(object sender, RoutedEventArgs e) { _tab = IslandTab.Home; RefreshCard(); }
    private void OnTabTimer(object sender, RoutedEventArgs e) { _tab = IslandTab.Timer; RefreshCard(); }
    private void OnTabShelf(object sender, RoutedEventArgs e) { _tab = IslandTab.Shelf; RefreshCard(); }
    private void OnOpenSettings(object sender, RoutedEventArgs e) => SettingsRequested?.Invoke(this, EventArgs.Empty);
    private void OnUpdateClick(object sender, RoutedEventArgs e) => _updates.OpenReleasePage();
    private void OnShelfClear(object sender, RoutedEventArgs e) => _shelf.Clear();

    // --- Music Transport & Sliders ---

    private async void OnPlayPause(object sender, RoutedEventArgs e) => await _nowPlaying.ToggleAsync();
    private async void OnNext(object sender, RoutedEventArgs e) => await _nowPlaying.NextAsync();
    private async void OnPrevious(object sender, RoutedEventArgs e) => await _nowPlaying.PreviousAsync();
    private void OnMuteToggle(object sender, RoutedEventArgs e) => _audio.ToggleMute();

    private void OnOutputClick(object sender, RoutedEventArgs e)
    {
        var menu = new ContextMenu();
        var header = new MenuItem { Header = $"Active: {_audio.OutputName}", IsEnabled = false };
        menu.Items.Add(header);

        var devices = AudioService.ListOutputNames();
        if (devices.Count > 0)
        {
            menu.Items.Add(new Separator());
            foreach (var name in devices)
            {
                var item = new MenuItem
                {
                    Header = name,
                    IsChecked = string.Equals(name, _audio.OutputName, StringComparison.OrdinalIgnoreCase),
                    IsEnabled = false,
                };
                menu.Items.Add(item);
            }
        }

        menu.Items.Add(new Separator());
        var soundSettings = new MenuItem { Header = "Open Sound Settings…" };
        soundSettings.Click += (_, _) => AudioService.OpenSoundSettings();
        menu.Items.Add(soundSettings);

        AttachContextMenuTracking(menu, OutputBtn);
    }

    private static double FractionFromMouse(FrameworkElement track, MouseEventArgs e)
        => Math.Clamp(e.GetPosition(track).X / Math.Max(1, track.ActualWidth), 0, 1);

    private void OnSeekDown(object sender, MouseButtonEventArgs e)
    {
        if (_nowPlaying.Duration <= TimeSpan.Zero) return;
        _dragging = "seek";
        SeekTrack.CaptureMouse();
        _seekPreviewFraction = FractionFromMouse(SeekTrack, e);
        RefreshCard();
    }

    private void OnSeekMove(object sender, MouseEventArgs e)
    {
        if (_dragging != "seek") return;
        _seekPreviewFraction = FractionFromMouse(SeekTrack, e);
        RefreshCard();
    }

    private async void OnSeekUp(object sender, MouseButtonEventArgs e)
    {
        if (_dragging != "seek") return;
        _dragging = null;
        SeekTrack.ReleaseMouseCapture();
        var target = TimeSpan.FromSeconds(FractionFromMouse(SeekTrack, e) * _nowPlaying.Duration.TotalSeconds);
        await _nowPlaying.SeekAsync(target);
    }

    private void OnBrightnessDown(object sender, MouseButtonEventArgs e)
    {
        if (!_brightness.IsAvailable) return;
        _dragging = "brightness";
        BrightnessTrack.CaptureMouse();
        _brightness.SetBrightness(FractionFromMouse(BrightnessTrack, e));
    }

    private void OnBrightnessMove(object sender, MouseEventArgs e)
    {
        if (_dragging != "brightness") return;
        _brightness.SetBrightness(FractionFromMouse(BrightnessTrack, e));
    }

    private void OnBrightnessUp(object sender, MouseButtonEventArgs e)
    {
        if (_dragging != "brightness") return;
        _dragging = null;
        BrightnessTrack.ReleaseMouseCapture();
    }

    private void OnVolumeDown(object sender, MouseButtonEventArgs e)
    {
        _dragging = "volume";
        VolumeTrack.CaptureMouse();
        _audio.SetVolume(FractionFromMouse(VolumeTrack, e));
    }

    private void OnVolumeMove(object sender, MouseEventArgs e)
    {
        if (_dragging != "volume") return;
        _audio.SetVolume(FractionFromMouse(VolumeTrack, e));
    }

    private void OnVolumeUp(object sender, MouseButtonEventArgs e)
    {
        if (_dragging != "volume") return;
        _dragging = null;
        VolumeTrack.ReleaseMouseCapture();
    }

    // --- Timer ---

    private void OnTimerPreset(object sender, RoutedEventArgs e)
    {
        if (sender is Button button && int.TryParse(button.Tag?.ToString(), out var minutes))
        {
            _timer.Start(TimeSpan.FromMinutes(minutes));
            Refresh();
        }
    }

    private void OnTimerPause(object sender, RoutedEventArgs e)
    {
        if (_timer.IsPaused) _timer.Resume();
        else _timer.Pause();
        Refresh();
    }

    private void OnTimerCancel(object sender, RoutedEventArgs e)
    {
        _timer.Cancel();
        Refresh();
    }

    public void Dispose()
    {
        if (_disposed) return;
        _disposed = true;
        _clock.Stop();
        _pointerTimer.Stop();
        _barsTimer.Stop();
        _timer.Dispose();
        _battery.Dispose();
        _audio.Dispose();
        _brightness.Dispose();
        _privacy.Dispose();
        _focus.Dispose();
    }
}
