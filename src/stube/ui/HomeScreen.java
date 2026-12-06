package stube.ui;

import java.util.Vector;

import javax.microedition.lcdui.Alert;
import javax.microedition.lcdui.AlertType;
import javax.microedition.lcdui.Command;
import javax.microedition.lcdui.CommandListener;
import javax.microedition.lcdui.Displayable;
import javax.microedition.lcdui.Graphics;
import javax.microedition.lcdui.TextBox;
import javax.microedition.lcdui.TextField;

import stube.app.StubeMidlet;
import stube.media.AudioEngine;
import stube.model.Video;
import stube.util.Text;

/** Search landing page: search bar, recent queries and mini player. */
public final class HomeScreen extends BaseScreen
{
    private final Vector recents = new Vector();
    private int focus;

    public HomeScreen(final StubeMidlet app)
    {
        super(app);
        setMenu(new MenuItem[] {
            new MenuItem("Search", "", new Action()
            {
                public void run() { openSearchBox(); }
            }, true),
            new MenuItem("Settings", "", new Action()
            {
                public void run() { app.openSettings(); }
            }, true),
            new MenuItem("Open link...", "", new Action()
            {
                public void run() { app.openManualLink(); }
            }, true),
            new MenuItem("About", "", new Action()
            {
                public void run() { app.openAbout(); }
            }, true),
            new MenuItem("Exit", "", new Action()
            {
                public void run() { app.exit(); }
            }, true)
        }, false);
    }

    public void refresh()
    {
        recents.removeAllElements();
        for (int i = 0; i < app.recent.size() && i < 5; i++)
        {
            recents.addElement(app.recent.at(i));
        }
        if (focus >= focusCount()) { focus = 0; }
        repaint();
    }

    private int focusCount()
    {
        return 1 + recents.size() + (app.hasAudio() ? 1 : 0);
    }

    private int miniFocus()
    {
        return app.hasAudio() ? 1 + recents.size() : -1;
    }

    protected void paintBody(Graphics g, int top, int bottom)
    {
        int width = getWidth();
        UiChrome.wordmark(g, theme, fonts, 8, 8);

        int searchY = 44;
        int searchH = 34;
        boolean searchSelected = focus == 0;
        g.setColor(searchSelected ? theme.selection : theme.surfaceRaised);
        g.fillRect(8, searchY, width - 16, searchH);
        g.setColor(searchSelected ? theme.accent : theme.border);
        g.drawRect(8, searchY, width - 17, searchH - 1);
        UiChrome.search(g, 22, searchY + searchH / 2, 13,
                searchSelected ? theme.accent : theme.secondary);
        g.setFont(fonts.body);
        String hint = app.settings.lastQuery.length() > 0
                ? app.settings.lastQuery : "Search...";
        g.setColor(app.settings.lastQuery.length() > 0 ? theme.text : theme.muted);
        g.drawString(Text.ellipsize(fonts.body, hint, width - 52), 36,
                searchY + (searchH - fonts.body.getHeight()) / 2,
                Graphics.TOP | Graphics.LEFT);

        int listY = 92;
        if (recents.size() > 0)
        {
            g.setFont(fonts.smallBold);
            g.setColor(theme.muted);
            g.drawString("Recent", 10, listY, Graphics.TOP | Graphics.LEFT);
            listY += 16;

            int rowH = 26;
            int maxBottom = app.hasAudio() ? bodyBottom() - 34 : bodyBottom() - 4;
            for (int i = 0; i < recents.size() && listY + rowH <= maxBottom; i++)
            {
                boolean selected = focus == i + 1;
                if (selected)
                {
                    g.setColor(theme.selection);
                    g.fillRect(0, listY, width, rowH);
                    g.setColor(theme.accent);
                    g.fillRect(0, listY, 2, rowH);
                }
                g.setFont(selected ? fonts.smallBold : fonts.small);
                g.setColor(selected ? theme.text : theme.secondary);
                g.drawString(Text.ellipsize(selected ? fonts.smallBold : fonts.small,
                        (String) recents.elementAt(i), width - 24),
                        12, listY + (rowH - fonts.small.getHeight()) / 2,
                        Graphics.TOP | Graphics.LEFT);
                g.setColor(theme.border);
                g.fillRect(10, listY + rowH - 1, width - 20, 1);
                listY += rowH;
            }
        }
        else
        {
            g.setFont(fonts.small);
            g.setColor(theme.muted);
            g.drawString("Press Search to find audio or video.", 10, listY + 4,
                    Graphics.TOP | Graphics.LEFT);
        }

        if (app.hasAudio())
        {
            drawMiniPlayer(g, 0, bodyBottom() - 32, width, 32);
        }
    }

