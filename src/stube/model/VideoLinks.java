package stube.model;

import java.util.Vector;

/** The playback links S60Tube returned for one video. */
public final class VideoLinks
{
    public String mp4;
    public String threeGp;
    public String rtsp;
    public String audio;
    public String quality;
    public String mime;

    /** Alternative links found on the page, kept for future providers. */
    public final Vector alternatives = new Vector();

    public boolean hasMp4() { return mp4 != null && mp4.length() > 0; }
    public boolean has3gp() { return threeGp != null && threeGp.length() > 0; }
    public boolean hasRtsp() { return rtsp != null && rtsp.length() > 0; }

    public String best()
    {
        if (hasRtsp()) { return rtsp; }
        if (has3gp()) { return threeGp; }
        if (hasMp4()) { return mp4; }
        return null;
    }

    public String description()
    {
        if (hasMp4())
        {
            String q = quality != null && quality.length() > 0 ? quality : "MP4";
            return "MP4 " + q;
        }
        return "MP4";
    }
}
