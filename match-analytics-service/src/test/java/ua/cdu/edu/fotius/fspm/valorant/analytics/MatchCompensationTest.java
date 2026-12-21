package ua.cdu.edu.fotius.fspm.valorant.analytics;

import io.micronaut.http.HttpRequest;
import io.micronaut.http.HttpStatus;
import io.micronaut.http.client.HttpClient;
import io.micronaut.http.client.annotation.Client;
import io.micronaut.http.client.exceptions.HttpClientResponseException;
import io.micronaut.test.annotation.MockBean;
import io.micronaut.test.extensions.junit5.annotation.MicronautTest;
import jakarta.inject.Inject;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import ua.cdu.edu.fotius.fspm.valorant.analytics.domain.repository.MatchRepository;
import ua.cdu.edu.fotius.fspm.valorant.analytics.infrastructure.client.RankCalculatorClient;
import ua.cdu.edu.fotius.fspm.valorant.analytics.infrastructure.client.RosterServiceClient;
import ua.cdu.edu.fotius.fspm.valorant.analytics.infrastructure.rest.MatchController;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;

@MicronautTest
class MatchCompensationTest {

    @Inject @Client("/") HttpClient client;
    @Inject RankCalculatorClient rankCalculatorClient;
    @Inject RosterServiceClient rosterServiceClient;
    @Inject MatchRepository matchRepository;

    @MockBean(RankCalculatorClient.class)
    RankCalculatorClient rank() { return Mockito.mock(RankCalculatorClient.class); }

    @MockBean(RosterServiceClient.class)
    RosterServiceClient roster() { return Mockito.mock(RosterServiceClient.class); }

    @MockBean(MatchRepository.class)
    MatchRepository repo() { return Mockito.mock(MatchRepository.class); }

    private HttpRequest<?> submit(int kills) {
        var payload = new MatchController.MatchSubmissionRequest("r-101", "p-001", "Ascent", true, 5, kills, 12, 5, 310, false);
        return HttpRequest.POST("/api/v1/matches/submit", payload)
            .header("Authorization", "Bearer jwt-token-for-ProGamer#EUW");
    }

    @Test
    @DisplayName("GIVEN DB write fails WHEN match submitted THEN roster is unarchived and 500 returned")
    void dbFailureTriggersCompensation() {
        Mockito.when(rosterServiceClient.getRoster(anyString(), anyString()))
            .thenReturn(new RosterServiceClient.RosterResponse("r-101", "p-001", "Ascent", "LOCKED", null, null));
        Mockito.when(rankCalculatorClient.calculateRating(any()))
            .thenReturn(new RankCalculatorClient.RankCalculationResponse(25, "PROMOTED"));
        Mockito.doThrow(new RuntimeException("connection reset")).when(matchRepository).save(any());

        var ex = assertThrows(HttpClientResponseException.class,
            () -> client.toBlocking().exchange(submit(22), String.class));

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, ex.getStatus());
        Mockito.verify(rosterServiceClient).archiveRoster(eq("r-101"), anyString());
        Mockito.verify(rosterServiceClient).unarchiveRoster(eq("r-101"), anyString());
    }

    @Test
    @DisplayName("GIVEN negative kills WHEN match submitted THEN 400 before any call to other services")
    void invalidStatsRejectedByDomain() {
        var ex = assertThrows(HttpClientResponseException.class,
            () -> client.toBlocking().exchange(submit(-3), String.class));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        Mockito.verify(rosterServiceClient, Mockito.never()).getRoster(anyString(), anyString());
    }
}
