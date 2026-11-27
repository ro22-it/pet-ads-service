package ru.petads.favorites;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** API избранных объявлений пользователя. */
public final class FavoritesApp {
    private static final String DB_URL = env("DB_URL", "jdbc:postgresql://localhost:5432/app");
    private static final String DB_USER = env("DB_USER", "postgres");
    private static final String DB_PASSWORD = env("DB_PASSWORD", "1234");

    private FavoritesApp() { }

    public static void main(String[] args) throws Exception {
        int port = Integer.parseInt(env("PORT", "8082"));
        try (Connection connection = connection(); Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE IF NOT EXISTS favorites (id BIGSERIAL PRIMARY KEY, user_id BIGINT NOT NULL, animal_id BIGINT NOT NULL, created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(), UNIQUE(user_id, animal_id))");
        }
        HttpServer server = HttpServer.create(new InetSocketAddress("0.0.0.0", port), 0);
        server.createContext("/health", exchange -> send(exchange, 200, "{\"status\":\"UP\"}"));
        server.createContext("/favorites", FavoritesApp::favorites);
        server.start();
        System.out.println("Favorites API started on port " + port);
    }

    private static void favorites(HttpExchange exchange) throws IOException {
        try {
            String path = exchange.getRequestURI().getPath();
            if ("GET".equals(exchange.getRequestMethod()) && path.equals("/favorites")) {
                long userId = queryLong(exchange.getRequestURI().getRawQuery(), "userId");
                try (Connection connection = connection(); PreparedStatement statement = connection.prepareStatement("SELECT id, animal_id FROM favorites WHERE user_id=? ORDER BY id")) {
                    statement.setLong(1, userId);
                    try (ResultSet rows = statement.executeQuery()) {
                        StringBuilder json = new StringBuilder("[");
                        while (rows.next()) {
                            if (json.length() > 1) json.append(',');
                            json.append("{\"id\":").append(rows.getLong("id")).append(",\"animalId\":").append(rows.getLong("animal_id")).append('}');
                        }
                        send(exchange, 200, json.append(']').toString());
                    }
                }
            } else if ("POST".equals(exchange.getRequestMethod()) && path.equals("/favorites")) {
                String body;
                try (InputStream input = exchange.getRequestBody()) { body = new String(input.readAllBytes(), StandardCharsets.UTF_8); }
                long userId = jsonLong(body, "userId");
                long animalId = jsonLong(body, "animalId");
                try (Connection connection = connection(); PreparedStatement statement = connection.prepareStatement("INSERT INTO favorites(user_id, animal_id) VALUES (?, ?) ON CONFLICT (user_id, animal_id) DO NOTHING")) {
                    statement.setLong(1, userId);
                    statement.setLong(2, animalId);
                    statement.executeUpdate();
                }
                send(exchange, 201, "{\"userId\":" + userId + ",\"animalId\":" + animalId + "}");
            } else if ("DELETE".equals(exchange.getRequestMethod()) && path.startsWith("/favorites/")) {
                long id = Long.parseLong(path.substring("/favorites/".length()));
                try (Connection connection = connection(); PreparedStatement statement = connection.prepareStatement("DELETE FROM favorites WHERE id=?")) {
                    statement.setLong(1, id);
                    if (statement.executeUpdate() == 0) { send(exchange, 404, "{\"error\":\"Favorite not found\"}"); return; }
                }
                send(exchange, 200, "{\"deleted\":" + id + "}");
            } else {
                send(exchange, 405, "{\"error\":\"Method not allowed\"}");
            }
        } catch (IllegalArgumentException e) {
            send(exchange, 400, "{\"error\":\"" + e.getMessage() + "\"}");
        } catch (SQLException e) {
            System.err.println("Favorites database error: " + e.getMessage());
            send(exchange, 500, "{\"error\":\"Database error\"}");
        }
    }

    private static long queryLong(String query, String key) {
        if (query != null) for (String pair : query.split("&")) {
            String[] parts = pair.split("=", 2);
            if (parts.length == 2 && parts[0].equals(key)) return Long.parseLong(parts[1]);
        }
        throw new IllegalArgumentException("Query parameter userId is required");
    }

    private static long jsonLong(String body, String key) {
        Matcher matcher = Pattern.compile("\\\"" + key + "\\\"\\s*:\\s*(\\d+)").matcher(body);
        if (!matcher.find()) throw new IllegalArgumentException("Field " + key + " is required");
        return Long.parseLong(matcher.group(1));
    }

    private static Connection connection() throws SQLException { return DriverManager.getConnection(DB_URL, DB_USER, DB_PASSWORD); }
    private static void send(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream output = exchange.getResponseBody()) { output.write(bytes); }
    }
    private static String env(String name, String fallback) { return System.getenv().getOrDefault(name, fallback); }
}
