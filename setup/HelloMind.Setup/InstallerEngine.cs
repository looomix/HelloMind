using System;
using System.Collections.Generic;
using System.Diagnostics;
using System.IO;
using System.IO.Compression;
using System.Linq;
using System.Runtime.InteropServices;
using System.Text.RegularExpressions;
using System.Threading;
using System.Threading.Tasks;
using Microsoft.Win32;

namespace HelloMind.Setup;

public sealed record InstallProgress(
    double Fraction,
    int StepIndex,
    string Stage,
    string Detail,
    long BytesDone,
    long BytesTotal,
    double BytesPerSecond);

public sealed record PayloadStats(double PackageBytes, double InstalledBytes, int FileCount, string Version);
public sealed record UninstallProgress(double Fraction, int StepIndex, string Stage, string Detail);

/// <summary>安装/卸载的真实执行引擎（与界面完全解耦，便于单元测试）。</summary>
public sealed class InstallerEngine
{
    public const string PayloadResourceName = "payload.zip";
    public const string UninstallerResourceName = "uninstaller.exe";
    public const string UninstallRegSubKey = @"Software\Microsoft\Windows\CurrentVersion\Uninstall\HelloMind";
    public const string DisplayName = "HelloMind 思维导图";
    public const string Publisher = "looomix";
    public const string AppExeName = "HelloMind.exe";
    public const string UninstallExeName = "uninstall.exe";
    public const string ProgId = "HelloMind.Document";
    public const string CapabilitiesRegSubKey = @"Software\HelloMind\Capabilities";
    public const string RegisteredApplicationName = "HelloMind";
    public const string AssociationBackupRegSubKey = @"Software\HelloMind\FileAssociationBackup";

    /// <summary>HelloMind 可打开/导入的所有扩展名（与桌面端 OPEN_EXTENSIONS 保持一致）。</summary>
    public static readonly IReadOnlyList<string> AssociatedExtensions = new[]
    {
        ".hmm", ".hmind", ".xmind", ".md", ".markdown", ".txt", ".opml", ".mm", ".json"
    };

    private const uint SHCNE_ASSOCCHANGED = 0x08000000;
    private const uint SHCNF_IDLIST = 0x0000;

    [DllImport("shell32.dll", CharSet = CharSet.Unicode)]
    private static extern void SHChangeNotify(uint wEventId, uint uFlags, IntPtr dwItem1, IntPtr dwItem2);

    private static readonly Regex MsiProductCodePattern =
        new(@"/[xi]\s*(\{[0-9A-Fa-f]{8}-[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}-[0-9A-Fa-f]{12}\})",
            RegexOptions.IgnoreCase | RegexOptions.Compiled);

