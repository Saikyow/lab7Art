package lab6.server.commands;

import lab6.common.model.City;
import lab6.common.net.CommandName;
import lab6.common.net.Credentials;
import lab6.common.net.Request;
import lab6.common.net.Response;
import lab6.server.auth.AuthService;
import lab6.server.core.CollectionManager;
import lab6.server.core.CollectionManager.SingleResult;
import lab6.server.db.DatabaseException;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.Serializable;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Маршрутизатор команд: связывает {@link CommandName} с реализацией {@link ServerCommand}
 * и применяет нужную к запросу.
 * <p>REGISTER и LOGIN обрабатываются отдельно — учётки для них ещё не нужно проверять
 * как уже существующие. Для всех остальных команд сначала вызывается
 * {@link AuthService#authenticate}, при провале клиент получает ошибку.
 * <p>Команды модификации проверяют принадлежность объекта пользователю (внутри
 * {@link CollectionManager}, по {@code WHERE owner_login = ?}); read-команды доступны всем.
 */
public final class CommandDispatcher {

    private static final Logger LOG = LogManager.getLogger(CommandDispatcher.class);

    private final Map<CommandName, ServerCommand> commands = new EnumMap<>(CommandName.class);
    private final AuthService authService;

    public CommandDispatcher(AuthService authService) {
        this.authService = authService;

        commands.put(CommandName.HELP, (req, mgr, owner) -> Response.ok(helpText()));

        commands.put(CommandName.INFO, (req, mgr, owner) -> Response.ok(
                "Тип коллекции: " + mgr.collectionType()
                        + "\nДата инициализации: " + mgr.getInitializationTime().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)
                        + "\nКоличество элементов: " + mgr.size()));

        commands.put(CommandName.SHOW, (req, mgr, owner) -> {
            List<City> snapshot = mgr.snapshotByLocation();
            if (snapshot.isEmpty()) return Response.ok("Коллекция пуста.");
            return Response.ok("Элементы коллекции (отсортированы по местоположению):",
                    new ArrayList<>(snapshot));
        });

        commands.put(CommandName.ADD, (req, mgr, owner) -> {
            if (req.getCityData() == null) return Response.error("Команда add требует объект City.");
            City added = mgr.add(req.getCityData(), owner);
            return Response.ok("Добавлен элемент с id=" + added.getId());
        });

        commands.put(CommandName.UPDATE, (req, mgr, owner) -> {
            if (req.getId() == null || req.getCityData() == null) {
                return Response.error("Команда update требует id и объект City.");
            }
            SingleResult result = mgr.update(req.getId(), req.getCityData(), owner);
            return reportSingleResult(result, req.getId(), "обновлён");
        });

        commands.put(CommandName.REMOVE_BY_ID, (req, mgr, owner) -> {
            if (req.getId() == null) return Response.error("Команда remove_by_id требует id.");
            SingleResult result = mgr.removeById(req.getId(), owner);
            return reportSingleResult(result, req.getId(), "удалён");
        });

        commands.put(CommandName.CLEAR, (req, mgr, owner) -> {
            int removed = mgr.clearOwned(owner);
            return Response.ok("Удалено собственных элементов: " + removed);
        });

        commands.put(CommandName.ADD_IF_MAX, (req, mgr, owner) -> {
            if (req.getCityData() == null) return Response.error("Команда add_if_max требует объект City.");
            return mgr.addIfMax(req.getCityData(), owner)
                    .<Response>map(c -> Response.ok("Элемент добавлен (id=" + c.getId() + ", больше всех существующих)."))
                    .orElseGet(() -> Response.ok("Элемент не добавлен: значение не превышает максимальное."));
        });

        commands.put(CommandName.REMOVE_GREATER, (req, mgr, owner) -> {
            if (req.getCityData() == null) return Response.error("Команда remove_greater требует объект City.");
            int removed = mgr.removeGreaterOwned(req.getCityData(), owner);
            return Response.ok("Удалено собственных элементов: " + removed);
        });

        commands.put(CommandName.REMOVE_LOWER, (req, mgr, owner) -> {
            if (req.getCityData() == null) return Response.error("Команда remove_lower требует объект City.");
            int removed = mgr.removeLowerOwned(req.getCityData(), owner);
            return Response.ok("Удалено собственных элементов: " + removed);
        });

        commands.put(CommandName.MIN_BY_NAME, (req, mgr, owner) -> mgr.minByName()
                .<Response>map(city -> Response.ok("Минимальный по name:", (Serializable) city))
                .orElseGet(() -> Response.ok("Коллекция пуста.")));

        commands.put(CommandName.FILTER_BY_TIMEZONE, (req, mgr, owner) -> {
            if (req.getTimezone() == null) return Response.error("Команда filter_by_timezone требует значение timezone.");
            List<City> matches = mgr.filterByTimezone(req.getTimezone());
            return matches.isEmpty()
                    ? Response.ok("Подходящих элементов нет.")
                    : Response.ok("Найдено элементов: " + matches.size(), new ArrayList<>(matches));
        });

        commands.put(CommandName.FILTER_LESS_THAN_STANDARD_OF_LIVING, (req, mgr, owner) -> {
            if (req.getStandardOfLiving() == null) {
                return Response.error("Команда filter_less_than_standard_of_living требует значение enum.");
            }
            List<City> matches = mgr.filterLessThanStandardOfLiving(req.getStandardOfLiving());
            return matches.isEmpty()
                    ? Response.ok("Подходящих элементов нет.")
                    : Response.ok("Найдено элементов: " + matches.size(), new ArrayList<>(matches));
        });
    }

    /**
     * Выполняет команду из запроса. REGISTER/LOGIN обрабатываются здесь же.
     * Для остальных команд предварительно сверяются учётные данные.
     */
    public Response dispatch(Request request, CollectionManager manager) {
        try {
            CommandName cmd = request.getCommand();
            Credentials credentials = request.getCredentials();
            if (credentials == null) {
                return Response.error("Отсутствуют учётные данные.");
            }
            if (cmd == CommandName.REGISTER) {
                boolean created = authService.register(credentials.getLogin(), credentials.getPassword());
                return created
                        ? Response.ok("Пользователь зарегистрирован: " + credentials.getLogin())
                        : Response.error("Логин уже занят: " + credentials.getLogin());
            }
            if (cmd == CommandName.LOGIN) {
                return authService.authenticate(credentials)
                        ? Response.ok("Авторизация успешна: " + credentials.getLogin())
                        : Response.error("Неверный логин или пароль.");
            }
            if (!authService.authenticate(credentials)) {
                return Response.error("Неавторизованный доступ: неверный логин или пароль.");
            }
            ServerCommand command = commands.get(cmd);
            if (command == null) return Response.error("Неизвестная команда: " + cmd);
            return command.execute(request, manager, credentials.getLogin());
        } catch (IllegalArgumentException e) {
            return Response.error("Ошибка валидации: " + e.getMessage());
        } catch (DatabaseException e) {
            LOG.error("Ошибка БД при обработке {}: {}", request.getCommand(), e.getMessage());
            return Response.error("Ошибка БД: " + e.getMessage());
        } catch (RuntimeException e) {
            LOG.error("Внутренняя ошибка сервера при обработке {}", request.getCommand(), e);
            return Response.error("Внутренняя ошибка сервера: " + e.getMessage());
        }
    }

    private static Response reportSingleResult(SingleResult result, int id, String successVerb) {
        return switch (result) {
            case OK -> Response.ok("Элемент с id=" + id + " " + successVerb + ".");
            case NOT_FOUND -> Response.error("Элемент с id=" + id + " не найден.");
            case FORBIDDEN -> Response.error("Элемент с id=" + id + " принадлежит другому пользователю.");
        };
    }

    private static String helpText() {
        return String.join("\n",
                "register login password — зарегистрироваться (выполняется автоматически при входе)",
                "login login password — авторизоваться (выполняется автоматически при входе)",
                "help — справка по командам",
                "info — информация о коллекции",
                "show — вывести все элементы (доступно всем авторизованным)",
                "add {element} — добавить элемент (станет вашим)",
                "update id {element} — обновить свой элемент по id",
                "remove_by_id id — удалить свой элемент по id",
                "clear — очистить только свои элементы",
                "execute_script file_name — выполнить скрипт",
                "exit — выйти из клиента",
                "add_if_max {element} — добавить, если больше максимального",
                "remove_greater {element} — удалить свои элементы больше заданного",
                "remove_lower {element} — удалить свои элементы меньше заданного",
                "min_by_name — элемент с минимальным name",
                "filter_by_timezone timezone — элементы с указанным timezone",
                "filter_less_than_standard_of_living standardOfLiving — элементы с меньшим уровнем жизни");
    }
}
