package tr.yhysvm.fatihkalem;

import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Tek bir dosyayı (ders PDF'i) küçük bir HTTP sunucusuyla yayınlar
 * (share.py FileShare). Aynı ağdaki öğrenciler QR kodu okutarak indirir.
 * Her bağlantı ayrı bir arka plan iş parçacığında yanıtlanır.
 */
public final class FileShare {
    public final File path;
    public final String name;
    private volatile ServerSocket server;
    private Thread thread;

    public FileShare(File path) {
        this.path = path;
        this.name = path.getName();
    }

    /** Sunucuyu başlatır (port 0 = boş bir port); adresi döndürür (ağ yoksa null). */
    public synchronized String start(int port) throws IOException {
        stop();
        final ServerSocket ss = new ServerSocket();
        ss.setReuseAddress(true);
        ss.bind(new InetSocketAddress(port));
        server = ss;
        thread = new Thread(new Runnable() {
            @Override
            public void run() {
                serve(ss);
            }
        }, "FatihKalem-paylasim");
        thread.setDaemon(true);
        thread.start();
        return url();
    }

    public String start() throws IOException {
        return start(0);
    }

    /** Dinlenen port (sunucu kapalıysa -1). */
    public int port() {
        ServerSocket ss = server;
        return ss == null ? -1 : ss.getLocalPort();
    }

    public boolean isRunning() {
        return server != null;
    }

    public String url() {
        String ip = Share.localIp();
        ServerSocket ss = server;
        if (ip == null || ss == null) return null;
        return "http://" + ip + ":" + ss.getLocalPort() + "/" + Share.quote(name);
    }

    public synchronized void stop() {
        ServerSocket ss = server;
        server = null;
        if (ss != null) {
            try {
                ss.close();
            } catch (IOException e) {
                // zaten kapalı
            }
        }
        thread = null;
    }

    private void serve(ServerSocket ss) {
        while (!ss.isClosed()) {
            final Socket s;
            try {
                s = ss.accept();
            } catch (IOException e) {
                break;
            }
            Thread t = new Thread(new Runnable() {
                @Override
                public void run() {
                    handle(s);
                }
            }, "FatihKalem-paylasim-istek");
            t.setDaemon(true);
            t.start();
        }
    }

    private static String readLine(InputStream in) throws IOException {
        StringBuilder b = new StringBuilder();
        int c;
        while ((c = in.read()) != -1) {
            if (c == '\n') break;
            if (c != '\r') b.append((char) c);
            if (b.length() > 65536) throw new IOException("satır çok uzun");
        }
        if (c == -1 && b.length() == 0) return null;
        return b.toString();
    }

    private static String httpDate() {
        SimpleDateFormat f = new SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss 'GMT'", Locale.US);
        f.setTimeZone(TimeZone.getTimeZone("GMT"));
        return f.format(new Date());
    }

    private static void sendError(OutputStream out, int code, String reason) throws IOException {
        String body = "<!DOCTYPE HTML>\n<html lang=\"en\">\n    <head>\n"
                + "        <meta charset=\"utf-8\">\n        <title>Error response</title>\n"
                + "    </head>\n    <body>\n        <h1>Error response</h1>\n"
                + "        <p>Error code: " + code + "</p>\n"
                + "        <p>Message: " + reason + ".</p>\n    </body>\n</html>\n";
        byte[] data = body.getBytes("UTF-8");
        String head = "HTTP/1.0 " + code + " " + reason + "\r\n"
                + "Server: FatihKalem\r\n"
                + "Date: " + httpDate() + "\r\n"
                + "Connection: close\r\n"
                + "Content-Type: text/html;charset=utf-8\r\n"
                + "Content-Length: " + data.length + "\r\n\r\n";
        out.write(head.getBytes("ISO-8859-1"));
        out.write(data);
        out.flush();
    }

    private void handle(Socket s) {
        try {
            s.setSoTimeout(30000);
            InputStream in = s.getInputStream();
            OutputStream out = new BufferedOutputStream(s.getOutputStream(), 65536);
            String req = readLine(in);
            if (req == null) return;
            // başlıkları atla
            String line;
            int count = 0;
            while ((line = readLine(in)) != null && !line.isEmpty()) {
                if (++count > 100) break;
            }
            String[] parts = req.split(" ");
            if (parts.length < 2) {
                sendError(out, 400, "Bad request");
                return;
            }
            if (!"GET".equals(parts[0])) {
                sendError(out, 501, "Unsupported method");
                return;
            }
            String p = parts[1];
            int k = 0;
            while (k < p.length() && p.charAt(k) == '/') k++;
            String want = Share.unquote(p.substring(k));
            if (!(want.equals(name) || want.isEmpty())) {
                sendError(out, 404, "Not Found");
                return;
            }
            FileInputStream fin;
            long len;
            try {
                fin = new FileInputStream(path);
                len = fin.getChannel().size();
            } catch (IOException e) {
                sendError(out, 404, "Not Found");
                return;
            }
            try {
                String ctype = name.toLowerCase(Locale.ROOT).endsWith(".pdf")
                        ? "application/pdf" : "application/octet-stream";
                String head = "HTTP/1.0 200 OK\r\n"
                        + "Server: FatihKalem\r\n"
                        + "Date: " + httpDate() + "\r\n"
                        + "Content-Type: " + ctype + "\r\n"
                        + "Content-Length: " + len + "\r\n"
                        + "Content-Disposition: attachment; filename*=UTF-8''"
                        + Share.quote(name) + "\r\n\r\n";
                out.write(head.getBytes("ISO-8859-1"));
                byte[] buf = new byte[65536];
                long left = len;
                int n;
                while (left > 0 && (n = fin.read(buf, 0, (int) Math.min(buf.length, left))) > 0) {
                    out.write(buf, 0, n);
                    left -= n;
                }
                out.flush();
            } finally {
                fin.close();
            }
        } catch (IOException e) {
            // istemci koptu
        } finally {
            try {
                s.close();
            } catch (IOException e) {
                // önemli değil
            }
        }
    }
}
