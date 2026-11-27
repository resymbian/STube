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
    public static final String USER_AGENT =
            "Mozilla/5.0 (SymbianOS/9.2; U; Series60/3.1 NokiaE51/100.34.20; "
            + "Profile/MIDP-2.0 Configuration/CLDC-1.1) AppleWebKit/413 "
            + "(KHTML, like Gecko) Safari/413";

    private Http() { }

    public static byte[] get(String url, int maxBytes) throws IOException
    {
        int maxAttempts = 8;
        for (int attempt = 1; attempt <= maxAttempts; attempt++)
        {
            try
            {
                return getOnce(url, maxBytes);
            }
            catch (IOException ex)
            {
                String message = ex.getMessage();
                String low = message == null ? "" : message.toLowerCase();
                if (low.startsWith("http ") || low.indexOf("too large") >= 0
                        || low.indexOf("redirect") >= 0)
                {
                    throw ex;
                }
                if (attempt == maxAttempts)
                {
                    throw ex;
                }
                // S60 stack waking up / waiting for user IAP / Wi-Fi dialog
                try { Thread.sleep(2000); } catch (InterruptedException ignored) { }
            }
        }
        throw new IOException("Connection failed");
    }

    private static boolean isPayloadComplete(byte[] data)
    {
        if (data == null || data.length < 16) { return false; }
        int searchStart = Math.max(0, data.length - 64);
        for (int i = searchStart; i <= data.length - 7; i++)
        {
            if (data[i] == '<' && data[i + 1] == '/'
                    && (data[i + 2] == 'h' || data[i + 2] == 'H')
                    && (data[i + 3] == 't' || data[i + 3] == 'T')
                    && (data[i + 4] == 'm' || data[i + 4] == 'M')
                    && (data[i + 5] == 'l' || data[i + 5] == 'L')
                    && data[i + 6] == '>')
            {
                return true;
            }
        }
        if ((data[0] & 0xFF) == 0xFF && (data[1] & 0xFF) == 0xD8)
        {
            for (int i = searchStart; i <= data.length - 2; i++)
            {
                if ((data[i] & 0xFF) == 0xFF && (data[i + 1] & 0xFF) == 0xD9)
                {
                    return true;
                }
            }
        }
        return false;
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
                // Standard MIDP Connector.open without timeouts flag so that Symbian
                // displays the interactive Access Point selection dialog if needed.
                conn = (HttpConnection) Connector.open(current);
                conn.setRequestMethod(HttpConnection.GET);
                conn.setRequestProperty("User-Agent", USER_AGENT);
                conn.setRequestProperty("Connection", "close");
                conn.setRequestProperty("Accept-Encoding", "identity");
                conn.setRequestProperty("Accept", "*/*");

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
                    int read;
                    try
                    {
                        read = in.read(chunk);
                    }
                    catch (IOException readEx)
                    {
                        if (isPayloadComplete(bytes.toByteArray()))
                        {
                            return bytes.toByteArray();
                        }
                        throw readEx;
                    }
                    if (read < 0) { break; }
                    total += read;
                    if (total > maxBytes)
                    {
                        throw new IOException("Respuesta demasiado grande");
                    }
                    bytes.write(chunk, 0, read);
                    if (isPayloadComplete(bytes.toByteArray()))
                    {
                        break;
                    }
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
