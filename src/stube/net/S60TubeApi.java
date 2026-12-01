package stube.net;

import java.io.IOException;
import java.util.Vector;

import stube.model.AudioState;
import stube.model.SearchPage;
import stube.model.Video;
import stube.model.VideoLinks;
import stube.util.Text;

/**
 * The S60Tube surface used by the app. The site is server-rendered WAP HTML,
 * not JSON, so this class owns both the request and the parsing. Keeping the
 * selectors here means a future site change is one file, and the UI never sees
 * a tag.
 */
public final class S60TubeApi
{
    private static final int HTML_LIMIT = 300 * 1024;
    private static final int AUDIO_LIMIT = 80 * 1024;

    public String baseUrl;

    public S60TubeApi(String baseUrl)
    {
        setBaseUrl(baseUrl);
    }

    public void setBaseUrl(String value)
    {
        String url = Text.trim(value);
        while (url.endsWith("/")) { url = url.substring(0, url.length() - 1); }
        if (url.length() == 0) { url = "http://s60tube.io.vn"; }
        this.baseUrl = url;
    }

    // --------------------------------------------------------------- requests

    public SearchPage search(String query) throws IOException
    {
        String url = baseUrl + "/search?q=" + Http.encode(Text.trim(query));
        return parseSearch(Http.getText(url, HTML_LIMIT), Text.trim(query));
    }

    public SearchPage searchNext(String nextUrl) throws IOException
    {
        String url = Http.absolute(baseUrl, nextUrl);
        SearchPage page = parseSearch(Http.getText(url, HTML_LIMIT), "");
        return page;
    }

    public String videoPageUrl(Video video)
    {
        return baseUrl + "/video/" + video.id;
    }

    public String audioPageUrl(Video video)
    {
        return baseUrl + "/audio/" + video.id;
    }

    /** The direct stream URL. It is the fallback when the detail page is down. */
    public String audioStreamUrl(Video video)
    {
        return baseUrl + "/audioplayback?v=" + video.id;
    }

    public String videoFallbackUrl(Video video)
    {
        return baseUrl + "/videoplayback?v=" + video.id;
    }

    public String thumbnailUrl(Video video)
    {
        // Plain HTTP on purpose: YouTube's HTTPS endpoints need a modern TLS
        // stack that the E51's MIDP implementation does not have.
        return "http://img.youtube.com/vi/" + video.id + "/default.jpg";
    }

    public String coverUrl(Video video)
    {
        return "http://img.youtube.com/vi/" + video.id + "/mqdefault.jpg";
    }

    public VideoLinks resolveVideo(Video video) throws IOException
    {
        String html = Http.getText(videoPageUrl(video), HTML_LIMIT);
        VideoLinks links = parseVideoLinks(video, html);
        if (!links.hasMp4())
        {
            links.mp4 = videoFallbackUrl(video);
        }
        probeVideo(links);
        return links;
    }

    /**
     * Ask the media endpoint whether it is really serving the stream.
     *
     * The detail page lists a playback URL whatever state the media service is
     * in, and a dead one answers with an error page rather than a file. Handing
     * that to RealPlayer opens the player and closes it on the first read, with
     * nothing on screen explaining why, so the URL is checked first.
     */
    private void probeVideo(VideoLinks links)
    {
        links.availability = VideoLinks.UNAVAILABLE;
        links.problem = "";

        String[] candidates = new String[] { links.mp4, links.threeGp };
        int lastCode = -1;

        for (int i = 0; i < candidates.length; i++)
        {
            String url = candidates[i];
            if (url == null || url.length() == 0) { continue; }
            if (!url.toLowerCase().startsWith("http"))
            {
                // RTSP cannot be probed from MIDP; let the player have it.
                links.availability = VideoLinks.READY;
                return;
            }
            int code = -1;
            try { code = Http.status(url); }
            catch (Throwable ignored) { }
            lastCode = code;

            if (code == 200 || code == 206)
            {
                links.availability = VideoLinks.READY;
                links.problem = "";
                return;
            }
            if (code == 202)
            {
                links.availability = VideoLinks.PROCESSING;
                links.problem = "S60Tube is still preparing this video";
                return;
            }
        }

        links.availability = VideoLinks.UNAVAILABLE;
        links.problem = lastCode > 0
                ? "S60Tube is not serving video (HTTP " + lastCode + ")"
                : "S60Tube is not serving this video";
    }

