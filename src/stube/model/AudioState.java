package stube.model;

/** Result of asking S60Tube's /audio/<id> page for the MP3 stream. */
public final class AudioState
{
    public static final int UNAVAILABLE = 0;
    public static final int PROCESSING = 1;
    public static final int READY = 2;

    public int status = UNAVAILABLE;
    public int progress = -1;
    public String url;
    public String quality;
    public String mime;
    public String title;
    public String message;

    public boolean isReady() { return status == READY; }
    public boolean isProcessing() { return status == PROCESSING; }
}
