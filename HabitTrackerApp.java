import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Scanner;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.regex.Pattern;
class ANSI {
    public static final String RESET = "\u001B[0m";
    public static final String BLACK = "\u001B[30m";
    public static final String RED = "\u001B[31m";
    public static final String GREEN = "\u001B[32m";
    public static final String YELLOW = "\u001B[33m";
    public static final String BLUE = "\u001B[34m";
    public static final String PURPLE = "\u001B[35m";
    public static final String CYAN = "\u001B[36m";
    public static final String WHITE = "\u001B[37m";

    public static final String BG_BLACK = "\u001B[40m";
    public static final String BG_RED = "\u001B[41m";
    public static final String BG_GREEN = "\u001B[42m";
    public static final String BG_YELLOW = "\u001B[43m";
    public static final String BG_BLUE = "\u001B[44m";
    public static final String BG_PURPLE = "\u001B[45m";
    public static final String BG_MAGENTA = "\u001B[45m"; 
    public static final String BG_CYAN = "\u001B[46m";
    public static final String BG_WHITE = "\u001B[47m";
    public static final String MAGENTA = "\u001B[35m";
    public static final String BLINK = "\u001B[5m";
}
class ConsoleUtils {
    private static final int WIDTH = 160;

    public static void centerText(String text) {
        if (text == null)
            return;
        String plain = text.replaceAll("\\u001B\\[[;\\d]*m", "");
        int padSize = (WIDTH - plain.length()) / 2;
        if (padSize < 0)
            padSize = 0;
        StringBuilder padding = new StringBuilder();
        for (int i = 0; i < padSize; i++)
            padding.append(" ");
        System.out.println(padding + text);
    }

    public static String separator(String color) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 60; i++)
            sb.append("=");
        String sep = color + sb + ANSI.RESET;
        centerText(sep);
        return sep;
    }

    public static void pause(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}

abstract class Habit {
    private String name;
    private int streak;
    private int goal;
    private int progress;
    private LocalDateTime lastMarked;
    private String duration;
    private LinkedHashMap<LocalDate, String> notes = new LinkedHashMap<>();

    public Habit(String name, int goal, String duration) {
        this.name = name;
        this.goal = Math.max(1, goal);
        this.streak = 0;
        this.progress = 0;
        this.lastMarked = null;
        this.duration = duration;
    }

    public String getName() { return name; }
    public int getStreak() { return streak; }
    public int getGoal() { return goal; }
    public int getProgress() { return progress; }
    public LocalDateTime getLastMarked() { return lastMarked; }
    public String getDuration() { return duration; }

    public String getLatestNote() {
        if (notes.isEmpty()) return "";
        LocalDate lastKey = null;
        for (LocalDate d : notes.keySet()) lastKey = d;
        return lastKey == null ? "" : notes.get(lastKey);
    }

    public Map<LocalDate, String> getAllNotes() { return Collections.unmodifiableMap(notes); }

    public void markDone(String note) { markDone(LocalDateTime.now(), note); }

    public void markDone(LocalDateTime markTime, String note) {
        LocalDate today = markTime.toLocalDate();
        if (lastMarked == null || ChronoUnit.DAYS.between(lastMarked.toLocalDate(), today) > 1)
            streak = 1;
        else if (ChronoUnit.DAYS.between(lastMarked.toLocalDate(), today) == 1)
            streak++;

        progress++;
        lastMarked = markTime;
        notes.put(today, note);
    }

    public boolean isMarkedToday() {
        if (lastMarked == null) {
            return false;
        }
        return lastMarked.toLocalDate().isEqual(LocalDate.now());
    }

    public void resetStreak() { streak = 0; }
    public abstract double calculateProgress();

    @Override
    public String toString() {
        DateTimeFormatter dtf = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
        String lm = (lastMarked == null) ? "Never" : lastMarked.format(dtf);
        return String.format("%s [Streak: %d, Progress: %d/%d, Last: %s, Duration: %s, Note: %s]",
                name, streak, progress, goal, lm, duration, getLatestNote());
    }

    public String serialize() {
        StringBuilder sb = new StringBuilder();
        String type = this.getClass().getSimpleName();
        sb.append(type).append(";")
                .append(name).append(";")
                .append(goal).append(";")
                .append(progress).append(";")
                .append(streak).append(";")
                .append(lastMarked == null ? "null" : lastMarked.toString()).append(";")
                .append(duration).append(";");

        StringBuilder notesRaw = new StringBuilder();
        for (Map.Entry<LocalDate, String> e : notes.entrySet()) {
            String safeNote = e.getValue().replace("\n", "\\n");
            notesRaw.append(e.getKey()).append("::").append(safeNote).append("||");
        }
        String encodedNotes = Base64.getEncoder().encodeToString(notesRaw.toString().getBytes(StandardCharsets.UTF_8));
        sb.append(encodedNotes);
        return sb.toString();
    }

    public static Habit deserialize(String line) {
        try {
            if (line == null || line.trim().isEmpty()) return null;
            String[] parts = line.split(";", 8);
            if (parts.length < 8) return null;
            String type = parts[0], name = parts[1], duration = parts[6];
            int goal = Integer.parseInt(parts[2]), progress = Integer.parseInt(parts[3]),
                    streak = Integer.parseInt(parts[4]);
            LocalDateTime last = parts[5].equals("null") ? null : LocalDateTime.parse(parts[5]);
            String encodedNotes = parts[7];

            Habit h;
            if (type.equals("BadHabit")) h = new BadHabit(name, goal, duration);
            else if (type.equals("GoodHabit")) h = new GoodHabit(name, goal, duration);
            else return null;

            try {
                java.lang.reflect.Field progressField = Habit.class.getDeclaredField("progress");
                java.lang.reflect.Field streakField = Habit.class.getDeclaredField("streak");
                java.lang.reflect.Field lastMarkedField = Habit.class.getDeclaredField("lastMarked");
                java.lang.reflect.Field notesField = Habit.class.getDeclaredField("notes");
                progressField.setAccessible(true);
                streakField.setAccessible(true);
                lastMarkedField.setAccessible(true);
                notesField.setAccessible(true);

                progressField.setInt(h, progress);
                streakField.setInt(h, streak);
                lastMarkedField.set(h, last);

                if (encodedNotes != null && !encodedNotes.isEmpty()) {
                    String notesRaw = new String(Base64.getDecoder().decode(encodedNotes), StandardCharsets.UTF_8);
                    String[] entries = notesRaw.split("\\|\\|");
                    LinkedHashMap<LocalDate, String> map = new LinkedHashMap<>();
                    for (String en : entries) {
                        if (en.trim().isEmpty()) continue;
                        String[] kv = en.split("::", 2);
                        if (kv.length == 2) {
                            LocalDate d = LocalDate.parse(kv[0]);
                            String note = kv[1].replace("\\n", "\n");
                            map.put(d, note);
                        }
                    }
                    notesField.set(h, map);
                }

            } catch (Exception ex) { } 
            return h;
        } catch (Exception e) {
            return null;
        }
    }
}
class BadHabit extends Habit {
    public BadHabit(String name, int goal, String duration) { super(name, goal, duration); }
    public double calculateProgress() { return Math.min(100.0, (double) getProgress() / getGoal() * 100); }
}

class GoodHabit extends Habit {
    public GoodHabit(String name, int goal, String duration) { super(name, goal, duration); }
    public double calculateProgress() { return Math.min(100.0, (double) getProgress() / getGoal() * 100); }
}
abstract class Reminder {
    public abstract void sendReminder(String msg);
}

class EmailReminder extends Reminder {
    public void sendReminder(String msg) { ConsoleUtils.centerText(ANSI.BG_BLUE + ANSI.WHITE + "[Email Reminder] " + msg + ANSI.RESET); }
}

class PopupReminder extends Reminder {
    public void sendReminder(String msg) { ConsoleUtils.centerText(ANSI.BG_PURPLE + ANSI.WHITE + "[Popup Reminder] " + msg + ANSI.RESET); }
}

class SMSReminder extends Reminder {
    public void sendReminder(String msg) { ConsoleUtils.centerText(ANSI.BG_GREEN + ANSI.BLACK + "[SMS Reminder] " + msg + ANSI.RESET); }
}

abstract class ReportGenerator {
    public abstract void generate(List<Habit> habits);
}

class TextReport extends ReportGenerator {
    public void generate(List<Habit> habits) {
        ConsoleUtils.separator(ANSI.YELLOW);
        ConsoleUtils.centerText(ANSI.BG_YELLOW + ANSI.BLACK + "=== TEXT REPORT ===" + ANSI.RESET);
        for (Habit h : habits) {
            ConsoleUtils.centerText(
                    ANSI.GREEN + h.getName() + ANSI.RESET + " | Streak: " + ANSI.CYAN + h.getStreak() + ANSI.RESET +
                            " | Progress: " + ANSI.BLUE + h.getProgress() + "/" + h.getGoal() + ANSI.RESET +
                            " | Duration: " + ANSI.PURPLE + h.getDuration() + ANSI.RESET +
                            " | Note: " + ANSI.MAGENTA + h.getLatestNote() + ANSI.RESET);
        }
        ConsoleUtils.separator(ANSI.YELLOW);
    }
}
class GraphicalReport extends ReportGenerator {
    public void generate(List<Habit> habits) {
        ConsoleUtils.separator(ANSI.BG_CYAN);
        ConsoleUtils.centerText(ANSI.BG_CYAN + ANSI.BLACK + "=== GRAPHICAL REPORT ===" + ANSI.RESET);
        for (Habit h : habits) {
            int bars = (int) (h.calculateProgress() / 10);
            StringBuilder graph = new StringBuilder();
            for (int i = 0; i < bars; i++)
                graph.append("#");
            ConsoleUtils
                    .centerText(ANSI.PURPLE + h.getName() + ANSI.RESET + " [" + ANSI.RED + graph + ANSI.RESET + "]" +
                            " (Streak: " + ANSI.YELLOW + h.getStreak() + ANSI.RESET + ") -- Duration: " + ANSI.CYAN
                            + h.getDuration() + ANSI.RESET +
                            " -- " + ANSI.BLUE + h.getLatestNote() + ANSI.RESET);
        }
        ConsoleUtils.separator(ANSI.BG_CYAN);
    }
}
abstract class User {
    private String username;
    protected List<Habit> habits = new ArrayList<>();

    public User(String username) {
        this.username = username;
    }

    public String getUsername() { return username; }
    public void addHabit(Habit h) { habits.add(h); }
    public List<Habit> getHabits() { return habits; }
    public abstract void generateReport();
    public abstract String getType();

    public String serialize() {
        StringBuilder sb = new StringBuilder();
        sb.append(username).append("\n").append(getType()).append("\n");
        for (Habit h : habits)
            sb.append(h.serialize()).append("\n");
        return sb.toString();
    }
}

class FreeUser extends User {
    public FreeUser(String username) { super(username); }
    public void generateReport() { new TextReport().generate(getHabits()); }
    public String getType() { return "Free"; }
}
class PremiumUser extends User {
    private String address;
    private String mobile;
    private String transactionId;
    private LocalDate expiryDate;
    private final List<String> paymentHistory = new ArrayList<>();
    private Reminder reminderForPremium = new PopupReminder();
    private String lastInvoiceContent;

    public PremiumUser(String username) { super(username); }
    
    public void setLastInvoiceContent(String content) { this.lastInvoiceContent = content; }
    public String getLastInvoiceContent() { return lastInvoiceContent; }

    @Override
    public void generateReport() { new GraphicalReport().generate(getHabits()); }
    public String getType() { return "Premium"; }

    public void setTransactionId(String txn) { this.transactionId = txn; }
    public String getTransactionId() { return this.transactionId; }
    public void setAddress(String addr) { this.address = addr; }
    public String getAddress() { return this.address; }
    public void setMobile(String mob) { this.mobile = mob; }
    public String getMobile() { return this.mobile; }
    public void setExpiryDate(LocalDate expiry) { this.expiryDate = expiry; }
    public LocalDate getExpiryDate() { return this.expiryDate; }
    public void addPaymentHistory(String record) { paymentHistory.add(record); }
    public List<String> getPaymentHistory() { return Collections.unmodifiableList(paymentHistory); }
    public void setReminder(Reminder r) { this.reminderForPremium = r; }
    public Reminder getReminder() { return this.reminderForPremium; }