    public AudioState resolveAudio(Video video) throws IOException
    {
        String html = Http.getText(audioPageUrl(video), AUDIO_LIMIT);
        return parseAudio(video, html);
    }

    // ---------------------------------------------------------------- search

    /**
     * Each result block starts with its card padding. The card itself is stable
     * even when the surrounding page changes, which is why the block is used as
     * the unit instead of walking the whole document.
     */
    public SearchPage parseSearch(String html, String query)
    {
        SearchPage page = new SearchPage();
        page.query = query;
        if (html == null || html.length() == 0) { return page; }

        int at = html.indexOf("padding-top:8px");
        if (at >= 0)
        {
            while (at >= 0)
            {
                int next = html.indexOf("padding-top:8px", at + 10);
                String block = html.substring(at, next < 0 ? html.length() : next);
                Video video = parseItem(block);
                if (video != null && !containsVideo(page.videos, video.id))
                {
                    page.videos.addElement(video);
                }
                at = next;
            }
        }
        else
        {
            // Fallback when CSS style changes: walk by href="/video/"
            int vIdx = html.indexOf("href=\"/video/");
            while (vIdx >= 0)
            {
                int nextV = html.indexOf("href=\"/video/", vIdx + 13);
                String block = html.substring(vIdx, nextV < 0 ? html.length() : nextV);
                Video video = parseItem(block);
                if (video != null && !containsVideo(page.videos, video.id))
                {
                    page.videos.addElement(video);
                }
                vIdx = nextV;
            }
        }

        int marker = html.indexOf("action=next");
        if (marker > 0)
        {
            int href = html.lastIndexOf("href=\"", marker);
            if (href >= 0)
            {
                int end = html.indexOf('"', href + 6);
                if (end > href)
                {
                    page.nextUrl = Http.absolute(baseUrl,
                            Html.unescape(html.substring(href + 6, end)));
                }
            }
        }
        return page;
    }

    private static boolean containsVideo(Vector list, String id)
    {
        for (int i = 0; i < list.size(); i++)
        {
            if (((Video) list.elementAt(i)).id.equals(id)) { return true; }
        }
        return false;
    }

    private Video parseItem(String block)
    {
        int href = block.indexOf("href=\"/video/");
        if (href < 0) { return null; }
        int idStart = href + "href=\"/video/".length();
        int idEnd = block.indexOf('"', idStart);
        if (idEnd <= idStart) { return null; }
        String id = block.substring(idStart, idEnd);
        int queryPart = id.indexOf('?');
        if (queryPart >= 0) { id = id.substring(0, queryPart); }
        if (id.length() == 0) { return null; }

        Video video = new Video(id);
        video.thumbnailUrl = thumbnailUrl(video);

        int titleHref = block.indexOf("href=\"/video/", idEnd);
        if (titleHref >= 0)
        {
            int open = block.indexOf('>', titleHref);
            int close = block.indexOf("</a>", open + 1);
            if (open > 0 && close > open)
            {
                video.title = Html.stripTags(block.substring(open + 1, close));
            }
        }
        if (video.title.length() == 0) { video.title = id; }

        int channel = block.indexOf("href=\"/channel/");
        if (channel >= 0)
        {
            int open = block.indexOf('>', channel);
            int close = block.indexOf("</a>", open + 1);
            if (open > 0 && close > open)
            {
                video.channel = Html.stripTags(block.substring(open + 1, close));
            }
        }

        int meta = block.indexOf("color:#666;padding-bottom:2px");
        if (meta >= 0)
        {
            int open = block.indexOf('>', meta);
            int close = block.indexOf("</div>", open + 1);
            if (open > 0 && close > open)
            {
                video.meta = Html.stripTags(block.substring(open + 1, close));
            }
        }

        int duration = block.indexOf("#212529");
        if (duration >= 0)
        {
            int open = block.indexOf('>', duration);
            int close = block.indexOf("</span>", open + 1);
            if (open > 0 && close > open)
            {
                video.duration = Html.stripTags(block.substring(open + 1, close));
            }
        }
        return video;
    }

    // ----------------------------------------------------------------- video

