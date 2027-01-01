package app.stolat.birthday;

import java.time.LocalDate;
import java.time.MonthDay;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import app.stolat.birthday.internal.AlbumBirthdayRepository;
import app.stolat.birthday.internal.BandcampLookup;
import app.stolat.birthday.internal.DiscogsReleaseDateLookup;
import app.stolat.birthday.internal.LastFmClient;
import lombok.extern.slf4j.Slf4j;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

@Slf4j
@Service
@Transactional
@Validated
public class BirthdayService {

    private final AlbumBirthdayRepository albumBirthdayRepository;
    private final ReleaseDateLookup releaseDateLookup;
    private final BandcampLookup bandcampLookup;
    private final DiscogsReleaseDateLookup discogsReleaseDateLookup;
    private final LastFmClient lastFmClient;

    public BirthdayService(AlbumBirthdayRepository albumBirthdayRepository,
                           ReleaseDateLookup releaseDateLookup,
                           BandcampLookup bandcampLookup,
                           @Nullable DiscogsReleaseDateLookup discogsReleaseDateLookup,
                           @Nullable LastFmClient lastFmClient) {
        this.albumBirthdayRepository = albumBirthdayRepository;
        this.releaseDateLookup = releaseDateLookup;
        this.bandcampLookup = bandcampLookup;
        this.discogsReleaseDateLookup = discogsReleaseDateLookup;
        this.lastFmClient = lastFmClient;
    }

    public List<AlbumBirthday> findAllBirthdays() {
        return albumBirthdayRepository.findAll();
    }

    public Map<UUID, LocalDate> findReleaseDatesByMusicBrainzId() {
        return albumBirthdayRepository.findAll().stream()
                .filter(b -> b.getMusicBrainzId() != null)
                .collect(Collectors.toMap(AlbumBirthday::getMusicBrainzId, AlbumBirthday::getReleaseDate));
    }

    public List<AlbumBirthday> findBirthdaysOn(LocalDate date) {
        return albumBirthdayRepository.findByReleaseDateMonthAndDay(
                date.getMonthValue(), date.getDayOfMonth());
    }

    public List<AlbumBirthday> findBirthdaysBetween(LocalDate from, LocalDate to) {
        return albumBirthdayRepository.findAll().stream()
                .filter(b -> {
                    var md = MonthDay.from(b.getReleaseDate());
                    var fromMd = MonthDay.from(from);
                    var toMd = MonthDay.from(to);
                    if (fromMd.compareTo(toMd) <= 0) {
                        return md.compareTo(fromMd) >= 0 && md.compareTo(toMd) <= 0;
                    } else {
                        return md.compareTo(fromMd) >= 0 || md.compareTo(toMd) <= 0;
                    }
                })
                .toList();
    }

    public Optional<AlbumBirthday> resolveReleaseDate(UUID albumId, String albumTitle,
                                                       String artistName, UUID musicBrainzId) {
        var existing = albumBirthdayRepository.findByMusicBrainzId(musicBrainzId);
        if (existing.isPresent()) {
            attemptMusicBrainzUpgrade(existing.get(), musicBrainzId);
            return existing;
        }

        var existingByAlbum = albumBirthdayRepository.findByAlbumId(albumId);
        if (existingByAlbum.isPresent()) {
            attemptMusicBrainzUpgrade(existingByAlbum.get(), musicBrainzId);
            return existingByAlbum;
        }

        return releaseDateLookup.lookUp(musicBrainzId)
                .map(releaseDate -> saveWithPrecision(
                        new AlbumBirthday(albumTitle, artistName, albumId, musicBrainzId,
                                releaseDate.date(), ReleaseDateSource.MUSICBRAINZ),
                        releaseDate.precision()));
    }

    public AlbumBirthday resolveReleaseDateDirect(UUID albumId, String albumTitle,
                                                   String artistName, UUID musicBrainzId,
                                                   LocalDate releaseDate, ReleaseDateSource source) {
        var existing = albumBirthdayRepository.findByMusicBrainzId(musicBrainzId);
        if (existing.isPresent()) {
            return existing.get();
        }

        var existingByAlbum = albumBirthdayRepository.findByAlbumId(albumId);
        if (existingByAlbum.isPresent()) {
            return existingByAlbum.get();
        }

        return albumBirthdayRepository.save(
                new AlbumBirthday(albumTitle, artistName, albumId, musicBrainzId,
                        releaseDate, source));
    }

