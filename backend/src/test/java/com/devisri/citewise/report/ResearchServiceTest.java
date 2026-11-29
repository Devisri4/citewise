package com.devisri.citewise.report;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.devisri.citewise.FakeChatModel;
import com.devisri.citewise.plan.Planner;
import com.devisri.citewise.research.NoteExtractor;
import com.devisri.citewise.research.ProgressListener;
import com.devisri.citewise.research.ResearchProperties;
import com.devisri.citewise.research.Researcher;
import com.devisri.citewise.source.Source;
import com.devisri.citewise.source.SourceDocument;
import com.devisri.citewise.store.ReportStore;
import com.devisri.citewise.store.SavedReport;
import com.devisri.citewise.store.SavedReportRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.prompt.Prompt;

/** The whole pipeline with a fake AI and a fake source: plan -> research -> write -> verify -> save. */
class ResearchServiceTest {

    private static final String URL = "https://en.wikipedia.org/wiki/Apache_Kafka";
    private static final String TEXT = "Apache Kafka is a distributed event store and stream-processing platform. It is written in Java and Scala.";

    private static final String PLAN = """
            {"title":"What Kafka is","subQuestions":[{"question":"What is Kafka?","searchQuery":"apache kafka","sources":["wikipedia"]}]}""";
    private static final String NOTES = """
            {"notes":[
              {"doc":1,"quote":"Apache Kafka is a distributed event store and stream-processing platform","point":"Defines Kafka"},
              {"doc":1,"quote":"Kafka runs only on Mars and was invented in 1850","point":"Invented by the model"}]}""";
    private static final String DRAFT = """
            {"bottomLine":{"text":"Kafka is a distributed event streaming platform.","noteIds":["N1"]},
             "claims":[
               {"text":"It is described as an event store.","noteIds":["N1"]},
               {"text":"It was invented in 1850.","noteIds":["N2"]},
               {"text":"It has no citation at all, so it must go.","noteIds":[]}],
             "conflicts":[]}""";

    private final List<SavedReport> saved = Collections.synchronizedList(new ArrayList<>());

    private ResearchService service(String plan, String notes, String draft, List<SourceDocument> sourceDocs) {
        Source wiki = new Source() {
            @Override
            public String name() {
                return "wikipedia";
            }

            @Override
            public List<SourceDocument> search(String query, int limit) {
                return sourceDocs;
            }
        };
        var model = new FakeChatModel(p -> reply(p, plan, notes, draft));
        var builder = ChatClient.builder(model);
        var repo = mock(SavedReportRepository.class);
        when(repo.saveAndFlush(any(SavedReport.class))).thenAnswer(inv -> {
            saved.add(inv.getArgument(0));
            return inv.getArgument(0);
        });
        var store = new ReportStore(repo, new ObjectMapper().registerModule(new JavaTimeModule()));
        return new ResearchService(new Planner(builder),
                new Researcher(List.of(wiki), new NoteExtractor(builder), new ResearchProperties(6, 3, 2)),
                new Writer(builder), new Verifier(), store);
    }

    private static String reply(Prompt p, String plan, String notes, String draft) {
        String system = FakeChatModel.systemText(p);
        if (system.contains("You plan research")) {
            return plan;
        }
        return system.contains("pull out short quotes") ? notes : draft;
    }

    @Test
    void makesAReportWhereOnlyProvenClaimsSurviveAndSavesIt() {
        var service = service(PLAN, NOTES, DRAFT, List.of(new SourceDocument("wikipedia", "Apache Kafka", URL, TEXT, "")));
        var stages = new ArrayList<String>();

        Report report = service.research("  What is Apache Kafka really?  ", (stage, message) -> stages.add(stage));

        assertThat(report.question()).isEqualTo("What is Apache Kafka really?");
        assertThat(report.title()).isEqualTo("What Kafka is");
        assertThat(report.id()).matches("[A-Za-z0-9_-]{12}");
        assertThat(report.bottomLine().text()).isEqualTo("Kafka is a distributed event streaming platform.");
        assertThat(report.claims()).extracting(Report.VerifiedClaim::text).containsExactly("It is described as an event store.");
        // the invented quote never became a note, so a claim citing N2 had nothing to stand on
        assertThat(report.claims().get(0).citations().get(0).quote())
                .isEqualTo("Apache Kafka is a distributed event store and stream-processing platform");
        assertThat(report.claims().get(0).citations().get(0).url()).isEqualTo(URL);
        assertThat(report.stats().claimsProposed()).isEqualTo(4);
        assertThat(report.stats().claimsVerified()).isEqualTo(2);
        assertThat(report.stats().verifiedRate()).isEqualTo(0.5);
        assertThat(report.stats().notes()).isEqualTo(1);
        assertThat(report.sources()).hasSize(1);
        assertThat(report.saved()).isTrue();
        assertThat(saved).hasSize(1);
        assertThat(saved.get(0).getId()).isEqualTo(report.id());
        assertThat(stages).containsSubsequence("planning", "searching", "reading", "writing", "verifying");
    }

    @Test
    void rejectsQuestionsThatAreTooShortOrTooLong() {
        var service = service(PLAN, NOTES, DRAFT, List.of());

        assertThatThrownBy(() -> service.research("too short", ProgressListener.NONE)).isInstanceOf(ResearchException.class);
        assertThatThrownBy(() -> service.research("x".repeat(501), ProgressListener.NONE)).isInstanceOf(ResearchException.class);
        assertThatThrownBy(() -> service.research(null, ProgressListener.NONE)).isInstanceOf(ResearchException.class);
    }

    @Test
    void saysSoWhenNoSourceHasAnything() {
        var service = service(PLAN, NOTES, DRAFT, List.of());

        assertThatThrownBy(() -> service.research("What is Apache Kafka really?", ProgressListener.NONE))
                .isInstanceOf(ResearchException.class).hasMessageContaining("No usable evidence");
        assertThat(saved).isEmpty();
    }

    @Test
    void refusesToPublishAReportWhenNoClaimCouldBeProven() {
        String allUnproven = """
                {"bottomLine":{"text":"Kafka is a distributed event streaming platform.","noteIds":["N7"]},
                 "claims":[{"text":"Something with no proof behind it at all.","noteIds":[]}],"conflicts":[]}""";
        var service = service(PLAN, NOTES, allUnproven, List.of(new SourceDocument("wikipedia", "Apache Kafka", URL, TEXT, "")));

        assertThatThrownBy(() -> service.research("What is Apache Kafka really?", ProgressListener.NONE))
                .isInstanceOf(ResearchException.class).hasMessageContaining("enough to back a report");
        assertThat(saved).isEmpty();
    }
}
