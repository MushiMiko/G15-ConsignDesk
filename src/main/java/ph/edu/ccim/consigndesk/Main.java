package ph.edu.ccim.consigndesk;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.*;
import java.time.LocalDate;
import java.util.*;

/** A small, transaction-aware terminal application for the G15 consignment case. */
public final class Main {
    private static final Scanner IN = new Scanner(System.in);
    private static Connection db;
    private static final String C = "\u001b[36m", G = "\u001b[32m", Y = "\u001b[33m", R = "\u001b[31m", M = "\u001b[0m";

    public static void main(String[] args) {
        if (Arrays.asList(args).contains("--cli")) { runCli(); return; }
        DesktopApp.launch();
    }

    private static void runCli() {
        System.out.println("\n  CONSIGNDESK  /  Consignment operations\n  ───────────────────────────────────────");
        try {
            db = connect();
            System.out.printf("  %sConnected%s  %s%n", G, M, db.getMetaData().getURL());
            menu();
        } catch (SQLException e) {
            System.err.println("\n  Database connection failed: " + e.getMessage());
            System.err.println("  Check database/initial-schema-and-sample-data.sql and the settings in README.md.");
        }
    }

    private static Connection connect() throws SQLException {
        Properties p = new Properties();
        Path file = Path.of("config.properties");
        if (Files.exists(file)) try (var in = Files.newInputStream(file)) { p.load(in); } catch (IOException e) { throw new SQLException("Cannot read config.properties", e); }
        String url = setting("CONSIGNDESK_DB_URL", p, "db.url", "jdbc:mysql://localhost:3306/G15_consign?serverTimezone=Asia/Manila&useSSL=false&allowPublicKeyRetrieval=true");
        String user = setting("CONSIGNDESK_DB_USER", p, "db.user", "root");
        String pass = setting("CONSIGNDESK_DB_PASSWORD", p, "db.password", "");
        return DriverManager.getConnection(url, user, pass);
    }
    private static String setting(String env, Properties p, String key, String fallback) {
        String v = System.getenv(env); return v != null ? v : p.getProperty(key, fallback);
    }

    private static void menu() {
        while (true) {
            System.out.printf("%n%s  OVERVIEW%s%n  1  Dashboard and alerts     2  Store ledger       3  Stock by placement%n  4  Sales and settlement      5  Returns            6  Product performance%n  7  Overdue balances          8  Monthly summary    9  Export report to CSV%n%n%s  RECORDS%s%n 10  Stores                    11  Products           12  New placement%n 13  Record sale               14  Record return     15  Record remittance%n  0  Exit%n", C, M, C, M);
            switch (ask("Choose", "1")) {
                case "1" -> safe(Main::dashboard); case "2" -> safe(Main::storeLedger); case "3" -> safe(Main::stockReport);
                case "4" -> safe(Main::salesReport); case "5" -> safe(Main::returnsReport); case "6" -> safe(Main::productReport);
                case "7" -> safe(Main::overdueReport); case "8" -> safe(Main::monthlyReport); case "9" -> safe(Main::exportCsv);
                case "10" -> safe(Main::manageStores); case "11" -> safe(Main::manageProducts); case "12" -> safe(Main::newPlacement);
                case "13" -> safe(Main::recordSale); case "14" -> safe(Main::recordReturn); case "15" -> safe(Main::recordRemittance);
                case "0" -> { try { db.close(); } catch (SQLException ignored) {} System.out.println("\n  Session closed. See you next time.\n"); return; }
                default -> note("Choose a number from 0 to 15.");
            }
        }
    }

