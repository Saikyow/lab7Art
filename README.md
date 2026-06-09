# Lab7 — Client-Server City Collection Manager

Клиент-серверное приложение для управления коллекцией городов. Сервер хранит данные
в **PostgreSQL**, в памяти держит копию (`ConcurrentHashMap`) для быстрых чтений,
поддерживает регистрацию и авторизацию пользователей (пароли хэшируются **MD2**) и
обрабатывает запросы многопоточно.

## Возможности

- Хранение коллекции в PostgreSQL, id выдаёт sequence БД.
- Регистрация и авторизация пользователей; логин+пароль передаются с каждым запросом.
- Модификация только своих объектов; чтение доступно всем авторизованным.
- Многопоточная обработка: cached pool на чтение, отдельный `Thread` на обработку,
  cached pool на отправку.
- Read-команды работают по памяти, write-команды — write-through в БД с обновлением памяти
  только после успешного коммита.

## Требования

- JDK 17+
- Maven 3.8+
- PostgreSQL 12+

## 1. Подготовка PostgreSQL

### macOS

```bash
# установка (если ещё нет)
brew install postgresql@16
brew services start postgresql@16

# создаём БД и роль для приложения
createdb studs
psql -d postgres -c "CREATE ROLE postgres WITH LOGIN SUPERUSER;"   # если роли ещё нет
psql -d postgres -c "GRANT ALL PRIVILEGES ON DATABASE studs TO postgres;"
```

Если для TCP в `pg_hba.conf` требуется пароль:
```bash
psql -d postgres -c "ALTER ROLE postgres WITH PASSWORD 'postgres';"
```
И запускай сервер с `DB_PASSWORD=postgres ...`.

### Windows

1. Скачать инсталлятор с https://www.postgresql.org/download/windows/ и поставить с дефолтными опциями. Запомнить пароль суперпользователя `postgres`.
2. Создать БД `studs`. Два способа:

   **Через SQL Shell (psql)** из меню Пуск — нажать Enter на всех промптах кроме пароля, потом:
   ```sql
   CREATE DATABASE studs;
   \q
   ```

   **Через cmd / PowerShell** (psql должен быть в `PATH`, обычно
   `C:\Program Files\PostgreSQL\16\bin`):
   ```bat
   psql -U postgres -c "CREATE DATABASE studs;"
   ```

3. При запуске сервера передать пароль через `DB_PASSWORD` (см. ниже).

Если psql не виден из cmd/PowerShell:
```powershell
$env:Path += ";C:\Program Files\PostgreSQL\16\bin"
```
(на постоянной основе — через «Изменение переменных среды» в свойствах системы).

## 2. Сборка

```bash
cd lab6Art
mvn clean package -DskipTests
```

После сборки появятся:
- `server/target/server-1.0.0.jar` + зависимости в `server/target/lib/`
- `client/target/client-1.0.0.jar` + зависимости в `client/target/lib/`

## 3. Запуск сервера

### macOS / Linux

```bash
java -cp "server/target/server-1.0.0.jar:server/target/lib/*" lab6.server.ServerMain
```

С нестандартными параметрами:
```bash
DB_URL="jdbc:postgresql://localhost:5432/studs" \
DB_USER="postgres" \
DB_PASSWORD="postgres" \
SERVER_PORT=5555 \
java -cp "server/target/server-1.0.0.jar:server/target/lib/*" lab6.server.ServerMain
```

### Windows — PowerShell

```powershell
$env:DB_PASSWORD = "postgres"
$env:SERVER_PORT = "5555"
java -cp "server/target/server-1.0.0.jar;server/target/lib/*" lab6.server.ServerMain
```

### Windows — cmd.exe

```bat
set DB_PASSWORD=postgres
set SERVER_PORT=5555
java -cp "server\target\server-1.0.0.jar;server\target\lib\*" lab6.server.ServerMain
```

> На Windows разделитель classpath — `;`, на macOS/Linux — `:`.
> Кавычки в `set` ставить не нужно — иначе они попадут в значение переменной.

В логе должно появиться:
```
INFO  Схема БД инициализирована (url=..., user=postgres)
INFO  Загружено элементов из БД в память: N
INFO  Сервер слушает порт ...
Серверные команды: exit
```

Серверная консоль понимает команду `exit` или `Ctrl-C` — корректное завершение.

## 4. Запуск клиента

### macOS / Linux

```bash
java -cp "client/target/client-1.0.0.jar:client/target/lib/*" lab6.client.ClientMain
```

С нестандартным сервером:
```bash
SERVER_HOST=localhost SERVER_PORT=5555 \
java -cp "client/target/client-1.0.0.jar:client/target/lib/*" lab6.client.ClientMain
```

