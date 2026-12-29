using System.IO.Compression;
using HelloMind.Setup;
using Xunit;

namespace HelloMind.Setup.Tests;

public class InstallerTests
{
    private static ZipArchive BuildZip(params string[] entries)
    {
        var ms = new MemoryStream();
        using (var zip = new ZipArchive(ms, ZipArchiveMode.Create, leaveOpen: true))
        {
            foreach (var name in entries)
            {
                var e = zip.CreateEntry(name);
                if (!name.EndsWith('/'))
                {
                    using var s = e.Open();
                    using var w = new StreamWriter(s);
                    w.Write("x");
                }
            }
        }
        ms.Position = 0;
        return new ZipArchive(ms, ZipArchiveMode.Read);
    }

    [Fact]
    public void DetectCommonRoot_SingleTopFolder_IsStrippedAndJoinedSafely()
    {
        using var zip = BuildZip(
            "HelloMind-0.1.3-win-x64/",
            "HelloMind-0.1.3-win-x64/HelloMind.exe",
            "HelloMind-0.1.3-win-x64/app/composeApp.jar");
        string root = Path.Combine(Path.GetTempPath(), "hm-install-test-" + Guid.NewGuid().ToString("N"));

        string? common = InstallerEngine.DetectCommonRoot(zip.Entries);
        Assert.Equal("HelloMind-0.1.3-win-x64/", common);
        Assert.Equal(Path.Combine(root, "HelloMind.exe"),
            InstallerEngine.ResolveEntryDestination(root, common, "HelloMind-0.1.3-win-x64/HelloMind.exe"));
        Assert.Equal(Path.Combine(root, "app", "composeApp.jar"),
            InstallerEngine.ResolveEntryDestination(root, common, "HelloMind-0.1.3-win-x64/app/composeApp.jar"));
        Assert.Null(InstallerEngine.ResolveEntryDestination(root, common, "HelloMind-0.1.3-win-x64/"));
    }

    [Fact]
    public void DetectCommonRoot_MixedOrRootLevelEntries_ReturnsNull()
    {
        using var mixed = BuildZip("a/x.txt", "b/y.txt");
        Assert.Null(InstallerEngine.DetectCommonRoot(mixed.Entries));

        using var flat = BuildZip("HelloMind.exe", "app/x.txt");
        Assert.Null(InstallerEngine.DetectCommonRoot(flat.Entries));

        using var nested = BuildZip("a/x.txt", "a/sub/y.txt");
        Assert.Equal("a/", InstallerEngine.DetectCommonRoot(nested.Entries));
    }

    [Fact]
    public void ResolveEntryDestination_BlocksZipSlipEscape()
    {
        string root = Path.Combine(Path.GetTempPath(), "hm-install-test-" + Guid.NewGuid().ToString("N"));
        Assert.Null(InstallerEngine.ResolveEntryDestination(root, null, "../evil.txt"));
        Assert.Null(InstallerEngine.ResolveEntryDestination(root, null, "sub/../../evil.txt"));
        Assert.Null(InstallerEngine.ResolveEntryDestination(root, "a/", "a/../evil.txt"));
        Assert.Null(InstallerEngine.ResolveEntryDestination(root, "a/", "a/sub/../../evil.txt"));

        string? nested = InstallerEngine.ResolveEntryDestination(root, null, "sub/file.txt");
        Assert.NotNull(nested);
        Assert.StartsWith(root + Path.DirectorySeparatorChar, nested!, StringComparison.OrdinalIgnoreCase);

        // 带盘符/根斜杠的条目会被当作相对路径收进安装目录，而不会写到磁盘其他位置
        string? driveLike = InstallerEngine.ResolveEntryDestination(root, null, "C:/Windows/evil.txt");
        if (driveLike != null)
            Assert.StartsWith(root + Path.DirectorySeparatorChar, driveLike, StringComparison.OrdinalIgnoreCase);
    }

