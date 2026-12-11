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

            // Size the panel from the actual usable screen area at launch
            // (getMaximumWindowBounds respects taskbars/docks). pack() then lets the
            // frame hug the panel exactly on every platform. The scaling layout
            // renders correctly at any size, so the game fills whatever screen exists.
            Rectangle bounds = GraphicsEnvironment.getLocalGraphicsEnvironment()
                    .getMaximumWindowBounds();
            panel.setPreferredSize(bounds.getSize());

            // Set up the frame parameters and make visible
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            frame.add(panel);
            frame.pack();
            // Center after pack() so the frame's final (sized) dimensions are used.
            frame.setLocationRelativeTo(null);
            // Allow resizing: the layout derives everything from the panel's actual
            // size, so the game scales with the window instead of leaving blank regions.
            frame.setResizable(true);
            frame.setVisible(true);

            // The VNC screen tracks the viewer, so the desktop size can change while
            // the game is running. Poll the usable screen once a second and refit the
            // window only when the SCREEN size itself changes; the scaling layout in
            // GamePanel renders correctly at any size. We compare against the
            // last-seen screen size (not the frame size) so a deliberate manual
            // resize by the user is never overridden -- resizing the frame does not
            // change the screen, so no refit fires until the environment reshapes.
            final Dimension[] lastSeenScreen = { bounds.getSize() };
            new javax.swing.Timer(1000, ev -> {
                Rectangle screen = GraphicsEnvironment.getLocalGraphicsEnvironment()
                        .getMaximumWindowBounds();
                if (!screen.getSize().equals(lastSeenScreen[0])) {
                    lastSeenScreen[0] = screen.getSize();
                    frame.setSize(screen.getSize());
                }
            }).start();
        });
    }
}