### Windows — PowerShell

```powershell
$env:SERVER_HOST = "localhost"
$env:SERVER_PORT = "5555"
java -cp "client/target/client-1.0.0.jar;client/target/lib/*" lab6.client.ClientMain
```

### Windows — cmd.exe

```bat
set SERVER_HOST=localhost
set SERVER_PORT=5555
java -cp "client\target\client-1.0.0.jar;client\target\lib\*" lab6.client.ClientMain
```

При старте клиент попросит выбрать `login` или `register`. После авторизации
работают обычные команды.

## 5. Переменные окружения

| Переменная     | Сторона        | По умолчанию                            | Описание |
|----------------|----------------|------------------------------------------|----------|
| `DB_URL`       | server         | `jdbc:postgresql://localhost:5432/studs` | JDBC URL Postgres |
| `DB_USER`      | server         | `postgres`                              | имя пользователя БД |
| `DB_PASSWORD`  | server         | пусто                                   | пароль БД |
| `SERVER_PORT`  | server, client | `5444`                                  | TCP-порт |
| `SERVER_HOST`  | client         | `localhost`                             | адрес сервера |

## 6. Команды клиента

| Команда                                | Аргументы           | Кому доступна        |
|----------------------------------------|---------------------|----------------------|
| `help`                                 | —                   | авторизованным       |
| `info`                                 | —                   | авторизованным       |
| `show`                                 | —                   | авторизованным       |
| `add`                                  | объект `City`       | авторизованным       |
| `update`                               | `id`, объект `City` | владельцу объекта    |
| `remove_by_id`                         | `id`                | владельцу объекта    |
| `clear`                                | —                   | очищает только свои  |
| `add_if_max`                           | объект `City`       | авторизованным       |
| `remove_greater`                       | объект `City`       | свои объекты         |
| `remove_lower`                         | объект `City`       | свои объекты         |
| `min_by_name`                          | —                   | авторизованным       |
| `filter_by_timezone`                   | `timezone`          | авторизованным       |
| `filter_less_than_standard_of_living`  | `standardOfLiving`  | авторизованным       |
| `execute_script`                       | `file_name`         | авторизованным       |
| `exit`                                 | —                   | —                    |

Порядок полей для `add` / `update` (по одной строке):

1. `name`
2. `coordinates.x` (long > -690)
3. `coordinates.y` (Float)
4. `area` (Double > 0)
5. `population` (Long > 0)
6. `metersAboveSeaLevel` (int)
7. `timezone` (double в (-13; 15])
8. `carCode` (int в (0; 1000])
9. `standardOfLiving` (пустая строка = null; иначе `NIGHTMARE` / `ULTRA_LOW` / `LOW`)
10. `governor.name`

## 7. Как посмотреть содержимое БД

### Через psql (macOS / Linux)

```bash
psql -U postgres -d studs
```

Внутри:
```sql
\dt                                      -- список таблиц
SELECT * FROM users;                     -- зарегистрированные пользователи (хэши MD2)
SELECT id, name, owner_login, area, population FROM cities ORDER BY id;
\x on
SELECT * FROM cities WHERE owner_login = 'artur';
\x off
SELECT last_value FROM city_id_seq;      -- текущее значение sequence
\q
```

Однострочники:
```bash
psql -U postgres -d studs -c "SELECT id, name, owner_login FROM cities;"
psql -U postgres -d studs -c "SELECT * FROM users;"
```

### Через psql (Windows)

**SQL Shell (psql)** из меню Пуск: ответить на промпты (Server `localhost`,
Database `studs`, Port `5432`, User `postgres`, ввести пароль) — затем те же SQL-запросы,
что и для macOS.

Из cmd / PowerShell (если psql в `PATH`):
```bat
psql -U postgres -d studs
psql -U postgres -d studs -c "SELECT id, name, owner_login FROM cities;"
psql -U postgres -d studs -c "SELECT * FROM users;"
```
Пароль будет запрошен интерактивно. Чтобы не вводить его каждый раз, можно задать
переменную окружения `PGPASSWORD`:
```powershell
$env:PGPASSWORD = "postgres"
```
```bat
set PGPASSWORD=postgres
```

### GUI

Подойдёт любой клиент:
- **DBeaver** (кросс-платформенный, бесплатный)
- **pgAdmin 4** (идёт в составе инсталлятора Windows)
- **TablePlus** / **DataGrip**

Подключение: host `localhost`, port `5432`, database `studs`, user `postgres`.

## 8. Скрипты `execute_script`

