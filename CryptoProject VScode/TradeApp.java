import java.io.*;
import java.util.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

// ---------------------------------------------------------
// 1. Utilities (Colors & Formatting)
// ---------------------------------------------------------
class UIUtils {
    public static final String RESET = "\u001B[0m";
    public static final String RED = "\u001B[31m";
    public static final String GREEN = "\u001B[32m";
    public static final String YELLOW = "\u001B[33m";
    public static final String BLUE = "\u001B[34m";

    public static String colorize(String text, String color) {
        return color + text + RESET;
    }

    public static String formatMoney(double amount) {
        return String.format("$%,.2f", amount);
    }
}

// ---------------------------------------------------------
// 2. Exception Classes 
// ---------------------------------------------------------
class SymbolNotFoundException extends Exception {
    public SymbolNotFoundException(String message) { super(message); }
}

class InvalidTradeException extends Exception {
    public InvalidTradeException(String message) { super(message); }
}

// ---------------------------------------------------------
// 3. Asset & Crypto Models 
// ---------------------------------------------------------
abstract class Asset {
    protected String symbol;
    protected double quantity;

    public Asset(String symbol, double quantity) {
        this.symbol = symbol;
        this.quantity = quantity;
    }
    public String getSymbol() { return symbol; }
    public double getQuantity() { return quantity; }
    public abstract String getDetails(); 
}

class Crypto extends Asset {
    public Crypto(String symbol, double quantity) {
        super(symbol, quantity);
    }
    @Override
    public String getDetails() {
        return "Crypto Asset: " + symbol + " | Qty: " + quantity;
    }
}

// ---------------------------------------------------------
// 4. Trade Model 
// ---------------------------------------------------------
class Trade {
    private String symbol;
    private double quantity;
    private double price;
    private String type; 
    private LocalDateTime timestamp;

    public Trade(String symbol, double quantity, double price, String type) {
        this.symbol = symbol;
        this.quantity = quantity;
        this.price = price;
        this.type = type;
        this.timestamp = LocalDateTime.now();
    }
    
    // For loading from CSV
    public Trade(String timestampStr, String symbol, double quantity, double price, String type) {
        this.timestamp = LocalDateTime.parse(timestampStr);
        this.symbol = symbol;
        this.quantity = quantity;
        this.price = price;
        this.type = type;
    }

    public String getSymbol() { return symbol; }
    public double getQuantity() { return quantity; }
    public double getPrice() { return price; }
    public String getType() { return type; }
    public LocalDateTime getTimestamp() { return timestamp; }
    
    @Override
    public String toString() {
        return String.format("%s,%s,%.4f,%.2f,%s", timestamp, symbol, quantity, price, type);
    }
}

// ---------------------------------------------------------
// 5. Valuation Service 
// ---------------------------------------------------------
interface ValuationService {
    double calculatePortfolioValue(List<Trade> trades, Map<String, Double> currentPrices);
    double calculateProfitLoss(List<Trade> trades, Map<String, Double> currentPrices);
}

class SimpleValuationService implements ValuationService {
    @Override
    public double calculatePortfolioValue(List<Trade> trades, Map<String, Double> currentPrices) {
        double totalValue = 0;
        Map<String, Double> holdings = getHoldings(trades);

        for (Map.Entry<String, Double> entry : holdings.entrySet()) {
            String symbol = entry.getKey();
            double qty = entry.getValue();
            if (currentPrices.containsKey(symbol)) {
                totalValue += qty * currentPrices.get(symbol);
            }
        }
        return totalValue;
    }

    @Override
    public double calculateProfitLoss(List<Trade> trades, Map<String, Double> currentPrices) {
        double totalInvestment = 0;
        double currentPortfolioValue = calculatePortfolioValue(trades, currentPrices);

        for (Trade t : trades) {
            if (t.getType().equalsIgnoreCase("BUY")) {
                totalInvestment += (t.getQuantity() * t.getPrice());
            } else {
                totalInvestment -= (t.getQuantity() * t.getPrice());
            }
        }
        return currentPortfolioValue - totalInvestment;
    }

