using System;
using System.Collections.Generic;
using System.Diagnostics;
using System.IO;
using System.Threading;
using System.Threading.Tasks;
using Avalonia.Controls;
using Avalonia.Input;
using Avalonia.Interactivity;
using Avalonia.Media;
using Avalonia.Media.Imaging;
using Avalonia.Platform;
using Avalonia.Platform.Storage;
using Avalonia.Threading;
using HelloMind.Setup.Controls;
using Microsoft.Win32;

namespace HelloMind.Setup;

public partial class MainWindow : Window
{
    private enum Phase { Ready, Installing, Done, Error, Uninstalling, UninstallDone }

    private static IReadOnlyList<string> InstallSteps() =>
        new[] { SetupLoc.T("准备"), SetupLoc.T("复制文件"), SetupLoc.T("写入集成"), SetupLoc.T("完成") };

    private static IReadOnlyList<string> UninstallSteps() =>
        new[] { SetupLoc.T("准备"), SetupLoc.T("移除文件"), SetupLoc.T("清理登记"), SetupLoc.T("完成") };

    private static readonly IBrush MutedBrush = new SolidColorBrush(Color.Parse("#6B6887"));
    private static readonly IBrush ErrorBrush = new SolidColorBrush(Color.Parse("#D92D4B"));

    private readonly InstallerEngine _engine = new();
    private readonly bool _uninstallMode;
    private readonly DispatcherTimer _smoothing;

    private CancellationTokenSource? _cts;
    private Phase _phase = Phase.Ready;
    private string _installDir = string.Empty;
    private string _uninstallDir = string.Empty;
    private string? _pendingCleanupDir;
    private double _target;
    private double _displayed;
    private PayloadStats? _stats;
    private bool _cancelRequested;
    private bool _hasLegacyMsi;
    private bool _installInitialized;

    public MainWindow() : this(false)
    {
    }

    public MainWindow(bool uninstallMode)
    {
        _uninstallMode = uninstallMode;
        InitializeComponent();
        Title = _uninstallMode ? SetupLoc.T("HelloMind 卸载程序") : SetupLoc.T("HelloMind 安装程序");

        try
        {
            // 安装程序与独立卸载程序的程序集名称不同，动态取当前程序集名，
            // 确保卸载程序也能加载图标与品牌 Logo。
            string assemblyName = typeof(MainWindow).Assembly.GetName().Name ?? "HelloMind-Setup";
            using (var ico = AssetLoader.Open(new Uri($"avares://{assemblyName}/Assets/app.ico")))
                Icon = new WindowIcon(ico);
            using (var png = AssetLoader.Open(new Uri($"avares://{assemblyName}/Assets/app.png")))
            {
                LogoImage.Source = new Bitmap(png);
                png.Position = 0;
                GateLogoImage.Source = new Bitmap(png);
            }
        }
        catch
        {
            // 图标资源缺失不影响安装流程
        }

        VersionChip.Text = $"v{InstallerEngine.AppVersion} · Windows x64";
        GateVersionChip.Text = VersionChip.Text;
        LanguageCombo.ItemsSource = SetupLoc.Languages;
        int defaultLanguageIndex = 0;
        for (int i = 0; i < SetupLoc.Languages.Count; i++)
        {
            if (SetupLoc.Languages[i].Id == SetupLoc.SystemDefaultId)
            {
                defaultLanguageIndex = i;
                break;
            }
        }
        LanguageCombo.SelectedIndex = defaultLanguageIndex;

        _smoothing = new DispatcherTimer { Interval = TimeSpan.FromMilliseconds(33) };
        _smoothing.Tick += (_, _) => OnSmoothTick();
        _smoothing.Start();

        KeyDown += OnWindowKeyDown;
        Closing += OnWindowClosing;
        Closed += (_, _) =>
        {
            _smoothing.Stop();
            try { _cts?.Cancel(); } catch { /* 忽略 */ }
            _cts?.Dispose();
            _cts = null;
        };

        if (_uninstallMode)
        {
            SetupLoc.SetLanguage(SetupLoc.SystemDefaultId);
            LanguageGate.IsVisible = false;
            MainContent.IsVisible = true;
            InitUninstallMode();
        }
        else
        {
            LanguageGate.IsVisible = true;
            MainContent.IsVisible = false;
            var initial = LanguageCombo.SelectedItem as SetupLanguage ?? SetupLoc.Languages[0];
            SetupLoc.SetLanguage(initial.Id);
            ApplyGateLanguage();
        }
    }

