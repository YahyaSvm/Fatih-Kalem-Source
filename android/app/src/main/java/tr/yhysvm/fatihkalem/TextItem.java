package tr.yhysvm.fatihkalem;

/** Ekrana yazılmış metin (değiştirilemez). */
public final class TextItem {
    public final String text;
    public final float x;        // sol üst köşe
    public final float y;
    public final float size;     // punto (px)
    public final int color;      // ARGB

    public TextItem(String text, float x, float y, float size, int color) {
        this.text = text;
        this.x = x;
        this.y = y;
        this.size = size;
        this.color = color;
    }

    public TextItem moved(float dx, float dy) {
        return new TextItem(text, x + dx, y + dy, size, color);
    }

    /** origin null ise yalnızca kaydırma. */
    public TextItem moved(float dx, float dy, float scale, Pt origin) {
        if (origin == null) return moved(dx, dy);
        float ox = origin.x, oy = origin.y;
        return new TextItem(text, ox + (x - ox) * scale + dx, oy + (y - oy) * scale + dy,
                size * scale, color);
    }

    /**
     * Yaklaşık kutu: gerçek ölçü Render.textBbox ile hesaplanır, burada
     * seçim/silgi için kaba bir sınır yeterli.
     */
    public float[] bbox() {
        String[] lines = text.split("\n", -1);
        int longest = 0;
        for (String l : lines) longest = Math.max(longest, l.length());
        float w = longest * size * 0.6f + 4;
        float h = lines.length * size * 1.3f + 4;
        return new float[]{x, y, x + w, y + h};
    }
}
