package com.auto3d;

import android.util.Base64;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;

final class LocalGameServer {
    private static final int PORT = 8765;
    private static final String WEBSOCKET_GUID = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11";
    private final List<Client> clients = new ArrayList<>();
    private volatile ServerSocket serverSocket;

    synchronized void start() throws IOException {
        if (serverSocket != null && !serverSocket.isClosed()) {
            return;
        }
        ServerSocket listener = new ServerSocket(PORT);
        serverSocket = listener;
        Thread thread = new Thread(() -> acceptClients(listener), "local-game-server");
        thread.start();
    }

    synchronized void stop() {
        ServerSocket listener = serverSocket;
        serverSocket = null;
        if (listener != null) {
            try {
                listener.close();
            } catch (IOException ignored) {
            }
        }
        List<Client> active;
        synchronized (clients) {
            active = new ArrayList<>(clients);
            clients.clear();
        }
        for (Client client : active) {
            client.close();
        }
    }

    private void acceptClients(ServerSocket listener) {
        while (!listener.isClosed()) {
            try {
                Socket socket = listener.accept();
                socket.setTcpNoDelay(true);
                Client client = new Client(socket);
                if (!client.handshake()) {
                    client.close();
                    continue;
                }
                int id;
                int count;
                synchronized (clients) {
                    if (clients.size() >= 2) {
                        client.sendClose();
                        client.close();
                        continue;
                    }
                    clients.add(client);
                    id = clients.size();
                    count = clients.size();
                }
                client.sendText("{\"type\":\"welcome\",\"id\":" + id + ",\"count\":" + count + "}");
                broadcast("{\"type\":\"players\",\"count\":" + count + "}", client);
                Thread reader = new Thread(() -> readMessages(client), "local-game-peer");
                reader.start();
            } catch (IOException exception) {
                if (!listener.isClosed()) {
                    stop();
                }
            }
        }
    }

    private void readMessages(Client client) {
        try {
            while (!client.socket.isClosed()) {
                Frame frame = client.readFrame();
                if (frame == null || frame.opcode == 8) {
                    break;
                }
                if (frame.opcode == 9) {
                    client.sendFrame(10, frame.payload);
                } else if (frame.opcode == 1) {
                    broadcast(new String(frame.payload, StandardCharsets.UTF_8), client);
                }
            }
        } catch (IOException ignored) {
        } finally {
            removeClient(client);
        }
    }

    private void removeClient(Client client) {
        int count;
        synchronized (clients) {
            if (!clients.remove(client)) {
                return;
            }
            count = clients.size();
        }
        client.close();
        broadcast("{\"type\":\"players\",\"count\":" + count + "}", null);
    }

    private void broadcast(String message, Client excluded) {
        List<Client> active;
        synchronized (clients) {
            active = new ArrayList<>(clients);
        }
        for (Client client : active) {
            if (client != excluded) {
                client.sendText(message);
            }
        }
    }

    private static final class Frame {
        final int opcode;
        final byte[] payload;

        Frame(int opcode, byte[] payload) {
            this.opcode = opcode;
            this.payload = payload;
        }
    }

    private static final class Client {
        final Socket socket;
        private DataOutputStream output;

        Client(Socket socket) {
            this.socket = socket;
        }

        boolean handshake() throws IOException {
            DataInputStream input = new DataInputStream(socket.getInputStream());
            ByteArrayOutputStream request = new ByteArrayOutputStream();
            byte[] terminator = {13, 10, 13, 10};
            int matched = 0;
            while (request.size() < 8192) {
                int value = input.read();
                if (value < 0) {
                    return false;
                }
                request.write(value);
                matched = value == terminator[matched] ? matched + 1 : (value == 13 ? 1 : 0);
                if (matched == 4) {
                    break;
                }
            }
            String headers = request.toString(StandardCharsets.US_ASCII.name());
            String key = null;
            for (String line : headers.split("\\r\\n")) {
                if (line.toLowerCase(java.util.Locale.ROOT).startsWith("sec-websocket-key:")) {
                    key = line.substring(line.indexOf(':') + 1).trim();
                    break;
                }
            }
            if (key == null) {
                return false;
            }
            String accept;
            try {
                byte[] digest = MessageDigest.getInstance("SHA-1")
                        .digest((key + WEBSOCKET_GUID).getBytes(StandardCharsets.US_ASCII));
                accept = Base64.encodeToString(digest, Base64.NO_WRAP);
            } catch (Exception exception) {
                throw new IOException("No se pudo iniciar WebSocket.", exception);
            }
            output = new DataOutputStream(socket.getOutputStream());
            output.write(("HTTP/1.1 101 Switching Protocols\r\n"
                    + "Upgrade: websocket\r\n"
                    + "Connection: Upgrade\r\n"
                    + "Sec-WebSocket-Accept: " + accept + "\r\n\r\n")
                    .getBytes(StandardCharsets.US_ASCII));
            output.flush();
            return true;
        }

        Frame readFrame() throws IOException {
            DataInputStream input = new DataInputStream(socket.getInputStream());
            int first;
            try {
                first = input.readUnsignedByte();
            } catch (IOException exception) {
                return null;
            }
            int second = input.readUnsignedByte();
            int opcode = first & 0x0f;
            long length = second & 0x7f;
            if (length == 126) {
                length = input.readUnsignedShort();
            } else if (length == 127) {
                long high = input.readInt() & 0xffffffffL;
                long low = input.readInt() & 0xffffffffL;
                if (high != 0) {
                    throw new IOException("Mensaje WebSocket demasiado grande.");
                }
                length = low;
            }
            if (length > 65536) {
                throw new IOException("Mensaje WebSocket demasiado grande.");
            }
            byte[] mask = new byte[4];
            boolean masked = (second & 0x80) != 0;
            if (masked) {
                input.readFully(mask);
            }
            byte[] payload = new byte[(int) length];
            input.readFully(payload);
            if (masked) {
                for (int i = 0; i < payload.length; i++) {
                    payload[i] ^= mask[i & 3];
                }
            }
            return new Frame(opcode, payload);
        }

        synchronized void sendText(String message) {
            sendFrame(1, message.getBytes(StandardCharsets.UTF_8));
        }

        synchronized void sendClose() {
            sendFrame(8, new byte[0]);
        }

        synchronized void sendFrame(int opcode, byte[] payload) {
            if (output == null || socket.isClosed()) {
                return;
            }
            try {
                output.writeByte(0x80 | opcode);
                if (payload.length < 126) {
                    output.writeByte(payload.length);
                } else {
                    output.writeByte(126);
                    output.writeShort(payload.length);
                }
                output.write(payload);
                output.flush();
            } catch (IOException exception) {
                close();
            }
        }

        void close() {
            try {
                socket.close();
            } catch (IOException ignored) {
            }
        }
    }
}