    public VideoLinks parseVideoLinks(Video video, String html)
    {
        VideoLinks links = new VideoLinks();
        links.quality = labelText(html, "Quality:");
        links.mime = labelText(html, "MIME:");

        Vector urls = Html.urls(html);
        for (int i = 0; i < urls.size(); i++)
        {
            String url = (String) urls.elementAt(i);
            String low = url.toLowerCase();
            if (low.startsWith("rtsp://"))
            {
                if (links.rtsp == null) { links.rtsp = url; }
                else if (!links.alternatives.contains(url)) { links.alternatives.addElement(url); }
            }
            else if (low.indexOf("audioplayback") >= 0)
            {
                if (links.audio == null
                        || (isWatchLink(links.audio) && !isWatchLink(url)))
                {
                    links.audio = url;
                }
            }
            else if (low.indexOf(".3gp") >= 0 || low.indexOf("format=3gp") >= 0
                    || low.indexOf("3gp-low") >= 0 || "3gp".equals(low))
            {
                if (links.threeGp == null) { links.threeGp = url; }
            }
            else if (low.indexOf("videoplayback") >= 0 || low.indexOf(".mp4") >= 0)
            {
                // The page puts the "watch online" link first. It returns a
                // text/plain redirect, not the stream, so the direct URL (the
                // one in the input field) must win.
                if (links.mp4 == null
                        || (isWatchLink(links.mp4) && !isWatchLink(url)))
                {
                    links.mp4 = url;
                }
                else if (!links.alternatives.contains(url))
                {
                    links.alternatives.addElement(url);
                }
            }
        }
        return links;
    }

    // ----------------------------------------------------------------- audio

    public AudioState parseAudio(Video video, String html)
    {
        AudioState state = new AudioState();
        state.title = labelText(html, "Title:");
        state.quality = labelText(html, "Quality:");
        state.mime = labelText(html, "MIME:");

        Vector urls = Html.urls(html);
        for (int i = 0; i < urls.size(); i++)
        {
            String url = (String) urls.elementAt(i);
            if (url.toLowerCase().indexOf("audioplayback") >= 0)
            {
                if (state.url == null
                        || (isWatchLink(state.url) && !isWatchLink(url)))
                {
                    state.url = url;
                }
            }
        }

        boolean processing = Text.containsIgnoreCase(html, "processing")
                || Text.containsIgnoreCase(html, "procesando");

        // The page's status lags behind the stream service: it keeps saying
        // "processing 0%" long after /audioplayback started returning audio.
        // Ask the endpoint itself before believing the page, otherwise the app
        // sits on "preparing the audio" while the track is playable.
        if (state.url == null)
        {
            int code = -1;
            try { code = Http.status(audioStreamUrl(video)); }
            catch (Throwable ignored) { }

            if (code == 200 || code == 206)
            {
                state.url = audioStreamUrl(video);
            }
            else if (code == 202 || processing)
            {
                state.status = AudioState.PROCESSING;
                state.progress = progress(html);
                state.message = "S60Tube is preparing the audio";
                return state;
            }
        }
        if (state.url != null)
        {
            state.status = AudioState.READY;
            state.message = "";
            return state;
        }
        state.status = AudioState.UNAVAILABLE;
        state.message = "Audio not available";
        return state;
    }

    private static boolean isWatchLink(String url)
    {
        return url != null && url.indexOf("watch=1") >= 0;
    }

    private int progress(String html)
    {
        int at = html.indexOf("Progress:");
        if (at < 0) { return -1; }
        int pct = html.indexOf('%', at);
        if (pct < 0) { return -1; }
        int start = pct - 1;
        while (start > at && html.charAt(start) >= '0' && html.charAt(start) <= '9') { start--; }
        if (start == pct - 1) { return -1; }
        try { return Integer.parseInt(html.substring(start + 1, pct)); }
        catch (NumberFormatException e) { return -1; }
    }

    /**
     * Visible value after a label such as "Quality:" on the detail pages.
     * S60Tube renders the value in the following span or bold-free text node.
     */
    private String labelText(String html, String label)
    {
        int at = html.indexOf(label);
        if (at < 0) { return ""; }
        int close = html.indexOf("</b>", at);
        if (close >= 0 && close - at < 40)
        {
            int from = close + 4;
            int end = html.indexOf('<', from);
            if (end > from)
            {
                String value = Html.stripTags(html.substring(from, end));
                if (value.length() > 0) { return value; }
            }
        }
        int span = html.indexOf("<span", at);
        if (span >= 0)
        {
            int open = html.indexOf('>', span);
            int end = html.indexOf("</span>", open + 1);
            if (open > 0 && end > open)
            {
                return Html.stripTags(html.substring(open + 1, end));
            }
        }
        return "";
    }
}
