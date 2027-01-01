package app.stolat.birthday.internal;

import app.stolat.MainLayout;
import app.stolat.birthday.BirthdayService;
import app.stolat.collection.Album;
import app.stolat.collection.AlbumFormat;
import app.stolat.collection.CollectionService;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import java.util.concurrent.CompletableFuture;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridSortOrder;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.NativeLabel;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.provider.ListDataProvider;
import com.vaadin.flow.data.value.ValueChangeMode;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.server.VaadinSession;
import com.vaadin.flow.server.auth.AnonymousAllowed;

@Route(value = "missing-birthdays", layout = MainLayout.class)
@PageTitle("Missing Birthdays")
@AnonymousAllowed
public class MissingBirthdaysView extends VerticalLayout {

    private static final String ALL = "All";
    private static final String NO_MBID = "No MusicBrainz ID";
    private static final String LOOKUP_FAILED = "Lookup failed";

    private final BirthdayService birthdayService;
    private final CollectionService collectionService;
    private final Grid<Album> grid;
    private final Span countLabel;
    private final Span statusLabel;
    private final TextField searchField;
    private final Select<String> statusFilter;

    public MissingBirthdaysView(BirthdayService birthdayService, CollectionService collectionService) {
        this.birthdayService = birthdayService;
        this.collectionService = collectionService;
        setSizeFull();

        var session = VaadinSession.getCurrent();
        var savedSearch = (String) session.getAttribute("missing.search");
        var savedStatus = (String) session.getAttribute("missing.status");

        var heading = new H2("Missing Birthdays");

        countLabel = new Span();
        statusLabel = new Span();
        statusLabel.addClassName("operation-status");

        statusFilter = new Select<>();
        statusFilter.setItems(ALL, NO_MBID, LOOKUP_FAILED);
        statusFilter.setValue(savedStatus != null ? savedStatus : ALL);
        statusFilter.setLabel("Status");

        searchField = new TextField();
        searchField.setPlaceholder("Search...");
        searchField.setPrefixComponent(VaadinIcon.SEARCH.create());
        searchField.setValueChangeMode(ValueChangeMode.EAGER);

        grid = new Grid<>(Album.class, false);
        grid.setMultiSort(true);
        var artistColumn = grid.addColumn(album -> album.getArtist().getName())
                .setHeader("Artist").setSortable(true);
        grid.addColumn(Album::getTitle).setHeader("Album").setSortable(true);
        var yearColumn = grid.addColumn(album -> album.getReleaseDate() != null ? album.getReleaseDate().getYear() : null)
                .setHeader("Year").setSortable(true).setWidth("90px").setFlexGrow(0)
                .setComparator((a, b) -> {
                    if (a.getReleaseDate() == null && b.getReleaseDate() == null) return 0;
                    if (a.getReleaseDate() == null) return 1;
                    if (b.getReleaseDate() == null) return -1;
                    return Integer.compare(a.getReleaseDate().getYear(), b.getReleaseDate().getYear());
                });
        grid.addComponentColumn(album -> {
            var formats = album.getFormats();
            if (formats.isEmpty()) return new Span();
            var layout = new HorizontalLayout();
            layout.setSpacing(false);
            layout.addClassName("format-icons");
            if (formats.contains(AlbumFormat.DIGITAL)) {
                var icon = VaadinIcon.FILE_SOUND.create();
                icon.addClassName("format-icon");
                icon.setTooltipText("Digital");
                layout.add(icon);
            }
            if (formats.contains(AlbumFormat.VINYL)) {
                var icon = VaadinIcon.DISC.create();
                icon.addClassName("format-icon");
                icon.setTooltipText("Vinyl");
                layout.add(icon);
            }
            return layout;
        }).setHeader("Format").setWidth("80px").setFlexGrow(0);
        grid.addColumn(album -> album.getMusicBrainzId() != null ? LOOKUP_FAILED : NO_MBID)
                .setHeader("Status").setSortable(true).setWidth("200px").setFlexGrow(0);
        grid.addComponentColumn(album -> {
            var actions = new HorizontalLayout();
            actions.setSpacing(false);

            var retryButton = new Button(VaadinIcon.REFRESH.create());
            retryButton.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
            retryButton.setTooltipText("Retry MusicBrainz lookup");
            retryButton.addClickListener(e -> retryMusicBrainzLookup(album));
            actions.add(retryButton);

            if (album.getDiscogsId() != null) {
                var discogsButton = new Button(VaadinIcon.GLOBE.create());
                discogsButton.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
                discogsButton.setTooltipText("Look up on Discogs");
                discogsButton.addClickListener(e -> resolveFromDiscogs(album));
                actions.add(discogsButton);
            }

            var bandcampButton = new Button(VaadinIcon.SEARCH.create());
            bandcampButton.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
            bandcampButton.setTooltipText("Look up on Bandcamp");
            bandcampButton.addClickListener(e -> openBandcampDialog(album));
            actions.add(bandcampButton);

            return actions;
        }).setHeader("").setWidth("140px").setFlexGrow(0).setKey("actions");
        grid.getColumns().forEach(c -> c.setResizable(true));
        grid.sort(GridSortOrder.asc(artistColumn)
                .thenAsc(yearColumn).build());
        grid.setSizeFull();

        refreshGrid();

        if (savedSearch != null && !savedSearch.isEmpty()) {
            searchField.setValue(savedSearch);
            applySearchFilter();
        }

        searchField.addValueChangeListener(event -> {
            session.setAttribute("missing.search", event.getValue());
            applySearchFilter();
        });

        statusFilter.addValueChangeListener(event -> {
            searchField.clear();
            session.setAttribute("missing.status", event.getValue());
            refreshGrid();
        });

        var retryAllButton = new Button("Retry All Lookups", VaadinIcon.REFRESH.create());
        retryAllButton.addClickListener(event -> retryAllMusicBrainzLookups(retryAllButton));
        var upgradeDiscogsButton = new Button("Upgrade Discogs Dates", VaadinIcon.GLOBE.create());
        upgradeDiscogsButton.addClickListener(event -> upgradeDiscogsYearOnlyBirthdays(upgradeDiscogsButton));
        var recheckDatesButton = new Button("Re-check 1st-of-Month Dates", VaadinIcon.CALENDAR.create());
        recheckDatesButton.addClickListener(event -> recheckFirstOfMonthDates(recheckDatesButton));
        var tryBandcampButton = new Button("Try Bandcamp", VaadinIcon.SEARCH.create());
        tryBandcampButton.addClickListener(event -> tryBandcampForAll(tryBandcampButton));

        searchField.setWidth("300px");
        var spacer = new Span();
        var toolbar = new HorizontalLayout(searchField, statusFilter, spacer, retryAllButton, upgradeDiscogsButton, recheckDatesButton, tryBandcampButton, statusLabel);
        toolbar.setWidthFull();
        toolbar.setFlexGrow(1, spacer);
        toolbar.setDefaultVerticalComponentAlignment(Alignment.BASELINE);

        add(heading, countLabel, toolbar, grid);
        setFlexGrow(1, grid);
    }