    private SetupLanguage SelectedGateLanguage =>
        LanguageCombo.SelectedItem as SetupLanguage ?? SetupLoc.Languages[0];

    private void LanguageCombo_SelectionChanged(object? sender, SelectionChangedEventArgs e)
    {
        if (LanguageGate == null || !LanguageGate.IsVisible)
            return;
        SetupLoc.SetLanguage(SelectedGateLanguage.Id);
        ApplyGateLanguage();
    }

    private void LanguageContinue_Click(object? sender, RoutedEventArgs e)
    {
        SetupLoc.SetLanguage(SelectedGateLanguage.Id);
        LanguageGate.IsVisible = false;
        MainContent.IsVisible = true;
        if (!_installInitialized)
        {
            _installInitialized = true;
            InitInstallMode();
        }
        ApplyChromeLanguage();
        UpdateDestHint();
        ClearDetail();
    }

    private void ApplyGateLanguage()
    {
        GateBrandLine.Text = SetupLoc.T("HelloMind 安装程序");
        GateTitle.Text = SetupLoc.T("选择语言");
        GateSubtitle.Text = SetupLoc.T("开始前，请选择你希望使用的界面语言。");
        GateHint.Text = SetupLoc.T("安装完成后，可在 HelloMind 内随时切换语言。");
        GateContinueButton.Content = SetupLoc.T("继续");
        GateFootText.Text = SetupLoc.T("仅写入当前用户 · 自动关联导图格式 · 无需管理员权限");
        ToolTip.SetTip(GateMinimizeButton, SetupLoc.T("最小化"));
        ToolTip.SetTip(GateCloseButton, SetupLoc.T("关闭"));
    }

    private void ApplyChromeLanguage()
    {
        Title = _uninstallMode ? SetupLoc.T("HelloMind 卸载程序") : SetupLoc.T("HelloMind 安装程序");
        HeadlineText.Text = _uninstallMode ? SetupLoc.T("卸载 HelloMind") : SetupLoc.T("安装 HelloMind");
        SubText.Text = _uninstallMode
            ? SetupLoc.T("将移除 HelloMind 的程序文件、快捷方式、文件关联与卸载登记，默认保留你的设置与恢复记录。")
            : SetupLoc.T("开源、离线、无广告的思维导图，让想法清晰生长。");
        DestinationLabel.Text = _uninstallMode ? SetupLoc.T("卸载位置") : SetupLoc.T("安装位置");
        DestText.Watermark = SetupLoc.T("例如 D:\\Apps\\HelloMind");
        ToolTip.SetTip(DestText, SetupLoc.T("可直接输入任意安装路径，不存在的文件夹会自动创建"));
        ChangeDirButton.Content = SetupLoc.T("更改…");
        ToolTip.SetTip(ChangeDirButton, SetupLoc.T("选择安装位置；选中磁盘根目录或已有文件夹时会自动创建其下的 HelloMind 文件夹"));
        DesktopShortcutBox.Content = SetupLoc.T("创建桌面快捷方式");
        LaunchAfterBox.Content = SetupLoc.T("安装完成后启动 HelloMind");
        RemoveDataBox.Content = SetupLoc.T("同时删除设置与恢复记录");
        FootNote.Text = _uninstallMode
            ? SetupLoc.T("仅移除当前用户安装 · 卸载时自动解除文件关联 · 完全离线")
            : SetupLoc.T("仅写入当前用户 · 自动关联导图格式 · 无需管理员权限");
        OpenFolderButton.Content = SetupLoc.T("打开安装目录");
        ProgressLine.Labels = _uninstallMode ? UninstallSteps() : InstallSteps();
        ToolTip.SetTip(MinimizeButton, SetupLoc.T("最小化"));
        ToolTip.SetTip(CloseButton, SetupLoc.T("关闭"));
    }

