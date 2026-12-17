package es.rbalaguer.dataplug;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

/** Cliente MQTT 3.1.1 mínimo: solo publicar (QoS 0/1), ping y última voluntad. */
public final class Mqtt {
    private final Socket s = new Socket();
    private InputStream in;
    private OutputStream out;
    private int packetId = 1;

    public Mqtt(String host, int port, String clientId, String user, String pass,
                String willTopic, String willPayload, int keepAliveSec) throws IOException {
        s.connect(new InetSocketAddress(host, port), 8000);
        s.setSoTimeout(10000);
        s.setTcpNoDelay(true);
        in = s.getInputStream();
        out = s.getOutputStream();
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        str(b, "MQTT");
        b.write(4);
        int flags = 0x02;                              // sesión limpia
        if (willTopic != null) flags |= 0x04 | 0x08 | 0x20; // will QoS1 retenido
        if (user != null && !user.isEmpty()) flags |= 0x80;
        if (pass != null && !pass.isEmpty()) flags |= 0x40;
        b.write(flags);
        b.write(keepAliveSec >> 8); b.write(keepAliveSec & 0xff);
        str(b, clientId);
        if (willTopic != null) { str(b, willTopic); str(b, willPayload); }
        if ((flags & 0x80) != 0) str(b, user);
        if ((flags & 0x40) != 0) str(b, pass);
        send(0x10, b.toByteArray());
        int[] h = readPacket();
        if (h[0] != 0x20) throw new IOException("respuesta inesperada del broker");
        if (h[1] != 0) {
            close();
            throw new IOException(h[1] == 4 || h[1] == 5 ? "usuario o contraseña MQTT incorrectos" : "broker rechaza la conexión (" + h[1] + ")");
        }
    }

    private byte[] lastBody;

    public synchronized void publish(String topic, String payload, boolean retain, int qos) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        str(b, topic);
        int id = 0;
        if (qos > 0) {
            id = packetId++;
            if (packetId > 65535) packetId = 1;
            b.write(id >> 8); b.write(id & 0xff);
        }
        byte[] p = payload.getBytes(StandardCharsets.UTF_8);
        b.write(p, 0, p.length);
        send(0x30 | (qos << 1) | (retain ? 1 : 0), b.toByteArray());
        if (qos == 1) {
            while (true) {
                int[] h = readPacket();
                if (h[0] == 0x40 && lastBody.length >= 2 && (((lastBody[0] & 0xff) << 8) | (lastBody[1] & 0xff)) == id) return;
            }
        }
    }

    public synchronized void ping() throws IOException {
        send(0xC0, new byte[0]);
        while (readPacket()[0] != 0xD0) { /* ignorar otros */ }
    }

    public synchronized void disconnect() {
        try { send(0xE0, new byte[0]); } catch (IOException ignored) { }
        close();
    }

    public void close() {
        try { s.close(); } catch (IOException ignored) { }
    }

    private static void str(ByteArrayOutputStream b, String v) {
        byte[] x = v.getBytes(StandardCharsets.UTF_8);
        b.write(x.length >> 8); b.write(x.length & 0xff);
        b.write(x, 0, x.length);
    }

    private void send(int type, byte[] body) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        b.write(type);
        int len = body.length;
        do {
            int d = len % 128;
            len /= 128;
            if (len > 0) d |= 0x80;
            b.write(d);
        } while (len > 0);
        b.write(body, 0, body.length);
        out.write(b.toByteArray());
        out.flush();
    }

    /** Devuelve {tipo (nibble alto), primer byte del cuerpo o -1}; el cuerpo queda en lastBody. */
    private int[] readPacket() throws IOException {
        int t = in.read();
        if (t < 0) throw new IOException("el broker cerró la conexión");
        int len = 0, mul = 1, d;
        do {
            d = in.read();
            if (d < 0) throw new IOException("conexión cortada");
            len += (d & 0x7f) * mul;
            mul *= 128;
        } while ((d & 0x80) != 0);
        byte[] body = new byte[len];
        int r = 0;
        while (r < len) {
            int n = in.read(body, r, len - r);
            if (n < 0) throw new IOException("conexión cortada");
            r += n;
        }
        lastBody = body;
        int first = len > 1 ? body[1] & 0xff : (len > 0 ? body[0] & 0xff : -1);
        return new int[]{t & 0xF0, first};
    }
}