    @Override
    public String serialize() {
        StringBuilder sb = new StringBuilder(super.serialize());
        sb.append("TXN:").append(transactionId == null ? "" : transactionId).append("\n");
        sb.append("ADDR:").append(address == null ? "" : address).append("\n");
        sb.append("MOB:").append(mobile == null ? "" : mobile).append("\n");
        sb.append("EXP:").append(expiryDate == null ? "" : expiryDate.toString()).append("\n");
        
        if (!paymentHistory.isEmpty()) {
            for (String ph : paymentHistory)
                sb.append("PAYH:").append(ph.replace("\n", " ")).append("\n");
        }
        
        sb.append("INV_CONTENT:").append(lastInvoiceContent == null ? "" : 
            Base64.getEncoder().encodeToString(lastInvoiceContent.getBytes(StandardCharsets.UTF_8))).append("\n");
            
        return sb.toString();
    }


public void showPremiumPerks() {
    String[] maleDoctorNames = {"Dr. Ajay Sharma", "Dr. Vikram Gupta", "Dr. Suresh K. Singh", "Dr. Rohan Menon", "Dr. Jayesh Rao"};
    String[] maleTrainerNames = {"Rakesh Bhati", "Sunil Sharma", "Deepak Tiku", "Kiran Singh"};
    String[] indianMobilePrefixes = {"98", "99", "97", "95", "90"};
    Random random = new Random();

    String doctorName = maleDoctorNames[random.nextInt(maleDoctorNames.length)];
    String trainerName = maleTrainerNames[random.nextInt(maleTrainerNames.length)];


    String prefix = indianMobilePrefixes[random.nextInt(indianMobilePrefixes.length)];
    long suffix = 10000000L + random.nextInt(90000000); // 8-digit random suffix
    String doctorContact = prefix + String.valueOf(suffix);

    
    ConsoleUtils.separator(ANSI.PURPLE);
    ConsoleUtils.centerText(ANSI.BG_MAGENTA + ANSI.WHITE + " --- PREMIUM PERKS --- " + ANSI.RESET);
    ConsoleUtils.separator(ANSI.PURPLE);


    ConsoleUtils.centerText(ANSI.GREEN + "Your Personal Trainer: " + ANSI.CYAN + trainerName + ANSI.RESET);
    ConsoleUtils.centerText(ANSI.BLUE + "Recommended Diet Plan: Fit & Bulking" + ANSI.RESET);
    ConsoleUtils.centerText(ANSI.WHITE + "  Breakfast: 4 Eggs (White), 1 cup Oats, 1 Fruit" + ANSI.RESET);
    ConsoleUtils.centerText(ANSI.WHITE + "  Lunch: 200g Chicken/Paneer, 1 cup Brown Rice, Salad" + ANSI.RESET);
    ConsoleUtils.centerText(ANSI.WHITE + "  Evening Snack: Protein Shake/Nuts, Sweet Potato" + ANSI.RESET);
    ConsoleUtils.centerText(ANSI.WHITE + "  Dinner: 2-3 Rotis, 1 cup Daal/Lentils, Mix Veg Curry" + ANSI.RESET);
    
    ConsoleUtils.centerText(ANSI.GREEN + "Consultant Doctor: " + ANSI.CYAN + doctorName + ANSI.RESET);
    ConsoleUtils.centerText(ANSI.RED + "Consultation Contact (Simulated): " + ANSI.CYAN + doctorContact + ANSI.RESET);
    ConsoleUtils.centerText(ANSI.RED + "For serious health issues related to your habits, consult him immediately." + ANSI.RESET);

    if (address != null && mobile != null) {
        ConsoleUtils.centerText(ANSI.GREEN + " Delivery Contact (Mobile): " + ANSI.CYAN + mobile + ANSI.RESET);
        ConsoleUtils.centerText(ANSI.GREEN + " Delivery Address:" + ANSI.RESET);
        String[] addressParts = address.split(", ");
        for (String part : addressParts) {
            ConsoleUtils.centerText("   " + ANSI.WHITE + part + ANSI.RESET);
        }
    } else {
        ConsoleUtils.centerText(ANSI.RED + " Delivery details not set yet! Renew to set them." + ANSI.RESET);
    }
    if (transactionId != null) {
        ConsoleUtils.centerText(ANSI.YELLOW + "Transaction ID: " + ANSI.BLUE + transactionId + ANSI.RESET);
    } else {
        ConsoleUtils.centerText(ANSI.RED + " Transaction ID not available." + ANSI.RESET);
    }
    if (expiryDate != null) {
        ConsoleUtils.centerText(ANSI.CYAN + "Premium Expires On: "
                + ANSI.GREEN + expiryDate.format(DateTimeFormatter.ofPattern("dd MMM yyyy")) + ANSI.RESET);
    }
    ConsoleUtils.separator(ANSI.PURPLE);
}
    
    public void showDeliveryTracking() {
        ConsoleUtils.separator(ANSI.CYAN);
        ConsoleUtils.centerText(ANSI.BG_CYAN + ANSI.BLACK + " --- DELIVERY TRACKING --- " + ANSI.RESET);
        ConsoleUtils.separator(ANSI.CYAN);
        String[] stages = { "Order Placed", "Processing", "Shipped", "Out for Delivery", "Delivered" };
        for (String stage : stages) {
            ConsoleUtils.centerText(ANSI.GREEN + stage + ANSI.RESET);
            ConsoleUtils.pause(350);
        }
        ConsoleUtils.separator(ANSI.CYAN);
    }
    public void showPaymentHistory() {
        ConsoleUtils.separator(ANSI.PURPLE);
        ConsoleUtils.centerText(ANSI.BG_PURPLE + ANSI.WHITE + " --- PAYMENT HISTORY --- " + ANSI.RESET);
        ConsoleUtils.separator(ANSI.PURPLE);
        if (paymentHistory.isEmpty()) {
            ConsoleUtils.centerText(ANSI.RED + "No payment records found!" + ANSI.RESET);
        } else {
            for (String record : paymentHistory) {
                ConsoleUtils.centerText(ANSI.CYAN + record + ANSI.RESET);
            }
        }
        ConsoleUtils.separator(ANSI.PURPLE);
    }
}
class FileManager {
    public static void saveUser(User user) {
        try (PrintWriter pw = new PrintWriter(new FileWriter("user_" + user.getUsername() + ".txt"))) {
            pw.print(user.serialize());
            ConsoleUtils.centerText(ANSI.GREEN + "[Data Saved Successfully]" + ANSI.RESET);
        } catch (Exception e) {
            ConsoleUtils.centerText(ANSI.RED + "Error saving user data: " + e.getMessage() + ANSI.RESET);
        }
    }
    public static User loadUser(String username) {
        File file = new File("user_" + username + ".txt");
        if (!file.exists())
            return null;
        try (BufferedReader br = new BufferedReader(new FileReader(file))) {
            String uname = br.readLine();
            String type = br.readLine();
            User user = ("Premium".equals(type)) ? new PremiumUser(uname) : new FreeUser(uname);
            String line;
            while ((line = br.readLine()) != null) {
                if (line.startsWith("TXN:") || line.startsWith("ADDR:") || line.startsWith("MOB:")
                        || line.startsWith("EXP:") || line.startsWith("PAYH:") || line.startsWith("INV_CONTENT:")) {
                    if (user instanceof PremiumUser) {
                        PremiumUser pu = (PremiumUser) user;
                        if (line.startsWith("TXN:"))
                            pu.setTransactionId(line.substring(4).trim().isEmpty() ? null : line.substring(4).trim());
                        else if (line.startsWith("ADDR:"))
                            pu.setAddress(line.substring(5).trim().isEmpty() ? null : line.substring(5).trim());
                        else if (line.startsWith("MOB:"))
                            pu.setMobile(line.substring(4).trim().isEmpty() ? null : line.substring(4).trim());
                        else if (line.startsWith("EXP:")) {
                            String v = line.substring(4).trim();
                            if (!v.isEmpty())
                                pu.setExpiryDate(LocalDate.parse(v));
                        } else if (line.startsWith("PAYH:"))
                            pu.addPaymentHistory(line.substring(5));
                        else if (line.startsWith("INV_CONTENT:")) {
                            String encodedContent = line.substring(12).trim();
                            if (!encodedContent.isEmpty()) {
                                String decodedContent = new String(Base64.getDecoder().decode(encodedContent), StandardCharsets.UTF_8);
                                pu.setLastInvoiceContent(decodedContent);
                            }
                        }
                    }
                    continue;
                }
                Habit h = Habit.deserialize(line);
                if (h != null)
                    user.addHabit(h);
            }
            return user;
        } catch (Exception e) {
            ConsoleUtils.centerText(ANSI.RED + "Error loading user: " + e.getMessage() + ANSI.RESET);
            return null;
        }
    }
}

class PaymentPage {
    public static final int PLAN_AMOUNT = 14999; 
    private static final int MAX_OTP_ATTEMPTS = 3; 
    private static final int MAX_CARD_ATTEMPTS = 3; 

