package studio.tingye.watch;

import android.content.SharedPreferences;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** Small offline deck. Only eight prompts are kept in the active round. */
final class Deck {
    static final int ROUND_SIZE = 8;
    private static final long MINUTE = 60_000L;
    private static final long DAY = 24L * 60 * MINUTE;
    private static final long[] INTERVAL = {2 * MINUTE, DAY, 3 * DAY, 7 * DAY, 14 * DAY, 30 * DAY, 60 * DAY};

    static final class Card {
        final String word;
        final String meaning;
        final String hint;
        final String id;
        long due;
        int level;

        Card(String line, SharedPreferences prefs) {
            String[] columns = line.split(" ", 3);
            word = columns[0];
            meaning = columns[1];
            hint = columns[2];
            id = word.replace("\u0301", "");
            due = prefs.getLong(id, 0);
            level = prefs.getInt("level:" + id, 0);
        }
    }

    private final SharedPreferences prefs;
    private final List<Card> cards = new ArrayList<>();
    private final List<Card> round = new ArrayList<>();
    private int cursor;
    private int correct;

    Deck(InputStream in, SharedPreferences prefs, long now) throws IOException {
        this.prefs = prefs;
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) cards.add(new Card(line, prefs));
        }
        for (String id : prefs.getString("round", "").split(",")) {
            for (Card card : cards) {
                if (id.equals(card.id)) {
                    round.add(card);
                    break;
                }
            }
        }
        cursor = prefs.getInt("cursor", 0);
        correct = prefs.getInt("correct", 0);
        if (round.isEmpty() || cursor > round.size() || finished()) startRound(now);
    }

    void startRound(long now) {
        round.clear();
        cursor = 0;
        correct = 0;
        // Overdue reviews come first. Equal-priority new cards retain textbook order.
        List<Card> available = new ArrayList<>();
        for (Card card : cards) if (card.due <= now) available.add(card);
        Collections.sort(available, Comparator.comparingLong(c -> c.due == 0 ? Long.MAX_VALUE : c.due));
        round.addAll(available.subList(0, Math.min(available.size(), ROUND_SIZE)));
        StringBuilder ids = new StringBuilder();
        for (Card card : round) {
            if (ids.length() > 0) ids.append(',');
            ids.append(card.id);
        }
        prefs.edit().putString("round", ids.toString()).putInt("cursor", 0).putInt("correct", 0).apply();
    }

    void rate(boolean known, long now) {
        if (finished()) return;
        Card card = current();
        card.level = known ? Math.min(card.level + 1, INTERVAL.length - 1) : 0;
        card.due = now + INTERVAL[card.level];
        if (known) correct++;
        cursor++;
        prefs.edit().putLong(card.id, card.due).putInt("level:" + card.id, card.level)
                .putInt("cursor", cursor).putInt("correct", correct).apply();
    }

    Card current() { return round.get(cursor); }
    boolean finished() { return cursor == round.size(); }
    int position() { return cursor; }
    int count() { return round.size(); }
    int correct() { return correct; }

    long nextDue() {
        long earliest = Long.MAX_VALUE;
        for (Card card : cards) earliest = Math.min(earliest, card.due);
        return earliest;
    }
}
