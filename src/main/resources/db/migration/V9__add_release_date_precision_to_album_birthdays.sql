ALTER TABLE album_birthdays ADD COLUMN release_date_precision VARCHAR(10) NOT NULL DEFAULT 'DAY';

-- Year-only dates were stored as January 1st. Bandcamp and manual dates are always complete.
UPDATE album_birthdays SET release_date_precision = 'YEAR'
WHERE EXTRACT(MONTH FROM release_date) = 1
  AND EXTRACT(DAY FROM release_date) = 1
  AND release_date_source NOT IN ('BANDCAMP', 'MANUAL');
