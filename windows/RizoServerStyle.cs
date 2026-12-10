using System;
using System.Drawing;
using System.Drawing.Drawing2D;
using System.Runtime.InteropServices;
using System.Windows.Forms;

internal static class ServerStyle
{
    internal static readonly Color Page = Color.FromArgb(246, 247, 252);
    internal static readonly Color Surface = Color.White;
    internal static readonly Color Text = Color.FromArgb(29, 23, 48);
    internal static readonly Color Muted = Color.FromArgb(85, 79, 104);
    internal static readonly Color Stroke = Color.FromArgb(229, 227, 240);
    internal static readonly Color Violet = Color.FromArgb(92, 51, 203);
    internal static readonly Color VioletLight = Color.FromArgb(239, 232, 255);
    internal static readonly Color Soft = Color.FromArgb(248, 247, 253);
    internal static readonly Color Success = Color.FromArgb(23, 118, 79);
    internal static readonly Color SuccessLight = Color.FromArgb(203, 235, 216);
    internal static readonly Color ReadyCard = Color.FromArgb(232, 247, 237);
    internal static readonly Color ReadyBorder = Color.FromArgb(177, 219, 192);
    internal static readonly Color StartingBorder = Color.FromArgb(217, 200, 249);
    internal static readonly Color AlertCard = Color.FromArgb(255, 246, 231);
    internal static readonly Color AlertBorder = Color.FromArgb(241, 214, 176);
    internal static readonly Color Alert = Color.FromArgb(161, 87, 20);
    internal static readonly Color AlertLight = Color.FromArgb(255, 239, 216);
    internal static readonly Color Disabled = Color.FromArgb(239, 237, 245);
    internal static readonly Color DisabledText = Color.FromArgb(102, 96, 123);

    internal static void RoundedSurface(Graphics graphics, Size size, float radius, Color fill, Color border)
    {
        RoundedSurface(graphics, new Rectangle(Point.Empty, size), radius, fill, border);
    }

    internal static void RoundedSurface(Graphics graphics, Rectangle rectangle, float radius, Color fill, Color border)
    {
        var scale = graphics.DpiX / 96f;
        var inset = scale / 2f;
        var bounds = new RectangleF(rectangle.Left + inset, rectangle.Top + inset,
            rectangle.Width - scale, rectangle.Height - scale);
        var diameter = Math.Min(Math.Min(bounds.Width, bounds.Height), radius * scale * 2f);
        if (diameter <= 0f) return;
        graphics.SmoothingMode = SmoothingMode.AntiAlias;
        using (var shape = new GraphicsPath())
        using (var background = new SolidBrush(fill))
        {
            shape.AddArc(bounds.Left, bounds.Top, diameter, diameter, 180, 90);
            shape.AddArc(bounds.Right - diameter, bounds.Top, diameter, diameter, 270, 90);
            shape.AddArc(bounds.Right - diameter, bounds.Bottom - diameter, diameter, diameter, 0, 90);
            shape.AddArc(bounds.Left, bounds.Bottom - diameter, diameter, diameter, 90, 90);
            shape.CloseFigure();
            graphics.FillPath(background, shape);
            if (border.A != 0)
            {
                using (var pen = new Pen(border, scale)) graphics.DrawPath(pen, shape);
            }
        }
    }
}

internal sealed class ServerCard : Panel
{
    private Color fill;
    private Color border = ServerStyle.Stroke;
    private readonly float radius;
    private readonly int glowPadding;
    private Color glowColor;
    private float glowStrength;

    internal ServerCard(Color fill, float radius, int glowPadding = 0)
    {
        this.fill = fill;
        this.radius = radius;
        this.glowPadding = glowPadding;
        SetStyle(ControlStyles.SupportsTransparentBackColor | ControlStyles.ResizeRedraw, true);
        BackColor = Color.Transparent;
        DoubleBuffered = true;
    }

    internal void SetSurface(Color background, Color outline)
    {
        if (fill == background && border == outline) return;
        fill = background;
        border = outline;
        Invalidate(true);
    }

    internal void SetGlow(Color color, float strength)
    {
        if (glowColor == color && Math.Abs(glowStrength - strength) < 0.005f) return;
        glowColor = color;
        glowStrength = strength;
        Invalidate();
    }

