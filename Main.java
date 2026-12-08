import javax.swing.*;
import java.awt.*;

/**
 * Main class
 * Creates the SwingUtilities invoke later
 * Initializes the GamePanel object and adds sprites
 *
 * @author Purdue CS, Edward Jin
 * @version April 10, 2026
 */

public class Main {

    // Main method for the program
    public static void main(String[] args) {
        // Run the GUI
        createGUI();
    }

    /*
     * Declares the invokeLater()
     * Sets up the JFrame and GamePanel
     * Adds sprites to the GamePanel
     */
    private static void createGUI() {
        SwingUtilities.invokeLater(() -> {
            // Initialize JFrame
            JFrame frame = new JFrame("Sprite Example");

            // Initialize GamePanel to be a dark green
            GamePanel panel = new GamePanel(Color.decode("#2f7a30"));

            // Size the panel, not the frame. pack() then lets the frame hug the
            // panel exactly on every platform: no window insets eating content,
            // and no environment stretching the frame into blank regions.
            //
            // Derive the size from the usable screen area (getMaximumWindowBounds
            // respects taskbars/docks): height = min(900, 95% of available height),
            // width = height * 8/9 (the original 800:900 ratio).
            Rectangle avail = GraphicsEnvironment.getLocalGraphicsEnvironment()
                    .getMaximumWindowBounds();
            int height = Math.min(900, (int) Math.round(avail.height * 0.95));
            int width = (int) Math.round(height * 8.0 / 9.0);
            panel.setPreferredSize(new Dimension(width, height));

            // Set up the frame parameters and make visible
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            frame.add(panel);
            frame.pack();
            // Center after pack() so the frame's final (sized) dimensions are used.
            frame.setLocationRelativeTo(null);
            frame.setResizable(false);
            frame.setVisible(true);
        });
    }
}

