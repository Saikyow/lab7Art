package lab6.server.db;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;

/**
 * Хранение и поиск пользователей. Хэш пароля передаётся уже посчитанным
 * (см. {@code AuthService}); репозиторий не знает про MD2.
 */
public final class UserRepository {

    private final DatabaseManager db;

    public UserRepository(DatabaseManager db) {
        this.db = db;
    }

    /**
     * Регистрирует нового пользователя.
     *
     * @return {@code true}, если пользователь добавлен; {@code false}, если логин уже занят
     */
    public boolean register(String login, String passwordHash) {
        String sql = "INSERT INTO users(login, password_hash) VALUES (?, ?) ON CONFLICT (login) DO NOTHING";
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, login);
            ps.setString(2, passwordHash);
            return ps.executeUpdate() == 1;
        } catch (SQLException e) {
            throw new DatabaseException("Не удалось зарегистрировать пользователя: " + e.getMessage(), e);
        }
    }

    /** @return сохранённый хэш пароля или пустой optional, если пользователь не найден */
    public Optional<String> findPasswordHash(String login) {
        String sql = "SELECT password_hash FROM users WHERE login = ?";
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, login);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return Optional.of(rs.getString(1));
                return Optional.empty();
            }
        } catch (SQLException e) {
            throw new DatabaseException("Не удалось прочитать пользователя: " + e.getMessage(), e);
        }
    }
}