    public static boolean processPayment(Scanner sc, PremiumUser pUser) {
        ConsoleUtils.separator(ANSI.BG_GREEN);
        ConsoleUtils.centerText(ANSI.BG_GREEN + ANSI.BLACK + " --- PREMIUM PAYMENT PAGE --- " + ANSI.RESET);
        ConsoleUtils.separator(ANSI.BG_GREEN);

        ConsoleUtils.centerText(ANSI.WHITE + "Hello " + ANSI.CYAN + pUser.getUsername() + ANSI.WHITE + ", you are confirming payment for:" + ANSI.RESET);
        ConsoleUtils.centerText(ANSI.YELLOW + PLAN_AMOUNT + " per month" + ANSI.RESET);
        ConsoleUtils.separator(ANSI.CYAN);

        ConsoleUtils.centerText(ANSI.YELLOW + "Do you want to continue with payment ? (yes/no): " + ANSI.RESET);
        String cont = sc.nextLine().trim().toLowerCase();
        if (!cont.equals("yes")) {
            ConsoleUtils.centerText(ANSI.RED + "Payment cancelled. Premium not activated." + ANSI.RESET);
            return false;
        }

        ConsoleUtils.centerText(ANSI.BLUE + "\n--- Select Payment Mode ---" + ANSI.RESET);
        ConsoleUtils.centerText(ANSI.WHITE + "1. UPI (PhonePe, GPay, Paytm)" + ANSI.RESET);
        ConsoleUtils.centerText(ANSI.WHITE + "2. Credit/Debit Card" + ANSI.RESET);
        ConsoleUtils.centerText(ANSI.WHITE + "3. Net Banking" + ANSI.RESET);
        ConsoleUtils.centerText(ANSI.YELLOW + "Enter choice (1-3): " + ANSI.RESET);
        int paymentMode = readIntSafeStatic(sc, 1, 3);

        String paymentType = "";
        String paymentDetails = "";
        boolean isPaymentSuccessful = false; 

        switch (paymentMode) {
            case 1:
                paymentType = "UPI";
                paymentDetails = processUPIPayment(sc);
                isPaymentSuccessful = (paymentDetails != null);
                break;
            case 2:
                paymentType = "Card";
                paymentDetails = processCardPayment(sc); 
                isPaymentSuccessful = (paymentDetails != null);
                break;
            case 3:
                paymentType = "NetBanking";
                paymentDetails = processNetBankingPayment(sc);
                isPaymentSuccessful = (paymentDetails != null);
                break;
        }
        if (!isPaymentSuccessful) {
            ConsoleUtils.centerText(ANSI.RED + "Payment cancelled or failed during entry." + ANSI.RESET);
            return false;
        }
        ConsoleUtils.centerText(ANSI.PURPLE + " Processing Payment via " + ANSI.CYAN + paymentType + ANSI.PURPLE + "..." + ANSI.RESET);
        ConsoleUtils.pause(1500);
        String txnId = generateTxnId();
        pUser.setTransactionId(txnId);
        pUser.addPaymentHistory(String.format("Transaction ID: %s, Amount: %d, Mode: %s, Date: %s", 
                                                txnId, PLAN_AMOUNT, paymentType, LocalDate.now()));
        pUser.setExpiryDate(LocalDate.now().plusMonths(1));
        ConsoleUtils.centerText(ANSI.BG_GREEN + ANSI.BLACK + "Payment Successful!" + ANSI.RESET);
        ConsoleUtils.pause(900);
        return true; 
    }
    private static String generateOTP() {
        Random rnd = new Random();
        int otp = 100000 + rnd.nextInt(900000); 
        return String.valueOf(otp);
    }
    private static String processUPIPayment(Scanner sc) {
        ConsoleUtils.centerText(ANSI.YELLOW + "Enter your UPI ID (example@upi): " + ANSI.RESET);
        String upi = sc.nextLine().trim();
        while (!upi.matches("[\\w\\.\\-]+@[\\w]+")) {
            ConsoleUtils.centerText(ANSI.RED + "Invalid UPI ID. Try again: " + ANSI.RESET);
            upi = sc.nextLine().trim();
        }
        displayPhonePeBox(upi, PLAN_AMOUNT); 
        ConsoleUtils.centerText(ANSI.YELLOW + "Enter your 4-digit UPI PIN (Simulated Auth): " + ANSI.RESET);
        String pin = sc.nextLine().trim();
        if (!pin.matches("\\d{4}")) {
            ConsoleUtils.centerText(ANSI.RED + "Invalid PIN. Payment Failed." + ANSI.RESET);
            return null;
        }
        return upi;
    }
    private static String processCardPayment(Scanner sc) {
        int cardAttempts = 0;
        String cardNo = null;
        String expiry = null;
        String cvv = null;
        while (cardAttempts < MAX_CARD_ATTEMPTS) {
            ConsoleUtils.separator(ANSI.YELLOW);
            ConsoleUtils.centerText(ANSI.BG_YELLOW + ANSI.BLACK + "--- CARD DETAILS ENTRY (Attempt " + (cardAttempts + 1) + "/" + MAX_CARD_ATTEMPTS + ") ---" + ANSI.RESET);
            ConsoleUtils.centerText(ANSI.YELLOW + "Enter 16-digit Card Number (with or without spaces): " + ANSI.RESET);
            cardNo = sc.nextLine().trim().replaceAll("\\s+", "");
            if (!cardNo.matches("\\d{16}")) { 
                ConsoleUtils.centerText(ANSI.RED + "Invalid Card Number. Must be 16 digits." + ANSI.RESET); 
                cardAttempts++;
                continue;
            }
            ConsoleUtils.centerText(ANSI.YELLOW + "Enter Expiry Date (MM/YY, e.g., 12/25): " + ANSI.RESET);
            expiry = sc.nextLine().trim();
            if (!isValidCardExpiry(expiry)) {
                ConsoleUtils.centerText(ANSI.RED + "Invalid or expired date. Format must be MM/YY and not expired." + ANSI.RESET);
                cardAttempts++;
                continue;
            }
            ConsoleUtils.centerText(ANSI.YELLOW + "Enter CVV (3 digits): " + ANSI.RESET);
            cvv = sc.nextLine().trim();
            if (!cvv.matches("\\d{3}")) { 
                ConsoleUtils.centerText(ANSI.RED + "Invalid CVV. Must be 3 digits." + ANSI.RESET); 
                cardAttempts++;
                continue; 
            }
            break; 
        }
        if (cardAttempts == MAX_CARD_ATTEMPTS) {
            ConsoleUtils.centerText(ANSI.BG_RED + ANSI.WHITE + "Maximum card detail attempts reached. Payment Failed." + ANSI.RESET); 
            return null;
        }
        ConsoleUtils.centerText(ANSI.PURPLE + "Simulating **secure** OTP verification..." + ANSI.RESET);
        ConsoleUtils.pause(1000);  
        String generatedOtp = generateOTP();
        ConsoleUtils.centerText(ANSI.YELLOW + "OTP Sent to registered mobile (Simulated Code: " + ANSI.GREEN + generatedOtp + ANSI.YELLOW + ")." + ANSI.RESET);       
        int otpAttempts = 0;
        boolean otpVerified = false;
        
        while (otpAttempts < MAX_OTP_ATTEMPTS && !otpVerified) {
            ConsoleUtils.centerText(ANSI.YELLOW + "Enter the 6-digit OTP (Attempt " + (otpAttempts + 1) + "/" + MAX_OTP_ATTEMPTS + "): " + ANSI.RESET);
            String enteredOtp = sc.nextLine().trim(); 
            
            if (enteredOtp.equals(generatedOtp)) { 
                otpVerified = true;
                break;
            } else {
                otpAttempts++;
                if (otpAttempts < MAX_OTP_ATTEMPTS) {
                    ConsoleUtils.centerText(ANSI.RED + "Incorrect OTP entered. Please try again." + ANSI.RESET);
                }
            }
        }

        if (!otpVerified) {
            ConsoleUtils.centerText(ANSI.BG_RED + ANSI.WHITE + "Max OTP attempts reached. Transaction Failed." + ANSI.RESET); 
            return null; 
        }
        return cardNo.substring(12) + " (Card)";
    }
    private static boolean isValidCardExpiry(String expiry) {
        if (!expiry.matches("\\d{2}/\\d{2}")) {
            return false;
        }
        
        try {
            String[] parts = expiry.split("/");
            int expiryMonth = Integer.parseInt(parts[0]);
            int expiryYearTwoDigit = Integer.parseInt(parts[1]);
            int expiryYear = 2000 + expiryYearTwoDigit; 

            if (expiryMonth < 1 || expiryMonth > 12) {
                return false;
            }
            
            LocalDate today = LocalDate.now();
            int currentMonth = today.getMonthValue();
            int currentYearTwoDigit = today.getYear() % 100; 
            if (expiryYearTwoDigit < currentYearTwoDigit) {
                return false; 
            }
            if (expiryYearTwoDigit == currentYearTwoDigit && expiryMonth < currentMonth) {
                return false;
            }
            
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }


    private static String processNetBankingPayment(Scanner sc) {
        ConsoleUtils.centerText(ANSI.YELLOW + "Select Bank: 1. HDFC 2. ICICI 3. SBI" + ANSI.RESET);
        int bankChoice = readIntSafeStatic(sc, 1, 3);
        String bank = (bankChoice == 1) ? "HDFC" : (bankChoice == 2) ? "ICICI" : "SBI";       
        ConsoleUtils.centerText(ANSI.BLUE + "Redirecting to " + bank + " Login Page..." + ANSI.RESET);
        ConsoleUtils.pause(1000);        
        ConsoleUtils.centerText(ANSI.YELLOW + "Enter User ID (Simulated): " + ANSI.RESET);
        sc.nextLine(); 
        ConsoleUtils.centerText(ANSI.YELLOW + "Enter Password (Simulated): " + ANSI.RESET);
        sc.nextLine();        
        ConsoleUtils.centerText(ANSI.YELLOW + "Security Step: Generating Transaction OTP..." + ANSI.RESET);
        ConsoleUtils.pause(1000);
        String generatedOtp = generateOTP();
        ConsoleUtils.centerText(ANSI.YELLOW + "OTP Sent to your bank-registered mobile/email (Simulated Code: " + ANSI.GREEN + generatedOtp + ANSI.YELLOW + ")." + ANSI.RESET);       
        int attempts = 0;
        boolean otpVerified = false;
        while (attempts < MAX_OTP_ATTEMPTS && !otpVerified) {
            ConsoleUtils.centerText(ANSI.YELLOW + "Enter the 6-digit Transaction OTP (Attempt " + (attempts + 1) + "/" + MAX_OTP_ATTEMPTS + "): " + ANSI.RESET);
            String enteredOtp = sc.nextLine().trim(); 
            if (enteredOtp.equals(generatedOtp)) {
                otpVerified = true;
                break;
            } else {
                attempts++;
                if (attempts < MAX_OTP_ATTEMPTS) {
                    ConsoleUtils.centerText(ANSI.RED + "Incorrect OTP entered. Please try again." + ANSI.RESET);
                }
            }
        }        
        if (!otpVerified) { 
            ConsoleUtils.centerText(ANSI.BG_RED + ANSI.WHITE + "Max OTP attempts reached. Transaction Failed." + ANSI.RESET); 
            return null; 
        }
        ConsoleUtils.centerText(ANSI.GREEN + "Simulating successful bank transaction confirmation..." + ANSI.RESET);
        ConsoleUtils.pause(500);
        return bank + " NetBanking";
    }
    private static void displayPhonePeBox(String upi, int amount) {
        String lineSeparator = ANSI.CYAN + "+--------------------------------------------------+" + ANSI.RESET;
        int boxWidth = 50;
        int innerWidth = boxWidth - 2;
        String[] box = {
                lineSeparator,
                ANSI.BG_BLUE + ANSI.WHITE + "|               PhonePe Payment                    |" + ANSI.RESET,
                ANSI.BG_BLUE + ANSI.WHITE + "|                                                  |" + ANSI.RESET,
                ANSI.BG_BLUE + ANSI.WHITE + "|   Pay To : Habit Tracker Premium                 |" + ANSI.RESET,
                ANSI.BG_BLUE + ANSI.WHITE + "|   UPI ID : " + ANSI.YELLOW + upi + ANSI.WHITE + " ".repeat(innerWidth - ("   UPI ID : ".length() + upi.length())) + "  |" + ANSI.RESET,
                ANSI.BG_BLUE + ANSI.WHITE + "|   Amount : " + ANSI.GREEN + amount
                        + " ".repeat(innerWidth - ("   Amount : ".length() + String.valueOf(amount).length()))
                        + "  |" + ANSI.RESET,
                ANSI.BG_BLUE + ANSI.WHITE + "|                                                  |" + ANSI.RESET,
                ANSI.BG_BLUE + ANSI.WHITE + "|   Pay " + String.format("%-" + (boxWidth - 28) + "s", amount) + "                     |" + ANSI.RESET,
                ANSI.BG_BLUE + ANSI.WHITE + "|                                                  |" + ANSI.RESET,
                lineSeparator
        };
        for (String line : box) {
            ConsoleUtils.centerText(line);
            ConsoleUtils.pause(120);
        }
        ConsoleUtils.pause(400);
    }
    private static String generateTxnId() {
        Random rnd = new Random();
        int n = 100000 + rnd.nextInt(900000);
        return "TXN" + n;
    }
    private static int readIntSafeStatic(Scanner sc, int min, int max) {
        while (true) {
            try {
                String line = sc.nextLine();
                if (line == null || line.trim().isEmpty())
                    continue;
                int val = Integer.parseInt(line.trim());
                if (val < min || val > max) {
                    ConsoleUtils.centerText(
                            ANSI.RED + "Please enter number between " + min + " and " + max + "." + ANSI.RESET);
                    continue;
                }
                return val;
            } catch (NumberFormatException e) {
                ConsoleUtils.centerText(ANSI.RED + "Invalid input. Please enter a number." + ANSI.RESET);
            }
        }
    }
}
class InvoiceGenerator {
    private static final String RESET = ANSI.RESET;
    private static final String BG_WHITE = ANSI.BG_WHITE;
    private static final String BLACK = ANSI.BLACK;
    private static final String CYAN = ANSI.CYAN;
    private static final String BLUE = ANSI.BLUE;
    private static final String BG_GREEN = ANSI.BG_GREEN;
    private static final int INVOICE_WIDTH = 80; 
    private static final int SCREEN_WIDTH = 160; 
    public static String generateAndReturnInvoice(PremiumUser user, String paymentRecord, int amount) {
        StringBuilder invoiceOutput = new StringBuilder();        
        LocalDate invoiceDate = LocalDate.now();
        String invoiceNo = user.getTransactionId().replace("TXN", "INV");
        String username = user.getUsername();
        String address = user.getAddress(); 
        String mobile = user.getMobile();        
        String paymentMode = "N/A";
        try {
            paymentMode = paymentRecord.split("Mode: ")[1].split(",")[0].trim();
        } catch(Exception e) { /* default to N/A */ }
        Function<String, String> formatInvoiceLine = (s) -> {
            String plainContent = s.replaceAll("\\u001B\\[[;\\d]*m", "");
            int internalPaddingRight = INVOICE_WIDTH - plainContent.length();
            String internalBlock = BLACK + s + " ".repeat(Math.max(0, internalPaddingRight));
            int externalPadding = (SCREEN_WIDTH - INVOICE_WIDTH) / 2;
            return BG_WHITE + " ".repeat(externalPadding) + internalBlock + " ".repeat(externalPadding) + RESET;
        };
        Consumer<String> appendLine = (s) -> {
            invoiceOutput.append(s).append("\n");
        };
        String topSep = ConsoleUtils.separator(BLACK).toString();
        invoiceOutput.append(topSep).append("\n");         
        appendLine.accept(formatInvoiceLine.apply("")); 
        appendLine.accept(formatInvoiceLine.apply(" ".repeat(28) + CYAN + "HABIT TRACKER PREMIUM INVOICE" + BLACK));
        appendLine.accept(formatInvoiceLine.apply(""));         
        String headerLine = String.format("Invoice No: %-25sDate: %s", invoiceNo, invoiceDate.toString());
        appendLine.accept(formatInvoiceLine.apply(headerLine));
        appendLine.accept(formatInvoiceLine.apply("-".repeat(INVOICE_WIDTH)));
        appendLine.accept(formatInvoiceLine.apply("BILL TO:"));
        appendLine.accept(formatInvoiceLine.apply(String.format("Name: %s", username)));
        appendLine.accept(formatInvoiceLine.apply(String.format("Mobile: %s", mobile)));
        String[] addressParts = address.split(", ");
        for (String part : addressParts) {
            appendLine.accept(formatInvoiceLine.apply(part.trim()));
        }        
        appendLine.accept(formatInvoiceLine.apply("-".repeat(INVOICE_WIDTH)));
        String itemHeader = "| ID | Description                                | Duration | Amount (INR) |";
        appendLine.accept(formatInvoiceLine.apply(itemHeader));
        appendLine.accept(formatInvoiceLine.apply("-".repeat(INVOICE_WIDTH)));
        String desc = "Premium Subscription & Perks";
        String duration = "1 Month";
        String itemRow = String.format("| %-2s | %-40s | %-9s| %-12s |", "1", desc, duration, String.format("%,d", amount));
        appendLine.accept(formatInvoiceLine.apply(itemRow));
        appendLine.accept(formatInvoiceLine.apply("-".repeat(INVOICE_WIDTH)));
        int tax = (int) (amount * 0.18); 
        int grandTotal = amount + tax;
        appendLine.accept(formatInvoiceLine.apply(String.format(" %-67s %,d INR", "Subtotal:", amount)));
        appendLine.accept(formatInvoiceLine.apply(String.format(" %-67s %,d INR", "Tax (18%):", tax)));
        appendLine.accept(formatInvoiceLine.apply("-".repeat(INVOICE_WIDTH)));
        String grandTotalContent = String.format(" %-67s %,d INR", "GRAND TOTAL:", grandTotal);
        String grandTotalLine = BG_GREEN + BLACK + grandTotalContent + RESET + " ".repeat(INVOICE_WIDTH - grandTotalContent.replaceAll("\\u001B\\[[;\\d]*m", "").length());
        appendLine.accept(formatInvoiceLine.apply(grandTotalLine));
        appendLine.accept(formatInvoiceLine.apply("-".repeat(INVOICE_WIDTH)));
        appendLine.accept(formatInvoiceLine.apply(String.format("Payment Mode: %-15s Status: PAID", paymentMode)));
        appendLine.accept(formatInvoiceLine.apply(String.format("Transaction ID: %s", user.getTransactionId())));
        appendLine.accept(formatInvoiceLine.apply(String.format("Valid Until: %s", user.getExpiryDate().format(DateTimeFormatter.ofPattern("dd MMM yyyy")))));
        appendLine.accept(formatInvoiceLine.apply("")); 
        String thankYouMsg = " *** Thank you for subscribing to Habit Tracker Premium! *** ";
        appendLine.accept(formatInvoiceLine.apply(BLUE + thankYouMsg + BLACK));
        appendLine.accept(formatInvoiceLine.apply("")); 
        String bottomSep = ConsoleUtils.separator(BLACK).toString();
        invoiceOutput.append(bottomSep).append("\n"); 
        return invoiceOutput.toString();
    }
}
class Welcome {
    public static void main(String[] args) {
        String[] banner = new String[] {
                "   /$$      /$$ /$$$$$$$$ /$$        /$$$$$$   /$$$$$$  /$$      /$$ /$$$$$$$$        ",
                "  | $$  /$ | $$| $$_____/| $$       /$$__  $$ /$$__  $$| $$$    /$$$| $$_____/        ",
                "  | $$ /$$$| $$| $$      | $$      | $$  \\__/| $$  \\ $$| $$$$  /$$$$| $$              ",
                "  | $$/$$ $$ $$| $$$$$   | $$      | $$      | $$  | $$| $$ $$/$$ $$| $$$$$           ",
                "  | $$$$_  $$$$| $$__/   | $$      | $$      | $$  | $$| $$  $$$| $$| $$__/           ",
                "  | $$$/ \\  $$$| $$      | $$      | $$    $$| $$  | $$| $$\\  $ | $$| $$              ",
                "  | $$/   \\  $$| $$$$$$$$| $$$$$$$$|  $$$$$$/|  $$$$$$/| $$ \\/  | $$| $$$$$$$$        ",
                "  |__/     \\__/|________/|________/ \\______/  \\______/ |__/     |__/|________/        "
        };

        String[] colors = new String[] { ANSI.RED, ANSI.GREEN, ANSI.YELLOW, ANSI.BLUE, ANSI.PURPLE, ANSI.CYAN,
                ANSI.GREEN };

        for (int i = 0; i < banner.length; i++) {
            String color = colors[i % colors.length];
            System.out.println("\t\t\t\t" + ANSI.BLINK + color + banner[i] + ANSI.RESET);
        }

        System.out.println("\n\n");

        String[] banner2 = new String[] {
                "               /$$$$$$$$ /$$$$      ",
                "              |__  $$__$$__   $$    ",
                "                | $$  | $$  \\ $$    ",
                "                | $$  | $$  | $$    ",
                "                | $$  | $$  | $$    ",
                "                | $$  | $$  | $$    ",
                "                | $$  |  $$$$$$/    ",
                "                |__/   \\______/     "
        };

        for (int i = 0; i < banner2.length; i++) {
            String color = colors[i % colors.length];
            System.out.println("\t\t\t\t\t\t\t" + ANSI.BLINK + color + banner2[i] + ANSI.RESET);
        }

        System.out.println("\n\n");

        String[] banner3 = new String[] {
                "                              /$$   /$$  /$$$$$$  /$$$$$$$  /$$$$$$ /$$$$$$$$       /$$   /$$ /$$$$$$ /$$    /$$ /$$$$$$$$ ",
                "                             | $$  | $$ /$$__  $$| $$__  $$|_  $$_/|__  $$__/      | $$  | $$|_  $$_/| $$   | $$| $$_____/ ",
                "                             | $$  | $$| $$  \\ $$| $$  \\ $$  | $$     | $$         | $$  | $$  | $$  | $$   | $$| $$       ",
                "                             | $$$$$$$$| $$$$$$$$| $$$$$$$   | $$     | $$         | $$$$$$$$  | $$  |  $$ / $$/| $$$$$    ",
                "                             | $$__  $$| $$__  $$| $$__  $$  | $$     | $$         | $$__  $$  | $$   \\  $$ $$/ | $$__/    ",
                "                             | $$  | $$| $$  | $$| $$  \\ $$  | $$     | $$         | $$  | $$  | $$    \\  $$$/  | $$       ",
                "                             | $$  | $$| $$  | $$| $$$$$$$/ /$$$$$$   | $$         | $$  | $$ /$$$$$$   \\  $/   | $$$$$$$$ ",
                "                             |__/  |__/|__/  |__/|_______/ |______/   |__/         |__/  |__/|______/    \\_/    |________/ "
        };
        for (int i = 0; i < banner3.length; i++) {
            String color = colors[i % colors.length];
            System.out.println(ANSI.BLINK + color + banner3[i] + ANSI.RESET);
        }
        String[] messages = new String[] {
                "Keep pushing your limits!",
                "You are awesome! Just keep going ",
                "Do the best you can. Nothing is impossible!!",
                "You can achieve anything once you set your mind",
                "Success is near.. Just be consistent!"
        };
        Random rand = new Random();
        String message = messages[rand.nextInt(messages.length)];
        System.out.println();
        String color = colors[rand.nextInt(colors.length)];
        System.out.println("\t\t\t" + color + ANSI.BLINK + message + ANSI.RESET);
    }
}
class AuthDetails {
    String username;
    String email;
    String password;
    long mobile;
    String firstName;
    String lastName;
    String gender;
    String dob;
    int age;
    List<String> healthIssues;
    public AuthDetails(String username, String email, String password, long mobile,
            String firstName, String lastName, String gender, String dob, int age, List<String> healthIssues) {
        this.username = username;
        this.email = email;
        this.password = password;
        this.mobile = mobile;
        this.firstName = firstName;
        this.lastName = lastName;
        this.gender = gender;
        this.dob = dob;
        this.age = age;
        this.healthIssues = healthIssues;
    }
    public String serialize() {
        StringBuilder sb = new StringBuilder();
        sb.append(username).append(";").append(email).append(";").append(password).append(";")
                .append(mobile).append(";").append(firstName).append(";").append(lastName).append(";")
                .append(gender).append(";").append(dob).append(";").append(age).append(";");
        for (int i = 0; i < healthIssues.size(); i++) {
            sb.append(healthIssues.get(i));
            if (i < healthIssues.size() - 1)
                sb.append(",");
        }
        return sb.toString();
    }
    public static AuthDetails deserialize(String line) {
        try {
            String[] p = line.split(";");
            List<String> issues = new ArrayList<>();
            if (p.length > 9 && !p[9].trim().isEmpty())
                issues = Arrays.asList(p[9].split(","));
            return new AuthDetails(p[0], p[1], p[2], Long.parseLong(p[3]), p[4], p[5], p[6], p[7],
                    Integer.parseInt(p[8]), issues);
        } catch (Exception e) {
            return null;
        }
    }
}
class AuthManager {
    public static void saveAuth(AuthDetails a) {
        try (PrintWriter pw = new PrintWriter(new FileWriter("auth_" + a.username + ".txt"))) {
            pw.print(a.serialize());
            ConsoleUtils.centerText(ANSI.GREEN + "[Auth Saved]" + ANSI.RESET);
        } catch (Exception e) {
            ConsoleUtils.centerText(ANSI.RED + "Error saving auth: " + e.getMessage() + ANSI.RESET);
        }
    }
    public static AuthDetails loadAuth(String username) {
        File f = new File("auth_" + username + ".txt");
        if (!f.exists())
            return null;
        try (BufferedReader br = new BufferedReader(new FileReader(f))) {
            String line = br.readLine();
            return AuthDetails.deserialize(line);
        } catch (Exception e) {
            ConsoleUtils.centerText(ANSI.RED + "Error loading auth: " + e.getMessage() + ANSI.RESET);
            return null;
        }
    }
    public static AuthDetails findByEmail(String email) {
        if (email == null || email.trim().isEmpty())
            return null;
        File dir = new File(".");
        File[] files = dir.listFiles((d, name) -> name.startsWith("auth_") && name.endsWith(".txt"));
        if (files == null)
            return null;
        for (File f : files) {
            try (BufferedReader br = new BufferedReader(new FileReader(f))) {
                String line = br.readLine();
                AuthDetails a = AuthDetails.deserialize(line);
                if (a != null && a.email != null && a.email.equalsIgnoreCase(email))
                    return a;
            } catch (Exception e) {
                /* ignore malformed files */ }
        }
        return null;
    }
    public static AuthDetails findByMobile(long mobile) {
        File dir = new File(".");
        File[] files = dir.listFiles((d, name) -> name.startsWith("auth_") && name.endsWith(".txt"));
        if (files == null)
            return null;
        for (File f : files) {
            try (BufferedReader br = new BufferedReader(new FileReader(f))) {
                String line = br.readLine();
                AuthDetails a = AuthDetails.deserialize(line);
                if (a != null && a.mobile == mobile)
                    return a;
            } catch (Exception e) {
                /* ignore */ }
        }
        return null;
    }
    public static boolean updatePassword(String username, String newPassword) {
        if (username == null || username.trim().isEmpty())
            return false;
        AuthDetails a = loadAuth(username);
        if (a == null)
            return false;
        a.password = newPassword;
        saveAuth(a);
        return true;
    }
}
class ForgotPasswordFlow {
    private static final Random rnd = new Random();
    private static final Map<String, String> pendingCodes = new LinkedHashMap<>();
    public static void recoverByEmailInteractive(Scanner sc) {
        ConsoleUtils.centerText(ANSI.BG_CYAN + ANSI.BLACK + "\n--- Recover by Email ---" + ANSI.RESET);
        ConsoleUtils.centerText(ANSI.YELLOW + "Enter your registered email: " + ANSI.RESET);
        String email = sc.nextLine().trim();
        if (email == null || email.isEmpty() || !Pattern.matches("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+$", email)) {
            ConsoleUtils.centerText(ANSI.RED + "Invalid email format." + ANSI.RESET);
            return;
        }
        AuthDetails a = AuthManager.findByEmail(email);
        if (a == null) {
            ConsoleUtils.centerText(ANSI.RED + "No account found with that email." + ANSI.RESET);
            return;
        }
        String code = generateCode();
        pendingCodes.put(a.username, code);
        ConsoleUtils.centerText(ANSI.YELLOW + "A verification code has been sent to your email (simulated). Code: "
                + ANSI.GREEN + code + ANSI.RESET);
        ConsoleUtils.centerText(ANSI.YELLOW + "Enter the verification code: " + ANSI.RESET);
        String entered = sc.nextLine().trim();
        if (!code.equals(entered)) {
            ConsoleUtils.centerText(ANSI.RED + "Incorrect code. Aborting." + ANSI.RESET);
            pendingCodes.remove(a.username);
            return;
        }
        ConsoleUtils.centerText(ANSI.YELLOW + "Enter new password (min 6 chars): " + ANSI.RESET);
        String np = sc.nextLine().trim();
        if (np.length() < 6) {
            ConsoleUtils.centerText(ANSI.RED + "Password too short. Aborting." + ANSI.RESET);
            pendingCodes.remove(a.username);
            return;
        }
        boolean ok = AuthManager.updatePassword(a.username, np);
        pendingCodes.remove(a.username);
        if (ok)
            ConsoleUtils.centerText(
                    ANSI.BG_GREEN + ANSI.BLACK + "Password reset successful. You can now login with the new password." + ANSI.RESET);
        else
            ConsoleUtils.centerText(ANSI.RED + "Failed to update password. Try again later." + ANSI.RESET);
    }
    public static void recoverByPhoneInteractive(Scanner sc) {
        ConsoleUtils.centerText(ANSI.BG_CYAN + ANSI.BLACK + "\n--- Recover by Phone ---" + ANSI.RESET);
        ConsoleUtils.centerText(ANSI.YELLOW + "Enter your registered mobile (10 digits): " + ANSI.RESET);
        String mstr = sc.nextLine().trim();
        if (mstr == null || !mstr.matches("\\d{10}")) {
            ConsoleUtils.centerText(ANSI.RED + "Invalid phone format." + ANSI.RESET);
            return;
        }
        long mobile = 0;
        try {
            mobile = Long.parseLong(mstr);
        } catch (Exception e) {
            ConsoleUtils.centerText(ANSI.RED + "Invalid phone." + ANSI.RESET);
            return;
        }
        AuthDetails a = AuthManager.findByMobile(mobile);
        if (a == null) {
            ConsoleUtils.centerText(ANSI.RED + "No account found with that phone number." + ANSI.RESET);
            return;
        }
        String code = generateCode();
        pendingCodes.put(a.username, code);
        ConsoleUtils.centerText(
                ANSI.YELLOW + "A verification code has been sent via SMS (simulated). Code: " + ANSI.GREEN + code + ANSI.RESET);
        ConsoleUtils.centerText(ANSI.YELLOW + "Enter the verification code: " + ANSI.RESET);
        String entered = sc.nextLine().trim();
        if (!code.equals(entered)) {
            ConsoleUtils.centerText(ANSI.RED + "Incorrect code. Aborting." + ANSI.RESET);
            pendingCodes.remove(a.username);
            return;
        }
        ConsoleUtils.centerText(ANSI.YELLOW + "Enter new password (min 6 chars): " + ANSI.RESET);
        String np = sc.nextLine().trim();
        if (np.length() < 6) {
            ConsoleUtils.centerText(ANSI.RED + "Password too short. Aborting." + ANSI.RESET);
            pendingCodes.remove(a.username);
            return;
        }
        boolean ok = AuthManager.updatePassword(a.username, np);
        pendingCodes.remove(a.username);
        if (ok)
            ConsoleUtils.centerText(
                    ANSI.BG_GREEN + ANSI.BLACK + "Password reset successful. You can now login with the new password." + ANSI.RESET);
        else
            ConsoleUtils.centerText(ANSI.RED + "Failed to update password. Try again later." + ANSI.RESET);
    }
    public static void recoverByEmailInteractive(Scanner sc, boolean unused) { recoverByEmailInteractive(sc); }
    public static void recoverByPhoneInteractive(Scanner sc, boolean unused) { recoverByPhoneInteractive(sc); }
    private static String generateCode() {
        int c = 100000 + rnd.nextInt(900000);
        return String.valueOf(c);
    }
}
class Disease {
    private String name;
    private List<String> foods;
    private List<String> medications;

