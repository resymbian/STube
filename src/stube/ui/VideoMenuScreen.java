package stube.ui;

import java.util.Vector;

import javax.microedition.lcdui.Graphics;
import javax.microedition.lcdui.Image;

import stube.app.StubeMidlet;
import stube.model.Video;
import stube.model.VideoLinks;
import stube.util.Text;

/** A single, quiet sheet with the four playback choices. */
public final class VideoMenuScreen extends BaseScreen
{
    private final Video video;
    private final Vector list;
    private final int index;
    private volatile VideoLinks links;
    private volatile boolean resolving;
    private volatile boolean resolvedOnce;
    private volatile int focus = 1;

    public VideoMenuScreen(final StubeMidlet app, final Video video,
                           final Vector list, final int index)
    {
        super(app);
        this.video = video;
        this.list = list;
        this.index = index;
        this.links = new VideoLinks();
        this.links.mp4 = app.api.videoFallbackUrl(video);
    }

    protected void onShow()
    {
        app.thumbs.setListener(null);
        app.thumbs.request(video);
        if (!resolving && !resolvedOnce) { resolve(); }
    }

    private void resolve()
    {
        resolving = true;
        repaint();
        new Thread(new Runnable()
        {
            public void run()
            {
                VideoLinks found = null;
                try { found = app.api.resolveVideo(video); }
                catch (Throwable ignored) { }
                synchronized (VideoMenuScreen.this)
                {
                    resolving = false;
                    resolvedOnce = true;
                    if (found != null) { links = found; }
                    else
                    {
                        VideoLinks fallback = new VideoLinks();
                        fallback.mp4 = app.api.videoFallbackUrl(video);
                        fallback.availability = VideoLinks.UNAVAILABLE;
                        fallback.problem = "Could not read S60Tube's video page";
                        links = fallback;
                    }
                    if (app.settings.prefer3gp && links.has3gp() && focus == 1)
                    {
                        focus = 2;
                    }
                }
                repaint();
            }
        }, "stube-links").start();
    }

    protected void paintBody(Graphics g, int top, int bottom)
    {
        int width = getWidth();
        UiChrome.header(g, theme, fonts, width, "Play", "Choose a player", true);

        int cardX = 8;
        int cardY = 46;
        int cardW = width - 16;
        int cardH = 62;
        UiChrome.card(g, theme, cardX, cardY, cardW, cardH, 8,
                theme.surface, theme.border);
        Image image = app.thumbs.get(video);
        int thumbX = cardX + 6;
        int thumbY = cardY + 4;
        if (image != null)
        {
            g.drawImage(image, thumbX, thumbY, Graphics.TOP | Graphics.LEFT);
        }
        else
        {
            UiChrome.placeholderThumb(g, theme, fonts, thumbX, thumbY, 96, 54,
                    video.title);
        }
        int textX = thumbX + 96 + 8;
        int textW = cardX + cardW - 8 - textX;
        g.setFont(fonts.bold);
        g.setColor(theme.text);
        String[] title = Text.wrap(fonts.bold, video.title, textW, 2);
        g.drawString(title[0], textX, cardY + 7, Graphics.TOP | Graphics.LEFT);
        g.drawString(title[1], textX, cardY + 7 + fonts.bold.getHeight(),
                Graphics.TOP | Graphics.LEFT);
        g.setFont(fonts.small);
        g.setColor(theme.secondary);
        String channel = video.channel.length() > 0 ? video.channel : "S60Tube";
        g.drawString(Text.ellipsize(fonts.small, channel, textW),
                textX, cardY + 44, Graphics.TOP | Graphics.LEFT);

        g.setFont(fonts.smallBold);
        g.setColor(theme.muted);
        g.drawString("OUTPUT", 10, 114, Graphics.TOP | Graphics.LEFT);
        if (resolving)
        {
            UiChrome.spinner(g, theme, width - 18, 119, 6, frame);
        }

        int y = 130;
        int rowH = 36;
        drawOption(g, 0, 8, y, width - 16, rowH, "Music", "Built-in player",
                true, true);
        String mp4Hint;
        if (links == null || links.availability == VideoLinks.UNKNOWN)
        {
            mp4Hint = "RealPlayer";
        }
        else if (links.isProcessing())
        {
            mp4Hint = "S60Tube is still preparing it";
        }
        else if (!links.isReady())
        {
            mp4Hint = "Server is not serving it";
        }
        else
        {
            mp4Hint = links.quality != null && links.quality.length() > 0
                    ? links.quality + " \u00b7 RealPlayer" : "RealPlayer";
        }

        drawOption(g, 1, 8, y + rowH + 4, width - 16, rowH, "MP4", mp4Hint,
                links == null || links.isReady(), false);
        drawOption(g, 2, 8, y + (rowH + 4) * 2, width - 16, rowH, "3GP",
                links != null && links.has3gp() ? "Lightweight" : "Not available",
                links != null && links.has3gp(), false);
        drawOption(g, 3, 8, y + (rowH + 4) * 3, width - 16, rowH, "RTSP",
                links != null && links.hasRtsp() ? "Live stream" : "Not available",
                links != null && links.hasRtsp(), false);
    }

