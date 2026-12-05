import javax.swing.*;
import java.awt.*;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.util.Random;

/**
 * GamePanel class
 * A class that extends JPanel
 * Constructor sets background color, creates the board and player, and starts an animation timer
 *
 * @author Purdue CS, Edward Jin
 * @version December 2026
 */

class GamePanel extends JPanel {
    // The board grid and the player; GamePanel only reads and draws them
    private final Board board;
    private final Player player;

    // The shared card deck; the key handler needs access to it.
    private final Deck deck;

    public GamePanel(Color color) {
        setFocusable(true);
        setBackground(color);

        // Initialize the board, player, and the shared deck, then deal the hand.
        board = new Board();
        player = new Player();
        deck = new Deck(new Random());
        player.dealInitialHand(deck);

        // Arrow keys move the player (only changes state; the timer repaint covers visuals)
        addKeyListener(new KeyAdapter() {
            public void keyPressed(KeyEvent e) {
                switch (e.getKeyCode()) {
                    case KeyEvent.VK_UP:
                        player.move(board, -1, 0);
                        break;
                    case KeyEvent.VK_DOWN:
                        player.move(board, 1, 0);
                        break;
                    case KeyEvent.VK_LEFT:
                        player.move(board, 0, -1);
                        break;
                    case KeyEvent.VK_RIGHT:
                        player.move(board, 0, 1);
                        break;
                    case KeyEvent.VK_ENTER:
                        player.endTurn();
                        player.startTurn(deck);
                        break;
                    case KeyEvent.VK_1:
                        player.cycle(deck, 0);
                        break;
                    case KeyEvent.VK_2:
                        player.cycle(deck, 1);
                        break;
                    case KeyEvent.VK_3:
                        player.cycle(deck, 2);
                        break;
                    case KeyEvent.VK_4:
                        player.cycle(deck, 3);
                        break;
                    default:
                        break;
                }
            }
        });

        // Sets a basic time that calls repaint on a set interval
        new Timer(64, e -> {
            repaint();
        }).start();
    }

    // Method that draws the board and player every time repaint is called by the timer
    protected void paintComponent(Graphics g) {
        // This super call is required!
        super.paintComponent(g);
        Graphics2D g2d = (Graphics2D) g;
        int cellW = getWidth() / Board.SIZE;
        int cellH = getHeight() / Board.SIZE;

        // Draw each tile; the tile border acts as the grid line
        for (int row = 0; row < Board.SIZE; row++) {
            for (int col = 0; col < Board.SIZE; col++) {
                drawTile(g2d, board.getTile(row, col), col * cellW, row * cellH, cellW, cellH);
            }
        }

        // Draw the player on top of the board
        player.draw(g2d, player.getCol() * cellW, player.getRow() * cellH, cellW, cellH);

        // Minimal counters in the top-left corner (AP, HP, coins)
        g2d.setColor(Color.BLACK);
        g2d.drawString("AP: " + player.getActionPoints(), 6, 16);
        g2d.drawString("HP: " + player.getHealth(), 6, 32);
        g2d.drawString("Coins: " + player.getCoins(), 6, 48);
    }

    /*
     * Draws a single tile with a simple placeholder design for its type.
     * The rectangle outline serves as the grid line for that cell.
     */
    private void drawTile(Graphics2D g, Board.TileType type, int x, int y, int w, int h) {
        // Fill background per tile type, then draw the border (grid line)
        switch (type) {
            case FLOOR:
                g.setColor(Color.decode("#2f7a30"));
                break;
            case TABLE:
                g.setColor(Color.decode("#8b5a2b"));
                break;
            case SPIKE:
                g.setColor(Color.decode("#6e1423"));
                break;
            case COIN:
                g.setColor(Color.decode("#d4af37"));
                break;
            default:
                g.setColor(Color.decode("#2f7a30"));
        }
        g.fillRect(x, y, w, h);
        g.setColor(Color.BLACK);
        g.drawRect(x, y, w, h);

        // Simple placeholder marks to distinguish non-floor tiles
        int inset = Math.min(w, h) / 4;
        switch (type) {
            case SPIKE:
                // Triangle spike
                int[] xs = {x + w / 2, x + inset, x + w - inset};
                int[] ys = {y + inset, y + h - inset, y + h - inset};
                g.setColor(Color.WHITE);
                g.fillPolygon(xs, ys, 3);
                break;
            case COIN:
                // Circle coin
                g.setColor(Color.decode("#b8860b"));
                g.fillOval(x + inset, y + inset, w - 2 * inset, h - 2 * inset);
                break;
            case TABLE:
                // Inner rounded rectangle to suggest a table surface
                g.setColor(Color.decode("#5c3a17"));
                g.fillRect(x + inset, y + inset, w - 2 * inset, h - 2 * inset);
                break;
            default:
                // FLOOR: leave plain
                break;
        }
    }

}


