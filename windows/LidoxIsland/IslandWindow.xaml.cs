using System;
using System.Windows;
using System.Windows.Media.Animation;
using System.Windows.Threading;

namespace LidoxIsland;

/// <summary>
/// The capsule itself: a borderless, transparent, always-on-top window parked at
/// the top centre of the screen. Resting it is a pill the width of a song title;
/// with the pointer on it, it opens into a card.
///
/// The position is recomputed after every size change, because a WPF window does
/// not stay centred by itself — the same "island drifts sideways" trap the
/// Android app had to solve, in a different toolkit.
/// </summary>
public partial class IslandWindow : Window
{
    private const double RestWidth = 186, RestHeight = 37;
    private const double OpenWidth = 360, OpenHeight = 156;

    private readonly DispatcherTimer _clock = new() { Interval = TimeSpan.FromSeconds(1) };
    private readonly NowPlaying _nowPlaying = new();
    private bool _open;

    public IslandWindow()
    {
        InitializeComponent();

        Loaded += (_, _) => { Centre(); Refresh(); };
        SizeChanged += (_, _) => { Centre(); RoundCorners(); };

        _nowPlaying.Changed += (_, _) => Dispatcher.Invoke(Refresh);
        _nowPlaying.Start();

        _clock.Tick += (_, _) => Refresh();
        _clock.Start();
    }

    /// <summary>Top centre of the work area, a few pixels down, on the primary screen.</summary>
    private void Centre()
    {
        var area = SystemParameters.WorkArea;
        Left = area.Left + (area.Width - ActualWidth) / 2;
        Top = area.Top + 6;
    }

    /// <summary>Radius follows height: 18 at rest, capped at 44 when open.</summary>
    private void RoundCorners()
    {
        var radius = Math.Min(ActualHeight / 2, 44);
        Capsule.CornerRadius = new CornerRadius(radius);
        Rim.CornerRadius = new CornerRadius(radius);
    }

    private void Refresh()
    {
        var playing = _nowPlaying.Title;

        RestText.Text = string.IsNullOrWhiteSpace(playing) ? DateTime.Now.ToString("HH:mm") : playing!;
        RestGlyph.Text = string.IsNullOrWhiteSpace(playing) ? "◷" : "♪";
        Meter.Visibility = _nowPlaying.IsPlaying ? Visibility.Visible : Visibility.Collapsed;

        CardTitle.Text = string.IsNullOrWhiteSpace(playing) ? "Nothing playing" : playing!;
        CardArtist.Text = string.IsNullOrWhiteSpace(_nowPlaying.Artist) ? "—" : _nowPlaying.Artist!;
        PlayButton.Content = _nowPlaying.IsPlaying ? "❚❚" : "▶";
    }

    private void OnMouseEnter(object sender, System.Windows.Input.MouseEventArgs e) => SetOpen(true);
    private void OnMouseLeave(object sender, System.Windows.Input.MouseEventArgs e) => SetOpen(false);

    private void SetOpen(bool open)
    {
        if (_open == open) return;
        _open = open;

        var duration = TimeSpan.FromMilliseconds(open ? 520 : 380);
        // Spring-like: a single overshoot out, settle back. Never a linear ramp.
        var ease = new ElasticEase { Oscillations = 1, Springiness = 6, EasingMode = EasingMode.EaseOut };

        RestLayer.Visibility = open ? Visibility.Collapsed : Visibility.Visible;
        CardLayer.Visibility = open ? Visibility.Visible : Visibility.Collapsed;

        BeginAnimation(WidthProperty, new DoubleAnimation(open ? OpenWidth : RestWidth, duration) { EasingFunction = ease });
        BeginAnimation(HeightProperty, new DoubleAnimation(open ? OpenHeight : RestHeight, duration) { EasingFunction = ease });
    }

    private async void OnPlayPause(object sender, RoutedEventArgs e) => await _nowPlaying.ToggleAsync();
    private async void OnNext(object sender, RoutedEventArgs e) => await _nowPlaying.NextAsync();
    private async void OnPrevious(object sender, RoutedEventArgs e) => await _nowPlaying.PreviousAsync();
}