    public AlbumBirthday resolveReleaseDateForAlbum(UUID albumId, String albumTitle,
                                                     String artistName, LocalDate releaseDate,
                                                     ReleaseDateSource source) {
        return resolveReleaseDateForAlbum(albumId, albumTitle, artistName, releaseDate, source, null);
    }

    public AlbumBirthday resolveReleaseDateForAlbum(UUID albumId, String albumTitle,
                                                     String artistName, LocalDate releaseDate,
                                                     ReleaseDateSource source, Long discogsId) {
        return albumBirthdayRepository.findByAlbumId(albumId)
                .orElseGet(() -> albumBirthdayRepository.save(
                        new AlbumBirthday(albumTitle, artistName, albumId, null,
                                discogsId, releaseDate, source)));
    }

    public AlbumBirthday resolveReleaseYearForAlbum(UUID albumId, String albumTitle,
                                                     String artistName, LocalDate releaseDate,
                                                     ReleaseDateSource source, Long discogsId) {
        return albumBirthdayRepository.findByAlbumId(albumId)
                .orElseGet(() -> saveWithPrecision(
                        new AlbumBirthday(albumTitle, artistName, albumId, null,
                                discogsId, releaseDate, source),
                        DatePrecision.YEAR));
    }

    public Optional<AlbumBirthday> resolveReleaseDateFromBandcamp(UUID albumId,
                                                                    String albumTitle,
                                                                    String artistName,
                                                                    String bandcampUrl) {
        var existing = albumBirthdayRepository.findByAlbumId(albumId);
        if (existing.isPresent()) {
            return existing;
        }

        return bandcampLookup.lookUp(bandcampUrl)
                .map(releaseDate -> albumBirthdayRepository.save(
                        new AlbumBirthday(albumTitle, artistName, albumId, null,
                                releaseDate, ReleaseDateSource.BANDCAMP)));
    }

    public Optional<AlbumBirthday> resolveReleaseDateFromDiscogs(UUID albumId, String albumTitle,
                                                                   String artistName, long discogsId) {
        if (discogsReleaseDateLookup == null) {
            return Optional.empty();
        }

        var existing = albumBirthdayRepository.findByAlbumId(albumId);
        if (existing.isPresent()) {
            var birthday = existing.get();
            if (birthday.isYearOnlyDate() && birthday.getDiscogsId() != null) {
                var fullDate = discogsReleaseDateLookup.lookUp(discogsId);
                if (fullDate.isPresent() && isChange(birthday, fullDate.get())) {
                    birthday.updateReleaseDate(fullDate.get(), ReleaseDateSource.DISCOGS);
                    albumBirthdayRepository.save(birthday);
                    return Optional.of(birthday);
                }
            }
            return existing;
        }

        return discogsReleaseDateLookup.lookUp(discogsId)
                .map(releaseDate -> saveWithPrecision(
                        new AlbumBirthday(albumTitle, artistName, albumId, null,
                                discogsId, releaseDate.date(), ReleaseDateSource.DISCOGS),
                        releaseDate.precision()));
    }

    public Set<UUID> findAlbumIdsWithBirthdays() {
        var result = new HashSet<UUID>();
        for (var birthday : albumBirthdayRepository.findAll()) {
            if (birthday.getAlbumId() != null) {
                result.add(birthday.getAlbumId());
            }
        }
        return result;
    }

    public List<AlbumBirthday> upgradeDiscogsYearOnlyBirthdays() {
        if (discogsReleaseDateLookup == null) {
            log.warn("Discogs release date lookup is not configured — skipping upgrade");
            return List.of();
        }

        var yearOnlyBirthdays = albumBirthdayRepository.findDiscogsYearOnlyBirthdays(ReleaseDateSource.DISCOGS);
        log.info("Found {} Discogs birthdays with year-only dates to upgrade", yearOnlyBirthdays.size());

        var upgraded = new ArrayList<AlbumBirthday>();
        for (var birthday : yearOnlyBirthdays) {
            var fullDate = discogsReleaseDateLookup.lookUp(birthday.getDiscogsId());
            if (fullDate.isPresent() && isChange(birthday, fullDate.get())) {
                var oldDate = birthday.getReleaseDate();
                birthday.updateReleaseDate(fullDate.get(), ReleaseDateSource.DISCOGS);
                albumBirthdayRepository.save(birthday);
                log.info("Upgraded '{}' by '{}' from {} to {}",
                        birthday.getAlbumTitle(), birthday.getArtistName(),
                        oldDate, fullDate.get().date());
                upgraded.add(birthday);
            }
        }

        log.info("Upgraded {} of {} Discogs year-only birthdays", upgraded.size(), yearOnlyBirthdays.size());
        return upgraded;
    }