    private void InitInstallMode()
    {
        _installDir = InstallerEngine.ResolveDefaultInstallDir(InstallerEngine.ReadRegisteredInstallLocation());
        DestText.IsReadOnly = false;
        DestText.Text = _installDir;
        ProgressLine.Labels = InstallSteps();
        StageText.Text = SetupLoc.T("准备安装");
        DestHint.Text = SetupLoc.T("正在读取安装包信息…");
        _hasLegacyMsi = InstallerEngine.FindLegacyMsiProducts().Count > 0;
        ApplyChromeLanguage();
        ApplyReadyUi();
        _ = LoadStatsAsync();
    }

    private void InitUninstallMode()
    {
        _uninstallDir = ResolveUninstallDir();
        ApplyChromeLanguage();
        DestText.IsReadOnly = true;
        DestText.Text = _uninstallDir;
        ChangeDirButton.IsVisible = false;
        DesktopShortcutBox.IsVisible = false;
        LaunchAfterBox.IsVisible = false;
        RemoveDataBox.IsVisible = true;
        ProgressLine.Labels = UninstallSteps();
        StageText.Text = SetupLoc.T("准备卸载");

        bool exists = SafeFileExists(Path.Combine(_uninstallDir, "HelloMind.exe"));
        DestHint.Text = exists
            ? SetupLoc.T("程序目录、开始菜单、桌面快捷方式与文件关联将被移除")
            : SetupLoc.T("未找到已安装的 HelloMind，可能已被移除。");
        ApplyReadyUi();
    }

    private static string ResolveUninstallDir()
    {
        try
        {
            string? exeDir = Path.GetDirectoryName(Environment.ProcessPath ?? string.Empty);
            if (!string.IsNullOrEmpty(exeDir) && SafeFileExists(Path.Combine(exeDir, "HelloMind.exe")))
                return exeDir;
        }
        catch
        {
            // 忽略
        }

        var def = InstallerEngine.DefaultInstallDir;
        if (SafeFileExists(Path.Combine(def, "HelloMind.exe")))
            return def;

        try
        {
            using var key = Registry.CurrentUser.OpenSubKey(InstallerEngine.UninstallRegSubKey);
            if (key?.GetValue("InstallLocation") is string loc && !string.IsNullOrWhiteSpace(loc) &&
                SafeFileExists(Path.Combine(loc, "HelloMind.exe")))
                return loc;
        }
        catch
        {
            // 忽略
        }

        return def;
    }

    private static bool SafeFileExists(string path)
    {
        try { return File.Exists(path); } catch { return false; }
    }

    private async Task LoadStatsAsync()
    {
        try
        {
            _stats = await Task.Run(InstallerEngine.GetPayloadStats);
        }
        catch
        {
            _stats = null;
        }
        if (_phase == Phase.Ready)
            UpdateDestHint();
    }

    private void UpdateDestHint()
    {
        if (_uninstallMode)
            return;

        bool existing = SafeFileExists(Path.Combine(_installDir, "HelloMind.exe"));
        string space = _stats is { InstalledBytes: > 0 } s
            ? SetupLoc.F("约 {0} MB", Math.Max(1, s.InstalledBytes / 1048576.0).ToString("0"))
            : SetupLoc.T("约 130 MB");
        DestHint.Text = existing
            ? SetupLoc.F("检测到已有 HelloMind，将覆盖升级到 v{0} · 需要 {1} 空间", InstallerEngine.AppVersion, space)
            : _hasLegacyMsi
                ? SetupLoc.F("检测到旧版 MSI 安装，将自动迁移到新版 · 需要 {0} 空间", space)
                : SetupLoc.F("需要 {0} 空间 · 无需管理员权限 · 完全离线安装", space);
    }

    // ── 动画与进度 ──