    @FunctionalInterface private interface Action { void run() throws Exception; }
    private static void safe(Action a) { try { a.run(); } catch (Exception e) { System.out.printf("%n  %sCould not complete:%s %s%n", R, M, clean(e.getMessage())); } }
    private static String clean(String s) { return s == null ? "Unexpected error." : s.replaceAll("[\r\n]+", " "); }
    private static String ask(String label, String def) { System.out.printf("  %s%s%s%s%s ", C, label, M, def.isEmpty() ? "" : " [" + def + "]", ":"); String s = IN.nextLine().trim(); return s.isEmpty() ? def : s; }
    private static String required(String label) { while (true) { String s = ask(label, ""); if (!s.isBlank()) return s; note("This field is required."); } }
    private static int positiveInt(String label) { while (true) try { int n = Integer.parseInt(required(label)); if (n > 0) return n; } catch (NumberFormatException ignored) {} }
    private static BigDecimal money(String label, boolean allowZero) {
        while (true) try { BigDecimal n = new BigDecimal(required(label)); if (n.scale() <= 2 && (allowZero ? n.signum() >= 0 : n.signum() > 0)) return n.setScale(2); } catch (NumberFormatException ignored) {}
    }
    private static LocalDate date(String label) { while (true) try { return LocalDate.parse(ask(label, LocalDate.now().toString())); } catch (Exception e) { note("Use YYYY-MM-DD."); } }
    private static void note(String s) { System.out.println("  " + s); }
    private static String id(String prefix) { return prefix + LocalDate.now().getYear() + "-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT); }
    private static String enumChoice(String label, String... choices) {
        while (true) { String v = ask(label + " (" + String.join("/", choices) + ")", ""); for (String c : choices) if (c.equalsIgnoreCase(v)) return c; note("Select one of the listed values."); }
    }
    private static PreparedStatement prep(String sql, Object... values) throws SQLException {
        PreparedStatement ps = db.prepareStatement(sql); for (int i=0;i<values.length;i++) ps.setObject(i+1, values[i]); return ps;
    }
    private static int update(String sql, Object... values) throws SQLException { try (PreparedStatement ps=prep(sql,values)) { return ps.executeUpdate(); } }
    private static void rows(String title, String sql, Object... values) throws SQLException {
        System.out.printf("%n  %s%s%s%n", C, title, M);
        try (PreparedStatement ps=prep(sql,values); ResultSet rs=ps.executeQuery()) {
            ResultSetMetaData md=rs.getMetaData(); int n=md.getColumnCount(); List<String[]> data=new ArrayList<>(); int[] widths=new int[n];
            for(int i=1;i<=n;i++){ widths[i-1]=Math.min(34,Math.max(8,md.getColumnLabel(i).length())); }
            while(rs.next()){ String[] row=new String[n]; for(int i=1;i<=n;i++){ Object o=rs.getObject(i); row[i-1]=o==null?"—":o.toString(); widths[i-1]=Math.min(34,Math.max(widths[i-1],row[i-1].length())); } data.add(row); }
            if(data.isEmpty()){note("No records found.");return;}
            StringBuilder line=new StringBuilder("  "); for(int i=1;i<=n;i++) line.append(String.format("%-"+widths[i-1]+"s  ",md.getColumnLabel(i)));
            System.out.println(line); System.out.println("  "+"─".repeat(Math.min(140,line.length()-2)));
            for(String[] row:data){StringBuilder out=new StringBuilder("  "); for(int i=0;i<n;i++) out.append(String.format("%-"+widths[i]+"s  ",row[i].length()>widths[i]?row[i].substring(0,widths[i]-1)+"…":row[i])); System.out.println(out);}
            System.out.printf("%n  %d row(s)%n",data.size());
        }
    }
    private static void dashboard() throws SQLException {
        rows("Portfolio at a glance", "SELECT (SELECT COUNT(*) FROM stores WHERE storest='Active') active_stores,(SELECT COUNT(*) FROM products WHERE prodst='Active') active_products,(SELECT COUNT(*) FROM placements) placement_lines,(SELECT COALESCE(SUM(qty*saleprc),0) FROM movements WHERE movetype='Sale') gross_sales,(SELECT COALESCE(SUM(due-allocated),0) FROM (SELECT m.move_no,ROUND(m.qty*m.saleprc*(1-p.commrate/100),2) due,COALESCE(r.allocated,0) allocated FROM movements m JOIN placements p ON p.place_no=m.place_no LEFT JOIN (SELECT move_no,SUM(amount) allocated FROM remittances GROUP BY move_no) r ON r.move_no=m.move_no WHERE m.movetype='Sale') x) open_balance");
        rows("Needs attention", "SELECT s.store_no,s.storname,COUNT(*) overdue_sales,FORMAT(SUM(b.due-b.paid),2) overdue_due FROM (SELECT m.move_no,m.place_no,m.eventdt,DATE_ADD(m.eventdt,INTERVAL p.due_days DAY) due_date,ROUND(m.qty*m.saleprc*(1-p.commrate/100),2) due,COALESCE(SUM(r.amount),0) paid FROM movements m JOIN placements p ON p.place_no=m.place_no LEFT JOIN remittances r ON r.move_no=m.move_no WHERE m.movetype='Sale' GROUP BY m.move_no) b JOIN placements p ON p.place_no=b.place_no JOIN stores s ON s.store_no=p.store_no WHERE b.due_date<CURDATE() AND b.due>b.paid GROUP BY s.store_no,s.storname ORDER BY SUM(b.due-b.paid) DESC LIMIT 8");
    }
    private static void storeLedger() throws SQLException { String store=required("Store number"); rows("Store activity — "+store,"SELECT m.move_no,m.eventdt,p.place_no,pr.prodname,m.movetype,m.qty,m.saleprc,ROUND(m.qty*m.saleprc*(1-p.commrate/100),2) supplier_due,COALESCE(r.paid,0) remitted FROM movements m JOIN placements p ON p.place_no=m.place_no JOIN products pr ON pr.prodcode=p.prodcode LEFT JOIN (SELECT move_no,SUM(amount) paid FROM remittances GROUP BY move_no) r ON r.move_no=m.move_no WHERE p.store_no=? ORDER BY m.eventdt DESC,m.move_no DESC",store); }
    private static void stockReport() throws SQLException { rows("Units still held by stores", "SELECT p.place_no,p.delivref,s.storname,pr.prodname,p.placedt,p.qty placed,COALESCE(SUM(m.qty),0) accounted,p.qty-COALESCE(SUM(m.qty),0) remaining FROM placements p JOIN stores s ON s.store_no=p.store_no JOIN products pr ON pr.prodcode=p.prodcode LEFT JOIN movements m ON m.place_no=p.place_no GROUP BY p.place_no ORDER BY p.placedt DESC"); }
    private static void salesReport() throws SQLException { rows("Sales and remittance balance","SELECT m.move_no,m.eventdt,s.storname,pr.prodname,m.qty,m.saleprc,ROUND(m.qty*m.saleprc*(1-p.commrate/100),2) supplier_due,COALESCE(SUM(r.amount),0) received,ROUND(m.qty*m.saleprc*(1-p.commrate/100),2)-COALESCE(SUM(r.amount),0) balance FROM movements m JOIN placements p ON p.place_no=m.place_no JOIN stores s ON s.store_no=p.store_no JOIN products pr ON pr.prodcode=p.prodcode LEFT JOIN remittances r ON r.move_no=m.move_no WHERE m.movetype='Sale' GROUP BY m.move_no ORDER BY m.eventdt DESC LIMIT 200"); }
    private static void returnsReport() throws SQLException { rows("Returns recorded","SELECT m.move_no,m.eventdt,s.storname,pr.prodname,m.qty,m.retwhy,m.itemcond,m.remarks FROM movements m JOIN placements p ON p.place_no=m.place_no JOIN stores s ON s.store_no=p.store_no JOIN products pr ON pr.prodcode=p.prodcode WHERE m.movetype='Return' ORDER BY m.eventdt DESC LIMIT 200"); }
    private static void productReport() throws SQLException { rows("Product movement","SELECT pr.prodcode,pr.prodname,COALESCE(SUM(CASE WHEN m.movetype='Sale' THEN m.qty ELSE 0 END),0) units_sold,COALESCE(SUM(CASE WHEN m.movetype='Sale' THEN m.qty*m.saleprc ELSE 0 END),0) gross_sales FROM products pr LEFT JOIN placements p ON p.prodcode=pr.prodcode LEFT JOIN movements m ON m.place_no=p.place_no GROUP BY pr.prodcode ORDER BY gross_sales DESC"); }
    private static void overdueReport() throws SQLException { rows("Past due, unpaid sales","SELECT m.move_no,s.storname,m.eventdt,DATE_ADD(m.eventdt,INTERVAL p.due_days DAY) due_date,ROUND(m.qty*m.saleprc*(1-p.commrate/100),2) supplier_due,COALESCE(SUM(r.amount),0) received,ROUND(m.qty*m.saleprc*(1-p.commrate/100),2)-COALESCE(SUM(r.amount),0) balance FROM movements m JOIN placements p ON p.place_no=m.place_no JOIN stores s ON s.store_no=p.store_no LEFT JOIN remittances r ON r.move_no=m.move_no WHERE m.movetype='Sale' GROUP BY m.move_no HAVING due_date<CURDATE() AND balance>0 ORDER BY due_date"); }
    private static void monthlyReport() throws SQLException { rows("Monthly sales (event date)","SELECT DATE_FORMAT(eventdt,'%Y-%m') month,COUNT(*) sale_lines,SUM(qty) units,ROUND(SUM(qty*saleprc),2) gross,ROUND(SUM(ROUND(qty*saleprc*(1-p.commrate/100),2)),2) supplier_due FROM movements m JOIN placements p ON p.place_no=m.place_no WHERE movetype='Sale' GROUP BY DATE_FORMAT(eventdt,'%Y-%m') ORDER BY month DESC"); }

    private static void stores() throws SQLException { rows("Registered stores","SELECT store_no,storname,cityname,contact,storest FROM stores ORDER BY storname"); }
    private static void products() throws SQLException { rows("Product catalog","SELECT prodcode,prodname,category,unit,listprc,prodst FROM products ORDER BY prodname"); }
    private static void manageStores() throws SQLException {
        stores(); if (!enumChoice("Action","List","Add").equals("Add")) return;
        String id=required("Store number"), name=required("Store name"), address=required("Address"), code=required("City code"), city=required("City name"), contact=required("Contact person");
        try(PreparedStatement ps=prep("SELECT DISTINCT cityname FROM stores WHERE citycode=?",code);ResultSet rs=ps.executeQuery()){while(rs.next())if(!rs.getString(1).equalsIgnoreCase(city))throw new IllegalArgumentException("That city code is already paired with "+rs.getString(1)+".");}
        String phone=ask("Phone (optional)",""); LocalDate registered=date("Registration date"); String status=enumChoice("Status","Active","OnHold","Closed");
        update("INSERT INTO stores(store_no,storname,address,citycode,cityname,contact,phone,regdate,storest) VALUES(?,?,?,?,?,?,?,?,?)",id,name,address,code,city,contact,nullable(phone),registered,status);
        note("Store added: "+id);
    }
    private static void manageProducts() throws SQLException {
        products(); if (!enumChoice("Action","List","Add").equals("Add")) return;
        String id=required("Product code"), name=required("Product name"), category=enumChoice("Category","Stationery","Homeware","Accessories","Giftware"), unit=enumChoice("Unit","Piece","Pack");
        BigDecimal price=money("Current list price",false); String status=enumChoice("Status","Active","Discontinued"); LocalDate registered=date("Registration date");
        update("INSERT INTO products(prodcode,prodname,category,unit,listprc,prodst,regdate) VALUES(?,?,?,?,?,?,?)",id,name,category,unit,price,status,registered);
        note("Product added: "+id);
    }
    private static void newPlacement() throws SQLException {
        String store=required("Store number"), product=required("Product code"), ref=ask("Delivery reference",id("DL-"));
        LocalDate d=date("Placement date"); int qty=positiveInt("Quantity"); BigDecimal price=money("Agreed selling price per unit",false);
        BigDecimal rate=money("Commission percent",true); if(rate.compareTo(BigDecimal.valueOf(100))>=0) throw new IllegalArgumentException("Commission must be below 100%.");
        int days=positiveInt("Due days"); String place=ask("Placement ID",id("PL-"));
        update("INSERT INTO placements(place_no,delivref,store_no,prodcode,placedt,qty,refprice,commrate,due_days,remarks) VALUES(?,?,?,?,?,?,?,?,?,?)",place,ref,store,product,d,qty,price,rate,days,nullable(ask("Notes (optional)","")));
        note("Placement recorded: "+place);
    }
    private static void recordSale() throws SQLException {
        String place=required("Placement number"); int qty=positiveInt("Units sold"); BigDecimal price=money("Final price per unit",false);
        LocalDate event=date("Sale date"); LocalDate recorded=date("Recorded on"); if(recorded.isBefore(event)) throw new IllegalArgumentException("Record date cannot precede the sale date.");
        String ref=required("Store reference (store-issued slip)"); String saleRef=required("Sale reference (sales record)"); String move=ask("Movement ID",id("MV-"));
        transaction(()->{
            lockPlacement(place); checkEventDate(place,event); int remaining=remaining(place);
            if(qty>remaining) throw new SQLException("Only "+remaining+" unit(s) remain on this placement.");
            update("INSERT INTO movements(move_no,place_no,movetype,eventdt,recorddt,qty,storeref,saleprc,saleref,retwhy,itemcond,remarks) VALUES(?,?,'Sale',?,?,?,?,?,?,NULL,NULL,NULL)",move,place,event,recorded,qty,ref,price,saleRef);
            return null;
        }); note("Sale recorded: "+move);
    }
    private static void recordReturn() throws SQLException {
        String place=required("Placement number"); int qty=positiveInt("Units returned"); LocalDate event=date("Return date"), recorded=date("Recorded on");
        String reason=enumChoice("Reason","Unsold","Damaged","StoreClosure","Other"); String condition=enumChoice("Condition","Saleable","Damaged","ForReview");
        String ref=required("Store return reference"); String remarks=ask("Notes (required for Other)",""); if(reason.equals("Other")&&remarks.isBlank()) throw new IllegalArgumentException("Explain an Other return in the notes.");
        String move=ask("Movement ID",id("MV-")); if(recorded.isBefore(event)) throw new IllegalArgumentException("Record date cannot precede the event date.");
        transaction(()->{
            lockPlacement(place); checkEventDate(place,event); int remaining=remaining(place); if(qty>remaining) throw new SQLException("Only "+remaining+" unit(s) remain on this placement.");
            update("INSERT INTO movements(move_no,place_no,movetype,eventdt,recorddt,qty,storeref,saleprc,saleref,retwhy,itemcond,remarks) VALUES(?,?,'Return',?,?,?,?,NULL,NULL,?,?,?)",move,place,event,recorded,qty,ref,reason,condition,nullable(remarks)); return null;
        }); note("Return recorded: "+move);
    }
    private static void recordRemittance() throws SQLException {
        String receipt=ask("Receipt number",id("RC-")); int alloc=positiveInt("Allocation number"); String move=required("Sale movement number");
        LocalDate received=date("Received date"); BigDecimal amount=money("Amount actually received",false); String mode=enumChoice("Payment mode","Cash","BankTransfer","Check");
        String ref=ask("Payment reference (required for transfer/check)",""); if(!mode.equals("Cash")&&ref.isBlank()) throw new IllegalArgumentException("Provide the bank/check reference.");
        String remarks=ask("Notes (optional)","");
        transaction(()->{
            // Serialize allocations for a receipt number, which has no header row in the starter schema.
            try(PreparedStatement guard=db.prepareStatement("SELECT store_no FROM stores ORDER BY store_no LIMIT 1 FOR UPDATE");ResultSet ignored=guard.executeQuery()){ if(!ignored.next()) throw new SQLException("At least one store is required before recording a receipt."); }
            try(PreparedStatement ps=prep("SELECT m.movetype,m.eventdt,m.recorddt,p.store_no,ROUND(m.qty*m.saleprc*(1-p.commrate/100),2) due FROM movements m JOIN placements p ON p.place_no=m.place_no WHERE m.move_no=? FOR UPDATE",move);ResultSet rs=ps.executeQuery()){
                if(!rs.next()) throw new SQLException("Sale movement not found."); if(!rs.getString("movetype").equals("Sale")) throw new SQLException("Remittances can only be allocated to a sale.");
                if(received.isBefore(rs.getDate("eventdt").toLocalDate())) throw new SQLException("Receipt date cannot precede the sale.");
                if(received.isBefore(rs.getDate("recorddt").toLocalDate())) throw new SQLException("Receipt date cannot precede the sale recording date.");
                BigDecimal due=rs.getBigDecimal("due"); String store=rs.getString("store_no");
                try(PreparedStatement q=prep("SELECT COALESCE(SUM(r.amount),0) paid,COUNT(*) allocations,COUNT(DISTINCT p.store_no) stores,MIN(r.recvdate) min_date,MAX(r.recvdate) max_date,MIN(r.paymode) min_mode,MAX(r.paymode) max_mode,MIN(COALESCE(r.payref,'')) min_ref,MAX(COALESCE(r.payref,'')) max_ref FROM remittances r JOIN movements m ON m.move_no=r.move_no JOIN placements p ON p.place_no=m.place_no WHERE r.rcpt_no=?",receipt);ResultSet x=q.executeQuery()){
                    x.next();
                    if(x.getInt("allocations")>0){ if(x.getInt("stores")>1) throw new SQLException("Receipt already spans more than one store.");
                        if(alloc!=x.getInt("allocations")+1) throw new SQLException("Use the next allocation number for this receipt: "+(x.getInt("allocations")+1)+".");
                        String existingStore; try(PreparedStatement q2=prep("SELECT p.store_no FROM remittances r JOIN movements m ON m.move_no=r.move_no JOIN placements p ON p.place_no=m.place_no WHERE r.rcpt_no=? LIMIT 1",receipt);ResultSet z=q2.executeQuery()){z.next();existingStore=z.getString(1);}
                        if(!store.equals(existingStore)) throw new SQLException("All allocations on a receipt must belong to one store.");
                        if(!Objects.equals(x.getString("min_date"),received.toString())||!Objects.equals(x.getString("max_date"),received.toString())||!mode.equals(x.getString("min_mode"))||!mode.equals(x.getString("max_mode"))||!Objects.equals(x.getString("min_ref"),ref)||!Objects.equals(x.getString("max_ref"),ref)) throw new SQLException("Receipt allocations must share date, payment mode and reference.");
                    }
                }
                try(PreparedStatement q=prep("SELECT COALESCE(SUM(amount),0) paid FROM remittances WHERE move_no=?",move);ResultSet x=q.executeQuery()){x.next();if(x.getBigDecimal(1).add(amount).compareTo(due)>0)throw new SQLException("Allocation exceeds the remaining supplier due.");}
                update("INSERT INTO remittances(rcpt_no,alloc_no,move_no,recvdate,amount,paymode,payref,remarks) VALUES(?,?,?,?,?,?,?,?)",receipt,alloc,move,received,amount,mode,nullable(ref),nullable(remarks));
            } return null;
        }); note("Remittance allocation saved: "+receipt+" / "+alloc);
    }
    private static String nullable(String s){return s==null||s.isBlank()?null:s;}
    private static int remaining(String place)throws SQLException{try(PreparedStatement ps=prep("SELECT p.qty-COALESCE(SUM(m.qty),0) FROM placements p LEFT JOIN movements m ON m.place_no=p.place_no WHERE p.place_no=? GROUP BY p.place_no",place);ResultSet rs=ps.executeQuery()){if(!rs.next())throw new SQLException("Placement not found.");return rs.getInt(1);}}
    private static void lockPlacement(String place)throws SQLException{try(PreparedStatement ps=prep("SELECT place_no FROM placements WHERE place_no=? FOR UPDATE",place);ResultSet rs=ps.executeQuery()){if(!rs.next())throw new SQLException("Placement not found.");}}
    private static void checkEventDate(String place,LocalDate event)throws SQLException{try(PreparedStatement ps=prep("SELECT placedt FROM placements WHERE place_no=?",place);ResultSet rs=ps.executeQuery()){rs.next();if(event.isBefore(rs.getDate(1).toLocalDate()))throw new SQLException("Event date cannot precede placement.");}}
    @FunctionalInterface private interface Tx<T>{T run()throws Exception;}
    private static <T>T transaction(Tx<T> body)throws SQLException{boolean auto=db.getAutoCommit();db.setAutoCommit(false);try{T v=body.run();db.commit();return v;}catch(Exception e){try{db.rollback();}catch(SQLException ignored){}if(e instanceof SQLException s)throw s;if(e instanceof RuntimeException r)throw r;throw new SQLException(e);}finally{db.setAutoCommit(auto);}}

    private static void exportCsv() throws SQLException {
        String view=enumChoice("Report","sales","stock","overdue","monthly"); String sql=switch(view){
            case "sales"->"SELECT m.move_no,m.eventdt,s.storname,pr.prodname,m.qty,m.saleprc,ROUND(m.qty*m.saleprc*(1-p.commrate/100),2) supplier_due,COALESCE(SUM(r.amount),0) received FROM movements m JOIN placements p ON p.place_no=m.place_no JOIN stores s ON s.store_no=p.store_no JOIN products pr ON pr.prodcode=p.prodcode LEFT JOIN remittances r ON r.move_no=m.move_no WHERE m.movetype='Sale' GROUP BY m.move_no";
            case "stock"->"SELECT p.place_no,p.delivref,s.storname,pr.prodname,p.qty placed,p.qty-COALESCE(SUM(m.qty),0) remaining FROM placements p JOIN stores s ON s.store_no=p.store_no JOIN products pr ON pr.prodcode=p.prodcode LEFT JOIN movements m ON m.place_no=p.place_no GROUP BY p.place_no";
            case "overdue"->"SELECT m.move_no,s.storname,m.eventdt,DATE_ADD(m.eventdt,INTERVAL p.due_days DAY) due_date,ROUND(m.qty*m.saleprc*(1-p.commrate/100),2)-COALESCE(SUM(r.amount),0) balance FROM movements m JOIN placements p ON p.place_no=m.place_no JOIN stores s ON s.store_no=p.store_no LEFT JOIN remittances r ON r.move_no=m.move_no WHERE m.movetype='Sale' GROUP BY m.move_no HAVING due_date<CURDATE() AND balance>0";
            default->"SELECT DATE_FORMAT(eventdt,'%Y-%m') month,COUNT(*) sale_lines,SUM(qty) units,ROUND(SUM(qty*saleprc),2) gross FROM movements WHERE movetype='Sale' GROUP BY DATE_FORMAT(eventdt,'%Y-%m') ORDER BY month";};
        Path dir=Path.of("exports");Path file=dir.resolve(view+"-"+LocalDate.now()+".csv");
        try{Files.createDirectories(dir);}catch(IOException e){throw new SQLException("Could not create export directory: "+e.getMessage(),e);}
        try(PreparedStatement ps=db.prepareStatement(sql);ResultSet rs=ps.executeQuery();var w=Files.newBufferedWriter(file,StandardCharsets.UTF_8)){
            ResultSetMetaData md=rs.getMetaData();for(int i=1;i<=md.getColumnCount();i++){if(i>1)w.write(',');w.write(csv(md.getColumnLabel(i)));}w.newLine();
            while(rs.next()){for(int i=1;i<=md.getColumnCount();i++){if(i>1)w.write(',');w.write(csv(rs.getString(i)));}w.newLine();}
        }catch(IOException e){throw new SQLException("Could not write CSV: "+e.getMessage(),e);}
        note("CSV saved to "+file.toAbsolutePath());
    }
    private static String csv(String v){if(v==null)return "";return "\""+v.replace("\"","\"\"")+"\"";}
}
