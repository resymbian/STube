package stube.ui;

import javax.microedition.lcdui.Font;
import javax.microedition.lcdui.Graphics;

import stube.util.Text;

/** Shared drawing primitives: chrome, icons, bars and the spinner. */
public final class UiChrome
{
    public static final int HEADER_HEIGHT = 42;
    public static final int FOOTER_HEIGHT = 24;

    private UiChrome() { }

    public static void header(Graphics g, Theme t, Fonts f, int width,
                              String title, String subtitle, boolean back)
    {
        g.setColor(t.background);
        g.fillRect(0, 0, width, HEADER_HEIGHT);
        g.setColor(t.border);
        g.fillRect(0, HEADER_HEIGHT - 1, width, 1);
        int x = 10;
        if (back)
        {
            chevronLeft(g, 16, HEADER_HEIGHT / 2, 6, t.text);
            x = 28;
        }
        g.setFont(f.bold);
        g.setColor(t.text);
        g.drawString(Text.ellipsize(f.bold, title, width - x - 12),
                x, 6, Graphics.TOP | Graphics.LEFT);
        if (subtitle != null && subtitle.length() > 0)
        {
            g.setFont(f.small);
            g.setColor(t.secondary);
            g.drawString(Text.ellipsize(f.small, subtitle, width - x - 12),
                    x, 22, Graphics.TOP | Graphics.LEFT);
        }
    }

    public static void footer(Graphics g, Theme t, Fonts f, int width, int height,
                              String left, String right)
    {
        int top = height - FOOTER_HEIGHT;
        g.setColor(t.surface);
        g.fillRect(0, top, width, FOOTER_HEIGHT);
        g.setColor(t.border);
        g.fillRect(0, top, width, 1);
        g.setFont(f.smallBold);
        if (left != null && left.length() > 0)
        {
            g.setColor(t.secondary);
            g.drawString(left, 8, top + (FOOTER_HEIGHT - f.smallBold.getHeight()) / 2,
                    Graphics.TOP | Graphics.LEFT);
        }
        if (right != null && right.length() > 0)
        {
            g.setColor(t.text);
            g.drawString(right, width - 8,
                    top + (FOOTER_HEIGHT - f.smallBold.getHeight()) / 2,
                    Graphics.TOP | Graphics.RIGHT);
        }
    }

    public static void card(Graphics g, Theme t, int x, int y, int w, int h,
                            int radius, int fill, int border)
    {
        if (radius > 0)
        {
            g.setColor(fill);
            g.fillRoundRect(x, y, w, h, radius, radius);
            if (border != 0)
            {
                g.setColor(border);
                g.drawRoundRect(x, y, w - 1, h - 1, radius, radius);
            }
        }
        else
        {
            g.setColor(fill);
            g.fillRect(x, y, w, h);
            if (border != 0)
            {
                g.setColor(border);
                g.drawRect(x, y, w - 1, h - 1);
            }
        }
    }

    public static void logoMark(Graphics g, Theme t, int x, int y, int size)
    {
        int radius = size / 4;
        g.setColor(t.accentDeep);
        g.fillRoundRect(x, y, size, size, radius, radius);
        g.setColor(t.accent);
        g.fillRoundRect(x, y, size, size - size / 3, radius, radius);
        g.setColor(0xFF7A3C);
        g.fillRect(x + radius / 2, y + 1, size - radius, 1);
        play(g, x + size * 55 / 100, y + size / 2, size * 38 / 100, 0xFFFFFF);
    }

    public static void wordmark(Graphics g, Theme t, Fonts f, int x, int y)
    {
        logoMark(g, t, x, y, 28);
        g.setFont(f.large);
        int textX = x + 36;
        int textY = y + (28 - f.large.getHeight()) / 2;
        g.setColor(t.accent);
        g.drawString("S", textX, textY, Graphics.TOP | Graphics.LEFT);
        int sw = f.large.stringWidth("S");
        g.setColor(t.text);
        g.drawString("Tube", textX + sw, textY, Graphics.TOP | Graphics.LEFT);
    }

    /** Eight dots on a circle, with the brightest one travelling around it. */
    private static final int[] DOT_X = { 100, 71, 0, -71, -100, -71, 0, 71 };
    private static final int[] DOT_Y = { 0, 71, 100, 71, 0, -71, -100, -71 };