    public static string DefaultInstallDir =>
        Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "Programs", "HelloMind");

    /// <summary>读取当前用户卸载登记中的安装目录（新版安装器写入的 InstallLocation）。</summary>
    public static string? ReadRegisteredInstallLocation()
    {
        try
        {
            using var key = Registry.CurrentUser.OpenSubKey(UninstallRegSubKey);
            return key?.GetValue("InstallLocation") as string;
        }
        catch
        {
            return null;
        }
    }

    /// <summary>
    /// 首次打开安装界面时的默认目录：如果系统里已有可用的新版安装（无论用户当初装到哪个盘），
    /// 默认沿用该目录做覆盖升级；否则使用当前用户默认目录。
    /// </summary>
    public static string ResolveDefaultInstallDir(string? registeredLocation)
    {
        if (!string.IsNullOrWhiteSpace(registeredLocation))
        {
            try
            {
                string normalized = NormalizeDirectory(registeredLocation);
                if (File.Exists(Path.Combine(normalized, AppExeName)))
                    return normalized;
            }
            catch
            {
                // 登记路径损坏时回退默认目录
            }
        }
        return DefaultInstallDir;
    }

    /// <summary>与桌面端 AppStorage 保持一致：恢复快照与偏好保存在用户主目录的 .hellomind 中。</summary>
    public static string UserDataDir =>
        Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.UserProfile), ".hellomind");

    public static long PackageSize
    {
        get
        {
            try
            {
                using var s = typeof(InstallerEngine).Assembly.GetManifestResourceStream(PayloadResourceName);
                return s?.Length ?? 0;
            }
            catch
            {
                return 0;
            }
        }
    }

    public static long UninstallerResourceSize
    {
        get
        {
            try
            {
                using var s = typeof(InstallerEngine).Assembly.GetManifestResourceStream(UninstallerResourceName);
                return s?.Length ?? 0;
            }
            catch
            {
                return 0;
            }
        }
    }

    public static PayloadStats GetPayloadStats()
    {
        try
        {
            long uninstallerBytes = UninstallerResourceSize;
            using var s = typeof(InstallerEngine).Assembly.GetManifestResourceStream(PayloadResourceName);
            if (s == null)
                return new PayloadStats(0, 0, 0, string.Empty);
            long pkg = s.Length;
            using var zip = new ZipArchive(s, ZipArchiveMode.Read);
            long installed = uninstallerBytes;
            int count = uninstallerBytes > 0 ? 1 : 0;
            foreach (var e in zip.Entries)
            {
                if (string.IsNullOrEmpty(e.Name))
                    continue;
                installed += e.Length;
                count++;
            }
            return new PayloadStats(pkg + uninstallerBytes, installed, count, AppVersion);
        }
        catch
        {
            return new PayloadStats(0, 0, 0, string.Empty);
        }
    }

    public static string AppVersion
    {
        get
        {
            var v = typeof(InstallerEngine).Assembly.GetName().Version;
            return v == null ? "0.0.0" : $"{v.Major}.{v.Minor}.{v.Build}";
        }
    }

    /// <summary>是否已有 HelloMind 主程序在运行（安装/卸载前必须关闭，避免文件被占用）。</summary>
    public static bool IsHelloMindRunning()
    {
        try
        {
            var current = Environment.ProcessId;
            foreach (var p in Process.GetProcessesByName("HelloMind"))
            {
                try
                {
                    if (p.Id != current && !p.HasExited)
                        return true;
                }
                catch
                {
                    // 进程可能刚好退出
                }
            }
        }
        catch
        {
            // 查询失败时不阻塞安装
        }
        return false;
    }

    public static string NormalizeDirectory(string path) =>
        Path.GetFullPath(path.Trim().Trim('"')).TrimEnd(Path.DirectorySeparatorChar, Path.AltDirectorySeparatorChar);

    /// <summary>
    /// 把用户输入或文件夹选择器选中的路径整理成最终安装目录：
    /// 不存在的路径原样返回（安装时自动创建）；磁盘根目录或非空父目录自动追加 HelloMind 子文件夹；
    /// 已包含 HelloMind.exe 的目录保持原样以便覆盖升级。
    /// </summary>
    public static string ResolveInstallTarget(string path)
    {
        if (string.IsNullOrWhiteSpace(path))
            throw new InvalidOperationException(SetupLoc.T("请输入安装位置，例如 D:\\Apps\\HelloMind。"));

        string normalized;
        try
        {
            normalized = NormalizeDirectory(path);
        }
        catch (Exception ex) when (ex is ArgumentException or NotSupportedException or PathTooLongException)
        {
            throw new InvalidOperationException(SetupLoc.T("安装位置格式无效，请输入完整路径，例如 D:\\Apps\\HelloMind。"));
        }

        string rootWithSep = Path.GetPathRoot(normalized) ?? string.Empty;
        if (rootWithSep.Length == 2 && rootWithSep[1] == ':')
            rootWithSep += Path.DirectorySeparatorChar;
        string root = rootWithSep.TrimEnd(Path.DirectorySeparatorChar, Path.AltDirectorySeparatorChar);
        if (string.Equals(normalized, root, StringComparison.OrdinalIgnoreCase))
            return NormalizeDirectory(Path.Combine(rootWithSep, "HelloMind"));

        if (!Directory.Exists(normalized))
            return normalized;

        if (File.Exists(Path.Combine(normalized, AppExeName)))
            return normalized;

        bool isEmpty;
        try
        {
            isEmpty = !Directory.EnumerateFileSystemEntries(normalized).Any();
        }
        catch (Exception ex)
        {
            throw new InvalidOperationException(SetupLoc.F("无法访问所选文件夹：{0}", ex.Message));
        }
        if (isEmpty)
            return normalized;

        // 选择的是已有内容的父目录（例如 E:\ 或 E:\Program Files (x86)）：
        // 自动使用其下的 HelloMind 文件夹，已存在则覆盖升级，不存在则由安装程序创建。
        string child = Path.Combine(normalized, "HelloMind");
        if (File.Exists(Path.Combine(child, AppExeName)))
            return child;
        if (!Directory.Exists(child))
            return child;
        try
        {
            if (!Directory.EnumerateFileSystemEntries(child).Any())
                return child;
        }
        catch (Exception ex)
        {
            throw new InvalidOperationException(SetupLoc.F("无法访问子文件夹 HelloMind：{0}", ex.Message));
        }
        throw new InvalidOperationException(SetupLoc.T("所选文件夹及其 HelloMind 子文件夹都不是空的。请直接输入新的安装路径，安装程序会自动创建文件夹。"));
    }

    /// <summary>校验安装目录：拒绝系统关键位置与非空的无关联目录。</summary>
    public static void ValidateInstallDirectory(string normalizedDir, out bool isExistingInstall)
    {
        if (string.IsNullOrWhiteSpace(normalizedDir) || normalizedDir.Length <= 3)
            throw new InvalidOperationException(SetupLoc.T("安装位置无效，请选择一个普通文件夹。"));

        string root = Path.GetPathRoot(normalizedDir)?.TrimEnd(Path.DirectorySeparatorChar) ?? string.Empty;
        if (string.Equals(normalizedDir, root, StringComparison.OrdinalIgnoreCase))
            throw new InvalidOperationException(SetupLoc.T("不能直接安装到磁盘根目录，请选择一个子文件夹。"));

        string windows = Environment.GetFolderPath(Environment.SpecialFolder.Windows);
        if (!string.IsNullOrEmpty(windows) &&
            (string.Equals(normalizedDir, windows, StringComparison.OrdinalIgnoreCase) ||
             normalizedDir.StartsWith(windows + Path.DirectorySeparatorChar, StringComparison.OrdinalIgnoreCase)))
            throw new InvalidOperationException(SetupLoc.T("不能安装到系统目录，请选择其他位置。"));

        string profile = Environment.GetFolderPath(Environment.SpecialFolder.UserProfile);
        if (!string.IsNullOrEmpty(profile) && string.Equals(normalizedDir, profile, StringComparison.OrdinalIgnoreCase))
            throw new InvalidOperationException(SetupLoc.T("请不要直接安装到用户主目录，请选择其下的子文件夹。"));

        string desktop = Environment.GetFolderPath(Environment.SpecialFolder.DesktopDirectory);
        string docs = Environment.GetFolderPath(Environment.SpecialFolder.MyDocuments);
        if ((!string.IsNullOrEmpty(desktop) && string.Equals(normalizedDir, desktop, StringComparison.OrdinalIgnoreCase)) ||
            (!string.IsNullOrEmpty(docs) && string.Equals(normalizedDir, docs, StringComparison.OrdinalIgnoreCase)))
            throw new InvalidOperationException(SetupLoc.T("请不要直接安装到桌面或文档目录，请选择其下的子文件夹。"));

        isExistingInstall = File.Exists(Path.Combine(normalizedDir, AppExeName));
        if (!isExistingInstall && Directory.Exists(normalizedDir))
        {
            bool hasAny;
            try
            {
                hasAny = Directory.EnumerateFileSystemEntries(normalizedDir).Any();
            }
            catch (Exception ex)
            {
                throw new InvalidOperationException(SetupLoc.F("无法访问所选文件夹：{0}", ex.Message));
            }
            if (hasAny)
                throw new InvalidOperationException(SetupLoc.T("所选文件夹不是空文件夹。请选择空文件夹，或已有的 HelloMind 安装目录（用于升级覆盖）。"));
        }
    }

    /// <summary>
    /// 查找旧版基于 MSI 的 HelloMind 安装（0.1.0 / 0.1.1）。新版安装器接管安装登记前会先静默卸载它们，
    /// 避免「设置 → 应用」中出现两条 HelloMind 或旧 MSI 修复操作覆盖新版文件。
    /// </summary>
    public static List<string> FindLegacyMsiProducts()
    {
        var result = new List<string>();
        var hives = new[] { RegistryHive.CurrentUser, RegistryHive.LocalMachine };
        var views = new[] { RegistryView.Registry64, RegistryView.Registry32 };

        foreach (var hive in hives)
        {
            foreach (var view in views)
            {
                try
                {
                    using var baseKey = RegistryKey.OpenBaseKey(hive, view);
                    using var uninstall = baseKey.OpenSubKey(@"Software\Microsoft\Windows\CurrentVersion\Uninstall");
                    if (uninstall == null)
                        continue;

                    foreach (var subName in uninstall.GetSubKeyNames())
                    {
                        try
                        {
                            using var sub = uninstall.OpenSubKey(subName);
                            if (sub == null)
                                continue;

                            string display = sub.GetValue("DisplayName") as string ?? string.Empty;
                            if (!display.Equals("HelloMind", StringComparison.OrdinalIgnoreCase) &&
                                !display.StartsWith("HelloMind ", StringComparison.OrdinalIgnoreCase))
                                continue;

                            string uninstallString = sub.GetValue("UninstallString") as string ?? string.Empty;
                            string quietString = sub.GetValue("QuietUninstallString") as string ?? string.Empty;
                            string? code = ExtractMsiProductCode(uninstallString)
                                           ?? ExtractMsiProductCode(quietString);
                            if (code == null && IsProductCode(subName))
                                code = subName;

                            if (code != null && !result.Contains(code, StringComparer.OrdinalIgnoreCase))
                                result.Add(code.ToUpperInvariant());
                        }
                        catch
                        {
                            // 单个损坏/受保护的卸载项不影响其它项识别
                        }
                    }
                }
                catch
                {
                    // 某个注册表视图不可用时尝试下一个
                }
            }
        }

        return result;
    }

    public static string? ExtractMsiProductCode(string commandLine)
    {
        if (string.IsNullOrWhiteSpace(commandLine))
            return null;
        var match = MsiProductCodePattern.Match(commandLine);
        return match.Success ? match.Groups[1].Value.ToUpperInvariant() : null;
    }

    private static bool IsProductCode(string value) =>
        Regex.IsMatch(value, @"^\{[0-9A-Fa-f]{8}-[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}-[0-9A-Fa-f]{12}\}$");

    private static async Task RemoveLegacyMsiInstallsAsync(IReadOnlyList<string> productCodes)
    {
        foreach (var code in productCodes)
        {
            var psi = new ProcessStartInfo
            {
                FileName = "msiexec.exe",
                Arguments = $"/x {code} /qn /norestart",
                UseShellExecute = false,
                CreateNoWindow = true,
                WindowStyle = ProcessWindowStyle.Hidden
            };
            using var proc = Process.Start(psi)
                             ?? throw new InvalidOperationException(SetupLoc.T("无法启动 Windows Installer 来移除旧版 HelloMind。"));
            await proc.WaitForExitAsync().ConfigureAwait(false);
            // 0 成功；1605 产品已不存在；3010/1641 成功但需重启
            if (proc.ExitCode is not (0 or 1605 or 3010 or 1641))
                throw new InvalidOperationException(
                    SetupLoc.F("无法自动移除旧版 MSI 安装（错误码 {0}）。请先在 Windows「设置 → 应用」中卸载 HelloMind 后重试。", proc.ExitCode));
        }
    }

    public async Task InstallAsync(string installDir, bool desktopShortcut, IProgress<InstallProgress>? progress, CancellationToken ct, string? language = null)
    {
        if (IsHelloMindRunning())
            throw new InvalidOperationException(SetupLoc.T("检测到 HelloMind 正在运行。请先关闭所有 HelloMind 窗口，再重新安装。"));

        string root = NormalizeDirectory(installDir);
        // 先校验目标目录本身合法，避免在执行任何旧版卸载动作后才发现路径不可用
        ValidateInstallDirectory(root, out _);

        string selfPath = Environment.ProcessPath
                          ?? throw new InvalidOperationException(SetupLoc.T("无法定位安装程序自身路径。"));
        string targetExe = Path.Combine(root, AppExeName);
        string targetUninstall = Path.Combine(root, UninstallExeName);
        long selfSize = new FileInfo(selfPath).Length;
        long uninstallerSize = UninstallerResourceSize;
        // 正式发布包内嵌独立的轻量卸载程序（而不是把整个安装器复制进去）；
        // 开发/测试构建没有内嵌卸载程序时退回复制安装器自身，保证功能仍可用。
        bool needCopySelf = uninstallerSize <= 0;
        long installedUninstallerBytes = needCopySelf ? selfSize : uninstallerSize;

        using var payloadStream = typeof(InstallerEngine).Assembly.GetManifestResourceStream(PayloadResourceName)
                                  ?? throw new InvalidOperationException(SetupLoc.T("安装包数据缺失（payload.zip）。请重新下载安装程序。"));
        using var zip = new ZipArchive(payloadStream, ZipArchiveMode.Read);

        var files = zip.Entries.Where(e => !string.IsNullOrEmpty(e.Name)).ToList();
        if (files.Count == 0)
            throw new InvalidOperationException(SetupLoc.T("安装包内容为空，无法安装。"));

        string? commonRoot = DetectCommonRoot(zip.Entries);
        long payloadBytes = files.Sum(e => e.Length);
        long totalBytes = payloadBytes + installedUninstallerBytes;
        var reporter = new Reporter(progress, totalBytes);

        // ── 阶段 0：迁移旧版 MSI 安装（如有） ──
        ct.ThrowIfCancellationRequested();
        var legacyProducts = FindLegacyMsiProducts();
        if (legacyProducts.Count > 0)
        {
            reporter.Report(0, SetupLoc.T("准备安装"), SetupLoc.T("正在迁移旧版 MSI 安装…"), 0.01, force: true);
            ct.ThrowIfCancellationRequested();
            await RemoveLegacyMsiInstallsAsync(legacyProducts).ConfigureAwait(false);
            ct.ThrowIfCancellationRequested();
        }

        // 旧版 MSI 卸载后目标目录状态可能改变，重新判断是否属于覆盖升级
        ValidateInstallDirectory(root, out bool isExistingInstall);

        try
        {
            await InstallCoreAsync(root, isExistingInstall, desktopShortcut, selfPath, targetUninstall, needCopySelf, commonRoot, files, totalBytes, reporter, ct).ConfigureAwait(false);
        }
        catch
        {
            // 全新安装失败/取消：清掉本次创建的半成品目录，保证可以立即重试；
            // 覆盖升级失败时保留旧文件以便重试覆盖，不删除用户原有安装。
            if (!isExistingInstall)
                TryDeleteDirectory(root);
            throw;
        }

        if (!string.IsNullOrWhiteSpace(language))
            SyncAppLanguage(language);

        reporter.Report(3, SetupLoc.T("完成"), SetupLoc.T("HelloMind 已安装完成"), 1.0, force: true);
    }

    /// <summary>把安装器所选语言写入用户偏好，确保首次启动即采用该语言，同时保留其它设置。</summary>
    public static void SyncAppLanguage(string languageId)
    {
        try
        {
            string normalized = languageId.Trim().ToLowerInvariant();
            if (!SetupLoc.Languages.Any(l => string.Equals(l.Id, normalized, StringComparison.OrdinalIgnoreCase)))
                return;
            Directory.CreateDirectory(UserDataDir);
            string path = Path.Combine(UserDataDir, "prefs.json");
            var obj = new System.Text.Json.Nodes.JsonObject();
            if (File.Exists(path))
            {
                try
                {
                    var parsed = System.Text.Json.Nodes.JsonNode.Parse(File.ReadAllText(path)) as System.Text.Json.Nodes.JsonObject;
                    if (parsed != null)
                        obj = parsed;
                }
                catch
                {
                    // 偏好文件损坏时重新创建
                }
            }
            obj["language"] = normalized;
            string tmp = path + ".tmp";
            File.WriteAllText(tmp, obj.ToJsonString(new System.Text.Json.JsonSerializerOptions { WriteIndented = true }));
            File.Move(tmp, path, overwrite: true);
        }
        catch
        {
            // 语言同步属于体验增强项，失败不影响安装成功
        }
    }

    private static async Task InstallCoreAsync(
        string root, bool isExistingInstall, bool desktopShortcut, string selfPath,
        string targetUninstall, bool needCopySelf,
        string? commonRoot, List<ZipArchiveEntry> files, long totalBytes, Reporter reporter, CancellationToken ct)
    {
        // ── 阶段 0：准备 ──
        reporter.Report(0, SetupLoc.T("准备安装"), isExistingInstall ? SetupLoc.T("检查已有安装并准备更新…") : SetupLoc.T("准备安装目录…"), 0.02, force: true);
        ct.ThrowIfCancellationRequested();

        Directory.CreateDirectory(root);
        ct.ThrowIfCancellationRequested();

        // 写权限探测：尽早发现只读/无权限目录
        string probe = Path.Combine(root, ".hellomind-write-test-" + Guid.NewGuid().ToString("N"));
        try
        {
            await File.WriteAllBytesAsync(probe, new byte[] { 1 }, ct).ConfigureAwait(false);
        }
        catch (Exception ex) when (ex is UnauthorizedAccessException or IOException)
        {
            throw new InvalidOperationException(SetupLoc.F("该位置没有写入权限：{0}", ex.Message), ex);
        }
        finally
        {
            try { if (File.Exists(probe)) File.Delete(probe); } catch { /* 忽略 */ }
        }

        // 先解压到同目录的临时暂存文件夹：解压失败/取消不会破坏旧版本；
        // 只有完整释放成功后才替换旧程序目录，并能彻底清除上一版的旧 jar。
        string staging = Path.Combine(root, ".hellomind-staging-" + Guid.NewGuid().ToString("N"));
        Directory.CreateDirectory(staging);
        string stagingWithSep = staging + Path.DirectorySeparatorChar;

        try
        {
            reporter.Report(1, SetupLoc.T("复制文件"), SetupLoc.F("正在释放 {0} 个文件…", files.Count), 0.04, force: true);
            byte[] buffer = new byte[1024 * 1024];

            // ── 阶段 1：复制文件（边解压边按字节回报进度） ──
            foreach (var entry in files)
            {
                ct.ThrowIfCancellationRequested();
                string? destPath = ResolveEntryDestination(staging, commonRoot, entry.FullName);
                if (destPath == null)
                    throw new InvalidDataException(SetupLoc.F("安装包包含非法路径：{0}", entry.FullName));

                string? destDir = Path.GetDirectoryName(destPath);
                if (!string.IsNullOrEmpty(destDir))
                    Directory.CreateDirectory(destDir);

                await using (var src = entry.Open())
                await using (var dst = new FileStream(destPath, FileMode.Create, FileAccess.Write, FileShare.None, 1 << 20, FileOptions.Asynchronous | FileOptions.SequentialScan))
                {
                    int read;
                    while ((read = await src.ReadAsync(buffer.AsMemory(0, buffer.Length), ct).ConfigureAwait(false)) > 0)
                    {
                        await dst.WriteAsync(buffer.AsMemory(0, read), ct).ConfigureAwait(false);
                        reporter.BytesDone += read;
                        double frac = 0.04 + 0.80 * (reporter.BytesDone / (double)Math.Max(1, totalBytes));
                        reporter.Report(1, SetupLoc.T("复制文件"), SetupLoc.F("正在释放 {0}", Path.GetFileName(destPath)), frac);
                    }
                }

                try { File.SetLastWriteTimeUtc(destPath, entry.LastWriteTime.UtcDateTime); } catch { /* 某些文件系统不支持，忽略 */ }
            }

            // ── 阶段 1b：写入卸载程序（优先使用内嵌的轻量卸载程序，回退为复制安装器自身） ──
            ct.ThrowIfCancellationRequested();
            reporter.Report(1, SetupLoc.T("复制文件"), SetupLoc.T("写入卸载程序…"), 0.04 + 0.80 * (reporter.BytesDone / (double)Math.Max(1, totalBytes)), force: true);
            string stagedUninstall = Path.Combine(staging, UninstallExeName);
            if (needCopySelf)
            {
                await using var src = new FileStream(selfPath, FileMode.Open, FileAccess.Read, FileShare.Read, 1 << 20, FileOptions.Asynchronous | FileOptions.SequentialScan);
                await using var dst = new FileStream(stagedUninstall, FileMode.Create, FileAccess.Write, FileShare.None, 1 << 20, FileOptions.Asynchronous | FileOptions.SequentialScan);
                int read;
                while ((read = await src.ReadAsync(buffer.AsMemory(0, buffer.Length), ct).ConfigureAwait(false)) > 0)
                {
                    await dst.WriteAsync(buffer.AsMemory(0, read), ct).ConfigureAwait(false);
                    reporter.BytesDone += read;
                    double frac = 0.04 + 0.80 * (reporter.BytesDone / (double)Math.Max(1, totalBytes));
                    reporter.Report(1, SetupLoc.T("复制文件"), SetupLoc.T("写入卸载程序…"), frac);
                }
            }
            else
            {
                using var uninst = typeof(InstallerEngine).Assembly.GetManifestResourceStream(UninstallerResourceName)
                                   ?? throw new InvalidOperationException(SetupLoc.T("安装包缺少卸载程序组件，请重新下载安装程序。"));
                await using var dst = new FileStream(stagedUninstall, FileMode.Create, FileAccess.Write, FileShare.None, 1 << 20, FileOptions.Asynchronous | FileOptions.SequentialScan);
                int read;
                while ((read = await uninst.ReadAsync(buffer.AsMemory(0, buffer.Length), ct).ConfigureAwait(false)) > 0)
                {
                    await dst.WriteAsync(buffer.AsMemory(0, read), ct).ConfigureAwait(false);
                    reporter.BytesDone += read;
                    double frac = 0.04 + 0.80 * (reporter.BytesDone / (double)Math.Max(1, totalBytes));
                    reporter.Report(1, SetupLoc.T("复制文件"), SetupLoc.T("写入卸载程序…"), frac);
                }
            }

            if (!File.Exists(Path.Combine(staging, AppExeName)))
                throw new InvalidOperationException(SetupLoc.T("安装包中未找到 HelloMind.exe，安装无法继续。"));

            // ── 阶段 1c：用暂存目录完整替换程序文件（同卷移动，瞬间完成） ──
            ct.ThrowIfCancellationRequested();
            reporter.Report(1, SetupLoc.T("复制文件"), SetupLoc.T("正在替换程序文件…"), 0.86, force: true);
            if (!stagingWithSep.StartsWith(root + Path.DirectorySeparatorChar, StringComparison.OrdinalIgnoreCase))
                throw new InvalidOperationException(SetupLoc.T("暂存目录不在安装目录内，已中止。"));

            foreach (var existing in Directory.EnumerateFileSystemEntries(root))
            {
                if (SamePath(existing, staging))
                    continue;
                DeleteEntry(existing);
            }
            foreach (var staged in Directory.EnumerateFileSystemEntries(staging))
            {
                string dest = Path.Combine(root, Path.GetFileName(staged));
                MoveEntryWithRetry(staged, dest);
            }
            TryDeleteDirectory(staging);

            string targetExe = Path.Combine(root, AppExeName);

            // ── 阶段 2：写入系统集成（快捷方式 + 卸载登记） ──
            // 程序文件已替换完成后不再响应取消，避免留下“新文件已就位但快捷方式/登记不完整”的中间状态。
            reporter.Report(2, SetupLoc.T("写入系统集成"), SetupLoc.T("创建开始菜单快捷方式…"), 0.90, force: true);
            string description = SetupLoc.T("HelloMind 思维导图 - 开源、免费、完全离线的思维导图软件");
            ShortcutHelper.CreateShortcut(ShortcutHelper.StartMenuShortcutPath, targetExe, root, description, targetExe);

            if (desktopShortcut)
            {
                reporter.Report(2, SetupLoc.T("写入系统集成"), SetupLoc.T("创建桌面快捷方式…"), 0.93, force: true);
                ShortcutHelper.CreateShortcut(ShortcutHelper.DesktopShortcutPath, targetExe, root, description, targetExe);
            }
            else if (ShortcutHelper.IsShortcutFor(ShortcutHelper.DesktopShortcutPath, targetExe))
            {
                ShortcutHelper.TryDeleteShortcut(ShortcutHelper.DesktopShortcutPath);
            }

            reporter.Report(2, SetupLoc.T("写入系统集成"), SetupLoc.T("登记卸载信息…"), 0.96, force: true);
            WriteUninstallRegistration(root, targetExe, targetUninstall, totalBytes);
            reporter.Report(2, SetupLoc.T("写入系统集成"), SetupLoc.T("登记默认打开方式…"), 0.98, force: true);
            try
            {
                RegisterFileAssociations(targetExe);
            }
            catch
            {
                // 文件关联属于系统集成的增强项，失败不应回滚已经完成的程序安装。
            }
        }
        catch
        {
            TryDeleteDirectory(staging);
            throw;
        }
    }

    /// <summary>
    /// 把暂存目录中的条目移动到安装目录。杀毒/索引器可能短暂占用新写入的文件夹，
    /// 直接 Directory.Move 偶尔会抛 Access Denied；先短重试，仍失败则退回复制后删除，
    /// 避免“全新安装到任意文件夹”在最后替换阶段失败。
    /// </summary>
    private static void MoveEntryWithRetry(string source, string dest)
    {
        for (int attempt = 0; attempt < 5; attempt++)
        {
            try
            {
                if (Directory.Exists(source))
                    Directory.Move(source, dest);
                else
                    File.Move(source, dest);
                return;
            }
            catch (Exception ex) when (ex is IOException or UnauthorizedAccessException)
            {
                if (attempt >= 4)
                    break;
                Thread.Sleep(180 * (attempt + 1));
            }
        }

        if (Directory.Exists(source))
        {
            CopyDirectoryRecursive(source, dest);
            TryDeleteDirectory(source);
        }
        else
        {
            File.Copy(source, dest, overwrite: true);
            File.SetAttributes(source, FileAttributes.Normal);
            File.Delete(source);
        }
    }

    private static void CopyDirectoryRecursive(string source, string dest)
    {
        Directory.CreateDirectory(dest);
        foreach (string dir in Directory.EnumerateDirectories(source, "*", SearchOption.AllDirectories))
        {
            string rel = Path.GetRelativePath(source, dir);
            Directory.CreateDirectory(Path.Combine(dest, rel));
        }
        foreach (string file in Directory.EnumerateFiles(source, "*", SearchOption.AllDirectories))
        {
            string rel = Path.GetRelativePath(source, file);
            string target = Path.Combine(dest, rel);
            Directory.CreateDirectory(Path.GetDirectoryName(target)!);
            File.Copy(file, target, overwrite: true);
        }
    }

    private static void DeleteEntry(string path)
    {
        if (Directory.Exists(path))
            TryDeleteDirectory(path);
        else
        {
            try
            {
                File.SetAttributes(path, FileAttributes.Normal);
                File.Delete(path);
            }
            catch
            {
                // 交由外部删除失败时统一报错
            }
        }
    }

    public async Task UninstallAsync(string installDir, bool removeUserData, IProgress<UninstallProgress>? progress, CancellationToken ct)
    {
        string root = NormalizeDirectory(installDir);
        if (!File.Exists(Path.Combine(root, AppExeName)))
            throw new InvalidOperationException(SetupLoc.T("未找到 HelloMind 安装目录，无法卸载。"));
        if (IsHelloMindRunning())
            throw new InvalidOperationException(SetupLoc.T("检测到 HelloMind 正在运行。请先关闭所有 HelloMind 窗口，再卸载。"));

        string selfPath = Environment.ProcessPath ?? string.Empty;
        var sw = Stopwatch.StartNew();
        double lastReport = -1;
        void Report(double frac, int step, string stage, string detail, bool force = false)
        {
            double now = sw.Elapsed.TotalSeconds;
            if (!force && step == 1 && now - lastReport < 0.045)
                return;
            lastReport = now;
            progress?.Report(new UninstallProgress(Math.Clamp(frac, 0, 1), step, stage, detail));
        }

        Report(0.01, 0, SetupLoc.T("准备卸载"), SetupLoc.T("正在检查安装目录…"), force: true);
        ct.ThrowIfCancellationRequested();

        var allFiles = Directory.EnumerateFiles(root, "*", SearchOption.AllDirectories).ToList();
        long totalBytes = 0;
        foreach (var f in allFiles)
        {
            if (SamePath(f, selfPath))
                continue;
            try { totalBytes += new FileInfo(f).Length; } catch { /* 忽略 */ }
        }

        long doneBytes = 0;
        var failures = new List<string>();
        Report(0.04, 1, SetupLoc.T("移除文件"), SetupLoc.T("正在移除程序文件…"), force: true);

        bool shellCleaned = false;
        void CleanupShellOnce()
        {
            if (shellCleaned) return;
            shellCleaned = true;
            failures.AddRange(CleanupShellIntegration());
        }

        try
        {
            foreach (var file in allFiles)
            {
                ct.ThrowIfCancellationRequested();
                long len = 0;
                try { len = new FileInfo(file).Length; } catch { /* 忽略 */ }

                // 卸载程序自身（当前进程的可执行文件）保留到最后由 cmd 删除
                if (SamePath(file, selfPath))
                    continue;

                try
                {
                    File.SetAttributes(file, FileAttributes.Normal);
                    File.Delete(file);
                }
                catch (Exception ex)
                {
                    failures.Add($"{Path.GetFileName(file)}（{ex.Message}）");
                }

                doneBytes += len;
                Report(0.04 + 0.80 * (doneBytes / (double)Math.Max(1, totalBytes)), 1, SetupLoc.T("移除文件"), SetupLoc.F("正在移除 {0}", Path.GetFileName(file)));
            }
        }
        catch (OperationCanceledException)
        {
            // 主程序已删除后取消：立即清掉快捷方式、卸载登记与文件关联，避免留下悬空入口。
            if (!File.Exists(Path.Combine(root, AppExeName)))
                CleanupShellOnce();
            throw;
        }
        if (!File.Exists(Path.Combine(root, AppExeName)))
            CleanupShellOnce();

        // 删除空子目录（保留根目录与正在运行的卸载程序）
        try
        {
            foreach (var dir in Directory.EnumerateDirectories(root, "*", SearchOption.AllDirectories)
                         .OrderByDescending(d => d.Length))
            {
                ct.ThrowIfCancellationRequested();
                if (SamePath(dir, root))
                    continue;
                try
                {
                    if (!Directory.EnumerateFileSystemEntries(dir).Any())
                        Directory.Delete(dir, false);
                }
                catch
                {
                    // 目录中仍有保留文件（例如自删中的 uninstall.exe）时忽略
                }
            }
        }
        catch
        {
            // 枚举失败时忽略
        }

        ct.ThrowIfCancellationRequested();
        Report(0.88, 2, SetupLoc.T("清理登记"), SetupLoc.T("移除快捷方式与卸载登记…"), force: true);
        CleanupShellOnce();

        if (removeUserData)
        {
            ct.ThrowIfCancellationRequested();
            Report(0.94, 2, SetupLoc.T("清理登记"), SetupLoc.T("移除设置与恢复记录…"), force: true);
            if (!TryDeleteDirectory(UserDataDir))
                failures.Add(SetupLoc.T("用户数据目录（部分文件可能正被占用）"));
        }

        // 为“完成”界面稍作停顿，避免进度条瞬间跳完；取消时立即返回
        try { await Task.Delay(220, ct).ConfigureAwait(false); } catch (OperationCanceledException) { throw; }

        Report(1.0, 3, SetupLoc.T("完成"), SetupLoc.T("程序文件已移除，关闭窗口后将清理安装目录"), force: true);

        if (failures.Count > 0)
            throw new IOException(SetupLoc.T("以下项目未能完全移除：") + "\n" + string.Join("\n", failures));
    }

    /// <summary>
    /// 清理所有 Shell 集成：开始菜单/桌面快捷方式、控制面板卸载登记与文件关联。
    /// 可重复调用；单项失败不会中断其余清理，返回失败说明列表。
    /// </summary>
    public static List<string> CleanupShellIntegration()
    {
        var failures = new List<string>();
        ShortcutHelper.TryDeleteShortcut(ShortcutHelper.StartMenuShortcutPath);
        ShortcutHelper.TryDeleteShortcut(ShortcutHelper.DesktopShortcutPath);
        try
        {
            Registry.CurrentUser.DeleteSubKeyTree(UninstallRegSubKey, throwOnMissingSubKey: false);
        }
        catch (Exception ex)
        {
            failures.Add(SetupLoc.F("卸载登记（{0}）", ex.Message));
        }
        try
        {
            UnregisterFileAssociations();
        }
        catch (Exception ex)
        {
            failures.Add(SetupLoc.F("文件关联（{0}）", ex.Message));
        }
        return failures;
    }

    public static void WriteUninstallRegistration(string root, string exePath, string uninstallExePath, long totalBytes)
    {
        using var key = Registry.CurrentUser.CreateSubKey(UninstallRegSubKey, writable: true)
                        ?? throw new InvalidOperationException(SetupLoc.T("无法写入当前用户的卸载登记信息。"));
        key.SetValue("DisplayName", DisplayName, RegistryValueKind.String);
        key.SetValue("DisplayVersion", AppVersion, RegistryValueKind.String);
        key.SetValue("Publisher", Publisher, RegistryValueKind.String);
        key.SetValue("DisplayIcon", exePath + ",0", RegistryValueKind.String);
        key.SetValue("InstallLocation", root, RegistryValueKind.String);
        key.SetValue("UninstallString", $"\"{uninstallExePath}\" --uninstall", RegistryValueKind.String);
        key.SetValue("NoModify", 1, RegistryValueKind.DWord);
        key.SetValue("NoRepair", 1, RegistryValueKind.DWord);
        key.SetValue("InstallDate", DateTime.Now.ToString("yyyyMMdd"), RegistryValueKind.String);
        try
        {
            key.SetValue("EstimatedSize", (int)Math.Max(1, totalBytes / 1024), RegistryValueKind.DWord);
        }
        catch
        {
            // 文件过大时忽略大小估算
        }
        key.SetValue("Comments", "开源、免费、完全离线的 Windows 思维导图软件", RegistryValueKind.String);
        key.SetValue("URLInfoAbout", "https://github.com/looomix/HelloMind", RegistryValueKind.String);
        key.SetValue("HelpLink", "https://github.com/looomix/HelloMind/issues", RegistryValueKind.String);
        key.SetValue("URLUpdateInfo", "https://github.com/looomix/HelloMind/releases", RegistryValueKind.String);
    }

    /// <summary>HelloMind.exe 打开单个关联文件的命令行（"%1" 由 Shell 替换为实际文件路径）。</summary>
    public static string BuildOpenCommand(string exePath) => $"\"{exePath}\" \"%1\"";

    /// <summary>
    /// 将 HelloMind 登记为当前用户下所有兼容扩展名的默认打开程序：
    /// ProgID（图标 + shell open 命令）、RegisteredApplications/Capabilities、每个扩展名的
    /// HKCU\Software\Classes 默认值与 OpenWithProgids，并清理旧 UserChoice 让新关联立即生效。
    /// 所有写入都在 HKCU，无需管理员权限。
    /// </summary>
    public static void RegisterFileAssociations(string exePath)
    {
        string command = BuildOpenCommand(exePath);
        string icon = $"\"{exePath}\",0";

        using (var prog = Registry.CurrentUser.CreateSubKey($@"Software\Classes\{ProgId}", writable: true)
                         ?? throw new InvalidOperationException(SetupLoc.T("无法写入文件类型登记。")))
        {
            prog.SetValue("", "HelloMind 思维导图", RegistryValueKind.String);
            prog.SetValue("FriendlyTypeName", "HelloMind 思维导图", RegistryValueKind.String);
            using (var iconKey = prog.CreateSubKey("DefaultIcon"))
                iconKey?.SetValue("", icon, RegistryValueKind.String);
            using (var cmdKey = prog.CreateSubKey(@"shell\open\command"))
                cmdKey?.SetValue("", command, RegistryValueKind.String);
        }

        using (var caps = Registry.CurrentUser.CreateSubKey(CapabilitiesRegSubKey, writable: true)
                          ?? throw new InvalidOperationException(SetupLoc.T("无法写入应用能力登记。")))
        {
            caps.SetValue("ApplicationName", DisplayName, RegistryValueKind.String);
            caps.SetValue("ApplicationDescription", "开源、免费、完全离线的思维导图软件", RegistryValueKind.String);
            caps.SetValue("ApplicationIcon", icon, RegistryValueKind.String);
            using var fa = caps.CreateSubKey("FileAssociations");
            if (fa != null)
            {
                foreach (string ext in AssociatedExtensions)
                    fa.SetValue(ext, ProgId, RegistryValueKind.String);
            }
        }

        using (var regApps = Registry.CurrentUser.CreateSubKey(@"Software\RegisteredApplications", writable: true))
            regApps?.SetValue(RegisteredApplicationName, CapabilitiesRegSubKey, RegistryValueKind.String);

        using (var app = Registry.CurrentUser.CreateSubKey($@"Software\Classes\Applications\{AppExeName}", writable: true))
        {
            app?.SetValue("FriendlyAppName", DisplayName, RegistryValueKind.String);
            using (var supported = app?.CreateSubKey("SupportedTypes"))
            {
                if (supported != null)
                {
                    foreach (string ext in AssociatedExtensions)
                        supported.SetValue(ext, "", RegistryValueKind.String);
                }
            }
            using (var appIcon = app?.CreateSubKey("DefaultIcon"))
                appIcon?.SetValue("", icon, RegistryValueKind.String);
            using (var appCmd = app?.CreateSubKey(@"shell\open\command"))
                appCmd?.SetValue("", command, RegistryValueKind.String);
        }

        using var backup = Registry.CurrentUser.CreateSubKey(AssociationBackupRegSubKey, writable: true);
        foreach (string ext in AssociatedExtensions)
        {
            string extKeyPath = $@"Software\Classes\{ext}";
            using (var extKey = Registry.CurrentUser.CreateSubKey(extKeyPath, writable: true)
                                ?? throw new InvalidOperationException(SetupLoc.F("无法登记 {0} 文件关联。", ext)))
            {
                string? previousDefault = extKey.GetValue("") as string;
                // 备份安装前的实际默认程序：Windows 的 UserChoice/UserChoiceLatest 优先级高于
                // Classes\.ext 默认值，卸载时用它恢复为原先的默认类名。
                string? oldChoice = ReadUserChoiceProgId(ext);
                if (backup != null && backup.GetValue(ext + "|choice") == null &&
                    !string.IsNullOrWhiteSpace(oldChoice) && !IsHelloMindAssociation(oldChoice))
                {
                    backup.SetValue(ext + "|choice", oldChoice, RegistryValueKind.String);
                }
                if (backup != null && backup.GetValue(ext) == null &&
                    !string.IsNullOrWhiteSpace(previousDefault) &&
                    !string.Equals(previousDefault, ProgId, StringComparison.OrdinalIgnoreCase))
                {
                    backup.SetValue(ext, previousDefault, RegistryValueKind.String);
                }
                extKey.SetValue("", ProgId, RegistryValueKind.String);
                using (var openWith = extKey.CreateSubKey("OpenWithProgids"))
                    openWith?.SetValue(ProgId, "", RegistryValueKind.String);
            }

            using (var feOpenWith = Registry.CurrentUser.CreateSubKey(
                       $@"Software\Microsoft\Windows\CurrentVersion\Explorer\FileExts\{ext}\OpenWithProgids", writable: true))
            {
                feOpenWith?.SetValue(ProgId, "", RegistryValueKind.String);
            }

            // Windows 10/11 的 UserChoice / UserChoiceLatest 带校验哈希，不能伪造；删除旧的
            // 选择记录后，Shell 会回退到刚写入的 HKCU\Software\Classes\.ext 默认值。
            TryResetUserChoice(ext);
        }

        NotifyAssociationsChanged();
    }

    /// <summary>移除 HelloMind 写入的文件关联，并尽量恢复安装前的默认类名。</summary>
    public static void UnregisterFileAssociations()
    {
        using var backup = Registry.CurrentUser.OpenSubKey(AssociationBackupRegSubKey);
        foreach (string ext in AssociatedExtensions)
        {
            try
            {
                using (var extKey = Registry.CurrentUser.OpenSubKey($@"Software\Classes\{ext}", writable: true))
                {
                    if (extKey != null)
                    {
                        string? current = extKey.GetValue("") as string;
                        if (string.Equals(current, ProgId, StringComparison.OrdinalIgnoreCase))
                        {
                            string? restoredChoice = backup?.GetValue(ext + "|choice") as string;
                            string? restore = !string.IsNullOrWhiteSpace(restoredChoice) ? restoredChoice : backup?.GetValue(ext) as string;
                            if (!string.IsNullOrWhiteSpace(restore))
                                extKey.SetValue("", restore, RegistryValueKind.String);
                            else
                                extKey.DeleteValue("", throwOnMissingValue: false);
                        }
                        using var openWith = extKey.OpenSubKey("OpenWithProgids", writable: true);
                        openWith?.DeleteValue(ProgId, throwOnMissingValue: false);
                    }
                }

                using (var feOpenWith = Registry.CurrentUser.OpenSubKey(
                           $@"Software\Microsoft\Windows\CurrentVersion\Explorer\FileExts\{ext}\OpenWithProgids", writable: true))
                {
                    feOpenWith?.DeleteValue(ProgId, throwOnMissingValue: false);
                }

                RemoveHelloMindUserChoice(ext);
            }
            catch
            {
                // 某个扩展名的登记被系统策略锁定时，继续清理其余扩展名。
            }
        }

        TryDeleteKey($@"Software\Classes\{ProgId}");
        TryDeleteKey($@"Software\Classes\Applications\{AppExeName}");
        try
        {
            using var regApps = Registry.CurrentUser.OpenSubKey(@"Software\RegisteredApplications", writable: true);
            regApps?.DeleteValue(RegisteredApplicationName, throwOnMissingValue: false);
        }
        catch { /* 忽略 */ }
        TryDeleteKey(@"Software\HelloMind");
        NotifyAssociationsChanged();
    }

    private static bool IsHelloMindAssociation(string? progId)
    {
        if (string.IsNullOrWhiteSpace(progId))
            return false;
        return string.Equals(progId, ProgId, StringComparison.OrdinalIgnoreCase)
            || string.Equals(progId, $@"Applications\{AppExeName}", StringComparison.OrdinalIgnoreCase)
            || string.Equals(progId, AppExeName, StringComparison.OrdinalIgnoreCase);
    }

    private static string? ReadUserChoiceProgId(string ext)
    {
        string basePath = $@"Software\Microsoft\Windows\CurrentVersion\Explorer\FileExts\{ext}";
        try
        {
            using (var uc = Registry.CurrentUser.OpenSubKey(basePath + @"\UserChoice"))
            {
                if (uc?.GetValue("ProgId") is string p && !string.IsNullOrWhiteSpace(p))
                    return p;
            }
            using (var ucl = Registry.CurrentUser.OpenSubKey(basePath + @"\UserChoiceLatest"))
            {
                if (ucl?.GetValue("ProgId") is string p1 && !string.IsNullOrWhiteSpace(p1))
                    return p1;
            }
            using (var uclProg = Registry.CurrentUser.OpenSubKey(basePath + @"\UserChoiceLatest\ProgId"))
            {
                if (uclProg?.GetValue("ProgId") is string p2 && !string.IsNullOrWhiteSpace(p2))
                    return p2;
            }
        }
        catch { /* 权限受限时忽略 */ }
        return null;
    }

    private static void RemoveHelloMindUserChoice(string ext)
    {
        string basePath = $@"Software\Microsoft\Windows\CurrentVersion\Explorer\FileExts\{ext}";
        try
        {
            if (IsHelloMindAssociation(ReadUserChoiceProgId(ext)))
                TryResetUserChoice(ext);
        }
        catch { /* 忽略 */ }
    }

    private static void TryResetUserChoice(string ext)
    {
        string basePath = $@"Software\Microsoft\Windows\CurrentVersion\Explorer\FileExts\{ext}";
        // Win10 使用 UserChoice；Win11 较新版本还会同时写 UserChoiceLatest。
        TryDeleteKey(basePath + @"\UserChoice");
        TryDeleteKey(basePath + @"\UserChoiceLatest");
    }

    private static void TryDeleteKey(string subKey)
    {
        try { Registry.CurrentUser.DeleteSubKeyTree(subKey, throwOnMissingSubKey: false); }
        catch { /* 忽略 */ }
    }

    private static void NotifyAssociationsChanged()
    {
        try { SHChangeNotify(SHCNE_ASSOCCHANGED, SHCNF_IDLIST, IntPtr.Zero, IntPtr.Zero); }
        catch { /* 忽略 Shell 通知失败 */ }
    }

    public static bool TryDeleteDirectory(string dir)
    {
        try
        {
            if (!Directory.Exists(dir))
                return true;
            foreach (var f in Directory.EnumerateFiles(dir, "*", SearchOption.AllDirectories))
            {
                try { File.SetAttributes(f, FileAttributes.Normal); } catch { /* 忽略 */ }
            }
            Directory.Delete(dir, recursive: true);
            return true;
        }
        catch
        {
            return false;
        }
    }

    private static bool SamePath(string a, string b)
    {
        try
        {
            return string.Equals(Path.GetFullPath(a), Path.GetFullPath(b), StringComparison.OrdinalIgnoreCase);
        }
        catch
        {
            return false;
        }
    }

    /// <summary>如果 zip 所有条目都在同一个顶层目录中，返回带结尾分隔符的前缀（如 "HelloMind-0.1.2-win-x64/"）。</summary>
    public static string? DetectCommonRoot(IReadOnlyCollection<ZipArchiveEntry> entries)
    {
        if (entries.Count == 0)
            return null;
        string? first = null;
        foreach (var e in entries)
        {
            string name = e.FullName.Replace('\\', '/');
            int idx = name.IndexOf('/');
            if (idx <= 0)
                return null;
            string seg = name.Substring(0, idx + 1);
            if (first == null)
                first = seg;
            else if (!string.Equals(first, seg, StringComparison.Ordinal))
                return null;
        }
        return first;
    }

    /// <summary>把 zip 条目路径映射到目标路径（含 zip-slip 防护）。</summary>
    public static string? ResolveEntryDestination(string root, string? commonRoot, string entryFullName)
    {
        string rootWithSep = root.TrimEnd(Path.DirectorySeparatorChar, Path.AltDirectorySeparatorChar) + Path.DirectorySeparatorChar;
        string rel = entryFullName;
        if (commonRoot != null && rel.StartsWith(commonRoot, StringComparison.Ordinal))
            rel = rel.Substring(commonRoot.Length);
        rel = rel.Replace('/', Path.DirectorySeparatorChar).Replace('\\', Path.DirectorySeparatorChar).TrimStart(Path.DirectorySeparatorChar);
        if (rel.Length == 0)
            return null;
        string destPath = Path.GetFullPath(Path.Combine(root, rel));
        if (!destPath.StartsWith(rootWithSep, StringComparison.OrdinalIgnoreCase))
            return null;
        return destPath;
    }

    private sealed class Reporter
    {
        private readonly IProgress<InstallProgress>? _progress;
        private readonly Stopwatch _sw;
        private double _lastReportAt = -1;
        private int _lastStep = -1;
        public long BytesDone;
        public long BytesTotal { get; }

        public Reporter(IProgress<InstallProgress>? progress, long totalBytes)
        {
            _progress = progress;
            BytesTotal = totalBytes;
            _sw = Stopwatch.StartNew();
        }

        public void Report(int step, string stage, string detail, double fraction, bool force = false)
        {
            if (_progress == null)
                return;
            double now = _sw.Elapsed.TotalSeconds;
            if (!force && step == _lastStep && now - _lastReportAt < 0.045)
                return;
            _lastReportAt = now;
            _lastStep = step;
            double speed = now > 0.25 ? BytesDone / now : 0;
            _progress.Report(new InstallProgress(
                Math.Clamp(fraction, 0, 1),
                step,
                stage,
                detail,
                BytesDone,
                BytesTotal,
                speed));
        }
    }
}