    [Fact]
    public void ValidateInstallDirectory_RejectsDangerousOrNonEmptyTargets()
    {
        string? driveRoot = Path.GetPathRoot(Path.GetTempPath());
        Assert.NotNull(driveRoot);
        Assert.Throws<InvalidOperationException>(() =>
            InstallerEngine.ValidateInstallDirectory(InstallerEngine.NormalizeDirectory(driveRoot!), out _));

        string windows = Environment.GetFolderPath(Environment.SpecialFolder.Windows);
        if (!string.IsNullOrEmpty(windows))
        {
            Assert.Throws<InvalidOperationException>(() =>
                InstallerEngine.ValidateInstallDirectory(InstallerEngine.NormalizeDirectory(windows), out _));
        }

        string profile = Environment.GetFolderPath(Environment.SpecialFolder.UserProfile);
        Assert.Throws<InvalidOperationException>(() =>
            InstallerEngine.ValidateInstallDirectory(InstallerEngine.NormalizeDirectory(profile), out _));

        string temp = Path.Combine(Path.GetTempPath(), "hm-install-test-" + Guid.NewGuid().ToString("N"));
        try
        {
            // 不存在的新目录：合法
            string fresh = Path.Combine(temp, "fresh");
            InstallerEngine.ValidateInstallDirectory(fresh, out bool existing0);
            Assert.False(existing0);

            // 空目录：合法
            Directory.CreateDirectory(fresh);
            InstallerEngine.ValidateInstallDirectory(fresh, out bool existing1);
            Assert.False(existing1);

            // 含有无关文件的目录：拒绝，避免覆盖/弄乱用户文件
            Directory.CreateDirectory(temp);
            string unrelated = Path.Combine(temp, "unrelated");
            Directory.CreateDirectory(unrelated);
            File.WriteAllText(Path.Combine(unrelated, "notes.txt"), "keep me");
            Assert.Throws<InvalidOperationException>(() =>
                InstallerEngine.ValidateInstallDirectory(unrelated, out _));

            // 已存在的 HelloMind 安装目录：允许覆盖升级（即便目录里还有其它文件）
            string existing = Path.Combine(temp, "existing");
            Directory.CreateDirectory(existing);
            File.WriteAllBytes(Path.Combine(existing, "HelloMind.exe"), new byte[] { 1 });
            File.WriteAllText(Path.Combine(existing, "portable.flag"), "");
            InstallerEngine.ValidateInstallDirectory(existing, out bool existing2);
            Assert.True(existing2);
        }
        finally
        {
            try { if (Directory.Exists(temp)) Directory.Delete(temp, true); } catch { /* ignore */ }
        }
    }

    [Fact]
    public void NormalizeDirectory_TrimsQuotesTrailingSeparatorsAndResolvesDotSegments()
    {
        string temp = Path.GetTempPath();
        string messy = "\"" + temp + "sub\\..\\" + "\"";
        string normalized = InstallerEngine.NormalizeDirectory(messy);
        Assert.Equal(normalized, InstallerEngine.NormalizeDirectory(normalized + Path.DirectorySeparatorChar));
        Assert.False(normalized.EndsWith(Path.DirectorySeparatorChar));
        Assert.Equal(Path.GetFullPath(normalized), normalized);
    }