    public static int spinner(Graphics g, Theme t, int cx, int cy, int radius,
                              int frame)
    {
        for (int i = 0; i < 8; i++)
        {
            int phase = (i + frame) % 8;
            int color = blend(t.border, t.accent, 7 - phase, 7);
            g.setColor(color);
            int px = cx + radius * DOT_X[i] / 100;
            int py = cy + radius * DOT_Y[i] / 100;
            int d = phase < 2 ? 3 : 2;
            g.fillArc(px - d, py - d, d * 2, d * 2, 0, 360);
        }
        return radius * 2;
    }

    public static void indeterminate(Graphics g, Theme t, int x, int y, int w,
                                     int h, int frame)
    {
        if (w < 8) { return; }
        g.setColor(t.border);
        g.fillRect(x, y, w, h);
        int segment = Math.max(w / 3, 12);
        int travel = w + segment;
        int at = (frame * Math.max(3, w / 20)) % travel;
        int from = at - segment;
        int to = at;
        if (from < 0) { from = 0; }
        if (to > w) { to = w; }
        if (to > from)
        {
            g.setColor(t.accent);
            g.fillRect(x + from, y, to - from, h);
            g.setColor(0xFF8A6A);
            g.fillRect(x + Math.max(from, to - 3), y, Math.min(3, to - from), h);
        }
    }

    public static void progress(Graphics g, Theme t, int x, int y, int w, int h,
                                int percent)
    {
        if (percent < 0) { percent = 0; }
        if (percent > 100) { percent = 100; }
        g.setColor(t.border);
        g.fillRect(x, y, w, h);
        int filled = w * percent / 100;
        g.setColor(t.accent);
        g.fillRect(x, y, filled, h);
        if (filled > 2)
        {
            g.setColor(0xFF8A6A);
            g.fillRect(x + filled - 2, y, 2, h);
        }
    }

    public static void badge(Graphics g, Theme t, Fonts f, String text, int x,
                             int y, int foreground, int background)
    {
        if (text == null || text.length() == 0) { return; }
        int w = f.small.stringWidth(text) + 8;
        int h = f.small.getHeight() + 2;
        g.setColor(background);
        g.fillRoundRect(x, y, w, h, 4, 4);
        g.setColor(foreground);
        g.setFont(f.small);
        g.drawString(text, x + 4, y + 1, Graphics.TOP | Graphics.LEFT);
    }

    public static void toast(Graphics g, Theme t, Fonts f, int width, int height,
                             String message)
    {
        if (message == null || message.length() == 0) { return; }
        String[] lines = Text.wrap(f.small, message, width - 32, 2);
        int lineH = f.small.getHeight();
        int boxW = width - 24;
        int boxH = 10 + lineH * (lines[1].length() > 0 ? 2 : 1);
        int x = 12;
        int y = height - FOOTER_HEIGHT - boxH - 8;
        g.setColor(t.surfaceRaised);
        g.fillRoundRect(x, y, boxW, boxH, 8, 8);
        g.setColor(t.border);
        g.drawRoundRect(x, y, boxW - 1, boxH - 1, 8, 8);
        g.setColor(t.accent);
        g.fillRect(x + 6, y + 6, 2, boxH - 12);
        g.setFont(f.small);
        g.setColor(t.text);
        for (int i = 0; i < lines.length; i++)
        {
            if (lines[i].length() == 0) { continue; }
            g.drawString(lines[i], x + 12, y + 5 + i * lineH,
                    Graphics.TOP | Graphics.LEFT);
        }
    }

    public static void play(Graphics g, int cx, int cy, int size, int color)
    {
        int half = size / 2;
        g.setColor(color);
        g.fillTriangle(cx - half + size / 5, cy - half,
                cx - half + size / 5, cy + half,
                cx + half, cy);
    }

    public static void pause(Graphics g, int cx, int cy, int size, int color)
    {
        int w = Math.max(2, size / 4);
        int h = size;
        g.setColor(color);
        g.fillRect(cx - size / 3 - w / 2, cy - h / 2, w, h);
        g.fillRect(cx + size / 3 - w / 2, cy - h / 2, w, h);
    }

    public static void stop(Graphics g, int cx, int cy, int size, int color)
    {
        g.setColor(color);
        int s = size * 3 / 5;
        g.fillRect(cx - s / 2, cy - s / 2, s, s);
    }

