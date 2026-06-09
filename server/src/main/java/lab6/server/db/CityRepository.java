package lab6.server.db;

import lab6.common.model.City;
import lab6.common.model.CityData;
import lab6.common.model.Coordinates;
import lab6.common.model.Human;
import lab6.common.model.StandardOfLiving;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.OffsetDateTime;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Хранение коллекции городов в PostgreSQL.
 * <p>Идентификатор выдаёт sequence ({@code city_id_seq}, default-значение колонки {@code id}).
 * Дата создания назначается БД через {@code now()} в момент вставки.
 * <p>Модификация — UPDATE/DELETE с фильтром по {@code owner_login}: операция возвращает
 * количество затронутых строк, что позволяет вызывающей стороне отличить «не найдено»
 * от «принадлежит другому пользователю» (см. {@link #countById}).
 */
public final class CityRepository {

    private final DatabaseManager db;

    public CityRepository(DatabaseManager db) {
        this.db = db;
    }

    /** @return все города, в произвольном порядке (сортировка делается в памяти) */
    public List<City> loadAll() {
        String sql = """
                SELECT id, name, coord_x, coord_y, creation_date, area, population,
                       meters_above_sea_level, timezone, car_code, standard_of_living,
                       governor_name, owner_login
                FROM cities
                """;
        List<City> result = new ArrayList<>();
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) result.add(map(rs));
            return result;
        } catch (SQLException e) {
            throw new DatabaseException("Не удалось загрузить коллекцию: " + e.getMessage(), e);
        }
    }

    /** Вставляет новый город. Возвращает экземпляр с присвоенным БД id и creationDate. */
    public City insert(CityData data, String ownerLogin) {
        String sql = """
                INSERT INTO cities(name, coord_x, coord_y, creation_date, area, population,
                                   meters_above_sea_level, timezone, car_code, standard_of_living,
                                   governor_name, owner_login)
                VALUES (?, ?, ?, now(), ?, ?, ?, ?, ?, ?, ?, ?)
                RETURNING id, creation_date
                """;
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, data.getName());
            ps.setLong(2, data.getCoordinates().getX());
            ps.setFloat(3, data.getCoordinates().getY());
            ps.setDouble(4, data.getArea());
            ps.setLong(5, data.getPopulation());
            ps.setInt(6, data.getMetersAboveSeaLevel());
            ps.setDouble(7, data.getTimezone());
            ps.setInt(8, data.getCarCode());
            if (data.getStandardOfLiving() == null) {
                ps.setNull(9, Types.VARCHAR);
            } else {
                ps.setString(9, data.getStandardOfLiving().name());
            }
            ps.setString(10, data.getGovernor().getName());
            ps.setString(11, ownerLogin);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) throw new DatabaseException("INSERT не вернул id");
                int id = rs.getInt(1);
                ZonedDateTime created = readZdt(rs, 2);
                return City.of(id, created, data, ownerLogin);
            }
        } catch (SQLException e) {
            throw new DatabaseException("Не удалось добавить город: " + e.getMessage(), e);
        }
    }

    /** @return {@code true}, если строка обновлена (id принадлежит вызывающему пользователю) */
    public boolean update(int id, CityData data, String ownerLogin) {
        String sql = """
                UPDATE cities
                SET name = ?, coord_x = ?, coord_y = ?, area = ?, population = ?,
                    meters_above_sea_level = ?, timezone = ?, car_code = ?,
                    standard_of_living = ?, governor_name = ?
                WHERE id = ? AND owner_login = ?
                """;
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, data.getName());
            ps.setLong(2, data.getCoordinates().getX());
            ps.setFloat(3, data.getCoordinates().getY());
            ps.setDouble(4, data.getArea());
            ps.setLong(5, data.getPopulation());
            ps.setInt(6, data.getMetersAboveSeaLevel());
            ps.setDouble(7, data.getTimezone());
            ps.setInt(8, data.getCarCode());
            if (data.getStandardOfLiving() == null) {
                ps.setNull(9, Types.VARCHAR);
            } else {
                ps.setString(9, data.getStandardOfLiving().name());
            }
            ps.setString(10, data.getGovernor().getName());
            ps.setInt(11, id);
            ps.setString(12, ownerLogin);
            return ps.executeUpdate() == 1;
        } catch (SQLException e) {
            throw new DatabaseException("Не удалось обновить город: " + e.getMessage(), e);
        }
    }

    /** @return {@code true}, если удалена ровно одна строка (id принадлежит пользователю) */
    public boolean deleteById(int id, String ownerLogin) {
        String sql = "DELETE FROM cities WHERE id = ? AND owner_login = ?";
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            ps.setString(2, ownerLogin);
            return ps.executeUpdate() == 1;
        } catch (SQLException e) {
            throw new DatabaseException("Не удалось удалить город: " + e.getMessage(), e);
        }
    }

    /** Удаляет все принадлежащие пользователю объекты и возвращает их id (для очистки памяти). */
    public List<Integer> deleteAllOwnedBy(String ownerLogin) {
        String sql = "DELETE FROM cities WHERE owner_login = ? RETURNING id";
        return collectIds(sql, ps -> ps.setString(1, ownerLogin));
    }

    /**
     * Удаляет принадлежащие пользователю объекты с id из заданного множества.
     * @return id фактически удалённых строк
     */
    public List<Integer> deleteOwnedIds(String ownerLogin, List<Integer> ids) {
        if (ids.isEmpty()) return List.of();
        StringBuilder placeholders = new StringBuilder();
        for (int i = 0; i < ids.size(); i++) {
            if (i > 0) placeholders.append(',');
            placeholders.append('?');
        }
        String sql = "DELETE FROM cities WHERE owner_login = ? AND id IN (" + placeholders + ") RETURNING id";
        return collectIds(sql, ps -> {
            ps.setString(1, ownerLogin);
            for (int i = 0; i < ids.size(); i++) ps.setInt(i + 2, ids.get(i));
        });
    }

    /** @return 1, если строка с таким id существует — независимо от владельца */
    public int countById(int id) {
        String sql = "SELECT 1 FROM cities WHERE id = ?";
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? 1 : 0;
            }
        } catch (SQLException e) {
            throw new DatabaseException("Не удалось проверить наличие города: " + e.getMessage(), e);
        }
    }

    private List<Integer> collectIds(String sql, SqlPreparer preparer) {
        List<Integer> ids = new ArrayList<>();
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            preparer.prepare(ps);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) ids.add(rs.getInt(1));
            }
            return ids;
        } catch (SQLException e) {
            throw new DatabaseException("Не удалось выполнить пакетное удаление: " + e.getMessage(), e);
        }
    }

    private City map(ResultSet rs) throws SQLException {
        int id = rs.getInt("id");
        String name = rs.getString("name");
        Coordinates coords = new Coordinates(rs.getLong("coord_x"), rs.getFloat("coord_y"));
        ZonedDateTime creationDate = readZdt(rs, "creation_date");
        Double area = rs.getDouble("area");
        Long population = rs.getLong("population");
        int meters = rs.getInt("meters_above_sea_level");
        double timezone = rs.getDouble("timezone");
        int carCode = rs.getInt("car_code");
        String sol = rs.getString("standard_of_living");
        StandardOfLiving standard = sol == null ? null : StandardOfLiving.valueOf(sol);
        Human governor = new Human(rs.getString("governor_name"));
        String owner = rs.getString("owner_login");
        return new City(id, name, coords, creationDate, area, population,
                meters, timezone, carCode, standard, governor, owner);
    }

    private static ZonedDateTime readZdt(ResultSet rs, int columnIndex) throws SQLException {
        OffsetDateTime odt = rs.getObject(columnIndex, OffsetDateTime.class);
        if (odt != null) return odt.toZonedDateTime();
        Timestamp ts = rs.getTimestamp(columnIndex);
        return ts.toInstant().atZone(java.time.ZoneId.systemDefault());
    }

    private static ZonedDateTime readZdt(ResultSet rs, String column) throws SQLException {
        OffsetDateTime odt = rs.getObject(column, OffsetDateTime.class);
        if (odt != null) return odt.toZonedDateTime();
        Timestamp ts = rs.getTimestamp(column);
        return ts.toInstant().atZone(java.time.ZoneId.systemDefault());
    }

    @FunctionalInterface
    private interface SqlPreparer {
        void prepare(PreparedStatement ps) throws SQLException;
    }
}
