import java.time.LocalDate;

public class Seat {
    public static final int MAX_NAME_LENGTH = 40;

    private final String seatNumber;
    private String category;
    private double price;
    private boolean reserved;
    private String customerName = "";
    private LocalDate reservationDate;
    private String confirmationNumber = "";

    public Seat(String seatNumber, String category, double price) {
        this.seatNumber = seatNumber;
        setCategory(category);
        setPrice(price);
    }

    public Seat(Seat other) {
        this(other.seatNumber, other.category, other.price);
        restore(other);
    }

    public String getSeatNumber() {
        return seatNumber;
    }

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = category;
    }

    public double getPrice() {
        return price;
    }

    public void setPrice(double price) {
        if (price < 0) {
            throw new IllegalArgumentException("Price cannot be negative.");
        }
        this.price = price;
    }

    public boolean isReserved() {
        return reserved;
    }

    public String getCustomerName() {
        return customerName;
    }

    public void setCustomerName(String name) {
        if (!reserved) {
            throw new IllegalStateException("Seat " + seatNumber + " is not reserved.");
        }
        customerName = cleanName(name);
    }

    public LocalDate getReservationDate() {
        return reservationDate;
    }

    public String getConfirmationNumber() {
        return confirmationNumber;
    }

    public void reserve(String name, LocalDate date, String confirmation) {
        if (reserved) {
            throw new IllegalStateException("Seat " + seatNumber + " is already reserved.");
        }
        String cleaned = cleanName(name);
        reserved = true;
        setCustomerName(cleaned);
        reservationDate = date;
        confirmationNumber = confirmation;
    }

    public void cancel() {
        if (!reserved) {
            throw new IllegalStateException("Seat " + seatNumber + " is not reserved.");
        }
        reserved = false;
        customerName = "";
        reservationDate = null;
        confirmationNumber = "";
    }

    public void restore(Seat saved) {
        reserved = saved.reserved;
        customerName = saved.customerName;
        reservationDate = saved.reservationDate;
        confirmationNumber = saved.confirmationNumber;
    }

    public static String cleanName(String name) {
        String cleaned = name == null ? "" : name.trim();
        if (cleaned.isEmpty()) {
            throw new IllegalArgumentException("Customer name cannot be empty.");
        }
        if (cleaned.length() > MAX_NAME_LENGTH) {
            throw new IllegalArgumentException(
                    "Customer name cannot be longer than " + MAX_NAME_LENGTH + " characters.");
        }
        if (cleaned.chars().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("Customer name contains invalid characters.");
        }
        return cleaned;
    }
}