    private void drawMiniPlayer(Graphics g, int x, int y, int w, int h)
    {
        boolean selected = focus == miniFocus();
        g.setColor(selected ? theme.selection : theme.surfaceRaised);
        g.fillRect(x, y, w, h);
        g.setColor(selected ? theme.accent : theme.border);
        g.fillRect(x, y, w, 1);
        UiChrome.music(g, x + 14, y + h / 2, 13, theme.accent);

        Video video = app.currentTrack();
        String title = video == null ? "" : video.title;
        g.setFont(fonts.smallBold);
        g.setColor(theme.text);
        g.drawString(Text.ellipsize(fonts.smallBold, title, w - 64),
                x + 26, y + 3, Graphics.TOP | Graphics.LEFT);
        g.setFont(fonts.small);
        g.setColor(theme.secondary);
        String status = app.audioStatus();
        if (status.length() == 0) { status = "Playing"; }
        g.drawString(Text.ellipsize(fonts.small, status, w - 64),
                x + 26, y + 16, Graphics.TOP | Graphics.LEFT);

        if (app.audio.getState() == AudioEngine.PLAYING)
        {
            UiChrome.pause(g, x + w - 16, y + h / 2, 10, theme.text);
        }
        else
        {
            UiChrome.play(g, x + w - 16, y + h / 2, 11, theme.text);
        }
    }

    protected void onShow()
    {
        refresh();
    }

    protected boolean needsAnimation()
    {
        return app.audioPreparing() || app.audioProcessing()
                || app.audio.getState() == AudioEngine.LOADING;
    }

    protected void onSelect()
    {
        if (focus == 0)
        {
            openSearchBox();
        }
        else if (focus == miniFocus())
        {
            app.openAudioPlayer();
        }
        else
        {
            int idx = focus - 1;
            if (idx >= 0 && idx < recents.size())
            {
                app.openSearch((String) recents.elementAt(idx));
            }
        }
    }

    protected void onPrimary()
    {
        if (focus == 0 && app.settings.lastQuery.length() > 0)
        {
            app.openSearch(app.settings.lastQuery);
            return;
        }
        onSelect();
    }

    protected void onUp()
    {
        focus = (focus + focusCount() - 1) % focusCount();
        repaint();
    }

    protected void onDown()
    {
        focus = (focus + 1) % focusCount();
        repaint();
    }

    protected void onLeft()
    {
        if (focus > 0)
        {
            focus--;
            repaint();
        }
    }

    protected void onRight()
    {
        if (focus + 1 < focusCount())
        {
            focus++;
            repaint();
        }
    }

    protected void onBack()
    {
        app.exit();
    }

    protected String footerRight()
    {
        if (focus == 0)
        {
            return app.settings.lastQuery.length() > 0 ? "Search" : "Edit";
        }
        if (focus == miniFocus()) { return "Open"; }
        return "Search";
    }

    private void openSearchBox()
    {
        final TextBox box = new TextBox("Search S60Tube",
                app.settings.lastQuery, 80, TextField.ANY);
        final Command search = new Command("Search", Command.OK, 1);
        final Command cancel = new Command("Cancel", Command.CANCEL, 2);
        box.addCommand(search);
        box.addCommand(cancel);
        box.setCommandListener(new CommandListener()
        {
            public void commandAction(Command command, Displayable screen)
            {
                if (command == cancel)
                {
                    app.display.setCurrent(HomeScreen.this);
                    return;
                }
                String query = box.getString();
                if (Text.trim(query).length() == 0)
                {
                    Alert alert = new Alert("STube", "Type something to search.",
                            null, AlertType.INFO);
                    alert.setTimeout(1600);
                    app.display.setCurrent(alert, box);
                    return;
                }
                app.openSearch(query);
            }
        });
        app.display.setCurrent(box);
    }
}
