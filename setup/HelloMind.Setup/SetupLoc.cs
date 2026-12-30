using System;
using System.Collections.Generic;
using System.Globalization;
using System.Linq;

namespace HelloMind.Setup;

public sealed record SetupLanguage(string Id, string NativeName)
{
    public override string ToString() => NativeName;
}

/// <summary>Installer / uninstaller UI localization. Chinese source strings are the keys.</summary>
public static class SetupLoc
{
    public static readonly IReadOnlyList<SetupLanguage> Languages = new[]
    {
        new SetupLanguage("zh-CN", "简体中文"),
        new SetupLanguage("zh-TW", "繁體中文"),
        new SetupLanguage("en", "English"),
        new SetupLanguage("ko", "한국어"),
        new SetupLanguage("ja", "日本語"),
        new SetupLanguage("ru", "Русский"),
        new SetupLanguage("de", "Deutsch"),
        new SetupLanguage("fr", "Français"),
        new SetupLanguage("es", "Español"),
        new SetupLanguage("ar", "العربية"),
    };

    private static string _current = "zh-CN";

    public static string Current => _current;

    public static string SystemDefaultId
    {
        get
        {
            try
            {
                string name = CultureInfo.CurrentUICulture.Name;
                if (name.StartsWith("zh", StringComparison.OrdinalIgnoreCase))
                {
                    return name.Contains("TW", StringComparison.OrdinalIgnoreCase) ||
                           name.Contains("HK", StringComparison.OrdinalIgnoreCase) ||
                           name.Contains("MO", StringComparison.OrdinalIgnoreCase) ||
                           name.Contains("Hant", StringComparison.OrdinalIgnoreCase)
                        ? "zh-TW" : "zh-CN";
                }
                string lang = name.Split('-')[0].ToLowerInvariant();
                return Languages.Any(l => l.Id == lang) ? lang : "en";
            }
            catch
            {
                return "en";
            }
        }
    }

    public static void SetLanguage(string id)
    {
        if (Languages.Any(l => l.Id == id))
            _current = id;
    }

    public static string T(string key) =>
        SetupLocData.Maps.TryGetValue(_current, out var table) && table.TryGetValue(key, out var value)
            ? value
            : key;

    public static string F(string key, params object?[] args)
    {
        string format = T(key);
        try
        {
            return string.Format(CultureInfo.InvariantCulture, format, args);
        }
        catch
        {
            return format;
        }
    }
}