Каждая строка — команда того же вида, что и в интерактивном режиме. Поля `City`
идут сразу за командой по одной на строку. Пустая строка означает `null`
(только для `standardOfLiving`). Рекурсивный вызов того же скрипта обнаруживается
и пропускается.

## 9. Модель City

```java
class City {
    int id;                            // > 0, выдаёт sequence БД
    String name;                       // не пустая
    Coordinates coordinates;           // не null
    ZonedDateTime creationDate;        // выставляет БД (now())
    Double area;                       // > 0
    Long population;                   // > 0
    int metersAboveSeaLevel;
    double timezone;                   // (-13; 15]
    int carCode;                       // (0; 1000]
    StandardOfLiving standardOfLiving; // может быть null
    Human governor;                    // не null
    String ownerLogin;                 // логин создателя
}

class Coordinates { long x;  Float y; }   // x > -690, y != null
class Human       { String name; }        // name не пустое
enum StandardOfLiving { NIGHTMARE, ULTRA_LOW, LOW }
```

## 10. Архитектура

```
+-----------------+         TCP (Object Streams)            +-----------------+
|     Client      |  <-------------------------------->     |     Server      |
|                 |                                          |                 |
| ConsoleInput    |                                          | ServerSocket    |
| CityFormReader  |                                          | readPool        |
| TcpClient       |                                          |   (cached)      |
| ClientMain      |                                          | worker Thread/  |
|                 |                                          | sendPool        |
+-----------------+                                          |   (cached)      |
                                                              |                 |
                                                              | CommandDispatch |
                                                              | AuthService     |
                                                              | CollectionMgr   |
                                                              |   (CHM)         |
                                                              | CityRepository  |
                                                              | UserRepository  |
                                                              +--------+--------+
                                                                       |
                                                                       v
                                                              +-----------------+
                                                              |   PostgreSQL    |
                                                              | users / cities  |
                                                              | sequence id_seq |
                                                              +-----------------+
```

**Многопоточность**:
- **Чтение запросов** — `Executors.newCachedThreadPool()`, одна задача-цикл на соединение.
- **Обработка** — каждый запрос обрабатывается в отдельном `new Thread(...)` (требование ТЗ).
- **Отправка ответа** — второй `Executors.newCachedThreadPool()`. Запись в один сокет
  синхронизирована (`sendLock` на сессию).
- **Коллекция** — `ConcurrentHashMap<Integer, City>` (потокобезопасный аналог из
  `java.util.concurrent`). Память обновляется только после успешного коммита БД.

## 11. Структура проекта

```
lab6Art/
├── pom.xml                        # parent POM
├── README.md
├── common/                        # сериализуемые модель и протокол
│   └── src/main/java/lab6/common/
│       ├── model/                 # City, Coordinates, Human, StandardOfLiving, CityData
│       └── net/                   # Request, Response, CommandName, Credentials
├── server/
│   ├── src/main/java/lab6/server/
│   │   ├── ServerMain.java
│   │   ├── auth/                  # PasswordHasher (MD2), AuthService
│   │   ├── db/                    # DatabaseManager, CityRepository, UserRepository
│   │   ├── core/                  # CollectionManager (ConcurrentHashMap)
│   │   ├── commands/              # ServerCommand, CommandDispatcher
│   │   └── net/                   # TcpServer, ClientSession, Framing
│   └── src/main/resources/
│       ├── schema.sql             # таблицы и sequence, CREATE IF NOT EXISTS
│       └── log4j2.xml
└── client/
    └── src/main/java/lab6/client/
        ├── ClientMain.java
        ├── input/                 # CityFormReader, ClientCommand
        ├── io/                    # ConsoleInput, ScriptInput, InputSource
        └── net/                   # TcpClient
```

## 12. Частые проблемы

| Симптом | Что делать |
|---|---|
| `Connection refused` у клиента | сервер не запущен или слушает другой порт; проверь `SERVER_PORT` |
| `password authentication failed for user "postgres"` в логе сервера | задай роли пароль (`ALTER ROLE postgres WITH PASSWORD ...`) и передай его серверу через `DB_PASSWORD` |
| `database "studs" does not exist` | создай БД: `createdb studs` (mac) или `CREATE DATABASE studs;` (Windows psql) |
| `role "postgres" does not exist` (mac) | `psql -d postgres -c "CREATE ROLE postgres WITH LOGIN SUPERUSER;"` |
| Клиент пишет `Сервер недоступен` после нескольких попыток | сервер не отвечает — посмотри `server.log` |
| `MD2 not supported` | очень старая/урезанная JVM; обнови JDK |
