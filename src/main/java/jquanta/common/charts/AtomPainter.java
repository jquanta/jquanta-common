package jquanta.common.charts;

import java.awt.*;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

/// Draws thousands of balls and sticks, fast enough for a moving picture. Java can draw them too, one by one. This does it with all
/// processors of the computer at the same time: each one paints a few strips of the picture.
final class AtomPainter {

    /// The picture of a ball is this many times as large as the ball, because an edge that isn't sharp needs space.
    static final double SPACE = 1.5;
    private static final int LARGEST = 384;
    private static final int SMALLEST = 12;
    private static final int STRIP = 16;
    private static final int SHADES = 64;

    /// Something to paint. Fog, blur and visible go from 0 to 1.
    sealed interface Shape permits Ball, Stick {
    }

    /// A ball, with its picture in different sizes, from large to small.
    record Ball(double x, double y, double radius, List<Picture> pictures, double fog, double visible) implements Shape {
    }

    /// The round side of a stick, from one end to the other. The end where it starts can be round.
    ///
    /// @param round how far the start sticks out, in pixels
    record Stick(double x, double y, double radius, double toX, double toY, double toRadius, double round, int[] shades, double fog,
            double visible) implements Shape {
    }

    /// A square picture. The colors are multiplied by how solid they are, so the average of pixels is right.
    record Picture(int size, int[] pixels) {
    }

    private final int width;
    private final int height;
    private final double scale;
    private final BufferedImage image;
    private final int[] pixels;
    private final Color fogColor;

    /// @param scale how many pixels of the screen there are in one pixel of the window: 2 on a sharp screen
    AtomPainter(int width, int height, double scale, Color fogColor) {
        this.width = (int) Math.ceil(width * scale);
        this.height = (int) Math.ceil(height * scale);
        this.scale = scale;
        this.fogColor = fogColor;
        image = new BufferedImage(this.width, this.height, BufferedImage.TYPE_INT_RGB);
        pixels = ((DataBufferInt) image.getRaster().getDataBuffer()).getData();
    }

    /// To paint the background with, before the shapes.
    Graphics2D background() {
        Graphics2D g = image.createGraphics();
        g.scale(scale, scale);
        return g;
    }

    /// Paints the shapes in this order, so the last one is in front.
    void paint(List<? extends Shape> shapes) {
        IntStream.range(0, (height + STRIP - 1) / STRIP).parallel().forEach(strip -> {
            int top = strip * STRIP;
            int bottom = Math.min(height, top + STRIP);
            for (Shape shape : shapes) {
                switch (shape) {
                    case Ball ball -> paint(ball, top, bottom);
                    case Stick stick -> paint(stick, top, bottom);
                }
            }
        });
    }

    void drawOn(Graphics2D g) {
        g.drawImage(image, AffineTransform.getScaleInstance(1 / scale, 1 / scale), null);
    }

    private void paint(Ball ball, int top, int bottom) {
        double half = SPACE * ball.radius * scale;
        double left = ball.x * scale - half;
        double up = ball.y * scale - half;
        int firstRow = Math.max(top, (int) Math.floor(up));
        int lastRow = Math.min(bottom - 1, (int) Math.ceil(up + 2 * half));
        int firstColumn = Math.max(0, (int) Math.floor(left));
        int lastColumn = Math.min(width - 1, (int) Math.ceil(left + 2 * half));
        if (firstRow > lastRow || firstColumn > lastColumn) {
            return;
        }
        // The smallest picture that is still large enough
        Picture picture = ball.pictures.getFirst();
        for (Picture smaller : ball.pictures) {
            if (smaller.size >= 2 * half) {
                picture = smaller;
            }
        }
        double step = picture.size / (2 * half);
        int visible = (int) (256 * ball.visible);
        int fog = (int) (256 * ball.fog);
        for (int row = firstRow; row <= lastRow; row++) {
            double v = (row + 0.5 - up) * step - 0.5;
            int pictureRow = (int) Math.floor(v);
            if (pictureRow < 0 || pictureRow >= picture.size - 1) {
                continue;
            }
            int down = (int) (256 * (v - pictureRow));
            for (int column = firstColumn; column <= lastColumn; column++) {
                double u = (column + 0.5 - left) * step - 0.5;
                int pictureColumn = (int) Math.floor(u);
                if (pictureColumn < 0 || pictureColumn >= picture.size - 1) {
                    continue;
                }
                int at = pictureRow * picture.size + pictureColumn;
                int right = (int) (256 * (u - pictureColumn));
                int color = between(between(picture.pixels[at], picture.pixels[at + 1], right),
                        between(picture.pixels[at + picture.size], picture.pixels[at + picture.size + 1], right), down);
                if (color >>> 24 != 0) {
                    blend(row * width + column, color, visible, fog);
                }
            }
        }
    }

