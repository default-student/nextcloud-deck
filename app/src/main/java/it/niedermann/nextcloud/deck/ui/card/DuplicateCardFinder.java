package it.niedermann.nextcloud.deck.ui.card;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.VisibleForTesting;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

import it.niedermann.nextcloud.deck.model.internal.CardDuplicateCandidate;

/**
 * Finds existing cards which are probably the same as a card the user is about to create.
 * <p>
 * Algorithm:
 * <ol>
 *     <li>Normalize text: lower case, strip accents (ä → a, ß → ss), split on everything that is not a letter or digit</li>
 *     <li>Drop German and English stop words and very short tokens, apply a light suffix stemmer</li>
 *     <li>For every query keyword find the best matching word in title and description:
 *     exact = 1.0, prefix = 0.8, part of a compound word = 0.7, typo (Levenshtein 1 from 5 chars, 2 from 8 chars) = 0.6.
 *     Matches in the description count 60 % of matches in the title.</li>
 *     <li>The score of a card is the average over all query keywords. Cards below {@link #MIN_SCORE} are hidden.</li>
 * </ol>
 * The class is immutable after construction and therefore safe to use from a background thread.
 */
public class DuplicateCardFinder {

    public static final int DEFAULT_LIMIT = 5;
    @VisibleForTesting
    static final double MIN_SCORE = 0.5;
    private static final double DESCRIPTION_WEIGHT = 0.6;
    private static final int MAX_DESCRIPTION_LENGTH = 2_000;

    private static final Pattern COMBINING_MARKS = Pattern.compile("\\p{M}+");
    private static final Pattern NON_ALPHANUMERIC = Pattern.compile("[^\\p{L}\\p{N}]+");
    private static final Set<String> STOP_WORDS = new HashSet<>(Arrays.asList(
            // German
            "aber", "alle", "als", "also", "am", "an", "auch", "auf", "aus", "bei", "beim", "bin", "bis", "bitte", "da", "das",
            "dass", "dem", "den", "der", "des", "die", "dies", "diese", "dieser", "doch", "dort", "du", "durch", "ein", "eine",
            "einem", "einen", "einer", "eines", "er", "es", "fur", "gegen", "hat", "habe", "haben", "ich", "ihr", "im", "in",
            "ist", "ja", "jetzt", "kann", "kein", "mal", "man", "mehr", "mit", "muss", "nach", "neu", "neue", "nicht", "noch",
            "nur", "ob", "oder", "ohne", "sich", "sie", "sind", "so", "uber", "um", "und", "uns", "unter", "vom", "von", "vor",
            "war", "was", "wenn", "wie", "wir", "wird", "zu", "zum", "zur",
            // English
            "a", "about", "after", "all", "also", "an", "and", "are", "as", "at", "be", "but", "by", "can", "do", "for", "from",
            "has", "have", "how", "if", "in", "into", "is", "it", "its", "new", "not", "of", "on", "or", "our", "so", "some",
            "that", "the", "their", "then", "there", "this", "to", "up", "was", "we", "what", "when", "with", "you", "your"
    ));
    /**
     * Ordered longest first, so that the most specific suffix wins.
     */
    private static final String[] SUFFIXES = {"ungen", "ings", "ern", "ing", "en", "er", "es", "em", "ed", "e", "n", "s"};

    @NonNull
    private final List<IndexedCard> index;

    public DuplicateCardFinder(@NonNull Collection<CardDuplicateCandidate> candidates) {
        final var index = new ArrayList<IndexedCard>(candidates.size());
        for (final var candidate : candidates) {
            final var titleTokens = keywords(candidate.title);
            if (titleTokens.isEmpty() && (candidate.description == null || candidate.description.isBlank())) {
                continue;
            }
            final var description = candidate.description == null
                    ? null
                    : candidate.description.substring(0, Math.min(candidate.description.length(), MAX_DESCRIPTION_LENGTH));
            final var descriptionTokens = keywords(description);
            descriptionTokens.removeAll(titleTokens);
            index.add(new IndexedCard(candidate, titleTokens.toArray(new String[0]), descriptionTokens.toArray(new String[0])));
        }
        this.index = index;
    }

    /**
     * @return up to {@code limit} cards sorted by relevance, best match first
     */
    @NonNull
    public List<Match> find(@Nullable CharSequence query, int limit) {
        final var queryTokens = keywords(query == null ? null : query.toString());
        if (queryTokens.isEmpty() || limit <= 0) {
            return new ArrayList<>(0);
        }

        final var matches = new ArrayList<Match>();
        for (final var card : index) {
            double sum = 0;
            for (final var queryToken : queryTokens) {
                final double titleScore = bestTokenScore(queryToken, card.titleTokens);
                final double descriptionScore = titleScore >= 1d ? 0d : bestTokenScore(queryToken, card.descriptionTokens) * DESCRIPTION_WEIGHT;
                sum += Math.max(titleScore, descriptionScore);
            }
            final double score = sum / queryTokens.size();
            if (score >= MIN_SCORE) {
                matches.add(new Match(card.candidate, score));
            }
        }

        matches.sort(Comparator
                .comparingDouble((Match m) -> m.score).reversed()
                .thenComparing(m -> m.card.archived)
                .thenComparingInt(m -> m.card.title == null ? Integer.MAX_VALUE : m.card.title.length()));
        return matches.size() > limit ? new ArrayList<>(matches.subList(0, limit)) : matches;
    }

