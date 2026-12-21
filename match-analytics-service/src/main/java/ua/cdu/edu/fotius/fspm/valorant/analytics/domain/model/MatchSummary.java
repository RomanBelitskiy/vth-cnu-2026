package ua.cdu.edu.fotius.fspm.valorant.analytics.domain.model;

/**
 * Рядок історії матчів гравця (модель для читання).
 */
public record MatchSummary(String matchId, String mapName, String result, int deltaRR, String tierStatus) {
}
