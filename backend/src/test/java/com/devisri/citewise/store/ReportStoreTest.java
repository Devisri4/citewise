package com.devisri.citewise.store;

import static org.assertj.core.api.Assertions.assertThat;

import com.devisri.citewise.report.Report;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/** Real Spring + JPA + Flyway against the in-memory H2 database. */
@SpringBootTest
class ReportStoreTest {

    @Autowired
    ReportStore store;

    private static Report report(String id) {
        var citation = new Report.Citation("N1", "quote \"with\" special chars: é — <b>", "arxiv", "A paper", "https://arxiv.org/abs/1");
        var claim = new Report.VerifiedClaim("A claim.", "HIGH", List.of(citation));
        var conflict = new Report.Conflict("They disagree about it.", List.of(citation, citation));
        return new Report(id, "Is a saved report identical when read back?", "Title", Instant.parse("2026-03-04T05:06:07Z"),
                claim, List.of(claim), List.of(conflict), List.of(new Report.SourceRef("arxiv", "A paper", citation.url())),
                new Report.Stats(3, 2, 0.667, 4, 1), List.of("a warning"), false);
    }

    @Test
    void aSavedReportComesBackIdenticalAndMarkedSaved() {
        var original = report("test_save_01");

        assertThat(store.save(original)).isTrue();

        assertThat(store.find("test_save_01")).hasValue(original.withSaved(true));
    }

    @Test
    void unknownAndMalformedIdsGiveNothing() {
        assertThat(store.find("zzzzzzzzzzzz")).isEmpty();
        assertThat(store.find("short")).isEmpty();
        assertThat(store.find("has space!!!")).isEmpty();
        assertThat(store.find("'; DROP TABLE report;--")).isEmpty();
        assertThat(store.find(null)).isEmpty();
    }

    @Test
    void savingTheSameIdAgainReplacesItInsteadOfFailing() {
        store.save(report("test_twice_1"));

        assertThat(store.save(report("test_twice_1"))).isTrue();
    }

    @Test
    void generatedIdsAreTwelveUrlSafeCharactersAndDoNotRepeat() {
        Set<String> ids = new HashSet<>();
        for (int i = 0; i < 2000; i++) {
            ids.add(ReportStore.newId());
        }

        assertThat(ids).hasSize(2000).allMatch(id -> id.matches("[A-Za-z0-9_-]{12}"));
    }
}
