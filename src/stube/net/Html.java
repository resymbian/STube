package stube.net;

import stube.util.Text;

/** Small, forgiving HTML reader for the S60Tube WAP pages. */
public final class Html
{
    private Html() { }

    /** Decode the entities that appear in titles and query links. */
    public static String unescape(String value)
    {
        if (value == null) { return ""; }
        StringBuffer out = new StringBuffer(value.length());
        int i = 0;
        while (i < value.length())
        {
            char c = value.charAt(i);
            if (c != '&')
            {
                out.append(c);
                i++;
                continue;
            }
            int semi = value.indexOf(';', i + 1);
            if (semi < 0 || semi - i > 10)
            {
                out.append(c);
                i++;
                continue;
            }
            String entity = value.substring(i + 1, semi);
            String decoded = null;
            if (entity.equals("amp")) { decoded = "&"; }
            else if (entity.equals("lt")) { decoded = "<"; }
            else if (entity.equals("gt")) { decoded = ">"; }
            else if (entity.equals("quot")) { decoded = "\""; }
            else if (entity.equals("apos")) { decoded = "'"; }
            else if (entity.equals("nbsp")) { decoded = " "; }
            else if (entity.startsWith("#x") || entity.startsWith("#X"))
            {
                decoded = numeric(entity.substring(2), 16);
            }
            else if (entity.startsWith("#"))
            {
                decoded = numeric(entity.substring(1), 10);
            }
            if (decoded == null)
            {
                out.append(c);
                i++;
            }
            else
            {
                out.append(decoded);
                i = semi + 1;
            }
        }
        return out.toString();
    }

    private static String numeric(String digits, int radix)
    {
        try
        {
            int code = Integer.parseInt(digits, radix);
            if (code < 0 || code > 0xFFFF) { return null; }
            return String.valueOf((char) code);
        }
        catch (NumberFormatException e) { return null; }
    }

    public static String stripTags(String value)
    {
        if (value == null) { return ""; }
        StringBuffer out = new StringBuffer(value.length());
        boolean tag = false;
        for (int i = 0; i < value.length(); i++)
        {
            char c = value.charAt(i);
            if (c == '<') { tag = true; }
            else if (c == '>') { tag = false; }
            else if (!tag) { out.append(c); }
        }
        return normalize(unescape(out.toString()));
    }

    /** Collapse layout whitespace, which the WAP pages use between every tag. */
    public static String normalize(String value)
    {
        if (value == null) { return ""; }
        StringBuffer out = new StringBuffer(value.length());
        boolean space = false;
        for (int i = 0; i < value.length(); i++)
        {
            char c = value.charAt(i);
            if (c == ' ' || c == '\t' || c == '\r' || c == '\n')
            {
                if (!space && out.length() > 0) { out.append(' '); }
                space = true;
            }
            else
            {
                out.append(c);
                space = false;
            }
        }
        return Text.trim(out.toString());
    }

    /** Value of an attribute in a tag, unescaped, or null. */
    public static String attribute(String html, int tagStart, String name)
    {
        if (tagStart < 0 || tagStart >= html.length()) { return null; }
        int tagEnd = html.indexOf('>', tagStart);
        if (tagEnd < 0) { tagEnd = html.length(); }
        String tag = html.substring(tagStart, tagEnd);
        String needle = name + "=";
        int at = tag.indexOf(needle);
        if (at < 0)
        {
            needle = name.toUpperCase() + "=";
            at = tag.indexOf(needle);
        }
        if (at < 0) { return null; }
        int quote = at + needle.length();
        if (quote >= tag.length()) { return null; }
        char q = tag.charAt(quote);
        if (q == '"' || q == '\'')
        {
            int end = tag.indexOf(q, quote + 1);
            if (end < 0) { return null; }
            return unescape(tag.substring(quote + 1, end));
        }
        int end = quote;
        while (end < tag.length() && tag.charAt(end) > ' ') { end++; }
        return unescape(tag.substring(quote, end));
    }

    /** Visible text inside the element that follows a marker, or "". */
    public static String textAfter(String html, String marker, String closingTag)
    {
        int at = html.indexOf(marker);
        if (at < 0) { return ""; }
        int open = html.indexOf('>', at + marker.length());
        if (open < 0) { return ""; }
        open++;
        int close = html.indexOf(closingTag, open);
        if (close < 0) { close = html.length(); }
        return stripTags(html.substring(open, close));
    }

    /** Value of the first input element that has a value attribute. */
    public static String inputValue(String html)
    {
        int at = html.indexOf("<input");
        while (at >= 0)
        {
            String value = attribute(html, at, "value");
            if (value != null && value.length() > 0) { return value; }
            at = html.indexOf("<input", at + 6);
        }
        return "";
    }

    /**
     * Every http(s)/rtsp URL carried by href, src or input value attributes.
     * Web pages in this app are tiny, so a linear scan is enough.
     */
    public static java.util.Vector urls(String html)
    {
        java.util.Vector out = new java.util.Vector();
        scanAttribute(html, "href", out);
        scanAttribute(html, "value", out);
        scanAttribute(html, "src", out);

        // Some links are stored raw in a script or a text node.
        int at = 0;
        while ((at = html.indexOf("rtsp://", at)) >= 0)
        {
            int end = at;
            while (end < html.length())
            {
                char c = html.charAt(end);
                if (c == '"' || c == '\'' || c == '<' || c == '>' || c <= ' ') { break; }
                end++;
            }
            add(out, unescape(html.substring(at, end)));
            at = end;
        }
        return out;
    }

    private static void scanAttribute(String html, String name, java.util.Vector out)
    {
        String needle = name + "=\"";
        int at = 0;
        while ((at = html.indexOf(needle, at)) >= 0)
        {
            int valueStart = at + needle.length();
            int end = html.indexOf('"', valueStart);
            if (end < 0) { break; }
            String value = unescape(html.substring(valueStart, end));
            if (value.startsWith("http://") || value.startsWith("https://")
                    || value.startsWith("rtsp://"))
            {
                add(out, value);
            }
            at = end + 1;
        }
    }

    private static void add(java.util.Vector out, String value)
    {
        if (value == null || value.length() == 0) { return; }
        if (!out.contains(value)) { out.addElement(value); }
    }
}
