package stube.app;

import java.util.Vector;

import javax.microedition.lcdui.Alert;
import javax.microedition.lcdui.AlertType;
import javax.microedition.lcdui.Command;
import javax.microedition.lcdui.CommandListener;
import javax.microedition.lcdui.Display;
import javax.microedition.lcdui.Displayable;
import javax.microedition.lcdui.TextBox;
import javax.microedition.lcdui.TextField;
import javax.microedition.midlet.MIDlet;

import stube.media.AudioEngine;
import stube.model.AudioState;
import stube.model.Video;
import stube.net.S60TubeApi;
import stube.net.ThumbnailLoader;
import stube.store.RecentSearches;
import stube.store.Settings;
import stube.ui.AboutScreen;
import stube.ui.AudioPlayerScreen;
import stube.ui.BaseScreen;
import stube.ui.Fonts;
import stube.ui.HomeScreen;
import stube.ui.ResultsScreen;
import stube.ui.SettingsScreen;
import stube.ui.SplashScreen;
import stube.ui.Theme;
import stube.ui.VideoMenuScreen;

/**
 * Application shell: services, navigation and the audio playlist.
 *
 * Screens never own the player. That keeps music alive while the user browses
 * the results or sends the app to the background, and it gives auto-advance a
 * single owner.
 */
public class StubeMidlet extends MIDlet implements AudioEngine.Listener
{
    public final Theme theme = Theme.DARK;
    public final Fonts fonts = new Fonts();

    public Settings settings;
    public S60TubeApi api;
    public RecentSearches recent;
    public ThumbnailLoader thumbs;
    public AudioEngine audio;
    public Display display;

    private final Vector stack = new Vector();
    private volatile Displayable current;
    private HomeScreen home;
    private boolean started;

    private volatile Vector playlist;
    private volatile int playlistIndex = -1;
    private String audioLoadedFor;
    private volatile int audioGeneration;
    private volatile boolean audioPreparing;
    private volatile boolean audioProcessing;
    private volatile int audioProgress = -1;
    private volatile String audioStatus = "";

    public StubeMidlet()
    {
        settings = Settings.load();
        api = new S60TubeApi(settings.baseUrl);
        recent = RecentSearches.load();
        thumbs = new ThumbnailLoader(api);
        audio = new AudioEngine();
        audio.setVolume(settings.volume);
        audio.setListener(this);
    }

    protected void startApp()
    {
        if (display == null) { display = Display.getDisplay(this); }
        if (!started)
        {
            started = true;
            showRoot(new SplashScreen(this));
        }
    }

    protected void pauseApp()
    {
        // Deliberately empty. On Symbian, backgrounding the MIDlet does not have
        // to stop the media player; stopping here would cut the music the
        // moment the user opens another app.
    }

    protected void destroyApp(boolean unconditional)
    {
        if (audio != null) { audio.destroy(); }
        if (thumbs != null) { thumbs.destroy(); }
        if (settings != null) { settings.save(); }
        notifyDestroyed();
    }

    public void exit()
    {
        destroyApp(true);
    }

    // ------------------------------------------------------------ navigation

    public void showRoot(Displayable screen)
    {
        stack.removeAllElements();
        current = screen;
        display.setCurrent(screen);
    }

    public void show(Displayable screen)
    {
        if (screen == null) { return; }
        if (current != null && current != screen) { stack.addElement(current); }
        current = screen;
        display.setCurrent(screen);
    }

    public void back()
    {
        if (stack.size() > 0)
        {
            Displayable previous = (Displayable) stack.lastElement();
            stack.removeElementAt(stack.size() - 1);
            current = previous;
            display.setCurrent(previous);
            return;
        }
        goHome();
    }

    public Displayable currentScreen()
    {
        return current;
    }

    public void goHome()
    {
        if (home == null) { home = new HomeScreen(this); }
        home.refresh();
        showRoot(home);
    }

    public void openSearch(String query)
    {
        String clean = query == null ? "" : query.trim();
        if (clean.length() == 0) { return; }
        recent.add(clean);
        settings.lastQuery = clean;
        settings.save();
        ResultsScreen results = new ResultsScreen(this, clean);
        show(results);
        results.search();
    }

    public void openVideoMenu(Video video, Vector list, int index)
    {
        show(new VideoMenuScreen(this, video, list, index));
    }

    public void openAudioPlayer()
    {
        if (currentTrack() != null) { show(new AudioPlayerScreen(this)); }
        else { goHome(); }
    }

    public void openSettings()
    {
        show(new SettingsScreen(this));
    }

    public void openAbout()
    {
        show(new AboutScreen(this));
    }