    public Disease(String name, List<String> foods, List<String> medications) {
        this.name = name;
        this.foods = foods;
        this.medications = medications;
    }

    public String getName() { return name; }
    public List<String> getFoods() { return foods; }
    public List<String> getMedications() { return medications; }
}
class DiseaseManager {
    private static List<Disease> diseases = new ArrayList<>();

    static {
        diseases.add(new Disease("Cancer",
                Arrays.asList("Broccoli", "Berries", "Green tea", "Tomatoes"),
                Arrays.asList("Chemotherapy", "Radiation therapy", "Immunotherapy")));
        diseases.add(new Disease("Heart Disease",
                Arrays.asList("Oats", "Fish (salmon, tuna)", "Olive oil", "Nuts"),
                Arrays.asList("Statins", "Beta-blockers", "ACE inhibitors")));
        diseases.add(new Disease("Stroke",
                Arrays.asList("Leafy greens", "Blueberries", "Whole grains", "Avocados"),
                Arrays.asList("Blood thinners", "Clot-busting drugs", "Blood pressure meds")));
        diseases.add(new Disease("Type 2 Diabetes",
                Arrays.asList("Whole grains", "Beans", "Leafy greens", "Nuts"),
                Arrays.asList("Metformin", "Insulin (if needed)", "Lifestyle therapy")));
        diseases.add(new Disease("COPD",
                Arrays.asList("Citrus fruits", "Leafy greens", "Lean protein", "Ginger"),
                Arrays.asList("Bronchodilators", "Steroids", "Oxygen therapy")));
        diseases.add(new Disease("Hypertension",
                Arrays.asList("Bananas", "Beets", "Garlic", "Dark chocolate"),
                Arrays.asList("ACE inhibitors", "Diuretics", "Beta-blockers")));
        diseases.add(new Disease("Obesity",
                Arrays.asList("Vegetables", "Lean protein", "Whole grains", "Fruits"),
                Arrays.asList("Lifestyle changes", "Orlistat", "GLP-1 drugs")));
        diseases.add(new Disease("Dementia",
                Arrays.asList("Fatty fish", "Berries", "Walnuts", "Turmeric"),
                Arrays.asList("Cognitive therapy", "Cholinesterase inhibitors")));
        diseases.add(new Disease("Liver Disease",
                Arrays.asList("Coffee", "Leafy greens", "Olive oil", "Fish"),
                Arrays.asList("Antivirals (for Hepatitis)", "Liver-protective meds")));
        diseases.add(new Disease("Cervical Cancer",
                Arrays.asList("Carrots", "Spinach", "Papaya", "Cabbage"),
                Arrays.asList("Surgery", "Radiation", "Chemotherapy", "HPV vaccine")));
    }
    public static void showDiseases(Scanner sc) {
        ConsoleUtils.separator(ANSI.BG_PURPLE);
        ConsoleUtils.centerText(ANSI.BG_PURPLE + ANSI.WHITE + " --- Health Issues Information --- " + ANSI.RESET);
        ConsoleUtils.separator(ANSI.BG_PURPLE);
        for (int i = 0; i < diseases.size(); i++) {
            ConsoleUtils.centerText(ANSI.WHITE + (i + 1) + ". " + ANSI.CYAN + diseases.get(i).getName() + ANSI.RESET);
        }
        ConsoleUtils.centerText(ANSI.WHITE + "0. Back to Dashboard" + ANSI.RESET);
        ConsoleUtils.centerText(ANSI.YELLOW + "Select a disease (1-" + diseases.size() + ") or 0 to exit: " + ANSI.RESET);
        int choice = readIntSafe(sc, 0, diseases.size());        
        if (choice == 0) {
            ConsoleUtils.centerText(ANSI.YELLOW + "Returning to Dashboard..." + ANSI.RESET);
            return;
        }
        Disease d = diseases.get(choice - 1);
        ConsoleUtils.separator(ANSI.BG_YELLOW);
        ConsoleUtils.centerText(ANSI.BG_YELLOW + ANSI.BLACK + " Information for: " + ANSI.BLUE + d.getName() + ANSI.BG_YELLOW + ANSI.BLACK + " " + ANSI.RESET);
        ConsoleUtils.centerText(ANSI.GREEN + "Recommended Foods:" + ANSI.RESET);
        for (String food : d.getFoods()) {
            ConsoleUtils.centerText(ANSI.WHITE + "- " + ANSI.CYAN + food + ANSI.RESET);
        }
        ConsoleUtils.centerText(ANSI.MAGENTA + "Common Medications/Treatments:" + ANSI.RESET);
        for (String med : d.getMedications()) {
            ConsoleUtils.centerText(ANSI.WHITE + "- " + ANSI.PURPLE + med + ANSI.RESET);
        }
        ConsoleUtils.separator(ANSI.BG_YELLOW);        
        ConsoleUtils.centerText(ANSI.YELLOW + "Press Enter to continue..." + ANSI.RESET);
        sc.nextLine();
    }   
    private static int readIntSafe(Scanner sc, int min, int max){
        while(true){
            try{
                String line = sc.nextLine();
                if(line==null || line.trim().isEmpty()) continue;
                int val=Integer.parseInt(line.trim());
                if(val<min || val>max){ ConsoleUtils.centerText(ANSI.RED+"Please enter number between "+min+" and "+max+"."+ANSI.RESET); continue; }
                return val;
            }catch(NumberFormatException e){ ConsoleUtils.centerText(ANSI.RED+"Invalid input. Please enter a number."+ANSI.RESET);}
        }
    }
}
public class HabitTrackerApp {
    private static final Map<Integer, String> BAD_MAP = new LinkedHashMap<>();
    private static final Map<Integer, String> GOOD_MAP = new LinkedHashMap<>();
    static {
        BAD_MAP.put(1, "Drinking Alcohol");
        BAD_MAP.put(2, "Smoking");
        BAD_MAP.put(3, "OverEating Junk Food");
        BAD_MAP.put(4, "Late-Night Sleeping");
        BAD_MAP.put(5, "Skipping Breakfast");
        GOOD_MAP.put(1, "Daily Workouts");
        GOOD_MAP.put(2, "Yoga");
        GOOD_MAP.put(3, "Reading Books");
        GOOD_MAP.put(4, "Playing Mind-Games");
        GOOD_MAP.put(5, "Following a Healthy Diet");
    }
    public static void main(String[] args) {
        Scanner sc = new Scanner(System.in);

        Welcome.main(null);

        ConsoleUtils.separator(ANSI.BG_BLUE);
        ConsoleUtils.centerText(ANSI.BG_BLUE + ANSI.WHITE + " Welcome to Personal Habit Tracker! " + ANSI.RESET);
        ConsoleUtils.separator(ANSI.BG_BLUE);

        boolean exit = false;
        User user = null;
        while (!exit) {
            ConsoleUtils.separator(ANSI.BG_CYAN);
            ConsoleUtils.centerText(ANSI.CYAN + "Are you a new user or existing user?" + ANSI.RESET);
            ConsoleUtils.centerText(ANSI.WHITE + "1. New User  2. Existing User  3. Exit" + ANSI.RESET);
            ConsoleUtils.centerText(ANSI.YELLOW + "Enter choice (1-3): " + ANSI.RESET);
            String line = sc.nextLine().trim();
            if (line.isEmpty())
                continue;
            int ch;
            try {
                ch = Integer.parseInt(line);
            } catch (Exception e) {
                ConsoleUtils.centerText(ANSI.RED + "Invalid choice!" + ANSI.RESET);
                continue;
            }
            switch (ch) {
                case 1:
                    user = signupFlow(sc);
                    if (user != null)
                        exit = true;
                    break;
                case 2:
                    user = loginFlow(sc);
                    if (user != null)
                        exit = true;
                    break;
                case 3:
                    exit = true;
                    break;
                default:
                    ConsoleUtils.centerText(ANSI.RED + "Invalid choice!" + ANSI.RESET);
            }
        }

        if (user == null) {
            ConsoleUtils.centerText(ANSI.BG_RED + ANSI.WHITE + "No user session started. Exiting." + ANSI.RESET);
            sc.close();
            return;
        }

        runAppLoop(sc, user);

        sc.close();
    }
    private static User signupFlow(Scanner sc) {
    ConsoleUtils.centerText(ANSI.YELLOW + "Enter username: " + ANSI.RESET);
    String uname = sc.nextLine().trim();
    if (uname.isEmpty()||!uname.matches("^[a-zA-Z0-9._-]{3,20}$")) {
        ConsoleUtils.centerText(ANSI.RED + "Username cannot be empty." + ANSI.RESET);
        return null;
    }
    if (AuthManager.loadAuth(uname) != null) {
        ConsoleUtils.centerText(ANSI.RED + "Username already exists. Please login instead." + ANSI.RESET);
        return null;
    }
    String email = "";
    boolean valid = false;
    while (!valid) {
        ConsoleUtils.centerText(ANSI.YELLOW + "Enter email (@gmail.com/@yahoo.com): " + ANSI.RESET);
        email = sc.nextLine().trim();
        valid = email.matches("^[A-Za-z0-9.%+-_]+@(gmail\\.com|yahoo\\.com)$");
        if (!valid)
           { ConsoleUtils.centerText(ANSI.RED + "Invalid email!" + ANSI.RESET);
	    continue;}
    }
    String pw = "";
    while(true)
    {
	ConsoleUtils.centerText(ANSI.YELLOW+"Enter Password "+ANSI.RESET);
	pw = sc.nextLine().trim();
    	if(pw.matches("^(?=.*[A-Z])(?=.*[a-z])(?=.*[@#$]).{8,}$"))
    	{
		break;
	    }
        else
	{
		ConsoleUtils.centerText(ANSI.RED+"Weak Password! It must contain atleast one uppercase,lowercase alphabet, numerical digit and spl characters. "+ANSI.RESET);
        	
	}
    }

    long mobile = 0;
    valid = false;
    while (!valid) {
        ConsoleUtils.centerText(ANSI.YELLOW + "Enter mobile (10 digits starting with 9,8,7,6): " + ANSI.RESET);
        String mstr = sc.nextLine().trim();
        if (mstr.matches("\\d{10}") && "9876".contains("" + mstr.charAt(0))) {
            mobile = Long.parseLong(mstr);
            valid = true;
        } else
            ConsoleUtils.centerText(ANSI.RED + "Invalid mobile!" + ANSI.RESET);
    }
    String fn = "";
    while (true) {
        ConsoleUtils.centerText(ANSI.YELLOW + "Enter First Name: " + ANSI.RESET);
        fn = sc.nextLine().trim();
        if (fn.matches("[a-zA-Z]+"))
            break;
        ConsoleUtils.centerText(ANSI.RED + "Invalid first name! Only letters allowed." + ANSI.RESET);
    }
    String ln = "";
    while (true) {
        ConsoleUtils.centerText(ANSI.YELLOW + "Enter Last Name: " + ANSI.RESET);
        ln = sc.nextLine().trim();
        if(ln.matches("[a-zA-Z]+"))
            break;
        ConsoleUtils.centerText(ANSI.RED + "Invalid last name! Only letters allowed." + ANSI.RESET);
    }
    
    String g = "";
    while(true)
    {
	ConsoleUtils.centerText(ANSI.YELLOW + "Enter Gender (M/F/O): " + ANSI.RESET);
	g = sc.nextLine().trim().toUpperCase();
    if(g.matches("^[MFO]$"))
    	break;
    else
{
    ConsoleUtils.centerText(ANSI.RED+"Invalid Gender Input! Please enter M, F or O "+ANSI.RESET);
        
    }
}
    
    String dob = "";
    boolean validDob = false;
    int age = 0;
    while (!validDob) {
	ConsoleUtils.centerText(ANSI.YELLOW + "Enter DOB (dd-mm-yyyy): "+ANSI.RESET);
                dob = sc.nextLine().trim();
        if(!dob.matches("^\\d{2}-\\d{2}-\\d{4}$")) 
        {
                ConsoleUtils.centerText(ANSI.RED+"Invalid date format! Use DD-MM-YYYY."+ANSI.RESET);
	continue;
               
            }
        
        age = calculateAge(dob);
        if (age <=0 || age>100)
        {
            ConsoleUtils.centerText(ANSI.RED+"Invalid DOB!"+ANSI.RESET);
        }
        else{
            
            ConsoleUtils.centerText(ANSI.CYAN+"Age calculated : "+ age +ANSI.RESET);validDob = true;
        }
               
    }
    

    // --- MODIFIED HEALTH ISSUES SELECTION ---
    List<String> issues = new ArrayList<>();
    List<String> validIssues = Arrays.asList("heart", "obesity", "allergy", "kidney", "aids", "cancer", "diabetes", "brain");
    
    ConsoleUtils.centerText(ANSI.PURPLE + "Select Any Previous Health Issues (comma separated numbers, or 'none'):" + ANSI.RESET);
    
    // Display the numbered list of health issues
    for (int i = 0; i < validIssues.size(); i++) {
        ConsoleUtils.centerText(ANSI.WHITE + (i + 1) + ". " + ANSI.CYAN + validIssues.get(i) + ANSI.RESET);
    }
    ConsoleUtils.centerText(ANSI.WHITE + "9. other (Specify Custom Issue)" + ANSI.RESET);
    ConsoleUtils.centerText(ANSI.YELLOW + "Your choices (e.g., 1,5 or other): " + ANSI.RESET);
    
    String hiInput = sc.nextLine().trim().toLowerCase();
    
    if (hiInput.contains("other")) {
        ConsoleUtils.centerText(ANSI.YELLOW + "Enter your custom health issues (comma separated): " + ANSI.RESET);
        String customHi = sc.nextLine().trim();
        if (!customHi.isEmpty()) {
            for (String s : customHi.split(","))
                issues.add(s.trim());
        }
    } else if (!hiInput.isEmpty()) {
        String[] tokens = hiInput.split("[,\\s]+");
        for (String t : tokens) {
            try {
                int index = Integer.parseInt(t.trim());
                if (index > 0 && index <= validIssues.size()) {
                    issues.add(validIssues.get(index - 1));
                }
            } catch (NumberFormatException ignored) {
            }
        }
        if (issues.isEmpty() && !hiInput.isEmpty()) {
            ConsoleUtils.centerText(ANSI.RED + "Invalid selection, no valid issues added." + ANSI.RESET);
        }
    }

    ConsoleUtils.centerText(ANSI.YELLOW + "Choose account type (1-Free, 2-Premium): " + ANSI.RESET);
    int t = readIntSafeStatic(sc, 1, 2);

    AuthDetails auth = new AuthDetails(uname, email, pw, mobile, fn, ln, g, dob, age, issues);
    AuthManager.saveAuth(auth);

    User user = (t == 2) ? new PremiumUser(uname) : new FreeUser(uname);
    FileManager.saveUser(user); 
    
    if (t == 2) {
        User processedUser = handleUpgradeFlow(sc, user);
        user = processedUser; 
        
        if (user instanceof FreeUser) {
            FileManager.saveUser(user); 
            ConsoleUtils.centerText(ANSI.BG_RED + ANSI.WHITE
                    + "Payment failed or cancelled. Registered as Free User." + ANSI.RESET);
        } else {
            ConsoleUtils.centerText(ANSI.BG_GREEN + ANSI.BLACK 
                    + "Premium Subscription Activated!" + ANSI.RESET);
                    ConsoleUtils.centerText(ANSI.BG_GREEN + ANSI.BLACK + " Your Fruit Box is on the Way to your home " + ANSI.RESET);
        }
    } else {
        ConsoleUtils.centerText(ANSI.BG_GREEN + ANSI.BLACK + "User Registered as Free User!" + ANSI.RESET);
    }  
    ConsoleUtils.centerText(ANSI.BG_GREEN + ANSI.BLACK + "Registration Complete! Welcome " + uname + "!" + ANSI.RESET);
    return user;
}
    private static User loginFlow(Scanner sc) {
        ConsoleUtils.centerText(ANSI.YELLOW + "Enter username: " + ANSI.RESET);
        String uname = sc.nextLine().trim();
        AuthDetails auth = AuthManager.loadAuth(uname);
        if (auth == null) {
            ConsoleUtils.centerText(ANSI.RED + "No such user auth record! Signup first." + ANSI.RESET);
            return null;
        }
        boolean success = false;
        while (!success) {
            ConsoleUtils.centerText(ANSI.CYAN + "Login with 1-Email 2-Mobile: " + ANSI.RESET);
            int t = readIntSafeStatic(sc, 1, 2);
            if (t == 1) {
                ConsoleUtils.centerText(ANSI.YELLOW + "Enter email: " + ANSI.RESET);
                String em = sc.nextLine().trim();
                ConsoleUtils.centerText(ANSI.YELLOW + "Enter password: " + ANSI.RESET);
                String pw = sc.nextLine().trim();
                if (em.equals(auth.email) && pw.equals(auth.password))
                    success = true;
                else {
                    ConsoleUtils.centerText(ANSI.RED + "Invalid credentials!" + ANSI.RESET);
                    ConsoleUtils.centerText(ANSI.YELLOW + "Forgot password? 1-Yes  2-No : " + ANSI.RESET);
                    int fpChoice = readIntSafeStatic(sc, 1, 2);
                    if (fpChoice == 1) {
                        ForgotPasswordFlow.recoverByEmailInteractive(sc);
                        auth = AuthManager.loadAuth(uname);
                        if (auth == null)
                            return null;
                    } 
                }
            } else {
                ConsoleUtils.centerText(ANSI.YELLOW + "Enter mobile: " + ANSI.RESET);
                String mstr = sc.nextLine().trim();
                long mob = 0;
                try {
                    mob = Long.parseLong(mstr);
                } catch (Exception e) {
                    ConsoleUtils.centerText(ANSI.RED + "Invalid mobile format!" + ANSI.RESET);
                    continue;
                }
                ConsoleUtils.centerText(ANSI.YELLOW + "Enter password: " + ANSI.RESET);
                String pw = sc.nextLine().trim();
                if (mob == auth.mobile && pw.equals(auth.password))
                    success = true;
                else {
                    ConsoleUtils.centerText(ANSI.RED + "Invalid credentials!" + ANSI.RESET);
                    ConsoleUtils.centerText(ANSI.YELLOW + "Forgot password? 1-Yes  2-No : " + ANSI.RESET);
                    int fpChoice = readIntSafeStatic(sc, 1, 2);
                    if (fpChoice == 1) {
                        ForgotPasswordFlow.recoverByPhoneInteractive(sc);
                        auth = AuthManager.loadAuth(uname);
                        if (auth == null)
                            return null;
                    } 
                }
            }
        }
        ConsoleUtils.centerText(ANSI.BG_GREEN + ANSI.BLACK + "Login Successful! Welcome " + auth.username + ANSI.RESET);
        User user = FileManager.loadUser(uname);
        if (user == null) {
            user = new FreeUser(uname);
            FileManager.saveUser(user);
        }
        return user;
    }