    /**
     * Looks up again every date on the 1st of a month, which may stand for a month or a year only.
     * Returns the birthdays whose date or precision changed.
     */
    public List<AlbumBirthday> recheckFirstOfMonthDates() {
        var candidates = albumBirthdayRepository.findByReleaseDateDay(1);
        log.info("Re-checking {} birthdays dated on the 1st of a month", candidates.size());

        var updated = new ArrayList<AlbumBirthday>();
        for (var birthday : candidates) {
            var releaseDate = lookUpAgain(birthday);
            if (releaseDate.isPresent() && isChange(birthday, releaseDate.get())) {
                birthday.updateReleaseDate(releaseDate.get(), birthday.getReleaseDateSource());
                albumBirthdayRepository.save(birthday);
                updated.add(birthday);
            }
        }

        log.info("Updated {} of {} re-checked birthdays", updated.size(), candidates.size());
        return updated;
    }

    private Optional<ReleaseDate> lookUpAgain(AlbumBirthday birthday) {
        var source = birthday.getReleaseDateSource();
        if (source == ReleaseDateSource.BANDCAMP || source == ReleaseDateSource.MANUAL) {
            return Optional.empty();
        }
        if (source == ReleaseDateSource.MUSICBRAINZ) {
            return releaseDateLookup.lookUp(birthday.getMusicBrainzId());
        }
        if (discogsReleaseDateLookup == null || birthday.getDiscogsId() == null) {
            return Optional.empty();
        }
        return discogsReleaseDateLookup.lookUp(birthday.getDiscogsId());
    }

    public Optional<AlbumBirthday> tryBandcampFromSuggestedUrl(UUID albumId, String albumTitle, String artistName) {
        var existing = albumBirthdayRepository.findByAlbumId(albumId);
        if (existing.isPresent()) {
            return Optional.empty();
        }

        return bandcampLookup.tryLookUpFromSuggestedUrl(artistName, albumTitle)
                .map(releaseDate -> albumBirthdayRepository.save(
                        new AlbumBirthday(albumTitle, artistName, albumId, null,
                                releaseDate, ReleaseDateSource.BANDCAMP)));
    }

    public int syncPlayCounts() {
        if (lastFmClient == null) {
            log.warn("Last.fm is not configured — skipping play count sync");
            return 0;
        }

        var birthdays = albumBirthdayRepository.findAll();
        log.info("Syncing play counts for {} birthdays", birthdays.size());

        int synced = 0;
        for (var birthday : birthdays) {
            var playCount = lastFmClient.fetchPlayCount(birthday.getArtistName(), birthday.getAlbumTitle());
            if (playCount.isPresent()) {
                birthday.updatePlayCount(playCount.getAsInt());
                albumBirthdayRepository.save(birthday);
                synced++;
            }
        }

        log.info("Synced play counts for {} of {} birthdays", synced, birthdays.size());
        return synced;
    }

    private AlbumBirthday saveWithPrecision(AlbumBirthday birthday, DatePrecision precision) {
        birthday.changeDatePrecision(precision);
        return albumBirthdayRepository.save(birthday);
    }

    private boolean isChange(AlbumBirthday birthday, ReleaseDate releaseDate) {
        return !releaseDate.date().equals(birthday.getReleaseDate())
                || releaseDate.precision() != birthday.getReleaseDatePrecision();
    }

    private void attemptMusicBrainzUpgrade(AlbumBirthday birthday, UUID musicBrainzId) {
        if (birthday.getReleaseDateSource() == ReleaseDateSource.MUSICBRAINZ
                && musicBrainzId.equals(birthday.getMusicBrainzId())) {
            return;
        }
        var mbDate = releaseDateLookup.lookUp(musicBrainzId);
        if (mbDate.isPresent()) {
            birthday.upgradeToMusicBrainz(musicBrainzId, mbDate.get());
        } else {
            birthday.assignMusicBrainzId(musicBrainzId);
        }
        albumBirthdayRepository.save(birthday);
    }
}