    public void openManualLink()
    {
        final Displayable previous = current;
        final TextBox box = new TextBox("Open link", "http://", 256,
                TextField.URL);
        final Command open = new Command("Open", Command.OK, 1);
        final Command cancel = new Command("Cancel", Command.CANCEL, 2);
        box.addCommand(open);
        box.addCommand(cancel);
        box.setCommandListener(new CommandListener()
        {
            public void commandAction(Command command, Displayable screen)
            {
                if (command == cancel)
                {
                    display.setCurrent(previous);
                    return;
                }
                String error = platformOpen(box.getString());
                if (error != null)
                {
                    Alert alert = new Alert("STube", error, null, AlertType.INFO);
                    alert.setTimeout(3000);
                    display.setCurrent(alert, previous);
                }
            }
        });
        display.setCurrent(box);
    }

    /**
     * Hand a URL to Symbian. RealPlayer gets the hardware decoder, unlike a
     * Java player trying to keep a video in the MIDlet heap.
     */
    public String platformOpen(String url)
    {
        String clean = url == null ? "" : url.trim();
        if (clean.length() == 0) { return "Empty link"; }
        try
        {
            if (!platformRequest(clean))
            {
                return "This phone cannot open that link";
            }
            return null;
        }
        catch (Throwable error)
        {
            return "Could not open RealPlayer";
        }
    }

    // --------------------------------------------------------------- playlist

    public Vector playlist() { return playlist; }

    public int playlistIndex() { return playlistIndex; }

    public int playlistSize()
    {
        return playlist == null ? 0 : playlist.size();
    }

    public Video currentTrack()
    {
        if (playlist == null || playlistIndex < 0 || playlistIndex >= playlist.size())
        {
            return null;
        }
        return (Video) playlist.elementAt(playlistIndex);
    }

    public boolean hasAudio()
    {
        return currentTrack() != null && (audioPreparing || audioProcessing
                || audio.getState() != AudioEngine.IDLE);
    }

    public boolean isLoadedFor(Video video)
    {
        return video != null && audioLoadedFor != null
                && audioLoadedFor.equals(video.id)
                && audio.getState() != AudioEngine.IDLE;
    }

    public String audioStatus()
    {
        return audioStatus;
    }

    public int audioProgress()
    {
        return audioProgress;
    }

    public boolean audioPreparing()
    {
        return audioPreparing;
    }

    public boolean audioProcessing()
    {
        return audioProcessing;
    }

    public void startAudio(Vector list, int index)
    {
        if (list == null || list.size() == 0) { return; }
        playlist = list;
        if (index < 0) { index = 0; }
        if (index >= list.size()) { index = list.size() - 1; }
        playlistIndex = index;
        show(new AudioPlayerScreen(this));
        loadCurrentAudio();
    }

    private void playIndex(int index, boolean showScreen)
    {
        if (playlist == null || playlist.size() == 0) { return; }
        if (index < 0) { index = playlist.size() - 1; }
        if (index >= playlist.size()) { index = 0; }
        playlistIndex = index;
        if (showScreen && !(current instanceof AudioPlayerScreen))
        {
            show(new AudioPlayerScreen(this));
        }
        loadCurrentAudio();
    }

    public void nextTrack(boolean fromUser)
    {
        if (playlist == null || playlist.size() == 0) { return; }
        int next = playlistIndex + 1;
        if (next >= playlist.size())
        {
            if (!fromUser)
            {
                audioStatus = "End of playlist";
                notifyAudio();
                return;
            }
            next = 0;
        }
        playIndex(next, false);
    }

    public void previousTrack()
    {
        if (playlist == null || playlist.size() == 0) { return; }
        int previous = playlistIndex - 1;
        if (previous < 0) { previous = playlist.size() - 1; }
        playIndex(previous, false);
    }

    public void toggleAudio()
    {
        if (currentTrack() == null) { return; }
        // Loading a stream is already a play request; pressing Play again must
        // not cancel it and open a second one.
        if (audioPreparing || audioProcessing) { return; }
        if (audio.getState() == AudioEngine.PLAYING
                || audio.getState() == AudioEngine.PAUSED
                || audio.getState() == AudioEngine.FINISHED)
        {
            audio.toggle();
        }
        else
        {
            loadCurrentAudio();
        }
        notifyAudio();
    }

    public void stopAudio()
    {
        audioGeneration++;
        audio.stop();
        audioPreparing = false;
        audioProcessing = false;
        audioProgress = -1;
        audioStatus = "";
        audioLoadedFor = null;
        playlistIndex = -1;
        playlist = null;
        notifyAudio();
    }

    public void pauseAudio()
    {
        audio.pause();
        notifyAudio();
    }

