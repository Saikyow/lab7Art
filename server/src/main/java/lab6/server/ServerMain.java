package lab6.server;

import lab6.common.model.City;
import lab6.server.auth.AuthService;
import lab6.server.commands.CommandDispatcher;
import lab6.server.core.CollectionManager;
import lab6.server.db.CityRepository;
import lab6.server.db.DatabaseManager;
import lab6.server.db.UserRepository;
import lab6.server.net.TcpServer;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Точка входа серверного приложения (ЛР7).
 * <p>Хранилище — PostgreSQL. Параметры окружения:
 * <ul>
 *     <li>{@code DB_URL} (по умолчанию {@code jdbc:postgresql://localhost:5432/studs});</li>
 *     <li>{@code DB_USER} (по умолчанию {@code postgres});</li>
 *     <li>{@code DB_PASSWORD};</li>
 *     <li>{@code SERVER_PORT} (по умолчанию {@code 5444}).</li>
 * </ul>
 * При старте схема создаётся при отсутствии, затем коллекция целиком загружается в память.
 * Read-команды работают только с памятью; write-команды — write-through в БД с обновлением памяти.
 * <p>Серверные команды консоли: {@code exit} — корректно завершить работу.
 */
public final class ServerMain {

    private static final Logger LOG = LogManager.getLogger(ServerMain.class);
    private static final int DEFAULT_PORT = 5444;

    private ServerMain() {}

    public static void main(String[] args) {
        int port = parsePort(System.getenv("SERVER_PORT"));

        DatabaseManager db = new DatabaseManager();
        try {
            db.initializeSchema();
        } catch (SQLException e) {
            LOG.error("Не удалось инициализировать схему БД: {}", e.getMessage());
            System.exit(1);
            return;
        }

        UserRepository userRepository = new UserRepository(db);
        CityRepository cityRepository = new CityRepository(db);
        AuthService authService = new AuthService(userRepository);

        CollectionManager manager = new CollectionManager(cityRepository);
        List<City> loaded = cityRepository.loadAll();
        manager.initialize(loaded);
        LOG.info("Загружено элементов из БД в память: {}", loaded.size());

        CommandDispatcher dispatcher = new CommandDispatcher(authService);
        AtomicBoolean keepRunning = new AtomicBoolean(true);
        BufferedReader stdin = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));

        try {
            TcpServer server = new TcpServer(port, manager, dispatcher);
            LOG.info("Старт сервера на порту {}", port);
            System.out.println("Серверные команды: exit");
            server.run(keepRunning::get, s -> pollStdin(stdin, keepRunning));
        } catch (IOException e) {
            LOG.error("Сервер не смог стартовать: {}", e.getMessage());
            System.exit(2);
        }
    }

    private static void pollStdin(BufferedReader stdin, AtomicBoolean keepRunning) {
        try {
            if (System.in.available() <= 0) return;
            String line = stdin.readLine();
            if (line == null) {
                keepRunning.set(false);
                return;
            }
            String cmd = line.trim();
            switch (cmd) {
                case "" -> {}
                case "exit" -> {
                    LOG.info("Серверная команда exit — инициируется остановка.");
                    keepRunning.set(false);
                }
                default -> System.out.println("Неизвестная серверная команда: " + cmd);
            }
        } catch (IOException e) {
            LOG.error("Ошибка чтения серверной консоли: {}", e.getMessage());
        }
    }

    private static int parsePort(String raw) {
        if (raw == null || raw.isBlank()) return DEFAULT_PORT;
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException e) {
            LOG.warn("SERVER_PORT не число ({}), используется {}", raw, DEFAULT_PORT);
            return DEFAULT_PORT;
        }
    }
}
