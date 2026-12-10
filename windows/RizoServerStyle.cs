using System;
using System.Drawing;
using System.Drawing.Drawing2D;
using System.Windows.Forms;

internal static class ServerStyle
{
    internal static readonly Color Page = Color.FromArgb(246, 247, 252);
    internal static readonly Color Surface = Color.White;
    internal static readonly Color Text = Color.FromArgb(29, 23, 48);
    internal static readonly Color Muted = Color.FromArgb(85, 79, 104);
    internal static readonly Color Stroke = Color.FromArgb(229, 227, 240);
    internal static readonly Color Violet = Color.FromArgb(92, 51, 203);
    internal static readonly Color VioletHover = Color.FromArgb(76, 39, 182);
    internal static readonly Color VioletLight = Color.FromArgb(239, 232, 255);
    internal static readonly Color Soft = Color.FromArgb(248, 247, 253);
    internal static readonly Color Success = Color.FromArgb(23, 118, 79);
    internal static readonly Color SuccessLight = Color.FromArgb(222, 246, 235);
    internal static readonly Color Alert = Color.FromArgb(161, 87, 20);
    internal static readonly Color AlertLight = Color.FromArgb(255, 239, 216);
    internal static readonly Color Disabled = Color.FromArgb(239, 237, 245);
    internal static readonly Color DisabledText = Color.FromArgb(102, 96, 123);

    internal static void RoundedSurface(Graphics graphics, Size size, float radius, Color fill, Color border)
    {
        var scale = graphics.DpiX / 96f;
        var inset = scale / 2f;
        var bounds = new RectangleF(inset, inset, size.Width - scale, size.Height - scale);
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
    private readonly Color fill;
    private readonly float radius;

    internal ServerCard(Color fill, float radius)
    {
        this.fill = fill;
        this.radius = radius;
        SetStyle(ControlStyles.SupportsTransparentBackColor | ControlStyles.ResizeRedraw, true);
        BackColor = Color.Transparent;
        DoubleBuffered = true;
    }

    protected override void OnPaintBackground(PaintEventArgs e)
    {
        base.OnPaintBackground(e);
        ServerStyle.RoundedSurface(e.Graphics, ClientSize, radius, fill, ServerStyle.Stroke);
    }
}

internal sealed class ServerButton : Button
{
    private readonly bool primary;
    private bool hovered;

    internal ServerButton(bool primary)
    {
        this.primary = primary;
        FlatStyle = FlatStyle.Flat;
        FlatAppearance.BorderSize = 0;
        UseVisualStyleBackColor = false;
        DoubleBuffered = true;
    }

    protected override void OnPaint(PaintEventArgs e)
    {
        e.Graphics.Clear(BackColor);
        var fill = !Enabled ? ServerStyle.Disabled
            : primary ? (hovered ? ServerStyle.VioletHover : ServerStyle.Violet)
            : hovered ? ServerStyle.VioletLight : ServerStyle.Soft;
        var ink = !Enabled ? ServerStyle.DisabledText : primary ? Color.White : ServerStyle.Text;
        var border = Enabled && !primary ? ServerStyle.Stroke : Color.Transparent;
        ServerStyle.RoundedSurface(e.Graphics, ClientSize, 9, fill, border);
        TextRenderer.DrawText(e.Graphics, Text, Font, ClientRectangle, ink,
            TextFormatFlags.HorizontalCenter | TextFormatFlags.VerticalCenter | TextFormatFlags.SingleLine
            | TextFormatFlags.NoPrefix | TextFormatFlags.EndEllipsis);
        if (Focused && ShowFocusCues)
        {
            var focus = Rectangle.Inflate(ClientRectangle, -4, -4);
            ControlPaint.DrawFocusRectangle(e.Graphics, focus, ink, fill);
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

    protected override void OnPaint(PaintEventArgs e)
    {
        e.Graphics.Clear(BackColor);
        ServerStyle.RoundedSurface(e.Graphics, ClientSize, 14, ServerStyle.VioletLight, Color.Transparent);
        using (var pen = new Pen(ServerStyle.Violet, Width * 0.052f))
        {
            pen.StartCap = LineCap.Round;
            pen.EndCap = LineCap.Round;
            for (var index = 0; index < Heights.Length; index++)
            {
                var x = Width * (0.5f + (index - 2) * 0.12f);
                var half = Height * Heights[index] * 0.5f;
                e.Graphics.DrawLine(pen, x, Height * 0.5f - half, x, Height * 0.5f + half);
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