    private void OnSmoothTick()
    {
        if (Math.Abs(_target - _displayed) < 0.0003)
            return;

        double delta = _target - _displayed;
        double factor = delta > 0.18 ? 0.34 : (delta < 0 ? 0.35 : 0.17);
        _displayed += delta * factor;
        if (Math.Abs(_target - _displayed) < 0.0004)
            _displayed = _target;
        _displayed = Math.Clamp(_displayed, 0, 1);

        ProgressLine.Progress = _displayed;
        UpdatePercentText();
    }

    private void UpdatePercentText()
    {
        int pct = (int)Math.Floor(_displayed * 100.0 + 0.00001);
        PercentText.Text = Math.Clamp(pct, 0, 100).ToString();
    }

    private void ResetProgress()
    {
        _target = 0;
        _displayed = 0;
        PercentText.Text = "0";
        ProgressLine.Progress = 0;
        ProgressLine.StepIndex = 0;
        ProgressLine.State = BrandProgressState.Idle;
    }

    private void OnInstallProgress(InstallProgress p)
    {
        if (_phase != Phase.Installing)
            return;

        _target = p.Fraction;
        ProgressLine.StepIndex = p.StepIndex;
        StageText.Text = p.Stage;
        DetailText.Text = p.Detail;
        if (p.BytesTotal > 0)
        {
            string bytes = $"{p.BytesDone / 1048576.0:0.0} / {p.BytesTotal / 1048576.0:0.0} MB";
            if (p.BytesPerSecond > 64 * 1024)
                bytes += $"  ·  {p.BytesPerSecond / 1048576.0:0.0} MB/s";
            BytesText.Text = bytes;
        }
        else
        {
            BytesText.Text = string.Empty;
        }
    }

    private void OnUninstallProgress(UninstallProgress p)
    {
        if (_phase != Phase.Uninstalling)
            return;

        _target = p.Fraction;
        ProgressLine.StepIndex = p.StepIndex;
        StageText.Text = p.Stage;
        DetailText.Text = p.Detail;
        BytesText.Text = string.Empty;
    }

    // ── 交互事件 ──

    private async void Primary_Click(object? sender, RoutedEventArgs e)
    {
        if (_phase is Phase.Installing or Phase.Uninstalling)
            return;

        if (_phase == Phase.Done)
        {
            if (TryLaunchApp())
                Close();
            return;
        }

        if (_phase == Phase.UninstallDone)
        {
            Close();
            return;
        }

        if (_uninstallMode)
            await RunUninstallAsync();
        else
            await RunInstallAsync();
    }

    private void Secondary_Click(object? sender, RoutedEventArgs e)
    {
        if (_phase is Phase.Installing or Phase.Uninstalling)
        {
            RequestCancel();
            return;
        }
        Close();
    }

    private void RequestCancel()
    {
        if (_cancelRequested)
            return;
        if (_phase is not (Phase.Installing or Phase.Uninstalling))
            return;

        _cancelRequested = true;
        try { _cts?.Cancel(); } catch (ObjectDisposedException) { /* 已结束 */ }
        SecondaryButton.IsEnabled = false;
        DetailText.Foreground = MutedBrush;
        DetailText.Text = SetupLoc.T("正在取消…");
    }

    private void Close_Click(object? sender, RoutedEventArgs e) => Close();

    private void Minimize_Click(object? sender, RoutedEventArgs e) => WindowState = WindowState.Minimized;

    private void TitleBar_PointerPressed(object? sender, PointerPressedEventArgs e)
    {
        if (e.GetCurrentPoint(this).Properties.IsLeftButtonPressed)
            BeginMoveDrag(e);
    }

