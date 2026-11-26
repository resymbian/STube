package stube.ui;

/** STube's palette. One considered dark theme rather than a half-finished set. */
public final class Theme
{
    public final int background = 0x0B0D10;
    public final int backgroundAlt = 0x0F1318;
    public final int surface = 0x151A21;
    public final int surfaceRaised = 0x1C232C;
    public final int text = 0xF7F9FB;
    public final int secondary = 0x99A6B3;
    public final int muted = 0x66727F;
    public final int accent = 0xFF2D2D;
    public final int accentDeep = 0xC81515;
    public final int accentSoft = 0x3A1719;
    public final int accentText = 0xFFFFFF;
    public final int border = 0x252D37;
    public final int selection = 0x242C36;
    public final int green = 0x34D399;
    public final int amber = 0xF5A524;
    public final int blue = 0x4EA8FF;
    public final int badge = 0x000000;
    public final int badgeText = 0xFFFFFF;

    public static final Theme DARK = new Theme();

    private Theme() { }
}
