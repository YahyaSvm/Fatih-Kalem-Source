package tr.yhysvm.fatihkalem;

import java.io.ByteArrayOutputStream;
import java.io.UnsupportedEncodingException;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.util.Enumeration;
import java.util.Locale;

/**
 * Dersi yerel ağda paylaşma (share.py modül işlevleri).
 *
 * Dosyayı yayınlayan sunucu {@link FileShare} sınıfındadır. İnternete bir
 * şey gönderilmez.
 */
public final class Share {
    private Share() {
    }

    /**
     * Yerel ağdaki IPv4 adresi; yoksa null. Ağ paketi gönderilmez (ana iş
     * parçacığından çağrılabilir). Wi-Fi / Ethernet / erişim noktası
     * arayüzleri mobil veriye tercih edilir.
     */
    public static String localIp() {
        String best = null;
        int bestScore = -1;
        try {
            Enumeration<NetworkInterface> ifs = NetworkInterface.getNetworkInterfaces();
            if (ifs == null) return null;
            while (ifs.hasMoreElements()) {
                NetworkInterface ni = ifs.nextElement();
                try {
                    if (!ni.isUp() || ni.isLoopback()) continue;
                } catch (SocketException e) {
                    continue;
                }
                String name = ni.getName() == null ? "" : ni.getName().toLowerCase(Locale.ROOT);
                Enumeration<InetAddress> addrs = ni.getInetAddresses();
                while (addrs.hasMoreElements()) {
                    InetAddress a = addrs.nextElement();
                    if (!(a instanceof Inet4Address) || a.isLoopbackAddress()) continue;
                    String ip = a.getHostAddress();
                    if (ip == null || ip.startsWith("127.") || ip.startsWith("169.254.")) continue;
                    int score = 0;
                    if (a.isSiteLocalAddress()) score += 1;
                    if (name.startsWith("wlan") || name.startsWith("eth") || name.startsWith("ap")
                            || name.startsWith("swlan") || name.startsWith("en")
                            || name.startsWith("wl")) {
                        score += 2;
                    }
                    if (name.startsWith("rmnet") || name.startsWith("ccmni") || name.startsWith("tun")
                            || name.startsWith("ppp") || name.startsWith("dummy")) {
                        score -= 1;
                    }
                    if (score > bestScore) {
                        bestScore = score;
                        best = ip;
                    }
                }
            }
        } catch (SocketException e) {
            return null;
        } catch (RuntimeException e) {
            return null;
        }
        return best;
    }

    /** urllib.parse.quote(text) karşılığı ('/' korunur, UTF-8). */
    public static String quote(String text) {
        StringBuilder b = new StringBuilder();
        byte[] bytes;
        try {
            bytes = text.getBytes("UTF-8");
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
        for (byte x : bytes) {
            int c = x & 0xFF;
            if ((c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')
                    || c == '_' || c == '.' || c == '-' || c == '~' || c == '/') {
                b.append((char) c);
            } else {
                b.append('%').append(String.format("%02X", c));
            }
        }
        return b.toString();
    }

    /** urllib.parse.unquote(text) karşılığı ('+' boşluk olmaz, UTF-8). */
    public static String unquote(String text) {
        if (text.indexOf('%') < 0) return text;
        StringBuilder out = new StringBuilder();
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        int i = 0;
        while (i < text.length()) {
            char c = text.charAt(i);
            if (c == '%' && i + 2 < text.length() &&isHex(text.charAt(i + 1)) && isHex(text.charAt(i + 2))) {
                buf.write(Integer.parseInt(text.substring(i + 1, i + 3), 16));
                i += 3;
                continue;
            }
            flush(buf, out);
            out.append(c);
            i++;
        }
        flush(buf, out);
        return out.toString();
    }

    private static boolean isHex(char c) {
        return (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F');
    }

    private static void flush(ByteArrayOutputStream buf, StringBuilder out) {
        if (buf.size() == 0) return;
        try {
            out.append(new String(buf.toByteArray(), "UTF-8"));
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
        buf.reset();
    }
}
