package ua.cdu.edu.fotius.fspm.valorant.analytics.application;

/**
 * Помилка сценарію прийому матчу. Reason каже, що саме пішло не так,
 * а в HTTP-статус його перекладає контролер.
 */
public class MatchSubmissionException extends RuntimeException {

    public enum Reason {
        /** ростер уже ARCHIVED, матч по ньому вже прийнято */
        ALREADY_SUBMITTED,
        /** ростер не LOCKED, не знайдений або roster-service не відповів */
        ROSTER_NOT_READY,
        /** не вдалося заархівувати ростер */
        ARCHIVE_FAILED,
        /** матч не збережено в analytics_db (ростер повернуто через unarchive) */
        PERSISTENCE_FAILED
    }

    private final Reason reason;

    public MatchSubmissionException(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }

    public MatchSubmissionException(Reason reason, String message, Throwable cause) {
        super(message, cause);
        this.reason = reason;
    }

    public Reason getReason() {
        return reason;
    }
}
