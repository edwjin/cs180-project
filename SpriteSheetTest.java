import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.File;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;

/**
 * SpriteSheetTest class
 * Verifies that all six committed sprite sheets at the repo top folder work
 * exactly as spec'd. The player's three sheets (walk_forward, walk_backwards,
 * walk_side) are 64x64 PNGs with real transparency laid out as a 2x2 grid of
 * 32x32 frames in reading order. The Bouncer's three sheets (bouncer_walk_
 * forward, bouncer_walk_back, bouncer_walk_side) are 32x64 PNGs with real
 * transparency laid out as a 1-column x 2-row sheet of 32x32 frames read top
 * to bottom: frame 0 (top) = stand, frame 1 (bottom) = dash.
 *
 * Also verifies SpriteSheet's slicing (frame i comes from
 * getSubimage((i % cols) * 32, (i / cols) * 32, 32, 32) where cols is the
 * sheet's column count), its frame accessors, that the loader accepts both
 * layouts, and that it returns null on failure. All tests run window-free:
 * only ImageIO and BufferedImage, never GamePanel or any Swing component.
 *
 * @author Edward Jin
 * @version December 2026
 */
class SpriteSheetTest {

    // The three committed player sheets, at the repo top folder (64x64, 4 frames).
    private static final String[] PLAYER_SHEETS = {
            "walk_forward.png",     // faces camera = walking DOWN
            "walk_backwards.png",   // away = walking UP
            "walk_side.png"         // faces RIGHT as-is
    };

    // The three committed Bouncer sheets, at the repo top folder (32x64, 2 frames).
    private static final String[] BOUNCER_SHEETS = {
            "bouncer_walk_forward.png", // faces camera = walking DOWN
            "bouncer_walk_back.png",    // away = walking UP
            "bouncer_walk_side.png"     // faces RIGHT as-is
    };

    // The art-pass tile sheets (Dec 14): a single-frame stairs and the
    // six-frame coin spin, both at the repo top folder.
    private static final String STAIRS_SHEET = "stairs.png";
    private static final String COIN_SPIN_SHEET = "coin spin.png";
    private static final String COIN_STACK_SHEET = "coin stack 2.png";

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

