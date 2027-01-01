package app.stolat.birthday;

import app.stolat.birthday.ReleaseDate;
import app.stolat.birthday.internal.AlbumBirthdayRepository;
import app.stolat.birthday.internal.BandcampLookup;
import app.stolat.birthday.internal.DiscogsReleaseDateLookup;
import app.stolat.birthday.internal.LastFmClient;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

@ExtendWith(MockitoExtension.class)
class BirthdayServiceTest {

    @Mock
    private AlbumBirthdayRepository albumBirthdayRepository;

    @Mock
    private ReleaseDateLookup releaseDateLookup;

    @Mock
    private BandcampLookup bandcampLookup;

    @Mock
    private DiscogsReleaseDateLookup discogsReleaseDateLookup;

    @Mock
    private LastFmClient lastFmClient;

    @InjectMocks
    private BirthdayService birthdayService;

    @Test
    void shouldReturnAllBirthdays() {
        var birthday1 = new AlbumBirthday("OK Computer", "Radiohead",
                UUID.randomUUID(), LocalDate.of(1997, 6, 16));
        var birthday2 = new AlbumBirthday("Kid A", "Radiohead",
                UUID.randomUUID(), LocalDate.of(2000, 10, 2));
        given(albumBirthdayRepository.findAll()).willReturn(List.of(birthday1, birthday2));

        var results = birthdayService.findAllBirthdays();

        assertThat(results).hasSize(2);
    }

    @Test
    void shouldReturnBirthdaysBetweenDatesWhenRangeWithinSameYear() {
        var birthday1 = new AlbumBirthday("OK Computer", "Radiohead",
                UUID.randomUUID(), LocalDate.of(1997, 6, 16));
        var birthday2 = new AlbumBirthday("Kid A", "Radiohead",
                UUID.randomUUID(), LocalDate.of(2000, 10, 2));
        var birthday3 = new AlbumBirthday("The Bends", "Radiohead",
                UUID.randomUUID(), LocalDate.of(1995, 3, 13));
        given(albumBirthdayRepository.findAll())
                .willReturn(List.of(birthday1, birthday2, birthday3));

        var results = birthdayService.findBirthdaysBetween(
                LocalDate.of(2024, 6, 1), LocalDate.of(2024, 6, 30));

        assertThat(results).hasSize(1);
        assertThat(results.getFirst().getAlbumTitle()).isEqualTo("OK Computer");
    }

    @Test
    void shouldReturnBirthdaysBetweenDatesWhenRangeWrapsAroundYearBoundary() {
        var birthday1 = new AlbumBirthday("OK Computer", "Radiohead",
                UUID.randomUUID(), LocalDate.of(1997, 6, 16));
        var birthday2 = new AlbumBirthday("Spirit of Eden", "Talk Talk",
                UUID.randomUUID(), LocalDate.of(1988, 1, 5));
        var birthday3 = new AlbumBirthday("Vitalogy", "Pearl Jam",
                UUID.randomUUID(), LocalDate.of(1994, 12, 22));
        given(albumBirthdayRepository.findAll())
                .willReturn(List.of(birthday1, birthday2, birthday3));

        var results = birthdayService.findBirthdaysBetween(
                LocalDate.of(2024, 12, 15), LocalDate.of(2025, 1, 15));

        assertThat(results).hasSize(2);
        assertThat(results).extracting(AlbumBirthday::getAlbumTitle)
                .containsExactlyInAnyOrder("Spirit of Eden", "Vitalogy");
    }

    @Test
    void shouldReturnEmptyWhenNoBirthdaysInRange() {
        var birthday1 = new AlbumBirthday("OK Computer", "Radiohead",
                UUID.randomUUID(), LocalDate.of(1997, 6, 16));
        given(albumBirthdayRepository.findAll()).willReturn(List.of(birthday1));

        var results = birthdayService.findBirthdaysBetween(
                LocalDate.of(2024, 1, 1), LocalDate.of(2024, 1, 31));

        assertThat(results).isEmpty();
    }

    @Test
    void shouldReturnTodaysBirthdays() {
        var today = LocalDate.of(1997, 6, 16);
        var birthday = new AlbumBirthday("OK Computer", "Radiohead", UUID.randomUUID(), today);
        given(albumBirthdayRepository.findByReleaseDateMonthAndDay(6, 16))
                .willReturn(List.of(birthday));

        var results = birthdayService.findBirthdaysOn(today);

        assertThat(results).hasSize(1);
        assertThat(results.getFirst().getAlbumTitle()).isEqualTo("OK Computer");
    }

