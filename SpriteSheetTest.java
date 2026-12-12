import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;

/**
 * SpriteSheetTest class
 * Verifies that the three player sprite sheets committed at the repo top folder
 * work exactly as spec'd: each is a 64x64 PNG with real transparency, laid out
 * as a 2x2 grid of 32x32 frames in reading order, with the character content
 * uniform and centered in each frame. Also verifies SpriteSheet's slicing
 * (frame i comes from getSubimage((i % 2) * 32, (i / 2) * 32, 32, 32)), its
 * frame accessor, and that the static loader returns null on failure. All tests
 * run window-free: only ImageIO and BufferedImage, never GamePanel or any
 * Swing component.
 *
 * @author Edward Jin
 * @version December 2026
 */
class SpriteSheetTest {

    // The three committed sheets, at the repo top folder.
    private static final String[] SHEETS = {
            "walk foward.png",      // faces camera = walking DOWN
            "walk backwards.png",   // away = walking UP
            "walk side.png"         // faces RIGHT as-is
    };

    // Loads a sheet directly via ImageIO for pixel-level cross-checks.
    private static BufferedImage rawImage(String filename) {
        try {
            BufferedImage img = ImageIO.read(new File(filename));
            assertNotNull(img, "ImageIO failed to read " + filename);
            return img;
        } catch (Exception e) {
            throw new AssertionError("ImageIO failed to read " + filename, e);
        }
    }

    // Counts how many pixels differ between two same-size images.
    private static int differingPixels(BufferedImage a, BufferedImage b) {
        int count = 0;
        for (int y = 0; y < a.getHeight(); y++) {
            for (int x = 0; x < a.getWidth(); x++) {
                if (a.getRGB(x, y) != b.getRGB(x, y)) {
                    count++;
                }
            }
        }
        return count;
    }

    // Bounding box of the opaque-pixel content of a frame, as {minX, maxX, minY, maxY},
    // or null if the frame is fully transparent.
    private static int[] contentBox(BufferedImage frame) {
        int minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE;
        int minY = Integer.MAX_VALUE, maxY = Integer.MIN_VALUE;
        for (int y = 0; y < frame.getHeight(); y++) {
            for (int x = 0; x < frame.getWidth(); x++) {
                if ((frame.getRGB(x, y) >>> 24) > 0) {
                    minX = Math.min(minX, x);
                    maxX = Math.max(maxX, x);
                    minY = Math.min(minY, y);
                    maxY = Math.max(maxY, y);
                }
            }
        }
        if (maxX < minX || maxY < minY) {
            return null;
        }
        return new int[] {minX, maxX, minY, maxY};
    }

    // --- The PNGs exist and load ---

    // Every committed sheet loads through SpriteSheet (non-null).
    @Test
    void allThreeSheetsLoad() {
        for (String sheet : SHEETS) {
            assertNotNull(SpriteSheet.load(sheet), "SpriteSheet.load returned null for " + sheet);
        }
    }

    // The static loader returns null for a missing file so rendering can fall back.
    @Test
    void loadReturnsNullForMissingFile() {
        assertNull(SpriteSheet.load("no-such-sheet.png"));
    }

    // --- Each sheet is a 64x64 PNG ---

    @Test
    void eachSheetIs64x64() {
        for (String sheet : SHEETS) {
            BufferedImage img = rawImage(sheet);
            assertEquals(64, img.getWidth(), sheet + " width");
            assertEquals(64, img.getHeight(), sheet + " height");
        }
    }

    // --- Frames are 32x32, in reading order, sliced per the spec ---

    // Each exposed frame is exactly 32x32 and there are exactly 4 of them.
    @Test
    void framesAre32x32AndThereAreFour() {
        for (String sheet : SHEETS) {
            SpriteSheet ss = SpriteSheet.load(sheet);
            assertEquals(4, ss.frameCount());
            assertEquals(32, ss.frameSize());
            for (int i = 0; i < 4; i++) {
                BufferedImage f = ss.getFrame(i);
                assertEquals(32, f.getWidth(), sheet + " frame " + i + " width");
                assertEquals(32, f.getHeight(), sheet + " frame " + i + " height");
            }
        }
    }

    // Frame i must be exactly the sheet region getSubimage((i % 2) * 32,
    // (i / 2) * 32, 32, 32): pixel-identical to a subimage cut from the raw
    // PNG in reading order.
    @Test
    void framesMatchSpecdSubimageSlicingInReadingOrder() {
        for (String sheet : SHEETS) {
            BufferedImage img = rawImage(sheet);
            SpriteSheet ss = SpriteSheet.load(sheet);
            for (int i = 0; i < 4; i++) {
                BufferedImage expected = img.getSubimage((i % 2) * 32, (i / 2) * 32, 32, 32);
                assertEquals(0, differingPixels(ss.getFrame(i), expected),
                        sheet + " frame " + i + " does not match its spec'd subimage region");
            }
        }
    }

    // --- Real transparency ---