    private static User handleUpgradeFlow(Scanner sc, User user) {
        PremiumUser pu = (user instanceof PremiumUser) ? (PremiumUser) user : new PremiumUser(user.getUsername());
        
        boolean isNewUpgrade = !(user instanceof PremiumUser); 
        ConsoleUtils.separator(ANSI.BG_MAGENTA);
        ConsoleUtils.centerText(ANSI.BG_MAGENTA + ANSI.WHITE + " --- SUBSCRIPTION MANAGEMENT --- " + ANSI.RESET);
        ConsoleUtils.centerText(ANSI.BG_MAGENTA + ANSI.WHITE + " --- PREMIUM PERKS --- " + ANSI.RESET);   
        if (isNewUpgrade) {
            ConsoleUtils.centerText(ANSI.YELLOW + " ----- CultFit Subscription ------" + ANSI.RESET);
            ConsoleUtils.centerText(ANSI.YELLOW + " ----- Personal Trainer ------" + ANSI.RESET);
            ConsoleUtils.centerText(ANSI.YELLOW + " ----- Fruit Box Delivered Daily ------" + ANSI.RESET);
            ConsoleUtils.centerText(ANSI.YELLOW + " ----- Personal Doctor for your habits -----" + ANSI.RESET);
            ConsoleUtils.centerText(ANSI.YELLOW + "You need to subscribe to access Premium Perks!" + ANSI.RESET);
            ConsoleUtils.centerText(ANSI.CYAN + "Your current account type is: Free." + ANSI.RESET);
            
        } else {
            LocalDate expiryDate = pu.getExpiryDate();
            LocalDate today = LocalDate.now();

            if (expiryDate != null && expiryDate.isAfter(today)) {
            } 
            ConsoleUtils.centerText(ANSI.BG_MAGENTA + ANSI.WHITE + " --- PREMIUM PERKS --- " + ANSI.RESET);
            ConsoleUtils.centerText(ANSI.YELLOW + " ----- CultFit Subscription ------" + ANSI.RESET);
            ConsoleUtils.centerText(ANSI.YELLOW + " ----- Personal Trainer ------" + ANSI.RESET);
            ConsoleUtils.centerText(ANSI.YELLOW + " ----- Fruit Box Delivered Daily ------" + ANSI.RESET);
            ConsoleUtils.centerText(ANSI.YELLOW + " ----- Personal Doctor for your habits -----" + ANSI.RESET);
            ConsoleUtils.centerText(ANSI.YELLOW + "Suscribe now to continue enjoying your perks!" + ANSI.RESET);
        }
        
        ConsoleUtils.separator(ANSI.MAGENTA);
        if (isNewUpgrade) {
            for (Habit h : user.getHabits()) pu.addHabit(h);
        }

        ConsoleUtils.separator(ANSI.BG_YELLOW);
        ConsoleUtils.centerText(ANSI.BG_YELLOW + ANSI.BLACK + " --- CONFIRM PAYMENT --- " + ANSI.RESET);

        ConsoleUtils.centerText(ANSI.YELLOW + "Proceed to payment? (yes/no): " + ANSI.RESET);
        String cont = sc.nextLine().trim().toLowerCase();
        if (!cont.equals("yes")) {
            ConsoleUtils.centerText(ANSI.RED + "Payment cancelled." + ANSI.RESET);
            
            if (!isNewUpgrade) { 
                User downgradedUser = new FreeUser(user.getUsername());
                for (Habit h : user.getHabits()) downgradedUser.addHabit(h);
                FileManager.saveUser(downgradedUser); 
                ConsoleUtils.centerText(ANSI.BG_RED + ANSI.WHITE + "Renewal cancelled. Downgrading to Free User." + ANSI.RESET);
                return downgradedUser; 
            }

            return user; 
        }
        boolean paymentSuccess = PaymentPage.processPayment(sc, pu);

        if (!paymentSuccess) {
            if (!isNewUpgrade) {
                User downgradedUser = new FreeUser(user.getUsername());
                FileManager.saveUser(downgradedUser); 
                return downgradedUser;
            }
            ConsoleUtils.centerText(ANSI.RED + "Payment failed or cancelled. Remaining as Free user." + ANSI.RESET);
            return user; 
        }
        if (pu.getAddress() == null || pu.getAddress().isEmpty() || pu.getMobile() == null || pu.getMobile().isEmpty() || isNewUpgrade) {
            if (isNewUpgrade) {
                ConsoleUtils.centerText(ANSI.BG_PURPLE + ANSI.WHITE + " Payment successful! Please enter delivery details for your perks..." + ANSI.RESET);
            } else {
                 ConsoleUtils.centerText(ANSI.BG_PURPLE + ANSI.WHITE + " Payment successful! Confirm delivery details..." + ANSI.RESET);
            }
            ConsoleUtils.centerText(ANSI.YELLOW + "Enter 10-digit mobile for delivery: " + ANSI.RESET);
            String mobile = sc.nextLine().trim();
            while (!mobile.matches("[6789]\\d{9}")) { 
            ConsoleUtils.centerText(ANSI.RED + "Invalid mobile. Enter 10-digit mobile starting with 9,8,7, or 6: " + ANSI.RESET);
            mobile = sc.nextLine().trim();
            }
            pu.setMobile(mobile);
            StringBuilder addressBuilder = new StringBuilder();
            ConsoleUtils.centerText(ANSI.YELLOW + "Enter Door Number/Flat Number: " + ANSI.RESET);
            String doorNo = sc.nextLine().trim();
            addressBuilder.append("Door No: ").append(doorNo).append(", ");
            
            ConsoleUtils.centerText(ANSI.YELLOW + "Enter Area: " + ANSI.RESET);
            addressBuilder.append("Area: ").append(sc.nextLine().trim()).append(", ");
            
            ConsoleUtils.centerText(ANSI.YELLOW + "Enter City: " + ANSI.RESET);
            addressBuilder.append("City: ").append(sc.nextLine().trim()).append(", ");
            
            ConsoleUtils.centerText(ANSI.YELLOW + "Enter Pin Code (6 digits): " + ANSI.RESET);
            String pinCode = sc.nextLine().trim();
            while (!pinCode.matches("\\d{6}")) {
                ConsoleUtils.centerText(ANSI.RED + "Invalid Pin Code. Enter 6 digits: " + ANSI.RESET);
                pinCode = sc.nextLine().trim();
            }
            addressBuilder.append("Pin: ").append(pinCode);
            
            ConsoleUtils.centerText(ANSI.YELLOW + "Enter Landmark (Optional) or press 'S' to skip: " + ANSI.RESET);
            String tempInput = sc.nextLine().trim();
            if (!tempInput.equalsIgnoreCase("S") && !tempInput.isEmpty()) {
                addressBuilder.append(", Landmark: ").append(tempInput);
            }
            
            pu.setAddress(addressBuilder.toString());
        } else {
            ConsoleUtils.centerText(ANSI.GREEN + "Using saved delivery details for renewal." + ANSI.RESET);
        }
        String paymentRecord = pu.getPaymentHistory().get(pu.getPaymentHistory().size() - 1);
        
        String invoiceContent = InvoiceGenerator.generateAndReturnInvoice(pu, paymentRecord, PaymentPage.PLAN_AMOUNT);
        pu.setLastInvoiceContent(invoiceContent);
        
        FileManager.saveUser(pu);

        handleViewInvoice(pu);

        ConsoleUtils.centerText(ANSI.BG_GREEN + ANSI.BLACK + "Subscription " + (isNewUpgrade ? "activated" : "renewed") + "! Welcome back, " + pu.getUsername() + "!" + ANSI.RESET);
        return pu;
    }
    private static void handleViewInvoice(User user) {
        if (!(user instanceof PremiumUser)) {
            return;
        }
        PremiumUser pu = (PremiumUser) user;
        String invoice = pu.getLastInvoiceContent();

        ConsoleUtils.separator(ANSI.BG_MAGENTA);
        ConsoleUtils.centerText(ANSI.BG_MAGENTA + ANSI.WHITE + " --- LAST PREMIUM INVOICE --- " + ANSI.RESET);
        
        if (invoice == null || invoice.isEmpty()) {
             ConsoleUtils.centerText(ANSI.YELLOW + "No recent invoice found. Please make a payment first." + ANSI.RESET);
        } else {
            String[] lines = invoice.split("\n");
            for (String line : lines) {
                
                if (line.contains("==============") && (line.contains(ANSI.BLACK) || line.contains(ANSI.RESET))) {
                     continue;
                }
                
                ConsoleUtils.centerText(line); 
            } 
        }

        ConsoleUtils.separator(ANSI.BG_MAGENTA);
        ConsoleUtils.centerText(ANSI.YELLOW + "Press Enter to continue..." + ANSI.RESET);
        new Scanner(System.in).nextLine();
    }
    private static void runAppLoop(Scanner sc, User user) {
        Reminder reminder = new PopupReminder();
        boolean running = true;
        int maxFreeChoice = 9;
        int maxPremiumChoice = 13; 

        while (running) {
            ConsoleUtils.separator(ANSI.BG_CYAN);
            ConsoleUtils.centerText(ANSI.BG_CYAN + ANSI.BLACK + " --- DASHBOARD --- " + ANSI.RESET);
            ConsoleUtils.separator(ANSI.BG_CYAN);

            ConsoleUtils.centerText(ANSI.YELLOW + "1. Add Habit" + ANSI.RESET);
            ConsoleUtils.centerText(ANSI.GREEN + "2. Mark Habit as Done" + ANSI.RESET);
            ConsoleUtils.centerText(ANSI.PURPLE + "3. View Report" + ANSI.RESET);
            ConsoleUtils.centerText(ANSI.CYAN + "4. Settings (Reminder)" + ANSI.RESET);
            ConsoleUtils.centerText(ANSI.BLUE + "5. View Habit Log" + ANSI.RESET);
            ConsoleUtils.centerText(ANSI.MAGENTA + "6. Save User Data" + ANSI.RESET);
            ConsoleUtils.centerText(ANSI.RED + "7. Health Issues Information" + ANSI.RESET);

            if (user instanceof PremiumUser) {
                ConsoleUtils.centerText(ANSI.GREEN + "8. Premium Perks" + ANSI.RESET);
                ConsoleUtils.centerText(ANSI.YELLOW + "9. Delivery Tracking" + ANSI.RESET);
                ConsoleUtils.centerText(ANSI.PURPLE + "10. Payment History" + ANSI.RESET);
                ConsoleUtils.centerText(ANSI.CYAN + "11. Renew/Manage Subscription (Payment)" + ANSI.RESET);
                ConsoleUtils.centerText(ANSI.MAGENTA + "12. View Last Invoice" + ANSI.RESET); 
                ConsoleUtils.centerText(ANSI.RED + "13. Exit" + ANSI.RESET);
            } else {
                ConsoleUtils.centerText(ANSI.YELLOW + "8. Upgrade to Premium" + ANSI.RESET);
                ConsoleUtils.centerText(ANSI.RED + "9. Exit" + ANSI.RESET);
            }
            ConsoleUtils.separator(ANSI.BG_CYAN);

            ConsoleUtils.centerText(ANSI.YELLOW + "Enter choice: " + ANSI.RESET);
            
            int currentMaxChoice = (user instanceof PremiumUser) ? maxPremiumChoice : maxFreeChoice; 
            int choice = readIntSafeStatic(sc, 1, currentMaxChoice);

            switch (choice) {
                case 1: handleAddHabit(sc, user); break;
                case 2: handleMarkDone(sc, user, reminder); break;
                case 3: user.generateReport(); break;
                case 4:
                    ConsoleUtils.centerText(
                            ANSI.BG_WHITE + ANSI.BLACK + "Choose Reminder: 1-Email, 2-Popup, 3-SMS" + ANSI.RESET);
                    int r = readIntSafeStatic(sc, 1, 3);
                    reminder = (r == 1) ? new EmailReminder() : (r == 2) ? new PopupReminder() : new SMSReminder();
                    if (user instanceof PremiumUser) ((PremiumUser) user).setReminder(reminder);
                    ConsoleUtils.centerText(ANSI.GREEN + "Reminder updated." + ANSI.RESET);
                    break;
                case 5: viewHabitLog(sc, user); break;
                case 6: FileManager.saveUser(user); break;
                case 7: DiseaseManager.showDiseases(sc); break;
                case 8:
                    if (user instanceof PremiumUser) {
                        ((PremiumUser) user).showPremiumPerks(); 
                    } else {
                        user = handleUpgradeFlow(sc, user); 
                    }
                    break;
                case 9:
                    if (user instanceof PremiumUser) {
                        ((PremiumUser) user).showDeliveryTracking(); 
                    } else {
                        FileManager.saveUser(user); 
                        running = false; 
                    }
                    break;
                case 10:
                    if (user instanceof PremiumUser) {
                        ((PremiumUser) user).showPaymentHistory(); 
                    } else ConsoleUtils.centerText(ANSI.RED + "Invalid choice." + ANSI.RESET);
                    break;
                case 11:
                    if (user instanceof PremiumUser) { 
                        user = handleUpgradeFlow(sc, user); 
                    } else ConsoleUtils.centerText(ANSI.RED + "Invalid choice." + ANSI.RESET);
                    break;
                case 12:
                    if (user instanceof PremiumUser) { 
                        handleViewInvoice(user); 
                    } else ConsoleUtils.centerText(ANSI.RED + "Invalid choice." + ANSI.RESET);
                    break;
                case 13:
                    if (user instanceof PremiumUser) { 
                        FileManager.saveUser(user);
                        running = false;
                    } else ConsoleUtils.centerText(ANSI.RED + "Invalid choice." + ANSI.RESET);
                    break;
                default:
                    ConsoleUtils.centerText(ANSI.RED + "Invalid choice." + ANSI.RESET);
            }
        }

        ConsoleUtils.centerText(ANSI.BG_GREEN + ANSI.BLACK + " Goodbye " + user.getUsername()
                + "! Keep building habits! " + ANSI.RESET);
    }