    @Test
    void shouldLookUpReleaseDateAndSave() {
        var albumId = UUID.randomUUID();
        var musicBrainzId = UUID.randomUUID();
        var releaseDate = LocalDate.of(1997, 6, 16);
        given(albumBirthdayRepository.findByMusicBrainzId(musicBrainzId)).willReturn(Optional.empty());
        given(releaseDateLookup.lookUp(musicBrainzId)).willReturn(Optional.of(ReleaseDate.day(releaseDate)));
        given(albumBirthdayRepository.save(any(AlbumBirthday.class)))
                .willAnswer(invocation -> invocation.getArgument(0));

        var result = birthdayService.resolveReleaseDate(albumId, "OK Computer", "Radiohead", musicBrainzId);

        assertThat(result).isPresent();
        assertThat(result.get().getReleaseDate()).isEqualTo(releaseDate);
        assertThat(result.get().getReleaseDateSource()).isEqualTo(ReleaseDateSource.MUSICBRAINZ);
        then(albumBirthdayRepository).should().save(any(AlbumBirthday.class));
    }

    @Test
    void shouldReturnEmptyWhenReleaseDateNotFound() {
        var musicBrainzId = UUID.randomUUID();
        given(albumBirthdayRepository.findByMusicBrainzId(musicBrainzId)).willReturn(Optional.empty());
        given(releaseDateLookup.lookUp(musicBrainzId)).willReturn(Optional.empty());

        var result = birthdayService.resolveReleaseDate(UUID.randomUUID(), "Unknown Album",
                "Unknown Artist", musicBrainzId);

        assertThat(result).isEmpty();
        then(albumBirthdayRepository).should(never()).save(any());
    }

    @Test
    void shouldSkipLookupWhenBirthdayAlreadyExists() {
        var musicBrainzId = UUID.randomUUID();
        var existing = new AlbumBirthday("OK Computer", "Radiohead",
                musicBrainzId, LocalDate.of(1997, 6, 16));
        given(albumBirthdayRepository.findByMusicBrainzId(musicBrainzId))
                .willReturn(Optional.of(existing));

        var result = birthdayService.resolveReleaseDate(UUID.randomUUID(), "OK Computer",
                "Radiohead", musicBrainzId);

        assertThat(result).isPresent();
        assertThat(result.get()).isEqualTo(existing);
        then(releaseDateLookup).shouldHaveNoInteractions();
    }

    @Test
    void shouldSaveDirectReleaseDateAndReturn() {
        var albumId = UUID.randomUUID();
        var musicBrainzId = UUID.randomUUID();
        var releaseDate = LocalDate.of(1997, 6, 16);
        given(albumBirthdayRepository.findByMusicBrainzId(musicBrainzId)).willReturn(Optional.empty());
        given(albumBirthdayRepository.save(any(AlbumBirthday.class)))
                .willAnswer(invocation -> invocation.getArgument(0));

        var result = birthdayService.resolveReleaseDateDirect(albumId, "OK Computer", "Radiohead",
                musicBrainzId, releaseDate, ReleaseDateSource.MUSICBRAINZ);

        assertThat(result.getReleaseDate()).isEqualTo(releaseDate);
        then(albumBirthdayRepository).should().save(any(AlbumBirthday.class));
    }

    @Test
    void shouldReturnExistingWhenResolvingDirectAndAlreadyExists() {
        var musicBrainzId = UUID.randomUUID();
        var existing = new AlbumBirthday("OK Computer", "Radiohead",
                musicBrainzId, LocalDate.of(1997, 6, 16));
        given(albumBirthdayRepository.findByMusicBrainzId(musicBrainzId))
                .willReturn(Optional.of(existing));

        var result = birthdayService.resolveReleaseDateDirect(UUID.randomUUID(), "OK Computer",
                "Radiohead", musicBrainzId, LocalDate.of(1997, 6, 16), ReleaseDateSource.MUSICBRAINZ);

        assertThat(result).isEqualTo(existing);
        then(albumBirthdayRepository).should(never()).save(any());
    }