    private async void ChangeDir_Click(object? sender, RoutedEventArgs e)
    {
        if (_uninstallMode || _phase is Phase.Installing or Phase.Uninstalling or Phase.Done or Phase.UninstallDone)
            return;

        try
        {
            IStorageFolder? start = null;
            try
            {
                var parent = Path.GetDirectoryName(_installDir);
                if (!string.IsNullOrEmpty(parent) && Directory.Exists(parent))
                    start = await StorageProvider.TryGetFolderFromPathAsync(parent);
            }
            catch
            {
                // 起始目录不可用时不指定
            }

            var options = new FolderPickerOpenOptions
            {
                Title = SetupLoc.T("选择 HelloMind 的安装位置"),
                AllowMultiple = false,
                SuggestedStartLocation = start
            };
            var folders = await StorageProvider.OpenFolderPickerAsync(options);
            if (folders.Count == 0)
                return;
            string? path = folders[0].TryGetLocalPath();
            if (string.IsNullOrWhiteSpace(path))
                return;

            string normalized = InstallerEngine.ResolveInstallTarget(path);
            InstallerEngine.ValidateInstallDirectory(normalized, out _);
            _installDir = normalized;
            DestText.Text = _installDir;
            UpdateDestHint();
            ClearDetail();
        }
        catch (Exception ex)
        {
            ShowErrorOnDetail(ex.Message);
        }
    }

    private void DestText_LostFocus(object? sender, RoutedEventArgs e)
    {
        if (_uninstallMode || _phase is Phase.Installing or Phase.Uninstalling or Phase.Done or Phase.UninstallDone)
            return;
        try
        {
            string resolved = InstallerEngine.ResolveInstallTarget(DestText.Text ?? string.Empty);
            InstallerEngine.ValidateInstallDirectory(resolved, out _);
            _installDir = resolved;
            if (!string.Equals(DestText.Text, resolved, StringComparison.Ordinal))
                DestText.Text = resolved;
            UpdateDestHint();
            ClearDetail();
        }
        catch (Exception ex)
        {
            ShowErrorOnDetail(ex.Message);
        }
    }

    private void OpenFolder_Click(object? sender, RoutedEventArgs e)
    {
        try
        {
            if (Directory.Exists(_installDir))
            {
                Process.Start(new ProcessStartInfo { FileName = _installDir, UseShellExecute = true });
            }
            else
            {
                ShowErrorOnDetail(SetupLoc.T("安装目录不存在。"));
            }
        }
        catch (Exception ex)
        {
            ShowErrorOnDetail(SetupLoc.F("无法打开安装目录：{0}", ex.Message));
        }
    }

    private void OnWindowKeyDown(object? sender, KeyEventArgs e)
    {
        if (e.Key == Key.Escape)
        {
            if (_phase is Phase.Installing or Phase.Uninstalling)
                RequestCancel();
            else
                Close();
            e.Handled = true;
        }
    }

    private void OnWindowClosing(object? sender, WindowClosingEventArgs e)
    {
        if (_phase is Phase.Installing or Phase.Uninstalling)
        {
            e.Cancel = true;
            DetailText.Foreground = MutedBrush;
            DetailText.Text = SetupLoc.T("正在处理，请等待完成或先点击「取消」。");
            return;
        }

        if (_pendingCleanupDir != null)
        {
            string dir = _pendingCleanupDir;
            _pendingCleanupDir = null;
            ShortcutHelper.ScheduleDirectoryCleanup(dir);
        }
    }

    // ── 安装流程 ──

