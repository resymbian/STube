package stube.ui;

import javax.microedition.lcdui.Graphics;
import javax.microedition.lcdui.Image;

import stube.app.StubeMidlet;
import stube.media.AudioEngine;
import stube.model.Video;
import stube.net.ThumbnailLoader;
import stube.util.Text;

/** Built-in music player: cover, title, status, progress and four controls. */
public final class AudioPlayerScreen extends BaseScreen implements ThumbnailLoader.Listener
{
    private String coverFor;

    public AudioPlayerScreen(final StubeMidlet app)
    {
        super(app);
        setMenu(new MenuItem[] {
            new MenuItem("Previous", "Previous track", new Action()
            {
                public void run() { app.previousTrack(); }
            }, true),
            new MenuItem("Next", "Next track", new Action()
            {
                public void run() { app.nextTrack(true); }
            }, true),
            new MenuItem("Stop", "Stop and release the player", new Action()
            {
                public void run() { app.stopAudio(); app.back(); }
            }, true),
            new MenuItem("Open in RealPlayer", "Use the native player", new Action()
            {
                public void run()
                {
                    Video video = app.currentTrack();
                    if (video != null)
                    {
                        String problem = app.platformOpen(app.api.audioStreamUrl(video));
                        if (problem != null) { showToast(problem); }
                    }
                }
            }, true)
        });
    }

    protected void onShow()
    {
        app.thumbs.setListener(this);
        requestCover();
        repaint();
    }

    protected void onHide()
    {
        app.thumbs.setListener(null);
    }

    private void requestCover()
    {
        Video video = app.currentTrack();
        if (video == null) { return; }
        if (coverFor == null || !coverFor.equals(video.id)
                || app.thumbs.coverFor(video) == null)
        {
            coverFor = video.id;
            app.thumbs.requestCover(video);
        }
    }

    public void thumbnailLoaded(Video video)
    {
        repaint();
    }

