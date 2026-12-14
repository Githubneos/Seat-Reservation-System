import java.nio.file.Path;
import java.nio.file.Paths;
import javax.swing.SwingUtilities;

public class Main {
    private static final String DEFAULT_FILE = "data/reservations.txt";

    public static void main(String[] args) {
        Path file = Paths.get(args.length > 0 ? args[0] : DEFAULT_FILE);
        SwingUtilities.invokeLater(() -> openWindow(file));
    }

    private static void openWindow(Path file) {
        ReservationFrame frame = new ReservationFrame(file);
        frame.setVisible(true);
        frame.showLoadWarnings();
    }
}