    // Column count of a sheet, derived from its pixel width (32px per column).
    private static int cols(BufferedImage img) {
        return img.getWidth() / 32;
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

    // Every committed sheet (all six) loads through SpriteSheet (non-null).
    @Test
    void allSixSheetsLoad() {
        for (String sheet : PLAYER_SHEETS) {
            assertNotNull(SpriteSheet.load(sheet), "SpriteSheet.load returned null for " + sheet);
        }
        for (String sheet : BOUNCER_SHEETS) {
            assertNotNull(SpriteSheet.load(sheet), "SpriteSheet.load returned null for " + sheet);
        }
    }

    // The static loader returns null for a missing file so rendering can fall back.
    @Test
    void loadReturnsNullForMissingFile() {
        assertNull(SpriteSheet.load("no-such-sheet.png"));
    }

    // The loader rejects a sheet whose layout is neither 64x64 nor 32x64.
    @Test
    void loadReturnsNullForWrongDimensions() {
        // Build a 48x48 ARGB image (not 2x2 of 32 nor 1x2 of 32) on disk, load,
        // and confirm the loader declines it.
        try {
            File f = File.createTempFile("badsheet", ".png");
            f.deleteOnExit();
            BufferedImage bad = new BufferedImage(48, 48, BufferedImage.TYPE_INT_ARGB);
            ImageIO.write(bad, "png", f);
            assertNull(SpriteSheet.load(f.getPath()), "loader should reject a 48x48 sheet");
        } catch (Exception e) {
            throw new AssertionError("failed to write temp bad sheet", e);
        }
    }

    // --- Each sheet is the correct pixel size ---

    @Test
    void eachPlayerSheetIs64x64() {
        for (String sheet : PLAYER_SHEETS) {
            BufferedImage img = rawImage(sheet);
            assertEquals(64, img.getWidth(), sheet + " width");
            assertEquals(64, img.getHeight(), sheet + " height");
        }
    }

    @Test
    void eachBouncerSheetIs32x64() {
        for (String sheet : BOUNCER_SHEETS) {
            BufferedImage img = rawImage(sheet);
            assertEquals(32, img.getWidth(), sheet + " width");
            assertEquals(64, img.getHeight(), sheet + " height");
        }
    }

    // --- Frames are 32x32, in the correct count, sliced per the spec ---

    // Player sheets expose exactly four 32x32 frames; Bouncer sheets expose
    // exactly two.
    @Test
    void framesAre32x32AndCorrectCount() {
        for (String sheet : PLAYER_SHEETS) {
            SpriteSheet ss = SpriteSheet.load(sheet);
            assertEquals(4, ss.frameCount(), sheet + " frame count");
            assertEquals(32, ss.frameSize());
            for (int i = 0; i < 4; i++) {
                BufferedImage f = ss.getFrame(i);
                assertEquals(32, f.getWidth(), sheet + " frame " + i + " width");
                assertEquals(32, f.getHeight(), sheet + " frame " + i + " height");
            }
        }
        for (String sheet : BOUNCER_SHEETS) {
            SpriteSheet ss = SpriteSheet.load(sheet);
            assertEquals(2, ss.frameCount(), sheet + " frame count");
            assertEquals(32, ss.frameSize());
            for (int i = 0; i < 2; i++) {
                BufferedImage f = ss.getFrame(i);
                assertEquals(32, f.getWidth(), sheet + " frame " + i + " width");
                assertEquals(32, f.getHeight(), sheet + " frame " + i + " height");
            }
        }
    }

    // Frame i must be exactly the sheet region getSubimage((i % cols) * 32,
    // (i / cols) * 32, 32, 32), where cols is the sheet's column count: pixel-
    // identical to a subimage cut from the raw PNG in reading order. This covers
    // both the 2-column player layout and the 1-column Bouncer layout.
    @Test
    void framesMatchSpecdSubimageSlicingInReadingOrder() {
        String[] all = new String[PLAYER_SHEETS.length + BOUNCER_SHEETS.length];
        System.arraycopy(PLAYER_SHEETS, 0, all, 0, PLAYER_SHEETS.length);
        System.arraycopy(BOUNCER_SHEETS, 0, all, PLAYER_SHEETS.length, BOUNCER_SHEETS.length);
        for (String sheet : all) {
            BufferedImage img = rawImage(sheet);
            int c = cols(img);
            SpriteSheet ss = SpriteSheet.load(sheet);
            for (int i = 0; i < ss.frameCount(); i++) {
                BufferedImage expected = img.getSubimage((i % c) * 32, (i / c) * 32, 32, 32);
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
        String[] all = new String[PLAYER_SHEETS.length + BOUNCER_SHEETS.length];
        System.arraycopy(PLAYER_SHEETS, 0, all, 0, PLAYER_SHEETS.length);
        System.arraycopy(BOUNCER_SHEETS, 0, all, PLAYER_SHEETS.length, BOUNCER_SHEETS.length);
        for (String sheet : all) {
            SpriteSheet ss = SpriteSheet.load(sheet);
            for (int i = 0; i < ss.frameCount(); i++) {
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
        String[] all = new String[PLAYER_SHEETS.length + BOUNCER_SHEETS.length];
        System.arraycopy(PLAYER_SHEETS, 0, all, 0, PLAYER_SHEETS.length);
        System.arraycopy(BOUNCER_SHEETS, 0, all, PLAYER_SHEETS.length, BOUNCER_SHEETS.length);
        for (String sheet : all) {
            BufferedImage img = rawImage(sheet);
            int semi = 0;
            for (int y = 0; y < img.getHeight(); y++) {
                for (int x = 0; x < img.getWidth(); x++) {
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
    // bounding box is centered on the frame (within one pixel of the 32x32
    // center).
    @Test
    void contentIsCenteredInEveryFrame() {
        String[] all = new String[PLAYER_SHEETS.length + BOUNCER_SHEETS.length];
        System.arraycopy(PLAYER_SHEETS, 0, all, 0, PLAYER_SHEETS.length);
        System.arraycopy(BOUNCER_SHEETS, 0, all, PLAYER_SHEETS.length, BOUNCER_SHEETS.length);
        for (String sheet : all) {
            SpriteSheet ss = SpriteSheet.load(sheet);
            for (int i = 0; i < ss.frameCount(); i++) {
                int[] box = contentBox(ss.getFrame(i));
                double centerX = (box[0] + box[1]) / 2.0;
                double centerY = (box[2] + box[3]) / 2.0;
                assertEquals(16.0, centerX, 1.0,
                        sheet + " frame " + i + " content is not horizontally centered");
                assertEquals(16.0, centerY, 1.0,
                        sheet + " frame " + i + " content is not vertically centered");
            }
        }
    }

    // --- Frame semantics ---

    // The Bouncer's two frames are a two-state sprite, not a 4-frame walk cycle:
    // frame 0 (stand) and frame 1 (dash) must genuinely differ, so the
    // sliding->dash / at-rest->stand draw policy is meaningful.
    @Test
    void bouncerStandAndDashFramesDiffer() {
        for (String sheet : BOUNCER_SHEETS) {
            SpriteSheet ss = SpriteSheet.load(sheet);
            assertTrue(differingPixels(ss.getFrame(0), ss.getFrame(1)) > 50,
                    sheet + ": frame 0 (stand) should differ from frame 1 (dash)");
        }
    }

    // The player's walk cycle is uniform: the same character appears in every
    // frame. Frame 0 and frame 2 are pixel-identical (the left/right legs
    // return), and frame 1 and frame 3 are near-identical — at most a small
    // amount of sub-frame jitter (16-41 px) that is far below the ~100 px that
    // separates the two walk phases — while frame 0 and frame 1 genuinely
    // differ. This is a real 2-phase 4-frame cycle, not four copies and not
    // four blanks.
    @Test
    void playerFramesFormAUniformTwoPhaseCycle() {
        for (String sheet : PLAYER_SHEETS) {
            SpriteSheet ss = SpriteSheet.load(sheet);
            assertEquals(0, differingPixels(ss.getFrame(0), ss.getFrame(2)),
                    sheet + ": frame 0 should equal frame 2");
            assertTrue(differingPixels(ss.getFrame(1), ss.getFrame(3)) <= 50,
                    sheet + ": frame 1 should be near-identical to frame 3");
            assertTrue(differingPixels(ss.getFrame(0), ss.getFrame(1)) > 50,
                    sheet + ": frame 0 should be a different walk phase from frame 1");
        }
    }

    // --- The art-pass tile sheets (Dec 14) ---

    // The stairs is a single 32x32 frame; the coin spin is a 64x96 2x3 grid.
    @Test
    void tileSheetsLoadWithExpectedLayouts() {
        SpriteSheet stairs = SpriteSheet.load(STAIRS_SHEET);
        assertNotNull(stairs, "stairs.png should load");
        assertEquals(1, stairs.frameCount());
        BufferedImage rawStairs = rawImage(STAIRS_SHEET);
        assertEquals(32, rawStairs.getWidth());
        assertEquals(32, rawStairs.getHeight());

        SpriteSheet spin = SpriteSheet.load(COIN_SPIN_SHEET);
        assertNotNull(spin, "coin spin.png should load");
        assertEquals(6, spin.frameCount());
        BufferedImage rawSpin = rawImage(COIN_SPIN_SHEET);
        assertEquals(64, rawSpin.getWidth());
        assertEquals(96, rawSpin.getHeight());
    }

    // The coin spin slices in reading order (left-to-right, top-to-bottom),
    // and it is a real animation: the mid-spin frame differs from the start.
    @Test
    void coinSpinSlicesInReadingOrderAndAnimates() {
        BufferedImage img = rawImage(COIN_SPIN_SHEET);
        int c = cols(img);
        SpriteSheet ss = SpriteSheet.load(COIN_SPIN_SHEET);
        for (int i = 0; i < ss.frameCount(); i++) {
            BufferedImage expected = img.getSubimage((i % c) * 32, (i / c) * 32, 32, 32);
            assertEquals(0, differingPixels(ss.getFrame(i), expected),
                    "coin spin frame " + i + " does not match its spec'd subimage region");
        }
        assertTrue(differingPixels(ss.getFrame(0), ss.getFrame(3)) > 0,
                "coin spin frame 3 should differ from frame 0 (it is an animation)");
    }

    // The blocker chip stack is a single 32x32 frame and - the whole point of
    // the redesign - reads nothing like the spinning pickup coin.
    @Test
    void coinStackLoadsAndDiffersFromPickupCoin() {
        SpriteSheet stack = SpriteSheet.load(COIN_STACK_SHEET);
        assertNotNull(stack, "coin stack 2.png should load");
        assertEquals(1, stack.frameCount());
        BufferedImage raw = rawImage(COIN_STACK_SHEET);
        assertEquals(32, raw.getWidth());
        assertEquals(32, raw.getHeight());

        SpriteSheet spin = SpriteSheet.load(COIN_SPIN_SHEET);
        assertTrue(differingPixels(stack.getFrame(0), spin.getFrame(0)) > 50,
                "blocker stack should read clearly different from the pickup coin");
    }

    // --- The sheets are distinct assets, not copies of one image ---

    // Within each family (player, Bouncer) the three directional sheets differ
    // from one another, and the Bouncer family differs from the player family
    // (the two are genuinely different characters).
    @Test
    void theSheetsAreDistinct() {
        SpriteSheet pDown = SpriteSheet.load(PLAYER_SHEETS[0]);
        SpriteSheet pUp = SpriteSheet.load(PLAYER_SHEETS[1]);
        SpriteSheet pSide = SpriteSheet.load(PLAYER_SHEETS[2]);
        assertTrue(differingPixels(pDown.getFrame(0), pUp.getFrame(0)) > 0,
                "player down and up sheets should differ");
        assertTrue(differingPixels(pDown.getFrame(0), pSide.getFrame(0)) > 0,
                "player down and side sheets should differ");
        assertTrue(differingPixels(pUp.getFrame(0), pSide.getFrame(0)) > 0,
                "player up and side sheets should differ");

        SpriteSheet bDown = SpriteSheet.load(BOUNCER_SHEETS[0]);
        SpriteSheet bUp = SpriteSheet.load(BOUNCER_SHEETS[1]);
        SpriteSheet bSide = SpriteSheet.load(BOUNCER_SHEETS[2]);
        assertTrue(differingPixels(bDown.getFrame(0), bUp.getFrame(0)) > 0,
                "bouncer down and up sheets should differ");
        assertTrue(differingPixels(bDown.getFrame(0), bSide.getFrame(0)) > 0,
                "bouncer down and side sheets should differ");
        assertTrue(differingPixels(bUp.getFrame(0), bSide.getFrame(0)) > 0,
                "bouncer up and side sheets should differ");

        // Cross-family: the Bouncer is a different character than the player.
        assertTrue(differingPixels(pDown.getFrame(0), bDown.getFrame(0)) > 0,
                "player and bouncer stand frames should differ");
    }

    // The side sheet reads as a right-facing silhouette: its content is not
    // left-right symmetric (a symmetric blob would also pass for down/up),
    // which is what makes the horizontal mirror for LEFT meaningful. Checked for
    // both the player's and the Bouncer's side sheets.
    @Test
    void sideSheetContentIsNotLeftRightSymmetric() {
        for (String sheet : new String[] {PLAYER_SHEETS[2], BOUNCER_SHEETS[2]}) {
            SpriteSheet ss = SpriteSheet.load(sheet);
            BufferedImage f = ss.getFrame(0);
            int asymmetric = 0;
            for (int y = 0; y < 32; y++) {
                for (int x = 0; x < 16; x++) {
                    if (f.getRGB(x, y) != f.getRGB(31 - x, y)) {
                        asymmetric++;
                    }
                }
            }
            assertTrue(asymmetric > 0, sheet + " frame 0 is left-right symmetric");
        }
    }
}