    protected void paintBody(Graphics g, int top, int bottom)
    {
        int width = getWidth();
        Video video = app.currentTrack();

        UiChrome.header(g, theme, fonts, width, "Now playing",
                video == null ? "" : (app.playlistIndex() + 1) + " / " + app.playlistSize(),
                true);

        if (video == null)
        {
            g.setFont(fonts.bold);
            g.setColor(theme.text);
            g.drawString("Nothing playing", width / 2, 120,
                    Graphics.TOP | Graphics.HCENTER);
            g.setFont(fonts.small);
            g.setColor(theme.secondary);
            g.drawString("Pick a result to play its audio.", width / 2, 142,
                    Graphics.TOP | Graphics.HCENTER);
            return;
        }

        if (coverFor == null || !coverFor.equals(video.id))
        {
            coverFor = video.id;
            app.thumbs.requestCover(video);
        }

        int coverW = ThumbnailLoader.COVER_W;
        int coverH = ThumbnailLoader.COVER_H;
        int coverX = (width - coverW) / 2;
        int coverY = 50;
        g.setColor(0x050607);
        g.fillRoundRect(coverX + 3, coverY + 4, coverW, coverH, 8, 8);
        Image cover = app.thumbs.coverFor(video);
        if (cover != null)
        {
            g.drawImage(cover, coverX, coverY, Graphics.TOP | Graphics.LEFT);
            g.setColor(theme.border);
            g.drawRoundRect(coverX, coverY, coverW - 1, coverH - 1, 8, 8);
        }
        else
        {
            drawCoverPlaceholder(g, coverX, coverY, coverW, coverH);
        }

        if (app.audioPreparing() || app.audioProcessing()
                || app.audio.getState() == AudioEngine.LOADING)
        {
            drawCoverLoading(g, coverX, coverY, coverW, coverH);
        }
        else if (app.audio.getState() == AudioEngine.PAUSED
                || app.audio.getState() == AudioEngine.FINISHED)
        {
            g.setColor(theme.surfaceRaised);
            g.fillArc(coverX + coverW / 2 - 21, coverY + coverH / 2 - 21, 42, 42, 0, 360);
            g.setColor(theme.accent);
            g.drawArc(coverX + coverW / 2 - 21, coverY + coverH / 2 - 21, 42, 42, 0, 360);
            UiChrome.play(g, coverX + coverW / 2 + 2, coverY + coverH / 2, 15, 0xFFFFFF);
        }
        else if (app.audio.getState() == AudioEngine.PLAYING)
        {
            drawEqualizer(g, coverX + coverW - 34, coverY + 10);
        }

        int titleY = coverY + coverH + 9;
        g.setFont(fonts.bold);
        g.setColor(theme.text);
        String[] title = Text.wrap(fonts.bold, video.title, width - 28, 2);
        g.drawString(title[0], width / 2, titleY, Graphics.TOP | Graphics.HCENTER);
        g.drawString(title[1], width / 2, titleY + fonts.bold.getHeight(),
                Graphics.TOP | Graphics.HCENTER);
        g.setFont(fonts.small);
        g.setColor(theme.secondary);
        String channel = video.channel.length() > 0 ? video.channel : "S60Tube";
        g.drawString(Text.ellipsize(fonts.small, channel, width - 40),
                width / 2, titleY + fonts.bold.getHeight() * 2 + 2,
                Graphics.TOP | Graphics.HCENTER);

        int statusY = 210;
        int state = app.audio.getState();
        int dot = theme.green;
        String status = app.audioStatus();
        if (app.audioProcessing())
        {
            dot = theme.amber;
            if (status.length() == 0) { status = "Preparing audio..."; }
        }
        else if (app.audioPreparing() || state == AudioEngine.LOADING)
        {
            dot = theme.blue;
            if (status.length() == 0) { status = "Loading audio..."; }
        }
        else if (state == AudioEngine.ERROR)
        {
            dot = theme.accent;
            if (status.length() == 0) { status = "Playback error"; }
        }
        else if (state == AudioEngine.PAUSED)
        {
            dot = theme.amber;
            if (status.length() == 0) { status = "Paused"; }
        }
        else if (state == AudioEngine.FINISHED)
        {
            dot = theme.secondary;
            if (status.length() == 0) { status = "Finished"; }
        }
        else if (status.length() == 0)
        {
            status = "Playing";
        }

        g.setColor(dot);
        g.fillArc(14, statusY + 4, 6, 6, 0, 360);
        g.setFont(fonts.small);
        g.setColor(state == AudioEngine.ERROR ? theme.accent : theme.secondary);
        g.drawString(Text.ellipsize(fonts.small, status, width - 58),
                25, statusY, Graphics.TOP | Graphics.LEFT);
        if (app.audioProcessing() && app.audioProgress() >= 0)
        {
            g.setColor(theme.muted);
            g.drawString(Text.percent(app.audioProgress()), width - 12, statusY,
                    Graphics.TOP | Graphics.RIGHT);
        }

        int barY = 226;
        long duration = app.audio.getDurationMs();
        long elapsed = app.audio.getMediaTimeMs();
        if (state == AudioEngine.ERROR)
        {
            g.setColor(theme.border);
            g.fillRect(14, barY, width - 28, 3);
        }
        else if (app.audioProcessing())
        {
            int p = app.audioProgress();
            if (p < 0) { p = 0; }
            UiChrome.progress(g, theme, 14, barY, width - 28, 3, p);
        }
        else if (duration > 0)
        {
            int percent = (int) (elapsed * 100L / duration);
            UiChrome.progress(g, theme, 14, barY, width - 28, 3, percent);
        }
        else
        {
            UiChrome.indeterminate(g, theme, 14, barY, width - 28, 3, frame);
        }
        g.setFont(fonts.small);
        g.setColor(theme.muted);
        g.drawString(Text.time(elapsed * 1000L), 14, barY + 5,
                Graphics.TOP | Graphics.LEFT);
        g.drawString(duration > 0 ? Text.time(duration * 1000L) : "--:--",
                width - 14, barY + 5, Graphics.TOP | Graphics.RIGHT);

        drawControls(g, width);
    }

