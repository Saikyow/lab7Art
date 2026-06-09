package lab6.server.net;

import lab6.common.net.Request;
import lab6.common.net.Response;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.SocketException;

/**
 * Кадрирование сообщений: 4-байтная длина (BigEndian {@code int}) + тело сериализованного объекта.
 */
final class Framing {

    private static final int MAX_FRAME = 16 * 1024 * 1024;

    private Framing() {}

    /**
     * Блокирующе читает один {@link Request}.
     * @return запрос или {@code null}, если поток корректно закрыт
     */
    static Request readRequest(DataInputStream in) throws IOException {
        int length;
        try {
            length = in.readInt();
        } catch (java.io.EOFException eof) {
            return null;
        } catch (SocketException se) {
            return null;
        }
        if (length <= 0 || length > MAX_FRAME) {
            throw new IOException("Невалидная длина сообщения: " + length);
        }
        byte[] body = new byte[length];
        in.readFully(body);
        try (ObjectInputStream ois = new ObjectInputStream(new ByteArrayInputStream(body))) {
            Object obj = ois.readObject();
            if (!(obj instanceof Request request)) {
                throw new IOException("Ожидался Request, получен " + obj.getClass());
            }
            return request;
        } catch (ClassNotFoundException e) {
            throw new IOException("Неизвестный класс в сериализованных данных", e);
        }
    }

    /** Блокирующе пишет один {@link Response}. */
    static void writeResponse(DataOutputStream out, Response response) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (ObjectOutputStream oos = new ObjectOutputStream(baos)) {
            oos.writeObject(response);
        }
        byte[] payload = baos.toByteArray();
        out.writeInt(payload.length);
        out.write(payload);
        out.flush();
    }
}
