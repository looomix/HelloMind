using System;
using System.Collections.Generic;
using System.Globalization;
using Avalonia;
using Avalonia.Controls;
using Avalonia.Media;
using Avalonia.Threading;

namespace HelloMind.Setup.Controls;

public enum BrandProgressState
{
    Idle,
    Working,
    Success,
    Error
}

/// <summary>
/// 自绘进度条：细线轨道 + HelloMind 品牌色（暖橙 → 珊瑚红）渐变光带 + 流动细段 + 光点 + 阶段节点。
/// 配色与 HelloMind 自身的 Brand 色板、浅色纸感界面保持一致（暖橙为主，橙色过渡，浅珊瑚点睛）。
/// </summary>
public sealed class BrandProgress : Control
{
    public static readonly StyledProperty<double> ProgressProperty =
        AvaloniaProperty.Register<BrandProgress, double>(nameof(Progress));

    public static readonly StyledProperty<int> StepIndexProperty =
        AvaloniaProperty.Register<BrandProgress, int>(nameof(StepIndex));

    public static readonly StyledProperty<BrandProgressState> StateProperty =
        AvaloniaProperty.Register<BrandProgress, BrandProgressState>(nameof(State));

    public static readonly StyledProperty<IReadOnlyList<string>?> LabelsProperty =
        AvaloniaProperty.Register<BrandProgress, IReadOnlyList<string>?>(nameof(Labels));

    private static readonly IReadOnlyList<string> DefaultLabels = new[] { "准备", "复制文件", "写入集成", "完成" };

    // HelloMind Brand：Ember #FF5E2B / Tangerine #FF9A4D / Amber #FFC27A / Ink #2F1B12
    private static readonly Color Ember = Color.Parse("#FF5E2B");
    private static readonly Color EmberDeep = Color.Parse("#E8371A");
    private static readonly Color Tangerine = Color.Parse("#FF9A4D");
    private static readonly Color Amber = Color.Parse("#FFC27A");
    private static readonly Color Flame = Color.Parse("#D92D16");
    private static readonly Color AmberSoft = Color.Parse("#FFB27A");
    private static readonly Color White = Color.Parse("#FFFFFF");
    private static readonly Color TextActive = Color.Parse("#2F1B12");
    private static readonly Color TextIdle = Color.Parse("#9C7868");

    private readonly DispatcherTimer _timer;
    private double _t;
    private bool _attached;

    static BrandProgress()
    {
        AffectsRender<BrandProgress>(ProgressProperty, StepIndexProperty, StateProperty, LabelsProperty);
    }

    public BrandProgress()
    {
        Focusable = false;
        IsHitTestVisible = false;
        _timer = new DispatcherTimer { Interval = TimeSpan.FromMilliseconds(33) };
        _timer.Tick += (_, _) =>
        {
            _t += 0.033;
            InvalidateVisual();
        };
    }

    public double Progress
    {
        get => GetValue(ProgressProperty);
        set => SetValue(ProgressProperty, value);
    }

    public int StepIndex
    {
        get => GetValue(StepIndexProperty);
        set => SetValue(StepIndexProperty, value);
    }

    public BrandProgressState State
    {
        get => GetValue(StateProperty);
        set => SetValue(StateProperty, value);
    }

    public IReadOnlyList<string>? Labels
    {
        get => GetValue(LabelsProperty);
        set => SetValue(LabelsProperty, value);
    }

    protected override void OnAttachedToVisualTree(VisualTreeAttachmentEventArgs e)
    {
        base.OnAttachedToVisualTree(e);
        _attached = true;
        _timer.Start();
    }

    protected override void OnDetachedFromVisualTree(VisualTreeAttachmentEventArgs e)
    {
        _attached = false;
        _timer.Stop();
        base.OnDetachedFromVisualTree(e);
    }

