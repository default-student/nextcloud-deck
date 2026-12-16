package it.niedermann.nextcloud.deck.model.internal;

import androidx.annotation.Nullable;
import androidx.room.Ignore;

/**
 * Lightweight projection of a card used to detect possible duplicates while creating a new card.
 */
public class CardDuplicateCandidate {

    public long localId;
    public long boardLocalId;
    @Nullable
    public String title;
    @Nullable
    public String description;
    @Nullable
    public String stackTitle;
    @Nullable
    public String boardTitle;
    public boolean archived;

    public CardDuplicateCandidate() {
        // Used by Room
    }

    @Ignore
    public CardDuplicateCandidate(long localId, long boardLocalId, @Nullable String title, @Nullable String description,
                                  @Nullable String stackTitle, @Nullable String boardTitle, boolean archived) {
        this.localId = localId;
        this.boardLocalId = boardLocalId;
        this.title = title;
        this.description = description;
        this.stackTitle = stackTitle;
        this.boardTitle = boardTitle;
        this.archived = archived;
    }
}
