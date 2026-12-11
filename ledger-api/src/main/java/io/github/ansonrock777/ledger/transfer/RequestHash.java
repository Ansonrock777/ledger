package io.github.ansonrock777.ledger.transfer;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * SHA-256 of a canonical string "kind|from|to|amountPaise|bankReference" (BUILD-PROMPT 6.1 step 4).
 * Built from the parsed values, not the raw body bytes, so whitespace or field order in the JSON
 * cannot turn a true retry into a 409. The memo is not part of it: same money movement, same hash.
 */
final class RequestHash {

    private RequestHash() {}

    static String canonical(String kind, long from, long to, long amountPaise, String bankReference) {
        return String.join(
                "|",
                kind,
                Long.toString(from),
                Long.toString(to),
                Long.toString(amountPaise),
                bankReference == null ? "" : bankReference);
    }

    static String of(String kind, long from, long to, long amountPaise, String bankReference) {
        return sha256Hex(canonical(kind, from, to, amountPaise, bankReference));
    }

    /**
     * A reversal also names the transfer it undoes ("...|r42"): two reversals with the same accounts
     * and amount but different originals are different requests. Other kinds keep the 5-part string,
     * so hashes stored before M4.3 still match their retries.
     */
    static String of(String kind, long from, long to, long amountPaise, String bankReference, Long reverses) {
        String canonical = canonical(kind, from, to, amountPaise, bankReference);
        return sha256Hex(reverses == null ? canonical : canonical + "|r" + reverses);
    }

    static String sha256Hex(String s) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is always available in the JDK", e);
        }
    }
}
