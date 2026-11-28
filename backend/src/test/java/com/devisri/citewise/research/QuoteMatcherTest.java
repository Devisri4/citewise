package com.devisri.citewise.research;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class QuoteMatcherTest {

    private static final String TEXT =
            "Apache Kafka is a distributed event store and stream-processing platform.\n   It is an open-source system "
                    + "developed by the Apache Software Foundation — written in Java and Scala. Kafka’s “message set” "
                    + "abstraction groups messages.";

    @Test
    void findsAnExactQuote() {
        assertThat(QuoteMatcher.appearsIn("distributed event store and stream-processing platform", TEXT)).isTrue();
    }

    @Test
    void ignoresWhitespaceCurlyQuotesAndDashes() {
        assertThat(QuoteMatcher.appearsIn("platform. It is an open-source system developed by the Apache Software Foundation", TEXT)).isTrue();
        assertThat(QuoteMatcher.appearsIn("Foundation - written in Java and Scala", TEXT)).isTrue();
        assertThat(QuoteMatcher.appearsIn("Kafka's \"message set\" abstraction groups messages", TEXT)).isTrue();
    }

    @Test
    void ignoresEllipsisAtTheStartAndEnd() {
        assertThat(QuoteMatcher.appearsIn("...is an open-source system developed by the Apache Software Foundation...", TEXT)).isTrue();
        assertThat(QuoteMatcher.appearsIn("…is an open-source system developed by the Apache…", TEXT)).isTrue();
    }

    @Test
    void rejectsAParaphrase() {
        assertThat(QuoteMatcher.appearsIn("Kafka is a distributed platform for event streaming", TEXT)).isFalse();
    }

    @Test
    void rejectsOneChangedWordOrNumber() {
        assertThat(QuoteMatcher.appearsIn("distributed event store and stream-processing framework", TEXT)).isFalse();
        assertThat(QuoteMatcher.appearsIn("written in Java and Scala", "It is written in Java and Scala.")).isTrue();
        assertThat(QuoteMatcher.appearsIn("written in Java and Kotlin", "It is written in Java and Scala.")).isFalse();
    }

    @Test
    void letterCaseMustMatch() {
        assertThat(QuoteMatcher.appearsIn("DISTRIBUTED EVENT STORE AND STREAM-PROCESSING PLATFORM", TEXT)).isFalse();
    }

    @Test
    void quotesStitchedFromTwoPlacesAreRejected() {
        assertThat(QuoteMatcher.appearsIn("Apache Kafka is a distributed event store and groups messages", TEXT)).isFalse();
    }

    @Test
    void tooShortOrTooLongOrMissingQuotesAreRejected() {
        assertThat(QuoteMatcher.appearsIn("Kafka", TEXT)).isFalse();                       // under 20 characters
        assertThat(QuoteMatcher.appearsIn("a".repeat(401), "a".repeat(500))).isFalse();     // over 400 characters
        assertThat(QuoteMatcher.appearsIn(null, TEXT)).isFalse();
        assertThat(QuoteMatcher.appearsIn("distributed event store", null)).isFalse();
    }
}