    @Test
    void shouldSkipDirectSaveWhenBirthdayAlreadyExistsForAlbumId() {
        var albumId = UUID.randomUUID();
        var newMusicBrainzId = UUID.randomUUID();
        var existing = new AlbumBirthday("Some Album", "Some Artist",
                albumId, null, LocalDate.of(2020, 1, 1), ReleaseDateSource.DISCOGS);
        given(albumBirthdayRepository.findByMusicBrainzId(newMusicBrainzId)).willReturn(Optional.empty());
        given(albumBirthdayRepository.findByAlbumId(albumId)).willReturn(Optional.of(existing));

        var result = birthdayService.resolveReleaseDateDirect(albumId, "Some Album",
                "Some Artist", newMusicBrainzId, LocalDate.of(1997, 6, 16), ReleaseDateSource.MUSICBRAINZ);

        assertThat(result).isEqualTo(existing);
        then(albumBirthdayRepository).should(never()).save(any());
    }

    @Test
    void shouldResolveReleaseDateForAlbumWithoutMbid() {
        var albumId = UUID.randomUUID();
        var releaseDate = LocalDate.of(2020, 1, 1);
        given(albumBirthdayRepository.findByAlbumId(albumId)).willReturn(Optional.empty());
        given(albumBirthdayRepository.save(any(AlbumBirthday.class)))
                .willAnswer(invocation -> invocation.getArgument(0));

        var result = birthdayService.resolveReleaseDateForAlbum(albumId, "Some Album",
                "Some Artist", releaseDate, ReleaseDateSource.DISCOGS);

        assertThat(result.getReleaseDate()).isEqualTo(releaseDate);
        assertThat(result.getMusicBrainzId()).isNull();
        assertThat(result.getReleaseDateSource()).isEqualTo(ReleaseDateSource.DISCOGS);
        then(albumBirthdayRepository).should().save(any(AlbumBirthday.class));
    }

    @Test
    void shouldReturnExistingWhenResolvingForAlbumAndAlreadyExists() {
        var albumId = UUID.randomUUID();
        var existing = new AlbumBirthday("Some Album", "Some Artist",
                albumId, null, LocalDate.of(2020, 1, 1), ReleaseDateSource.DISCOGS);
        given(albumBirthdayRepository.findByAlbumId(albumId)).willReturn(Optional.of(existing));

        var result = birthdayService.resolveReleaseDateForAlbum(albumId, "Some Album",
                "Some Artist", LocalDate.of(2020, 1, 1), ReleaseDateSource.DISCOGS);

        assertThat(result).isEqualTo(existing);
        then(albumBirthdayRepository).should(never()).save(any());
    }

    @Test
    void shouldResolveReleaseDateFromBandcamp() {
        var albumId = UUID.randomUUID();
        var releaseDate = LocalDate.of(2015, 1, 19);
        var url = "https://anushka.bandcamp.com/album/kisses";
        given(albumBirthdayRepository.findByAlbumId(albumId)).willReturn(Optional.empty());
        given(bandcampLookup.lookUp(url)).willReturn(Optional.of(releaseDate));
        given(albumBirthdayRepository.save(any(AlbumBirthday.class)))
                .willAnswer(invocation -> invocation.getArgument(0));

        var result = birthdayService.resolveReleaseDateFromBandcamp(albumId, "Kisses", "Anushka", url);

        assertThat(result).isPresent();
        assertThat(result.get().getReleaseDate()).isEqualTo(releaseDate);
        assertThat(result.get().getReleaseDateSource()).isEqualTo(ReleaseDateSource.BANDCAMP);
        then(albumBirthdayRepository).should().save(any(AlbumBirthday.class));
    }

    @Test
    void shouldSkipBandcampWhenBirthdayAlreadyExists() {
        var albumId = UUID.randomUUID();
        var existing = new AlbumBirthday("Kisses", "Anushka",
                albumId, null, LocalDate.of(2015, 1, 19), ReleaseDateSource.BANDCAMP);
        given(albumBirthdayRepository.findByAlbumId(albumId)).willReturn(Optional.of(existing));

        var result = birthdayService.resolveReleaseDateFromBandcamp(albumId, "Kisses", "Anushka",
                "https://anushka.bandcamp.com/album/kisses");

        assertThat(result).isPresent();
        assertThat(result.get()).isEqualTo(existing);
        then(bandcampLookup).shouldHaveNoInteractions();
    }

    @Test
    void shouldReturnEmptyWhenBandcampLookupFails() {
        var albumId = UUID.randomUUID();
        var url = "https://example.bandcamp.com/album/nonexistent";
        given(albumBirthdayRepository.findByAlbumId(albumId)).willReturn(Optional.empty());
        given(bandcampLookup.lookUp(url)).willReturn(Optional.empty());

        var result = birthdayService.resolveReleaseDateFromBandcamp(albumId, "X", "Y", url);

        assertThat(result).isEmpty();
        then(albumBirthdayRepository).should(never()).save(any());
    }

