package stube.media;

import java.io.IOException;
import java.io.InputStream;

import javax.microedition.io.Connection;
import javax.microedition.io.Connector;
import javax.microedition.io.HttpConnection;
import javax.microedition.io.SocketConnection;
import javax.microedition.media.Manager;
import javax.microedition.media.Player;
import javax.microedition.media.PlayerListener;
import javax.microedition.media.control.VolumeControl;

import stube.net.Http;

/**
 * Owns the single javax.microedition.media.Player used for music.
 *
 * Every new track closes and deallocates the previous player before creating
 * another one: repeatedly replacing players is the fastest way to exhaust the
 * E51's Java heap. Loading happens on a worker thread because createPlayer()
 * blocks on the HTTP connection.
 *
 * pauseApp() deliberately does not stop playback. Symbian lets a MIDlet keep
 * running when it is backgrounded, so music survives the user switching apps.
 */
public final class AudioEngine implements PlayerListener
{
    public static final int IDLE = 0;
    public static final int LOADING = 1;
    public static final int PLAYING = 2;
    public static final int PAUSED = 3;
    public static final int FINISHED = 4;
    public static final int ERROR = 5;

    public interface Listener
    {
        void audioStateChanged(AudioEngine engine);
        void audioCompleted(AudioEngine engine);
        void audioError(AudioEngine engine, String message);
    }

    private Player player;
    private VolumeControl volumeControl;
    private Connection streamConnection;
    private InputStream stream;
    private int state = IDLE;
    private int requestId;
    private String message = "";
    private String sourceUrl = "";
    private int volume = 80;
    private boolean closing;
    private Listener listener;

    public synchronized void setListener(Listener listener)
    {
        this.listener = listener;
    }

    public synchronized int getState() { return state; }
    public synchronized String getMessage() { return message; }
    public synchronized String getSourceUrl() { return sourceUrl; }

    public synchronized boolean isBusy()
    {
        return state == LOADING;
    }

    public synchronized boolean isActive()
    {
        return state == LOADING || state == PLAYING || state == PAUSED;
    }

    public synchronized boolean isPlaying()
    {
        return state == PLAYING;
    }

    public void setVolume(int percent)
    {
        if (percent < 0) { percent = 0; }
        if (percent > 100) { percent = 100; }
        synchronized (this)
        {
            volume = percent;
            if (volumeControl != null)
            {
                try { volumeControl.setLevel(percent); } catch (Throwable ignored) { }
            }
        }
    }

    public synchronized int getVolume() { return volume; }

    /** Start a new stream. Any previous player is torn down first. */
    public void play(final String url)
    {
        if (url == null || url.length() == 0)
        {
            fail("Empty audio link");
            return;
        }
        final int id;
        synchronized (this)
        {
            id = ++requestId;
            closing = false;
            sourceUrl = url;
            state = LOADING;
            message = "Loading audio...";
        }
        closePlayer();
        notifyState();

        Thread thread = new Thread(new Runnable()
        {
            public void run() { open(id, url); }
        }, "stube-audio");
        thread.start();
    }

