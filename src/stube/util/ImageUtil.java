package stube.util;

import javax.microedition.lcdui.Image;

/** Box-filtered scaling, using only MIDP 2.0 RGB arrays. */
public final class ImageUtil
{
    private ImageUtil() { }

    public static Image scale(Image source, int width, int height)
    {
        if (source == null || width <= 0 || height <= 0) { return null; }
        int sw = source.getWidth();
        int sh = source.getHeight();
        if (sw == width && sh == height) { return source; }
        int[] src = new int[sw * sh];
        source.getRGB(src, 0, sw, 0, 0, sw, sh);
        int[] dst = new int[width * height];
        for (int y = 0; y < height; y++)
        {
            int sy0 = y * sh / height;
            int sy1 = (y + 1) * sh / height;
            if (sy1 <= sy0) { sy1 = sy0 + 1; }
            for (int x = 0; x < width; x++)
            {
                int sx0 = x * sw / width;
                int sx1 = (x + 1) * sw / width;
                if (sx1 <= sx0) { sx1 = sx0 + 1; }
                long a = 0;
                long r = 0;
                long g = 0;
                long b = 0;
                int count = 0;
                for (int sy = sy0; sy < sy1 && sy < sh; sy++)
                {
                    int row = sy * sw;
                    for (int sx = sx0; sx < sx1 && sx < sw; sx++)
                    {
                        int pixel = src[row + sx];
                        a += (pixel >>> 24) & 0xFF;
                        r += (pixel >>> 16) & 0xFF;
                        g += (pixel >>> 8) & 0xFF;
                        b += pixel & 0xFF;
                        count++;
                    }
                }
                if (count == 0) { count = 1; }
                int alpha = (int) (a / count);
                int red = (int) (r / count);
                int green = (int) (g / count);
                int blue = (int) (b / count);
                dst[y * width + x] = (alpha << 24) | (red << 16) | (green << 8) | blue;
            }
        }
        return Image.createRGBImage(dst, width, height, true);
    }

    /** Scale the centre 16:9 area of a 4:3 thumbnail into a wide slot. */
    public static Image scaleThumb(Image source, int width, int height)
    {
        if (source == null) { return null; }
        int sw = source.getWidth();
        int sh = source.getHeight();
        int cropHeight = sw * height / width;
        if (cropHeight > sh) { cropHeight = sh; }
        int top = (sh - cropHeight) / 2;
        return crop(source, 0, top, sw, cropHeight, width, height);
    }

    public static Image crop(Image source, int x, int y, int w, int h,
                             int width, int height)
    {
        if (source == null || w <= 0 || h <= 0) { return null; }
        int[] src = new int[w * h];
        source.getRGB(src, 0, w, x, y, w, h);
        int[] dst = new int[width * height];
        for (int dy = 0; dy < height; dy++)
        {
            int sy0 = dy * h / height;
            int sy1 = (dy + 1) * h / height;
            if (sy1 <= sy0) { sy1 = sy0 + 1; }
            for (int dx = 0; dx < width; dx++)
            {
                int sx0 = dx * w / width;
                int sx1 = (dx + 1) * w / width;
                if (sx1 <= sx0) { sx1 = sx0 + 1; }
                long a = 0;
                long r = 0;
                long g = 0;
                long b = 0;
                int count = 0;
                for (int sy = sy0; sy < sy1 && sy < h; sy++)
                {
                    for (int sx = sx0; sx < sx1 && sx < w; sx++)
                    {
                        int pixel = src[sy * w + sx];
                        a += (pixel >>> 24) & 0xFF;
                        r += (pixel >>> 16) & 0xFF;
                        g += (pixel >>> 8) & 0xFF;
                        b += pixel & 0xFF;
                        count++;
                    }
                }
                if (count == 0) { count = 1; }
                dst[dy * width + dx] = (((int) (a / count)) << 24)
                        | (((int) (r / count)) << 16)
                        | (((int) (g / count)) << 8)
                        | ((int) (b / count));
            }
        }
        return Image.createRGBImage(dst, width, height, true);
    }
}