    private static void handleAddHabit(Scanner sc, User user) {
        boolean addingHabits = true;
        while (addingHabits) {
            ConsoleUtils.centerText(ANSI.BG_YELLOW + ANSI.BLACK + "Add Habits Menu" + ANSI.RESET);
            ConsoleUtils.centerText(ANSI.RED + "If you are Addicted to any Bad Habits press 1" + ANSI.RESET);
            ConsoleUtils.centerText(ANSI.GREEN + "If you want to Add Good Habits press 2" + ANSI.RESET);
            ConsoleUtils.centerText(ANSI.WHITE + "0. Back to Dashboard" + ANSI.RESET);
            ConsoleUtils.centerText(ANSI.YELLOW + "Enter choice: " + ANSI.RESET);
            int habitType = readIntSafeStatic(sc, 0, 2);

            if (habitType == 0) {
                addingHabits = false;
                ConsoleUtils.centerText(ANSI.YELLOW + "Returning to Dashboard..." + ANSI.RESET);
                break;
            }

            Map<Integer, String> source = (habitType == 1) ? BAD_MAP : GOOD_MAP;
            ConsoleUtils.centerText((habitType == 1 ? ANSI.RED : ANSI.GREEN)
                    + "Choose Habits (numbers separated by comma or 'all'):" + ANSI.RESET);
            for (Map.Entry<Integer, String> e : source.entrySet())
                ConsoleUtils.centerText(ANSI.WHITE + e.getKey() + ". " + ANSI.CYAN + e.getValue() + ANSI.RESET);
            ConsoleUtils.centerText(ANSI.YELLOW + "Your choices: " + ANSI.RESET);
            String input = sc.nextLine().trim();
            Set<Integer> picks = parseChoicesStatic(input, source.keySet());
            if (picks.isEmpty()) {
                ConsoleUtils.centerText(ANSI.RED + "No valid selection made. Returning to menu." + ANSI.RESET);
                continue;
            }

            for (int p : picks) {
                String hName = source.get(p);
                String duration = chooseDurationStatic(sc, hName);
                Habit h = (habitType == 1) ? new BadHabit(hName, 10, duration) : new GoodHabit(hName, 10, duration);
                user.addHabit(h);
            }
            ConsoleUtils.centerText(ANSI.BG_GREEN + ANSI.BLACK + "Habits added successfully!" + ANSI.RESET);
        }
    }