    protected override void OnPaintBackground(PaintEventArgs e)
    {
        base.OnPaintBackground(e);
        var scale = e.Graphics.DpiX / 96f;
        var inset = (int)Math.Round(glowPadding * scale);
        var face = Rectangle.Inflate(ClientRectangle, -inset, -inset);
        if (inset > 0 && glowStrength > 0f)
        {
            const int layers = 5;
            for (var layer = layers; layer >= 1; layer--)
            {
                var spread = inset * layer / layers;
                var opacity = (int)Math.Round(glowStrength * (layers + 2 - layer) * 5);
                ServerStyle.RoundedSurface(e.Graphics, Rectangle.Inflate(face, spread, spread),
                    radius + spread / scale, Color.FromArgb(opacity, glowColor), Color.Transparent);
            }
        }
        ServerStyle.RoundedSurface(e.Graphics, face, radius, fill, border);
    }
}

internal enum ServerAction { Copy, Start, Stop }

internal sealed class ServerButton : Button
{
    private static readonly Palette CopyColors = new Palette(
        ServerStyle.Surface, ServerStyle.VioletLight, ServerStyle.Violet, ServerStyle.Stroke,
        ServerStyle.Disabled, ServerStyle.DisabledText, Color.Transparent);
    private static readonly Palette StartColors = new Palette(
        Color.FromArgb(22, 113, 70), Color.FromArgb(18, 93, 58), Color.White, Color.Transparent,
        Color.FromArgb(217, 239, 224), Color.FromArgb(38, 89, 60), Color.FromArgb(167, 211, 185));
    private static readonly Palette StopColors = new Palette(
        Color.FromArgb(180, 39, 66), Color.FromArgb(151, 31, 54), Color.White, Color.Transparent,
        Color.FromArgb(249, 224, 230), Color.FromArgb(127, 55, 71), Color.FromArgb(232, 179, 192));

    private readonly ServerAction action;
    private readonly Palette palette;
    private bool hovered;
    private bool copied;

    internal ServerButton(ServerAction action)
    {
        this.action = action;
        palette = action == ServerAction.Start ? StartColors : action == ServerAction.Stop ? StopColors : CopyColors;
        FlatStyle = FlatStyle.Flat;
        FlatAppearance.BorderSize = 0;
        UseVisualStyleBackColor = false;
        DoubleBuffered = true;
    }

    internal void SetCopied(bool value)
    {
        if (copied == value) return;
        copied = value;
        Invalidate();
    }

    protected override void OnPaint(PaintEventArgs e)
    {
        e.Graphics.Clear(BackColor);
        var fill = Enabled ? (hovered ? palette.Hover : palette.Fill) : palette.InactiveFill;
        var ink = Enabled ? (copied ? ServerStyle.Success : palette.Ink) : palette.InactiveInk;
        var border = Enabled ? palette.Border : palette.InactiveBorder;
        ServerStyle.RoundedSurface(e.Graphics, ClientSize, 9, fill, border);
        if (action == ServerAction.Copy)
            DrawCopyIcon(e.Graphics, ink);
        else
            DrawCaption(e.Graphics, ink);
        if (Focused && ShowFocusCues)
        {
            var focus = Rectangle.Inflate(ClientRectangle, -4, -4);
            ControlPaint.DrawFocusRectangle(e.Graphics, focus, ink, fill);
        }
    }

    private void DrawCopyIcon(Graphics graphics, Color ink)
    {
        var scale = graphics.DpiX / 96f;
        var x = Width / 2f - 8.5f * scale;
        var y = Height / 2f - 8.5f * scale;
        using (var pen = new Pen(ink, 1.6f * scale))
        {
            pen.StartCap = LineCap.Round;
            pen.EndCap = LineCap.Round;
            pen.LineJoin = LineJoin.Round;
            if (copied)
            {
                graphics.DrawLines(pen, new[] {
                    new PointF(x + 2 * scale, y + 9 * scale),
                    new PointF(x + 7 * scale, y + 14 * scale),
                    new PointF(x + 15 * scale, y + 5 * scale)
                });
                return;
            }

            graphics.DrawLines(pen, new[] {
                new PointF(x, y + 12 * scale),
                new PointF(x, y),
                new PointF(x + 12 * scale, y),
                new PointF(x + 12 * scale, y + 2 * scale)
            });
            graphics.DrawRectangle(pen, x + 5 * scale, y + 5 * scale, 12 * scale, 12 * scale);
        }
    }

