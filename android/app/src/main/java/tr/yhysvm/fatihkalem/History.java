package tr.yhysvm.fatihkalem;

import java.util.ArrayList;

/** Geri al / yinele geçmişi: değiştirilemez sahne anlık görüntüleri. */
public final class History {
    /** Geçerli sahne; yalnızca okunur (değiştirmek için commit/setWithoutHistory). */
    public Scene scene = new Scene();
    public int limit;
    private final ArrayList<Scene> undo = new ArrayList<Scene>();
    private final ArrayList<Scene> redo = new ArrayList<Scene>();

    public History() {
        this(500);
    }

    public History(int limit) {
        this.limit = limit;
    }

    public void commit(Scene newScene) {
        if (newScene == scene) return;
        undo.add(scene);
        if (undo.size() > limit) undo.remove(0);
        redo.clear();
        scene = newScene;
    }

    /** Geçici durumlar (ör. canlı önizleme) için. */
    public void setWithoutHistory(Scene newScene) {
        scene = newScene;
    }

    /** Son commit'i iz bırakmadan geri sar (yinele yığınına eklemez). */
    public boolean rollback() {
        if (undo.isEmpty()) return false;
        scene = undo.remove(undo.size() - 1);
        return true;
    }

    public boolean canUndo() {
        return !undo.isEmpty();
    }

    public boolean canRedo() {
        return !redo.isEmpty();
    }

    public boolean undo() {
        if (undo.isEmpty()) return false;
        redo.add(scene);
        scene = undo.remove(undo.size() - 1);
        return true;
    }

    public boolean redo() {
        if (redo.isEmpty()) return false;
        undo.add(scene);
        scene = redo.remove(redo.size() - 1);
        return true;
    }

    public void reset() {
        scene = new Scene();
        undo.clear();
        redo.clear();
    }
}
