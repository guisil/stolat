package app.stolat.birthday;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "album_birthdays")
@Getter
@NoArgsConstructor(access = lombok.AccessLevel.PROTECTED)
public class AlbumBirthday {

    @Id
    private UUID id;

    @Column(name = "album_title", nullable = false)
    private String albumTitle;

    @Column(name = "artist_name", nullable = false)
    private String artistName;

    @Column(name = "album_id")
    private UUID albumId;

    @Column(name = "musicbrainz_id")
    private UUID musicBrainzId;

    @Column(name = "discogs_id")
    private Long discogsId;

    @Column(name = "release_date", nullable = false)
    private LocalDate releaseDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "release_date_source", nullable = false)
    private ReleaseDateSource releaseDateSource;

    @Enumerated(EnumType.STRING)
    @Column(name = "release_date_precision", nullable = false)
    private DatePrecision releaseDatePrecision = DatePrecision.DAY;

    @Column(name = "play_count")
    private Integer playCount;

    @Column(name = "play_count_updated_at")
    private Instant playCountUpdatedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public AlbumBirthday(String albumTitle, String artistName, UUID musicBrainzId, LocalDate releaseDate) {
        this(albumTitle, artistName, null, musicBrainzId, releaseDate, ReleaseDateSource.MUSICBRAINZ);
    }

    public AlbumBirthday(String albumTitle, String artistName, UUID albumId, UUID musicBrainzId,
                         LocalDate releaseDate, ReleaseDateSource releaseDateSource) {
        this(albumTitle, artistName, albumId, musicBrainzId, null, releaseDate, releaseDateSource);
    }

    public AlbumBirthday(String albumTitle, String artistName, UUID albumId, UUID musicBrainzId,
                         Long discogsId, LocalDate releaseDate, ReleaseDateSource releaseDateSource) {
        this.id = UUID.randomUUID();
        this.albumTitle = albumTitle;
        this.artistName = artistName;
        this.albumId = albumId;
        this.musicBrainzId = musicBrainzId;
        this.discogsId = discogsId;
        this.releaseDate = releaseDate;
        this.releaseDateSource = releaseDateSource;
    }

    public void updateReleaseDate(ReleaseDate releaseDate, ReleaseDateSource source) {
        this.releaseDate = releaseDate.date();
        this.releaseDatePrecision = releaseDate.precision();
        this.releaseDateSource = source;
    }

    public void upgradeToMusicBrainz(UUID musicBrainzId, ReleaseDate releaseDate) {
        this.musicBrainzId = musicBrainzId;
        this.releaseDate = releaseDate.date();
        this.releaseDatePrecision = releaseDate.precision();
        this.releaseDateSource = ReleaseDateSource.MUSICBRAINZ;
    }

    public void assignMusicBrainzId(UUID musicBrainzId) {
        this.musicBrainzId = musicBrainzId;
        this.releaseDateSource = ReleaseDateSource.MB_PENDING;
    }

    public void changeDatePrecision(DatePrecision precision) {
        this.releaseDatePrecision = precision;
    }

    public void updatePlayCount(int playCount) {
        this.playCount = playCount;
        this.playCountUpdatedAt = Instant.now();
    }

    public boolean isYearOnlyDate() {
        return releaseDate.getMonthValue() == 1 && releaseDate.getDayOfMonth() == 1;
    }

    @PrePersist
    void onPrePersist() {
        var now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    void onPreUpdate() {
        this.updatedAt = Instant.now();
    }
}
