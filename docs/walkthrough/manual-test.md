# Manual Walkthrough / Test

Manual test plan for StoLat. Covers user-facing behavior across all modules.

**Date:** 2026-03-21

---

## 1. Prerequisites

### Start infrastructure

```bash
docker compose up -d       # Start PostgreSQL + Mailpit
```

Verify services are running:
- PostgreSQL: `localhost:5432`
- Mailpit Web UI: `http://localhost:8025`

### Start the application (dev profile)

```bash
mvn spring-boot:run -Dspring-boot.run.profiles=dev
```

### Access the application

- **App:** `http://localhost:8080`
- **Mailpit:** `http://localhost:8025`

---

## 2. Login & Application Startup

- [ ] Application starts without errors
- [ ] Navigating to `http://localhost:8080` redirects to login page
- [ ] Log in with `user` / `stolat`
- [ ] Redirected to Birthdays view (default route)
- [ ] Main layout renders with "StoLat" title in navbar
- [ ] Side navigation has "Birthdays", "Collection", "Missing", and "Stats" links
- [ ] Console shows "Seeding dev data..." log message
- [ ] Console shows "Sending birthday notification on startup" log message

---

## 3. Birthday View (`/`)

- [ ] Page shows "Album Birthdays — Today" heading
- [ ] Grid displays with columns: Artist, Album, Birthday, Year, Source, Plays, Format
- [ ] "Today's Birthday Album" by "Test Artist" appears in the grid
- [ ] Source column shows "MusicBrainz", "Discogs", "Bandcamp", or "Manual"
- [ ] Plays column shows play count (if Last.fm configured and synced)
- [ ] Format column shows "Digital" badges for digital albums
- [ ] "Homogenic" by Bjork shows "Digital, Vinyl"
- [ ] Count label shows number of visible birthdays
- [ ] Date range selector works: All, Today, Last 7 days, Next 7 days, This week,
  Last 30 days, Next 30 days, This month
- [ ] "All" range shows every birthday with total count
- [ ] Source filter dropdown: All sources / MusicBrainz / Discogs / Bandcamp / Manual
- [ ] Source filter narrows the grid and updates the count label
- [ ] Search field filters by artist or album name
- [ ] All columns are sortable

### Last.fm play counts (optional)

> **Setup:** Add Last.fm credentials to `application-dev.properties`:
> ```properties
> stolat.lastfm.api-key=your-api-key
> stolat.lastfm.username=your-username
> ```

- [ ] "Sync Plays" button appears in the toolbar
- [ ] Click "Sync Plays"
- [ ] Notification toast: "Synced play counts for N albums"
- [ ] Plays column populates with play counts
- [ ] Email digest includes play counts ("N plays") for albums with data

---

## 4. Collection View (`/collection`)

- [ ] Click "Collection" in side navigation
- [ ] Page shows "Collection" heading
- [ ] Grid displays with columns: Artist, Album, Birthday, Year, Format
- [ ] Birthday column is empty for year-only dates, shows "MMM dd" for full dates
- [ ] Format filter dropdown: All / Digital / Vinyl
- [ ] All seeded albums visible when "All" selected
- [ ] "Digital" filter shows only digital albums
- [ ] "Vinyl" filter shows only vinyl albums (Pink Floyd, Bjork)
- [ ] Search field filters by artist or album name
- [ ] All columns are sortable
- [ ] Count label shows "N albums"
- [ ] "Scan Collection" button is visible

### Scan a local music folder

> **Setup:** Place a few MusicBrainz-tagged FLAC files in `~/Music/stolat-test/`
> (or adjust `stolat.collection.music-directory` in `application-dev.properties`).

- [ ] Click "Scan Collection" button
- [ ] Notification toast: "Scanning collection..."
- [ ] Albums appear in the grid progressively
- [ ] Albums with MusicBrainz tags: release dates fill in as lookups complete (background)
- [ ] Albums without MusicBrainz tags: imported with year from date tag, show in collection
- [ ] Console shows log entries for each release date lookup
- [ ] Re-scanning does not duplicate albums
- [ ] All scanned albums show "Digital" in Format column

### Scan Discogs collection (optional)

> **Setup:** Add your Discogs credentials to `application-dev.properties`:
> ```properties
> stolat.discogs.username=your-username
> stolat.discogs.token=your-token
> ```

