package stube.ui;

import java.util.Vector;

import javax.microedition.lcdui.Graphics;

import stube.app.StubeMidlet;
import stube.media.AudioEngine;
import stube.model.SearchPage;
import stube.model.Video;
import stube.net.ThumbnailLoader;
import stube.util.Text;

/** A compact result list: cover, two title lines and the channel. */
public final class ResultsScreen extends BaseScreen implements ThumbnailLoader.Listener
{
    private static final int ROW_HEIGHT = 74;
    private static final int LIST_TOP = 44;

    private final String query;
    private final Vector videos = new Vector();
    private volatile String nextUrl;
    private volatile String error;
    private volatile boolean loading;
    private volatile boolean loadingMore;
    private boolean advanceAfterLoad;
    private int selection;
    private int scroll;
    private int targetScroll;
    private int loadGeneration;

    public ResultsScreen(final StubeMidlet app, final String query)
    {
        super(app);
        this.query = query;
        setMenu(new MenuItem[] {
            new MenuItem("Retry search", "Try connecting again", new Action()
            {
                public void run() { search(); }
            }, true),
            new MenuItem("Play audio", "Use the built-in player", new Action()
            {
                public void run()
                {
                    if (videos.size() > 0) { app.startAudio(videos, selection); }
                }
            }, true),
            new MenuItem("Video options", "MP4, 3GP or RTSP", new Action()
            {
                public void run() { openSelected(); }
            }, true),
            new MenuItem("Now playing", "Open the audio player", new Action()
            {
                public void run() { app.openAudioPlayer(); }
            }, app.hasAudio()),
            new MenuItem("New search", "Back to the search page", new Action()
            {
                public void run() { app.goHome(); }
            }, true)
        });
    }

    public void search()
    {
        loading = true;
        loadingMore = false;
        error = null;
        advanceAfterLoad = false;
        videos.removeAllElements();
        nextUrl = null;
        selection = 0;
        scroll = 0;
        targetScroll = 0;
        final int generation = ++loadGeneration;
        repaint();
        new Thread(new Runnable()
        {
            public void run() { load(false, generation); }
        }, "stube-search").start();
        startTimeoutWatchdog(generation);
    }

    private void startTimeoutWatchdog(final int generation)
    {
        new Thread(new Runnable()
        {
            public void run()
            {
                try { Thread.sleep(20000); } catch (InterruptedException ignored) { return; }
                synchronized (ResultsScreen.this)
                {
                    if (generation != loadGeneration || (!loading && !loadingMore)) { return; }
                    loadGeneration++;
                    loading = false;
                    loadingMore = false;
                    if (videos.size() == 0)
                    {
                        error = "Request timed out. Check connection or server.";
                    }
                    else
                    {
                        showToast("Request timed out");
                    }
                }
                repaint();
            }
        }, "stube-search-timeout").start();
    }

    private void loadMore()
    {
        if (loading || loadingMore || nextUrl == null) { return; }
        loadingMore = true;
        final int generation = ++loadGeneration;
        repaint();
        new Thread(new Runnable()
        {
            public void run() { load(true, generation); }
        }, "stube-search-more").start();
    }

    private void load(boolean more, int generation)
    {
        SearchPage page = null;
        String failure = null;
        try
        {
            page = more ? app.api.searchNext(nextUrl) : app.api.search(query);
        }
        catch (Throwable error)
        {
            String name = error.getClass().getName();
            int dot = name.lastIndexOf('.');
            if (dot >= 0) { name = name.substring(dot + 1); }
            String msg = error.getMessage();
            failure = (msg == null || msg.length() == 0) ? name : (name + ": " + msg);
        }
        synchronized (this)
        {
            if (generation != loadGeneration) { return; }
            loading = false;
            loadingMore = false;
            if (page == null)
            {
                if (videos.size() == 0)
                {
                    error = failure == null ? "Connection failed" : failure;
                }
                else
                {
                    showToast("Could not load more results");
                }
                repaint();
                return;
            }
            if (!more) { videos.removeAllElements(); }
            int before = videos.size();
            for (int i = 0; i < page.videos.size(); i++)
            {
                Video video = (Video) page.videos.elementAt(i);
                if (!contains(video.id)) { videos.addElement(video); }
            }
            nextUrl = page.nextUrl;
            if (advanceAfterLoad && videos.size() > before)
            {
                selection = Math.min(selection + 1, videos.size() - 1);
            }
            advanceAfterLoad = false;
            ensureVisible();
            requestVisible();
            repaint();
        }
    }

