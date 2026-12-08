using System;
using System.Collections.Generic;
using System.Drawing;
using System.IO;
using System.Text.Json;
using System.Windows;
using System.Windows.Interop;
using System.Windows.Media.Imaging;

namespace LidoxIsland;

/// <summary>
/// Drag-and-drop file shelf (Mac: Shelf tab). Dropped files persist in
/// %LocalAppData%\LidoxIsland\shelf.json until dragged out or cleared.
/// </summary>
public sealed class ShelfService
{
    public sealed class Item
    {
        public string Path { get; init; } = "";
        public string Name => System.IO.Path.GetFileName(Path);
        public BitmapSource? Icon { get; init; }
    }

    private static readonly string Folder =
        Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "LidoxIsland");
    private static readonly string FilePath = Path.Combine(Folder, "shelf.json");

    private readonly List<Item> _items = new();
    public IReadOnlyList<Item> Items => _items;

    public event EventHandler? Changed;

    public ShelfService()
    {
        Load();
    }

    private void Load()
    {
        try
        {
            if (!File.Exists(FilePath)) return;
            var paths = JsonSerializer.Deserialize<List<string>>(File.ReadAllText(FilePath));
            if (paths == null) return;
            foreach (var p in paths)
            {
                if (File.Exists(p) || Directory.Exists(p))
                    _items.Add(new Item { Path = p, Icon = ExtractIcon(p) });
            }
        }
        catch { }
    }

    private void Save()
    {
        try
        {
            Directory.CreateDirectory(Folder);
            var paths = new List<string>(_items.Count);
            foreach (var i in _items) paths.Add(i.Path);
            File.WriteAllText(FilePath, JsonSerializer.Serialize(paths));
        }
        catch { }
    }

    public void AddFiles(IEnumerable<string> paths)
    {
        bool added = false;
        foreach (var p in paths)
        {
            if (string.IsNullOrWhiteSpace(p)) continue;
            if (!File.Exists(p) && !Directory.Exists(p)) continue;
            if (_items.Exists(i => string.Equals(i.Path, p, StringComparison.OrdinalIgnoreCase))) continue;
            _items.Add(new Item { Path = p, Icon = ExtractIcon(p) });
            added = true;
        }
        if (added)
        {
            Save();
            Changed?.Invoke(this, EventArgs.Empty);
        }
    }

    public void Remove(string path)
    {
        int removed = _items.RemoveAll(i => string.Equals(i.Path, path, StringComparison.OrdinalIgnoreCase));
        if (removed > 0)
        {
            Save();
            Changed?.Invoke(this, EventArgs.Empty);
        }
    }

    public void Clear()
    {
        if (_items.Count == 0) return;
        _items.Clear();
        Save();
        Changed?.Invoke(this, EventArgs.Empty);
    }

    private static BitmapSource? ExtractIcon(string path)
    {
        try
        {
            if (!File.Exists(path)) return null;
            using var icon = Icon.ExtractAssociatedIcon(path);
            if (icon == null) return null;
            var src = Imaging.CreateBitmapSourceFromHIcon(
                icon.Handle,
                Int32Rect.Empty,
                BitmapSizeOptions.FromEmptyOptions());
            src.Freeze();
            return src;
        }
        catch
        {
            return null;
        }
    }
}