    public void resumeAudio()
    {
        audio.resume();
        notifyAudio();
    }

    public void setVolume(int value)
    {
        if (value < 0) { value = 0; }
        if (value > 100) { value = 100; }
        settings.volume = value;
        audio.setVolume(value);
        settings.save();
        notifyAudio();
    }

    public void volumeUp()
    {
        setVolume(settings.volume + 10);
    }

    public void volumeDown()
    {
        setVolume(settings.volume - 10);
    }

    /** Retry after the site said "processing" or the network failed. */
    public void retryAudio()
    {
        if (currentTrack() != null) { loadCurrentAudio(); }
    }

    private void loadCurrentAudio()
    {
        final Video video = currentTrack();
        if (video == null) { return; }
        final int generation = ++audioGeneration;
        audioLoadedFor = video.id;
        audioPreparing = true;
        audioProcessing = false;
        audioProgress = -1;
        audioStatus = "Checking S60Tube...";
        audio.stop();
        notifyAudio();

        Thread thread = new Thread(new Runnable()
        {
            public void run() { resolve(video, generation); }
        }, "stube-audio-resolve");
        thread.start();
    }

    private void resolve(Video video, int generation)
    {
        AudioState state = null;
        try { state = api.resolveAudio(video); }
        catch (Throwable ignored) { state = null; }
        if (generation != audioGeneration) { return; }

        if (state != null && state.isReady() && state.url != null)
        {
            beginStream(state.url, generation);
            return;
        }
        if (state != null && state.isProcessing())
        {
            audioPreparing = false;
            audioProcessing = true;
            audioProgress = state.progress;
            audioStatus = "S60Tube is preparing the audio";
            notifyAudio();
            for (int attempt = 0; attempt < 12; attempt++)
            {
                try { Thread.sleep(2500); } catch (InterruptedException e) { return; }
                if (generation != audioGeneration) { return; }
                AudioState again = null;
                try { again = api.resolveAudio(video); }
                catch (Throwable ignored) { }
                if (generation != audioGeneration) { return; }
                if (again != null && again.isReady() && again.url != null)
                {
                    beginStream(again.url, generation);
                    return;
                }
                if (again != null && again.isProcessing())
                {
                    audioProgress = again.progress;
                    notifyAudio();
                }
            }
            audioProcessing = false;
            audioStatus = "Audio is still processing. Try again shortly.";
            notifyAudio();
            return;
        }

        // The detail page failed or said nothing useful. The stream endpoint is
        // still worth one attempt: it often works when the page is cached badly.
        beginStream(api.audioStreamUrl(video), generation);
    }

    private void beginStream(String url, int generation)
    {
        if (generation != audioGeneration) { return; }
        audioPreparing = false;
        audioProcessing = false;
        audioProgress = -1;
        audioStatus = "Loading audio...";
        notifyAudio();
        audio.play(url);
    }

    private void notifyAudio()
    {
        Displayable screen = current;
        if (screen instanceof BaseScreen)
        {
            ((BaseScreen) screen).audioChanged();
        }
    }

    // -------------------------------------------------------- audio callbacks

    public void audioStateChanged(AudioEngine engine)
    {
        int state = engine.getState();
        if (state == AudioEngine.LOADING)
        {
            audioPreparing = true;
            audioStatus = "Loading audio...";
        }
        else if (state == AudioEngine.PLAYING)
        {
            audioPreparing = false;
            audioProcessing = false;
            audioStatus = "";
        }
        else if (state == AudioEngine.PAUSED)
        {
            audioPreparing = false;
            audioStatus = "Paused";
        }
        else if (state == AudioEngine.FINISHED)
        {
            audioPreparing = false;
            audioStatus = "Track finished";
        }
        else if (state == AudioEngine.ERROR)
        {
            audioPreparing = false;
            audioProcessing = false;
            if (engine.getMessage() != null) { audioStatus = engine.getMessage(); }
        }
        notifyAudio();
    }

    public void audioCompleted(AudioEngine engine)
    {
        // Player callbacks run on the media thread. Closing the finished player
        // from inside END_OF_MEDIA can deadlock a Symbian media server, so the
        // transition to the next track is handed to a worker.
        new Thread(new Runnable()
        {
            public void run()
            {
                if (playlistIndex + 1 < playlistSize())
                {
                    playIndex(playlistIndex + 1, false);
                }
                else
                {
                    audioStatus = "End of playlist";
                    notifyAudio();
                }
            }
        }, "stube-audio-next").start();
    }

    public void audioError(AudioEngine engine, String message)
    {
        audioPreparing = false;
        audioProcessing = false;
        audioStatus = message;
        notifyAudio();
    }
}
