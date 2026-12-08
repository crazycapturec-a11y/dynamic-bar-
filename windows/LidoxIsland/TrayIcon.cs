using System;
using System.Drawing;
using System.Drawing.Drawing2D;
using System.Runtime.InteropServices;
using System.Windows.Forms;

namespace LidoxIsland;

/// <summary>
/// System tray icon (Mac: menu bar icon).
/// Right-click for Open, 5-minute timer, Clear shelf, Settings,
/// Check for updates, Start with Windows and Quit.
/// </summary>
public sealed class TrayIcon : IDisposable
{
    [DllImport("user32.dll", SetLastError = true)]
    private static extern bool DestroyIcon(IntPtr hIcon);

    private readonly NotifyIcon _icon = new();
    private readonly ToolStripMenuItem _startItem;
    private Icon? _customIcon;
    private IntPtr _iconHandle;
    private bool _disposed;

    public event EventHandler? OpenRequested;
    public event EventHandler? SettingsRequested;
    public event EventHandler? StartTimerRequested;
    public event EventHandler? ClearShelfRequested;
    public event EventHandler? UpdateCheckRequested;
    public event EventHandler? QuitRequested;

    public TrayIcon(Prefs prefs)
    {
        _icon.Text = "Lidox Island";
        _customIcon = CreateCapsuleIcon(out _iconHandle);
        _icon.Icon = _customIcon ?? SystemIcons.Application;
        _icon.Visible = true;

        var menu = new ContextMenuStrip();

        var open = new ToolStripMenuItem("Open Island");
        open.Click += (_, _) => OpenRequested?.Invoke(this, EventArgs.Empty);

        var timer5 = new ToolStripMenuItem("Start a 5-Minute Timer");
        timer5.Click += (_, _) => StartTimerRequested?.Invoke(this, EventArgs.Empty);

        var clearShelf = new ToolStripMenuItem("Clear Shelf");
        clearShelf.Click += (_, _) => ClearShelfRequested?.Invoke(this, EventArgs.Empty);

        var settings = new ToolStripMenuItem("Settings…");
        settings.Click += (_, _) => SettingsRequested?.Invoke(this, EventArgs.Empty);

        var update = new ToolStripMenuItem("Check for Updates");
        update.Click += (_, _) => UpdateCheckRequested?.Invoke(this, EventArgs.Empty);

        _startItem = new ToolStripMenuItem("Start with Windows")
        {
            CheckOnClick = true,
            Checked = prefs.StartWithWindows,
        };
        _startItem.CheckedChanged += (_, _) =>
        {
            prefs.StartWithWindows = _startItem.Checked;
            prefs.ApplyStartWithWindows();
            prefs.Save();
        };

        var quit = new ToolStripMenuItem("Quit Lidox Island");
        quit.Click += (_, _) => QuitRequested?.Invoke(this, EventArgs.Empty);

        menu.Items.Add(open);
        menu.Items.Add(timer5);
        menu.Items.Add(clearShelf);
        menu.Items.Add(new ToolStripSeparator());
        menu.Items.Add(settings);
        menu.Items.Add(update);
        menu.Items.Add(_startItem);
        menu.Items.Add(new ToolStripSeparator());
        menu.Items.Add(quit);
        _icon.ContextMenuStrip = menu;

        _icon.DoubleClick += (_, _) => OpenRequested?.Invoke(this, EventArgs.Empty);
    }

    public void SyncStartWithWindows(bool value)
    {
        _startItem.Checked = value;
    }

    private static Icon? CreateCapsuleIcon(out IntPtr handle)
    {
        handle = IntPtr.Zero;
        try
        {
            using var bmp = new Bitmap(32, 32);
            using var g = Graphics.FromImage(bmp);
            g.SmoothingMode = SmoothingMode.AntiAlias;
            g.Clear(Color.Transparent);

            using var path = new GraphicsPath();
            var rect = new RectangleF(2, 9, 28, 14);
            float d = rect.Height;
            path.AddArc(rect.X, rect.Y, d, d, 90, 180);
            path.AddArc(rect.Right - d, rect.Y, d, d, 270, 180);
            path.CloseFigure();

            using (var fill = new SolidBrush(Color.FromArgb(245, 10, 12, 16)))
                g.FillPath(fill, path);
            using (var rim = new Pen(Color.FromArgb(215, 232, 238, 248), 1.8f))
                g.DrawPath(rim, path);

            handle = bmp.GetHicon();
            return Icon.FromHandle(handle);
        }
        catch
        {
            return null;
        }
    }

    public void Dispose()
    {
        if (_disposed) return;
        _disposed = true;
        _icon.Visible = false;
        _icon.Dispose();
        _customIcon?.Dispose();
        if (_iconHandle != IntPtr.Zero)
        {
            DestroyIcon(_iconHandle);
            _iconHandle = IntPtr.Zero;
        }
    }
}
