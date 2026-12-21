package ua.cdu.edu.fotius.fspm.valorant.analytics.application;

import io.micronaut.http.client.exceptions.HttpClientResponseException;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ua.cdu.edu.fotius.fspm.valorant.analytics.domain.model.Match;
import ua.cdu.edu.fotius.fspm.valorant.analytics.domain.model.MatchSummary;
import ua.cdu.edu.fotius.fspm.valorant.analytics.domain.model.PlayerStats;
import ua.cdu.edu.fotius.fspm.valorant.analytics.domain.model.RatingChange;
import ua.cdu.edu.fotius.fspm.valorant.analytics.domain.repository.MatchRepository;
import ua.cdu.edu.fotius.fspm.valorant.analytics.infrastructure.client.RankCalculatorClient;
import ua.cdu.edu.fotius.fspm.valorant.analytics.infrastructure.client.RosterServiceClient;

import java.util.List;

import static ua.cdu.edu.fotius.fspm.valorant.analytics.application.MatchSubmissionException.Reason.*;

/**
 * Сценарій прийому результату матчу (за аналогією з RosterApplicationService).
 * Порядок: перевірка ростеру -> розрахунок рейтингу -> архівація ростеру -> збереження матчу,
 * а якщо збереження впало, ростер повертається з архіву (компенсація).
 */
@Singleton
public class MatchApplicationService {

    private static final Logger log = LoggerFactory.getLogger(MatchApplicationService.class);

    private final MatchRepository matchRepository;
    private final RankCalculatorClient rankClient;
    private final RosterServiceClient rosterClient;

    @Inject
    public MatchApplicationService(MatchRepository matchRepository,
                                   RankCalculatorClient rankClient,
                                   RosterServiceClient rosterClient) {
        this.matchRepository = matchRepository;
        this.rankClient = rankClient;
        this.rosterClient = rosterClient;
    }

    public Match submitMatch(SubmitMatchCommand cmd, String bearerToken) {
        // статистику валідуємо до будь-яких мережевих викликів
        PlayerStats stats = new PlayerStats(cmd.playerId(), cmd.kills(), cmd.deaths(), cmd.assists(), cmd.combatScore());

        ensureRosterIsLocked(cmd.rosterId(), bearerToken);

        var rankRes = rankClient.calculateRating(new RankCalculatorClient.RankCalculationRequest(
            cmd.isWin(), cmd.roundMargin(), cmd.kills(), cmd.deaths(), cmd.assists(), cmd.combatScore(), cmd.isAfk()
        ));
        RatingChange rating = new RatingChange(rankRes.deltaRR(), rankRes.tierStatus());
        log.info("submitMatch - rank calc: deltaRR={}, tierStatus={}", rating.deltaRR(), rating.tierStatus());

        Match match = Match.record(cmd.rosterId(), cmd.mapName(), cmd.isWin(), cmd.roundMargin(), stats, rating);

        // архівуємо ДО запису в БД: якщо архівація не вдалась, матч не зберігається
        archiveRoster(cmd.rosterId(), bearerToken);

        try {
            matchRepository.save(match);
        } catch (Exception e) {
            compensate(cmd.rosterId(), bearerToken);
            throw new MatchSubmissionException(PERSISTENCE_FAILED, "Failed to persist match: " + e.getMessage(), e);
        }

        log.info("submitMatch - match recorded: matchId={}", match.getId());
        return match;
    }

    public List<MatchSummary> getHistory(String playerId) {
        return matchRepository.findHistoryByPlayer(playerId);
    }

    private void ensureRosterIsLocked(String rosterId, String bearerToken) {
        RosterServiceClient.RosterResponse roster;
        try {
            roster = rosterClient.getRoster(rosterId, bearerToken);
        } catch (HttpClientResponseException e) {
            if (e.getStatus().getCode() == 404) {
                throw new MatchSubmissionException(ROSTER_NOT_READY, "Roster not found for roster " + rosterId);
            }
            throw new MatchSubmissionException(ROSTER_NOT_READY,
                "Could not verify roster status for roster " + rosterId + ": " + e.getMessage(), e);
        } catch (Exception e) {
            throw new MatchSubmissionException(ROSTER_NOT_READY,
                "Could not verify roster status for roster " + rosterId + ": " + e.getMessage(), e);
        }

        if ("ARCHIVED".equals(roster.status())) {
            log.warn("submitMatch - roster {} is ARCHIVED (already submitted)", rosterId);
            throw new MatchSubmissionException(ALREADY_SUBMITTED, "Match already submitted for roster " + rosterId);
        }
        if (!"LOCKED".equals(roster.status())) {
            log.warn("submitMatch - roster {} is {} (not LOCKED)", rosterId, roster.status());
            throw new MatchSubmissionException(ROSTER_NOT_READY,
                "Roster must be LOCKED before match submission (current status: " + roster.status() + ")");
        }
    }

    private void archiveRoster(String rosterId, String bearerToken) {
        try {
            rosterClient.archiveRoster(rosterId, bearerToken);
            log.info("submitMatch - roster {} archived", rosterId);
        } catch (HttpClientResponseException e) {
            if (e.getStatus().getCode() == 409) {
                throw new MatchSubmissionException(ALREADY_SUBMITTED, "Match already submitted for roster " + rosterId);
            }
            throw new MatchSubmissionException(ARCHIVE_FAILED,
                "Failed to archive roster " + rosterId + ": " + e.getMessage(), e);
        } catch (Exception e) {
            throw new MatchSubmissionException(ARCHIVE_FAILED,
                "Failed to archive roster " + rosterId + ": " + e.getMessage(), e);
        }
    }

    private void compensate(String rosterId, String bearerToken) {
        try {
            rosterClient.unarchiveRoster(rosterId, bearerToken);
            log.info("submitMatch - compensated: roster {} unarchived", rosterId);
        } catch (Exception e) {
            log.warn("submitMatch - compensation failed for roster {}: {}", rosterId, e.getMessage());
        }
    }
}
