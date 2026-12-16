package tr.yhysvm.fatihkalem;

/** Nokta: x, y ve basınç (p, verilmezse 1). Değiştirilemez; çizgiler arasında paylaşılır. */
public final class Pt {
    public final float x, y, p;

    public Pt(float x, float y) {
        this(x, y, 1f);
    }

    public Pt(float x, float y, float p) {
        this.x = x;
        this.y = y;
        this.p = p;
    }

    public Pt(double x, double y) {
        this((float) x, (float) y, 1f);
    }

    public Pt(double x, double y, double p) {
        this((float) x, (float) y, (float) p);
    }

    /** Aynı konum, farklı basınç. */
    public Pt withP(float np) {
        return new Pt(x, y, np);
    }

    @Override
    public boolean equals(Object o) {
        if (!(o instanceof Pt)) return false;
        Pt q = (Pt) o;
        return x == q.x && y == q.y && p == q.p;
    }

    @Override
    public int hashCode() {
        return (Float.floatToIntBits(x) * 31 + Float.floatToIntBits(y)) * 31 + Float.floatToIntBits(p);
    }

    @Override
    public String toString() {
        return "(" + x + ", " + y + ", " + p + ")";
    }
}