    private static String chooseDurationStatic(Scanner sc, String hName) {
        ConsoleUtils
                .centerText(ANSI.YELLOW + "Choose course duration for '" + ANSI.CYAN + hName + ANSI.YELLOW + "': 1-1 Month, 2-3 Months, 3-6 Months, 4-1 Year" + ANSI.RESET);
        int choice = readIntSafeStatic(sc, 1, 4);
        switch (choice) {
            case 1: return "1 Month";
            case 2: return "3 Months";
            case 3: return "6 Months";
            default: return "1 Year";
        }
    }

    private static Set<Integer> parseChoicesStatic(String input, Set<Integer> validKeys) {
        Set<Integer> picks = new LinkedHashSet<>();
        if (input == null || input.isEmpty())
            return picks;
        if (input.equalsIgnoreCase("all")) {
            picks.addAll(validKeys);
            return picks;
        }
        String[] tokens = input.split("[,\\s]+");
        for (String t : tokens) {
            try {
                int v = Integer.parseInt(t.trim());
                if (validKeys.contains(v))
                    picks.add(v);
            } catch (NumberFormatException ignored) {
            }
        }
        return picks;
    }

    private static void handleMarkDone(Scanner sc, User user, Reminder reminder) {
        if (user.getHabits().isEmpty()) {
            ConsoleUtils.centerText(ANSI.RED + "No habits found!" + ANSI.RESET);
            return;
        }

        boolean markingHabits = true;
        while (markingHabits) {
            ConsoleUtils.centerText(ANSI.BG_YELLOW + ANSI.BLACK
                    + "Select habit to mark done (multiple numbers separated by commas):" + ANSI.RESET);
            for (int i = 0; i < user.getHabits().size(); i++) {
                Habit h = user.getHabits().get(i);
                ConsoleUtils.centerText(ANSI.WHITE + (i + 1) + ". " + ANSI.GREEN + h.getName() + ANSI.WHITE + " - Last note: " + ANSI.PURPLE + h.getLatestNote() + ANSI.RESET);
            }
            ConsoleUtils.centerText(ANSI.WHITE + "0. Back to Dashboard" + ANSI.RESET);
            ConsoleUtils.centerText(ANSI.YELLOW + "Your choices: " + ANSI.RESET);
            String input = sc.nextLine().trim();

            if (input.equals("0")) {
                markingHabits = false;
                ConsoleUtils.centerText(ANSI.YELLOW + "Returning to Dashboard..." + ANSI.RESET);
                break;
            }

            String[] tokens = input.split("[,\\s]+");
            boolean updated = false;
            for (String t : tokens) {
                try {
                    int idx = Integer.parseInt(t.trim());
                    if (idx > 0 && idx <= user.getHabits().size()) {
                        Habit h = user.getHabits().get(idx - 1);
                        if (h.isMarkedToday()) {
                            LocalDate nextDate = LocalDate.now().plusDays(1);
                            String formattedDate = nextDate.format(DateTimeFormatter.ofPattern("dd/MM/yyyy"));
                            ConsoleUtils.centerText(
                                    ANSI.RED + "You can't add Streaks Multiple Times in a Single Day" + ANSI.RESET);
                            ConsoleUtils.centerText(
                                    ANSI.YELLOW + "You can add your next Streak on " + ANSI.CYAN + formattedDate + ANSI.RESET);
                            continue;
                        }
                        ConsoleUtils.centerText(ANSI.YELLOW +
                                "Enter a short description of what you did today for '" + ANSI.CYAN + h.getName() + ANSI.YELLOW + "': " + ANSI.RESET);
                        String note = sc.nextLine().trim();
                        h.markDone(note);
                        updated = true;
                        LocalDate today = LocalDate.now();
                        String formattedDate = today.format(DateTimeFormatter.ofPattern("dd/MM/yyyy"));
                        ConsoleUtils.centerText(ANSI.BG_GREEN + ANSI.BLACK + "Streak 1 has been added on " + formattedDate + " for "
                                + h.getName() + "." + ANSI.RESET);
                    }
                } catch (NumberFormatException ignored) {
                }
            }
            if (updated) {
                if (user instanceof PremiumUser)
                    ((PremiumUser) user).getReminder().sendReminder("Great! You updated your habit(s).");
                else
                    reminder.sendReminder("Great! You updated your habit(s).");
            } else {
                ConsoleUtils.centerText(ANSI.RED + "No valid selection made. Returning to menu." + ANSI.RESET);
            }
            ConsoleUtils.centerText(ANSI.YELLOW + "Press Enter to continue..." + ANSI.RESET);
            sc.nextLine(); 
        }
    }

