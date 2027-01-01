package app.stolat.birthday.internal;

import java.time.LocalDate;
import java.util.Map;
import java.util.Optional;

import app.stolat.birthday.DatePrecision;
import app.stolat.birthday.ReleaseDate;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Slf4j
@Component
@ConditionalOnProperty("stolat.discogs.token")
public class DiscogsReleaseDateLookup {

    private final RestClient restClient;

    DiscogsReleaseDateLookup(@Qualifier("discogsReleaseDateRestClient") RestClient restClient) {
        this.restClient = restClient;
    }

    @SuppressWarnings("unchecked")
    public Optional<ReleaseDate> lookUp(long discogsId) {
        log.info("Looking up Discogs release date for {}", discogsId);
        try {
            var response = restClient.get()
                    .uri("/releases/{id}", discogsId)
                    .retrieve()
                    .body(Map.class);

            if (response == null) {
                return Optional.empty();
            }

            var dateStr = (String) response.get("released");
            var result = parseReleaseDate(dateStr);
            result.ifPresent(date -> log.info("Found Discogs release date {} for {}", date, discogsId));
            return result;
        } catch (Exception e) {
            log.warn("Failed to look up Discogs release date for {}: {}", discogsId, e.getMessage());
            return Optional.empty();
        }
    }

    private Optional<ReleaseDate> parseReleaseDate(String dateStr) {
        if (dateStr == null || dateStr.isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.of(switch (dateStr.length()) {
                case 4 -> // YYYY
                        new ReleaseDate(LocalDate.of(Integer.parseInt(dateStr), 1, 1), DatePrecision.YEAR);
                case 7 -> // YYYY-MM (shouldn't happen for Discogs but handle it)
                        new ReleaseDate(LocalDate.parse(dateStr + "-01"), DatePrecision.MONTH);
                case 10 -> {
                    // YYYY-MM-DD or YYYY-MM-00
                    if (dateStr.endsWith("-00")) {
                        yield new ReleaseDate(
                                LocalDate.parse(dateStr.substring(0, 7) + "-01"), DatePrecision.MONTH);
                    }
                    yield ReleaseDate.day(LocalDate.parse(dateStr));
                }
                default -> throw new IllegalArgumentException("Unexpected date format: " + dateStr);
            });
        } catch (Exception e) {
            log.warn("Failed to parse Discogs release date '{}': {}", dateStr, e.getMessage());
            return Optional.empty();
        }
    }
}