    // Helper to get net quantities
    public Map<String, Double> getHoldings(List<Trade> trades) {
        Map<String, Double> holdings = new HashMap<>();
        for (Trade t : trades) {
            holdings.putIfAbsent(t.getSymbol(), 0.0);
            if (t.getType().equalsIgnoreCase("BUY")) {
                holdings.put(t.getSymbol(), holdings.get(t.getSymbol()) + t.getQuantity());
            } else {
                holdings.put(t.getSymbol(), holdings.get(t.getSymbol()) - t.getQuantity());
            }
        }
        return holdings;
    }
}

// ---------------------------------------------------------
// 6. Price Observer 
// ---------------------------------------------------------
class PriceObserver {
    public void checkAlerts(String symbol, double price) {
        double threshold = 50000.00; 
        if (price > threshold && symbol.equalsIgnoreCase("BTC")) {
            System.out.println(UIUtils.colorize("\n[ALERT] " + symbol + " has crossed $50,000! Current: " + UIUtils.formatMoney(price), UIUtils.YELLOW));
        }
    }
}

// ---------------------------------------------------------
// 7. CSV Handler 
// ---------------------------------------------------------
class CSVHandler {
    private static final String TRADES_FILE = "trades.csv";
    private static final String PRICES_FILE = "prices.csv";

    public CSVHandler() {
        createFileIfNotExists(TRADES_FILE);
        initPricesFile();
    }

    private void createFileIfNotExists(String filename) {
        File file = new File(filename);
        if (!file.exists()) {
            try { file.createNewFile(); } catch (IOException e) { System.out.println("Error creating " + filename); }
        }
    }

    private void initPricesFile() {
        File file = new File(PRICES_FILE);
        if (!file.exists()) {
            writePrices(new HashMap<>() {{ put("BTC", 65000.00); put("ETH", 3200.00); }});
        }
    }

    public void writeTrade(Trade trade) {
        try (PrintWriter pw = new PrintWriter(new FileWriter(TRADES_FILE, true))) {
            pw.println(trade.toString());
        } catch (IOException e) { System.out.println("Error writing trade: " + e.getMessage()); }
    }

    public List<Trade> readTrades() {
        List<Trade> trades = new ArrayList<>();
        File file = new File(TRADES_FILE);
        if (!file.exists()) return trades;

        try (BufferedReader br = new BufferedReader(new FileReader(file))) {
            String line;
            while ((line = br.readLine()) != null) {
                String[] parts = line.split(",");
                if (parts.length == 5) {
                    trades.add(new Trade(parts[0], parts[1], Double.parseDouble(parts[2]), 
                                         Double.parseDouble(parts[3]), parts[4]));
                }
            }
        } catch (IOException e) { System.out.println("Error reading trades."); }
        return trades;
    }

    public Map<String, Double> readPrices() {
        Map<String, Double> prices = new HashMap<>();
        File file = new File(PRICES_FILE);
        if (!file.exists()) initPricesFile();

        try (BufferedReader br = new BufferedReader(new FileReader(file))) {
            String line;
            while ((line = br.readLine()) != null) {
                String[] parts = line.split(",");
                if (parts.length == 2) {
                    prices.put(parts[0].trim().toUpperCase(), Double.parseDouble(parts[1].trim()));
                }
            }
        } catch (IOException | NumberFormatException e) {
            prices.put("BTC", 65000.00); prices.put("ETH", 3200.00);
        }
        return prices;
    }

    public void writePrices(Map<String, Double> prices) {
        try (PrintWriter pw = new PrintWriter(new FileWriter(PRICES_FILE))) {
            for (Map.Entry<String, Double> entry : prices.entrySet()) {
                pw.println(entry.getKey() + "," + entry.getValue());
            }
        } catch (IOException e) { System.out.println("Error saving prices: " + e.getMessage()); }
    }
}

// ---------------------------------------------------------
// 8. Main Application 
// ---------------------------------------------------------
public class TradeApp {
    private static Scanner scanner = new Scanner(System.in);
    private static CSVHandler csvHandler = new CSVHandler();
    private static SimpleValuationService valuationService = new SimpleValuationService();
    private static PriceObserver observer = new PriceObserver();

