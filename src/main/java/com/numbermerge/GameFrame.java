package com.numbermerge;

import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.Font;
import java.math.BigInteger;

public class GameFrame extends JFrame {

    private Board board;
    private GamePanel gamePanel;
    private final JLabel scoreLabel = new JLabel("Score: 0");
    private final JLabel bestLabel = new JLabel("Best: 0");
    private final JLabel runningTotalLabel = new JLabel(" ");
    private final JButton backButton = new JButton("Back");
    private BigInteger bestScore = BigInteger.ZERO;

    public GameFrame() {
        super("Number Merge");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setResizable(false);
        setLayout(new BorderLayout());

        add(buildTopBar(), BorderLayout.NORTH);
        openSavedOrNewGame();

        pack();
        setLocationRelativeTo(null);
    }

    /** Resumes the autosave unless the player deliberately gives it up. The best score survives either way. */
    private void openSavedOrNewGame() {
        GameStorage.Loaded saved = GameStorage.load();
        if (saved == null) {
            startNewGame();
            return;
        }
        bestScore = saved.bestScore;
        if (promptContinue() || !confirmAbandon(saved.score)) {
            continueGame(saved);
        } else {
            startNewGame();
        }
    }

    private boolean promptContinue() {
        Object[] options = {"Continue", "New Game"};
        int choice = JOptionPane.showOptionDialog(
                this,
                "A saved game was found.",
                "Number Merge",
                JOptionPane.DEFAULT_OPTION,
                JOptionPane.QUESTION_MESSAGE,
                null,
                options,
                options[0]);
        // Only an explicit "New Game" gives up the save; closing the prompt continues it.
        return choice != 1;
    }

    private JPanel buildTopBar() {
        JPanel top = new JPanel(new BorderLayout());
        top.setBackground(new Color(0x1A1A1A));
        top.setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));

        JLabel title = new JLabel("Number Merge", SwingConstants.CENTER);
        title.setFont(title.getFont().deriveFont(Font.BOLD, 22f));
        title.setForeground(Color.WHITE);

        runningTotalLabel.setFont(runningTotalLabel.getFont().deriveFont(Font.BOLD, 16f));
        runningTotalLabel.setForeground(new Color(0xFF, 0xD1, 0x66));
        runningTotalLabel.setHorizontalAlignment(SwingConstants.RIGHT);

        JPanel titleRow = new JPanel(new BorderLayout());
        titleRow.setOpaque(false);
        titleRow.setBorder(BorderFactory.createEmptyBorder(0, 0, 8, 0));
        titleRow.add(title, BorderLayout.CENTER);
        titleRow.add(runningTotalLabel, BorderLayout.EAST);

        JPanel scoreRow = new JPanel(new FlowLayout(FlowLayout.CENTER, 14, 0));
        scoreRow.setOpaque(false);
        for (JLabel label : new JLabel[]{scoreLabel, bestLabel}) {
            label.setFont(label.getFont().deriveFont(Font.BOLD, 16f));
            label.setForeground(Color.WHITE);
            label.setHorizontalAlignment(SwingConstants.CENTER);
        }
        scoreRow.add(scoreLabel);
        scoreRow.add(bestLabel);

        backButton.setEnabled(false);
        backButton.addActionListener(e -> gamePanel.undo());

        JButton newGameButton = new JButton("New Game");
        newGameButton.addActionListener(e -> confirmNewGame());

        JPanel buttonRow = new JPanel(new FlowLayout(FlowLayout.CENTER, 14, 0));
        buttonRow.setOpaque(false);
        buttonRow.add(backButton);
        buttonRow.add(newGameButton);

        scoreRow.setAlignmentX(java.awt.Component.CENTER_ALIGNMENT);
        buttonRow.setAlignmentX(java.awt.Component.CENTER_ALIGNMENT);

        JPanel bottomRows = new JPanel();
        bottomRows.setOpaque(false);
        bottomRows.setLayout(new BoxLayout(bottomRows, BoxLayout.Y_AXIS));
        bottomRows.add(scoreRow);
        bottomRows.add(buttonRow);

        top.add(titleRow, BorderLayout.NORTH);
        top.add(bottomRows, BorderLayout.SOUTH);
        return top;
    }

    private void confirmNewGame() {
        if (confirmAbandon(board.getScore())) {
            startNewGame();
        }
    }

    /**
     * Asks before throwing away a game in progress, since starting over overwrites the
     * autosave. Anything but an explicit "Start New Game" counts as no.
     */
    private boolean confirmAbandon(BigInteger score) {
        if (score.signum() == 0) {
            return true; // Nothing merged yet, so there's no progress to lose.
        }
        Object[] options = {"Start New Game", "Keep Playing"};
        int choice = JOptionPane.showOptionDialog(
                this,
                "Start a new game?\nYour current game (score " + Ladder.formatApprox(score)
                        + ") will be lost.",
                "New Game",
                JOptionPane.DEFAULT_OPTION,
                JOptionPane.WARNING_MESSAGE,
                null,
                options,
                options[1]);
        return choice == 0;
    }

    private void startNewGame() {
        board = new Board();
        attachGamePanel();
    }

    private void continueGame(GameStorage.Loaded loaded) {
        board = new Board();
        board.loadState(loaded.rungIndices, loaded.score, loaded.highestEverRungIndex, loaded.windowFloor);
        attachGamePanel();
    }

    private void attachGamePanel() {
        if (gamePanel != null) {
            remove(gamePanel);
        }
        gamePanel = new GamePanel(board);
        gamePanel.setOnScoreChange(this::updateScore);
        gamePanel.setOnGameOver(this::showGameOver);
        gamePanel.setOnUndoAvailabilityChange(backButton::setEnabled);
        gamePanel.setOnChainPreviewChange(this::updateChainPreview);
        add(gamePanel, BorderLayout.CENTER);
        bestLabel.setText("Best: " + Ladder.formatApprox(bestScore));
        updateScore(board.getScore());
        backButton.setEnabled(false);
        revalidate();
        repaint();
    }

    private void updateScore(BigInteger score) {
        scoreLabel.setText("Score: " + Ladder.formatApprox(score));
        if (score.compareTo(bestScore) > 0) {
            bestScore = score;
            bestLabel.setText("Best: " + Ladder.formatApprox(bestScore));
        }
        autosave();
    }

    private void updateChainPreview(String label) {
        runningTotalLabel.setText(label == null ? " " : "→ " + label);
    }

    private void autosave() {
        try {
            GameStorage.save(board, bestScore);
        } catch (RuntimeException e) {
            // Autosave failures shouldn't interrupt play; the last successful save just
            // stays on disk as the fallback if the game later closes or crashes.
        }
    }

    private void showGameOver() {
        Object[] options = {"New Game", "Back", "Quit"};
        int choice = JOptionPane.showOptionDialog(
                this,
                "No more legal merges left!\nFinal score: " + board.getScore(),
                "Game Over",
                JOptionPane.DEFAULT_OPTION,
                JOptionPane.INFORMATION_MESSAGE,
                null,
                options,
                options[0]);
        if (choice == 0) {
            startNewGame();
        } else if (choice == 1) {
            gamePanel.undo();
        } else if (choice == 2) {
            System.exit(0);
        }
        // Dialog dismissed without a choice (e.g. Esc) - leave the frozen board as-is;
        // the New Game / Back buttons in the top bar still work.
    }
}