    private boolean contains(String id)
    {
        for (int i = 0; i < videos.size(); i++)
        {
            if (((Video) videos.elementAt(i)).id.equals(id)) { return true; }
        }
        return false;
    }

    // ---------------------------------------------------------------- drawing

    protected void paintBody(Graphics g, int top, int bottom)
    {
        int width = getWidth();
        UiChrome.header(g, theme, fonts, width,
                loading ? "Searching..." : "Results", query, true);

        if (loading)
        {
            paintLoading(g, width);
            return;
        }
        if (error != null && videos.size() == 0)
        {
            paintError(g, width);
            return;
        }
        if (videos.size() == 0)
        {
            g.setFont(fonts.bold);
            g.setColor(theme.text);
            g.drawString("No results", width / 2, 120,
                    Graphics.TOP | Graphics.HCENTER);
            g.setFont(fonts.small);
            g.setColor(theme.secondary);
            g.drawString("Try different words.", width / 2, 142,
                    Graphics.TOP | Graphics.HCENTER);
            return;
        }

        int listBottom = bodyBottom() - (app.hasAudio() ? 38 : 4);
        g.setClip(0, LIST_TOP, width, Math.max(0, listBottom - LIST_TOP));
        for (int i = 0; i < videos.size(); i++)
        {
            int y = LIST_TOP + i * ROW_HEIGHT - scroll;
            if (y + ROW_HEIGHT < LIST_TOP || y > listBottom) { continue; }
            drawRow(g, width, i, y);
        }
        g.setClip(0, 0, width, getHeight());
        requestVisible();
        paintScrollBar(g, width, listBottom);

        if (loadingMore)
        {
            UiChrome.indeterminate(g, theme, 12, listBottom - 4, width - 24, 3, frame);
        }
        if (app.hasAudio()) { drawMiniPlayer(g, width); }
    }

    private void paintLoading(Graphics g, int width)
    {
        int cy = (UiChrome.HEADER_HEIGHT + bodyBottom()) / 2 - 12;
        UiChrome.spinner(g, theme, width / 2, cy, 10, frame);
        g.setFont(fonts.small);
        g.setColor(theme.secondary);
        g.drawString("Searching...", width / 2, cy + 18,
                Graphics.TOP | Graphics.HCENTER);
    }

    private void paintError(Graphics g, int width)
    {
        int cx = width / 2;
        g.setFont(fonts.bold);
        g.setColor(theme.text);
        g.drawString("Connection failed", cx, 88, Graphics.TOP | Graphics.HCENTER);

        g.setFont(fonts.small);
        g.setColor(theme.secondary);
        String detail;
        if (error != null && error.indexOf("136") >= 0)
        {
            detail = "No active connection (error 136). Connect to Wi-Fi or select an Access Point in phone settings.";
        }
        else if (error != null && error.length() > 0)
        {
            detail = error;
        }
        else
        {
            detail = "Check the app's access point and network permission in the phone settings.";
        }
        String[] lines = Text.wrap(fonts.small, detail, width - 36, 4);
        for (int i = 0; i < lines.length; i++)
        {
            g.drawString(lines[i], cx, 112 + i * 14,
                    Graphics.TOP | Graphics.HCENTER);
        }
        g.setColor(theme.muted);
        g.drawString("Menu -> Retry search", cx, 184,
                Graphics.TOP | Graphics.HCENTER);
    }

