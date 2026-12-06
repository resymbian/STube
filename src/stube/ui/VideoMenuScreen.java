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
    private volatile int focus = 0;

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
                    if (found != null && !found.isReady())
                    {
                        focus = 0;
                    }
                    else if (app.settings.prefer3gp && links.has3gp() && focus == 1)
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
        UiChrome.header(g, theme, fonts, width, "Play",
                video.channel.length() > 0 ? video.channel : "S60Tube", true);

        int cardY = 42;
        int cardH = 64;
        g.setColor(theme.surface);
        g.fillRect(0, cardY, width, cardH);
        g.setColor(theme.border);
        g.fillRect(0, cardY + cardH - 1, width, 1);

        Image image = app.thumbs.get(video);
        int thumbX = 8;
        int thumbY = cardY + 5;
        if (image != null)
        {
            g.drawImage(image, thumbX, thumbY, Graphics.TOP | Graphics.LEFT);
        }
        else
        {
            UiChrome.placeholderThumb(g, theme, fonts, thumbX, thumbY, 96, 54,
                    video.title);
        }
        g.setColor(theme.border);
        g.drawRect(thumbX, thumbY, 95, 53);

        int textX = thumbX + 96 + 8;
        int textW = width - 8 - textX;
        g.setFont(fonts.bold);
        g.setColor(theme.text);
        String[] title = Text.wrap(fonts.bold, video.title, textW, 2);
        g.drawString(title[0], textX, cardY + 8, Graphics.TOP | Graphics.LEFT);
        g.drawString(title[1], textX, cardY + 8 + fonts.bold.getHeight(),
                Graphics.TOP | Graphics.LEFT);
        if (video.duration.length() > 0)
        {
            g.setFont(fonts.small);
            g.setColor(theme.muted);
            g.drawString(video.duration, textX, cardY + 44, Graphics.TOP | Graphics.LEFT);
        }

        if (resolving)
        {
            UiChrome.spinner(g, theme, width - 16, 21, 5, frame);
        }

        int y = cardY + cardH;
        int rowH = 38;
        drawOption(g, 0, y, width, rowH, "Music", "Built-in player", true);
        String mp4Hint;
        if (links == null || links.availability == VideoLinks.UNKNOWN)
        {
            mp4Hint = "RealPlayer";
        }
        else if (links.isProcessing())
        {
            mp4Hint = "Preparing...";
        }
        else if (!links.isReady())
        {
            mp4Hint = "Unavailable";
        }
        else
        {
            mp4Hint = links.quality != null && links.quality.length() > 0
                    ? links.quality : "RealPlayer";
        }

        drawOption(g, 1, y + rowH, width, rowH, "MP4 Video", mp4Hint,
                links == null || links.isReady());
        drawOption(g, 2, y + rowH * 2, width, rowH, "3GP Video",
                links != null && links.has3gp() ? "RealPlayer" : "Unavailable",
                links != null && links.has3gp());
        drawOption(g, 3, y + rowH * 3, width, rowH, "RTSP Stream",
                links != null && links.hasRtsp() ? "RealPlayer" : "Unavailable",
                links != null && links.hasRtsp());
    }

    private void drawOption(Graphics g, int which, int y, int width, int h,
                            String label, String hint, boolean enabled)
    {
        boolean selected = focus == which;
        if (selected)
        {
            g.setColor(theme.selection);
            g.fillRect(0, y, width, h);
            g.setColor(theme.accent);
            g.fillRect(0, y, 2, h);
        }
        g.setColor(theme.border);
        g.fillRect(8, y + h - 1, width - 16, 1);

        g.setFont(selected ? fonts.bold : fonts.body);
        g.setColor(enabled ? theme.text : theme.muted);
        g.drawString(label, 12, y + (h - fonts.body.getHeight()) / 2,
                Graphics.TOP | Graphics.LEFT);

        g.setFont(fonts.small);
        g.setColor(enabled ? (selected ? theme.accent : theme.secondary) : theme.muted);
        g.drawString(Text.ellipsize(fonts.small, hint, width / 2),
                width - 12, y + (h - fonts.small.getHeight()) / 2,
                Graphics.TOP | Graphics.RIGHT);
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
