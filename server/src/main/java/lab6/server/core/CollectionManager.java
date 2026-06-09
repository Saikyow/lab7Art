package lab6.server.core;

import lab6.common.model.City;
import lab6.common.model.CityData;
import lab6.common.model.StandardOfLiving;
import lab6.server.db.CityRepository;

import java.time.ZonedDateTime;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.function.Predicate;

/**
 * Управляет коллекцией городов на стороне сервера.
 * <p>Хранит {@link ConcurrentHashMap} по {@code id} — потокобезопасный аналог из
 * {@link java.util.concurrent}. Все модификации проходят через {@link CityRepository}:
 * память обновляется только после успешного апдейта БД (требование ТЗ ЛР7).
 * Чтение работает строго по памяти.
 * <p>Контроль владения реализован на стороне репозитория ({@code WHERE owner_login = ?}),
 * менеджер сверяет результат и снимает запись из памяти. Для команд массового удаления
 * (clear, remove_greater, remove_lower) используется два прохода: сначала отбор кандидатов
 * по памяти с фильтром «свой объект», затем DELETE RETURNING id в БД,
 * затем чистка памяти ровно по тем id, которые БД подтвердила удалёнными.
 */
public final class CollectionManager {

    private final ConcurrentMap<Integer, City> cities = new ConcurrentHashMap<>();
    private final CityRepository repository;
    private final ZonedDateTime initializationTime = ZonedDateTime.now();

    public CollectionManager(CityRepository repository) {
        this.repository = repository;
    }

    /** Заполняет память актуальной коллекцией из БД (вызывается при старте сервера). */
    public void initialize(Collection<City> initial) {
        cities.clear();
        for (City c : initial) cities.put(c.getId(), c);
    }

    /** @return снимок всей коллекции, отсортированный по координатам */
    public List<City> snapshotByLocation() {
        return cities.values().stream()
                .sorted(Comparator.comparing(City::getCoordinates))
                .toList();
    }

    /**
     * Добавляет город. id выдаёт sequence БД. Память обновляется только при успехе.
     */
    public City add(CityData data, String ownerLogin) {
        City inserted = repository.insert(data, ownerLogin);
        cities.put(inserted.getId(), inserted);
        return inserted;
    }

    /**
     * Результат операции обновления/удаления одного объекта по id.
     */
    public enum SingleResult {
        OK,
        NOT_FOUND,
        FORBIDDEN
    }

    /**
     * Обновляет город по id. Если объект принадлежит другому пользователю —
     * возвращается {@link SingleResult#FORBIDDEN}.
     */
    public SingleResult update(int id, CityData data, String ownerLogin) {
        boolean changed = repository.update(id, data, ownerLogin);
        if (changed) {
            City existing = cities.get(id);
            ZonedDateTime created = existing != null ? existing.getCreationDate() : ZonedDateTime.now();
            cities.put(id, City.of(id, created, data, ownerLogin));
            return SingleResult.OK;
        }
        return resolveMissOrForbidden(id);
    }

    /** Удаляет город по id с проверкой владельца. */
    public SingleResult removeById(int id, String ownerLogin) {
        boolean removed = repository.deleteById(id, ownerLogin);
        if (removed) {
            cities.remove(id);
            return SingleResult.OK;
        }
        return resolveMissOrForbidden(id);
    }

    /** Удаляет все собственные объекты текущего пользователя. */
    public int clearOwned(String ownerLogin) {
        List<Integer> removed = repository.deleteAllOwnedBy(ownerLogin);
        for (Integer id : removed) cities.remove(id);
        return removed.size();
    }

    /**
     * Добавляет город, если он больше максимального по естественному порядку.
     * id выдаёт sequence — кандидат с временным id используется только для сравнения.
     *
     * @return добавленный город или пустой optional
     */
    public Optional<City> addIfMax(CityData data, String ownerLogin) {
        boolean isMaxOrEmpty = cities.values().stream()
                .max(Comparator.naturalOrder())
                .map(max -> compareDataAgainst(data, ownerLogin, max) > 0)
                .orElse(true);
        if (!isMaxOrEmpty) return Optional.empty();
        City inserted = repository.insert(data, ownerLogin);
        cities.put(inserted.getId(), inserted);
        return Optional.of(inserted);
    }

    /**
     * Удаляет принадлежащие пользователю объекты, больше заданного порогового.
     * @return количество удалённых
     */
    public int removeGreaterOwned(CityData threshold, String ownerLogin) {
        return removeMatchingOwned(c -> compareCityAgainst(c, threshold) < 0, ownerLogin);
    }

    /**
     * Удаляет принадлежащие пользователю объекты, меньше заданного порогового.
     */
    public int removeLowerOwned(CityData threshold, String ownerLogin) {
        return removeMatchingOwned(c -> compareCityAgainst(c, threshold) > 0, ownerLogin);
    }

    public Optional<City> minByName() {
        return cities.values().stream()
                .min(Comparator.comparing(City::getName, String.CASE_INSENSITIVE_ORDER));
    }

    public List<City> filterByTimezone(double timezone) {
        return cities.values().stream()
                .filter(c -> Double.compare(c.getTimezone(), timezone) == 0)
                .sorted(Comparator.comparing(City::getCoordinates))
                .toList();
    }

    public List<City> filterLessThanStandardOfLiving(StandardOfLiving threshold) {
        Predicate<City> below = c -> c.getStandardOfLiving() != null
                && c.getStandardOfLiving().ordinal() < threshold.ordinal();
        return cities.values().stream()
                .filter(below)
                .sorted(Comparator.comparing(City::getCoordinates))
                .toList();
    }

    public int size() {
        return cities.size();
    }

    public boolean isEmpty() {
        return cities.isEmpty();
    }

    public String collectionType() {
        return cities.getClass().getName();
    }

    public ZonedDateTime getInitializationTime() {
        return initializationTime;
    }

    private SingleResult resolveMissOrForbidden(int id) {
        return repository.countById(id) == 0 ? SingleResult.NOT_FOUND : SingleResult.FORBIDDEN;
    }

    private int removeMatchingOwned(Predicate<City> threshold, String ownerLogin) {
        List<Integer> candidates = cities.values().stream()
                .filter(c -> ownerLogin.equals(c.getOwnerLogin()))
                .filter(threshold)
                .map(City::getId)
                .toList();
        if (candidates.isEmpty()) return 0;
        List<Integer> actuallyRemoved = repository.deleteOwnedIds(ownerLogin, candidates);
        for (Integer id : actuallyRemoved) cities.remove(id);
        return actuallyRemoved.size();
    }

    private int compareDataAgainst(CityData data, String ownerLogin, City other) {
        City probe = City.of(Integer.MAX_VALUE, ZonedDateTime.now(), data, ownerLogin);
        return probe.compareTo(other);
    }

    /** Сравнивает существующий город с пороговым «как будто это новый». */
    private int compareCityAgainst(City city, CityData threshold) {
        City probe = City.of(Integer.MAX_VALUE, city.getCreationDate(), threshold, city.getOwnerLogin());
        return city.compareTo(probe);
    }
}