    private void drawRow(Graphics g, int width, int index, int y)
    {
        Video video = (Video) videos.elementAt(index);
        boolean selected = index == selection;
        if (selected)
        {
            g.setColor(theme.selection);
            g.fillRect(0, y, width - 3, ROW_HEIGHT);
            g.setColor(theme.accent);
            g.fillRect(0, y, 2, ROW_HEIGHT);
        }
        g.setColor(theme.border);
        g.fillRect(8, y + ROW_HEIGHT - 1, width - 16, 1);

        int thumbX = 8;
        int thumbY = y + (ROW_HEIGHT - ThumbnailLoader.THUMB_H) / 2;
        g.setColor(theme.surfaceRaised);
        g.fillRect(thumbX, thumbY, ThumbnailLoader.THUMB_W, ThumbnailLoader.THUMB_H);
        javax.microedition.lcdui.Image image = app.thumbs.get(video);
        if (image != null)
        {
            g.drawImage(image, thumbX, thumbY, Graphics.TOP | Graphics.LEFT);
        }
        else
        {
            UiChrome.placeholderThumb(g, theme, fonts, thumbX, thumbY,
                    ThumbnailLoader.THUMB_W, ThumbnailLoader.THUMB_H, video.title);
        }
        g.setColor(theme.border);
        g.drawRect(thumbX, thumbY, ThumbnailLoader.THUMB_W - 1, ThumbnailLoader.THUMB_H - 1);
        if (video.duration.length() > 0)
        {
            g.setFont(fonts.small);
            int dw = fonts.small.stringWidth(video.duration) + 4;
            g.setColor(0xCC000000);
            g.fillRect(thumbX + ThumbnailLoader.THUMB_W - dw - 2,
                    thumbY + ThumbnailLoader.THUMB_H - 14, dw, 12);
            g.setColor(0xFFFFFF);
            g.drawString(video.duration, thumbX + ThumbnailLoader.THUMB_W - dw / 2 - 2,
                    thumbY + ThumbnailLoader.THUMB_H - 13, Graphics.TOP | Graphics.HCENTER);
        }

        int textX = thumbX + ThumbnailLoader.THUMB_W + 8;
        int textW = width - 10 - textX;
        g.setFont(fonts.bold);
        g.setColor(theme.text);
        String[] title = Text.wrap(fonts.bold, video.title, textW, 2);
        g.drawString(title[0], textX, y + 9, Graphics.TOP | Graphics.LEFT);
        g.drawString(title[1], textX, y + 9 + fonts.bold.getHeight(),
                Graphics.TOP | Graphics.LEFT);

        g.setFont(fonts.small);
        g.setColor(theme.secondary);
        String channel = video.channel.length() > 0 ? video.channel : "S60Tube";
        g.drawString(Text.ellipsize(fonts.small, channel, textW),
                textX, y + 46, Graphics.TOP | Graphics.LEFT);
    }

    private void paintScrollBar(Graphics g, int width, int listBottom)
    {
        int visible = listBottom - LIST_TOP;
        int content = videos.size() * ROW_HEIGHT;
        if (content <= visible) { return; }
        int trackX = width - 3;
        g.setColor(theme.border);
        g.fillRect(trackX, LIST_TOP, 2, visible);
        int thumbHeight = Math.max(12, visible * visible / content);
        int maxScroll = content - visible;
        int position = targetScroll * (visible - thumbHeight) / Math.max(1, maxScroll);
        g.setColor(theme.accent);
        g.fillRect(trackX, LIST_TOP + position, 2, thumbHeight);
    }