    private void DrawCaption(Graphics graphics, Color ink)
    {
        const TextFormatFlags flags = TextFormatFlags.VerticalCenter | TextFormatFlags.SingleLine
            | TextFormatFlags.NoPrefix | TextFormatFlags.EndEllipsis;

        var scale = graphics.DpiX / 96f;
        var iconSize = (int)Math.Round(11 * scale);
        var gap = (int)Math.Round(8 * scale);
        var textWidth = TextRenderer.MeasureText(graphics, Text, Font, ClientSize,
            flags | TextFormatFlags.NoPadding).Width;
        var left = Math.Max(gap, (Width - iconSize - gap - textWidth) / 2);
        var top = (Height - iconSize) / 2;
        var label = Rectangle.FromLTRB(left + iconSize + gap, 0, Width - gap, Height);
        using (var glyph = new SolidBrush(ink))
        {
            if (action == ServerAction.Start)
                graphics.FillPolygon(glyph, new[] {
                    new Point(left, top), new Point(left + iconSize, top + iconSize / 2),
                    new Point(left, top + iconSize)
                });
            else
                graphics.FillRectangle(glyph, left, top, iconSize, iconSize);
        }
        TextRenderer.DrawText(graphics, Text, Font, label, ink, flags | TextFormatFlags.NoPadding);
    }

    private sealed class Palette
    {
        internal readonly Color Fill, Hover, Ink, Border, InactiveFill, InactiveInk, InactiveBorder;

        internal Palette(Color fill, Color hover, Color ink, Color border,
            Color inactiveFill, Color inactiveInk, Color inactiveBorder)
        {
            Fill = fill;
            Hover = hover;
            Ink = ink;
            Border = border;
            InactiveFill = inactiveFill;
            InactiveInk = inactiveInk;
            InactiveBorder = inactiveBorder;
        }
    }

    protected override void OnMouseEnter(EventArgs e)
    {
        base.OnMouseEnter(e);
        hovered = true;
        Invalidate();
    }

    protected override void OnMouseLeave(EventArgs e)
    {
        base.OnMouseLeave(e);
        hovered = false;
        Invalidate();
    }
}

internal sealed class ServerMark : Control
{
    private static readonly float[] Heights = { 0.22f, 0.38f, 0.56f, 0.38f, 0.22f };
    private float? phase;

    internal ServerMark()
    {
        DoubleBuffered = true;
    }

    internal void SetPhase(float? value)
    {
        if (phase == value) return;
        phase = value;
        Invalidate();
    }

    internal static Icon CreateTrayIcon()
    {
        using (var bitmap = new Bitmap(32, 32))
        {
            using (var graphics = Graphics.FromImage(bitmap)) DrawMark(graphics, bitmap.Size, null);
            var handle = bitmap.GetHicon();
            try
            {
                using (var icon = Icon.FromHandle(handle)) return (Icon)icon.Clone();
            }
            finally { DestroyIcon(handle); }
        }
    }

    [DllImport("user32.dll")]
    private static extern bool DestroyIcon(IntPtr icon);

    protected override void OnPaint(PaintEventArgs e)
    {
        e.Graphics.Clear(BackColor);
        DrawMark(e.Graphics, ClientSize, phase);
    }

    private static void DrawMark(Graphics graphics, Size size, float? phase)
    {
        ServerStyle.RoundedSurface(graphics, size, size.Width * 0.28f, ServerStyle.VioletLight, Color.Transparent);
        using (var pen = new Pen(ServerStyle.Violet, size.Width * 0.052f))
        {
            pen.StartCap = LineCap.Round;
            pen.EndCap = LineCap.Round;
            for (var index = 0; index < Heights.Length; index++)
            {
                var x = size.Width * (0.5f + (index - 2) * 0.12f);
                var pulse = phase.HasValue ? 0.84f + 0.34f * (float)Math.Sin(phase.Value - index * 0.92f) : 1f;
                var half = size.Height * Heights[index] * pulse * 0.5f;
                graphics.DrawLine(pen, x, size.Height * 0.5f - half, x, size.Height * 0.5f + half);
            }
        }
    }
}

internal sealed class ServerStatusDot : Control
{
    private Color ink = ServerStyle.Muted;
    private Color fill = ServerStyle.Disabled;

    internal void SetColors(Color foreground, Color background)
    {
        if (ink == foreground && fill == background) return;
        ink = foreground;
        fill = background;
        Invalidate();
    }

    protected override void OnPaint(PaintEventArgs e)
    {
        e.Graphics.Clear(BackColor);
        e.Graphics.SmoothingMode = SmoothingMode.AntiAlias;
        using (var outer = new SolidBrush(fill))
        using (var inner = new SolidBrush(ink))
        {
            e.Graphics.FillEllipse(outer, 0, 0, Width, Height);
            e.Graphics.FillEllipse(inner, Width * 0.31f, Height * 0.31f, Width * 0.38f, Height * 0.38f);
        }
    }
}