    public static void main(String[] args) {
        System.out.println(UIUtils.colorize("=== Crypto Portfolio Tracker ===", UIUtils.BLUE));
        
        while (true) {
            System.out.println("\n-----------------------------");
            System.out.println("1. Add Trade");
            System.out.println("2. View Portfolio");
            System.out.println("3. View P&L Report");
            System.out.println("4. View Trade History");
            System.out.println("5. Update Market Prices");
            System.out.println("6. Exit");
            System.out.print("Select option: ");
            
            String input = scanner.next();
            int choice = -1;
            try {
                choice = Integer.parseInt(input);
            } catch (NumberFormatException e) {
                System.out.println(UIUtils.colorize("Invalid input. Please enter a number.", UIUtils.RED));
                continue;
            }
            
            try {
                switch (choice) {
                    case 1: addTrade(); break;
                    case 2: viewPortfolio(); break;
                    case 3: viewPnL(); break;
                    case 4: viewHistory(); break;
                    case 5: updatePrices(); break;
                    case 6: 
                        System.out.println("Exiting... Goodbye!"); 
                        System.exit(0);
                    default: System.out.println(UIUtils.colorize("Invalid option.", UIUtils.RED));
                }
            } catch (InvalidTradeException | SymbolNotFoundException e) {
                System.out.println(UIUtils.colorize("Error: " + e.getMessage(), UIUtils.RED));
            }
        }
    }

    private static void addTrade() throws InvalidTradeException, SymbolNotFoundException {
        Map<String, Double> marketPrices = csvHandler.readPrices();

        System.out.println("\n--- Market Prices ---");
        System.out.printf("%-10s %s%n", "Coin", "Price");
        marketPrices.forEach((k, v) -> System.out.printf("%-10s %s%n", k, UIUtils.formatMoney(v)));
        System.out.println("---------------------");

        // --- Improved Input Loop ---
        String symbol = "";
        while (true) {
            System.out.print("Enter Symbol (BTC/ETH): ");
            symbol = scanner.next().toUpperCase();
            if (symbol.equals("BTC") || symbol.equals("ETH")) break;
            System.out.println(UIUtils.colorize("Invalid symbol. Please enter BTC or ETH.", UIUtils.RED));
        }

        // --- Fetch Specific Holdings ---
        List<Trade> history = csvHandler.readTrades();
        Map<String, Double> holdings = valuationService.getHoldings(history);
        double currentQty = holdings.getOrDefault(symbol, 0.0);
        
        // Calculate Avg Buy Price
        double totalCost = 0;
        double buyQty = 0;
        for (Trade t : history) {
            if (t.getSymbol().equals(symbol) && t.getType().equals("BUY")) {
                totalCost += t.getQuantity() * t.getPrice();
                buyQty += t.getQuantity();
            }
        }
        double avgBuyPrice = (buyQty > 0) ? (totalCost / buyQty) : 0.0;

        System.out.println(UIUtils.colorize("\nSelected: " + symbol, UIUtils.BLUE));
        System.out.printf("Holdings: %.4f %s | Avg Buy Cost: %s%n", currentQty, symbol, UIUtils.formatMoney(avgBuyPrice));

        System.out.print("Enter Quantity: ");
        double qty = scanner.nextDouble();
        System.out.print("Enter Price (USD): ");
        double price = scanner.nextDouble();
        
        String type = "";
        while (true) {
            System.out.print("Type (BUY/SELL): ");
            type = scanner.next().toUpperCase();
            if (type.equals("BUY") || type.equals("SELL")) break;
            System.out.println("Invalid type. Enter BUY or SELL.");
        }

        if (qty <= 0 || price <= 0) throw new InvalidTradeException("Quantity and Price must be positive."); 

        if (type.equals("SELL")) {
            if (currentQty < qty) {
                 throw new InvalidTradeException("Insufficient balance. You only have " + currentQty + " " + symbol);
            }
            double tradePnL = (price - avgBuyPrice) * qty;
            if (tradePnL >= 0) {
                System.out.println(UIUtils.colorize("[WARNING] Projected Profit: " + UIUtils.formatMoney(tradePnL), UIUtils.GREEN));
            } else {
                System.out.println(UIUtils.colorize("[WARNING] Projected Loss: " + UIUtils.formatMoney(tradePnL), UIUtils.RED));
            }
        }

        // --- NEW: Confirmation Step ---
        System.out.printf("Confirm transaction: %s %.4f %s @ %s? (confirm/cancel): ", 
            type, qty, symbol, UIUtils.formatMoney(price));
        String confirm = scanner.next().toLowerCase();

        if (!confirm.equals("confirm") && !confirm.startsWith("y")) {
            System.out.println(UIUtils.colorize("Transaction cancelled.", UIUtils.YELLOW));
            return; // Exit method without saving
        }
        // -------------------------------

        Trade trade = new Trade(symbol, qty, price, type);
        csvHandler.writeTrade(trade);
        observer.checkAlerts(symbol, price);
        System.out.println(UIUtils.colorize("Trade recorded successfully.", UIUtils.GREEN));
    }