    private void drawMiniPlayer(Graphics g, int width)
    {
        Video video = app.currentTrack();
        if (video == null) { return; }
        int y = bodyBottom() - 32;
        g.setColor(theme.surfaceRaised);
        g.fillRect(0, y, width, 32);
        g.setColor(theme.border);
        g.fillRect(0, y, width, 1);
        UiChrome.music(g, 14, y + 16, 13, theme.accent);
        g.setFont(fonts.smallBold);
        g.setColor(theme.text);
        g.drawString(Text.ellipsize(fonts.smallBold, video.title, width - 82),
                32, y + 3, Graphics.TOP | Graphics.LEFT);
        g.setFont(fonts.small);
        g.setColor(theme.secondary);
        String status = app.audioStatus();
        if (status.length() == 0) { status = "Playing"; }
        g.drawString(Text.ellipsize(fonts.small, status, width - 82),
                32, y + 16, Graphics.TOP | Graphics.LEFT);
        if (app.audio.getState() == AudioEngine.PLAYING)
        {
            UiChrome.pause(g, width - 22, y + 15, 9, theme.text);
        }
        else
        {
            UiChrome.play(g, width - 21, y + 15, 10, theme.text);
        }
    }

    private void requestVisible()
    {
        int bottom = bodyBottom() - (app.hasAudio() ? 38 : 4);
        int first = Math.max(0, (scroll - ROW_HEIGHT) / ROW_HEIGHT);
        int last = Math.min(videos.size() - 1, (scroll + bottom - LIST_TOP) / ROW_HEIGHT + 1);
        for (int i = first; i <= last; i++)
        {
            if (i >= 0 && i < videos.size())
            {
                app.thumbs.request((Video) videos.elementAt(i));
            }
        }
    }

    private void ensureVisible()
    {
        int bottom = bodyBottom() - (app.hasAudio() ? 38 : 4);
        int visible = bottom - LIST_TOP;
        int rowTop = selection * ROW_HEIGHT;
        if (rowTop < targetScroll)
        {
            targetScroll = rowTop;
        }
        else if (rowTop + ROW_HEIGHT > targetScroll + visible)
        {
            targetScroll = rowTop + ROW_HEIGHT - visible;
        }
        int max = Math.max(0, videos.size() * ROW_HEIGHT - visible);
        if (targetScroll > max) { targetScroll = max; }
        if (targetScroll < 0) { targetScroll = 0; }
    }

    // ------------------------------------------------------------- behaviour

    protected void onShow()
    {
        app.thumbs.setListener(this);
        requestVisible();
        repaint();
    }

    protected void onHide()
    {
        app.thumbs.setListener(null);
    }

    public void thumbnailLoaded(Video video)
    {
        repaint();
    }

    protected boolean needsAnimation()
    {
        boolean moving = scroll != targetScroll;
        if (moving)
        {
            int delta = targetScroll - scroll;
            int step = Math.max(5, Math.abs(delta) / 3);
            if (Math.abs(delta) <= step) { scroll = targetScroll; }
            else { scroll += delta > 0 ? step : -step; }
        }
        return loading || loadingMore || moving || app.audioPreparing()
                || app.audioProcessing();
    }

    protected void onSelect()
    {
        if (error != null && videos.size() == 0)
        {
            search();
            return;
        }
        openSelected();
    }

    private void openSelected()
    {
        if (videos.size() == 0) { return; }
        Video video = (Video) videos.elementAt(selection);
        app.openVideoMenu(video, videos, selection);
    }

    protected void onPrimary()
    {
        if (error != null && videos.size() == 0)
        {
            search();
        }
        else
        {
            openSelected();
        }
    }

    protected void onUp()
    {
        if (selection > 0)
        {
            selection--;
            ensureVisible();
            requestVisible();
            repaint();
        }
    }

    protected void onDown()
    {
        if (selection + 1 < videos.size())
        {
            selection++;
            ensureVisible();
            requestVisible();
            repaint();
        }
        else if (nextUrl != null && !loadingMore)
        {
            advanceAfterLoad = true;
            loadMore();
        }
    }

    protected void onBack()
    {
        app.back();
    }

    protected String footerRight()
    {
        return error != null && videos.size() == 0 ? "Retry" : "Open";
    }
}
