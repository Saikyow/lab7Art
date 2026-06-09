package lab6.server.db;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Properties;

/**
 * Управление подключением к PostgreSQL и инициализация схемы.
 * <p>Параметры окружения:
 * <ul>
 *     <li>{@code DB_URL} — JDBC URL (по умолчанию {@code jdbc:postgresql://localhost:5432/studs});</li>
 *     <li>{@code DB_USER} — имя пользователя (по умолчанию {@code postgres});</li>
 *     <li>{@code DB_PASSWORD} — пароль (по умолчанию пустой).</li>
 * </ul>
 * <p>Каждый {@link #getConnection()} возвращает новое физическое соединение.
 * Метод {@link #initializeSchema()} читает {@code resources/schema.sql} и выполняет его.
 */
public final class DatabaseManager {

    private static final Logger LOG = LogManager.getLogger(DatabaseManager.class);

    private final String url;
    private final String user;
    private final String password;

    public DatabaseManager() {
        this(
                envOr("DB_URL", "jdbc:postgresql://localhost:5432/studs"),
                envOr("DB_USER", "postgres"),
                envOr("DB_PASSWORD", "")
        );
    }

    public DatabaseManager(String url, String user, String password) {
        this.url = url;
        this.user = user;
        this.password = password;
        try {
            Class.forName("org.postgresql.Driver");
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException("Драйвер PostgreSQL не найден", e);
        }
    }

    /** Новое физическое соединение. Вызывающая сторона обязана закрыть его. */
    public Connection getConnection() throws SQLException {
        Properties props = new Properties();
        props.setProperty("user", user);
        if (password != null) props.setProperty("password", password);
        return DriverManager.getConnection(url, props);
    }

    /** Читает schema.sql и применяет его как один батч. */
    public void initializeSchema() throws SQLException {
        String sql = loadSchema();
        try (Connection conn = getConnection();
             Statement stmt = conn.createStatement()) {
            stmt.execute(sql);
            LOG.info("Схема БД инициализирована (url={}, user={})", url, user);
        }
    }

    private String loadSchema() {
        try (InputStream in = DatabaseManager.class.getResourceAsStream("/schema.sql")) {
            if (in == null) {
                throw new IllegalStateException("Ресурс /schema.sql не найден в classpath");
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("Не удалось прочитать /schema.sql", e);
        }
    }

    private static String envOr(String key, String defaultValue) {
        String value = System.getenv(key);
        return value == null || value.isBlank() ? defaultValue : value;
    }
}
