package stube.model;

import java.util.Vector;

/** One page of /search results. */
public final class SearchPage
{
    public String query = "";
    public String nextUrl;
    public final Vector videos = new Vector();

    public int size() { return videos.size(); }

    public Video videoAt(int index)
    {
        return (Video) videos.elementAt(index);
    }
}