    private static void viewPortfolio() {
        List<Trade> trades = csvHandler.readTrades();
        Map<String, Double> holdings = valuationService.getHoldings(trades);
        Map<String, Double> prices = csvHandler.readPrices();

        System.out.println("\n" + UIUtils.colorize("--- Portfolio Summary ---", UIUtils.BLUE));
        System.out.printf("%-10s %-15s %-15s %-15s%n", "Symbol", "Quantity", "Market Price", "Total Value");
        System.out.println("----------------------------------------------------------");

        double grandTotal = 0;
        for (Map.Entry<String, Double> entry : holdings.entrySet()) {
            String sym = entry.getKey();
            double qty = entry.getValue();
            double price = prices.getOrDefault(sym, 0.0);
            double val = qty * price;
            grandTotal += val;

            if (qty > 0) {
                System.out.printf("%-10s %-15.4f %-15s %-15s%n", 
                    sym, qty, UIUtils.formatMoney(price), UIUtils.formatMoney(val));
            }
        }
        System.out.println("----------------------------------------------------------");
        System.out.printf("%-42s %s%n", "TOTAL PORTFOLIO:", UIUtils.colorize(UIUtils.formatMoney(grandTotal), UIUtils.GREEN));
    }

    private static void viewPnL() {
        List<Trade> trades = csvHandler.readTrades();
        Map<String, Double> currentPrices = csvHandler.readPrices();
        
        if (trades.isEmpty()) {
            System.out.println("No trades found.");
            return;
        }

        double totalValue = valuationService.calculatePortfolioValue(trades, currentPrices);
        double pnl = valuationService.calculateProfitLoss(trades, currentPrices);

        String pnlColor = (pnl >= 0) ? UIUtils.GREEN : UIUtils.RED;

        System.out.println("\n" + UIUtils.colorize("--- P&L Report ---", UIUtils.BLUE));
        System.out.printf("Current Portfolio Value: %s%n", UIUtils.formatMoney(totalValue));
        System.out.printf("Total Profit/Loss:       %s%n", UIUtils.colorize(UIUtils.formatMoney(pnl), pnlColor));
    }

    private static void viewHistory() {
        List<Trade> trades = csvHandler.readTrades();
        if (trades.isEmpty()) {
            System.out.println("No history available.");
            return;
        }
        System.out.println("\n" + UIUtils.colorize("--- Trade History ---", UIUtils.BLUE));
        System.out.printf("%-20s %-8s %-8s %-12s %-12s%n", "Date", "Symbol", "Type", "Quantity", "Price");
        System.out.println("----------------------------------------------------------------");
        
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
        
        for (Trade t : trades) {
            String typeColor = t.getType().equalsIgnoreCase("BUY") ? UIUtils.GREEN : UIUtils.RED;
            System.out.printf("%-20s %-8s %-8s %-12.4f %-12s%n", 
                t.getTimestamp().format(formatter), 
                t.getSymbol(), 
                UIUtils.colorize(t.getType(), typeColor), 
                t.getQuantity(), 
                UIUtils.formatMoney(t.getPrice()));
        }
    }

    private static void updatePrices() {
        Map<String, Double> prices = csvHandler.readPrices();
        System.out.println("\n" + UIUtils.colorize("--- Update Market Prices ---", UIUtils.BLUE));
        
        for (String key : prices.keySet()) {
            System.out.printf("Current %s Price: %s. Enter new (or 0 to keep): ", key, UIUtils.formatMoney(prices.get(key)));
            double newPrice = scanner.nextDouble();
            if (newPrice > 0) {
                prices.put(key, newPrice);
            }
        }
        csvHandler.writePrices(prices);
        System.out.println(UIUtils.colorize("Prices updated successfully!", UIUtils.GREEN));
    }
}