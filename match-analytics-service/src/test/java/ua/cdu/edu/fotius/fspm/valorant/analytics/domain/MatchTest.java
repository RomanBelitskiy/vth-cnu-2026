package ua.cdu.edu.fotius.fspm.valorant.analytics.domain;

import org.junit.jupiter.api.Test;
import ua.cdu.edu.fotius.fspm.valorant.analytics.domain.exception.DomainException;
import ua.cdu.edu.fotius.fspm.valorant.analytics.domain.model.Match;
import ua.cdu.edu.fotius.fspm.valorant.analytics.domain.model.MatchResult;
import ua.cdu.edu.fotius.fspm.valorant.analytics.domain.model.PlayerStats;
import ua.cdu.edu.fotius.fspm.valorant.analytics.domain.model.RatingChange;

import static org.junit.jupiter.api.Assertions.*;

class MatchTest {

    private final PlayerStats stats = new PlayerStats("p-001", 22, 12, 5, 310);
    private final RatingChange rating = new RatingChange(25, "PROMOTED");

    @Test
    void recordsWinWithGeneratedId() {
        Match match = Match.record("r-101", "Ascent", true, 5, stats, rating);
        assertNotNull(match.getId());
        assertEquals(MatchResult.WIN, match.getResult());
        assertEquals(25, match.getRatingChange().deltaRR());
    }

    @Test
    void lossIsMappedFromFlag() {
        assertEquals(MatchResult.LOSS, Match.record("r-101", "Ascent", false, 3, stats, rating).getResult());
    }

    @Test
    void rejectsNegativeStats() {
        var ex = assertThrows(DomainException.class, () -> new PlayerStats("p-001", -1, 0, 0, 100));
        assertEquals("INVALID_STATS", ex.getCode());
    }

    @Test
    void rejectsBlankMapAndNegativeMargin() {
        assertThrows(DomainException.class, () -> Match.record("r-101", " ", true, 5, stats, rating));
        assertThrows(DomainException.class, () -> Match.record("r-101", "Ascent", true, -2, stats, rating));
    }

    @Test
    void rejectsMissingRoster() {
        assertThrows(DomainException.class, () -> Match.record(null, "Ascent", true, 5, stats, rating));
    }
}
