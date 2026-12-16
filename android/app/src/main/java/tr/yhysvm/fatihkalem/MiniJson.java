package tr.yhysvm.fatihkalem;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Küçük JSON okuyucu/yazıcı (Python json modülü karşılığı).
 *
 * org.json JVM birim testlerinde çalışmadığı için ayarlar, sürüm denetimi ve
 * sayfa damgası bunu kullanır. Okuma sonucu: Map (LinkedHashMap), List,
 * String, Long (tam sayı), Double (ondalık), Boolean ya da null.
 * Python gibi NaN / Infinity / -Infinity da kabul edilir.
 */
final class MiniJson {
    private final String s;
    private int i;
    private int depth;

    private MiniJson(String s) {
        this.s = s;
    }

    /** Metni çözer; bozuksa IllegalArgumentException. */
    static Object parse(String text) {
        MiniJson p = new MiniJson(text);
        p.ws();
        Object v = p.value();
        p.ws();
        if (p.i != p.s.length()) throw p.err("fazla veri");
        return v;
    }

    private IllegalArgumentException err(String why) {
        return new IllegalArgumentException("JSON: " + why + " (" + i + ")");
    }

    private void ws() {
        while (i < s.length()) {
            char c = s.charAt(i);
            if (c == ' ' || c == '\t' || c == '\n' || c == '\r') i++;
            else break;
        }
    }

    private Object value() {
        if (i >= s.length()) throw err("beklenmeyen son");
        char c = s.charAt(i);
        switch (c) {
            case '{': return object();
            case '[': return array();
            case '"': return string();
            case 't': word("true"); return Boolean.TRUE;
            case 'f': word("false"); return Boolean.FALSE;
            case 'n': word("null"); return null;
            case 'N': word("NaN"); return Double.NaN;
            case 'I': word("Infinity"); return Double.POSITIVE_INFINITY;
            default:
                if (c == '-' && s.startsWith("-Infinity", i)) {
                    i += 9;
                    return Double.NEGATIVE_INFINITY;
                }
                return number();
        }
    }

    private void word(String w) {
        if (!s.startsWith(w, i)) throw err("geçersiz sözcük");
        i += w.length();
    }

    private Map<String, Object> object() {
        if (++depth > 500) throw err("çok derin");
        i++;
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        ws();
        if (i < s.length() && s.charAt(i) == '}') {
            i++;
            depth--;
            return m;
        }
        while (true) {
            ws();
            if (i >= s.length() || s.charAt(i) != '"') throw err("anahtar bekleniyor");
            String k = string();
            ws();
            if (i >= s.length() || s.charAt(i) != ':') throw err("':' bekleniyor");
            i++;
            ws();
            m.put(k, value());
            ws();
            if (i >= s.length()) throw err("beklenmeyen son");
            char c = s.charAt(i++);
            if (c == '}') break;
            if (c != ',') throw err("',' bekleniyor");
        }
        depth--;
        return m;
    }

    private List<Object> array() {
        if (++depth > 500) throw err("çok derin");
        i++;
        List<Object> l = new ArrayList<Object>();
        ws();
        if (i < s.length() && s.charAt(i) == ']') {
            i++;
            depth--;
            return l;
        }
        while (true) {
            ws();
            l.add(value());
            ws();
            if (i >= s.length()) throw err("beklenmeyen son");
            char c = s.charAt(i++);
            if (c == ']') break;
            if (c != ',') throw err("',' bekleniyor");
        }
        depth--;
        return l;
    }

    private String string() {
        i++;
        StringBuilder b = new StringBuilder();
        while (true) {
            if (i >= s.length()) throw err("kapanmamış metin");
            char c = s.charAt(i++);
            if (c == '"') break;
            if (c == '\\') {
                if (i >= s.length()) throw err("kapanmamış metin");
                char e = s.charAt(i++);
                switch (e) {
                    case '"': b.append('"'); break;
                    case '\\': b.append('\\'); break;
                    case '/': b.append('/'); break;
                    case 'b': b.append('\b'); break;
                    case 'f': b.append('\f'); break;
                    case 'n': b.append('\n'); break;
                    case 'r': b.append('\r'); break;
                    case 't': b.append('\t'); break;
                    case 'u':
                        if (i + 4 > s.length()) throw err("geçersiz \\u");
                        try {
                            b.append((char) Integer.parseInt(s.substring(i, i + 4), 16));
                        } catch (NumberFormatException ex) {
                            throw err("geçersiz \\u");
                        }
                        i += 4;
                        break;
                    default: throw err("geçersiz kaçış");
                }
            } else if (c < 0x20) {
                throw err("denetim karakteri");
            } else {
                b.append(c);
            }
        }
        return b.toString();
    }

