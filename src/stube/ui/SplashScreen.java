package stube.ui;

import javax.microedition.lcdui.Graphics;
import javax.microedition.lcdui.Image;

import stube.app.StubeMidlet;

/** Launch screen. Also the only place the app loads its bitmap logo. */
public final class SplashScreen extends BaseScreen
{
    private final Image logo;
    private final long started;
    private boolean advanced;

    public SplashScreen(StubeMidlet app)
    {
        super(app);
        Image loaded = null;
        try { loaded = Image.createImage("/logo160.png"); }
        catch (Throwable ignored)
        {
            try { loaded = Image.createImage("/logo.png"); }
            catch (Throwable ignoredAgain) { }
        }
        logo = loaded;
        started = System.currentTimeMillis();
    }

    protected void paintBody(Graphics g, int top, int bottom)
    {
        int width = getWidth();
        int height = getHeight();

        int size = logo == null ? 112 : logo.getWidth();
        int lx = (width - size) / 2;
        int ly = Math.max(40, height / 2 - size - 28);
        if (logo != null)
        {
            g.drawImage(logo, lx, ly, Graphics.TOP | Graphics.LEFT);
        }
        else
        {
            UiChrome.logoMark(g, theme, lx, ly, size);
        }

        g.setFont(fonts.large);
        g.setColor(theme.text);
        int wordY = ly + size + 14;
        g.drawString("STube", width / 2, wordY,
                Graphics.TOP | Graphics.HCENTER);

        g.setFont(fonts.small);
        g.setColor(theme.secondary);
        g.drawString("YouTube for your Nokia", width / 2, wordY + 22,
                Graphics.TOP | Graphics.HCENTER);

        int barWidth = Math.min(150, width - 80);
        int barX = (width - barWidth) / 2;
        int barY = height - 74;
        UiChrome.indeterminate(g, theme, barX, barY, barWidth, 3, frame);

    }

    protected String footerLeft() { return "STube 1.0"; }

    protected String footerRight() { return "Loading"; }

    protected boolean needsAnimation()
    {
        if (!advanced && System.currentTimeMillis() - started > 1400)
        {
            advanced = true;
            app.goHome();
            return false;
        }
        return true;
    }

    protected void onBack() { app.exit(); }
}
