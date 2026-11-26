package stube.store;

import javax.microedition.rms.RecordStore;

import stube.util.Text;

/**
 * Persisted preferences. Stored as UTF-8 key=value lines so the class uses
 * only CLDC 1.1 streams (DataInputStream's FilterInputStream superclass is not
 * part of CLDC). RMS failures degrade to defaults, never a crash.
 */
public final class Settings
{
    public static final String DEFAULT_BASE = "http://s60tube.io.vn";
    private static final String STORE = "stube-settings";

    public String baseUrl = DEFAULT_BASE;
    public int volume = 80;
    public boolean prefer3gp = false;
    public String lastQuery = "";

    public static Settings load()
    {
        Settings settings = new Settings();
        RecordStore store = null;
        try
        {
            store = RecordStore.openRecordStore(STORE, true);
            if (store.getNumRecords() > 0)
            {
                String raw = new String(store.getRecord(1), "UTF-8");
                int start = 0;
                while (start < raw.length())
                {
                    int end = raw.indexOf('\n', start);
                    if (end < 0) { end = raw.length(); }
                    String line = raw.substring(start, end);
                    int equals = line.indexOf('=');
                    if (equals > 0)
                    {
                        String key = line.substring(0, equals);
                        String value = line.substring(equals + 1);
                        if (key.equals("base")) { settings.baseUrl = value; }
                        else if (key.equals("volume"))
                        {
                            try { settings.volume = Integer.parseInt(value); }
                            catch (NumberFormatException e) { }
                        }
                        else if (key.equals("prefer3gp"))
                        {
                            settings.prefer3gp = "1".equals(value);
                        }
                        else if (key.equals("lastQuery")) { settings.lastQuery = value; }
                    }
                    start = end + 1;
                }
            }
        }
        catch (Throwable ignored)
        {
            // Fresh store, read-only phone or corrupt record: defaults win.
        }
        finally
        {
            close(store);
        }
        if (settings.volume < 0) { settings.volume = 0; }
        if (settings.volume > 100) { settings.volume = 100; }
        settings.baseUrl = normalize(settings.baseUrl);
        return settings;
    }

    public void save()
    {
        RecordStore store = null;
        try
        {
            String raw = "base=" + oneLine(baseUrl)
                    + "\nvolume=" + volume
                    + "\nprefer3gp=" + (prefer3gp ? "1" : "0")
                    + "\nlastQuery=" + oneLine(lastQuery);
            byte[] bytes = raw.getBytes("UTF-8");
            store = RecordStore.openRecordStore(STORE, true);
            if (store.getNumRecords() > 0)
            {
                store.setRecord(1, bytes, 0, bytes.length);
            }
            else
            {
                store.addRecord(bytes, 0, bytes.length);
            }
        }
        catch (Throwable ignored) { }
        finally { close(store); }
    }

    public static String normalize(String value)
    {
        String url = Text.trim(value);
        if (url.length() == 0) { return DEFAULT_BASE; }
        while (url.endsWith("/")) { url = url.substring(0, url.length() - 1); }
        if (!url.startsWith("http://") && !url.startsWith("https://"))
        {
            url = "http://" + url;
        }
        return url;
    }

    private static String oneLine(String value)
    {
        return Text.replace(Text.replace(Text.safe(value), "\n", " "), "\r", " ");
    }

    private static void close(RecordStore store)
    {
        if (store != null) { try { store.closeRecordStore(); } catch (Throwable ignored) { } }
    }
}
