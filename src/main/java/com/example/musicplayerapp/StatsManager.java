package com.example.musicplayerapp;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Зберігає статистику прослуховувань у SharedPreferences.
 * Ключ: "stat_<songId>"  → JSON-рядок з назвою, виконавцем і лічильником.
 *
 * Дані зберігаються навіть після видалення треку з пристрою,
 * тому що ми пишемо title/artist разом з лічильником.
 */
public class StatsManager {

    private static final String PREFS_NAME = "music_stats";
    // Формат значення: "<playCount>|<title>|<artist>"
    private static final String SEP = "|";
    private static final String KEY_PREFIX = "stat_";

    private final SharedPreferences prefs;

    public StatsManager(Context context) {
        prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    /** Збільшує лічильник прослуховувань для треку на 1. */
    public void increment(Song song) {
        String key = KEY_PREFIX + song.getId();
        SongStat stat = load(key);
        if (stat == null) {
            stat = new SongStat(song.getId(), song.getTitle(), song.getArtist(), 0);
        }
        // Оновлюємо назву/виконавця на випадок перейменування
        stat = new SongStat(stat.id, song.getTitle(), song.getArtist(), stat.playCount + 1);
        save(key, stat);
    }

    /** Повертає відсортований (за кількістю прослуховувань, desc) список статистики. */
    public List<SongStat> getAllSorted() {
        Map<String, ?> all = prefs.getAll();
        List<SongStat> result = new ArrayList<>();
        for (Map.Entry<String, ?> entry : all.entrySet()) {
            if (!entry.getKey().startsWith(KEY_PREFIX)) continue;
            try {
                SongStat s = parse(entry.getKey(), (String) entry.getValue());
                if (s != null) result.add(s);
            } catch (Exception ignored) {}
        }
        result.sort((a, b) -> Integer.compare(b.playCount, a.playCount));
        return result;
    }

    /** Повертає кількість прослуховувань конкретного треку (0 якщо ще не грав). */
    public int getCount(long songId) {
        SongStat stat = load(KEY_PREFIX + songId);
        return stat != null ? stat.playCount : 0;
    }

    // ─── Приватні хелпери ────────────────────────────────────────────────

    private void save(String key, SongStat stat) {
        String value = stat.playCount + SEP + escapeField(stat.title) + SEP + escapeField(stat.artist);
        prefs.edit().putString(key, value).apply();
    }

    private SongStat load(String key) {
        String value = prefs.getString(key, null);
        if (value == null) return null;
        return parse(key, value);
    }

    private SongStat parse(String key, String value) {
        if (value == null) return null;
        // Розбиваємо тільки перші два SEP (назва / виконавець можуть містити '|')
        int first = value.indexOf(SEP);
        if (first < 0) return null;
        int second = value.indexOf(SEP, first + 1);
        if (second < 0) return null;

        int count   = Integer.parseInt(value.substring(0, first));
        String title  = unescapeField(value.substring(first + 1, second));
        String artist = unescapeField(value.substring(second + 1));
        long id = Long.parseLong(key.substring(KEY_PREFIX.length()));
        return new SongStat(id, title, artist, count);
    }

    // Уникаємо конфлікту з нашим SEP-символом
    private String escapeField(String s) {
        return s == null ? "" : s.replace("\\", "\\\\").replace(SEP, "\\p");
    }
    private String unescapeField(String s) {
        return s == null ? "" : s.replace("\\p", SEP).replace("\\\\", "\\");
    }

    // ─── Модель ──────────────────────────────────────────────────────────

    public static class SongStat {
        public final long   id;
        public final String title;
        public final String artist;
        public final int    playCount;

        public SongStat(long id, String title, String artist, int playCount) {
            this.id        = id;
            this.title     = title;
            this.artist    = artist;
            this.playCount = playCount;
        }
    }
}
