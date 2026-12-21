package ua.cdu.edu.fotius.fspm.valorant.analytics.domain.model;

import ua.cdu.edu.fotius.fspm.valorant.analytics.domain.exception.DomainException;

import java.util.Objects;
import java.util.UUID;

/**
 * Зіграний матч: результат, статистика гравця і зміна рейтингу.
 * Чистий Java-клас без анотацій БД чи HTTP.
 */
public class Match {

    private final String id;
    private final String rosterId;
    private final String mapName;
    private final MatchResult result;
    private final int roundMargin;
    private final PlayerStats playerStats;
    private final RatingChange ratingChange;

    private Match(String id, String rosterId, String mapName, MatchResult result, int roundMargin,
                  PlayerStats playerStats, RatingChange ratingChange) {
        if (rosterId == null || rosterId.isBlank()) {
            throw new DomainException("INVALID_ROSTER", "rosterId is required");
        }
        if (mapName == null || mapName.isBlank()) {
            throw new DomainException("INVALID_MAP_NAME", "mapName is required");
        }
        if (roundMargin < 0) {
            throw new DomainException("INVALID_ROUND_MARGIN", "roundMargin cannot be negative");
        }
        this.id = Objects.requireNonNull(id);
        this.rosterId = rosterId.trim();
        this.mapName = mapName.trim();
        this.result = Objects.requireNonNull(result);
        this.roundMargin = roundMargin;
        this.playerStats = Objects.requireNonNull(playerStats);
        this.ratingChange = Objects.requireNonNull(ratingChange);
    }

    /**
     * Фіксує новий матч після того, як rank-calculator порахував зміну рейтингу.
     */
    public static Match record(String rosterId, String mapName, boolean isWin, int roundMargin,
                               PlayerStats playerStats, RatingChange ratingChange) {
        return new Match(UUID.randomUUID().toString(), rosterId, mapName, MatchResult.of(isWin),
            roundMargin, playerStats, ratingChange);
    }

    public String getId() { return id; }
    public String getRosterId() { return rosterId; }
    public String getMapName() { return mapName; }
    public MatchResult getResult() { return result; }
    public int getRoundMargin() { return roundMargin; }
    public PlayerStats getPlayerStats() { return playerStats; }
    public RatingChange getRatingChange() { return ratingChange; }
}