    private Object number() {
        int st = i;
        if (i < s.length() && s.charAt(i) == '-') i++;
        int digits = i;
        while (i < s.length() && Character.isDigit(s.charAt(i)) && s.charAt(i) < 128) i++;
        if (i == digits) throw err("geçersiz değer");
        boolean real = false;
        if (i < s.length() && s.charAt(i) == '.') {
            real = true;
            i++;
            int f = i;
            while (i < s.length() && s.charAt(i) >= '0' && s.charAt(i) <= '9') i++;
            if (i == f) throw err("geçersiz sayı");
        }
        if (i < s.length() && (s.charAt(i) == 'e' || s.charAt(i) == 'E')) {
            real = true;
            i++;
            if (i < s.length() && (s.charAt(i) == '+' || s.charAt(i) == '-')) i++;
            int f = i;
            while (i < s.length() && s.charAt(i) >= '0' && s.charAt(i) <= '9') i++;
            if (i == f) throw err("geçersiz sayı");
        }
        String t = s.substring(st, i);
        if (!real) {
            try {
                return Long.parseLong(t);
            } catch (NumberFormatException ex) {
                return Double.parseDouble(t);   // çok büyük tam sayı
            }
        }
        return Double.parseDouble(t);
    }

    // ---------------------------------------------------------------- yazma

    /** indent < 0: tek satır; aksi halde Python json.dump(indent=n) biçimi. */
    static String write(Object v, int indent) {
        StringBuilder b = new StringBuilder();
        write(b, v, indent, 0);
        return b.toString();
    }

    private static void nl(StringBuilder b, int indent, int level) {
        if (indent < 0) return;
        b.append('\n');
        for (int k = 0; k < indent * level; k++) b.append(' ');
    }

    @SuppressWarnings("unchecked")
    private static void write(StringBuilder b, Object v, int indent, int level) {
        if (v == null) {
            b.append("null");
        } else if (v instanceof Boolean) {
            b.append(((Boolean) v) ? "true" : "false");
        } else if (v instanceof Double || v instanceof Float) {
            double d = ((Number) v).doubleValue();
            if (Double.isNaN(d)) b.append("NaN");
            else if (Double.isInfinite(d)) b.append(d > 0 ? "Infinity" : "-Infinity");
            else b.append(Double.toString(d));
        } else if (v instanceof Number) {
            b.append(((Number) v).longValue());
        } else if (v instanceof String) {
            quote(b, (String) v);
        } else if (v instanceof Map) {
            Map<Object, Object> m = (Map<Object, Object>) v;
            if (m.isEmpty()) {
                b.append("{}");
                return;
            }
            b.append('{');
            Iterator<Map.Entry<Object, Object>> it = m.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<Object, Object> e = it.next();
                nl(b, indent, level + 1);
                quote(b, String.valueOf(e.getKey()));
                b.append(": ");
                write(b, e.getValue(), indent, level + 1);
                if (it.hasNext()) b.append(indent < 0 ? ", " : ",");
            }
            nl(b, indent, level);
            b.append('}');
        } else if (v instanceof List) {
            List<Object> l = (List<Object>) v;
            if (l.isEmpty()) {
                b.append("[]");
                return;
            }
            b.append('[');
            for (int k = 0; k < l.size(); k++) {
                nl(b, indent, level + 1);
                write(b, l.get(k), indent, level + 1);
                if (k < l.size() - 1) b.append(indent < 0 ? ", " : ",");
            }
            nl(b, indent, level);
            b.append(']');
        } else {
            quote(b, v.toString());
        }
    }

    private static void quote(StringBuilder b, String t) {
        b.append('"');
        for (int k = 0; k < t.length(); k++) {
            char c = t.charAt(k);
            switch (c) {
                case '"': b.append("\\\""); break;
                case '\\': b.append("\\\\"); break;
                case '\n': b.append("\\n"); break;
                case '\r': b.append("\\r"); break;
                case '\t': b.append("\\t"); break;
                case '\b': b.append("\\b"); break;
                case '\f': b.append("\\f"); break;
                default:
                    if (c < 0x20) b.append(String.format("\\u%04x", (int) c));
                    else b.append(c);
            }
        }
        b.append('"');
    }
}
