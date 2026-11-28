package com.devisri.citewise.report;

import static org.assertj.core.api.Assertions.assertThat;

import com.devisri.citewise.report.Report.VerifiedClaim;
import com.devisri.citewise.report.Verifier.Verified;
import com.devisri.citewise.report.Writer.Claim;
import com.devisri.citewise.report.Writer.ConflictDraft;
import com.devisri.citewise.report.Writer.Draft;
import com.devisri.citewise.research.Note;
import com.devisri.citewise.research.ResearchResult;
import com.devisri.citewise.source.SourceDocument;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class VerifierTest {

    private static final String WIKI_URL = "https://en.wikipedia.org/wiki/Apache_Kafka";
    private static final String HN_URL = "https://news.ycombinator.com/item?id=1";
    private static final String HN2_URL = "https://news.ycombinator.com/item?id=2";

    private static final String WIKI_TEXT = "Apache Kafka is a distributed event store and stream-processing platform. It is written in Java and Scala.";
    private static final String HN_TEXT = "In my experience Kafka needs a lot of operational care compared to RabbitMQ.";
    private static final String HN2_TEXT = "We run Kafka in production and operating it is easy with managed hosting.";

    private final Verifier verifier = new Verifier();

    private static Note note(String id, String source, String url, String quote) {
        return new Note(id, "sub", source, "Title " + id, url, quote, "point " + id);
    }

    /** Notes N1 (wikipedia), N2 and N3 (hackernews, two different comments). */
    private static ResearchResult research() {
        Map<String, SourceDocument> docs = new LinkedHashMap<>();
        docs.put(WIKI_URL, new SourceDocument("wikipedia", "Apache Kafka", WIKI_URL, WIKI_TEXT, ""));
        docs.put(HN_URL, new SourceDocument("hackernews", "Comment", HN_URL, HN_TEXT, ""));
        docs.put(HN2_URL, new SourceDocument("hackernews", "Comment 2", HN2_URL, HN2_TEXT, ""));
        return new ResearchResult(List.of(
                note("N1", "wikipedia", WIKI_URL, "distributed event store and stream-processing platform"),
                note("N2", "hackernews", HN_URL, "Kafka needs a lot of operational care compared to RabbitMQ"),
                note("N3", "hackernews", HN2_URL, "operating it is easy with managed hosting")), docs, List.of());
    }

    private static Claim claim(String text, String... ids) {
        return new Claim(text, List.of(ids));
    }

    private static Draft draft(Claim bottomLine, List<Claim> claims, List<ConflictDraft> conflicts) {
        return new Draft(bottomLine, claims, conflicts);
    }

    @Test
    void keepsAClaimThatCitesAQuoteFoundInItsSource() {
        Verified v = verifier.verify(draft(null, List.of(claim("Kafka is a distributed event streaming platform.", "N1")), List.of()), research());

        assertThat(v.claims()).hasSize(1);
        VerifiedClaim claim = v.claims().get(0);
        assertThat(claim.citations()).hasSize(1);
        assertThat(claim.citations().get(0).quote()).isEqualTo("distributed event store and stream-processing platform");
        assertThat(claim.citations().get(0).url()).isEqualTo(WIKI_URL);
        assertThat(v.stats().claimsProposed()).isEqualTo(1);
        assertThat(v.stats().claimsVerified()).isEqualTo(1);
        assertThat(v.stats().verifiedRate()).isEqualTo(1.0);
    }

    @Test
    void dropsClaimsThatCiteNothingOrUnknownNotes() {
        Verified v = verifier.verify(draft(null, List.of(
                claim("This claim cites no note at all."),
                claim("This claim cites a note that does not exist.", "N99"),
                claim("This claim has an empty id list entry.", "", "  ")), List.of()), research());

        assertThat(v.claims()).isEmpty();
        assertThat(v.stats().claimsProposed()).isEqualTo(3);
        assertThat(v.stats().claimsVerified()).isZero();
        assertThat(v.stats().verifiedRate()).isZero();
    }

    @Test
    void dropsAClaimWhoseQuoteIsNotInTheSourceTextEvenIfTheNoteExists() {
        // Defence in depth: the note says one thing but the stored source text says another.
        Map<String, SourceDocument> docs = new LinkedHashMap<>();
        docs.put(WIKI_URL, new SourceDocument("wikipedia", "Apache Kafka", WIKI_URL, "Completely different text now.", ""));
        var research = new ResearchResult(List.of(note("N1", "wikipedia", WIKI_URL,
                "distributed event store and stream-processing platform")), docs, List.of());

        Verified v = verifier.verify(draft(null, List.of(claim("Kafka is a distributed event streaming platform.", "N1")), List.of()), research);

        assertThat(v.claims()).isEmpty();
    }

    @Test
    void dropsAClaimWhoseSourceDocumentIsMissing() {
        var research = new ResearchResult(research().notes(), Map.of(), List.of());

        Verified v = verifier.verify(draft(null, List.of(claim("Kafka is a distributed event streaming platform.", "N1")), List.of()), research);

        assertThat(v.claims()).isEmpty();
    }

    @Test
    void keepsOnlyTheProvenCitationsOfAClaim() {
        Verified v = verifier.verify(draft(null, List.of(
                claim("Kafka is a distributed platform and takes operational care.", "N1", "N99", "n2", "N2")), List.of()), research());

        assertThat(v.claims().get(0).citations()).extracting(c -> c.noteId()).containsExactly("N1", "N2"); // "n2" counts once
    }

    @Test
    void confidenceDependsOnHowDifferentTheSupportingSourcesAre() {
        Verified v = verifier.verify(draft(null, List.of(
                claim("Claim backed by wikipedia and hackernews together.", "N1", "N2"),   // 2 kinds of source -> HIGH
                claim("Claim backed by two different hackernews comments.", "N2", "N3"),   // 2 pages, 1 kind -> MEDIUM
                claim("Claim backed by a single page only here.", "N2")), List.of()), research());

        assertThat(v.claims()).extracting(VerifiedClaim::confidence).containsExactly("HIGH", "MEDIUM", "LOW");
    }

    @Test
    void theBottomLineIsVerifiedLikeAnyOtherClaimAndCountsInTheStats() {
        Verified good = verifier.verify(draft(claim("Kafka is a distributed event streaming platform.", "N1"), List.of(), List.of()), research());
        Verified bad = verifier.verify(draft(claim("Kafka is always the right choice for everyone.", "N42"),
                List.of(claim("Kafka is a distributed event streaming platform.", "N1")), List.of()), research());

        assertThat(good.bottomLine()).isNotNull();
        assertThat(good.stats().claimsVerified()).isEqualTo(1);
        assertThat(bad.bottomLine()).isNull();
        assertThat(bad.stats().claimsProposed()).isEqualTo(2);
        assertThat(bad.stats().claimsVerified()).isEqualTo(1);
        assertThat(bad.stats().verifiedRate()).isEqualTo(0.5);
    }

    @Test
    void dropsTooShortTooLongAndRepeatedClaims() {
        Verified v = verifier.verify(draft(null, List.of(
                claim("Too short", "N1"),
                claim("x".repeat(401), "N1"),
                claim("Kafka is a distributed event streaming platform.", "N1"),
                claim("  KAFKA is a distributed event streaming platform.  ", "N1")), List.of()), research());

        assertThat(v.claims()).hasSize(1);
        assertThat(v.stats().claimsProposed()).isEqualTo(4);
    }

    @Test
    void aConflictNeedsVerifiedQuotesFromTwoDifferentPages() {
        Verified v = verifier.verify(draft(null, List.of(claim("Kafka is a distributed event streaming platform.", "N1")), List.of(
                new ConflictDraft("Operating Kafka is described as hard by one comment and easy by another.", List.of("N2", "N3")),
                new ConflictDraft("A conflict that really cites only one page, so it is not one.", List.of("N2", "N2")),
                new ConflictDraft("A conflict citing a note that does not exist anywhere.", List.of("N2", "N99")),
                new ConflictDraft("short", List.of("N2", "N3")))), research());

        assertThat(v.conflicts()).hasSize(1);
        assertThat(v.conflicts().get(0).citations()).extracting(c -> c.url()).containsExactly(HN_URL, HN2_URL);
    }

    @Test
    void sourcesListsEachCitedPageOnceInOrderOfFirstUse() {
        Verified v = verifier.verify(draft(claim("Kafka is a distributed event streaming platform.", "N1"), List.of(
                claim("Operating Kafka takes a lot of care in practice.", "N2"),
                claim("Operating Kafka is easy with managed hosting.", "N3", "N1")), List.of()), research());

        assertThat(v.sources()).extracting(s -> s.url()).containsExactly(WIKI_URL, HN_URL, HN2_URL);
        assertThat(v.stats().sources()).isEqualTo(3);
        assertThat(v.stats().notes()).isEqualTo(3);
    }

    @Test
    void anEmptyOrMissingDraftGivesAnEmptyResultInsteadOfCrashing() {
        assertThat(verifier.verify(null, research()).claims()).isEmpty();
        assertThat(verifier.verify(draft(null, null, null), research()).stats().claimsProposed()).isZero();
    }
}