    private void paint(Stick stick, int top, int bottom) {
        double x = stick.x * scale;
        double y = stick.y * scale;
        double alongX = stick.toX * scale - x;
        double alongY = stick.toY * scale - y;
        double length = Math.hypot(alongX, alongY);
        double radius = Math.max(0.5, stick.radius * scale);
        double toRadius = Math.max(0.5, stick.toRadius * scale);
        double round = stick.round * scale;
        double edge = Math.max(radius, toRadius) + round + 1;
        int firstRow = Math.max(top, (int) Math.floor(Math.min(y, y + alongY) - edge));
        int lastRow = Math.min(bottom - 1, (int) Math.ceil(Math.max(y, y + alongY) + edge));
        int firstColumn = Math.max(0, (int) Math.floor(Math.min(x, x + alongX) - edge));
        int lastColumn = Math.min(width - 1, (int) Math.ceil(Math.max(x, x + alongX) + edge));
        if (length == 0) {
            return;
        }
        alongX /= length;
        alongY /= length;
        // The first shade is on the side of the lamp, at the top left
        double side = alongY - alongX > 0 ? -1 : 1;
        int fog = (int) (256 * stick.fog);
        for (int row = firstRow; row <= lastRow; row++) {
            for (int column = firstColumn; column <= lastColumn; column++) {
                double fromX = column + 0.5 - x;
                double fromY = row + 0.5 - y;
                double along = fromX * alongX + fromY * alongY;
                // Half a pixel more, so there is no gap between the two halves of a stick
                if (along > length + 0.5 || along < -round - 0.5) {
                    continue;
                }
                double wide = radius + (toRadius - radius) * Math.clamp(along / length, 0, 1);
                double across = (fromY * alongX - fromX * alongY) * side;
                double cover = Math.min(1, wide - Math.abs(across) + 0.5);
                if (cover <= 0) {
                    continue;
                }
                double part = across / wide;
                if (along < 0 && -along > round * Math.sqrt(Math.max(0, 1 - part * part)) + 0.5) {
                    continue;
                }
                int shade = (int) Math.clamp((part + 1) / 2 * SHADES, 0, SHADES - 1);
                blend(row * width + column, stick.shades[shade], (int) (256 * cover * stick.visible), fog);
            }
        }
    }

    /// Puts a color over a pixel. Visible and fog go from 0 to 256.
    private void blend(int at, int color, int visible, int fog) {
        int solid = color >>> 24;
        int under = pixels[at];
        int rest = 65_536 - (solid + (solid >> 7)) * visible;
        int result = 0;
        int inFog = fogColor.getRGB();
        for (int shift = 16; shift >= 0; shift -= 8) {
            int own = color >> shift & 0xFF;
            own += ((inFog >> shift & 0xFF) * solid / 255 - own) * fog >> 8;
            int mixed = (own * visible * 256 + (under >> shift & 0xFF) * rest) >> 16;
            result |= Math.clamp(mixed, 0, 255) << shift;
        }
        pixels[at] = result;
    }