    private void refreshGrid() {
        var albumIdsWithBirthdays = birthdayService.findAlbumIdsWithBirthdays();
        var releaseDatesByMbid = birthdayService.findReleaseDatesByMusicBrainzId();
        var selectedStatus = statusFilter != null ? statusFilter.getValue() : ALL;

        var allMissing = collectionService.findAllActiveAlbums().stream()
                .filter(album -> !albumIdsWithBirthdays.contains(album.getId()))
                .filter(album -> album.getMusicBrainzId() == null
                        || !releaseDatesByMbid.containsKey(album.getMusicBrainzId()))
                .toList();

        var noMbidCount = allMissing.stream().filter(a -> a.getMusicBrainzId() == null).count();
        var failedCount = allMissing.size() - noMbidCount;

        var missingAlbums = allMissing.stream()
                .filter(album -> switch (selectedStatus) {
                    case NO_MBID -> album.getMusicBrainzId() == null;
                    case LOOKUP_FAILED -> album.getMusicBrainzId() != null;
                    default -> true;
                })
                .toList();

        countLabel.setText(missingAlbums.size() + " albums without birthdays ("
                + noMbidCount + " without MBID, " + failedCount + " failed lookup)");
        grid.setItems(new ListDataProvider<>(missingAlbums));
    }

