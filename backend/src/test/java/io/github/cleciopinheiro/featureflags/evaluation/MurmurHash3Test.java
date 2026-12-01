package io.github.cleciopinheiro.featureflags.evaluation;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class MurmurHash3Test {

    /** Reference values of MurmurHash3_x86_32 with seed 0 (same as Guava, smhasher and mmh3). */
    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "''|0x00000000",
            "a|0x3c2569b2",
            "abc|0xb3dd93fa",
            "abcd|0x43ed676a",
            "hello|0x248bfa47",
            "The quick brown fox jumps over the lazy dog|0x2e4ff723",
    })
    void matchesReferenceImplementation(String input, String expectedHex) {
        int expected = Integer.parseUnsignedInt(expectedHex.substring(2), 16);
        assertThat(MurmurHash3.hash32(input)).isEqualTo(expected);
    }
}
