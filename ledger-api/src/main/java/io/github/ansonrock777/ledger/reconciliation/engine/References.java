package io.github.ansonrock777.ledger.reconciliation.engine;

import java.util.Locale;

/** One place that decides when two references are "the same" (BUILD-PROMPT 9.3). */
public final class References {

    private References() {}

    /**
     * Uppercase, keep only letters and digits: "inv-1023 ", "INV 1023" and "INV1023" all become
     * "INV1023". Banks and people add spaces and punctuation freely; they carry no meaning here.
     */
    public static String normalize(String reference) {
        if (reference == null) {
            return "";
        }
        StringBuilder out = new StringBuilder(reference.length());
        for (int i = 0; i < reference.length(); ) {
            int cp = reference.codePointAt(i);
            if (Character.isLetterOrDigit(cp)) {
                out.append(new String(Character.toChars(cp)).toUpperCase(Locale.ROOT));
            }
            i += Character.charCount(cp);
        }
        return out.toString();
    }
}
