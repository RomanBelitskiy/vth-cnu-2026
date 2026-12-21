package ua.cdu.edu.fotius.fspm.valorant.analytics.infrastructure.rest;

import io.micronaut.http.HttpResponse;
import io.micronaut.http.HttpStatus;
import io.micronaut.http.annotation.Controller;
import io.micronaut.http.annotation.Get;
import io.micronaut.scheduling.TaskExecutors;
import io.micronaut.scheduling.annotation.ExecuteOn;
import io.micronaut.serde.annotation.Serdeable;
import jakarta.inject.Inject;
import org.jdbi.v3.core.Jdbi;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * GET /api/v1/health: сервіс живий і має з'єднання з PostgreSQL.
 * Фронтенд смикає цей ендпоінт у prewarmCloudServices(), щоб розбудити Cloud Run і Neon.
 */
@Controller("/api/v1")
public class HealthController {

    private static final Logger log = LoggerFactory.getLogger(HealthController.class);

    @Serdeable public record HealthDto(String status, String service, String database) {}

    private final Jdbi jdbi;

    @Inject
    public HealthController(Jdbi jdbi) {
        this.jdbi = jdbi;
    }

    @ExecuteOn(TaskExecutors.BLOCKING)
    @Get("/health")
    public HttpResponse<HealthDto> health() {
        try {
            jdbi.withHandle(h -> h.createQuery("SELECT 1").mapTo(Integer.class).one());
            return HttpResponse.ok(new HealthDto("UP", "match-analytics-service", "UP"));
        } catch (Exception e) {
            log.warn("GET /health - database is not reachable: {}", e.getMessage());
            return HttpResponse.<HealthDto>status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(new HealthDto("DOWN", "match-analytics-service", "DOWN"));
        }
    }
}
