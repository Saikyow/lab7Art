package lab6.server.net;

import lab6.common.net.Request;
import lab6.common.net.Response;
import lab6.server.commands.CommandDispatcher;
import lab6.server.core.CollectionManager;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * Многопоточный TCP-сервер с трёхстадийной обработкой запросов (требование ТЗ ЛР7):
 * <ul>
 *     <li><b>Чтение</b> — {@link Executors#newCachedThreadPool()}, по одной задаче на соединение;
 *         каждая задача в цикле {@link Framing#readRequest} читает очередной кадр.</li>
 *     <li><b>Обработка</b> — для каждого прочитанного запроса создаётся новый
 *         {@link Thread} (по требованию ТЗ — именно {@code java.lang.Thread}, не пул).
 *         Он вызывает {@link CommandDispatcher#dispatch}.</li>
 *     <li><b>Отправка</b> — {@link Executors#newCachedThreadPool()}; задача сериализует
 *         ответ и пишет в сокет.</li>
 * </ul>
 * Запись синхронизирована по {@link ClientSession#sendLock()}, чтобы кадры разных
 * ответов не переплелись (на случай если клиент шлёт запросы pipeline-стилем).
 */
public final class TcpServer {

    private static final Logger LOG = LogManager.getLogger(TcpServer.class);
    private static final int ACCEPT_TIMEOUT_MS = 500;

    private final int port;
    private final CollectionManager manager;
    private final CommandDispatcher dispatcher;
    private final ExecutorService readPool = Executors.newCachedThreadPool(named("reader"));
    private final ExecutorService sendPool = Executors.newCachedThreadPool(named("sender"));

    public TcpServer(int port, CollectionManager manager, CommandDispatcher dispatcher) {
        this.port = port;
        this.manager = manager;
        this.dispatcher = dispatcher;
    }

    /**
     * Запускает основной цикл accept.
     * @param keepRunning предикат, по которому цикл завершается штатно
     * @param stdinPoller вызывается после каждой итерации accept-таймаута
     *                    (используется для опроса серверной консоли)
     */
    public void run(BooleanSupplier keepRunning, Consumer<TcpServer> stdinPoller) throws IOException {
        try (ServerSocket serverSocket = new ServerSocket(port)) {
            serverSocket.setSoTimeout(ACCEPT_TIMEOUT_MS);
            LOG.info("Сервер слушает порт {}", port);
            while (keepRunning.getAsBoolean()) {
                try {
                    Socket client = serverSocket.accept();
                    onAccepted(client);
                } catch (SocketTimeoutException ignored) {
                    // плановое истечение accept-таймаута, нужно опросить stdin
                } catch (IOException io) {
                    LOG.warn("Ошибка accept: {}", io.getMessage());
                }
                stdinPoller.accept(this);
            }
        } finally {
            shutdown();
        }
    }

    private void onAccepted(Socket client) {
        try {
            client.setTcpNoDelay(true);
            ClientSession session = new ClientSession(client);
            LOG.info("Принято подключение: {}", client.getRemoteSocketAddress());
            readPool.submit(() -> readLoop(session));
        } catch (IOException e) {
            LOG.warn("Не удалось обработать новое подключение: {}", e.getMessage());
        }
    }

    /** Один цикл чтения на соединение — выполняется в потоке cached read pool. */
    private void readLoop(ClientSession session) {
        try {
            while (!session.isClosed()) {
                Request request = Framing.readRequest(session.in());
                if (request == null) break;
                LOG.info("Получен запрос {} от {}",
                        request.getCommand(), session.socket().getRemoteSocketAddress());
                // Обработка в отдельном потоке (требование ТЗ — new Thread, не пул).
                Thread worker = new Thread(() -> handle(session, request), "worker-" + request.getCommand());
                worker.setDaemon(true);
                worker.start();
            }
        } catch (IOException e) {
            LOG.info("Соединение разорвано: {}", e.getMessage());
        } finally {
            session.closeQuietly();
        }
    }

    private void handle(ClientSession session, Request request) {
        Response response;
        try {
            response = dispatcher.dispatch(request, manager);
        } catch (RuntimeException e) {
            LOG.error("Внутренняя ошибка при обработке {}", request.getCommand(), e);
            response = Response.error("Внутренняя ошибка сервера: " + e.getMessage());
        }
        // Отправка через cached send pool.
        Response toSend = response;
        sendPool.submit(() -> sendResponse(session, toSend));
    }

    private void sendResponse(ClientSession session, Response response) {
        try {
            synchronized (session.sendLock()) {
                if (session.isClosed()) return;
                Framing.writeResponse(session.out(), response);
            }
            LOG.info("Отправлен ответ {} клиенту", response.getStatus());
        } catch (IOException e) {
            LOG.warn("Не удалось отправить ответ: {}", e.getMessage());
            session.closeQuietly();
        }
    }

    private void shutdown() {
        readPool.shutdown();
        sendPool.shutdown();
        try {
            if (!readPool.awaitTermination(2, TimeUnit.SECONDS)) readPool.shutdownNow();
            if (!sendPool.awaitTermination(2, TimeUnit.SECONDS)) sendPool.shutdownNow();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        LOG.info("Сервер остановлен");
    }

    private static java.util.concurrent.ThreadFactory named(String prefix) {
        return new java.util.concurrent.ThreadFactory() {
            private final java.util.concurrent.atomic.AtomicInteger counter = new java.util.concurrent.atomic.AtomicInteger();
            @Override
            public Thread newThread(Runnable r) {
                Thread t = new Thread(r, prefix + "-" + counter.incrementAndGet());
                t.setDaemon(true);
                return t;
            }
        };
    }
}
