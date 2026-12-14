import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;

public class ReservationFrame extends JFrame {
    private static final long serialVersionUID = 1L;
    private static final int ROWS = 5;
    private static final int COLUMNS = 6;
    private static final String PREMIUM = "Premium";
    private static final String STANDARD = "Standard";
    private static final String ECONOMY = "Economy";
    private static final int FIELD_COUNT = 5;
    private static final Color AVAILABLE_COLOR = new Color(172, 224, 175);
    private static final Color RESERVED_COLOR = new Color(244, 167, 160);
    private static final Color SELECTED_COLOR = new Color(25, 80, 200);
    private static final String[] SUMMARY_TITLES = {
        "Total seats", "Reserved seats", "Available seats", "Total revenue",
        "Premium reservations", "Standard reservations", "Economy reservations",
        "Premium revenue", "Standard revenue", "Economy revenue"
    };

    private final Seat[][] seats = new Seat[ROWS][COLUMNS];
    private final transient Path file;
    private final transient List<String> loadWarnings;
    private boolean changesAllowed = true;
    private final JButton[][] seatButtons = new JButton[ROWS][COLUMNS];
    private final JLabel[] summaryValues = new JLabel[SUMMARY_TITLES.length];
    private final JTextField seatField = new JTextField(16);
    private final JTextField searchField = new JTextField(16);
    private final JLabel statusLabel = new JLabel("Click a seat or type a seat number.");

    public ReservationFrame(Path file) {
        super("Theater Seat Reservation System");
        this.file = file;
        initializeSeats();
        loadWarnings = loadReservations();
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLayout(new BorderLayout(10, 10));
        setJMenuBar(createMenuBar());
        add(createSeatPanel(), BorderLayout.CENTER);
        add(createSummaryPanel(), BorderLayout.EAST);
        add(createControlPanel(), BorderLayout.SOUTH);
        refreshDisplay();
        pack();
        setMinimumSize(getSize());
        setLocationRelativeTo(null);
    }

    private void initializeSeats() {
        for (int row = 0; row < ROWS; row++) {
            for (int column = 0; column < COLUMNS; column++) {
                String number = (row + 1) + String.valueOf((char) ('A' + column));
                String category = categoryForRow(row + 1);
                seats[row][column] = new Seat(number, category, priceFor(category));
            }
        }
    }

    private static String categoryForRow(int row) {
        if (row <= 2) {
            return PREMIUM;
        } else if (row <= 4) {
            return STANDARD;
        }
        return ECONOMY;
    }

    private static double priceFor(String category) {
        switch (category) {
            case PREMIUM:
                return 25.00;
            case STANDARD:
                return 18.00;
            case ECONOMY:
                return 12.00;
            default:
                throw new IllegalArgumentException("Unknown category: " + category);
        }
    }

    private List<Seat> getAllSeats() {
        List<Seat> all = new ArrayList<>();
        for (Seat[] row : seats) {
            for (Seat seat : row) {
                all.add(seat);
            }
        }
        return all;
    }

    private Seat findSeat(String seatNumber) {
        String wanted = seatNumber.trim().toUpperCase(Locale.ROOT);
        for (Seat seat : getAllSeats()) {
            if (seat.getSeatNumber().equals(wanted)) {
                return seat;
            }
        }
        return null;
    }

    private static List<String> parseSeatList(String text) {
        Set<String> numbers = new LinkedHashSet<>();
        for (String part : text.split("[,\\s]+")) {
            if (!part.isEmpty()) {
                numbers.add(part.toUpperCase(Locale.ROOT));
            }
        }
        return new ArrayList<>(numbers);
    }

    private List<Seat> lookUp(List<String> numbers) {
        if (numbers.isEmpty()) {
            throw new IllegalArgumentException("Click a seat or type a seat number first.");
        }
        List<Seat> found = new ArrayList<>();
        for (String number : numbers) {
            Seat seat = findSeat(number);
            if (seat == null) {
                throw new IllegalArgumentException("Seat " + number + " does not exist.");
            }
            found.add(seat);
        }
        return found;
    }

    private void requireChangesAllowed() {
        if (!changesAllowed) {
            throw new IllegalStateException(
                    "Changes are turned off because the reservation file had a problem. "
                    + "Fix the file and restart.");
        }
    }

    private List<Seat> checkCanReserve(List<String> numbers) {
        requireChangesAllowed();
        List<Seat> chosen = lookUp(numbers);
        for (Seat seat : chosen) {
            if (seat.isReserved()) {
                throw new IllegalStateException(
                        "Seat " + seat.getSeatNumber() + " is already reserved.");
            }
        }
        return chosen;
    }