    private void drawCoverPlaceholder(Graphics g, int x, int y, int w, int h)
    {
        g.setColor(theme.surfaceRaised);
        g.fillRoundRect(x, y, w, h, 8, 8);
        g.setColor(0x241013);
        g.fillRect(x, y + 18, w, 18);
        g.fillRect(x, y + h - 30, w, 12);
        g.setColor(theme.accentSoft);
        g.fillArc(x + w / 2 - 26, y + h / 2 - 26, 52, 52, 0, 360);
        UiChrome.music(g, x + w / 2, y + h / 2, 26, theme.accent);
        g.setColor(theme.border);
        g.drawRoundRect(x, y, w - 1, h - 1, 8, 8);
    }

    private void drawCoverLoading(Graphics g, int x, int y, int w, int h)
    {
        g.setColor(0x99000000);
        g.fillRoundRect(x, y, w, h, 8, 8);
        UiChrome.spinner(g, theme, x + w / 2, y + h / 2, 8, frame);
    }

    private void drawEqualizer(Graphics g, int x, int y)
    {
        g.setColor(0xCC000000);
        g.fillRoundRect(x - 5, y - 4, 34, 25, 5, 5);
        for (int i = 0; i < 4; i++)
        {
            int h = 4 + Math.abs((frame * 3 + i * 7) % 14);
            g.setColor(i % 2 == 0 ? theme.accent : 0xFFFFFF);
            g.fillRect(x + i * 6, y + 16 - h, 3, h);
        }
    }

    private void drawControls(Graphics g, int width)
    {
        int cy = 266;
        int[] centers = { 45, 95, 145, 195 };
        int state = app.audio.getState();
        for (int i = 0; i < 4; i++)
        {
            int r = i == 1 ? 22 : 18;
            g.setColor(i == 1 ? theme.accent : theme.surfaceRaised);
            g.fillArc(centers[i] - r, cy - r, r * 2, r * 2, 0, 360);
            if (i != 1)
            {
                g.setColor(theme.border);
                g.drawArc(centers[i] - r, cy - r, r * 2, r * 2, 0, 360);
            }
        }
        UiChrome.prev(g, centers[0], cy, 14, theme.text);
        if (state == AudioEngine.PLAYING)
        {
            UiChrome.pause(g, centers[1], cy, 16, 0xFFFFFF);
        }
        else
        {
            UiChrome.play(g, centers[1] + 1, cy, 17, 0xFFFFFF);
        }
        UiChrome.stop(g, centers[2], cy, 15, theme.text);
        UiChrome.next(g, centers[3], cy, 14, theme.text);
    }

    protected boolean needsAnimation()
    {
        if (app.audioPreparing() || app.audioProcessing()
                || app.audio.getState() == AudioEngine.LOADING)
        {
            return true;
        }
        if (app.audio.getState() == AudioEngine.PLAYING)
        {
            return frame % 4 == 0;
        }
        return false;
    }

    protected void onSelect()
    {
        app.toggleAudio();
    }

    protected void onPrimary()
    {
        int state = app.audio.getState();
        if (state == AudioEngine.ERROR
                || (state == AudioEngine.IDLE && !app.audioPreparing()
                    && !app.audioProcessing()))
        {
            app.retryAudio();
        }
        else
        {
            app.toggleAudio();
        }
    }

    protected void onLeft()
    {
        app.previousTrack();
    }

    protected void onRight()
    {
        app.nextTrack(true);
    }

    protected void onUp()
    {
        app.volumeUp();
        showToast("Volume " + app.settings.volume + "%");
    }

    protected void onDown()
    {
        app.volumeDown();
        showToast("Volume " + app.settings.volume + "%");
    }

    protected void onBack()
    {
        app.back();
    }

    protected String footerRight()
    {
        int state = app.audio.getState();
        if (app.audioProcessing() || app.audioPreparing()
                || state == AudioEngine.LOADING)
        {
            return "Loading";
        }
        if (state == AudioEngine.ERROR) { return "Retry"; }
        return state == AudioEngine.PLAYING ? "Pause" : "Play";
    }
}
