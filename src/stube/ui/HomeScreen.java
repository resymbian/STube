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

/** A quiet search landing page: logo, one search field, a few chips. */
public final class HomeScreen extends BaseScreen
{
    private final String[] suggestions = { "Nokia", "Music", "Retro", "Technology" };
    private final Vector chips = new Vector();
    private final Vector recentFlags = new Vector();
    private int focus;

    public HomeScreen(final StubeMidlet app)
    {
        super(app);
        setMenu(new MenuItem[] {
            new MenuItem("Settings", "Server and volume", new Action()
            {
                public void run() { app.openSettings(); }
            }, true),
            new MenuItem("About STube", "Version and credits", new Action()
            {
                public void run() { app.openAbout(); }
            }, true),
            new MenuItem("Open link...", "RTSP, MP4 or any URL", new Action()
            {
                public void run() { app.openManualLink(); }
            }, true),
            new MenuItem("Exit", "Close STube", new Action()
            {
                public void run() { app.exit(); }
            }, true)
        }, false);
    }

    public void refresh()
    {
        chips.removeAllElements();
        recentFlags.removeAllElements();
        for (int i = 0; i < suggestions.length; i++)
        {
            chips.addElement(suggestions[i]);
            recentFlags.addElement(Boolean.FALSE);
        }
        for (int i = 0; i < app.recent.size() && i < 2; i++)
        {
            String query = app.recent.at(i);
            if (!chips.contains(query))
            {
                chips.addElement(query);
                recentFlags.addElement(Boolean.TRUE);
            }
        }
        if (focus >= focusCount()) { focus = 0; }
        repaint();
    }

    private int focusCount()
    {
        return 1 + chips.size() + (app.hasAudio() ? 1 : 0);
    }

    private int miniFocus()
    {
        return app.hasAudio() ? 1 + chips.size() : -1;
    }

    protected void paintBody(Graphics g, int top, int bottom)
    {
        int width = getWidth();
        UiChrome.wordmark(g, theme, fonts, 10, 10);

        int searchY = 54;
        int searchH = 42;
        int border = focus == 0 ? theme.accent : theme.border;
        UiChrome.card(g, theme, 8, searchY, width - 16, searchH, 9,
                theme.surfaceRaised, border);
        UiChrome.search(g, 24, searchY + searchH / 2, 14,
                focus == 0 ? theme.accent : theme.secondary);
        g.setFont(fonts.body);
        g.setColor(theme.secondary);
        g.drawString("Search S60Tube", 38,
                searchY + (searchH - fonts.body.getHeight()) / 2,
                Graphics.TOP | Graphics.LEFT);

        g.setFont(fonts.smallBold);
        int pillW = fonts.smallBold.stringWidth("GO") + 18;
        g.setColor(theme.accent);
        g.fillRoundRect(width - 16 - pillW, searchY + 9, pillW, searchH - 18, 7, 7);
        g.setColor(0xFFFFFF);
        g.drawString("GO", width - 16 - pillW / 2,
                searchY + (searchH - fonts.smallBold.getHeight()) / 2,
                Graphics.TOP | Graphics.HCENTER);

        g.setFont(fonts.smallBold);
        g.setColor(theme.muted);
        g.drawString("SUGGESTIONS", 10, 110, Graphics.TOP | Graphics.LEFT);

        int gridY = 124;
        int gap = 5;
        int chipW = (width - 16 - gap) / 2;
        int chipH = 28;
        for (int i = 0; i < chips.size(); i++)
        {
            int col = i % 2;
            int row = i / 2;
            int x = 8 + col * (chipW + gap);
            int y = gridY + row * (chipH + 4);
            boolean selected = focus == i + 1;
            boolean recent = ((Boolean) recentFlags.elementAt(i)).booleanValue();
            UiChrome.card(g, theme, x, y, chipW, chipH, 7,
                    selected ? theme.selection : theme.surface,
                    selected ? theme.accent : theme.border);
            if (recent)
            {
                g.setColor(theme.accent);
                g.fillRect(x + 7, y + chipH / 2 - 1, 2, 2);
            }
            g.setFont(fonts.smallBold);
            g.setColor(theme.text);
            g.drawString(Text.ellipsize(fonts.smallBold, (String) chips.elementAt(i),
                    chipW - 16), x + 12,
                    y + (chipH - fonts.smallBold.getHeight()) / 2,
                    Graphics.TOP | Graphics.LEFT);
        }

        if (app.hasAudio())
        {
            drawMiniPlayer(g, 8, bodyBottom() - 38, width - 16, 30);
        }
    }

    private void drawMiniPlayer(Graphics g, int x, int y, int w, int h)
    {
        boolean selected = focus == miniFocus();
        UiChrome.card(g, theme, x, y, w, h, 8, theme.surfaceRaised,
                selected ? theme.accent : theme.border);
        UiChrome.music(g, x + 14, y + h / 2, 14, theme.accent);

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
            int chip = focus - 1;
            if (chip >= 0 && chip < chips.size())
            {
                app.openSearch((String) chips.elementAt(chip));
            }
        }
    }

    protected void onPrimary()
    {
        openSearchBox();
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
