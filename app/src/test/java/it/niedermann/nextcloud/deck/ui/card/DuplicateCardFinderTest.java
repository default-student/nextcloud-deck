package it.niedermann.nextcloud.deck.ui.card;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import it.niedermann.nextcloud.deck.model.internal.CardDuplicateCandidate;

public class DuplicateCardFinderTest {

    private static CardDuplicateCandidate card(long id, String title, String description, boolean archived) {
        return new CardDuplicateCandidate(id, 1, title, description, "To Do", "Haushalt", archived);
    }

    private static List<Long> ids(List<DuplicateCardFinder.Match> matches) {
        return matches.stream().map(m -> m.card.localId).collect(Collectors.toList());
    }

    private final DuplicateCardFinder finder = new DuplicateCardFinder(Arrays.asList(
            card(1, "Steuererklärung 2026 abgeben", null, false),
            card(2, "Rechnungen vom Zahnarzt bezahlen", null, false),
            card(3, "Fahrrad reparieren", "Hinterreifen ist platt, Schlauch kaufen", false),
            card(4, "Müll rausbringen", null, true),
            card(5, "Einkaufen", "Milch, Brot, Butter", false)
    ));

    @Test
    public void normalizesCaseAccentsStopWordsAndStems() {
        assertEquals(Arrays.asList("mull", "rausbring"), List.copyOf(DuplicateCardFinder.keywords("Den Müll rausbringen!")));
        assertEquals(List.of("rechnung"), List.copyOf(DuplicateCardFinder.keywords("Rechnungen")));
        assertEquals(List.of("strass"), List.copyOf(DuplicateCardFinder.keywords("Straße")));
        assertEquals(List.of("strass"), List.copyOf(DuplicateCardFinder.keywords("Strasse")));
        assertEquals(List.of("2026"), List.copyOf(DuplicateCardFinder.keywords("in 2026")));
    }

    @Test
    public void findsExactAndInflectedWords() {
        assertEquals(List.of(2L), ids(finder.find("Rechnung Zahnarzt", 5)));
    }

    @Test
    public void findsWordWhileTyping() {
        assertEquals(List.of(3L), ids(finder.find("Fahrr", 5)));
    }

    @Test
    public void findsPartsOfGermanCompoundWords() {
        assertEquals(List.of(1L), ids(finder.find("Erklärung Steuer", 5)));
    }

    @Test
    public void toleratesTypos() {
        assertEquals(List.of(3L), ids(finder.find("Fahrad repariren", 5)));
    }

    @Test
    public void usesDescriptionWithLowerWeight() {
        final var matches = finder.find("Milch Brot", 5);
        assertEquals(List.of(5L), ids(matches));
        assertTrue(matches.get(0).score < 1d);
    }

    @Test
    public void includesArchivedCards() {
        final var matches = finder.find("Müll", 5);
        assertEquals(List.of(4L), ids(matches));
        assertTrue(matches.get(0).card.archived);
    }

    @Test
    public void ignoresUnrelatedAndStopWordOnlyInput() {
        assertTrue(finder.find("Urlaub planen", 5).isEmpty());
        assertTrue(finder.find("der die das", 5).isEmpty());
        assertTrue(finder.find("", 5).isEmpty());
    }

    @Test
    public void levenshteinStopsEarly() {
        assertEquals(1, DuplicateCardFinder.levenshtein("fahrad", "fahrrad", 2));
        assertEquals(3, DuplicateCardFinder.levenshtein("abc", "xyzabc", 2));
    }
}
