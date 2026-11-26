package stube.store;

import java.util.Vector;

import javax.microedition.rms.RecordStore;

import stube.util.Text;

/** The last few queries, shown on the home screen. */
public final class RecentSearches
{
    private static final String STORE = "stube-recent";
    private static final int LIMIT = 4;
    private final Vector queries = new Vector();

    public static RecentSearches load()
    {
        RecentSearches recent = new RecentSearches();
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
                    String query = Text.trim(raw.substring(start, end));
                    if (query.length() > 0 && !recent.queries.contains(query))
                    {
                        recent.queries.addElement(query);
                    }
                    start = end + 1;
                }
            }
        }
        catch (Throwable ignored) { }
        finally
        {
            if (store != null) { try { store.closeRecordStore(); } catch (Throwable ignored) { } }
        }
        return recent;
    }

    public int size() { return queries.size(); }

    public String at(int index)
    {
        if (index < 0 || index >= queries.size()) { return ""; }
        return (String) queries.elementAt(index);
    }

    public void add(String query)
    {
        query = Text.trim(query);
        if (query.length() == 0) { return; }
        queries.removeElement(query);
        queries.insertElementAt(query, 0);
        while (queries.size() > LIMIT) { queries.removeElementAt(queries.size() - 1); }
        save();
    }

    private void save()
    {
        RecordStore store = null;
        try
        {
            StringBuffer raw = new StringBuffer();
            for (int i = 0; i < queries.size(); i++)
            {
                if (i > 0) { raw.append('\n'); }
                raw.append(Text.replace((String) queries.elementAt(i), "\n", " "));
            }
            byte[] bytes = raw.toString().getBytes("UTF-8");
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
        finally
        {
            if (store != null) { try { store.closeRecordStore(); } catch (Throwable ignored) { } }
        }
    }
}
