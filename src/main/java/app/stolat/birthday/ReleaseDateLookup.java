package app.stolat.birthday;

import java.util.Optional;
import java.util.UUID;

public interface ReleaseDateLookup {

    Optional<ReleaseDate> lookUp(UUID musicBrainzReleaseGroupId);
}
