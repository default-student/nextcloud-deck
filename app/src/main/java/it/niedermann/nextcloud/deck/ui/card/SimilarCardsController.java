package it.niedermann.nextcloud.deck.ui.card;

import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import java.util.List;
import java.util.concurrent.CompletableFuture;

import it.niedermann.nextcloud.deck.R;
import it.niedermann.nextcloud.deck.databinding.ItemSimilarCardBinding;
import it.niedermann.nextcloud.deck.databinding.ViewSimilarCardsBinding;
import it.niedermann.nextcloud.deck.model.internal.CardDuplicateCandidate;

/**
 * Shows existing cards which are similar to the title the user is typing, to avoid creating duplicates.
 * Must be used from the main thread.
 */
public class SimilarCardsController {

    private static final String TAG = SimilarCardsController.class.getSimpleName();
    private static final long DEBOUNCE_MILLIS = 250;

    @Nullable
    private ViewSimilarCardsBinding binding;
    @NonNull
    private final OnSimilarCardClickedListener listener;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable search = this::search;
    @Nullable
    private CompletableFuture<DuplicateCardFinder> finder;
    @NonNull
    private String query = "";
    private int generation = 0;

    public SimilarCardsController(@NonNull ViewSimilarCardsBinding binding, @NonNull OnSimilarCardClickedListener listener) {
        this.binding = binding;
        this.listener = listener;
    }

    /**
     * Sets the index to search in, for example after another account has been selected.
     */
    public void setFinder(@Nullable CompletableFuture<DuplicateCardFinder> finder) {
        this.finder = finder;
        search();
    }

    public void onQueryChanged(@Nullable CharSequence query) {
        this.query = query == null ? "" : query.toString();
        handler.removeCallbacks(search);
        handler.postDelayed(search, DEBOUNCE_MILLIS);
    }

    public void setVisible(boolean visible) {
        if (binding != null) {
            binding.getRoot().setVisibility(visible && binding.similarCardsList.getChildCount() > 0 ? View.VISIBLE : View.GONE);
        }
    }

    public void destroy() {
        handler.removeCallbacks(search);
        binding = null;
    }

    private void search() {
        final int currentGeneration = ++generation;
        if (binding == null || finder == null) {
            return;
        }
        final var currentQuery = query;
        final var context = binding.getRoot().getContext();
        finder.thenApplyAsync(f -> f.find(currentQuery, DuplicateCardFinder.DEFAULT_LIMIT))
                .whenCompleteAsync((matches, throwable) -> {
                    if (binding == null || currentGeneration != generation) {
                        return;
                    }
                    if (throwable != null) {
                        Log.w(TAG, "Could not search for similar cards", throwable);
                        show(List.of());
                    } else {
                        show(matches);
                    }
                }, ContextCompat.getMainExecutor(context));
    }

    private void show(@NonNull List<DuplicateCardFinder.Match> matches) {
        if (binding == null) {
            return;
        }
        final var context = binding.getRoot().getContext();
        binding.similarCardsList.removeAllViews();
        binding.getRoot().setVisibility(matches.isEmpty() ? View.GONE : View.VISIBLE);
        final var inflater = LayoutInflater.from(context);
        for (final var match : matches) {
            final var card = match.card;
            final var item = ItemSimilarCardBinding.inflate(inflater, binding.similarCardsList, true);
            item.title.setText(card.title);
            var subtitle = context.getString(R.string.similar_card_location,
                    card.boardTitle == null ? "" : card.boardTitle,
                    card.stackTitle == null ? "" : card.stackTitle);
            if (card.archived) {
                subtitle = context.getString(R.string.similar_card_location, subtitle, context.getString(R.string.similar_card_archived));
            }
            item.subtitle.setText(subtitle);
            item.getRoot().setOnClickListener(v -> listener.onSimilarCardClicked(card));
        }
    }

    public interface OnSimilarCardClickedListener {
        void onSimilarCardClicked(@NonNull CardDuplicateCandidate card);
    }
}
