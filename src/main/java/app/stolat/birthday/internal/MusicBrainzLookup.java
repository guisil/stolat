package app.stolat.birthday.internal;

import java.time.LocalDate;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import app.stolat.birthday.ReleaseDateLookup;
import app.stolat.birthday.DatePrecision;
import app.stolat.birthday.ReleaseDate;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Slf4j
@Component
class MusicBrainzLookup implements ReleaseDateLookup {

    private final RestClient restClient;

    MusicBrainzLookup(@Qualifier("musicBrainzRestClient") RestClient restClient) {
        this.restClient = restClient;
    }

    @Override
    public Optional<ReleaseDate> lookUp(UUID musicBrainzReleaseGroupId) {
        log.info("Looking up MusicBrainz release date for {}", musicBrainzReleaseGroupId);
        try {
            var response = restClient.get()
                    .uri("/release-group/{mbid}?fmt=json", musicBrainzReleaseGroupId)
                    .retrieve()
                    .body(Map.class);

            if (response == null) {
                return Optional.empty();
            }

            var dateStr = (String) response.get("first-release-date");
            var result = parseReleaseDate(dateStr);
            result.ifPresent(date -> log.info("Found MusicBrainz release date {} for {}", date, musicBrainzReleaseGroupId));
            return result;
        } catch (Exception e) {
            log.warn("Failed to look up release date for {}: {}", musicBrainzReleaseGroupId, e.getMessage());
            return Optional.empty();
        }
    }

    private Optional<ReleaseDate> parseReleaseDate(String dateStr) {
        if (dateStr == null || dateStr.isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.of(switch (dateStr.length()) {
                case 4 -> new ReleaseDate(LocalDate.of(Integer.parseInt(dateStr), 1, 1), DatePrecision.YEAR);
                case 7 -> new ReleaseDate(LocalDate.parse(dateStr + "-01"), DatePrecision.MONTH);
                default -> ReleaseDate.day(LocalDate.parse(dateStr));
            });
        } catch (Exception e) {
            log.warn("Failed to parse release date '{}': {}", dateStr, e.getMessage());
            return Optional.empty();
        }
    }
}
