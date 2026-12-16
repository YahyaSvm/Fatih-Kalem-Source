package tr.yhysvm.fatihkalem;

/** Ekrana yerleştirilmiş görsel (kütüphane öğesi). */
public final class LibraryItem {
    public String path;
    public float x;          // sol üst köşe (döndürmeden önce)
    public float y;
    public float width;
    public float height;
    public float angle;      // derece, merkez etrafında

    public LibraryItem(String path, float x, float y, float width, float height) {
        this(path, x, y, width, height, 0f);
    }

    public LibraryItem(String path, float x, float y, float width, float height, float angle) {
        this.path = path;
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
        this.angle = angle;
    }

    public LibraryItem copy() {
        return new LibraryItem(path, x, y, width, height, angle);
    }

    public boolean sameGeometry(LibraryItem o) {
        return (path == null ? o.path == null : path.equals(o.path)) && x == o.x && y == o.y
                && width == o.width && height == o.height && angle == o.angle;
    }

    /** (cx, cy) */
    public Pt center() {
        return new Pt(x + width / 2f, y + height / 2f);
    }

    public boolean contains(float px, float py) {
        double cx = x + width / 2.0, cy = y + height / 2.0;
        double a = -Math.toRadians(angle);
        double dx = px - cx, dy = py - cy;
        double lx = dx * Math.cos(a) - dy * Math.sin(a);
        double ly = dx * Math.sin(a) + dy * Math.cos(a);
        return Math.abs(lx) <= width / 2.0 && Math.abs(ly) <= height / 2.0;
    }

    /** (x0, y0, x1, y1) */
    public float[] bbox() {
        float cx = x + width / 2f, cy = y + height / 2f;
        float r = (float) (0.5 * Math.hypot(width, height) + 2);
        return new float[]{cx - r, cy - r, cx + r, cy + r};
    }
}
