package stube.ui;

import javax.microedition.lcdui.Canvas;
import javax.microedition.lcdui.Graphics;

import stube.app.StubeMidlet;
import stube.util.Text;

/**
 * Full-screen canvas with the two soft keys drawn by the app.
 *
 * S60 removes the AMS command bar in full screen, so every screen restores the
 * two labels itself. Keeping key handling here means the screen classes only
 * deal with their own content and navigation.
 */
public abstract class BaseScreen extends Canvas
{
    protected static final int KEY_SOFT_LEFT = -6;
    protected static final int KEY_SOFT_RIGHT = -7;

    protected final StubeMidlet app;
    protected final Theme theme;
    protected final Fonts fonts;
    protected int frame;

    private MenuItem[] menu = new MenuItem[0];
    private boolean menuOpen;
    private int menuSelection;
    private volatile String toast;
    private volatile long toastUntil;
    private volatile String busy;
    private volatile boolean visible;
    private volatile boolean ticking;
    private Thread ticker;
    private boolean fullScreen;

    protected BaseScreen(StubeMidlet app)
    {
        this.app = app;
        this.theme = app.theme;
        this.fonts = app.fonts;
    }

    // ---------------------------------------------------------------- drawing

    protected abstract void paintBody(Graphics g, int top, int bottom);

    protected void paint(Graphics g)
    {
        int width = getWidth();
        int height = getHeight();
        g.setColor(theme.background);
        g.fillRect(0, 0, width, height);
        paintBody(g, 0, bodyBottom());
        if (busy != null) { paintBusy(g, width, height); }
        if (toast != null && System.currentTimeMillis() < toastUntil)
        {
            UiChrome.toast(g, theme, fonts, width, height, toast);
        }
        if (menuOpen)
        {
            paintMenu(g, width, height);
        }
        UiChrome.footer(g, theme, fonts, width, height, footerLeft(),
                menuOpen ? "Select" : footerRight());
    }

    protected int bodyBottom()
    {
        return getHeight() - UiChrome.FOOTER_HEIGHT;
    }

    protected String footerLeft()
    {
        if (menuOpen) { return "Close"; }
        return menu.length > 0 ? "Menu" : "Back";
    }

    protected String footerRight()
    {
        return "Open";
    }

    protected void setMenu(MenuItem[] items)
    {
        setMenu(items, true);
    }

    /**
     * @param includeBack append a Back entry. Home opts out because its own
     *                    menu already ends with Exit and its left key exits.
     */
    protected void setMenu(MenuItem[] items, boolean includeBack)
    {
        MenuItem[] source = items == null ? new MenuItem[0] : items;
        int extra = includeBack ? 1 : 0;
        MenuItem[] complete = new MenuItem[source.length + extra];
        for (int i = 0; i < source.length; i++) { complete[i] = source[i]; }
        if (includeBack)
        {
            complete[complete.length - 1] = new MenuItem("Back",
                    "Previous screen", new Action()
                    {
                        public void run() { onBack(); }
                    }, true);
        }
        menu = complete;
        if (menuSelection >= menu.length) { menuSelection = 0; }
        if (menu.length == 0) { menuOpen = false; }
        repaint();
    }

    protected void dismissMenu()
    {
        menuOpen = false;
        repaint();
    }

    private void paintMenu(Graphics g, int width, int height)
    {
        if (menu.length == 0) { return; }
        int rowHeight = 26;
        int maxRows = Math.min(menu.length, (height - UiChrome.FOOTER_HEIGHT - 20) / rowHeight);
        if (maxRows < 1) { return; }
        int boxW = Math.min(186, width - 16);
        int boxH = maxRows * rowHeight + 4;
        int boxX = 4;
        int boxY = height - UiChrome.FOOTER_HEIGHT - boxH - 4;

        g.setColor(0x000000);
        g.fillRect(boxX + 2, boxY + 2, boxW, boxH);
        g.setColor(theme.surface);
        g.fillRect(boxX, boxY, boxW, boxH);
        g.setColor(theme.border);
        g.drawRect(boxX, boxY, boxW - 1, boxH - 1);

        int y = boxY + 2;
        for (int index = 0; index < maxRows; index++)
        {
            MenuItem item = menu[index];
            boolean selected = index == menuSelection;
            if (selected)
            {
                g.setColor(theme.selection);
                g.fillRect(boxX + 1, y, boxW - 2, rowHeight);
                g.setColor(theme.accent);
                g.fillRect(boxX + 1, y, 2, rowHeight);
            }
            g.setFont(selected ? fonts.smallBold : fonts.small);
            g.setColor(item.enabled ? theme.text : theme.muted);
            g.drawString(Text.ellipsize(selected ? fonts.smallBold : fonts.small,
                    item.label, boxW - 16),
                    boxX + 9, y + (rowHeight - fonts.small.getHeight()) / 2,
                    Graphics.TOP | Graphics.LEFT);
            y += rowHeight;
        }
    }

