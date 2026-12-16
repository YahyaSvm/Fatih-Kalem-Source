package tr.yhysvm.fatihkalem;

import java.util.ArrayList;
import java.util.List;

/** Çok sayfalı tahta: her sayfanın kendi geri al / yinele geçmişi vardır. */
public final class Book {
    public static final int MAX_PAGES = 99;

    public List<History> pages = new ArrayList<History>();
    public int index = 0;
    public String autosaveName = null;   // bu dersin otomatik kayıt dosyası

    public Book() {
        pages.add(new History());
    }

    public History current() {
        return pages.get(index);
    }

    /** Python: len(book) */
    public int size() {
        return pages.size();
    }

    public boolean newPage() {
        if (pages.size() >= MAX_PAGES) return false;
        pages.add(index + 1, new History());
        index += 1;
        return true;
    }

    public boolean go(int i) {
        if (i >= 0 && i < pages.size() && i != index) {
            index = i;
            return true;
        }
        return false;
    }

    public void deletePage() {
        if (pages.size() == 1) {
            pages.get(0).reset();
            return;
        }
        pages.remove(index);
        index = Math.min(index, pages.size() - 1);
    }

    public boolean isEmpty() {
        for (History h : pages) if (!h.scene.isEmpty()) return false;
        return true;
    }

    public void reset() {
        pages = new ArrayList<History>();
        pages.add(new History());
        index = 0;
    }
}
