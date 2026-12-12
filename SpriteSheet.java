import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/**
 * SpriteSheet class
 * A window-free wrapper around a 64x64 PNG sprite sheet that holds a 2x2 grid
 * of 32x32 frames in reading order. It loads a PNG by filename via ImageIO,
 * slices the four frames with getSubimage((i % 2) * 32, (i / 2) * 32, 32, 32),
 * and exposes a frame accessor. A static loader returns null on any failure
 * so rendering can fall back to a vector token.
 *
 * This class deliberately uses no Swing imports: it depends only on
 * java.awt.image, java.io, and javax.imageio, so it can be exercised by the
 * window-free test suite.
 *
 * @author Edward Jin
 * @version December 2026
 */

class SpriteSheet {

    // Each sheet is a 2x2 grid of 32x32 frames.
    static final int FRAME_COUNT = 4;
    static final int FRAME_SIZE = 32;

    // The four 32x32 frames, in reading order (row-major).
    private final BufferedImage[] frames = new BufferedImage[FRAME_COUNT];

    /*
     * Slices the 64x64 source image into its four 32x32 frames. Frame i is
     * taken from getSubimage((i % 2) * 32, (i / 2) * 32, 32, 32): frames 0 and
     * 1 fill the top row (left to right), frames 2 and 3 fill the bottom row.
     */
    private SpriteSheet(BufferedImage sheet) {
        for (int i = 0; i < FRAME_COUNT; i++) {
            int fx = (i % 2) * FRAME_SIZE;
            int fy = (i / 2) * FRAME_SIZE;
            frames[i] = sheet.getSubimage(fx, fy, FRAME_SIZE, FRAME_SIZE);
        }
    }

    // Returns the frame at the given index (0-3); out-of-range indices throw.
    public BufferedImage getFrame(int index) {
        return frames[index];
    }

    // Number of frames in the sheet (always 4).
    public int frameCount() {
        return FRAME_COUNT;
    }

    // Pixel size of each frame (always 32).
    public int frameSize() {
        return FRAME_SIZE;
    }

    /*
     * Static loader: reads the PNG at the given filename (relative to the
     * working directory) and slices it into frames. Returns null when the file
     * is missing, unreadable, not a valid image, or not exactly 64x64 — the
     * signal rendering uses to fall back to a vector token. No exception ever
     * escapes this method.
     */
    public static SpriteSheet load(String filename) {
        try {
            BufferedImage img = ImageIO.read(new File(filename));
            if (img == null) {
                return null;
            }
            if (img.getWidth() != 2 * FRAME_SIZE || img.getHeight() != 2 * FRAME_SIZE) {
                return null;
            }
            // Re-render into a known ARGB canvas so getSubimage and transparency
            // behave predictably regardless of the source's internal type.
            BufferedImage argb = new BufferedImage(img.getWidth(), img.getHeight(),
                    BufferedImage.TYPE_INT_ARGB);
            argb.getGraphics().drawImage(img, 0, 0, null);
            return new SpriteSheet(argb);
        } catch (Exception e) {
            return null;
        }
    }
}