    [Fact]
    public void ResolveInstallTarget_AutoCreatesOrAppendsHelloMindFolder()
    {
        string driveRoot = Path.GetPathRoot(Path.GetTempPath())!;
        string expectedAtRoot = Path.Combine(driveRoot, "HelloMind");
        Assert.Equal(expectedAtRoot, InstallerEngine.ResolveInstallTarget(driveRoot), ignoreCase: true);

        string temp = Path.Combine(Path.GetTempPath(), "hm-target-test-" + Guid.NewGuid().ToString("N"));
        try
        {
            // 不存在的多级路径：原样保留，安装时自动创建
            string fresh = Path.Combine(temp, "任意目录", "我的思维导图");
            Assert.Equal(fresh, InstallerEngine.ResolveInstallTarget(fresh));

            // 空文件夹：直接安装到该文件夹
            Directory.CreateDirectory(fresh);
            Assert.Equal(fresh, InstallerEngine.ResolveInstallTarget(fresh));

            // 有新内容的父目录：自动追加 HelloMind，而不是拒绝安装
            string parent = Path.Combine(temp, "已有项目");
            Directory.CreateDirectory(parent);
            File.WriteAllText(Path.Combine(parent, "readme.txt"), "keep");
            Assert.Equal(Path.Combine(parent, "HelloMind"), InstallerEngine.ResolveInstallTarget(parent));

            // 非空父目录下已存在 HelloMind 安装：识别为覆盖升级目录
            string existingChild = Path.Combine(parent, "HelloMind");
            Directory.CreateDirectory(existingChild);
            File.WriteAllBytes(Path.Combine(existingChild, "HelloMind.exe"), new byte[] { 1 });
            Assert.Equal(existingChild, InstallerEngine.ResolveInstallTarget(existingChild));
            Assert.Equal(existingChild, InstallerEngine.ResolveInstallTarget(parent));

            // 父目录及其 HelloMind 子目录都非空且不是安装目录：给出明确错误
            string conflictParent = Path.Combine(temp, "冲突目录");
            string conflictChild = Path.Combine(conflictParent, "HelloMind");
            Directory.CreateDirectory(conflictChild);
            File.WriteAllText(Path.Combine(conflictParent, "a.txt"), "x");
            File.WriteAllText(Path.Combine(conflictChild, "b.txt"), "y");
            Assert.Throws<InvalidOperationException>(() => InstallerEngine.ResolveInstallTarget(conflictParent));
        }
        finally
        {
            try { if (Directory.Exists(temp)) Directory.Delete(temp, true); } catch { /* ignore */ }
        }
    }

    [Fact]
    public void ResolveDefaultInstallDir_UsesRegisteredLocationOnlyWhenInstallExists()
    {
        string temp = Path.Combine(Path.GetTempPath(), "hm-default-test-" + Guid.NewGuid().ToString("N"));
        try
        {
            string portable = Path.Combine(temp, "E盘目录", "HelloMind");
            Assert.Equal(InstallerEngine.DefaultInstallDir, InstallerEngine.ResolveDefaultInstallDir(null));
            Assert.Equal(InstallerEngine.DefaultInstallDir, InstallerEngine.ResolveDefaultInstallDir(""));
            Assert.Equal(InstallerEngine.DefaultInstallDir, InstallerEngine.ResolveDefaultInstallDir(portable));

            Directory.CreateDirectory(portable);
            File.WriteAllBytes(Path.Combine(portable, "HelloMind.exe"), new byte[] { 1 });
            Assert.Equal(portable, InstallerEngine.ResolveDefaultInstallDir(portable));
        }
        finally
        {
            try { if (Directory.Exists(temp)) Directory.Delete(temp, true); } catch { /* ignore */ }
        }
    }

    [Fact]
    public void ExtractMsiProductCode_ParsesInstallerUninstallStrings()
    {
        const string guid = "{51F916B7-B016-35C7-B317-ED9B1AEB5382}";
        Assert.Equal(guid, InstallerEngine.ExtractMsiProductCode($"MsiExec.exe /I{guid}"));
        Assert.Equal(guid, InstallerEngine.ExtractMsiProductCode($"MsiExec.exe /X {guid} /qn"));
        Assert.Equal(guid, InstallerEngine.ExtractMsiProductCode($"msiexec /x{guid}"));
        Assert.Null(InstallerEngine.ExtractMsiProductCode("\"C:\\HelloMind\\uninstall.exe\" --uninstall"));
        Assert.Null(InstallerEngine.ExtractMsiProductCode("MsiExec.exe /I{not-a-guid}"));
    }