    public static void prev(Graphics g, int cx, int cy, int size, int color)
    {
        g.setColor(color);
        g.fillRect(cx - size / 2 - 2, cy - size / 2, 2, size);
        g.fillTriangle(cx + size / 2, cy - size / 2,
                cx - size / 4, cy,
                cx + size / 2, cy + size / 2);
    }

    public static void next(Graphics g, int cx, int cy, int size, int color)
    {
        g.setColor(color);
        g.fillRect(cx + size / 2, cy - size / 2, 2, size);
        g.fillTriangle(cx - size / 2, cy - size / 2,
                cx + size / 4, cy,
                cx - size / 2, cy + size / 2);
    }

    public static void music(Graphics g, int cx, int cy, int size, int color)
    {
        g.setColor(color);
        int r = Math.max(2, size / 4);
        int left = cx - size / 3;
        int right = cx + size / 4;
        int top = cy - size / 2;
        int bottom = cy + size / 3;
        g.fillArc(left - r, bottom - r, r * 2, r * 2, 0, 360);
        g.fillArc(right - r, bottom - r - size / 5, r * 2, r * 2, 0, 360);
        g.fillRect(left, top, 2, bottom - top);
        g.fillRect(right, top + 2, 2, bottom - top);
        g.fillRect(left, top, right - left + 2, 2);
    }

    public static void video(Graphics g, int cx, int cy, int size, int color)
    {
        g.setColor(color);
        int w = size;
        int h = size * 2 / 3;
        g.drawRoundRect(cx - w / 2, cy - h / 2, w, h, 3, 3);
        g.fillTriangle(cx + w / 2 + 1, cy - h / 3,
                cx + w / 2 + 1, cy + h / 3,
                cx + w / 2 + size / 3, cy);
    }

    public static void search(Graphics g, int cx, int cy, int size, int color)
    {
        g.setColor(color);
        int r = size * 2 / 3;
        g.drawArc(cx - r / 2 - 2, cy - r / 2 - 2, r, r, 0, 360);
        g.drawLine(cx + r / 2 - 2, cy + r / 2 - 2,
                cx + r / 2 + 3, cy + r / 2 + 3);
    }

    public static void chevronLeft(Graphics g, int cx, int cy, int size, int color)
    {
        g.setColor(color);
        g.drawLine(cx + size / 2, cy - size, cx - size / 2, cy);
        g.drawLine(cx - size / 2, cy, cx + size / 2, cy + size);
    }

    public static void chevronRight(Graphics g, int cx, int cy, int size, int color)
    {
        g.setColor(color);
        g.drawLine(cx - size / 2, cy - size, cx + size / 2, cy);
        g.drawLine(cx + size / 2, cy, cx - size / 2, cy + size);
    }

    public static void placeholderThumb(Graphics g, Theme t, Fonts f, int x,
                                        int y, int w, int h, String title)
    {
        g.setColor(t.surfaceRaised);
        g.fillRect(x, y, w, h);
        g.setColor(t.accentSoft);
        g.fillRect(x, y + h / 4, w, h / 6);
        g.fillRect(x, y + h * 2 / 3, w, h / 8);
        int cx = x + w / 2;
        int cy = y + h / 2;
        int r = Math.min(w, h) / 5;
        g.setColor(t.accent);
        g.fillArc(cx - r, cy - r, r * 2, r * 2, 0, 360);
        play(g, cx + 1, cy, r, 0xFFFFFF);
        if (title != null && title.length() > 0)
        {
            g.setFont(f.smallBold);
            g.setColor(0xFFFFFF);
            g.drawString(title.substring(0, 1).toUpperCase(), x + 3, y + 2,
                    Graphics.TOP | Graphics.LEFT);
        }
    }

    public static int blend(int from, int to, int step, int steps)
    {
        if (steps <= 0) { steps = 1; }
        if (step < 0) { step = 0; }
        if (step > steps) { step = steps; }
        int fr = (from >> 16) & 0xFF;
        int fg = (from >> 8) & 0xFF;
        int fb = from & 0xFF;
        int tr = (to >> 16) & 0xFF;
        int tg = (to >> 8) & 0xFF;
        int tb = to & 0xFF;
        int r = fr + (tr - fr) * step / steps;
        int gg = fg + (tg - fg) * step / steps;
        int b = fb + (tb - fb) * step / steps;
        return (r << 16) | (gg << 8) | b;
    }

}
