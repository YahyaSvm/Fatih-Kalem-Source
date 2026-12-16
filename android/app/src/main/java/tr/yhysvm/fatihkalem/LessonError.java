package tr.yhysvm.fatihkalem;

/** Ders dosyası bozuk ya da desteklenmiyor (Python: LessonError(ValueError)). */
public class LessonError extends Exception {
    public LessonError(String message) {
        super(message);
    }

    public LessonError(String message, Throwable cause) {
        super(message, cause);
    }
}
