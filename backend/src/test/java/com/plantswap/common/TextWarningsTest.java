package com.plantswap.common;

import static com.plantswap.common.TextWarnings.CONTACT_INFO;
import static com.plantswap.common.TextWarnings.PRICE_MENTIONED;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class TextWarningsTest {

    @ParameterizedTest
    @ValueSource(strings = {"দাম ৫০০ টাকা", "only 300tk", "Tk 250", "৩০০/-", "price negotiable", "বিকাশে পাঠান", "send via bKash"})
    void EC12_pricePatternsAreFlagged(String text) {
        assertThat(TextWarnings.check("Money plant", text)).contains(PRICE_MENTIONED);
    }

    @ParameterizedTest
    @ValueSource(strings = {"call ০১৭১২-৩৪৫৬৭৮", "01712 345678", "+8801712345678", "mail me: a.b+c@example.com"})
    void EC15_contactInfoIsFlagged(String text) {
        assertThat(TextWarnings.check(text)).contains(CONTACT_INFO);
    }

    @ParameterizedTest
    @ValueSource(strings = {"সুন্দর মানি প্ল্যান্ট, ২ বছর বয়সী", "Healthy snake plant in a 6 inch pot", "Repotted 2024"})
    void cleanTextHasNoWarnings(String text) {
        assertThat(TextWarnings.check(text, null)).isEmpty();
    }
}