    /// The color between two others. Part goes from 0 to 256. It calculates two of the four parts of a color at a time.
    private static int between(int first, int second, int part) {
        int even = (first & 0xFF00FF) * (256 - part) + (second & 0xFF00FF) * part >>> 8 & 0xFF00FF;
        int odd = (first >>> 8 & 0xFF00FF) * (256 - part) + (second >>> 8 & 0xFF00FF) * part & 0xFF00FF00;
        return even | odd;
    }

    /// Light from the top left, a small shine, a dark edge, and a thin blue edge at the bottom right, as if there is a second lamp.
    static List<Picture> ballPictures(Color color, double blur) {
        int[] pixels = new int[LARGEST * LARGEST];
        double soft = 0.012 + 0.45 * blur;
        double[] own = {color.getRed(), color.getGreen(), color.getBlue()};
        double[] blue = {90, 140, 255};
        for (int row = 0; row < LARGEST; row++) {
            for (int column = 0; column < LARGEST; column++) {
                double u = 2 * SPACE * (column + 0.5) / LARGEST - SPACE;
                double v = SPACE - 2 * SPACE * (row + 0.5) / LARGEST;
                double distance = Math.hypot(u, v);
                double cover = Math.clamp((1 + soft - distance) / (2 * soft), 0, 1);
                if (cover == 0) {
                    continue;
                }
                double part = Math.min(distance, 0.999) / distance;
                double x = u * part;
                double y = v * part;
                double z = Math.sqrt(1 - x * x - y * y);
                double lamp = Math.max(0, -0.48 * x + 0.56 * y + 0.68 * z);
                double light = 0.16 + 0.95 * lamp * (0.55 + 0.45 * z);
                double shine = (1 - blur) * Math.pow(Math.max(0, -0.28 * x + 0.33 * y + 0.90 * z), 60) * 0.75;
                double edge = Math.pow(1 - z, 3) * Math.max(0, 0.6 * x - 0.7 * y) * 0.55;
                double solid = cover * cover * (3 - 2 * cover);
                int argb = (int) Math.round(255 * solid);
                for (int i = 0; i < 3; i++) {
                    argb = argb << 8 | (int) (solid * Math.clamp(own[i] * light + 255 * shine + blue[i] * edge, 0, 255));
                }
                pixels[row * LARGEST + column] = argb;
            }
        }
        List<Picture> pictures = new ArrayList<>();
        Picture picture = new Picture(LARGEST, pixels);
        while (picture.size > SMALLEST) {
            pictures.add(picture);
            picture = half(picture);
        }
        pictures.add(picture);
        return List.copyOf(pictures);
    }

    /// The same picture, half as large: every pixel is the average of four.
    private static Picture half(Picture large) {
        int size = large.size / 2;
        int[] small = new int[size * size];
        for (int row = 0; row < size; row++) {
            for (int column = 0; column < size; column++) {
                int at = 2 * row * large.size + 2 * column;
                small[row * size + column] = between(between(large.pixels[at], large.pixels[at + 1], 128),
                        between(large.pixels[at + large.size], large.pixels[at + large.size + 1], 128), 128);
            }
        }
        return new Picture(size, small);
    }

    /// The colors of a stick from one side to the other: light near the side of the lamp, and dark at the other side.
    static int[] stickShades(Color color) {
        int[] shades = new int[SHADES];
        for (int i = 0; i < SHADES; i++) {
            double x = 2 * (i + 0.5) / SHADES - 1;
            double z = Math.sqrt(1 - x * x);
            double light = 0.18 + 0.85 * Math.max(0, -0.55 * x + 0.8 * z);
            double shine = 0.3 * Math.pow(Math.max(0, -0.4 * x + 0.915 * z), 30);
            int argb = 0xFF;
            for (int own : new int[] {color.getRed(), color.getGreen(), color.getBlue()}) {
                argb = argb << 8 | (int) Math.clamp(own * light + 255 * shine, 0, 255);
            }
            shades[i] = argb;
        }
        return shades;
    }
}