    @Test
    void shouldUpgradeToMusicBrainzDateWhenExistingBirthdayHasBandcampSource() {
        var albumId = UUID.randomUUID();
        var newMusicBrainzId = UUID.randomUUID();
        var bandcampDate = LocalDate.of(2015, 1, 19);
        var musicBrainzDate = LocalDate.of(2015, 1, 16);
        var existing = new AlbumBirthday("Some Album", "Some Artist",
                albumId, null, bandcampDate, ReleaseDateSource.BANDCAMP);
        given(albumBirthdayRepository.findByMusicBrainzId(newMusicBrainzId)).willReturn(Optional.empty());
        given(albumBirthdayRepository.findByAlbumId(albumId)).willReturn(Optional.of(existing));
        given(releaseDateLookup.lookUp(newMusicBrainzId)).willReturn(Optional.of(ReleaseDate.day(musicBrainzDate)));
        given(albumBirthdayRepository.save(any(AlbumBirthday.class)))
                .willAnswer(invocation -> invocation.getArgument(0));

        var result = birthdayService.resolveReleaseDate(albumId, "Some Album",
                "Some Artist", newMusicBrainzId);

        assertThat(result).isPresent();
        assertThat(result.get().getReleaseDate()).isEqualTo(musicBrainzDate);
        assertThat(result.get().getReleaseDateSource()).isEqualTo(ReleaseDateSource.MUSICBRAINZ);
        assertThat(result.get().getMusicBrainzId()).isEqualTo(newMusicBrainzId);
        then(albumBirthdayRepository).should().save(existing);
    }

    @Test
    void shouldUpgradeToNewMusicBrainzIdWhenExistingBirthdayHasDifferentMbid() {
        var albumId = UUID.randomUUID();
        var oldMusicBrainzId = UUID.randomUUID();
        var newMusicBrainzId = UUID.randomUUID();
        var oldDate = LocalDate.of(1997, 6, 16);
        var newDate = LocalDate.of(1997, 6, 17);
        var existing = new AlbumBirthday("OK Computer", "Radiohead",
                albumId, oldMusicBrainzId, oldDate, ReleaseDateSource.MUSICBRAINZ);
        given(albumBirthdayRepository.findByMusicBrainzId(newMusicBrainzId)).willReturn(Optional.empty());
        given(albumBirthdayRepository.findByAlbumId(albumId)).willReturn(Optional.of(existing));
        given(releaseDateLookup.lookUp(newMusicBrainzId)).willReturn(Optional.of(ReleaseDate.day(newDate)));
        given(albumBirthdayRepository.save(any(AlbumBirthday.class)))
                .willAnswer(invocation -> invocation.getArgument(0));

        var result = birthdayService.resolveReleaseDate(albumId, "OK Computer",
                "Radiohead", newMusicBrainzId);

        assertThat(result).isPresent();
        assertThat(result.get().getReleaseDate()).isEqualTo(newDate);
        assertThat(result.get().getMusicBrainzId()).isEqualTo(newMusicBrainzId);
        assertThat(result.get().getReleaseDateSource()).isEqualTo(ReleaseDateSource.MUSICBRAINZ);
        then(albumBirthdayRepository).should().save(existing);
    }

    @Test
    void shouldUpdateMbidButKeepExistingDateWhenMusicBrainzReturnsNoDate() {
        var albumId = UUID.randomUUID();
        var oldMusicBrainzId = UUID.randomUUID();
        var newMusicBrainzId = UUID.randomUUID();
        var existingDate = LocalDate.of(2015, 1, 19);
        var existing = new AlbumBirthday("Some Album", "Some Artist",
                albumId, oldMusicBrainzId, existingDate, ReleaseDateSource.BANDCAMP);
        given(albumBirthdayRepository.findByMusicBrainzId(newMusicBrainzId)).willReturn(Optional.empty());
        given(albumBirthdayRepository.findByAlbumId(albumId)).willReturn(Optional.of(existing));
        given(releaseDateLookup.lookUp(newMusicBrainzId)).willReturn(Optional.empty());
        given(albumBirthdayRepository.save(any(AlbumBirthday.class)))
                .willAnswer(invocation -> invocation.getArgument(0));

        var result = birthdayService.resolveReleaseDate(albumId, "Some Album",
                "Some Artist", newMusicBrainzId);

        assertThat(result).isPresent();
        assertThat(result.get().getMusicBrainzId()).isEqualTo(newMusicBrainzId);
        assertThat(result.get().getReleaseDate()).isEqualTo(existingDate);
        assertThat(result.get().getReleaseDateSource()).isEqualTo(ReleaseDateSource.MB_PENDING);
        then(albumBirthdayRepository).should().save(existing);
    }