    @VisibleForTesting
    static double bestTokenScore(@NonNull String queryToken, @NonNull String[] tokens) {
        double best = 0;
        for (final var token : tokens) {
            final double score = tokenScore(queryToken, token);
            if (score > best) {
                best = score;
                if (best >= 1d) {
                    break;
                }
            }
        }
        return best;
    }

    @VisibleForTesting
    static double tokenScore(@NonNull String queryToken, @NonNull String token) {
        if (queryToken.equals(token)) {
            return 1d;
        }
        // The user is probably still typing this word
        if (token.startsWith(queryToken) && queryToken.length() >= 3) {
            return 0.8;
        }
        // German compound words: "steuer" ⊂ "steuererklarung", "erklarung" ⊂ "steuererklarung"
        if (queryToken.length() >= 5 && token.contains(queryToken)) {
            return 0.7;
        }
        if (token.length() >= 5 && queryToken.contains(token)) {
            return 0.7;
        }
        final int allowedTypos = queryToken.length() >= 8 ? 2 : queryToken.length() >= 5 ? 1 : 0;
        if (allowedTypos > 0 && levenshtein(queryToken, token, allowedTypos) <= allowedTypos) {
            return 0.6;
        }
        return 0d;
    }

    /**
     * @return keywords of the given text, in order of appearance, without duplicates
     */
    @VisibleForTesting
    @NonNull
    static LinkedHashSet<String> keywords(@Nullable String text) {
        final var result = new LinkedHashSet<String>();
        if (text == null || text.isBlank()) {
            return result;
        }
        final String normalized = COMBINING_MARKS
                .matcher(Normalizer.normalize(text.toLowerCase(Locale.ROOT).replace("ß", "ss"), Normalizer.Form.NFD))
                .replaceAll("");
        for (final var rawToken : NON_ALPHANUMERIC.split(normalized)) {
            if (rawToken.isEmpty() || STOP_WORDS.contains(rawToken)) {
                continue;
            }
            final boolean isNumber = rawToken.chars().allMatch(Character::isDigit);
            if (isNumber ? rawToken.length() < 2 : rawToken.length() < 3) {
                continue;
            }
            result.add(isNumber ? rawToken : stem(rawToken));
        }
        return result;
    }

    @VisibleForTesting
    @NonNull
    static String stem(@NonNull String token) {
        for (final var suffix : SUFFIXES) {
            if (token.endsWith(suffix) && token.length() - suffix.length() >= 4) {
                final var stem = token.substring(0, token.length() - suffix.length());
                // "Rechnungen" → "rechnung" instead of "rechn"
                return "ungen".equals(suffix) ? stem + "ung" : stem;
            }
        }
        return token;
    }

    /**
     * Levenshtein distance with early exit once {@code max} is exceeded.
     *
     * @return the distance, or {@code max + 1} if it is larger than {@code max}
     */
    @VisibleForTesting
    static int levenshtein(@NonNull String a, @NonNull String b, int max) {
        if (Math.abs(a.length() - b.length()) > max) {
            return max + 1;
        }
        int[] previous = new int[b.length() + 1];
        int[] current = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) {
            previous[j] = j;
        }
        for (int i = 1; i <= a.length(); i++) {
            current[0] = i;
            int rowMin = current[0];
            for (int j = 1; j <= b.length(); j++) {
                final int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                current[j] = Math.min(Math.min(current[j - 1] + 1, previous[j] + 1), previous[j - 1] + cost);
                rowMin = Math.min(rowMin, current[j]);
            }
            if (rowMin > max) {
                return max + 1;
            }
            final int[] swap = previous;
            previous = current;
            current = swap;
        }
        return Math.min(previous[b.length()], max + 1);
    }

    public static class Match {
        @NonNull
        public final CardDuplicateCandidate card;
        public final double score;

        Match(@NonNull CardDuplicateCandidate card, double score) {
            this.card = card;
            this.score = score;
        }
    }

    private static class IndexedCard {
        @NonNull
        final CardDuplicateCandidate candidate;
        @NonNull
        final String[] titleTokens;
        @NonNull
        final String[] descriptionTokens;

        IndexedCard(@NonNull CardDuplicateCandidate candidate, @NonNull String[] titleTokens, @NonNull String[] descriptionTokens) {
            this.candidate = candidate;
            this.titleTokens = titleTokens;
            this.descriptionTokens = descriptionTokens;
        }
    }
}