    private void openBandcampDialog(Album album) {
        var dialog = new Dialog();
        dialog.setHeaderTitle("Look up on Bandcamp");

        var artistName = album.getArtist().getName();
        var albumTitle = album.getTitle();

        var storedUrl = album.getBandcampUrl();
        var urlField = new TextField("Bandcamp URL");
        urlField.setPlaceholder("https://artist.bandcamp.com/album/...");
        urlField.setValue(storedUrl != null
                ? BandcampUrlSuggester.combineBaseWithAlbumSlug(storedUrl, albumTitle)
                : BandcampUrlSuggester.suggestAlbumUrl(artistName, albumTitle));
        urlField.setWidthFull();

        var searchLink = new Anchor(
                BandcampUrlSuggester.searchUrl(artistName, albumTitle),
                "Search on Bandcamp");
        searchLink.setTarget("_blank");

        var noteText = storedUrl != null
                ? "URL found in audio file comment tag. Edit if incorrect."
                : "Suggested URL may not be accurate. Use the search link to find the correct page.";
        var note = new NativeLabel(noteText);
        note.addClassName("hint-text");

        var lookupButton = new Button("Look up");
        lookupButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        lookupButton.addClickListener(event -> {
            var url = urlField.getValue().trim();
            if (url.isEmpty()) return;

            if (!BandcampLookup.isValidUrl(url)) {
                urlField.setErrorMessage("Must be a Bandcamp album URL (https://artist.bandcamp.com/album/...)");
                urlField.setInvalid(true);
                return;
            }

            lookupButton.setEnabled(false);
            lookupButton.setText("Looking up...");
            urlField.setInvalid(false);

            var result = birthdayService.resolveReleaseDateFromBandcamp(
                    album.getId(), album.getTitle(), album.getArtist().getName(), url);

            if (result.isPresent()) {
                var birthday = result.get();
                collectionService.updateAlbumReleaseDateById(album.getId(), birthday.getReleaseDate());
                Notification.show("Found release date: " + birthday.getReleaseDate());
                dialog.close();
                searchField.clear();
                refreshGrid();
            } else {
                Notification.show("Could not find release date on Bandcamp");
                lookupButton.setEnabled(true);
                lookupButton.setText("Look up");
            }
        });

        var content = new VerticalLayout(urlField, searchLink, note);
        content.setPadding(false);
        dialog.add(content);
        dialog.getFooter().add(new Button("Cancel", e -> dialog.close()), lookupButton);
        dialog.open();
    }

    private void resolveFromDiscogs(Album album) {
        if (album.getDiscogsId() == null) {
            Notification.show("No Discogs ID for this album");
            return;
        }
        var result = birthdayService.resolveReleaseDateFromDiscogs(
                album.getId(), album.getTitle(), album.getArtist().getName(), album.getDiscogsId());

        if (result.isPresent()) {
            var birthday = result.get();
            collectionService.updateAlbumReleaseDateById(album.getId(), birthday.getReleaseDate());
            Notification.show("Found release date: " + birthday.getReleaseDate());
            searchField.clear();
            refreshGrid();
        } else {
            Notification.show("Could not find release date on Discogs");
        }
    }

