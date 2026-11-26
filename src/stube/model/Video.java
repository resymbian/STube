package stube.model;

/** One search result. Immutable enough to be passed between screens. */
public final class Video
{
    public final String id;
    public String title;
    public String channel;
    public String meta;
    public String duration;
    public String thumbnailUrl;

    public Video(String id)
    {
        this.id = id;
        this.title = "";
        this.channel = "";
        this.meta = "";
        this.duration = "";
        this.thumbnailUrl = "";
    }

    public String pagePath() { return "/video/" + id; }

    public String audioPath() { return "/audio/" + id; }
}
