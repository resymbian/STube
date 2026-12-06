package stube.net;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

import javax.microedition.io.Connector;
import javax.microedition.io.HttpConnection;
import javax.microedition.io.SocketConnection;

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
        int maxAttempts = 3;
        for (int attempt = 1; attempt <= maxAttempts; attempt++)
        {
            Throwable firstError = null;
            if (url.startsWith("http://"))
            {
                try
                {
                    return getViaSocket(url, maxBytes);
                }
                catch (Throwable socketEx)
                {
                    firstError = socketEx;
                }
            }
            try
            {
                return getOnce(url, maxBytes);
            }
            catch (Throwable ex)
            {
                if (firstError == null) { firstError = ex; }
                String message = firstError.getMessage();
                String low = message == null ? "" : message.toLowerCase();
                if (low.startsWith("http ") || low.indexOf("too large") >= 0
                        || low.indexOf("redirect") >= 0)
                {
                    if (firstError instanceof IOException) { throw (IOException) firstError; }
                    throw new IOException(firstError.toString());
                }
                if (attempt == maxAttempts)
                {
                    if (firstError instanceof IOException) { throw (IOException) firstError; }
                    throw new IOException(firstError.toString());
                }
                // S60 stack waking up / waiting for user IAP / Wi-Fi dialog
                try { Thread.sleep(1000); } catch (InterruptedException ignored) { }
            }
        }
        throw new IOException("Connection failed");
    }

    private static byte[] getViaSocket(String url, int maxBytes) throws IOException
    {
        String current = url;
        for (int hop = 0; hop < 5; hop++)
        {
            if (!current.startsWith("http://"))
            {
                throw new IOException("Only http supported via socket");
            }
            int hostStart = 7;
            int slash = current.indexOf('/', hostStart);
            String host = slash < 0 ? current.substring(hostStart) : current.substring(hostStart, slash);
            String path = slash < 0 ? "/" : current.substring(slash);
            int port = 80;
            int colon = host.indexOf(':');
            if (colon >= 0)
            {
                try { port = Integer.parseInt(host.substring(colon + 1)); }
                catch (NumberFormatException ignored) { }
                host = host.substring(0, colon);
            }

            SocketConnection sc = null;
            OutputStream out = null;
            InputStream in = null;
            try
            {
                sc = (SocketConnection) Connector.open("socket://" + host + ":" + port);
                out = sc.openOutputStream();
                String req = "GET " + path + " HTTP/1.0\r\n"
                        + "Host: " + host + "\r\n"
                        + "User-Agent: " + USER_AGENT + "\r\n"
                        + "Connection: close\r\n"
                        + "Accept: */*\r\n\r\n";
                out.write(req.getBytes("US-ASCII"));
                out.flush();

                in = sc.openInputStream();
                ByteArrayOutputStream headerBytes = new ByteArrayOutputStream();
                int c;
                int matched = 0;
                while ((c = in.read()) >= 0)
                {
                    headerBytes.write(c);
                    if ((matched == 0 || matched == 2) && c == '\r') { matched++; }
                    else if ((matched == 1 || matched == 3) && c == '\n') { matched++; }
                    else { matched = (c == '\r' ? 1 : 0); }
                    if (matched == 4) { break; }
                }
                String headers = new String(headerBytes.toByteArray(), "US-ASCII");
                int space1 = headers.indexOf(' ');
                if (space1 < 0) { throw new IOException("Invalid HTTP response"); }
                int space2 = headers.indexOf(' ', space1 + 1);
                int code = Integer.parseInt(headers.substring(space1 + 1, space2 < 0 ? space1 + 4 : space2));
                if (code / 100 == 3)
                {
                    int locIdx = headers.toLowerCase().indexOf("location:");
                    if (locIdx >= 0)
                    {
                        int locEnd = headers.indexOf('\r', locIdx);
                        if (locEnd < 0) { locEnd = headers.indexOf('\n', locIdx); }
                        if (locEnd < 0) { locEnd = headers.length(); }
                        String loc = headers.substring(locIdx + 9, locEnd).trim();
                        current = absolute(current, loc);
                        continue;
                    }
                }
                if (code != 200)
                {
                    throw new IOException("HTTP " + code);
                }

                ByteArrayOutputStream bodyBytes = new ByteArrayOutputStream();
                byte[] buf = new byte[2048];
                int n;
                while ((n = in.read(buf)) >= 0)
                {
                    bodyBytes.write(buf, 0, n);
                    if (bodyBytes.size() > maxBytes)
                    {
                        throw new IOException("Response too large");
                    }
                    if (isPayloadComplete(bodyBytes.toByteArray()))
                    {
                        break;
                    }
                }
                return bodyBytes.toByteArray();
            }
            finally
            {
                if (in != null) { try { in.close(); } catch (Throwable ignored) { } }
                if (out != null) { try { out.close(); } catch (Throwable ignored) { } }
                if (sc != null) { try { sc.close(); } catch (Throwable ignored) { } }
            }
        }
        throw new IOException("Too many redirects");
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
                try { conn.setRequestProperty("User-Agent", USER_AGENT); } catch (Throwable ignored) { }
                try { conn.setRequestProperty("Connection", "close"); } catch (Throwable ignored) { }
                try { conn.setRequestProperty("Accept-Encoding", "identity"); } catch (Throwable ignored) { }
                try { conn.setRequestProperty("Accept", "*/*"); } catch (Throwable ignored) { }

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

    /**
     * Response code for a URL, without reading the body.
     *
     * MIDP only fetches the payload once openInputStream() is called, so this
     * is the cheap way to ask "is this stream actually being served?" before
     * handing the URL to RealPlayer, which would otherwise open the phone's
     * player and die on an error page. Redirects are followed; the code of the
     * final response is what comes back.
     */
    public static int status(String url) throws IOException
    {
        if (url.startsWith("http://"))
        {
            try
            {
                return statusViaSocket(url);
            }
            catch (Throwable ignored) { }
        }
        try
        {
            return statusOnce(url);
        }
        catch (Throwable ex)
        {
            if (ex instanceof IOException) { throw (IOException) ex; }
            throw new IOException(ex.toString());
        }
    }

    private static int statusOnce(String url) throws IOException
    {
        String current = url;
        for (int hop = 0; hop < 5; hop++)
        {
            HttpConnection conn = null;
            try
            {
                conn = (HttpConnection) Connector.open(current);
                conn.setRequestMethod(HttpConnection.GET);
                try { conn.setRequestProperty("User-Agent", USER_AGENT); } catch (Throwable ignored) { }
                try { conn.setRequestProperty("Connection", "close"); } catch (Throwable ignored) { }
                try { conn.setRequestProperty("Accept-Encoding", "identity"); } catch (Throwable ignored) { }

                int code = conn.getResponseCode();
                if (code / 100 == 3)
                {
                    String location = conn.getHeaderField("Location");
                    if (location == null || location.length() == 0) { return code; }
                    current = absolute(current, location);
                    continue;
                }
                return code;
            }
            finally
            {
                if (conn != null) { try { conn.close(); } catch (Throwable ignored) { } }
            }
        }
        throw new IOException("Too many redirects");
    }

    private static int statusViaSocket(String url) throws IOException
    {
        String current = url;
        for (int hop = 0; hop < 5; hop++)
        {
            if (!current.startsWith("http://"))
            {
                throw new IOException("Only http supported via socket");
            }
            int hostStart = 7;
            int slash = current.indexOf('/', hostStart);
            String host = slash < 0 ? current.substring(hostStart) : current.substring(hostStart, slash);
            String path = slash < 0 ? "/" : current.substring(slash);
            int port = 80;
            int colon = host.indexOf(':');
            if (colon >= 0)
            {
                try { port = Integer.parseInt(host.substring(colon + 1)); }
                catch (NumberFormatException ignored) { }
                host = host.substring(0, colon);
            }
            SocketConnection sc = null;
            OutputStream out = null;
            InputStream in = null;
            try
            {
                sc = (SocketConnection) Connector.open("socket://" + host + ":" + port);
                out = sc.openOutputStream();
                String req = "HEAD " + path + " HTTP/1.0\r\n"
                        + "Host: " + host + "\r\n"
                        + "User-Agent: " + USER_AGENT + "\r\n"
                        + "Connection: close\r\n\r\n";
                out.write(req.getBytes("US-ASCII"));
                out.flush();

                in = sc.openInputStream();
                ByteArrayOutputStream headerBytes = new ByteArrayOutputStream();
                int c;
                int matched = 0;
                while ((c = in.read()) >= 0)
                {
                    headerBytes.write(c);
                    if ((matched == 0 || matched == 2) && c == '\r') { matched++; }
                    else if ((matched == 1 || matched == 3) && c == '\n') { matched++; }
                    else { matched = (c == '\r' ? 1 : 0); }
                    if (matched == 4) { break; }
                }
                String headers = new String(headerBytes.toByteArray(), "US-ASCII");
                int space1 = headers.indexOf(' ');
                if (space1 < 0) { throw new IOException("Invalid HTTP response"); }
                int space2 = headers.indexOf(' ', space1 + 1);
                int code = Integer.parseInt(headers.substring(space1 + 1, space2 < 0 ? space1 + 4 : space2));
                if (code / 100 == 3)
                {
                    int locIdx = headers.toLowerCase().indexOf("location:");
                    if (locIdx >= 0)
                    {
                        int locEnd = headers.indexOf('\r', locIdx);
                        if (locEnd < 0) { locEnd = headers.indexOf('\n', locIdx); }
                        if (locEnd < 0) { locEnd = headers.length(); }
                        current = absolute(current, headers.substring(locIdx + 9, locEnd).trim());
                        continue;
                    }
                }
                return code;
            }
            finally
            {
                if (in != null) { try { in.close(); } catch (Throwable ignored) { } }
                if (out != null) { try { out.close(); } catch (Throwable ignored) { } }
                if (sc != null) { try { sc.close(); } catch (Throwable ignored) { } }
            }
        }
        throw new IOException("Too many redirects");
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
