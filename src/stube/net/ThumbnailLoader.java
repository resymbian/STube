package stube.net;

import java.util.Hashtable;
import java.util.Vector;

import javax.microedition.lcdui.Image;

import stube.model.Video;
import stube.util.ImageUtil;

/**
 * Downloads and decodes cover art away from the UI thread.
 *
 * The E51 has very little heap, so decoded thumbnails are kept in a small LRU
 * and only one JPEG is decoded at a time. The source is YouTube's 120x90
 * default JPEG (about 5 KB) cropped to 16:9 for the list; the player asks for
 * the larger mqdefault only when it is actually on screen.
 */
public final class ThumbnailLoader
{
    public interface Listener
    {
        void thumbnailLoaded(Video video);
    }

    public static final int THUMB_W = 96;
    public static final int THUMB_H = 54;
    public static final int COVER_W = 192;
    public static final int COVER_H = 108;

    private static final int CAPACITY = 8;
    private static final int MAX_BYTES = 80 * 1024;

    private final S60TubeApi api;
    private final String[] ids = new String[CAPACITY];
    private final Image[] images = new Image[CAPACITY];
    private final int[] ages = new int[CAPACITY];
    private int tick;

    private final Vector jobs = new Vector();
    private final Hashtable pending = new Hashtable();
    private final Hashtable failed = new Hashtable();
    private Thread worker;
    private volatile boolean alive = true;
    private boolean destroyed;

    private String coverId;
    private String coverFailed;
    private Image cover;
    private boolean coverLoading;
    private volatile Listener listener;

    private static final int KIND_THUMB = 0;
    private static final int KIND_COVER = 1;

    public ThumbnailLoader(S60TubeApi api)
    {
        this.api = api;
    }

    public void setListener(Listener listener)
    {
        this.listener = listener;
    }

    public synchronized Image get(Video video)
    {
        if (video == null) { return null; }
        for (int i = 0; i < CAPACITY; i++)
        {
            if (ids[i] != null && ids[i].equals(video.id)) { return images[i]; }
        }
        return null;
    }

    public synchronized Image coverFor(Video video)
    {
        if (video == null || coverId == null) { return null; }
        return coverId.equals(video.id) ? cover : null;
    }

    public synchronized boolean isCoverLoading(Video video)
    {
        return video != null && coverLoading && video.id.equals(coverId);
    }

    /** Ask for the list thumbnail; repeated calls while loading are ignored. */
    public void request(Video video)
    {
        if (video == null) { return; }
        synchronized (this)
        {
            if (get(video) != null || pending.containsKey(video.id)
                    || failed.containsKey(video.id)) { return; }
            pending.put(video.id, video);
            jobs.addElement(new Job(video, KIND_THUMB));
            ensureWorker();
            notifyAll();
        }
    }

    /** Ask for the larger player cover. Only one is retained at a time. */
    public void requestCover(Video video)
    {
        if (video == null) { return; }
        synchronized (this)
        {
            if (video.id.equals(coverId)
                    && (cover != null || coverLoading || video.id.equals(coverFailed)))
            {
                return;
            }
            coverId = video.id;
            coverFailed = null;
            cover = null;
            coverLoading = true;
            jobs.insertElementAt(new Job(video, KIND_COVER), 0);
            ensureWorker();
            notifyAll();
        }
    }

    public void clearCover()
    {
        synchronized (this)
        {
            coverId = null;
            coverFailed = null;
            cover = null;
            coverLoading = false;
        }
    }

    public void clearFailures()
    {
        synchronized (this)
        {
            failed.clear();
            coverFailed = null;
        }
    }

    public void destroy()
    {
        synchronized (this)
        {
            destroyed = true;
            alive = false;
            jobs.removeAllElements();
            pending.clear();
            notifyAll();
        }
    }

    private void ensureWorker()
    {
        if (worker == null && !destroyed)
        {
            worker = new Thread(new Runnable()
            {
                public void run() { loop(); }
            }, "stube-thumbs");
            worker.start();
        }
    }

    private void loop()
    {
        while (alive)
        {
            Job job = null;
            synchronized (this)
            {
                if (jobs.size() == 0)
                {
                    try { wait(30000); } catch (InterruptedException e) { }
                    continue;
                }
                job = (Job) jobs.elementAt(0);
                jobs.removeElementAt(0);
            }
            if (job != null) { run(job); }
        }
    }

    private void run(Job job)
    {
        Image image = null;
        try
        {
            String url = job.kind == KIND_COVER
                    ? api.coverUrl(job.video) : api.thumbnailUrl(job.video);
            byte[] bytes = Http.get(url, MAX_BYTES);
            Image source = Image.createImage(bytes, 0, bytes.length);
            if (job.kind == KIND_COVER)
            {
                image = ImageUtil.scale(source, COVER_W, COVER_H);
            }
            else
            {
                image = ImageUtil.scaleThumb(source, THUMB_W, THUMB_H);
            }
            source = null;
            bytes = null;
        }
        catch (Throwable ignored)
        {
            image = null;
        }

        Listener notify = null;
        synchronized (this)
        {
            if (job.kind == KIND_COVER)
            {
                if (job.video.id.equals(coverId))
                {
                    cover = image;
                    coverLoading = false;
                    if (image == null) { coverFailed = job.video.id; }
                }
            }
            else
            {
                pending.remove(job.video.id);
                if (image == null) { failed.put(job.video.id, job.video.id); }
                else { put(job.video.id, image); }
            }
            if (listener != null) { notify = listener; }
        }
        if (notify != null) { notify.thumbnailLoaded(job.video); }
    }

    private void put(String id, Image image)
    {
        int slot = -1;
        for (int i = 0; i < CAPACITY; i++)
        {
            if (ids[i] == null) { slot = i; break; }
        }
        if (slot < 0)
        {
            int oldest = 0;
            for (int i = 1; i < CAPACITY; i++)
            {
                if (ages[i] < ages[oldest]) { oldest = i; }
            }
            slot = oldest;
        }
        ids[slot] = id;
        images[slot] = image;
        ages[slot] = ++tick;
    }

    private static final class Job
    {
        final Video video;
        final int kind;

        Job(Video video, int kind)
        {
            this.video = video;
            this.kind = kind;
        }
    }
}
