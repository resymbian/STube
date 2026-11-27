package stube.media;

import java.io.IOException;
import java.io.InputStream;

import javax.microedition.io.Connector;
import javax.microedition.io.HttpConnection;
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
    private HttpConnection streamConnection;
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
        HttpConnection openedConnection = null;
        InputStream openedStream = null;
        try
        {
            // Streaming from the locator lets the phone's media stack manage
            // the connection and buffering; nothing large enters the heap here.
            try
            {
                created = Manager.createPlayer(url);
            }
            catch (Throwable locatorFailure)
            {
                // A few S60 3rd firmwares refuse a progressive MP3 locator.
                // Handing the media stack an explicit audio/mpeg stream is the
                // documented second attempt. The connection stays owned by this
                // engine and is closed with the player.
                openedConnection = (HttpConnection) Connector.open(url,
                        Connector.READ);
                openedConnection.setRequestMethod(HttpConnection.GET);
                openedConnection.setRequestProperty("User-Agent", Http.USER_AGENT);
                openedConnection.setRequestProperty("Connection", "close");
                openedConnection.setRequestProperty("Accept", "audio/*,*/*");
                int code = openedConnection.getResponseCode();
                if (code != HttpConnection.HTTP_OK)
                {
                    throw new IOException("HTTP " + code);
                }
                openedStream = openedConnection.openInputStream();
                created = Manager.createPlayer(openedStream, "audio/mpeg");
            }
            created.addPlayerListener(this);

            VolumeControl control = null;
            try { created.realize(); } catch (Throwable ignored) { }
            try
            {
                control = (VolumeControl) created.getControl("VolumeControl");
                if (control != null) { control.setLevel(volume); }
            }
            catch (Throwable ignored) { }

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
                state = ERROR;
                message = friendly(error);
            }
            notifyError(message);
        }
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
        HttpConnection oldConnection;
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

    private static void closeQuietly(HttpConnection connection, InputStream input)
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
