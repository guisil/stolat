package app.stolat.birthday;

import java.time.LocalDate;

public record ReleaseDate(LocalDate date, DatePrecision precision) {

    public static ReleaseDate day(LocalDate date) {
        return new ReleaseDate(date, DatePrecision.DAY);
    }
}