    private List<Seat> checkCanCancel(List<String> numbers) {
        requireChangesAllowed();
        List<Seat> chosen = lookUp(numbers);
        for (Seat seat : chosen) {
            if (!seat.isReserved()) {
                throw new IllegalStateException(
                        "Seat " + seat.getSeatNumber() + " is not reserved.");
            }
        }
        return chosen;
    }

    private List<Seat> reserveSeats(List<String> numbers, String customerName) throws IOException {
        List<Seat> chosen = checkCanReserve(numbers);
        String name = Seat.cleanName(customerName);
        String confirmation = UUID.randomUUID().toString().substring(0, 6).toUpperCase(Locale.ROOT);
        List<Seat> before = copyOf(chosen);
        for (Seat seat : chosen) {
            seat.reserve(name, LocalDate.now(), confirmation);
        }
        saveOrUndo(chosen, before);
        return chosen;
    }

    private void cancelSeats(List<String> numbers) throws IOException {
        List<Seat> chosen = checkCanCancel(numbers);
        List<Seat> before = copyOf(chosen);
        for (Seat seat : chosen) {
            seat.cancel();
        }
        saveOrUndo(chosen, before);
    }

    private void clearSeats() throws IOException {
        requireChangesAllowed();
        List<Seat> all = getAllSeats();
        List<Seat> before = copyOf(all);
        for (Seat seat : all) {
            if (seat.isReserved()) {
                seat.cancel();
            }
        }
        saveOrUndo(all, before);
    }

    private List<Seat> copyOf(List<Seat> originals) {
        List<Seat> copies = new ArrayList<>();
        for (Seat seat : originals) {
            copies.add(new Seat(seat));
        }
        return copies;
    }

    private void saveOrUndo(List<Seat> changed, List<Seat> before) throws IOException {
        try {
            saveReservations();
        } catch (IOException e) {
            for (int i = 0; i < changed.size(); i++) {
                changed.get(i).restore(before.get(i));
            }
            throw e;
        }
    }

    private List<Seat> findMatches(String query) {
        List<Seat> matches = new ArrayList<>();
        Seat exact = findSeat(query);
        if (exact != null) {
            matches.add(exact);
            return matches;
        }
        String wanted = query.trim().toLowerCase(Locale.ROOT);
        if (wanted.isEmpty()) {
            return matches;
        }
        for (Seat seat : getAllSeats()) {
            if (seat.isReserved()
                    && seat.getCustomerName().toLowerCase(Locale.ROOT).contains(wanted)) {
                matches.add(seat);
            }
        }
        return matches;
    }

    private int getTotalSeats() {
        return ROWS * COLUMNS;
    }

    private int getReservedCount() {
        int count = 0;
        for (Seat seat : getAllSeats()) {
            if (seat.isReserved()) {
                count++;
            }
        }
        return count;
    }

    private int getReservedCount(String category) {
        int count = 0;
        for (Seat seat : getAllSeats()) {
            if (seat.isReserved() && seat.getCategory().equals(category)) {
                count++;
            }
        }
        return count;
    }

    private double getRevenue() {
        double total = 0;
        for (Seat seat : getAllSeats()) {
            if (seat.isReserved()) {
                total += seat.getPrice();
            }
        }
        return total;
    }

    private double getRevenue(String category) {
        double total = 0;
        for (Seat seat : getAllSeats()) {
            if (seat.isReserved() && seat.getCategory().equals(category)) {
                total += seat.getPrice();
            }
        }
        return total;
    }

    private List<String> loadReservations() {
        List<String> warnings = new ArrayList<>();
        try {
            warnings.addAll(readReservations());
        } catch (IOException e) {
            changesAllowed = false;
            warnings.add("Could not read " + file + " (" + e + ").");
            warnings.add("Changes are turned off so the file is not overwritten.");
            return warnings;
        }
        if (!warnings.isEmpty()) {
            try {
                warnings.add(0, "A copy of the original file was saved as " + backupFile());
            } catch (IOException e) {
                changesAllowed = false;
                warnings.add(0, "Could not back up the file, so changes are turned off.");
            }
        }
        return warnings;
    }

