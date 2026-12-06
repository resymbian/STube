package stube.ui;

import javax.microedition.lcdui.Alert;
import javax.microedition.lcdui.AlertType;
import javax.microedition.lcdui.Command;
import javax.microedition.lcdui.CommandListener;
import javax.microedition.lcdui.Displayable;
import javax.microedition.lcdui.Graphics;
import javax.microedition.lcdui.TextBox;
import javax.microedition.lcdui.TextField;

import stube.app.StubeMidlet;
import stube.store.Settings;
import stube.util.Text;

/** Four settings, saved in RMS. */
public final class SettingsScreen extends BaseScreen
{
    private static final int ROWS = 4;
    private static final int ROW_HEIGHT = 44;
    private int selection;

    public SettingsScreen(final StubeMidlet app)
    {
        super(app);
        setMenu(new MenuItem[] {
            new MenuItem("Reset server", "Use s60tube.io.vn again", new Action()
            {
                public void run()
                {
                    app.settings.baseUrl = Settings.DEFAULT_BASE;
                    app.api.setBaseUrl(app.settings.baseUrl);
                    app.settings.save();
                    showToast("Server reset");
                    repaint();
                }
            }, true)
        });
    }

    protected void paintBody(Graphics g, int top, int bottom)
    {
        int width = getWidth();
        UiChrome.header(g, theme, fonts, width, "Settings", "Saved on this phone", true);
        int y = 56;
        drawRow(g, width, 0, y, "Server", app.settings.baseUrl, "Change");
        drawRow(g, width, 1, y + ROW_HEIGHT, "Volume",
                "Left / right", app.settings.volume + "%");
        drawRow(g, width, 2, y + ROW_HEIGHT * 2, "Video",
                "Preferred quality", app.settings.prefer3gp ? "3GP" : "MP4");
        drawRow(g, width, 3, y + ROW_HEIGHT * 3, "About",
                "Version and credits", "");
    }

    private void drawRow(Graphics g, int width, int index, int y, String label,
                         String hint, String value)
    {
        boolean selected = index == selection;
        if (selected)
        {
            g.setColor(theme.selection);
            g.fillRect(0, y, width, ROW_HEIGHT);
            g.setColor(theme.accent);
            g.fillRect(0, y, 2, ROW_HEIGHT);
        }
        g.setColor(theme.border);
        g.fillRect(8, y + ROW_HEIGHT - 1, width - 16, 1);
        g.setFont(fonts.body);
        g.setColor(theme.text);
        int valueWidth = value.length() > 0 ? fonts.smallBold.stringWidth(value) + 18 : 0;
        int labelWidth = width - 14 - valueWidth - 10;
        g.drawString(Text.ellipsize(fonts.body, label, labelWidth),
                14, y + 8, Graphics.TOP | Graphics.LEFT);
        g.setFont(fonts.small);
        g.setColor(theme.secondary);
        g.drawString(Text.ellipsize(fonts.small, hint, width - 28),
                14, y + 26, Graphics.TOP | Graphics.LEFT);
        if (value.length() > 0)
        {
            g.setFont(fonts.smallBold);
            g.setColor(selected ? theme.accent : theme.secondary);
            g.drawString(Text.ellipsize(fonts.smallBold, value, width - 28),
                    width - 14, y + 14, Graphics.TOP | Graphics.RIGHT);
        }
        else if (index == 3)
        {
            UiChrome.chevronRight(g, width - 18, y + ROW_HEIGHT / 2, 4, theme.muted);
        }
    }

    protected void onSelect() { act(); }

    protected void onPrimary() { act(); }

    private void act()
    {
        if (selection == 0) { editServer(); }
        else if (selection == 1)
        {
            app.volumeUp();
            showToast("Volume " + app.settings.volume + "%");
        }
        else if (selection == 2)
        {
            app.settings.prefer3gp = !app.settings.prefer3gp;
            app.settings.save();
            showToast(app.settings.prefer3gp ? "Video: 3GP" : "Video: MP4");
            repaint();
        }
        else if (selection == 3) { app.openAbout(); }
    }

    private void editServer()
    {
        final TextBox box = new TextBox("Server URL",
                app.settings.baseUrl, 120, TextField.URL);
        final Command save = new Command("Save", Command.OK, 1);
        final Command cancel = new Command("Cancel", Command.CANCEL, 2);
        box.addCommand(save);
        box.addCommand(cancel);
        box.setCommandListener(new CommandListener()
        {
            public void commandAction(Command command, Displayable screen)
            {
                if (command == cancel)
                {
                    app.display.setCurrent(SettingsScreen.this);
                    return;
                }
                String url = Settings.normalize(box.getString());
                if (url.startsWith("http://") || url.startsWith("https://"))
                {
                    app.settings.baseUrl = url;
                    app.api.setBaseUrl(url);
                    app.settings.save();
                    app.display.setCurrent(SettingsScreen.this);
                    showToast("Server updated");
                }
                else
                {
                    Alert alert = new Alert("STube", "Enter an http(s) address.",
                            null, AlertType.INFO);
                    alert.setTimeout(1800);
                    app.display.setCurrent(alert, box);
                }
            }
        });
        app.display.setCurrent(box);
    }

    protected void onUp()
    {
        if (selection > 0) { selection--; repaint(); }
    }

    protected void onDown()
    {
        if (selection + 1 < ROWS) { selection++; repaint(); }
    }

    protected void onLeft()
    {
        if (selection == 1)
        {
            app.volumeDown();
            showToast("Volume " + app.settings.volume + "%");
        }
    }

    protected void onRight()
    {
        if (selection == 1)
        {
            app.volumeUp();
            showToast("Volume " + app.settings.volume + "%");
        }
    }

    protected void onBack() { app.back(); }

    protected String footerRight() { return selection == 3 ? "Open" : "Change"; }
}
