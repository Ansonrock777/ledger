package io.github.ansonrock777.ledger.transfer;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class RequestHashTest {

    @Test
    void canonicalStringIsKindFromToAmountReference() {
        assertThat(RequestHash.canonical("TRANSFER", 1, 2, 50_000, null)).isEqualTo("TRANSFER|1|2|50000|");
        assertThat(RequestHash.canonical("DEPOSIT", 9, 3, 100, "UTR123")).isEqualTo("DEPOSIT|9|3|100|UTR123");
    }

    @Test
    void hashIsSha256HexOfTheCanonicalString() {
        // echo -n "TRANSFER|1|2|50000|" | sha256sum
        assertThat(RequestHash.of("TRANSFER", 1, 2, 50_000, null))
                .hasSize(64)
                .matches("[0-9a-f]{64}")
                .isEqualTo(RequestHash.sha256Hex("TRANSFER|1|2|50000|"));
        assertThat(RequestHash.sha256Hex("abc"))
                .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
    }

    @Test
    void anyChangeInTheMoneyMovementChangesTheHash() {
        String base = RequestHash.of("TRANSFER", 1, 2, 500, null);
        assertThat(RequestHash.of("TRANSFER", 1, 2, 501, null)).isNotEqualTo(base);
        assertThat(RequestHash.of("TRANSFER", 2, 1, 500, null)).isNotEqualTo(base);
        assertThat(RequestHash.of("TRANSFER", 1, 3, 500, null)).isNotEqualTo(base);
        assertThat(RequestHash.of("DEPOSIT", 1, 2, 500, null)).isNotEqualTo(base);
        assertThat(RequestHash.of("TRANSFER", 1, 2, 500, "X")).isNotEqualTo(base);
    }

    @Test
    void aReversalHashAlsoNamesTheReversedTransferAndOtherKindsAreUnchanged() {
        assertThat(RequestHash.of("TRANSFER", 1, 2, 500, null, null))
                .isEqualTo(RequestHash.of("TRANSFER", 1, 2, 500, null));
        assertThat(RequestHash.of("REVERSAL", 2, 1, 500, null, 7L))
                .isEqualTo(RequestHash.sha256Hex("REVERSAL|2|1|500||r7"))
                .isNotEqualTo(RequestHash.of("REVERSAL", 2, 1, 500, null, 8L));
    }
}
