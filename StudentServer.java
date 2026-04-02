import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.concurrent.Executors;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
public class StudentServer {
    static final String DB = "student_data.db";
    public static void main(String[] args) throws Exception {
        Class.forName("org.sqlite.JDBC");
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + DB)) {
            c.createStatement().execute("CREATE TABLE IF NOT EXISTS students (id INTEGER PRIMARY KEY,name TEXT NOT NULL,roll TEXT UNIQUE NOT NULL)");
            c.createStatement().execute("CREATE TABLE IF NOT EXISTS marks (id INTEGER PRIMARY KEY,student_id INTEGER,subject TEXT NOT NULL,marks REAL NOT NULL,FOREIGN KEY(student_id) REFERENCES students(id) ON DELETE CASCADE,UNIQUE(student_id,subject))");
        }
        HttpServer s = HttpServer.create(new InetSocketAddress(8081), 0);
        s.createContext("/", ex -> {
            String p = ex.getRequestURI().getPath();
            if (p.equals("/")) p = "/static/index.html";
            if (p.startsWith("/static/")) p = "frontend" + p;
            File f = new File(p);
            if (f.exists()) {
                String t = p.endsWith(".html") ? "text/html" : p.endsWith(".js") ? "application/javascript" : "text/plain";
                ex.getResponseHeaders().set("Content-Type", t);
                ex.sendResponseHeaders(200, f.length());
                try (FileInputStream in = new FileInputStream(f); OutputStream out = ex.getResponseBody()) {
                    in.transferTo(out);
                }
            } else {
                ex.getResponseHeaders().set("Location", "/static/index.html");
                ex.sendResponseHeaders(302, -1);
            }
        });
        s.createContext("/api/students", ex -> {
            ex.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
            ex.getResponseHeaders().set("Access-Control-Allow-Methods", "GET,POST,PUT,DELETE,OPTIONS");
            ex.getResponseHeaders().set("Access-Control-Allow-Headers", "Content-Type");
            if ("OPTIONS".equals(ex.getRequestMethod())) { ex.sendResponseHeaders(200, -1); return; }
            try {
                String m = ex.getRequestMethod(), p = ex.getRequestURI().getPath();
                if ("GET".equals(m) && "/api/students".equals(p)) getAll(ex);
                else if ("GET".equals(m) && p.matches("/api/students/\\d+")) getOne(ex, Integer.parseInt(p.split("/")[3]));
                else if ("POST".equals(m)) create(ex);
                else if ("PUT".equals(m)) update(ex, Integer.parseInt(p.split("/")[3]));
                else if ("DELETE".equals(m)) delete(ex, Integer.parseInt(p.split("/")[3]));
                else send(ex, 404, "{\"error\":\"Not found\"}");
            } catch (Exception e) { send(ex, 500, "{\"error\":\"" + e.getMessage() + "\"}"); }
        });
        s.setExecutor(Executors.newFixedThreadPool(4));
        s.start();
        System.out.println("🎓 http://localhost:8081/static/index.html");
        System.in.read();
        s.stop(0);
    }
    static void getAll(HttpExchange ex) throws Exception {
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + DB)) {
            ResultSet rs = c.createStatement().executeQuery("SELECT id,name,roll FROM students");
            StringBuilder json = new StringBuilder("[");
            boolean first = true;
            while (rs.next()) {
                if (!first) json.append(",");
                json.append("{\"studentId\":").append(rs.getInt(1)).append(",\"studentName\":\"").append(rs.getString(2)).append("\",\"rollNumber\":\"").append(rs.getString(3)).append("\"}");
                first = false;
            }
            send(ex, 200, json.append("]").toString());
        }
    }
    static void getOne(HttpExchange ex, int id) throws Exception {
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + DB)) {
            PreparedStatement ps = c.prepareStatement("SELECT * FROM students WHERE id=?");
            ps.setInt(1, id);
            ResultSet rs = ps.executeQuery();
            if (!rs.next()) { send(ex, 404, "{\"error\":\"Student not found\"}"); return; }
            StringBuilder json = new StringBuilder("{\"studentId\":").append(rs.getInt(1)).append(",\"studentName\":\"").append(rs.getString(2)).append("\",\"rollNumber\":\"").append(rs.getString(3)).append("\",\"marks\":[");
            PreparedStatement ms = c.prepareStatement("SELECT * FROM marks WHERE student_id=?");
            ms.setInt(1, id);
            ResultSet mrs = ms.executeQuery();
            boolean first = true;
            while (mrs.next()) {
                if (!first) json.append(",");
                json.append("{\"markId\":").append(mrs.getInt(1)).append(",\"subjectName\":\"").append(mrs.getString(3)).append("\",\"marksObtained\":").append(mrs.getDouble(4)).append("}");
                first = false;
            }
            send(ex, 200, json.append("]}").toString());
        }
    }
    static void create(HttpExchange ex) throws Exception {
        String body = new String(ex.getRequestBody().readAllBytes());
        String name = extract(body, "studentName"), roll = extract(body, "rollNumber");
        if (name == null || roll == null) { send(ex, 400, "{\"error\":\"Name and roll required\"}"); return; }
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + DB)) {
            c.setAutoCommit(false);
            PreparedStatement check = c.prepareStatement("SELECT COUNT(*) FROM students WHERE roll=?");
            check.setString(1, roll);
            if (check.executeQuery().next() && check.executeQuery().getInt(1) > 0) { send(ex, 400, "{\"error\":\"Roll exists\"}"); return; }
            PreparedStatement ps = c.prepareStatement("INSERT INTO students (name,roll) VALUES (?,?)");
            ps.setString(1, name); ps.setString(2, roll); ps.executeUpdate();
            PreparedStatement getId = c.prepareStatement("SELECT id FROM students WHERE roll=?");
            getId.setString(1, roll);
            ResultSet idRs = getId.executeQuery();
            int studentId = idRs.next() ? idRs.getInt(1) : -1;
            String marks = extractArray(body, "marks");
            if (marks != null) {
                PreparedStatement markPs = c.prepareStatement("INSERT INTO marks (student_id,subject,marks) VALUES (?,?,?)");
                for (String item : marks.split("\\},\\s*\\{")) {
                    String subject = extract("{" + item.replace("{", "").replace("}", "") + "}", "subjectName");
                    String markVal = extract("{" + item.replace("{", "").replace("}", "") + "}", "marksObtained");
                    if (subject != null && markVal != null) try { markPs.setInt(1, studentId); markPs.setString(2, subject); markPs.setDouble(3, Double.parseDouble(markVal)); markPs.executeUpdate(); } catch (Exception ignored) {}
                }
            }
            c.commit();
            send(ex, 201, "{\"message\":\"Student created\",\"studentId\":" + studentId + "}");
        }
    }
    static void update(HttpExchange ex, int id) throws Exception {
        String body = new String(ex.getRequestBody().readAllBytes());
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + DB)) {
            c.setAutoCommit(false);
            PreparedStatement ps = c.prepareStatement("UPDATE students SET name=?,roll=? WHERE id=?");
            ps.setString(1, extract(body, "studentName")); ps.setString(2, extract(body, "rollNumber")); ps.setInt(3, id); ps.executeUpdate();
            c.createStatement().execute("DELETE FROM marks WHERE student_id=" + id);
            String marks = extractArray(body, "marks");
            if (marks != null) {
                PreparedStatement markPs = c.prepareStatement("INSERT INTO marks (student_id,subject,marks) VALUES (?,?,?)");
                for (String item : marks.split("\\},\\{")) {
                    String subject = extract(item, "subjectName"), markVal = extract(item, "marksObtained");
                    if (subject != null && markVal != null) { markPs.setInt(1, id); markPs.setString(2, subject); markPs.setDouble(3, Double.parseDouble(markVal)); markPs.executeUpdate(); }
                }
            }
            c.commit();
            send(ex, 200, "{\"message\":\"Student updated\"}");
        }
    }
    static void delete(HttpExchange ex, int id) throws Exception {
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + DB)) {
            PreparedStatement ps = c.prepareStatement("DELETE FROM students WHERE id=?");
            ps.setInt(1, id);
            send(ex, ps.executeUpdate() > 0 ? 200 : 404, ps.executeUpdate() > 0 ? "{\"message\":\"Student deleted\"}" : "{\"error\":\"Student not found\"}");
        }
    }
    static String extract(String json, String key) {
        try {
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("\"" + key + "\"\\s*:\\s*\"([^\"]+)\"").matcher(json);
            if (m.find()) return m.group(1);
            m = java.util.regex.Pattern.compile("\"" + key + "\"\\s*:\\s*([0-9.]+)").matcher(json);
            return m.find() ? m.group(1) : null;
        } catch (Exception e) { return null; }
    }
    static String extractArray(String json, String key) {
        try {
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("\"" + key + "\"\\s*:\\s*\\[([^\\]]+)\\]").matcher(json);
            return m.find() ? m.group(1) : null;
        } catch (Exception e) { return null; }
    }
    static void send(HttpExchange ex, int code, String json) throws IOException {
        ex.getResponseHeaders().set("Content-Type", "application/json");
        ex.sendResponseHeaders(code, json.getBytes().length);
        try (OutputStream os = ex.getResponseBody()) { os.write(json.getBytes()); }
    }
}