package com.plantswap.article;

import static org.assertj.core.api.Assertions.assertThat;

import com.plantswap.article.service.Slugs;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class SlugsTest {

    @ParameterizedTest
    @CsvSource({
        "গোলাপের যত্ন, golaper-jotn",
        "মানি প্ল্যান্ট, mani-plyant",
        "কলম, kolom",
        "ছাদ বাগান ২০২৬, chhad-bagan-2026",
        "বাড়ির গাছ, barir-gachh",
        "সংসার, songsar",
        "How to Repot a Monstera!, how-to-repot-a-monstera",
        "Café & Crème, cafe-creme",
        "মানি plant কেয়ার, mani-plant-keyar"
    })
    void EC29_transliteratesBanglaAndEnglishToAsciiSlugs(String title, String slug) {
        assertThat(Slugs.of(title)).isEqualTo(slug);
    }

    @Test
    void EC29_nothingUsableGivesEmptySoTheCallerFallsBack() {
        assertThat(Slugs.of("🌱🌿 !!")).isEmpty();
        assertThat(Slugs.of(null)).isEmpty();
    }

    @Test
    void EC29_longTitlesAreCutAtAWordBoundary() {
        String slug = Slugs.of("word ".repeat(40));
        assertThat(slug.length()).isLessThanOrEqualTo(80);
        assertThat(slug).endsWith("word").doesNotEndWith("-");
    }

    @Test
    void decomposedAndComposedBanglaGiveTheSameSlug() {
        // ো typed as ে + া, and ড় as ড + nukta
        assertThat(Slugs.of("গোলাপ")).isEqualTo(Slugs.of("গোলাপ"));
        assertThat(Slugs.of("বাড়ি")).isEqualTo(Slugs.of("বাড়ি"));
    }
}