    private void open(int id, String url)
    {
        Player created = null;
        Connection openedConnection = null;
        InputStream openedStream = null;
        try
        {
            // Try direct locator first; if MMAPI rejects the URL or Cloudflare
            // rejects its default User-Agent during realize/start, tear it down
            // and fall back to our own HTTP stream with explicit headers.
            try
            {
                created = Manager.createPlayer(url);
                created.addPlayerListener(this);
                try { created.realize(); } catch (Throwable ignored) { }
                VolumeControl control = applyVolume(created);
                synchronized (this)
                {
                    if (id != requestId || closing)
                    {
                        closeQuietly(created);
                        return;
                    }
                    player = created;
                    volumeControl = control;
                }
                created.start();
                markPlaying(id);
                return;
            }
            catch (Throwable locatorFailure)
            {
                synchronized (this)
                {
                    if (player == created)
                    {
                        player = null;
                        volumeControl = null;
                    }
                }
                closeQuietly(created);
                created = null;
            }

            // Explicit HTTP stream fallback (HttpConnection with redirects, then
            // raw HTTP/1.0 SocketConnection if S60 HttpConnection fails).
            StreamTarget target = openAudioStream(url);
            openedConnection = target.connection;
            openedStream = target.stream;
            created = Manager.createPlayer(openedStream, target.mime);
            created.addPlayerListener(this);

            try { created.realize(); } catch (Throwable ignored) { }
            VolumeControl control = applyVolume(created);

            synchronized (this)
            {
                if (id != requestId || closing)
                {
                    closeQuietly(created);
                    closeQuietly(openedConnection, openedStream);
                    return;
                }
                player = created;
                volumeControl = control;
                streamConnection = openedConnection;
                stream = openedStream;
            }
            created.start();
            markPlaying(id);
        }
        catch (Throwable error)
        {
            // Always release the half-open player. Without this, a fail inside
            // start() left a player (and its HTTP stream) reachable from the
            // engine until the next track replaced it.
            if (created != null) { closeQuietly(created); }
            closeQuietly(openedConnection, openedStream);
            synchronized (this)
            {
                if (id != requestId) { return; }
                player = null;
                volumeControl = null;
                streamConnection = null;
                stream = null;
                state = ERROR;
                message = friendly(error);
            }
            notifyError(message);
        }
    }

    private VolumeControl applyVolume(Player target)
    {
        try
        {
            VolumeControl control = (VolumeControl) target.getControl("VolumeControl");
            if (control != null) { control.setLevel(volume); }
            return control;
        }
        catch (Throwable ignored)
        {
            return null;
        }
    }

    private void markPlaying(int id)
    {
        synchronized (this)
        {
            if (id != requestId)
            {
                closePlayer();
                return;
            }
            state = PLAYING;
            message = "";
        }
        notifyState();
    }

    private static final class StreamTarget
    {
        final Connection connection;
        final InputStream stream;
        final String mime;

        StreamTarget(Connection connection, InputStream stream, String mime)
        {
            this.connection = connection;
            this.stream = stream;
            this.mime = mime;
        }
    }

    private static StreamTarget openAudioStream(String url) throws IOException
    {
        try
        {
            return openViaHttpConnection(url);
        }
        catch (Throwable httpEx)
        {
            try
            {
                return openViaSocket(url);
            }
            catch (Throwable socketEx)
            {
                if (httpEx instanceof IOException) { throw (IOException) httpEx; }
                throw new IOException(httpEx.toString());
            }
        }
    }

    private static StreamTarget openViaHttpConnection(String url) throws IOException
    {
        String current = url;
        for (int hop = 0; hop < 5; hop++)
        {
            HttpConnection conn = null;
            try
            {
                conn = (HttpConnection) Connector.open(current, Connector.READ);
                conn.setRequestMethod(HttpConnection.GET);
                try { conn.setRequestProperty("User-Agent", Http.USER_AGENT); } catch (Throwable ignored) { }
                try { conn.setRequestProperty("Connection", "close"); } catch (Throwable ignored) { }
                try { conn.setRequestProperty("Accept-Encoding", "identity"); } catch (Throwable ignored) { }
                try { conn.setRequestProperty("Accept", "audio/*,*/*"); } catch (Throwable ignored) { }
                int code = conn.getResponseCode();
                if (code / 100 == 3)
                {
                    String location = conn.getHeaderField("Location");
                    closeQuietly(conn, null);
                    conn = null;
                    if (location == null || location.length() == 0)
                    {
                        throw new IOException("HTTP " + code);
                    }
                    current = Http.absolute(current, location);
                    continue;
                }
                if (code != HttpConnection.HTTP_OK && code != 206)
                {
                    throw new IOException("HTTP " + code);
                }
                String mime = conn.getType();
                if (mime == null || mime.length() == 0 || mime.indexOf("audio/") < 0)
                {
                    mime = "audio/mpeg";
                }
                int semi = mime.indexOf(';');
                if (semi > 0) { mime = mime.substring(0, semi).trim(); }
                InputStream in = conn.openInputStream();
                StreamTarget result = new StreamTarget(conn, in, mime);
                conn = null;
                return result;
            }
            finally
            {
                if (conn != null) { closeQuietly(conn, null); }
            }
        }
        throw new IOException("Too many redirects");
    }

