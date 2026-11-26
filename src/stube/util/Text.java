package stube.util;

import javax.microedition.lcdui.Font;

/** Text helpers that stay inside CLDC 1.1 (no regex, no split, no StringBuilder). */
public final class Text
{
    private Text() { }

    public static String safe(String value)
    {
        return value == null ? "" : value;
    }

    public static String trim(String value)
    {
        if (value == null) { return ""; }
        int a = 0;
        int b = value.length();
        while (a < b && value.charAt(a) <= ' ') { a++; }
        while (b > a && value.charAt(b - 1) <= ' ') { b--; }
        return value.substring(a, b);
    }

    public static boolean isBlank(String value)
    {
        return trim(value).length() == 0;
    }

    /** One line that fits, with an ellipsis when it does not. */
    public static String ellipsize(Font font, String text, int maxWidth)
    {
        text = trim(text);
        if (text.length() == 0) { return ""; }
        if (font.stringWidth(text) <= maxWidth) { return text; }
        String dots = "...";
        int dotsWidth = font.stringWidth(dots);
        int end = text.length();
        while (end > 0 && font.stringWidth(text.substring(0, end)) + dotsWidth > maxWidth)
        {
            end--;
        }
        if (end <= 0) { return dots; }
        return text.substring(0, end) + dots;
    }

    /**
     * Greedy word wrap capped at maxLines. The last visible line is ellipsized
     * when the text does not fit, which is how a list row stays tidy instead of
     * silently dropping half a title.
     */
    public static String[] wrap(Font font, String text, int maxWidth, int maxLines)
    {
        text = trim(replace(text, "\n", " "));
        if (maxLines < 1) { maxLines = 1; }
        String[] lines = new String[maxLines];
        int count = 0;
        int start = 0;
        while (count < maxLines && start < text.length())
        {
            int fit = start;
            int lastSpace = -1;
            while (fit < text.length())
            {
                char c = text.charAt(fit);
                if (c == ' ') { lastSpace = fit; }
                if (font.stringWidth(text.substring(start, fit + 1)) > maxWidth)
                {
                    break;
                }
                fit++;
            }
            if (fit >= text.length())
            {
                lines[count++] = text.substring(start);
                start = text.length();
                break;
            }
            int end = lastSpace > start ? lastSpace : fit;
            if (end <= start) { end = fit; }
            if (count == maxLines - 1)
            {
                lines[count++] = ellipsize(font, text.substring(start), maxWidth);
                start = text.length();
                break;
            }
            lines[count++] = text.substring(start, end);
            start = end;
            while (start < text.length() && text.charAt(start) == ' ') { start++; }
        }
        while (count < maxLines) { lines[count++] = ""; }
        return lines;
    }

    public static String replace(String text, String from, String to)
    {
        if (text == null) { return ""; }
        if (from == null || from.length() == 0) { return text; }
        int at = text.indexOf(from);
        if (at < 0) { return text; }
        StringBuffer out = new StringBuffer(text.length() + 8);
        int start = 0;
        while (at >= 0)
        {
            out.append(text.substring(start, at));
            out.append(to);
            start = at + from.length();
            at = text.indexOf(from, start);
        }
        out.append(text.substring(start));
        return out.toString();
    }

    public static boolean startsWithIgnoreCase(String text, String prefix)
    {
        if (text == null || prefix == null || text.length() < prefix.length()) { return false; }
        return text.substring(0, prefix.length()).toLowerCase().equals(prefix.toLowerCase());
    }

    public static boolean containsIgnoreCase(String text, String needle)
    {
        if (text == null || needle == null) { return false; }
        return text.toLowerCase().indexOf(needle.toLowerCase()) >= 0;
    }

    /** "8:35" stays as it is; a raw number is treated as seconds. */
    public static String duration(String raw)
    {
        raw = trim(raw);
        if (raw.length() == 0) { return ""; }
        return raw;
    }

    /** Microseconds (Player.getMediaTime) to m:ss, or --:-- when unknown. */
    public static String time(long micros)
    {
        if (micros < 0) { return "--:--"; }
        long seconds = micros / 1000000L;
        long minutes = seconds / 60L;
        long rest = seconds % 60L;
        return minutes + ":" + (rest < 10 ? "0" : "") + rest;
    }

    public static String percent(int value)
    {
        if (value < 0) { value = 0; }
        if (value > 100) { value = 100; }
        return value + "%";
    }

    public static String fit(String text, int maxChars)
    {
        text = trim(text);
        if (text.length() <= maxChars) { return text; }
        return text.substring(0, Math.max(0, maxChars - 1)) + "\u2026";
    }
}