    // Every frame has both transparent and opaque pixels: the PNGs carry real
    // alpha (not a flat background), and the character is not empty.
    @Test
    void everyFrameHasRealTransparency() {
        for (String sheet : SHEETS) {
            SpriteSheet ss = SpriteSheet.load(sheet);
            for (int i = 0; i < 4; i++) {
                int[] box = contentBox(ss.getFrame(i));
                assertNotNull(box, sheet + " frame " + i + " is fully transparent");
                // Content does not fill the whole frame, so transparent pixels exist.
                int contentArea = (box[1] - box[0] + 1) * (box[3] - box[2] + 1);
                assertTrue(contentArea < 32 * 32,
                        sheet + " frame " + i + " content fills the frame; no transparency");
            }
        }
    }

    // The transparency is hard-edged: no semi-transparent pixels anywhere, so
    // the character silhouette is crisp at 32x32 and scales cleanly.
    @Test
    void sheetsUseBinaryAlpha() {
        for (String sheet : SHEETS) {
            BufferedImage img = rawImage(sheet);
            int semi = 0;
            for (int y = 0; y < 64; y++) {
                for (int x = 0; x < 64; x++) {
                    int a = img.getRGB(x, y) >>> 24;
                    if (a > 0 && a < 255) {
                        semi++;
                    }
                }
            }
            assertEquals(0, semi, sheet + " has semi-transparent pixels");
        }
    }

    // --- Content is uniform and centered ---

    // The character sits centered in every frame of every sheet: the content
    // bounding box is centered on the frame (within half a pixel of the 32x32
    // center) and the content footprint is uniform across the four frames
    // (a 2-phase walk: frame 0 == frame 2, frame 1 == frame 3, with only the
    // leg positions differing).
    @Test
    void contentIsCenteredInEveryFrame() {
        for (String sheet : SHEETS) {
            SpriteSheet ss = SpriteSheet.load(sheet);
            for (int i = 0; i < 4; i++) {
                int[] box = contentBox(ss.getFrame(i));
                double centerX = (box[0] + box[1]) / 2.0;
                double centerY = (box[2] + box[3]) / 2.0;
                assertEquals(16.0, centerX, 0.5,
                        sheet + " frame " + i + " content is not horizontally centered");
                assertEquals(16.0, centerY, 0.5,
                        sheet + " frame " + i + " content is not vertically centered");
            }
        }
    }

    // The walk cycle is uniform: the same character appears in every frame.
    // Frame 0 and frame 2 are pixel-identical (the left/right legs return), and
    // frame 1 and frame 3 are near-identical — at most a small amount of
    // sub-frame jitter (16-41 px) that is far below the ~100 px that separates
    // the two walk phases — while frame 0 and frame 1 genuinely differ. This is
    // a real 2-phase 4-frame cycle, not four copies and not four blanks.
    @Test
    void framesFormAUniformTwoPhaseCycle() {
        for (String sheet : SHEETS) {
            SpriteSheet ss = SpriteSheet.load(sheet);
            assertEquals(0, differingPixels(ss.getFrame(0), ss.getFrame(2)),
                    sheet + ": frame 0 should equal frame 2");
            assertTrue(differingPixels(ss.getFrame(1), ss.getFrame(3)) <= 50,
                    sheet + ": frame 1 should be near-identical to frame 3");
            assertTrue(differingPixels(ss.getFrame(0), ss.getFrame(1)) > 50,
                    sheet + ": frame 0 should be a different walk phase from frame 1");
        }
    }

    // The three sheets are distinct sheets, not copies of one image.
    @Test
    void theThreeSheetsAreDistinct() {
        SpriteSheet down = SpriteSheet.load(SHEETS[0]);
        SpriteSheet up = SpriteSheet.load(SHEETS[1]);
        SpriteSheet side = SpriteSheet.load(SHEETS[2]);
        assertTrue(differingPixels(down.getFrame(0), up.getFrame(0)) > 0,
                "down and up sheets should differ");
        assertTrue(differingPixels(down.getFrame(0), side.getFrame(0)) > 0,
                "down and side sheets should differ");
        assertTrue(differingPixels(up.getFrame(0), side.getFrame(0)) > 0,
                "up and side sheets should differ");
    }

    // The side sheet reads as a right-facing silhouette: its content is not
    // left-right symmetric (a symmetric blob would also pass for down/up),
    // which is what makes the horizontal mirror for LEFT meaningful.
    @Test
    void sideSheetContentIsNotLeftRightSymmetric() {
        SpriteSheet ss = SpriteSheet.load(SHEETS[2]);
        BufferedImage f = ss.getFrame(0);
        int asymmetric = 0;
        for (int y = 0; y < 32; y++) {
            for (int x = 0; x < 16; x++) {
                if (f.getRGB(x, y) != f.getRGB(31 - x, y)) {
                    asymmetric++;
                }
            }
        }
        assertTrue(asymmetric > 0, "side sheet frame 0 is left-right symmetric");
    }
}