    private void drawOption(Graphics g, int which, int x, int y, int w, int h,
                            String label, String hint, boolean enabled,
                            boolean accentIcon)
    {
        boolean selected = focus == which;
        UiChrome.card(g, theme, x, y, w, h, 8,
                selected ? theme.selection : theme.surface,
                selected ? theme.accent : theme.border);
        if (selected)
        {
            g.setColor(theme.accent);
            g.fillRoundRect(x, y + 8, 3, h - 16, 3, 3);
        }
        int cx = x + 21;
        int cy = y + h / 2;
        g.setColor(enabled ? (accentIcon ? theme.accentSoft : theme.surfaceRaised)
                : theme.surfaceRaised);
        g.fillArc(cx - 13, cy - 13, 26, 26, 0, 360);
        int color = enabled ? (accentIcon ? theme.accent : theme.text) : theme.muted;
        if (which == 0)
        {
            UiChrome.music(g, cx, cy, 14, color);
        }
        else if (which == 1)
        {
            UiChrome.video(g, cx, cy, 15, color);
        }
        else if (which == 2)
        {
            g.setFont(fonts.smallBold);
            g.setColor(color);
            g.drawString("3G", cx, cy - 5, Graphics.TOP | Graphics.HCENTER);
        }
        else
        {
            g.setColor(color);
            g.drawArc(cx - 9, cy - 4, 10, 10, 300, 120);
            g.drawArc(cx - 9, cy - 9, 18, 18, 300, 120);
            g.fillArc(cx + 5, cy - 2, 4, 4, 0, 360);
        }

        g.setFont(fonts.smallBold);
        g.setColor(enabled ? theme.text : theme.muted);
        g.drawString(label, x + 40, y + 5, Graphics.TOP | Graphics.LEFT);
        g.setFont(fonts.small);
        g.setColor(enabled ? theme.secondary : theme.muted);
        g.drawString(Text.ellipsize(fonts.small, hint, w - 48),
                x + 40, y + 20, Graphics.TOP | Graphics.LEFT);
    }

    protected boolean needsAnimation()
    {
        return resolving;
    }

    protected void onSelect()
    {
        choose(focus);
    }

    protected void onPrimary()
    {
        choose(focus);
    }

    private void choose(int which)
    {
        if (which == 0)
        {
            Video current = app.currentTrack();
            if (current != null && current.id.equals(video.id) && app.isLoadedFor(video))
            {
                app.openAudioPlayer();
            }
            else
            {
                app.startAudio(list, index);
            }
            return;
        }
        if (resolving)
        {
            showToast("Checking links...");
            return;
        }
        if (which == 1)
        {
            if (links != null && !links.isReady())
            {
                // Nothing to hand to RealPlayer: the media endpoint answered
                // with an error page. Say what it said and ask again, because
                // the service comes back on its own schedule.
                String problem = links.problem;
                if (problem == null || problem.length() == 0)
                {
                    problem = "S60Tube is not serving this video";
                }
                showToast(problem + " \u00b7 retrying");
                // Music comes from a different endpoint and usually keeps
                // working while video does not, so land the selection on it
                // instead of leaving the user on a dead row.
                focus = 0;
                resolvedOnce = false;
                resolve();
                repaint();
                return;
            }
            String url = links != null && links.hasMp4()
                    ? links.mp4 : app.api.videoFallbackUrl(video);
            open(url);
        }
        else if (which == 2)
        {
            if (links != null && links.has3gp()) { open(links.threeGp); }
            else { showToast("3GP is not available"); }
        }
        else if (which == 3)
        {
            if (links != null && links.hasRtsp()) { open(links.rtsp); }
            else { showToast("RTSP is not available"); }
        }
    }

    private void open(String url)
    {
        String problem = app.platformOpen(url);
        if (problem != null) { showToast(problem); }
    }

    protected void onUp()
    {
        focus = (focus + 3) % 4;
        repaint();
    }

    protected void onDown()
    {
        focus = (focus + 1) % 4;
        repaint();
    }

    protected void onLeft()
    {
        if (focus > 0) { focus--; repaint(); }
    }

    protected void onRight()
    {
        if (focus < 3) { focus++; repaint(); }
    }

    protected void onBack()
    {
        app.back();
    }

    protected String footerRight()
    {
        return "Play";
    }
}