    private async Task RunInstallAsync()
    {
        try
        {
            string resolved = InstallerEngine.ResolveInstallTarget(DestText.Text ?? _installDir);
            InstallerEngine.ValidateInstallDirectory(resolved, out _);
            _installDir = resolved;
            if (!string.Equals(DestText.Text, resolved, StringComparison.Ordinal))
                DestText.Text = resolved;
        }
        catch (Exception ex)
        {
            ShowErrorOnDetail(ex.Message);
            UpdateDestHint();
            return;
        }

        _phase = Phase.Installing;
        _cancelRequested = false;
        _target = 0;
        _displayed = 0;
        PercentText.Text = "0";
        ProgressLine.Progress = 0;
        ProgressLine.StepIndex = 0;
        ProgressLine.State = BrandProgressState.Working;
        StageText.Text = SetupLoc.T("准备安装");
        BytesText.Text = string.Empty;
        DetailText.Foreground = MutedBrush;
        DetailText.Text = SetupLoc.T("正在准备…");
        ToolTip.SetTip(DetailText, null);
        _cts = new CancellationTokenSource();
        ApplyBusyUi();

        try
        {
            var progress = new CallbackProgress<InstallProgress>(OnInstallProgress);
            bool desktopShortcut = DesktopShortcutBox.IsChecked == true;
            bool launchAfter = LaunchAfterBox.IsChecked == true;
            string language = SetupLoc.Current;
            await Task.Run(() => _engine.InstallAsync(_installDir, desktopShortcut, progress, _cts.Token, language));

            _phase = Phase.Done;
            _target = 1;
            ProgressLine.StepIndex = 3;
            ProgressLine.State = BrandProgressState.Success;
            StageText.Text = SetupLoc.T("全部完成");
            DetailText.Text = string.Empty;
            var s = _stats;
            BytesText.Text = s is { FileCount: > 0 }
                ? SetupLoc.F("{0} 个文件 · {1} MB 已就绪", s.FileCount, (s.InstalledBytes / 1048576.0).ToString("0.0"))
                : SetupLoc.T("已就绪");

            for (int i = 0; i < 30 && _displayed < 0.999; i++)
                await Task.Delay(20);
            _displayed = 1;
            ProgressLine.Progress = 1;
            PercentText.Text = "100";
            ApplyDoneUi();
            if (launchAfter && TryLaunchApp())
            {
                Close();
            }
        }
        catch (OperationCanceledException)
        {
            ResetProgress();
            _phase = Phase.Ready;
            ApplyReadyUi();
            StageText.Text = SetupLoc.T("准备安装");
            BytesText.Text = string.Empty;
            DetailText.Foreground = MutedBrush;
            DetailText.Text = SetupLoc.T("已取消安装，没有留下半成品文件。");
        }
        catch (Exception ex)
        {
            _phase = Phase.Error;
            ProgressLine.State = BrandProgressState.Error;
            StageText.Text = SetupLoc.T("安装失败");
            BytesText.Text = string.Empty;
            DetailText.Foreground = ErrorBrush;
            DetailText.Text = ex.Message;
            ToolTip.SetTip(DetailText, ex.Message);
            UpdateDestHint();
            ApplyErrorUi(SetupLoc.T("重试安装"));
        }
        finally
        {
            _cts?.Dispose();
            _cts = null;
            _cancelRequested = false;
        }
    }

    private bool TryLaunchApp()
    {
        try
        {
            string exe = Path.Combine(_installDir, "HelloMind.exe");
            if (!File.Exists(exe))
            {
                ShowErrorOnDetail(SetupLoc.T("未找到 HelloMind.exe，请重新安装。"));
                return false;
            }
            Process.Start(new ProcessStartInfo
            {
                FileName = exe,
                WorkingDirectory = _installDir,
                UseShellExecute = true
            });
            return true;
        }
        catch (Exception ex)
        {
            ShowErrorOnDetail(SetupLoc.F("启动 HelloMind 失败：{0}", ex.Message));
            return false;
        }
    }

    // ── 卸载流程 ──

