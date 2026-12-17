package es.rbalaguer.dataplug;

import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;

import org.bouncycastle.tls.AbstractTlsClient;
import org.bouncycastle.tls.BasicTlsPSKIdentity;
import org.bouncycastle.tls.BasicTlsSRPIdentity;
import org.bouncycastle.tls.CipherSuite;
import org.bouncycastle.tls.PSKTlsClient;
import org.bouncycastle.tls.ProtocolVersion;
import org.bouncycastle.tls.SRPTlsClient;
import org.bouncycastle.tls.TlsClientProtocol;
import org.bouncycastle.tls.crypto.impl.bc.BcTlsCrypto;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.UUID;

/**
 * Conexión con el DataPlug: Bluetooth SPP → TLS 1.2 (PSK, o SRP en otros modelos) con
 * identidad «PA» y el BT PIN de la etiqueta → protobuf (suscripciones y valores).
 * Protocolo documentado por OpenPlug (https://github.com/respi02/openplug, MIT).
 */
@SuppressLint("MissingPermission")
public final class DongleClient {

    public interface Listener {
        void onStatus(String s);
        void onConnected(String mode);
        void onValue(int url, int state, float value);
        void log(String s);
    }

    static final UUID SPP = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");

    /** (paramId, ms): las suscripciones de la app original. */
    static final int[][] SUBSCRIPTIONS = {
            {14, 1000}, {23, 1000}, {16, 10000}, {11, 10000}, {1, 10000}, {7, 10000},
            {4, 10000}, {8, 10000}, {20, 10000}, {44, 10000}, {6, 10000}, {9, 10000},
            {28, 1000}, {19, 10000}, {17, 1000}, {30, 1000}, {34, 1000}};

    private final BluetoothDevice dev;
    private final String pin;
    private final Listener l;
    private volatile BluetoothSocket sock;
    private volatile TlsClientProtocol proto;
    private volatile boolean closed;

    public DongleClient(BluetoothDevice dev, String pin, Listener l) {
        this.dev = dev;
        this.pin = pin;
        this.l = l;
    }

    public void close() {
        closed = true;
        TlsClientProtocol p = proto;
        if (p != null) try { p.close(); } catch (Exception ignored) { }
        closeSocket();
    }

    private void closeSocket() {
        BluetoothSocket s = sock;
        sock = null;
        if (s != null) try { s.close(); } catch (IOException ignored) { }
    }

    /** Conecta, se suscribe y lee hasta que se corta. Devuelve true si llegó a abrir la sesión. */
    public boolean run() {
        TlsClientProtocol p = null;
        String mode = null;
        for (int i = 0; i < 2 && p == null && !closed; i++) {
            boolean psk = i == 0;
            if (!openSocket()) return false;
            try {
                p = handshake(psk);
                mode = psk ? "PSK" : "SRP";
            } catch (Exception e) {
                l.log((psk ? "TLS-PSK" : "TLS-SRP") + " falló: " + e.getMessage());
                closeSocket();
            }
        }
        if (p == null) {
            l.onStatus("El DataPlug rechaza la conexión (¿PIN?)");
            return false;
        }
        proto = p;
        l.onConnected(mode);
        try {
            OutputStream out = p.getOutputStream();
            int tx = 1;
            for (int[] s : SUBSCRIPTIONS) {
                out.write(buildSubscribe(s[0], s[1], tx++));
                out.flush();
            }
            InputStream in = p.getInputStream();
            ByteArrayOutputStream buf = new ByteArrayOutputStream();
            byte[] tmp = new byte[4096];
            int n;
            while (!closed && (n = in.read(tmp)) > 0) {
                buf.write(tmp, 0, n);
                byte[] all = buf.toByteArray();
                int pos = 0;
                while (true) {
                    long[] len = readVarint(all, pos, all.length);
                    if (len == null || len[1] + len[0] > all.length) break;
                    byte[] msg = Arrays.copyOfRange(all, (int) len[1], (int) (len[1] + len[0]));
                    pos = (int) (len[1] + len[0]);
                    scanElements(msg, l);
                }
                buf.reset();
                buf.write(all, pos, all.length - pos);
            }
            if (!closed) l.log("El DataPlug cerró la sesión.");
        } catch (IOException e) {
            if (!closed) l.log("Sesión terminada: " + e.getMessage());
        } finally {
            proto = null;
            closeSocket();
        }
        return true;
    }