- [ ] "Scan Discogs" button appears when username is configured
- [ ] Click "Scan Discogs" button
- [ ] Notification toast: "Scanning Discogs collection..."
- [ ] Vinyl albums appear in the grid
- [ ] Albums that exist in both collections show "Digital, Vinyl"
- [ ] New vinyl-only albums show "Vinyl"
- [ ] Console shows MusicBrainz search matches for unmatched albums

---

## 5. Missing Birthdays View (`/missing-birthdays`)

- [ ] Click "Missing" in side navigation
- [ ] Page shows "Missing Birthdays" heading
- [ ] Count label shows "N albums without birthdays (X without MBID, Y failed lookup)"
- [ ] Grid displays with columns: Artist, Album, Year, Format, Status, Action
- [ ] Albums without MusicBrainz tags show status "No MusicBrainz ID"
- [ ] Albums with MusicBrainz tags but no release date show "Lookup failed"
- [ ] Status filter dropdown: All / No MusicBrainz ID / Lookup failed
- [ ] Search field filters by artist or album name
- [ ] Default sort is artist → year

### Bandcamp lookup

> **Setup:** Find a Bandcamp URL for one of the albums in the grid
> (e.g., `https://artist.bandcamp.com/album/album-name`).

### MusicBrainz retry (albums with "Lookup failed" status)

- [ ] Albums with "Lookup failed" status show a refresh icon button
- [ ] Click the refresh icon on an album row
- [ ] If MusicBrainz now has data: notification "Found release date: YYYY-MM-DD", album disappears
- [ ] If still no data: notification "MusicBrainz still has no release date for this album"
- [ ] "Retry All Lookups" button retries all failed MusicBrainz lookups
- [ ] Notification shows "Retried N lookups, resolved M"
- [ ] "Re-check 1st-of-Month Dates" shows "Re-checking dates, this can take a while..." and ends with "Updated N release dates"

### Bandcamp lookup

- [ ] All albums show a search icon button for Bandcamp lookup
- [ ] Albums with Discogs ID show a globe icon button for Discogs lookup
- [ ] Click the search icon button on an album row
- [ ] Dialog opens with "Look up on Bandcamp" title
- [ ] URL field is pre-populated with a suggested Bandcamp URL
- [ ] "Search on Bandcamp" link opens Bandcamp search in new tab
- [ ] Hint text explains that suggested URL may not be accurate
- [ ] Adjust URL if needed (using search link to find correct page)
- [ ] Click "Look up"
- [ ] Notification toast: "Found release date: YYYY-MM-DD"
- [ ] Dialog closes, album disappears from the missing birthdays grid
- [ ] Album now appears in the Birthday view with the correct date
- [ ] Navigating back to Missing view preserves search/filter state

---

## 6. Stats View (`/stats`)

- [ ] Click "Stats" in side navigation
- [ ] Page shows "Stats" heading
- [ ] Collection section shows total album count
- [ ] Birthdays section shows total birthday count and breakdown by source
- [ ] Missing Birthdays section shows missing count, "No MusicBrainz ID" count, and "Lookup failed" count
- [ ] Numbers are consistent with Collection, Birthday, and Missing views

---

## 7. Email Notification (Mailpit)

### Startup notification

- [ ] Open Mailpit at `http://localhost:8025`
- [ ] An email with subject "Album Birthdays — {today's date}" is present
- [ ] Email body is HTML with a table listing today's birthday(s), sorted by year (oldest first)
- [ ] Albums without an exact release date (year or month only) are listed below, under "Released in these years, exact date unknown", grouped by year
- [ ] "Today's Birthday Album" by "Test Artist" appears with anniversary years

---

## 8. Format Tracking & Reconciliation

- [ ] Remove a FLAC folder and re-scan — album loses "Digital" format
- [ ] Remove a release from Discogs and re-scan — album loses "Vinyl" format
- [ ] Albums with no remaining formats disappear from "All" view
- [ ] Birthday data is preserved (still shows in Birthday view)

---

## 9. Duplicate Handling

- [ ] Click "Scan Collection" twice — no duplicate albums
- [ ] Click "Scan Discogs" twice — no duplicate albums
- [ ] Albums that match by artist+title across sources get both format badges

---

## 10. Cleanup

```bash
docker compose down          # Stop PostgreSQL + Mailpit
docker compose down -v       # Stop and remove data volumes (fresh start)
```