    private async Task RunUninstallAsync()
    {
        _phase = Phase.Uninstalling;
        _cancelRequested = false;
        _target = 0;
        _displayed = 0;
        PercentText.Text = "0";
        ProgressLine.Progress = 0;
        ProgressLine.StepIndex = 0;
        ProgressLine.State = BrandProgressState.Working;
        ProgressLine.Labels = UninstallSteps();
        StageText.Text = SetupLoc.T("准备卸载");
        BytesText.Text = string.Empty;
        DetailText.Foreground = MutedBrush;
        DetailText.Text = SetupLoc.T("正在检查安装目录…");
        ToolTip.SetTip(DetailText, null);
        _cts = new CancellationTokenSource();
        ApplyBusyUi();

        try
        {
            var progress = new CallbackProgress<UninstallProgress>(OnUninstallProgress);
            bool removeData = RemoveDataBox.IsChecked == true;
            await Task.Run(() => _engine.UninstallAsync(_uninstallDir, removeData, progress, _cts.Token));

            _phase = Phase.UninstallDone;
            _target = 1;
            ProgressLine.StepIndex = 3;
            ProgressLine.State = BrandProgressState.Success;
            StageText.Text = SetupLoc.T("全部完成");
            DetailText.Text = string.Empty;
            BytesText.Text = string.Empty;
            for (int i = 0; i < 30 && _displayed < 0.999; i++)
                await Task.Delay(20);
            _displayed = 1;
            ProgressLine.Progress = 1;
            PercentText.Text = "100";
            _pendingCleanupDir = _uninstallDir;
            ApplyUninstallDoneUi(removeData);
        }
        catch (OperationCanceledException)
        {
            ResetProgress();
            _phase = Phase.Ready;
            ApplyReadyUi();
            StageText.Text = SetupLoc.T("准备卸载");
            DetailText.Foreground = MutedBrush;
            if (!SafeFileExists(Path.Combine(_uninstallDir, "HelloMind.exe")))
            {
                _pendingCleanupDir = _uninstallDir;
                InstallerEngine.CleanupShellIntegration();
                PrimaryButton.IsVisible = false;
                PrimaryButton.IsEnabled = false;
                DestHint.Text = SetupLoc.T("部分程序文件已移除；关闭窗口后将清理剩余安装目录。");
                DetailText.Text = SetupLoc.T("已取消卸载（部分文件已移除）。");
            }
            else
            {
                DetailText.Text = SetupLoc.T("已取消卸载。");
            }
        }
        catch (Exception ex)
        {
            _phase = Phase.Error;
            ProgressLine.State = BrandProgressState.Error;
            StageText.Text = SetupLoc.T("卸载未完成");
            DetailText.Foreground = ErrorBrush;
            DetailText.Text = ex.Message;
            ToolTip.SetTip(DetailText, ex.Message);
            bool appGone = !SafeFileExists(Path.Combine(_uninstallDir, "HelloMind.exe"));
            if (appGone)
            {
                _pendingCleanupDir = _uninstallDir;
                InstallerEngine.CleanupShellIntegration();
                DestHint.Text = SetupLoc.T("程序文件已大部分移除，关闭窗口后将清理剩余安装目录。");
            }
            else
            {
                DestHint.Text = SetupLoc.T("部分项目未能移除，请先关闭 HelloMind 后重试。");
            }
            ApplyErrorUi(SetupLoc.T("重试卸载"));
            if (appGone)
            {
                // 主程序已不在，重试卸载没有意义，仅保留“关闭”。
                PrimaryButton.IsVisible = false;
                PrimaryButton.IsEnabled = false;
            }
        }
        finally
        {
            _cts?.Dispose();
            _cts = null;
            _cancelRequested = false;
        }
    }

    // ── 界面状态 ──

    private void ApplyReadyUi()
    {
        PrimaryButton.IsVisible = true;
        SecondaryButton.Content = SetupLoc.T("取消");
        SecondaryButton.IsEnabled = true;
        ChangeDirButton.IsEnabled = !_uninstallMode;
        DestText.IsReadOnly = _uninstallMode;
        DesktopShortcutBox.IsEnabled = true;
        LaunchAfterBox.IsEnabled = true;
        RemoveDataBox.IsEnabled = true;
        OptionsPanel.IsVisible = true;
        OpenFolderButton.IsVisible = false;
        FootNote.IsVisible = true;
        ToolTip.SetTip(DetailText, null);
        if (_uninstallMode)
        {
            PrimaryButton.Content = SetupLoc.T("卸载 HelloMind");
            PrimaryButton.IsEnabled = SafeFileExists(Path.Combine(_uninstallDir, "HelloMind.exe"));
        }
        else
        {
            PrimaryButton.Content = SetupLoc.T("立即安装");
            PrimaryButton.IsEnabled = true;
        }
    }