    @Test
    void shouldUpgradeFromMbPendingWhenMusicBrainzDateBecomesAvailable() {
        var albumId = UUID.randomUUID();
        var musicBrainzId = UUID.randomUUID();
        var oldDate = LocalDate.of(2015, 1, 19);
        var newDate = LocalDate.of(2015, 1, 16);
        var existing = new AlbumBirthday("Some Album", "Some Artist",
                albumId, musicBrainzId, oldDate, ReleaseDateSource.MB_PENDING);
        given(albumBirthdayRepository.findByMusicBrainzId(musicBrainzId)).willReturn(Optional.of(existing));
        given(releaseDateLookup.lookUp(musicBrainzId)).willReturn(Optional.of(ReleaseDate.day(newDate)));
        given(albumBirthdayRepository.save(any(AlbumBirthday.class)))
                .willAnswer(invocation -> invocation.getArgument(0));

        var result = birthdayService.resolveReleaseDate(albumId, "Some Album",
                "Some Artist", musicBrainzId);

        assertThat(result).isPresent();
        assertThat(result.get().getReleaseDate()).isEqualTo(newDate);
        assertThat(result.get().getReleaseDateSource()).isEqualTo(ReleaseDateSource.MUSICBRAINZ);
        assertThat(result.get().getMusicBrainzId()).isEqualTo(musicBrainzId);
        then(albumBirthdayRepository).should().save(existing);
    }

    @Test
    void shouldFindAlbumIdsWithBirthdays() {
        var albumId1 = UUID.randomUUID();
        var albumId2 = UUID.randomUUID();
        var b1 = new AlbumBirthday("A", "B", albumId1, UUID.randomUUID(),
                LocalDate.of(1997, 6, 16), ReleaseDateSource.MUSICBRAINZ);
        var b2 = new AlbumBirthday("C", "D", albumId2, null,
                LocalDate.of(2020, 1, 1), ReleaseDateSource.DISCOGS);
        var b3 = new AlbumBirthday("E", "F", UUID.randomUUID(), LocalDate.of(2000, 1, 1));
        given(albumBirthdayRepository.findAll()).willReturn(List.of(b1, b2, b3));

        var result = birthdayService.findAlbumIdsWithBirthdays();

        assertThat(result).containsExactlyInAnyOrder(albumId1, albumId2);
    }

    @Test
    void shouldResolveReleaseDateFromDiscogs() {
        var albumId = UUID.randomUUID();
        var discogsId = 12345L;
        var releaseDate = LocalDate.of(1997, 6, 16);
        given(albumBirthdayRepository.findByAlbumId(albumId)).willReturn(Optional.empty());
        given(discogsReleaseDateLookup.lookUp(discogsId)).willReturn(Optional.of(ReleaseDate.day(releaseDate)));
        given(albumBirthdayRepository.save(any(AlbumBirthday.class)))
                .willAnswer(invocation -> invocation.getArgument(0));

        var result = birthdayService.resolveReleaseDateFromDiscogs(albumId, "OK Computer",
                "Radiohead", discogsId);

        assertThat(result).isPresent();
        assertThat(result.get().getReleaseDate()).isEqualTo(releaseDate);
        assertThat(result.get().getReleaseDateSource()).isEqualTo(ReleaseDateSource.DISCOGS);
        assertThat(result.get().getDiscogsId()).isEqualTo(discogsId);
        then(albumBirthdayRepository).should().save(any(AlbumBirthday.class));
    }

    @Test
    void shouldUpgradeYearOnlyWhenResolvingFromDiscogsAndExistingIsYearOnly() {
        var albumId = UUID.randomUUID();
        var existing = new AlbumBirthday("OK Computer", "Radiohead",
                albumId, null, 12345L, LocalDate.of(1997, 1, 1), ReleaseDateSource.DISCOGS);
        var fullDate = LocalDate.of(1997, 6, 16);
        given(albumBirthdayRepository.findByAlbumId(albumId)).willReturn(Optional.of(existing));
        given(discogsReleaseDateLookup.lookUp(12345L)).willReturn(Optional.of(ReleaseDate.day(fullDate)));
        given(albumBirthdayRepository.save(any(AlbumBirthday.class)))
                .willAnswer(invocation -> invocation.getArgument(0));

        var result = birthdayService.resolveReleaseDateFromDiscogs(albumId, "OK Computer",
                "Radiohead", 12345L);

        assertThat(result).isPresent();
        assertThat(result.get().getReleaseDate()).isEqualTo(fullDate);
        then(albumBirthdayRepository).should().save(any(AlbumBirthday.class));
    }

