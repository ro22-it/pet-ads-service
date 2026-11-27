package ru.petads.catalog;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;

/** Read-only каталог объявлений с Redis-кэшем. */
public final class CatalogApp {
    private static final String DB_URL = env("DB_URL", "jdbc:postgresql://localhost:5432/app");
    private static final String DB_USER = env("DB_USER", "postgres");
    private static final String DB_PASSWORD = env("DB_PASSWORD", "1234");
    private static final String REDIS_HOST = env("REDIS_HOST", "localhost");
    private static final int REDIS_PORT = Integer.parseInt(env("REDIS_PORT", "6379"));

    private CatalogApp() {
    }

    public static void main(String[] args) throws IOException {
        int port = Integer.parseInt(env("PORT", "8081"));
        HttpServer server = HttpServer.create(new InetSocketAddress("0.0.0.0", port), 0);
        server.createContext("/health", exchange -> send(exchange, 200, "{\"status\":\"UP\"}"));
        server.createContext("/catalog", CatalogApp::catalog);
        server.start();
        System.out.println("Catalog API started on port " + port);
    }

    private static void catalog(HttpExchange exchange) throws IOException {
        if (!"GET".equals(exchange.getRequestMethod())) {
            send(exchange, 405, "{\"error\":\"Method not allowed\"}");
            return;
        }
        String type = queryType(exchange.getRequestURI().getRawQuery());
        String key = "catalog:" + (type == null ? "all" : type.toLowerCase());
        String cached = redis("GET", key);
        if (cached != null) {
            send(exchange, 200, cached);
            return;
        }
        try {
            String json = readFromDatabase(type);
            redis("SETEX", key, "60", json);
            send(exchange, 200, json);
        } catch (Exception e) {
            System.err.println("Catalog query failed: " + e.getMessage());
            send(exchange, 500, "{\"error\":\"Catalog unavailable\"}");
        }
    }

    private static String readFromDatabase(String type) throws Exception {
        String sql = "SELECT id,name,type,breed,age,price FROM animals"
                + (type == null ? "" : " WHERE LOWER(type)=LOWER(?)") + " ORDER BY id";
        try (Connection c = DriverManager.getConnection(DB_URL, DB_USER, DB_PASSWORD);
             PreparedStatement ps = c.prepareStatement(sql)) {
            if (type != null) ps.setString(1, type);
            try (ResultSet rs = ps.executeQuery()) {
                List<String> rows = new ArrayList<>();
                while (rs.next()) {
                    rows.add("{\"id\":" + rs.getLong("id") + ",\"name\":\"" + escape(rs.getString("name"))
                            + "\",\"type\":\"" + escape(rs.getString("type")) + "\",\"breed\":\""
                            + escape(rs.getString("breed")) + "\",\"age\":" + rs.getInt("age")
                            + ",\"price\":" + rs.getInt("price") + "}");
                }
                return "[" + String.join(",", rows) + "]";
            }
        }
    }

    private static String redis(String... parts) {
        try (Socket socket = new Socket(REDIS_HOST, REDIS_PORT)) {
            socket.setSoTimeout(500);
            OutputStream out = socket.getOutputStream();
            out.write(("*" + parts.length + "\r\n").getBytes(StandardCharsets.UTF_8));
            for (String part : parts) {
                byte[] bytes = part.getBytes(StandardCharsets.UTF_8);
                out.write(("$" + bytes.length + "\r\n").getBytes(StandardCharsets.UTF_8));
                out.write(bytes);
                out.write("\r\n".getBytes(StandardCharsets.UTF_8));
            }
            out.flush();
            InputStream in = socket.getInputStream();
            int marker = in.read();
            String line = readLine(in);
            if (marker == '$') {
                int length = Integer.parseInt(line);
                if (length < 0) return null;
                byte[] data = in.readNBytes(length);
                in.readNBytes(2);
                return new String(data, StandardCharsets.UTF_8);
            }
            return null;
        } catch (Exception ignored) {
            return null;
        }
    }

    private static String readLine(InputStream in) throws IOException {
        StringBuilder line = new StringBuilder();
        int previous = -1;
        int current;
        while ((current = in.read()) != -1) {
            if (previous == '\r' && current == '\n') {
                line.setLength(line.length() - 1);
                return line.toString();
            }
            line.append((char) current);
            previous = current;
        }
        throw new IOException("Unexpected end of Redis response");
    }

    private static String queryType(String query) {
        if (query == null) return null;
        for (String part : query.split("&")) {
            String[] pair = part.split("=", 2);
            if (pair.length == 2 && pair[0].equals("type")) return pair[1];
        }
        return null;
    }

    private static String escape(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"")
                .replace("\n", "\\n").replace("\r", "\\r");
    }

    private static void send(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }

    private static String env(String name, String fallback) {
        return System.getenv().getOrDefault(name, fallback);
    }
}
