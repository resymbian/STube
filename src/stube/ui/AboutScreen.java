package stube.ui;

import javax.microedition.lcdui.Graphics;
import javax.microedition.lcdui.Image;

import stube.app.StubeMidlet;
import stube.util.Text;

/** A short, honest credits page. */
public final class AboutScreen extends BaseScreen
{
    private final Image logo;

    public AboutScreen(StubeMidlet app)
    {
        super(app);
        Image loaded = null;
        try { loaded = Image.createImage("/logo.png"); }
        catch (Throwable ignored) { }
        logo = loaded;
    }

    protected void paintBody(Graphics g, int top, int bottom)
    {
        int width = getWidth();
        UiChrome.header(g, theme, fonts, width, "About", "v1.0.0", true);

        int size = logo == null ? 64 : logo.getWidth();
        int x = (width - size) / 2;
        int y = 56;
        if (logo != null)
        {
            g.drawImage(logo, x, y, Graphics.TOP | Graphics.LEFT);
        }
        else
        {
            UiChrome.logoMark(g, theme, x, y, size);
        }

        g.setFont(fonts.large);
        g.setColor(theme.text);
        g.drawString("STube", width / 2, y + size + 8,
                Graphics.TOP | Graphics.HCENTER);
        g.setFont(fonts.small);
        g.setColor(theme.secondary);
        g.drawString("YouTube for your Nokia", width / 2, y + size + 28,
                Graphics.TOP | Graphics.HCENTER);

        int textY = y + size + 50;
        g.setColor(theme.text);
        String[] lines = Text.wrap(fonts.small,
                "Search S60Tube, watch in RealPlayer and listen with the built-in player.",
                width - 36, 3);
        for (int i = 0; i < lines.length; i++)
        {
            g.drawString(lines[i], width / 2, textY + i * 13,
                    Graphics.TOP | Graphics.HCENTER);
        }

        int infoY = textY + 48;
        g.setColor(theme.muted);
        g.drawString("Content: s60tube.io.vn", width / 2, infoY,
                Graphics.TOP | Graphics.HCENTER);
        g.drawString("Video: RealPlayer \u00b7 Audio: MIDP", width / 2, infoY + 14,
                Graphics.TOP | Graphics.HCENTER);

        g.setColor(theme.muted);
        g.setFont(fonts.small);
        g.drawString("Not affiliated with YouTube, Nokia or S60Tube.",
                width / 2, 278, Graphics.TOP | Graphics.HCENTER);
    }

    protected String footerLeft() { return "Back"; }

    protected String footerRight() { return "Close"; }

    protected void onPrimary() { app.back(); }

    protected void onBack() { app.back(); }
}