    @Test
    void shouldReturnExistingWhenResolvingFromDiscogsAndYearOnlyButLookupReturnsSameDate() {
        var albumId = UUID.randomUUID();
        var existing = new AlbumBirthday("OK Computer", "Radiohead",
                albumId, null, 12345L, LocalDate.of(1997, 1, 1), ReleaseDateSource.DISCOGS);
        given(albumBirthdayRepository.findByAlbumId(albumId)).willReturn(Optional.of(existing));
        given(discogsReleaseDateLookup.lookUp(12345L)).willReturn(Optional.of(ReleaseDate.day(LocalDate.of(1997, 1, 1))));

        var result = birthdayService.resolveReleaseDateFromDiscogs(albumId, "OK Computer",
                "Radiohead", 12345L);

        assertThat(result).isPresent();
        assertThat(result.get().getReleaseDate()).isEqualTo(LocalDate.of(1997, 1, 1));
        then(albumBirthdayRepository).should(never()).save(any());
    }

    @Test
    void shouldReturnExistingWhenResolvingFromDiscogsAndYearOnlyButLookupFails() {
        var albumId = UUID.randomUUID();
        var existing = new AlbumBirthday("OK Computer", "Radiohead",
                albumId, null, 12345L, LocalDate.of(1997, 1, 1), ReleaseDateSource.DISCOGS);
        given(albumBirthdayRepository.findByAlbumId(albumId)).willReturn(Optional.of(existing));
        given(discogsReleaseDateLookup.lookUp(12345L)).willReturn(Optional.empty());

        var result = birthdayService.resolveReleaseDateFromDiscogs(albumId, "OK Computer",
                "Radiohead", 12345L);

        assertThat(result).isPresent();
        assertThat(result.get()).isEqualTo(existing);
        then(albumBirthdayRepository).should(never()).save(any());
    }

    @Test
    void shouldReturnExistingWhenResolvingFromDiscogsAndAlreadyHasFullDate() {
        var albumId = UUID.randomUUID();
        var existing = new AlbumBirthday("OK Computer", "Radiohead",
                albumId, null, 12345L, LocalDate.of(1997, 6, 16), ReleaseDateSource.DISCOGS);
        given(albumBirthdayRepository.findByAlbumId(albumId)).willReturn(Optional.of(existing));

        var result = birthdayService.resolveReleaseDateFromDiscogs(albumId, "OK Computer",
                "Radiohead", 12345L);

        assertThat(result).isPresent();
        assertThat(result.get()).isEqualTo(existing);
        then(discogsReleaseDateLookup).shouldHaveNoInteractions();
    }

    @Test
    void shouldReturnEmptyWhenDiscogsLookupFails() {
        var albumId = UUID.randomUUID();
        given(albumBirthdayRepository.findByAlbumId(albumId)).willReturn(Optional.empty());
        given(discogsReleaseDateLookup.lookUp(12345L)).willReturn(Optional.empty());

        var result = birthdayService.resolveReleaseDateFromDiscogs(albumId, "X", "Y", 12345L);

        assertThat(result).isEmpty();
        then(albumBirthdayRepository).should(never()).save(any());
    }

    @Test
    void shouldReturnEmptyWhenDiscogsNotConfigured() {
        var service = new BirthdayService(albumBirthdayRepository, releaseDateLookup,
                bandcampLookup, null, null);

        var result = service.resolveReleaseDateFromDiscogs(UUID.randomUUID(), "X", "Y", 12345L);

        assertThat(result).isEmpty();
        then(albumBirthdayRepository).shouldHaveNoInteractions();
    }

    @Test
    void shouldReturnEmptyListWhenUpgradingAndDiscogsNotConfigured() {
        var service = new BirthdayService(albumBirthdayRepository, releaseDateLookup,
                bandcampLookup, null, null);

        var result = service.upgradeDiscogsYearOnlyBirthdays();

        assertThat(result).isEmpty();
        then(albumBirthdayRepository).shouldHaveNoInteractions();
    }

