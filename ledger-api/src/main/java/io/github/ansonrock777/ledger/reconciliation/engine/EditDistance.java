package io.github.ansonrock777.ledger.reconciliation.engine;

/**
 * Levenshtein edit distance (BUILD-PROMPT 9.2, M6.2): the fewest single-character inserts,
 * deletes and substitutions that turn one string into the other. "INV1032" -> "INV1023" is 2
 * (two substitutions). Works on code points, so letters outside the basic range count as one.
 */
public final class EditDistance {

    private EditDistance() {}

    /**
     * The textbook 2D table. d[i][j] = distance between the first i characters of a and the first
     * j of b. Row 0 and column 0: turning a prefix into "" costs its length. Every other cell takes
     * the cheapest of: delete a's char (above + 1), insert b's char (left + 1), substitute
     * (diagonal + 0 if equal, else + 1). Time O(n x m), space O(n x m).
     */
    public static int table(String a, String b) {
        int[] x = a.codePoints().toArray();
        int[] y = b.codePoints().toArray();
        int[][] d = new int[x.length + 1][y.length + 1];
        for (int i = 0; i <= x.length; i++) {
            d[i][0] = i;
        }
        for (int j = 0; j <= y.length; j++) {
            d[0][j] = j;
        }
        for (int i = 1; i <= x.length; i++) {
            for (int j = 1; j <= y.length; j++) {
                int substitute = d[i - 1][j - 1] + (x[i - 1] == y[j - 1] ? 0 : 1);
                d[i][j] = Math.min(substitute, Math.min(d[i - 1][j] + 1, d[i][j - 1] + 1));
            }
        }
        return d[x.length][y.length];
    }

    /**
     * Same answer, but each row only needs the row above it, so keep two rows and swap them.
     * Time O(n x m), space O(min(n, m)): the shorter string goes across.
     */
    public static int rolling(String a, String b) {
        int[] x = a.codePoints().toArray();
        int[] y = b.codePoints().toArray();
        if (y.length > x.length) {
            int[] t = x;
            x = y;
            y = t;
        }
        int[] previous = new int[y.length + 1];
        int[] current = new int[y.length + 1];
        for (int j = 0; j <= y.length; j++) {
            previous[j] = j;
        }
        for (int i = 1; i <= x.length; i++) {
            current[0] = i;
            for (int j = 1; j <= y.length; j++) {
                int substitute = previous[j - 1] + (x[i - 1] == y[j - 1] ? 0 : 1);
                current[j] = Math.min(substitute, Math.min(previous[j] + 1, current[j - 1] + 1));
            }
            int[] t = previous;
            previous = current;
            current = t;
        }
        return previous[y.length];
    }
}
