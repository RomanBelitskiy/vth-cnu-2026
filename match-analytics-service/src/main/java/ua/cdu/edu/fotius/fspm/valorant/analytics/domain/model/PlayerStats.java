package ua.cdu.edu.fotius.fspm.valorant.analytics.domain.model;

import ua.cdu.edu.fotius.fspm.valorant.analytics.domain.exception.DomainException;

/**
 * Статистика одного гравця за матч (Value Object).
 */
public record PlayerStats(String playerId, int kills, int deaths, int assists, int combatScore) {

    public PlayerStats {
        if (playerId == null || playerId.isBlank()) {
            throw new DomainException("INVALID_PLAYER", "playerId is required");
        }
        if (kills < 0 || deaths < 0 || assists < 0) {
            throw new DomainException("INVALID_STATS", "kills, deaths and assists cannot be negative");
        }
        if (combatScore < 0) {
            throw new DomainException("INVALID_STATS", "combatScore cannot be negative");
        }
        playerId = playerId.trim();
    }
}