    @Test
    void shouldUpgradeDiscogsYearOnlyBirthdays() {
        var birthday = new AlbumBirthday("OK Computer", "Radiohead",
                UUID.randomUUID(), null, 12345L, LocalDate.of(1997, 1, 1), ReleaseDateSource.DISCOGS);
        var fullDate = LocalDate.of(1997, 6, 16);
        given(albumBirthdayRepository.findDiscogsYearOnlyBirthdays(ReleaseDateSource.DISCOGS)).willReturn(List.of(birthday));
        given(discogsReleaseDateLookup.lookUp(12345L)).willReturn(Optional.of(ReleaseDate.day(fullDate)));
        given(albumBirthdayRepository.save(any(AlbumBirthday.class)))
                .willAnswer(invocation -> invocation.getArgument(0));

        var upgraded = birthdayService.upgradeDiscogsYearOnlyBirthdays();

        assertThat(upgraded).hasSize(1);
        assertThat(upgraded.getFirst().getReleaseDate()).isEqualTo(fullDate);
        then(albumBirthdayRepository).should().save(any(AlbumBirthday.class));
    }

    @Test
    void shouldNotUpgradeWhenDiscogsReturnsYearOnly() {
        var birthday = new AlbumBirthday("Some Album", "Some Artist",
                UUID.randomUUID(), null, 99999L, LocalDate.of(2020, 1, 1), ReleaseDateSource.DISCOGS);
        given(albumBirthdayRepository.findDiscogsYearOnlyBirthdays(ReleaseDateSource.DISCOGS)).willReturn(List.of(birthday));
        given(discogsReleaseDateLookup.lookUp(99999L)).willReturn(Optional.of(ReleaseDate.day(LocalDate.of(2020, 1, 1))));

        var upgraded = birthdayService.upgradeDiscogsYearOnlyBirthdays();

        assertThat(upgraded).isEmpty();
        then(albumBirthdayRepository).should(never()).save(any());
    }

    @Test
    void shouldNotUpgradeWhenDiscogsLookupFails() {
        var birthday = new AlbumBirthday("Some Album", "Some Artist",
                UUID.randomUUID(), null, 99999L, LocalDate.of(2020, 1, 1), ReleaseDateSource.DISCOGS);
        given(albumBirthdayRepository.findDiscogsYearOnlyBirthdays(ReleaseDateSource.DISCOGS)).willReturn(List.of(birthday));
        given(discogsReleaseDateLookup.lookUp(99999L)).willReturn(Optional.empty());

        var upgraded = birthdayService.upgradeDiscogsYearOnlyBirthdays();

        assertThat(upgraded).isEmpty();
        then(albumBirthdayRepository).should(never()).save(any());
    }

    @Test
    void shouldSaveDiscogsIdWhenResolvingForAlbumWithDiscogsId() {
        var albumId = UUID.randomUUID();
        var discogsId = 12345L;
        var releaseDate = LocalDate.of(2020, 1, 1);
        given(albumBirthdayRepository.findByAlbumId(albumId)).willReturn(Optional.empty());
        given(albumBirthdayRepository.save(any(AlbumBirthday.class)))
                .willAnswer(invocation -> invocation.getArgument(0));

        var result = birthdayService.resolveReleaseDateForAlbum(albumId, "Some Album",
                "Some Artist", releaseDate, ReleaseDateSource.DISCOGS, discogsId);

        assertThat(result.getDiscogsId()).isEqualTo(discogsId);
        assertThat(result.getReleaseDateSource()).isEqualTo(ReleaseDateSource.DISCOGS);
        then(albumBirthdayRepository).should().save(any(AlbumBirthday.class));
    }

    @Test
    void shouldSyncPlayCountsForAllBirthdays() {
        var birthday = new AlbumBirthday("OK Computer", "Radiohead",
                UUID.randomUUID(), UUID.randomUUID(),
                LocalDate.of(1997, 6, 16), ReleaseDateSource.MUSICBRAINZ);
        given(albumBirthdayRepository.findAll()).willReturn(List.of(birthday));
        given(lastFmClient.fetchPlayCount("Radiohead", "OK Computer")).willReturn(OptionalInt.of(142));
        given(albumBirthdayRepository.save(any(AlbumBirthday.class)))
                .willAnswer(invocation -> invocation.getArgument(0));

        var synced = birthdayService.syncPlayCounts();

        assertThat(synced).isEqualTo(1);
        assertThat(birthday.getPlayCount()).isEqualTo(142);
        then(albumBirthdayRepository).should().save(birthday);
    }

    @Test
    void shouldSkipSyncWhenLastFmNotConfigured() {
        var service = new BirthdayService(albumBirthdayRepository, releaseDateLookup,
                bandcampLookup, null, null);

        var synced = service.syncPlayCounts();

        assertThat(synced).isEqualTo(0);
        then(albumBirthdayRepository).shouldHaveNoInteractions();
    }

