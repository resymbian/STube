package stube.ui;

/** One row in the application-drawn options menu. */
public final class MenuItem
{
    public final String label;
    public final String hint;
    public final Action action;
    public boolean enabled;

    public MenuItem(String label, Action action)
    {
        this(label, null, action, true);
    }

    public MenuItem(String label, String hint, Action action, boolean enabled)
    {
        this.label = label;
        this.hint = hint;
        this.action = action;
        this.enabled = enabled;
    }
}
