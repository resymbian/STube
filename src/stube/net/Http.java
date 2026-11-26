package stube.net;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

import javax.microedition.io.Connector;
import javax.microedition.io.HttpConnection;

/**
 * Tiny HTTP GET client for MIDP. Redirects are followed by hand because several
 * S60 HttpConnection implementations do not follow them reliably, and every
 * response is capped so a misbehaving proxy cannot exhaust the heap.
 */
public final class Http
{
    // Cloudflare rejects Java's default User-Agent with a 403. One short,
    // browser-like mobile UA is enough; extra headers are what some S60
    // firmware dislikes, so this is the only property set.
    private static final String USER_AGENT =
            "Mozilla/5.0 (SymbianOS/9.2; U; Series60/3.1 NokiaE51/100.34.20; "
            + "Profile/MIDP-2.0 Configuration/CLDC-1.1) AppleWebKit/413 "
            + "(KHTML, like Gecko) Safari/413";

    private Http() { }

    public static byte[] get(String url, int maxBytes) throws IOException
    {
        try
        {
            return getOnce(url, maxBytes);
        }
        catch (IOException first)
        {
            // A numeric IOException from the S60 stack ("136", "-34") often
            // means the access point was still waking up. Give it one quiet
            // retry; definitive HTTP errors are not repeated.
            String message = first.getMessage();
            String low = message == null ? "" : message.toLowerCase();
            if (low.startsWith("http ") || low.indexOf("too large") >= 0
                    || low.indexOf("redirect") >= 0 || low.indexOf("denied") >= 0
                    || low.indexOf("permission") >= 0 || low.indexOf("cancel") >= 0)
            {
                throw first;
            }
            try { Thread.sleep(700); } catch (InterruptedException ignored) { }
            return getOnce(url, maxBytes);
        }
    }

    private static byte[] getOnce(String url, int maxBytes) throws IOException
    {
        String current = url;
        for (int hop = 0; hop < 5; hop++)
        {
            HttpConnection conn = null;
            InputStream in = null;
            try
            {
                // S60's HTTP stack is fragile with custom request headers: on
                // some E51 firmwares any extra property makes getResponseCode()
                // fail with a numeric IOException (the dreaded "136"). Do not
                // set custom User-Agent; the phone already sends a valid Symbian/MIDP UA
                // and s60tube.io.vn accepts standard mobile clients.
                conn = (HttpConnection) Connector.open(current, Connector.READ, true);
                conn.setRequestMethod(HttpConnection.GET);

                int code = conn.getResponseCode();
                if (code / 100 == 3)
                {
                    String location = conn.getHeaderField("Location");
                    if (location == null || location.length() == 0)
                    {
                        throw new IOException("HTTP " + code + " without Location");
                    }
                    current = absolute(current, location);
                    continue;
                }
                if (code != HttpConnection.HTTP_OK)
                {
                    throw new IOException("HTTP " + code);
                }

                long declared = conn.getLength();
                if (declared > maxBytes)
                {
                                            throw new IOException("Response too large (" + declared + " bytes)");
                }
                in = conn.openInputStream();
                ByteArrayOutputStream bytes = new ByteArrayOutputStream(
                        declared > 0 ? (int) declared : 2048);
                byte[] chunk = new byte[2048];
                int total = 0;
                while (true)
                {
                    int read = in.read(chunk);
                    if (read < 0) { break; }
                    total += read;
                    if (total > maxBytes)
                    {
                        throw new IOException("Respuesta demasiado grande");
                    }
                    bytes.write(chunk, 0, read);
                }
                return bytes.toByteArray();
            }
            finally
            {
                if (in != null) { try { in.close(); } catch (Throwable ignored) { } }
                if (conn != null) { try { conn.close(); } catch (Throwable ignored) { } }
            }
        }
        throw new IOException("Demasiadas redirecciones");
    }

    public static String getText(String url, int maxBytes) throws IOException
    {
        byte[] bytes = get(url, maxBytes);
        try { return new String(bytes, "UTF-8"); }
        catch (java.io.UnsupportedEncodingException e) { return new String(bytes); }
    }

    public static String absolute(String base, String location)
    {
        if (location == null || location.length() == 0) { return base; }
        if (location.startsWith("http://") || location.startsWith("https://")
                || location.startsWith("rtsp://"))
        {
            return location;
        }
        int schemeEnd = base.indexOf("://");
        if (schemeEnd < 0) { return location; }
        if (location.startsWith("//")) { return base.substring(0, schemeEnd + 1) + location; }
        int hostEnd = base.indexOf('/', schemeEnd + 3);
        String origin = hostEnd < 0 ? base : base.substring(0, hostEnd);
        if (location.startsWith("/")) { return origin + location; }
        int slash = base.lastIndexOf('/');
        if (slash <= schemeEnd + 2) { return origin + "/" + location; }
        return base.substring(0, slash + 1) + location;
    }

    public static String encode(String value)
    {
        try
        {
            byte[] bytes = value.getBytes("UTF-8");
            StringBuffer out = new StringBuffer(bytes.length + 8);
            for (int i = 0; i < bytes.length; i++)
            {
                int b = bytes[i] & 0xFF;
                if ((b >= 'a' && b <= 'z') || (b >= 'A' && b <= 'Z')
                        || (b >= '0' && b <= '9') || b == '-' || b == '_'
                        || b == '.' || b == '~')
                {
                    out.append((char) b);
                }
                else
                {
                    out.append('%');
                    out.append(hex((b >> 4) & 0xF));
                    out.append(hex(b & 0xF));
                }
            }
            return out.toString();
        }
        catch (java.io.UnsupportedEncodingException e)
        {
            return value;
        }
    }

    private static char hex(int value)
    {
        return (char) (value < 10 ? ('0' + value) : ('A' + value - 10));
    }
}
