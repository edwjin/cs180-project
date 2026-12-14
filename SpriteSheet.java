import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/**
 * SpriteSheet class
 * A window-free wrapper around a PNG sprite sheet made of 32x32 frames with
 * real alpha, laid out in a small grid and sliced in reading order (top row
 * left-to-right, then bottom row). Two layouts are supported:
 *
 *   - 64x64 -> a 2-column x 2-row grid -> 4 frames (the player's walk cycle)
 *   - 32x64 -> a 1-column x 2-row grid -> 2 frames (top = frame 0 = stand,
 *     bottom = frame 1 = dash), the Bouncer's two-state sprite
 *
 * It loads a PNG by filename via ImageIO, slices the frames with
 * getSubimage((i % cols) * 32, (i / cols) * 32, 32, 32) (frame i read top to
 * bottom within each column), and exposes a frame accessor plus the frame
 * count and size. A static loader returns null on any failure so rendering can
 * fall back to a vector token.
 *
 * This class deliberately uses no Swing imports: it depends only on
 * java.awt.image, java.io, and javax.imageio, so it can be exercised by the
 * window-free test suite.
 *
 * @author Edward Jin
 * @version December 2026
 */

class SpriteSheet {

    // Pixel size of each frame (always 32).
    static final int FRAME_SIZE = 32;

    // The 32x32 frames, in reading order (row-major).
    private final BufferedImage[] frames;

    // Grid dimensions derived from the source image at construction.
    private final int cols;
    private final int rows;

    /*
     * Slices the source image into its 32x32 frames in reading order. Frame i
     * is taken from getSubimage((i % cols) * 32, (i / cols) * 32, 32, 32): for
     * the 2x2 layout frames 0 and 1 fill the top row and 2 and 3 the bottom
     * row; for the 1x2 layout frame 0 is the top 32x32 and frame 1 the bottom.
     */
    private SpriteSheet(BufferedImage sheet) {
        this.cols = sheet.getWidth() / FRAME_SIZE;
        this.rows = sheet.getHeight() / FRAME_SIZE;
        this.frames = new BufferedImage[cols * rows];
        for (int i = 0; i < frames.length; i++) {
            int fx = (i % cols) * FRAME_SIZE;
            int fy = (i / cols) * FRAME_SIZE;
            frames[i] = sheet.getSubimage(fx, fy, FRAME_SIZE, FRAME_SIZE);
        }
    }

    // Returns the frame at the given index; out-of-range indices throw.
    public BufferedImage getFrame(int index) {
        return frames[index];
    }

    // Number of frames in the sheet (4 for a 2x2 layout, 2 for a 1x2 layout).
    public int frameCount() {
        return frames.length;
    }

    // Pixel size of each frame (always 32).
    public int frameSize() {
        return FRAME_SIZE;
    }

    /*
     * Static loader: reads the PNG by name, first from the classpath (so the
     * images can be bundled inside a jar / jpackage app), falling back to a
     * file relative to the working directory (the dev flow). Slices it into
     * frames. Returns null when the image is missing, unreadable, not a valid
     * image, or not a supported layout (exactly 64x64 or exactly 32x64) — the
     * signal rendering uses to fall back to a vector token. No exception ever
     * escapes this method.
     */
    public static SpriteSheet load(String filename) {
        try {
            java.net.URL bundled = SpriteSheet.class.getResource("/" + filename);
            BufferedImage img = (bundled != null)
                    ? ImageIO.read(bundled)
                    : ImageIO.read(new File(filename));
            if (img == null) {
                return null;
            }
            int w = img.getWidth();
            int h = img.getHeight();
            boolean isGrid2x2 = (w == 2 * FRAME_SIZE && h == 2 * FRAME_SIZE);
            boolean isColumn1x2 = (w == FRAME_SIZE && h == 2 * FRAME_SIZE);
            if (!isGrid2x2 && !isColumn1x2) {
                return null;
            }
            // Re-render into a known ARGB canvas so getSubimage and transparency
            // behave predictably regardless of the source's internal type.
            BufferedImage argb = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
            argb.getGraphics().drawImage(img, 0, 0, null);
            return new SpriteSheet(argb);
        } catch (Exception e) {
            return null;
        }
    }

    /*
     * Wraps a single frame of an existing sheet as its own static sheet. The
     * result has frameCount() == 1, so a unit drawing it renders that fixed
     * frame whether sliding or at rest — a static view of one cell. Used to
     * give the Dealer one fixed image per facing. Does not alter the source.
     */
    static SpriteSheet fixedFrame(SpriteSheet source, int frameIndex) {
        return new SpriteSheet(source.getFrame(frameIndex));
    }
}