    private List<String> readReservations() throws IOException {
        List<String> warnings = new ArrayList<>();
        List<String> lines;
        try {
            lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        } catch (NoSuchFileException e) {
            return warnings;
        }
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i).replace("﻿", "").trim();
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            try {
                loadRecord(line);
            } catch (IllegalArgumentException | IllegalStateException e) {
                warnings.add("Line " + (i + 1) + " skipped: " + e.getMessage());
            }
        }
        return warnings;
    }

    private void loadRecord(String line) {
        String[] parts = line.split(",", FIELD_COUNT);
        if (parts.length < FIELD_COUNT) {
            throw new IllegalArgumentException("incomplete record.");
        }
        Seat seat = findSeat(parts[0]);
        if (seat == null) {
            throw new IllegalArgumentException("unknown seat '" + parts[0] + "'.");
        }
        checkPrice(parts[1].trim(), seat);
        LocalDate date = parseDate(parts[2].trim());
        String confirmation = parts[3].trim();
        if (!confirmation.matches("[A-Za-z0-9]{1,12}")) {
            throw new IllegalArgumentException("invalid confirmation number.");
        }
        seat.reserve(parts[4], date, confirmation);
    }

    private void checkPrice(String text, Seat seat) {
        double price;
        try {
            price = Double.parseDouble(text);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("invalid price '" + text + "'.");
        }
        boolean matches = Math.abs(price - seat.getPrice()) < 0.001;
        if (!matches) {
            throw new IllegalArgumentException(
                    "price " + text + " is wrong for seat " + seat.getSeatNumber() + ".");
        }
    }

    private LocalDate parseDate(String text) {
        try {
            return LocalDate.parse(text);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("invalid date '" + text + "'.");
        }
    }

    private void saveReservations() throws IOException {
        List<String> lines = new ArrayList<>();
        for (Seat seat : getAllSeats()) {
            if (seat.isReserved()) {
                lines.add(String.format(Locale.US, "%s,%.2f,%s,%s,%s",
                        seat.getSeatNumber(), seat.getPrice(), seat.getReservationDate(),
                        seat.getConfirmationNumber(), seat.getCustomerName()));
            }
        }
        Path folder = file.toAbsolutePath().getParent();
        Files.createDirectories(folder);
        Path temporary = Files.createTempFile(folder, "reservations", ".tmp");
        try {
            Files.write(temporary, lines, StandardCharsets.UTF_8);
            replaceFile(temporary);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private void replaceFile(Path temporary) throws IOException {
        try {
            Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private Path backupFile() throws IOException {
        Path folder = file.toAbsolutePath().getParent();
        Path copy = Files.createTempFile(folder, "reservations-", ".bak");
        Files.copy(file, copy, StandardCopyOption.REPLACE_EXISTING);
        return copy.getFileName();
    }

    private JMenuBar createMenuBar() {
        JMenuItem reset = new JMenuItem("Clear All Reservations");
        reset.addActionListener(event -> handleReset());
        JMenu admin = new JMenu("Admin");
        admin.add(reset);
        JMenuBar bar = new JMenuBar();
        bar.add(admin);
        return bar;
    }

    private JPanel createSeatPanel() {
        JPanel grid = new JPanel(new GridLayout(ROWS, COLUMNS + 1, 6, 6));
        for (int row = 0; row < ROWS; row++) {
            for (int column = 0; column < COLUMNS; column++) {
                grid.add(createSeatButton(row, column));
            }
            grid.add(new JLabel(categoryForRow(row + 1), SwingConstants.CENTER));
        }
        JLabel screen = new JLabel("SCREEN", SwingConstants.CENTER);
        screen.setFont(screen.getFont().deriveFont(Font.BOLD, 18f));
        screen.setBorder(BorderFactory.createMatteBorder(0, 0, 3, 0, Color.DARK_GRAY));

        JPanel panel = new JPanel(new BorderLayout(0, 12));
        panel.setBorder(BorderFactory.createEmptyBorder(10, 10, 0, 0));
        panel.add(screen, BorderLayout.NORTH);
        panel.add(grid, BorderLayout.CENTER);
        return panel;
    }

    private JButton createSeatButton(int row, int column) {
        Seat seat = seats[row][column];
        JButton button = new JButton();
        button.setPreferredSize(new Dimension(95, 58));
        button.setOpaque(true);
        button.setFocusPainted(false);
        button.setToolTipText(seat.getCategory() + " - " + money(seat.getPrice()));
        button.addActionListener(event -> toggleSeat(seat.getSeatNumber()));
        seatButtons[row][column] = button;
        return button;
    }

    private JPanel createSummaryPanel() {
        JPanel table = new JPanel(new GridLayout(SUMMARY_TITLES.length, 2, 12, 6));
        for (int i = 0; i < SUMMARY_TITLES.length; i++) {
            table.add(new JLabel(SUMMARY_TITLES[i] + ":"));
            summaryValues[i] = new JLabel("", SwingConstants.RIGHT);
            table.add(summaryValues[i]);
        }
        JPanel panel = new JPanel(new BorderLayout());
        panel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createEmptyBorder(10, 0, 0, 10),
                BorderFactory.createTitledBorder("Reservation Summary")));
        panel.add(table, BorderLayout.NORTH);
        return panel;
    }

    private JPanel createControlPanel() {
        JButton reserveButton = new JButton("Reserve");
        reserveButton.addActionListener(event -> handleReserve());
        JButton cancelButton = new JButton("Cancel Reservation");
        cancelButton.addActionListener(event -> handleCancel());
        JButton clearButton = new JButton("Clear Selection");
        clearButton.addActionListener(event -> seatField.setText(""));
        JButton searchButton = new JButton("Search");
        searchButton.addActionListener(event -> handleSearch());
        searchField.addActionListener(event -> handleSearch());
        seatField.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent event) {
                refreshSeatButtons();
            }

            @Override
            public void removeUpdate(DocumentEvent event) {
                refreshSeatButtons();
            }

            @Override
            public void changedUpdate(DocumentEvent event) {
                refreshSeatButtons();
            }
        });

        JPanel seatRow = new JPanel(new FlowLayout(FlowLayout.LEFT));
        seatRow.add(new JLabel("Seat(s):"));
        seatRow.add(seatField);
        seatRow.add(reserveButton);
        seatRow.add(cancelButton);
        seatRow.add(clearButton);

        JPanel searchRow = new JPanel(new FlowLayout(FlowLayout.LEFT));
        searchRow.add(new JLabel("Seat or name:"));
        searchRow.add(searchField);
        searchRow.add(searchButton);

        JPanel panel = new JPanel(new GridLayout(3, 1));
        panel.setBorder(BorderFactory.createEmptyBorder(0, 10, 8, 10));
        panel.add(seatRow);
        panel.add(searchRow);
        panel.add(statusLabel);
        return panel;
    }

    private void toggleSeat(String seatNumber) {
        List<String> selected = parseSeatList(seatField.getText());
        if (!selected.remove(seatNumber)) {
            selected.add(seatNumber);
        }
        seatField.setText(String.join(", ", selected));
    }

    private void handleReserve() {
        List<String> numbers = parseSeatList(seatField.getText());
        try {
            checkCanReserve(numbers);
            String name = JOptionPane.showInputDialog(this,
                    "Customer name for " + String.join(", ", numbers) + ":",
                    "Reserve", JOptionPane.QUESTION_MESSAGE);
            if (name == null) {
                return;
            }
            List<Seat> reserved = reserveSeats(numbers, name);
            seatField.setText("");
            refreshDisplay();
            statusLabel.setText("Reserved " + String.join(", ", numbers) + ".");
            showReceipt(reserved);
        } catch (IllegalArgumentException | IllegalStateException e) {
            showError(e.getMessage());
        } catch (IOException e) {
            showError("Could not save, so nothing was changed.\n" + e);
        }
    }

    private void showReceipt(List<Seat> reserved) {
        StringBuilder message = new StringBuilder("Reservation complete for ")
                .append(reserved.get(0).getCustomerName()).append("\n\n");
        double total = 0;
        for (Seat seat : reserved) {
            message.append(seat.getSeatNumber()).append("  ").append(seat.getCategory())
                    .append("  ").append(money(seat.getPrice())).append('\n');
            total += seat.getPrice();
        }
        message.append("\nTotal: ").append(money(total))
                .append("\nConfirmation number: ").append(reserved.get(0).getConfirmationNumber());
        JOptionPane.showMessageDialog(this, message.toString(), "Reserved",
                JOptionPane.INFORMATION_MESSAGE);
    }

    private void handleCancel() {
        List<String> numbers = parseSeatList(seatField.getText());
        try {
            checkCanCancel(numbers);
            int answer = JOptionPane.showConfirmDialog(this,
                    "Cancel the reservation for " + String.join(", ", numbers) + "?",
                    "Confirm Cancellation", JOptionPane.YES_NO_OPTION);
            if (answer != JOptionPane.YES_OPTION) {
                return;
            }
            cancelSeats(numbers);
            seatField.setText("");
            refreshDisplay();
            statusLabel.setText("Canceled " + String.join(", ", numbers) + ".");
        } catch (IllegalArgumentException | IllegalStateException e) {
            showError(e.getMessage());
        } catch (IOException e) {
            showError("Could not save, so nothing was changed.\n" + e);
        }
    }

    private void handleSearch() {
        String query = searchField.getText().trim();
        if (query.isEmpty()) {
            showError("Type a seat number or customer name to search for.");
            return;
        }
        List<Seat> matches = findMatches(query);
        if (matches.isEmpty()) {
            statusLabel.setText("No match found.");
            JOptionPane.showMessageDialog(this, "No reservation found for \"" + query + "\".",
                    "Search", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        statusLabel.setText("Found " + matches.size() + " match(es).");
        JOptionPane.showMessageDialog(this, createResultTable(matches), "Search Results",
                JOptionPane.PLAIN_MESSAGE);
    }

    private JScrollPane createResultTable(List<Seat> matches) {
        String[] columns = {"Seat", "Customer", "Category", "Price", "Status", "Date",
            "Confirmation"};
        DefaultTableModel model = new DefaultTableModel(columns, 0) {
            private static final long serialVersionUID = 1L;

            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        for (Seat seat : matches) {
            model.addRow(new Object[] {
                seat.getSeatNumber(),
                seat.getCustomerName(),
                seat.getCategory(),
                money(seat.getPrice()),
                seat.isReserved() ? "Reserved" : "Available",
                seat.isReserved() ? seat.getReservationDate().toString() : "",
                seat.getConfirmationNumber()
            });
        }
        JTable table = new JTable(model);
        DefaultTableCellRenderer plainText = new DefaultTableCellRenderer();
        ((JComponent) plainText).putClientProperty("html.disable", Boolean.TRUE);
        table.setDefaultRenderer(Object.class, plainText);
        JScrollPane scroll = new JScrollPane(table);
        scroll.setPreferredSize(new Dimension(640, 180));
        return scroll;
    }

    private void handleReset() {
        if (getReservedCount() == 0) {
            showError("There are no reservations to clear.");
            return;
        }
        int answer = JOptionPane.showConfirmDialog(this,
                "Clear ALL reservations? This cannot be undone.",
                "Administrator Reset", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (answer != JOptionPane.YES_OPTION) {
            return;
        }
        try {
            clearSeats();
            seatField.setText("");
            refreshDisplay();
            statusLabel.setText("All reservations cleared.");
        } catch (IllegalStateException e) {
            showError(e.getMessage());
        } catch (IOException e) {
            showError("Could not save, so nothing was changed.\n" + e);
        }
    }

    public void refreshDisplay() {
        refreshSeatButtons();
        refreshSummary();
    }

    private void refreshSeatButtons() {
        List<String> selected = parseSeatList(seatField.getText());
        for (int row = 0; row < ROWS; row++) {
            for (int column = 0; column < COLUMNS; column++) {
                Seat seat = seats[row][column];
                JButton button = seatButtons[row][column];
                String state = seat.isReserved()
                        ? escape(shorten(seat.getCustomerName())) : "Available";
                button.setText("<html><center><b>" + seat.getSeatNumber() + "</b><br>"
                        + state + "</center></html>");
                button.setBackground(seat.isReserved() ? RESERVED_COLOR : AVAILABLE_COLOR);
                boolean chosen = selected.contains(seat.getSeatNumber());
                button.setBorder(BorderFactory.createLineBorder(
                        chosen ? SELECTED_COLOR : Color.GRAY, chosen ? 4 : 1));
            }
        }
    }

    private void refreshSummary() {
        int reserved = getReservedCount();
        String[] values = {
            String.valueOf(getTotalSeats()),
            String.valueOf(reserved),
            String.valueOf(getTotalSeats() - reserved),
            money(getRevenue()),
            String.valueOf(getReservedCount(PREMIUM)),
            String.valueOf(getReservedCount(STANDARD)),
            String.valueOf(getReservedCount(ECONOMY)),
            money(getRevenue(PREMIUM)),
            money(getRevenue(STANDARD)),
            money(getRevenue(ECONOMY))
        };
        for (int i = 0; i < values.length; i++) {
            summaryValues[i].setText(values[i]);
        }
    }

    public void showLoadWarnings() {
        if (loadWarnings.isEmpty()) {
            return;
        }
        int shown = Math.min(loadWarnings.size(), 10);
        String message = String.join("\n", loadWarnings.subList(0, shown));
        if (loadWarnings.size() > shown) {
            message += "\n... and " + (loadWarnings.size() - shown) + " more.";
        }
        JOptionPane.showMessageDialog(this, message, "Reservation File Problem",
                JOptionPane.WARNING_MESSAGE);
    }

    private void showError(String message) {
        statusLabel.setText(message.split("\n")[0]);
        JOptionPane.showMessageDialog(this, message, "Problem", JOptionPane.ERROR_MESSAGE);
    }

    private static String money(double amount) {
        return String.format(Locale.US, "$%.2f", amount);
    }

    private static String shorten(String text) {
        return text.length() <= 11 ? text : text.substring(0, 10) + "...";
    }

    private static String escape(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