    private boolean openSocket() {
        closeSocket();
        try { BluetoothAdapter.getDefaultAdapter().cancelDiscovery(); } catch (Exception ignored) { }
        Exception last = null;
        for (int i = 0; i < 2 && !closed; i++) {
            BluetoothSocket s = null;
            try {
                s = i == 0 ? dev.createRfcommSocketToServiceRecord(SPP)
                        : (BluetoothSocket) dev.getClass().getMethod("createRfcommSocket", int.class).invoke(dev, 1);
                s.connect();
                sock = s;
                return true;
            } catch (Exception e) {
                last = e;
                if (s != null) try { s.close(); } catch (IOException ignored) { }
            }
        }
        l.onStatus("El DataPlug no responde");
        l.log("No se pudo abrir el canal Bluetooth: " + (last == null ? "cancelado" : last.getMessage()));
        return false;
    }

    private TlsClientProtocol handshake(boolean psk) throws IOException {
        BluetoothSocket s = sock;
        BcTlsCrypto crypto = new BcTlsCrypto(new SecureRandom());
        AbstractTlsClient client;
        if (psk) {
            client = new PSKTlsClient(crypto, new BasicTlsPSKIdentity(ascii("PA"), ascii(pin))) {
                @Override protected int[] getSupportedCipherSuites() {
                    return new int[]{CipherSuite.TLS_ECDHE_PSK_WITH_AES_128_CBC_SHA256};
                }
                @Override protected ProtocolVersion[] getSupportedVersions() { return ProtocolVersion.TLSv12.only(); }
            };
        } else {
            client = new SRPTlsClient(crypto, new BasicTlsSRPIdentity(ascii("PA"), ascii(pin))) {
                @Override protected int[] getSupportedCipherSuites() {
                    return new int[]{CipherSuite.TLS_SRP_SHA_WITH_AES_128_CBC_SHA};
                }
                @Override protected ProtocolVersion[] getSupportedVersions() { return ProtocolVersion.TLSv12.only(); }
            };
        }
        TlsClientProtocol p = new TlsClientProtocol(s.getInputStream(), s.getOutputStream());
        Thread wd = new Thread(() -> {
            try {
                Thread.sleep(15000);
                try { s.close(); } catch (IOException ignored) { }
            } catch (InterruptedException ignored) { }
        });
        wd.setDaemon(true);
        wd.start();
        try {
            p.connect(client);
        } finally {
            wd.interrupt();
        }
        return p;
    }

    // ---------------------------------------------------------------- protobuf mínimo

    static byte[] ascii(String s) { return s.getBytes(StandardCharsets.US_ASCII); }

    static void varint(ByteArrayOutputStream o, long v) {
        while ((v & ~0x7FL) != 0) { o.write((int) ((v & 0x7F) | 0x80)); v >>>= 7; }
        o.write((int) v);
    }

    static byte[] buildSubscribe(int param, int rate, int txid) {
        ByteArrayOutputStream sub = new ByteArrayOutputStream();
        varint(sub, 1 << 3); varint(sub, 0);
        varint(sub, 2 << 3); varint(sub, param);
        varint(sub, 3 << 3); varint(sub, rate);
        byte[] s = sub.toByteArray();
        ByteArrayOutputStream req = new ByteArrayOutputStream();
        varint(req, (16 << 3) | 2); varint(req, s.length); req.write(s, 0, s.length);
        varint(req, 255 << 3); varint(req, txid);
        byte[] r = req.toByteArray();
        ByteArrayOutputStream f = new ByteArrayOutputStream();
        varint(f, r.length);
        f.write(r, 0, r.length);
        return f.toByteArray();
    }

    static long[] readVarint(byte[] b, int p, int end) {
        long v = 0;
        int shift = 0;
        while (p < end && shift < 64) {
            int x = b[p++] & 0xff;
            v |= (long) (x & 0x7f) << shift;
            if ((x & 0x80) == 0) return new long[]{v, p};
            shift += 7;
        }
        return null;
    }

    /** Elementos 08<url> [10<estado>] 2d<float32> [50<precisión>]. */
    static void scanElements(byte[] b, Listener l) {
        int n = b.length;
        for (int i = 0; i < n; i++) {
            if (b[i] != 0x08) continue;
            long[] u = readVarint(b, i + 1, n);
            if (u == null || u[0] == 0 || u[0] >= (1 << 24)) continue;
            int j = (int) u[1];
            long state = 0;
            if (j < n && b[j] == 0x10) {
                long[] st = readVarint(b, j + 1, n);
                if (st == null) continue;
                state = st[0];
                j = (int) st[1];
            }
            if (j + 5 > n || b[j] != 0x2d) continue;
            float val = ByteBuffer.wrap(b, j + 1, 4).order(ByteOrder.LITTLE_ENDIAN).getFloat();
            j += 5;
            if (j < n && b[j] == 0x50) {
                long[] pr = readVarint(b, j + 1, n);
                if (pr != null) j = (int) pr[1];
            }
            l.onValue((int) u[0], (int) state, val);
            i = j - 1;
        }
    }
}
