package com.galvan.volvisionmods;

import android.content.Context;
import android.util.Log;

import org.json.JSONArray;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.zip.CRC32;

/**
 * The game's own words in the chosen language. Unreal looks for Content/Localization/Game/en/Game.locres next to its packages and shows
 * what is in there instead of the words in them. GALVAN brings no such file (English only), so ours is put there before each start:
 * made from assets/gametext/&lt;language&gt;.json, a list of [namespace, key, English, translation]. English, or no list: it is removed.
 *
 * Letters: the game's main font (Barlow Condensed) has Latin ones only. For the others the phone's own font is put where Unreal looks
 * last, LastResort.ttf in the folder whose files go before the game's (runtime/src/k32_file.c, game_overlay); w64_jit.c last_font()
 * switches that step on, which is off in a finished game.
 */
final class GameText {
    private GameText() { }

    static void install(Context c, File game, File user, String language) {
        /* the player's own folder (GameFinder) stays as it is: then they go into the folder whose files go before the game's */
        boolean ours = game.getAbsolutePath().contains("/Android/");
        File over = new File(user, "game_overlay/Galvan/Content/Localization/Game");
        if (ours) { new File(over, "en/Game.locres").delete(); new File(over, "Game.locmeta").delete(); }
        File dir = ours ? new File(game, "Galvan/Content/Localization/Game") : over;
        File font = new File(user, "game_overlay/Engine/Content/SlateDebug/Fonts/LastResort.ttf");
        try {
            List<String[]> rows = "en".equals(language) ? null : read(c, language);
            if (rows == null || rows.isEmpty()) {
                new File(dir, "en/Game.locres").delete();
                new File(dir, "Game.locmeta").delete();
                font.delete();
                return;
            }
            write(new File(dir, "Game.locmeta"), locmeta());
            write(new File(dir, "en/Game.locres"), locres(rows));
            font(font, language);
        } catch (Exception e) { Log.w("WDRecomp", "game text: " + e); }
    }

    private static List<String[]> read(Context c, String language) throws Exception {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        try (InputStream in = c.getAssets().open("gametext/" + language + ".json")) { copy(in, o); }
        catch (java.io.FileNotFoundException none) { return null; }
        JSONArray a = new JSONArray(new String(o.toByteArray(), StandardCharsets.UTF_8));
        List<String[]> rows = new ArrayList<>();
        for (int i = 0; i < a.length(); i++) {
            JSONArray r = a.getJSONArray(i);
            rows.add(new String[] { r.getString(0), r.getString(1), r.getString(2), r.getString(3) });
        }
        return rows;
    }
    /** The font of the phone for the letters that the game has none for; null: the game's own do (or none is needed). */
    private static String[] fonts(String language) {
        String n;
        switch (language) {
            case "hi": n = "Devanagari"; break;
            case "ta": n = "Tamil"; break;
            case "pa": n = "Gurmukhi"; break;
            case "ar": case "fa":
                return new String[] { "NotoNaskhArabicUI-Regular.ttf", "NotoNaskhArabic-Regular.ttf", "NotoSansArabicUI-VF.ttf", "NotoSansArabic-VF.ttf", "DroidNaskh-Regular.ttf" };
            case "ru": case "tr": case "pt": case "es": case "es-419": case "fil": case "id":
                return new String[] { "Roboto-Regular.ttf", "RobotoStatic-Regular.ttf", "NotoSans-Regular.ttf", "DroidSans.ttf" };
            default: return null;
        }
        return new String[] { "NotoSans" + n + "UI-VF.ttf", "NotoSans" + n + "-VF.ttf", "NotoSans" + n + "UI-Regular.otf", "NotoSans" + n + "-Regular.otf",
                "NotoSans" + n + "UI-Regular.ttf", "NotoSans" + n + "-Regular.ttf" };
    }
    private static void font(File to, String language) throws IOException {
        String[] names = fonts(language);
        if (names != null) for (String n : names) {
            File f = new File("/system/fonts", n);
            if (!f.canRead()) continue;
            if (to.length() == f.length()) return;
            to.getParentFile().mkdirs();
            try (InputStream in = new FileInputStream(f); OutputStream out = new FileOutputStream(to)) { copy(in, out); }
            return;
        }
        if (names != null) Log.w("WDRecomp", "game text: no font for " + language + " on this phone");
        to.delete();
    }
    private static void copy(InputStream in, OutputStream out) throws IOException {
        byte[] b = new byte[1 << 16];
        for (int n; (n = in.read(b)) > 0; ) out.write(b, 0, n);
    }
    private static void write(File f, byte[] b) throws IOException {
        f.getParentFile().mkdirs();
        try (OutputStream o = new FileOutputStream(f)) { o.write(b); }
    }

    /* ---- Unreal's file formats ---- */
    private static final class Out {
        final ByteArrayOutputStream o = new ByteArrayOutputStream();
        private void put(ByteBuffer b) { o.write(b.array(), 0, b.capacity()); }
        void i32(int v) { put(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(0, v)); }
        void i64(long v) { put(ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putLong(0, v)); }
        /** length with the 0 at the end; negative: UTF-16 */
        void str(String s) {
            if (s.isEmpty()) { i32(0); return; }
            boolean ascii = true;
            for (int i = 0; i < s.length(); i++) ascii &= s.charAt(i) < 128;
            byte[] b = s.getBytes(ascii ? StandardCharsets.US_ASCII : StandardCharsets.UTF_16LE);
            i32(ascii ? s.length() + 1 : -(s.length() + 1));
            o.write(b, 0, b.length);
            o.write(0); if (!ascii) o.write(0);
        }
    }
    /** Unreal's checksum of the English words (FCrc::StrCrc32: each character as four bytes): the game takes only what fits its own. */
    static int hash(String s) {
        CRC32 c = new CRC32();
        for (int i = 0; i < s.length(); i++) { char k = s.charAt(i); c.update(k & 255); c.update(k >> 8); c.update(0); c.update(0); }
        return (int) c.getValue();
    }
    static byte[] locres(List<String[]> rows) {
        LinkedHashMap<String, List<String[]>> spaces = new LinkedHashMap<>();
        HashMap<String, Integer> number = new HashMap<>();
        List<String> shown = new ArrayList<>();
        for (String[] r : rows) {
            spaces.computeIfAbsent(r[0], k -> new ArrayList<>()).add(r);
            if (!number.containsKey(r[3])) { number.put(r[3], shown.size()); shown.add(r[3]); }
        }
        Out b = new Out();
        b.i32(spaces.size());
        for (java.util.Map.Entry<String, List<String[]>> n : spaces.entrySet()) {
            b.str(n.getKey());
            b.i32(n.getValue().size());
            for (String[] r : n.getValue()) { b.str(r[1]); b.i32(hash(r[2])); b.i32(number.get(r[3])); }
        }
        Out f = new Out();
        f.i32(0x7574140E); f.i32(0xFC034A67); f.i32(0x9D90154A); f.i32(0x1B7F37C3);
        f.o.write(1);                                            // version 1: all words once, at the end
        f.i64(25 + b.o.size());
        f.o.write(b.o.toByteArray(), 0, b.o.size());
        f.i32(shown.size());
        for (String s : shown) f.str(s);
        return f.o.toByteArray();
    }
    static byte[] locmeta() {
        Out f = new Out();
        f.i32(0xA14CEE4F); f.i32(0x83554868); f.i32(0xBD464C6C); f.i32(0x7C50DA70);
        f.o.write(1);
        f.str("en"); f.str("en/Game.locres");
        f.i32(1); f.str("en");
        return f.o.toByteArray();
    }
}