    private static void viewHabitLog(Scanner sc, User user) {
        if (user.getHabits().isEmpty()) {
            ConsoleUtils.centerText(ANSI.RED + "No habits found!" + ANSI.RESET);
            return;
        }

        boolean viewingLog = true;
        while (viewingLog) {
            ConsoleUtils.centerText(ANSI.BG_YELLOW + ANSI.BLACK + "Select habit to view log:" + ANSI.RESET);
            for (int i = 0; i < user.getHabits().size(); i++)
                ConsoleUtils.centerText(ANSI.WHITE + (i + 1) + ". " + ANSI.BLUE + user.getHabits().get(i).getName() + ANSI.RESET);
            ConsoleUtils.centerText(ANSI.WHITE + "0. Back to Dashboard" + ANSI.RESET);
            ConsoleUtils.centerText(ANSI.YELLOW + "Enter choice: " + ANSI.RESET);
            int idx = readIntSafeStatic(sc, 0, user.getHabits().size());

            if (idx == 0) {
                viewingLog = false;
                ConsoleUtils.centerText(ANSI.YELLOW + "Returning to Dashboard..." + ANSI.RESET);
                break;
            }

            Habit h = user.getHabits().get(idx - 1);
            ConsoleUtils.separator(ANSI.BG_PURPLE);
            ConsoleUtils.centerText(ANSI.BG_PURPLE + ANSI.WHITE + "Log for: " + ANSI.CYAN + h.getName() + ANSI.RESET);
            Map<LocalDate, String> notes = h.getAllNotes();
            if (notes.isEmpty())
                ConsoleUtils.centerText(ANSI.YELLOW + "No logs yet for this habit." + ANSI.RESET);
            else
                for (Map.Entry<LocalDate, String> e : notes.entrySet())
                    ConsoleUtils.centerText(ANSI.GREEN + e.getKey().toString() + ANSI.WHITE + " -> " + ANSI.MAGENTA + e.getValue() + ANSI.RESET);
            ConsoleUtils.separator(ANSI.BG_PURPLE);
        }
    }
    private static int readIntSafeStatic(Scanner sc, int min, int max) {
        while (true) {
            try {
                String line = sc.nextLine();
                if (line == null || line.trim().isEmpty())
                    continue;
                int val = Integer.parseInt(line.trim());
                if (val < min || val > max) {
                    ConsoleUtils.centerText(
                            ANSI.RED + "Please enter number between " + min + " and " + max + "." + ANSI.RESET);
                    continue;
                }
                return val;
            } catch (NumberFormatException e) {
                ConsoleUtils.centerText(ANSI.RED + "Invalid input. Please enter a number." + ANSI.RESET);
            }
        }
    }

    private static int calculateAge(String dob) {
        try {
            DateTimeFormatter fmt = DateTimeFormatter.ofPattern("dd-MM-yyyy");
            LocalDate birthDate = LocalDate.parse(dob, fmt);
            LocalDate now = LocalDate.now();
            return (int) ChronoUnit.YEARS.between(birthDate, now);
        } catch (Exception e) {
            return 0;
        }
    }
}