package lab6.server.net;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.Socket;

/**
 * Состояние одной TCP-сессии: сокет и его потоки.
 * <p>{@code out} защищён собственным {@link Object} — {@link #sendLock} —
 * чтобы параллельные отправки ответов (которые идут из cached send pool)
 * не пересекались при записи одной и той же сессии.
 */
final class ClientSession {

    private final Socket socket;
    private final DataInputStream in;
    private final DataOutputStream out;
    private final Object sendLock = new Object();

    ClientSession(Socket socket) throws IOException {
        this.socket = socket;
        this.in = new DataInputStream(socket.getInputStream());
        this.out = new DataOutputStream(socket.getOutputStream());
    }

    Socket socket() { return socket; }
    DataInputStream in() { return in; }
    DataOutputStream out() { return out; }
    Object sendLock() { return sendLock; }

    boolean isClosed() {
        return socket.isClosed();
    }

    void closeQuietly() {
        try { socket.close(); } catch (IOException ignored) {}
    }
}