    @Test
    void shouldTryBandcampFromSuggestedUrlWhenAlbumHasNoBirthday() {
        var albumId = UUID.randomUUID();
        var releaseDate = LocalDate.of(2015, 1, 19);
        given(albumBirthdayRepository.findByAlbumId(albumId)).willReturn(Optional.empty());
        given(bandcampLookup.tryLookUpFromSuggestedUrl("Anushka", "Kisses"))
                .willReturn(Optional.of(releaseDate));
        given(albumBirthdayRepository.save(any(AlbumBirthday.class)))
                .willAnswer(invocation -> invocation.getArgument(0));

        var result = birthdayService.tryBandcampFromSuggestedUrl(albumId, "Kisses", "Anushka");

        assertThat(result).isPresent();
        assertThat(result.get().getReleaseDate()).isEqualTo(releaseDate);
        assertThat(result.get().getReleaseDateSource()).isEqualTo(ReleaseDateSource.BANDCAMP);
    }

    @Test
    void shouldReturnEmptyWhenTryingBandcampAndBirthdayAlreadyExists() {
        var albumId = UUID.randomUUID();
        var existing = new AlbumBirthday("Kisses", "Anushka",
                albumId, null, LocalDate.of(2015, 1, 19), ReleaseDateSource.BANDCAMP);
        given(albumBirthdayRepository.findByAlbumId(albumId)).willReturn(Optional.of(existing));

        var result = birthdayService.tryBandcampFromSuggestedUrl(albumId, "Kisses", "Anushka");

        assertThat(result).isEmpty();
        then(bandcampLookup).shouldHaveNoInteractions();
    }

    @Test
    void shouldSkipSyncWhenLastFmReturnsEmpty() {
        var birthday = new AlbumBirthday("Unknown", "Unknown",
                UUID.randomUUID(), UUID.randomUUID(),
                LocalDate.of(2020, 1, 1), ReleaseDateSource.MUSICBRAINZ);
        given(albumBirthdayRepository.findAll()).willReturn(List.of(birthday));
        given(lastFmClient.fetchPlayCount("Unknown", "Unknown")).willReturn(OptionalInt.empty());

        var synced = birthdayService.syncPlayCounts();

        assertThat(synced).isEqualTo(0);
        then(albumBirthdayRepository).should(never()).save(any());
    }

    @Test
    void shouldRecheckFirstOfMonthDatesAgainstTheirSource() {
        var mbid = UUID.randomUUID();
        var genuine = new AlbumBirthday("Genuine", "A", UUID.randomUUID(), mbid,
                LocalDate.of(1997, 1, 1), ReleaseDateSource.MUSICBRAINZ);
        genuine.changeDatePrecision(DatePrecision.YEAR);
        var monthOnly = new AlbumBirthday("Month Only", "B", UUID.randomUUID(), null,
                12345L, LocalDate.of(1994, 5, 1), ReleaseDateSource.DISCOGS);
        var unchanged = new AlbumBirthday("Unchanged", "C", UUID.randomUUID(), UUID.randomUUID(),
                LocalDate.of(2001, 3, 1), ReleaseDateSource.MUSICBRAINZ);
        var bandcamp = new AlbumBirthday("Bandcamp", "D", UUID.randomUUID(), null,
                LocalDate.of(2015, 1, 1), ReleaseDateSource.BANDCAMP);
        given(albumBirthdayRepository.findByReleaseDateDay(1))
                .willReturn(List.of(genuine, monthOnly, unchanged, bandcamp));
        given(releaseDateLookup.lookUp(mbid))
                .willReturn(Optional.of(ReleaseDate.day(LocalDate.of(1997, 1, 1))));
        given(releaseDateLookup.lookUp(unchanged.getMusicBrainzId()))
                .willReturn(Optional.of(ReleaseDate.day(LocalDate.of(2001, 3, 1))));
        given(discogsReleaseDateLookup.lookUp(12345L)).willReturn(Optional.of(
                new ReleaseDate(LocalDate.of(1994, 5, 1), DatePrecision.MONTH)));

        var updated = birthdayService.recheckFirstOfMonthDates();

        assertThat(updated).containsExactly(genuine, monthOnly);
        assertThat(genuine.getReleaseDatePrecision()).isEqualTo(DatePrecision.DAY);
        assertThat(monthOnly.getReleaseDatePrecision()).isEqualTo(DatePrecision.MONTH);
    }
}