    private void paintBusy(Graphics g, int width, int height)
    {
        if (busy == null) { return; }
        int boxWidth = width - 40;
        g.setColor(theme.surfaceRaised);
        g.fillRoundRect(20, height - UiChrome.FOOTER_HEIGHT - 34, boxWidth, 26, 8, 8);
        UiChrome.spinner(g, theme, 34, height - UiChrome.FOOTER_HEIGHT - 21, 6, frame);
        g.setFont(fonts.small);
        g.setColor(theme.text);
        g.drawString(Text.ellipsize(fonts.small, busy, boxWidth - 40),
                48, height - UiChrome.FOOTER_HEIGHT - 27, Graphics.TOP | Graphics.LEFT);
    }

    protected void showToast(String message)
    {
        toast = message;
        toastUntil = System.currentTimeMillis() + 2600;
        repaint();
    }

    protected void setBusy(String message)
    {
        busy = message;
        repaint();
    }

    protected void clearBusy()
    {
        busy = null;
        repaint();
    }

    // ------------------------------------------------------------- lifecycle

    protected void showNotify()
    {
        try
        {
            if (!fullScreen)
            {
                setFullScreenMode(true);
                fullScreen = true;
            }
        }
        catch (Throwable ignored) { }
        visible = true;
        onShow();
        startTicker();
        repaint();
    }

    protected void hideNotify()
    {
        visible = false;
        ticking = false;
        onHide();
    }

    protected void sizeChanged(int width, int height)
    {
        repaint();
    }

    private void startTicker()
    {
        // ticker is deliberately not used as the guard: the thread from the
        // previous visit is finished but still referenced. ticking is reset by
        // hideNotify and started again here, so a screen that comes back from
        // the stack animates its list and its player exactly as before.
        if (ticking) { return; }
        ticking = true;
        ticker = new Thread(new Runnable()
        {
            public void run()
            {
                while (ticking)
                {
                    try { Thread.sleep(110); } catch (InterruptedException e) { }
                    if (!ticking) { break; }
                    if (!visible) { continue; }
                    frame++;
                    long now = System.currentTimeMillis();
                    if (busy != null || now < toastUntil || needsAnimation())
                    {
                        repaint();
                    }
                }
            }
        }, "stube-ui-ticker");
        ticker.start();
    }

    protected void onShow() { }
    protected void onHide() { }

    /** True while the screen has a moving element of its own. */
    protected boolean needsAnimation() { return false; }

    /** Called when the music engine changes state, from any thread. */
    public void audioChanged()
    {
        repaint();
    }

    protected boolean isVisible() { return visible; }

    // ------------------------------------------------------------------ keys

    protected void keyPressed(int keyCode)
    {
        int action = 0;
        try { action = getGameAction(keyCode); }
        catch (Throwable ignored) { }

        if (menuOpen)
        {
            menuKey(keyCode, action);
            return;
        }
        if (keyCode == KEY_SOFT_LEFT)
        {
            if (menu.length > 0)
            {
                menuOpen = true;
                menuSelection = 0;
                repaint();
            }
            else
            {
                onBack();
            }
            return;
        }
        if (keyCode == KEY_SOFT_RIGHT)
        {
            onPrimary();
            return;
        }
        // The S60 clear key is not in the MIDP constant set; where it exists
        // it is the natural Back. Other handsets simply never send -8.
        if (keyCode == -8)
        {
            onBack();
            return;
        }
        if (action == FIRE || keyCode == KEY_NUM5)
        {
            onSelect();
        }
        else if (action == UP || keyCode == KEY_NUM2)
        {
            onUp();
        }
        else if (action == DOWN || keyCode == KEY_NUM8)
        {
            onDown();
        }
        else if (action == LEFT || keyCode == KEY_NUM4)
        {
            onLeft();
        }
        else if (action == RIGHT || keyCode == KEY_NUM6)
        {
            onRight();
        }
        else
        {
            onKey(keyCode, action);
        }
    }

    private void menuKey(int keyCode, int action)
    {
        if (keyCode == KEY_SOFT_LEFT || keyCode == -8
                || action == LEFT || keyCode == KEY_NUM4)
        {
            menuOpen = false;
            repaint();
            return;
        }
        if (action == UP || keyCode == KEY_NUM2)
        {
            if (menuSelection > 0) { menuSelection--; }
        }
        else if (action == DOWN || keyCode == KEY_NUM8)
        {
            if (menuSelection + 1 < menu.length) { menuSelection++; }
        }
        else if (action == FIRE || keyCode == KEY_NUM5 || keyCode == KEY_SOFT_RIGHT)
        {
            MenuItem item = menu[menuSelection];
            menuOpen = false;
            if (item.enabled && item.action != null) { item.action.run(); }
            else { showToast("Not available"); }
        }
        repaint();
    }

    protected void onSelect() { }
    protected void onPrimary() { onSelect(); }
    protected void onUp() { }
    protected void onDown() { }
    protected void onLeft() { }
    protected void onRight() { }
    protected void onKey(int keyCode, int action) { }
    protected void onBack() { app.back(); }
}