    private static StreamTarget openViaSocket(String url) throws IOException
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
            java.io.OutputStream out = null;
            InputStream in = null;
            boolean transferred = false;
            try
            {
                sc = (SocketConnection) Connector.open("socket://" + host + ":" + port);
                out = sc.openOutputStream();
                String req = "GET " + path + " HTTP/1.0\r\n"
                        + "Host: " + host + "\r\n"
                        + "User-Agent: " + Http.USER_AGENT + "\r\n"
                        + "Connection: close\r\n"
                        + "Accept: audio/*,*/*\r\n\r\n";
                out.write(req.getBytes("US-ASCII"));
                out.flush();
                out.close();
                out = null;

                in = sc.openInputStream();
                java.io.ByteArrayOutputStream headerBytes = new java.io.ByteArrayOutputStream();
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
                    String loc = headerValue(headers, "location:");
                    if (loc != null && loc.length() > 0)
                    {
                        current = Http.absolute(current, loc);
                        continue;
                    }
                }
                if (code != 200 && code != 206)
                {
                    throw new IOException("HTTP " + code);
                }
                String mime = headerValue(headers, "content-type:");
                if (mime == null || mime.length() == 0 || mime.indexOf("audio/") < 0)
                {
                    mime = "audio/mpeg";
                }
                int semi = mime.indexOf(';');
                if (semi > 0) { mime = mime.substring(0, semi).trim(); }
                transferred = true;
                return new StreamTarget(sc, in, mime);
            }
            finally
            {
                if (!transferred)
                {
                    if (out != null) { try { out.close(); } catch (Throwable ignored) { } }
                    closeQuietly(sc, in);
                }
            }
        }
        throw new IOException("Too many redirects");
    }

    private static String headerValue(String headers, String lowerName)
    {
        int idx = headers.toLowerCase().indexOf(lowerName);
        if (idx < 0) { return null; }
        int end = headers.indexOf('\r', idx);
        if (end < 0) { end = headers.indexOf('\n', idx); }
        if (end < 0) { end = headers.length(); }
        return headers.substring(idx + lowerName.length(), end).trim();
    }

    private static String friendly(Throwable error)
    {
        String text = error == null ? "" : error.toString();
        if (text.length() > 90) { text = text.substring(0, 90); }
        if (text.indexOf("MediaException") >= 0)
        {
            return "This audio cannot play on this phone";
        }
        if (text.indexOf("IOException") >= 0 || text.indexOf("Http") >= 0)
        {
            return "Could not reach the audio stream";
        }
        if (text.indexOf("OutOfMemoryError") >= 0)
        {
            return "Not enough memory for audio";
        }
        if (text.indexOf("NullPointerException") >= 0)
        {
            return "Audio player is not available";
        }
        return text.length() == 0 ? "Audio error" : text;
    }

    public void toggle()
    {
        synchronized (this)
        {
            if (player == null) { return; }
            if (state == PLAYING)
            {
                try
                {
                    player.stop();
                    state = PAUSED;
                    message = "Paused";
                }
                catch (Throwable ignored) { }
            }
            else if (state == PAUSED)
            {
                try
                {
                    player.start();
                    state = PLAYING;
                    message = "";
                }
                catch (Throwable ignored) { }
            }
            else if (state == FINISHED)
            {
                try
                {
                    player.setMediaTime(0);
                    player.start();
                    state = PLAYING;
                    message = "";
                }
                catch (Throwable ignored) { }
            }
        }
        notifyState();
    }

    public void pause()
    {
        synchronized (this)
        {
            if (player == null || state != PLAYING) { return; }
            try { player.stop(); state = PAUSED; message = "Paused"; }
            catch (Throwable ignored) { }
        }
        notifyState();
    }

    public void resume()
    {
        synchronized (this)
        {
            if (player == null || state != PAUSED) { return; }
            try { player.start(); state = PLAYING; message = ""; }
            catch (Throwable ignored) { }
        }
        notifyState();
    }

    /** Stop and release everything, including the network stream. */
    public void stop()
    {
        synchronized (this)
        {
            requestId++;
            closing = true;
            state = IDLE;
            message = "";
            sourceUrl = "";
        }
        closePlayer();
        notifyState();
    }

    public synchronized long getMediaTimeMs()
    {
        if (player == null) { return 0; }
        try { return player.getMediaTime() / 1000L; }
        catch (Throwable ignored) { return 0; }
    }

    public synchronized long getDurationMs()
    {
        if (player == null) { return -1; }
        try
        {
            long duration = player.getDuration() / 1000L;
            return duration > 0 ? duration : -1;
        }
        catch (Throwable ignored) { return -1; }
    }

    private void closePlayer()
    {
        Player old;
        Connection oldConnection;
        InputStream oldStream;
        synchronized (this)
        {
            old = player;
            player = null;
            volumeControl = null;
            oldConnection = streamConnection;
            oldStream = stream;
            streamConnection = null;
            stream = null;
        }
        closeQuietly(old);
        closeQuietly(oldConnection, oldStream);
        // The E51 reclaims closed media buffers lazily; a hint here keeps the
        // next track from starting with the previous one still resident. Only
        // when something was actually released, so an idle stop does not stall
        // the UI thread.
        if (old != null || oldStream != null) { System.gc(); }
    }

    private void closeQuietly(Player value)
    {
        if (value == null) { return; }
        try { value.removePlayerListener(this); } catch (Throwable ignored) { }
        try { value.stop(); } catch (Throwable ignored) { }
        try { value.deallocate(); } catch (Throwable ignored) { }
        try { value.close(); } catch (Throwable ignored) { }
    }

    private static void closeQuietly(Connection connection, InputStream input)
    {
        if (input != null) { try { input.close(); } catch (Throwable ignored) { } }
        if (connection != null) { try { connection.close(); } catch (Throwable ignored) { } }
    }

    public void playerUpdate(Player source, String event, Object data)
    {
        if (PlayerListener.END_OF_MEDIA.equals(event))
        {
            Listener notify;
            synchronized (this)
            {
                if (source != player) { return; }
                state = FINISHED;
                message = "Track finished";
                notify = listener;
            }
            if (notify != null) { notify.audioCompleted(this); }
        }
        else if (PlayerListener.ERROR.equals(event))
        {
            String text = data == null ? "Playback error" : data.toString();
            synchronized (this)
            {
                if (source != player) { return; }
                state = ERROR;
                message = text;
            }
            notifyError(text);
        }
        else if (PlayerListener.STOPPED.equals(event))
        {
            // A STOPPED generated by close() must not resurrect the paused
            // state of the player that is already gone.
            synchronized (this)
            {
                if (source != player || closing || state == IDLE) { return; }
            }
        }
    }

    private void fail(String text)
    {
        synchronized (this) { state = ERROR; message = text; }
        notifyError(text);
    }

    private void notifyState()
    {
        Listener notify;
        synchronized (this) { notify = listener; }
        if (notify != null) { notify.audioStateChanged(this); }
    }

    private void notifyError(String text)
    {
        Listener notify;
        synchronized (this) { notify = listener; }
        if (notify != null) { notify.audioError(this, text); }
    }

    public void destroy()
    {
        stop();
    }
}