    private void upgradeDiscogsYearOnlyBirthdays(Button button) {
        button.setEnabled(false);
        button.setText("Upgrading...");
        statusLabel.setText("Upgrading Discogs dates...");
        var ui = UI.getCurrent();

        CompletableFuture.runAsync(() -> {
            var upgraded = birthdayService.upgradeDiscogsYearOnlyBirthdays();
            for (var birthday : upgraded) {
                if (birthday.getAlbumId() != null) {
                    collectionService.updateAlbumReleaseDateById(birthday.getAlbumId(), birthday.getReleaseDate());
                }
            }
            ui.access(() -> {
                statusLabel.setText("Upgraded " + upgraded.size() + " Discogs dates");
                searchField.clear();
                refreshGrid();
                button.setEnabled(true);
                button.setText("Upgrade Discogs Dates");
            });
        }).exceptionally(ex -> {
            ui.access(() -> {
                statusLabel.setText("Discogs upgrade failed: " + ex.getMessage());
                button.setEnabled(true);
                button.setText("Upgrade Discogs Dates");
            });
            return null;
        });
    }

    private void recheckFirstOfMonthDates(Button button) {
        button.setEnabled(false);
        button.setText("Re-checking...");
        statusLabel.setText("Re-checking dates, this can take a while...");
        var ui = UI.getCurrent();

        CompletableFuture.runAsync(() -> {
            var updated = birthdayService.recheckFirstOfMonthDates();
            for (var birthday : updated) {
                if (birthday.getAlbumId() != null) {
                    collectionService.updateAlbumReleaseDateById(birthday.getAlbumId(), birthday.getReleaseDate());
                }
            }
            ui.access(() -> {
                statusLabel.setText("Updated " + updated.size() + " release dates");
                button.setEnabled(true);
                button.setText("Re-check 1st-of-Month Dates");
            });
        }).exceptionally(ex -> {
            ui.access(() -> {
                statusLabel.setText("Re-check failed: " + ex.getMessage());
                button.setEnabled(true);
                button.setText("Re-check 1st-of-Month Dates");
            });
            return null;
        });
    }