    public override void Render(DrawingContext context)
    {
        base.Render(context);

        double w = Bounds.Width;
        double h = Bounds.Height;
        if (w < 60 || h < 40)
            return;

        var labels = Labels is { Count: 4 } l ? l : DefaultLabels;
        var state = State;
        double raw = state == BrandProgressState.Success ? 1.0 : Math.Clamp(Progress, 0, 1);
        if (!_attached)
            _t = 0.35; // 静态渲染时也有一个确定的姿态

        double x0 = 12;
        double x1 = w - 12;
        double span = x1 - x0;
        double lineY = 24;
        const double trackH = 4;

        Color c1 = state == BrandProgressState.Error ? Flame : Ember;
        Color c2 = state == BrandProgressState.Error ? AmberSoft : Tangerine;
        Color c3 = state == BrandProgressState.Error ? Flame : Amber;
        Color accent = state == BrandProgressState.Error ? Flame : (state == BrandProgressState.Success ? Amber : Ember);

        // ── 背景轨道：浅薰衣草色细线，在纸感背景上有清晰的凹槽感 ──
        var trackRect = new Rect(x0, lineY - trackH / 2, span, trackH);
        context.DrawRectangle(new SolidColorBrush(Color.Parse("#F7E2D5")), null, trackRect, trackH / 2, trackH / 2);
        using (context.PushClip(new RoundedRect(trackRect, trackH / 2)))
        {
            // 轨道上沿一条 1px 高光
            context.DrawRectangle(new SolidColorBrush(White, 0.55), null, new Rect(x0, lineY - trackH / 2, span, 1));

            double activeW = span * raw;
            if (raw <= 0.0008)
            {
                // 待机：一段柔光在轨道上来回巡游
                DrawTrackSweep(context, x0, lineY, span, trackH, 110, 520, 0.55);
            }
            else
            {
                // ── 已完成的品牌渐变光带 ──
                var activeRect = new Rect(x0, lineY - trackH / 2, activeW, trackH);

                var glow = new LinearGradientBrush
                {
                    StartPoint = new RelativePoint(x0, 0, RelativeUnit.Absolute),
                    EndPoint = new RelativePoint(x0 + Math.Max(activeW, 1), 0, RelativeUnit.Absolute)
                };
                glow.GradientStops.Add(new GradientStop(c1, 0));
                glow.GradientStops.Add(new GradientStop(c2, 0.62));
                glow.GradientStops.Add(new GradientStop(c3, 1));

                // 上下两层不同高度的半透明光晕，做出柔和的发光感（不用模糊，性能稳定）
                var haloBrush = new LinearGradientBrush
                {
                    StartPoint = new RelativePoint(x0, 0, RelativeUnit.Absolute),
                    EndPoint = new RelativePoint(x0 + Math.Max(activeW, 1), 0, RelativeUnit.Absolute)
                };
                haloBrush.GradientStops.Add(new GradientStop(c1, 0));
                haloBrush.GradientStops.Add(new GradientStop(c2, 0.62));
                haloBrush.GradientStops.Add(new GradientStop(c3, 1));

                using (context.PushOpacity(0.07))
                    context.DrawRectangle(haloBrush, null, new Rect(x0, lineY - 7, activeW, 14), 7, 7);
                using (context.PushOpacity(0.15))
                    context.DrawRectangle(glow, null, new Rect(x0, lineY - 4, activeW, 8), 4, 4);

                context.DrawRectangle(glow, null, activeRect, trackH / 2, trackH / 2);

                // 光带顶部 1px 高光，增加立体线条感
                using (context.PushClip(new RoundedRect(activeRect, trackH / 2)))
                {
                    context.DrawRectangle(new SolidColorBrush(White, 0.34), null, new Rect(x0, lineY - trackH / 2, activeW, 1));

                    if (state == BrandProgressState.Working)
                    {
                        // ── 流动细段：比进度带更亮的细段以固定节拍向前流动 ──
                        double spacing = 74;
                        double dashW = 26;
                        double offset = (_t * 120) % spacing;
                        using (context.PushClip(new RoundedRect(new Rect(x0, lineY - 4, Math.Max(activeW - 2, 0), 8), 4)))
                        {
                            var dashBrush = new SolidColorBrush(White, 0.50);
                            for (double dx = -dashW + offset; dx < activeW; dx += spacing)
                            {
                                if (dx + dashW <= 0)
                                    continue;
                                double sx = x0 + Math.Max(dx, 0);
                                double sw = Math.Min(dx + dashW, activeW) - Math.Max(dx, 0);
                                if (sw <= 0)
                                    continue;
                                context.DrawRectangle(dashBrush, null, new Rect(sx, lineY - 1, sw, 2), 1, 1);
                            }
                        }
                    }
                    else if (state == BrandProgressState.Success)
                    {
                        // 完成态：一道白色扫光周期性掠过整条光带
                        DrawTrackSweep(context, x0, lineY, activeW, 8, 150, 1500, 0.60);
                    }
                }

                // ── 彗星头光点 ──
                double tipX = x0 + activeW;
                if (state == BrandProgressState.Working)
                {
                    double pulse = 0.82 + 0.18 * Math.Sin(_t * 6.2);
                    context.DrawEllipse(new SolidColorBrush(accent, 0.08), null, new Point(tipX, lineY), 19 * pulse, 19 * pulse);
                    context.DrawEllipse(new SolidColorBrush(accent, 0.16), null, new Point(tipX, lineY), 10.5 * pulse, 10.5 * pulse);
                    context.DrawEllipse(null, new Pen(new SolidColorBrush(accent, 0.55), 1.2), new Point(tipX, lineY), 6.4 * pulse, 6.4 * pulse);
                    context.DrawEllipse(new SolidColorBrush(White), null, new Point(tipX, lineY), 3.4, 3.4);
                }
                else if (state == BrandProgressState.Success)
                {
                    context.DrawEllipse(new SolidColorBrush(accent, 0.12), null, new Point(tipX, lineY), 17, 17);
                    context.DrawEllipse(new SolidColorBrush(accent, 0.24), null, new Point(tipX, lineY), 9, 9);
                    context.DrawEllipse(new SolidColorBrush(White), null, new Point(tipX, lineY), 3.6, 3.6);
                }
                else if (state == BrandProgressState.Error)
                {
                    context.DrawEllipse(new SolidColorBrush(Flame, 0.12), null, new Point(tipX, lineY), 16, 16);
                    context.DrawEllipse(new SolidColorBrush(Flame, 0.28), null, new Point(tipX, lineY), 8.5, 8.5);
                    context.DrawEllipse(new SolidColorBrush(White), null, new Point(tipX, lineY), 3.4, 3.4);
                }
            }
        }

        // ── 四个阶段节点与标签 ──
        int current = state == BrandProgressState.Success ? 4 : Math.Clamp(StepIndex, 0, 3);
        var labelTypeface = new Typeface("Microsoft YaHei UI, Segoe UI, sans-serif", FontStyle.Normal, FontWeight.Normal);
        var labelTypefaceStrong = new Typeface("Microsoft YaHei UI, Segoe UI, sans-serif", FontStyle.Normal, FontWeight.SemiBold);
        var culture = CultureInfo.GetCultureInfo("zh-CN");

        for (int i = 0; i < 4; i++)
        {
            double nx = x0 + span * i / 3.0;
            bool done = i < current;
            bool active = i == current && state != BrandProgressState.Success;
            bool isErrorNode = active && state == BrandProgressState.Error;

            if (active)
            {
                var glowColor = isErrorNode ? Flame : accent;
                context.DrawEllipse(new SolidColorBrush(glowColor, 0.14), null, new Point(nx, lineY), 12, 12);
            }

            double r = active ? 6.6 : 5.2;
            if (done)
            {
                context.DrawEllipse(new SolidColorBrush(accent, 0.95), null, new Point(nx, lineY), r, r);
                context.DrawEllipse(new SolidColorBrush(White), null, new Point(nx, lineY), 2.2, 2.2);
            }
            else if (active)
            {
                var ring = isErrorNode ? Flame : accent;
                context.DrawEllipse(new SolidColorBrush(White), new Pen(new SolidColorBrush(ring, 0.95), 1.8), new Point(nx, lineY), r, r);
                context.DrawEllipse(new SolidColorBrush(ring), null, new Point(nx, lineY), 2.4, 2.4);
            }
            else
            {
                context.DrawEllipse(new SolidColorBrush(White), new Pen(new SolidColorBrush(Color.Parse("#F4D3C2")), 1.25), new Point(nx, lineY), r, r);
            }

            string text = i < labels.Count ? labels[i] : string.Empty;
            if (text.Length == 0)
                continue;

            bool emphasized = done || active;
            var color = isErrorNode ? Flame : (emphasized ? TextActive : TextIdle);
            var ft = new FormattedText(
                text,
                culture,
                FlowDirection.LeftToRight,
                emphasized && active ? labelTypefaceStrong : labelTypeface,
                12,
                new SolidColorBrush(color));

            double tx;
            if (i == 0)
                tx = x0;
            else if (i == 3)
                tx = x1 - ft.Width;
            else
                tx = nx - ft.Width / 2;
            tx = Math.Clamp(tx, 0, Math.Max(0, w - ft.Width));
            context.DrawText(ft, new Point(tx, lineY + 20));
        }
    }

    private void DrawTrackSweep(DrawingContext context, double x, double lineY, double trackW, double trackH, double sweepW, double periodMs, double peakAlpha)
    {
        if (trackW <= 2)
            return;

        // 用固定相位而不是计时器，保证同一帧里静态渲染也成立
        double period = Math.Max(1, periodMs) / 1000.0;
        double phase = (_t % period) / period;
        double sx = x - sweepW + (trackW + sweepW) * phase;

        var sweep = new LinearGradientBrush
        {
            StartPoint = new RelativePoint(sx, 0, RelativeUnit.Absolute),
            EndPoint = new RelativePoint(sx + sweepW, 0, RelativeUnit.Absolute)
        };
        sweep.GradientStops.Add(new GradientStop(Color.Parse("#00FFFFFF"), 0));
        sweep.GradientStops.Add(new GradientStop(Color.FromArgb((byte)Math.Round(peakAlpha * 255), 255, 255, 255), 0.5));
        sweep.GradientStops.Add(new GradientStop(Color.Parse("#00FFFFFF"), 1));

        context.DrawRectangle(sweep, null, new Rect(sx, lineY - trackH / 2, sweepW, trackH), trackH / 2, trackH / 2);
    }
}
