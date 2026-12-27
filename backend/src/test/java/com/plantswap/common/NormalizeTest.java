package com.plantswap.common;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class NormalizeTest {

    @Test
    void EC28_banglaDigitsBecomeAscii() {
        assertThat(Normalize.digits("০১২৩৪৫৬৭৮৯")).isEqualTo("0123456789");
        assertThat(Normalize.digits("কোড ১২৩abc")).isEqualTo("কোড 123abc");
        assertThat(Normalize.digits(null)).isNull();
    }

    @Test
    void EC28_phoneAcceptsBanglaDigitsSpacesAndCountryCode() {
        assertThat(Normalize.phone("০১৭১২ ৩৪৫-৬৭৮")).isEqualTo("01712345678");
        assertThat(Normalize.phone("+8801712345678")).isEqualTo("01712345678");
        assertThat(Normalize.phone("   ")).isNull();
    }

    @Test
    void EC42_emailIsTrimmedAndLowerCased() {
        assertThat(Normalize.email("  Foo.Bar@Example.COM ")).isEqualTo("foo.bar@example.com");
    }
}