    private void ApplyBusyUi()
    {
        PrimaryButton.IsVisible = true;
        PrimaryButton.IsEnabled = false;
        PrimaryButton.Content = _uninstallMode ? SetupLoc.T("正在卸载…") : SetupLoc.T("正在安装…");
        SecondaryButton.Content = SetupLoc.T("取消");
        SecondaryButton.IsEnabled = true;
        ChangeDirButton.IsEnabled = false;
        DestText.IsReadOnly = true;
        DesktopShortcutBox.IsEnabled = false;
        LaunchAfterBox.IsEnabled = false;
        RemoveDataBox.IsEnabled = false;
        OpenFolderButton.IsVisible = false;
        FootNote.IsVisible = true;
    }

    private void ApplyErrorUi(string primaryText)
    {
        PrimaryButton.IsVisible = true;
        PrimaryButton.IsEnabled = true;
        PrimaryButton.Content = primaryText;
        SecondaryButton.Content = SetupLoc.T("关闭");
        SecondaryButton.IsEnabled = true;
        ChangeDirButton.IsEnabled = !_uninstallMode && _phase == Phase.Error;
        DestText.IsReadOnly = _uninstallMode;
        DesktopShortcutBox.IsEnabled = true;
        LaunchAfterBox.IsEnabled = true;
        RemoveDataBox.IsEnabled = true;
        OptionsPanel.IsVisible = true;
        OpenFolderButton.IsVisible = false;
        FootNote.IsVisible = true;
    }

    private void ApplyDoneUi()
    {
        HeadlineText.Text = SetupLoc.T("安装完成");
        SubText.Text = SetupLoc.T("HelloMind 已安装到你的电脑。随时记录灵感，离线整理每一个想法。");
        DestHint.Text = SetupLoc.F("已安装 v{0} · 已关联 {1} 种兼容格式 · 可随时卸载", InstallerEngine.AppVersion, InstallerEngine.AssociatedExtensions.Count);
        ChangeDirButton.IsEnabled = false;
        DestText.IsReadOnly = true;
        OptionsPanel.IsVisible = false;
        OpenFolderButton.IsVisible = true;
        FootNote.IsVisible = false;
        SecondaryButton.Content = SetupLoc.T("完成");
        SecondaryButton.IsEnabled = true;
        PrimaryButton.IsVisible = true;
        PrimaryButton.Content = SetupLoc.T("启动 HelloMind");
        PrimaryButton.IsEnabled = true;
        DetailText.Foreground = MutedBrush;
        DetailText.Text = string.Empty;
        ToolTip.SetTip(DetailText, null);
    }

    private void ApplyUninstallDoneUi(bool removedUserData)
    {
        HeadlineText.Text = SetupLoc.T("卸载完成");
        SubText.Text = SetupLoc.T("HelloMind 已从这台电脑移除。关闭此窗口后将自动清理安装目录。");
        DestHint.Text = removedUserData ? SetupLoc.T("已一并删除设置与恢复记录") : SetupLoc.T("设置、恢复记录与偏好已保留");
        ChangeDirButton.IsEnabled = false;
        DestText.IsReadOnly = true;
        OptionsPanel.IsVisible = false;
        OpenFolderButton.IsVisible = false;
        FootNote.IsVisible = false;
        SecondaryButton.Content = SetupLoc.T("完成");
        SecondaryButton.IsEnabled = true;
        PrimaryButton.IsVisible = false;
        PrimaryButton.IsEnabled = false;
        DetailText.Foreground = MutedBrush;
        DetailText.Text = string.Empty;
        ToolTip.SetTip(DetailText, null);
    }

    private void ClearDetail()
    {
        DetailText.Foreground = MutedBrush;
        DetailText.Text = string.Empty;
        ToolTip.SetTip(DetailText, null);
    }

    private void ShowErrorOnDetail(string message)
    {
        DetailText.Foreground = ErrorBrush;
        DetailText.Text = message;
        ToolTip.SetTip(DetailText, message);
    }

    private sealed class CallbackProgress<T> : IProgress<T>
    {
        private readonly Action<T> _handler;

        public CallbackProgress(Action<T> handler) => _handler = handler;

        public void Report(T value)
        {
            if (Dispatcher.UIThread.CheckAccess())
                _handler(value);
            else
                Dispatcher.UIThread.Post(() => _handler(value));
        }
    }
}
