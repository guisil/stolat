package app.stolat.notification;

import java.util.Comparator;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.TreeMap;
import java.util.stream.Collectors;

import app.stolat.birthday.AlbumBirthday;
import app.stolat.birthday.BirthdayService;
import app.stolat.birthday.DatePrecision;
import app.stolat.notification.internal.EmailSender;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;

@Service
@Validated
public class NotificationService {

    private final BirthdayService birthdayService;
    private final EmailSender emailSender;
    private final TemplateEngine templateEngine;

    public NotificationService(BirthdayService birthdayService,
                               EmailSender emailSender,
                               TemplateEngine templateEngine) {
        this.birthdayService = birthdayService;
        this.emailSender = emailSender;
        this.templateEngine = templateEngine;
    }

    public void sendDailyDigest(LocalDate date) {
        var birthdays = birthdayService.findBirthdaysOn(date);
        if (birthdays.isEmpty()) {
            return;
        }

        var exact = birthdays.stream()
                .filter(b -> b.getReleaseDatePrecision() == DatePrecision.DAY)
                .map(b -> toItem(b, date))
                .sorted(Comparator.comparing(BirthdayItem::releaseDate))
                .toList();

        var unknownDateByYear = birthdays.stream()
                .filter(b -> b.getReleaseDatePrecision() != DatePrecision.DAY)
                .map(b -> toItem(b, date))
                .sorted(Comparator.comparing(BirthdayItem::artistName, String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(BirthdayItem::albumTitle, String.CASE_INSENSITIVE_ORDER))
                .collect(Collectors.groupingBy(item -> item.releaseDate().getYear(),
                        TreeMap::new, Collectors.toList()));

        var context = new Context();
        context.setVariable("date", date);
        context.setVariable("birthdays", exact);
        context.setVariable("unknownDateByYear", unknownDateByYear);

        var subject = "Album Birthdays — " + date;
        var body = templateEngine.process("birthday-digest", context);

        emailSender.send(subject, body);
    }

    private BirthdayItem toItem(AlbumBirthday birthday, LocalDate date) {
        return new BirthdayItem(
                birthday.getArtistName(),
                birthday.getAlbumTitle(),
                birthday.getReleaseDate(),
                ChronoUnit.YEARS.between(birthday.getReleaseDate(), date),
                birthday.getPlayCount());
    }

    public record BirthdayItem(String artistName, String albumTitle, LocalDate releaseDate, long years,
                               Integer playCount) {
    }
}