    [Fact]
    public void InstallerMetadata_MatchesAppVersionAndConventions()
    {
        Assert.Equal("0.1.5", InstallerEngine.AppVersion);
        Assert.Equal(InstallerEngine.UserDataDir,
            Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.UserProfile), ".hellomind"));
        Assert.Equal(Path.Combine(InstallerEngine.DefaultInstallDir, "HelloMind.exe"),
            Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "Programs", "HelloMind", "HelloMind.exe"));
        Assert.Equal(@"Software\Microsoft\Windows\CurrentVersion\Uninstall\HelloMind", InstallerEngine.UninstallRegSubKey);
        Assert.EndsWith("HelloMind.lnk", ShortcutHelper.StartMenuShortcutPath, StringComparison.OrdinalIgnoreCase);
        Assert.EndsWith("HelloMind.lnk", ShortcutHelper.DesktopShortcutPath, StringComparison.OrdinalIgnoreCase);
    }

    [Fact]
    public void GetPayloadStats_WithoutEmbeddedPayload_ReturnsZerosInsteadOfThrowing()
    {
        // 单元测试构建不传 PayloadZip：应安全返回 0，不让设置/界面崩溃
        var stats = InstallerEngine.GetPayloadStats();
        Assert.True(stats.PackageBytes >= 0);
        Assert.True(stats.InstalledBytes >= 0);
        Assert.True(stats.FileCount >= 0);
    }

    [Fact]
    public void FileAssociations_CoverEverySupportedOpenExtension()
    {
        string[] expected = { ".hmm", ".hmind", ".xmind", ".md", ".markdown", ".txt", ".opml", ".mm", ".json" };
        Assert.Equal(expected, InstallerEngine.AssociatedExtensions);
        Assert.Equal(".hmm", InstallerEngine.AssociatedExtensions[0]);
        Assert.Equal(InstallerEngine.AssociatedExtensions.Count, InstallerEngine.AssociatedExtensions.Distinct().Count());
        Assert.All(InstallerEngine.AssociatedExtensions, ext =>
        {
            Assert.StartsWith(".", ext);
            Assert.Equal(ext.ToLowerInvariant(), ext);
        });
        Assert.Equal("HelloMind.Document", InstallerEngine.ProgId);
        Assert.Equal("HelloMind", InstallerEngine.RegisteredApplicationName);
    }

    [Fact]
    public void OpenCommand_QuotesExecutablePathAndPassesFileArgument()
    {
        const string exe = @"E:\Program Files (x86)\HelloMind\HelloMind.exe";
        Assert.Equal($"\"{exe}\" \"%1\"", InstallerEngine.BuildOpenCommand(exe));
    }

    [Fact]
    public void FileAssociations_RegisterAndUnregister_RoundTripWhenRequested()
    {
        // 会真实写入当前用户注册表，仅在显式开启的本地集成验证中运行。
        if (Environment.GetEnvironmentVariable("HELLOMIND_ASSOC_TEST") != "1")
            return;
        const string exe = @"E:\Program Files (x86)\HelloMind\HelloMind.exe";
        InstallerEngine.RegisterFileAssociations(exe);
        try
        {
            using (var prog = Microsoft.Win32.Registry.CurrentUser.OpenSubKey($@"Software\Classes\{InstallerEngine.ProgId}"))
            {
                Assert.NotNull(prog);
                Assert.Equal("HelloMind 思维导图", prog!.GetValue("") as string);
                using var cmd = prog.OpenSubKey(@"shell\open\command");
                Assert.Equal($"\"{exe}\" \"%1\"", cmd?.GetValue("") as string);
            }
            using (var regApps = Microsoft.Win32.Registry.CurrentUser.OpenSubKey(@"Software\RegisteredApplications"))
                Assert.Equal(@"Software\HelloMind\Capabilities", regApps?.GetValue("HelloMind") as string);
            foreach (string ext in InstallerEngine.AssociatedExtensions)
            {
                using var extKey = Microsoft.Win32.Registry.CurrentUser.OpenSubKey($@"Software\Classes\{ext}");
                Assert.Equal(InstallerEngine.ProgId, extKey?.GetValue("") as string);
            }
        }
        finally
        {
            InstallerEngine.UnregisterFileAssociations();
        }
        using (var prog = Microsoft.Win32.Registry.CurrentUser.OpenSubKey($@"Software\Classes\{InstallerEngine.ProgId}"))
            Assert.Null(prog);
        using (var regApps = Microsoft.Win32.Registry.CurrentUser.OpenSubKey(@"Software\RegisteredApplications"))
            Assert.Null(regApps?.GetValue("HelloMind"));
        foreach (string ext in InstallerEngine.AssociatedExtensions)
        {
            using var extKey = Microsoft.Win32.Registry.CurrentUser.OpenSubKey($@"Software\Classes\{ext}");
            Assert.NotEqual(InstallerEngine.ProgId, extKey?.GetValue("") as string);
        }
    }

}