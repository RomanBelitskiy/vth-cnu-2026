package ua.cdu.edu.fotius.fspm.valorant.analytics.domain.model;

import ua.cdu.edu.fotius.fspm.valorant.analytics.domain.exception.DomainException;

/**
 * Результат розрахунку рейтингу від rank-calculator-service (Value Object).
 */
public record RatingChange(int deltaRR, String tierStatus) {

    public RatingChange {
        if (tierStatus == null || tierStatus.isBlank()) {
            throw new DomainException("INVALID_RATING", "tierStatus is required");
        }
    }
}
