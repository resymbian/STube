package stube.ui;

/** A menu entry's action. Java 1.3 has no closures, so this is the seam. */
public interface Action
{
    void run();
}
