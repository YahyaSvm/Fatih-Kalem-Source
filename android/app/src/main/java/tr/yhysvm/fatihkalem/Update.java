package tr.yhysvm.fatihkalem;

import android.os.Build;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.Socket;
import java.net.URL;
import java.security.GeneralSecurityException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

/** GitHub'daki son sürümü denetler (günde en fazla bir kez, arka planda), update.py. */
public final class Update {
    private Update() {
    }

    // fatihkalem/__init__.py ile aynı
    public static final String APP_NAME = "Fatih Kalem";
    public static final String VERSION = BuildConfig.VERSION_NAME;  // linux/fatihkalem/__init__.py
    public static final String PORT_AUTHOR = "YhySvm";
    public static final String AUTHOR_NAME = "Yahya Eren Sevim";
    public static final String GITHUB_URL = "https://github.com/YahyaSvm/Fatih-Kalem-Source";
    public static final String GITHUB_PROFILE = "https://github.com/YahyaSvm";

    public static final String API = GITHUB_URL.replace("https://github.com/",
            "https://api.github.com/repos/") + "/releases/latest";

    /** Yeni sürüm bulununca arka iş parçacığından çağrılır. */
    public interface Listener {
        void onNew(String tag, String url);
    }

    /** "v2.1.0" -> {2, 1, 0}. */
    public static int[] parseVersion(String text) {
        text = text.trim();
        int k = 0;
        while (k < text.length() && (text.charAt(k) == 'v' || text.charAt(k) == 'V')) k++;
        text = text.substring(k);
        List<Integer> parts = new ArrayList<Integer>();
        for (String p : text.split("\\.", -1)) {
            StringBuilder num = new StringBuilder();
            for (int i = 0; i < p.length(); i++) {
                char ch = p.charAt(i);
                if (ch >= '0' && ch <= '9') num.append(ch);
            }
            int v = 0;
            if (num.length() > 0) {
                try {
                    v = Integer.parseInt(num.toString());
                } catch (NumberFormatException e) {
                    v = Integer.MAX_VALUE;
                }
            }
            parts.add(v);
        }
        while (parts.size() < 3) parts.add(0);
        return new int[]{parts.get(0), parts.get(1), parts.get(2)};
    }

    public static boolean isNewer(String remote, String local) {
        int[] a = parseVersion(remote), b = parseVersion(local);
        for (int i = 0; i < 3; i++) {
            if (a[i] != b[i]) return a[i] > b[i];
        }
        return false;
    }

    public static boolean isNewer(String remote) {
        return isNewer(remote, VERSION);
    }

    /** {sürüm etiketi, sayfa adresi}; ağ hatasında IOException. Ana iş parçacığında çağırmayın. */
    public static String[] fetchLatest(int timeoutMs) throws IOException {
        HttpURLConnection con = (HttpURLConnection) new URL(API).openConnection();
        try {
            if (con instanceof HttpsURLConnection) enableTls12((HttpsURLConnection) con);
            con.setConnectTimeout(timeoutMs);
            con.setReadTimeout(timeoutMs);
            con.setRequestProperty("Accept", "application/vnd.github+json");
            con.setRequestProperty("User-Agent", "FatihKalem/" + VERSION);
            int code = con.getResponseCode();
            if (code != 200) throw new IOException("HTTP " + code);
            InputStream in = con.getInputStream();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            try {
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) {
                    out.write(buf, 0, n);
                    if (out.size() > 4 * 1024 * 1024) throw new IOException("yanıt çok büyük");
                }
            } finally {
                in.close();
            }
            return parseRelease(new String(out.toByteArray(), "UTF-8"));
        } finally {
            con.disconnect();
        }
    }

    /** GitHub yanıtından {tag_name, html_url}. */
    @SuppressWarnings("unchecked")
    static String[] parseRelease(String json) throws IOException {
        Object data;
        try {
            data = MiniJson.parse(json);
        } catch (RuntimeException e) {
            throw new IOException("geçersiz yanıt");
        }
        if (!(data instanceof Map)) throw new IOException("geçersiz yanıt");
        Map<String, Object> m = (Map<String, Object>) data;
        Object tag = m.containsKey("tag_name") ? m.get("tag_name") : "";
        Object url = m.containsKey("html_url") ? m.get("html_url") : GITHUB_URL + "/releases";
        return new String[]{tag == null ? "" : tag.toString(), url == null ? "" : url.toString()};
    }

    /** Yeni sürüm varsa listener.onNew(sürüm, adres) arka iş parçacığından çağrılır. */
    public static void checkAsync(final Settings settings, final Listener listener) {
        if (!settings.getBool("CheckUpdates")) return;
        final double now = System.currentTimeMillis() / 1000.0;
        if (now - settings.getDouble("LastUpdateCheck") < 20 * 3600) return;
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                String[] r;
                try {
                    r = fetchLatest(6000);
                } catch (Throwable e) {
                    return;
                }
                settings.set("LastUpdateCheck", now);
                settings.save();
                String tag = r[0];
                if (!tag.isEmpty() && isNewer(tag) && !tag.equals(settings.getString("DismissedVersion"))) {
                    listener.onNew(tag, r[1]);
                }
            }
        }, "FatihKalem-guncelleme");
        t.setDaemon(true);
        t.start();
    }

    // Android 4.1-4.4: TLS 1.2 vardır ama varsayılan olarak kapalıdır (GitHub ister).
    private static void enableTls12(HttpsURLConnection con) {
        if (Build.VERSION.SDK_INT < 16 || Build.VERSION.SDK_INT >= 20) return;
        try {
            SSLContext ctx = SSLContext.getInstance("TLSv1.2");
            ctx.init(null, null, null);
            con.setSSLSocketFactory(new Tls12Factory(ctx.getSocketFactory()));
        } catch (GeneralSecurityException e) {
            // desteklenmiyor: varsayılanla dene
        }
    }

    private static final class Tls12Factory extends SSLSocketFactory {
        private final SSLSocketFactory base;

        Tls12Factory(SSLSocketFactory base) {
            this.base = base;
        }

        private Socket fix(Socket s) {
            if (s instanceof SSLSocket) {
                SSLSocket ss = (SSLSocket) s;
                List<String> want = new ArrayList<String>();
                List<String> sup = Arrays.asList(ss.getSupportedProtocols());
                for (String p : new String[]{"TLSv1.2", "TLSv1.1", "TLSv1"}) {
                    if (sup.contains(p)) want.add(p);
                }
                if (!want.isEmpty()) ss.setEnabledProtocols(want.toArray(new String[0]));
            }
            return s;
        }

        @Override
        public String[] getDefaultCipherSuites() {
            return base.getDefaultCipherSuites();
        }

        @Override
        public String[] getSupportedCipherSuites() {
            return base.getSupportedCipherSuites();
        }

        @Override
        public Socket createSocket(Socket s, String host, int port, boolean autoClose) throws IOException {
            return fix(base.createSocket(s, host, port, autoClose));
        }

        @Override
        public Socket createSocket(String host, int port) throws IOException {
            return fix(base.createSocket(host, port));
        }

        @Override
        public Socket createSocket(String host, int port, InetAddress localHost, int localPort)
                throws IOException {
            return fix(base.createSocket(host, port, localHost, localPort));
        }

        @Override
        public Socket createSocket(InetAddress host, int port) throws IOException {
            return fix(base.createSocket(host, port));
        }

        @Override
        public Socket createSocket(InetAddress address, int port, InetAddress localAddress,
                                   int localPort) throws IOException {
            return fix(base.createSocket(address, port, localAddress, localPort));
        }
    }
}
