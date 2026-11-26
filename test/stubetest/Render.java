package stubetest;

import java.io.File;
import java.lang.reflect.Method;

import javax.imageio.ImageIO;
import javax.microedition.lcdui.Canvas;
import javax.microedition.lcdui.Display;
import javax.microedition.lcdui.Displayable;

import org.microemu.DisplayComponent;
import org.microemu.EmulatorContext;
import org.microemu.device.DeviceDisplay;
import org.microemu.device.FontManager;
import org.microemu.device.InputMethod;
import org.microemu.device.DeviceFactory;
import org.microemu.device.j2se.J2SEMutableImage;

import stube.app.StubeMidlet;

/**
 * Desktop-only rendering harness. It installs MicroEmulator's device, starts
 * the MIDlet, drives keys and paints the live Canvas into a PNG at 240x320.
 * Not part of the JAR.
 */
public final class Render
{
    static final class Midlet extends StubeMidlet
    {
        void start() { startApp(); }
        void stop() { destroyApp(true); }
    }

    private static Display display;
    private static Midlet midlet;

    public static void main(String[] args) throws Exception
    {
        // The resygram build has these test helpers compiled; they are minimal
        // MicroEmulator device/RMS shims and have no Telegram dependency.
        DeviceFactory.setDevice((org.microemu.device.Device)
                Class.forName("tgtest.TestDevice")
                        .getConstructor(new Class[] { String.class,
                                Integer.TYPE, Integer.TYPE })
                        .newInstance(new Object[] { "Nokia E51",
                                new Integer(240), new Integer(320) }));
        try
        {
            Class.forName("tgtest.EmulatorRecords")
                    .getMethod("install", new Class[0])
                    .invoke(null, new Object[0]);
        }
        catch (Throwable ignored) { }

        midlet = new Midlet();
        midlet.start();
        display = Display.getDisplay(midlet);
        sleep(500);
        capture("/tmp/stube-splash.png");
        sleep(1900);
        capture("/tmp/stube-home.png");

        press(-6);
        sleep(500);
        capture("/tmp/stube-home-menu.png");
        press(Canvas.KEY_NUM5);
        sleep(900);
        capture("/tmp/stube-settings.png");
        for (int i = 0; i < 4; i++) { press(Canvas.KEY_NUM8); sleep(120); }
        press(Canvas.KEY_NUM5);
        sleep(900);
        capture("/tmp/stube-about.png");
        press(-6);
        sleep(400);
        midlet.goHome();
        sleep(500);

        midlet.openSearch("nokia e51");
        sleep(10000);
        capture("/tmp/stube-results.png");
        press(-6);
        sleep(400);
        capture("/tmp/stube-results-menu.png");
        press(-6);
        sleep(300);

        // Walk to the end of the first page to exercise the Next link.
        for (int i = 0; i < 17; i++) { press(Canvas.KEY_NUM8); sleep(60); }
        press(Canvas.KEY_NUM8);
        sleep(7000);
        capture("/tmp/stube-results-more.png");

        press(Canvas.KEY_NUM8);
        sleep(400);
        press(Canvas.KEY_NUM5);
        sleep(3500);
        capture("/tmp/stube-menu.png");

        // Move from the default MP4 option to the integrated music player.
        press(Canvas.KEY_NUM2);
        sleep(250);
        press(Canvas.KEY_NUM5);
        sleep(7000);
        capture("/tmp/stube-audio.png");
        printScreen();
        midlet.stop();
        System.exit(0);
    }

    private static void press(int key) throws Exception
    {
        Displayable current = display.getCurrent();
        if (!(current instanceof Canvas)) { return; }
        Method method = Canvas.class.getDeclaredMethod("keyPressed",
                new Class[] { Integer.TYPE });
        method.setAccessible(true);
        method.invoke(current, new Object[] { new Integer(key) });
    }

    private static void printScreen()
    {
        Displayable current = display.getCurrent();
        System.out.println("screen=" + (current == null ? "null"
                : current.getClass().getName()));
    }

    private static void capture(String path) throws Exception
    {
        Displayable current = display.getCurrent();
        if (!(current instanceof Canvas))
        {
            System.out.println("not a canvas: " + current);
            return;
        }
        Canvas canvas = (Canvas) current;
        int width = canvas.getWidth();
        int height = canvas.getHeight();
        J2SEMutableImage image = new J2SEMutableImage(width, height);
        Method paint = null;
        Class type = canvas.getClass();
        while (type != null && paint == null)
        {
            try
            {
                paint = type.getDeclaredMethod("paint",
                        new Class[] { javax.microedition.lcdui.Graphics.class });
            }
            catch (NoSuchMethodException missing) { type = type.getSuperclass(); }
        }
        if (paint == null) { throw new NoSuchMethodException("paint"); }
        paint.setAccessible(true);
        paint.invoke(canvas, new Object[] { image.getGraphics() });

        int[] pixels = new int[width * height];
        image.getRGB(pixels, 0, width, 0, 0, width, height);
        java.awt.image.BufferedImage out = new java.awt.image.BufferedImage(
                width, height, java.awt.image.BufferedImage.TYPE_INT_RGB);
        out.setRGB(0, 0, width, height, pixels, 0, width);
        java.awt.image.BufferedImage scaled = new java.awt.image.BufferedImage(
                width * 2, height * 2, java.awt.image.BufferedImage.TYPE_INT_RGB);
        java.awt.Graphics2D g = scaled.createGraphics();
        g.drawImage(out, 0, 0, width * 2, height * 2, null);
        g.dispose();
        ImageIO.write(scaled, "png", new File(path));
        System.out.println("captured " + path + " " + width + "x" + height
                + " " + canvas.getClass().getName());
    }

    private static void sleep(long ms)
    {
        try { Thread.sleep(ms); } catch (InterruptedException e) { }
    }
}
