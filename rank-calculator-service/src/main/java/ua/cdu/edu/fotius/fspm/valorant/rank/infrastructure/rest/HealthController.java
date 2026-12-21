package ua.cdu.edu.fotius.fspm.valorant.rank.infrastructure.rest;

import io.micronaut.http.annotation.Controller;
import io.micronaut.http.annotation.Get;
import io.micronaut.serde.annotation.Serdeable;

/**
 * GET /api/v1/health. У rank-calculator немає БД, тому достатньо того, що процес відповідає.
 */
@Controller("/api/v1")
public class HealthController {

    @Serdeable public record HealthDto(String status, String service) {}

    @Get("/health")
    public HealthDto health() {
        return new HealthDto("UP", "rank-calculator-service");
    }
}
