package com.galvan.volvisionmods;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/**
 * The cheat codes. They are not here to be read: only what comes out when one is scrambled (PBKDF2, 60,000 rounds).
 * Capitals, spaces and how often a letter is repeated do not matter.
 */
final class Codes {
    static final int NONE = 0, CRYSTALS = 1, ALIENS = 2, OMNITRIX = 3;
    private static final String[] ARE = { null, "084bfba05b319edae945b74d022976c6", "567acd9ca7c8920874c7b405f21bf81b",
        "5b7ddfac993de5f805ff95dae28793fc" };
    private Codes() {}

    static int of(String typed) {
        String s = typed.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9]", "").replaceAll("(.)\\1+", "$1");
        if (s.isEmpty() || s.length() > 60) return NONE;
        try {
            byte[] b = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(
                new PBEKeySpec(s.toCharArray(), "galvan-android-codes".getBytes("UTF-8"), 60000, 128)).getEncoded();
            StringBuilder h = new StringBuilder();
            for (byte x : b) h.append(String.format("%02x", x & 0xFF));
            for (int i = 1; i < ARE.length; i++) if (ARE[i].contentEquals(h)) return i;
        } catch (Exception e) { android.util.Log.w("WDRecomp", "codes: " + e); }
        return NONE;
    }
}