    private void tryBandcampForAll(Button button) {
        var albumIdsWithBirthdays = birthdayService.findAlbumIdsWithBirthdays();

        var missingAlbums = collectionService.findAllActiveAlbums().stream()
                .filter(album -> !albumIdsWithBirthdays.contains(album.getId()))
                .toList();

        if (missingAlbums.isEmpty()) {
            Notification.show("No missing albums to try");
            return;
        }

        int total = missingAlbums.size();
        button.setEnabled(false);
        button.setText("Trying...");
        statusLabel.setText("Bandcamp: 0 / " + total + "...");
        var ui = UI.getCurrent();

        CompletableFuture.runAsync(() -> {
            int resolved = 0;
            int failed = 0;
            for (int i = 0; i < missingAlbums.size(); i++) {
                if (i > 0) {
                    try {
                        Thread.sleep(1000);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }
                var album = missingAlbums.get(i);
                var result = album.getBandcampUrl() != null
                        ? birthdayService.resolveReleaseDateFromBandcamp(
                                album.getId(), album.getTitle(), album.getArtist().getName(),
                                BandcampUrlSuggester.combineBaseWithAlbumSlug(album.getBandcampUrl(), album.getTitle()))
                        : birthdayService.tryBandcampFromSuggestedUrl(
                                album.getId(), album.getTitle(), album.getArtist().getName());
                if (result.isPresent()) {
                    collectionService.updateAlbumReleaseDateById(album.getId(), result.get().getReleaseDate());
                    resolved++;
                } else {
                    failed++;
                }
                int r = resolved;
                int done = i + 1;
                ui.access(() -> statusLabel.setText("Bandcamp: " + done + " / " + total + " (" + r + " resolved)"));
            }
            int r = resolved;
            int f = failed;
            ui.access(() -> {
                statusLabel.setText("Bandcamp done: " + r + " resolved, " + f + " failed");
                searchField.clear();
                refreshGrid();
                button.setEnabled(true);
                button.setText("Try Bandcamp");
            });
        }).exceptionally(ex -> {
            ui.access(() -> {
                statusLabel.setText("Bandcamp batch failed: " + ex.getMessage());
                button.setEnabled(true);
                button.setText("Try Bandcamp");
            });
            return null;
        });
    }

    private void retryAllMusicBrainzLookups(Button button) {
        if (collectionService.isScanInProgress()) {
            Notification.show("A scan is in progress — please wait until it finishes");
            return;
        }
        var albumIdsWithBirthdays = birthdayService.findAlbumIdsWithBirthdays();
        var releaseDatesByMbid = birthdayService.findReleaseDatesByMusicBrainzId();

        var missingAlbums = collectionService.findAllActiveAlbums().stream()
                .filter(album -> !albumIdsWithBirthdays.contains(album.getId()))
                .filter(album -> album.getMusicBrainzId() == null
                        || !releaseDatesByMbid.containsKey(album.getMusicBrainzId()))
                .toList();

        int total = missingAlbums.size();
        button.setEnabled(false);
        button.setText("Retrying...");
        statusLabel.setText("MusicBrainz retry: 0 / " + total + "...");
        var ui = UI.getCurrent();

        CompletableFuture.runAsync(() -> {
            int resolved = 0;
            int skipped = 0;
            for (int i = 0; i < missingAlbums.size(); i++) {
                var album = missingAlbums.get(i);
                if (album.getMusicBrainzId() == null) {
                    skipped++;
                } else {
                    var result = birthdayService.resolveReleaseDate(album.getId(), album.getTitle(),
                            album.getArtist().getName(), album.getMusicBrainzId());
                    if (result.isPresent()) {
                        collectionService.updateAlbumReleaseDate(album.getMusicBrainzId(), result.get().getReleaseDate());
                        resolved++;
                    }
                }
                int r = resolved;
                int done = i + 1;
                ui.access(() -> statusLabel.setText("MusicBrainz retry: " + done + " / " + total + " (" + r + " resolved)"));
            }
            int r = resolved;
            int sk = skipped;
            ui.access(() -> {
                var msg = "MusicBrainz retry done: " + r + " resolved"
                        + (sk > 0 ? ", " + sk + " skipped (no MBID)" : "");
                statusLabel.setText(msg);
                searchField.clear();
                refreshGrid();
                button.setEnabled(true);
                button.setText("Retry All Lookups");
            });
        }).exceptionally(ex -> {
            ui.access(() -> {
                statusLabel.setText("Retry failed: " + ex.getMessage());
                button.setEnabled(true);
                button.setText("Retry All Lookups");
            });
            return null;
        });
    }

    private void retryMusicBrainzLookup(Album album) {
        if (collectionService.isScanInProgress()) {
            Notification.show("A scan is in progress — please wait until it finishes");
            return;
        }
        if (album.getMusicBrainzId() == null) {
            Notification.show("No MusicBrainz ID — re-scan your collection after tagging the files");
            return;
        }
        var result = birthdayService.resolveReleaseDate(album.getId(), album.getTitle(),
                album.getArtist().getName(), album.getMusicBrainzId());

        if (result.isPresent()) {
            var birthday = result.get();
            collectionService.updateAlbumReleaseDate(album.getMusicBrainzId(), birthday.getReleaseDate());
            Notification.show("Found release date: " + birthday.getReleaseDate());
            searchField.clear();
            refreshGrid();
        } else {
            Notification.show("MusicBrainz still has no release date for this album");
        }
    }

    @SuppressWarnings("unchecked")
    private void applySearchFilter() {
        var dp = grid.getDataProvider();
        if (dp instanceof ListDataProvider<?>) {
            var listDataProvider = (ListDataProvider<Album>) dp;
            listDataProvider.clearFilters();
            var filterText = searchField.getValue().trim().toLowerCase();
            if (!filterText.isEmpty()) {
                listDataProvider.addFilter(album ->
                        album.getArtist().getName().toLowerCase().contains(filterText) ||
                        album.getTitle().toLowerCase().contains(filterText));
            }
        }
    }
}
