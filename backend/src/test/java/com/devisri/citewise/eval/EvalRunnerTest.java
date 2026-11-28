package com.devisri.citewise.eval;

import static org.assertj.core.api.Assertions.assertThat;

import com.devisri.citewise.report.Report;
import com.devisri.citewise.report.ResearchService;
import com.devisri.citewise.research.ProgressListener;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * The small evaluation: runs the 10 questions in eval-questions.txt through the REAL pipeline (live sources and
 * the Groq API) and measures how many claims the writer proposed and how many survived verification.
 *
 * <p>It only runs on request, because it uses the free AI quota and the internet:
 * <pre>
 *   $env:CITEWISE_EVAL='true'; $env:GROQ_API_KEY='...'; .\mvnw.cmd test -Dtest=EvalRunnerTest
 * </pre>
 * Results are written to docs/EVAL.md (copy the headline number into the README).
 */
@SpringBootTest
@EnabledIfEnvironmentVariable(named = "CITEWISE_EVAL", matches = "true")
class EvalRunnerTest {

    /** Pause between questions so the free tokens-per-minute limit has time to refill. */
    private static final long PAUSE_MS = 20_000;

    @Autowired
    ResearchService service;

    private record Row(String question, Report report, String failure) {
    }

    @Test
    void measuresTheVerifiedClaimRate() throws Exception {
        List<String> questions = Files.readAllLines(Path.of("src/test/resources/eval-questions.txt")).stream()
                .map(String::strip).filter(s -> !s.isEmpty()).toList();
        List<Row> rows = new ArrayList<>();

        for (String question : questions) {
            long start = System.currentTimeMillis();
            try {
                Report report = service.research(question, ProgressListener.NONE);
                rows.add(new Row(question, report, null));
                System.out.printf("EVAL ok   %5.1fs  %s%n", (System.currentTimeMillis() - start) / 1000.0, question);
            } catch (RuntimeException e) {
                rows.add(new Row(question, null, e.getMessage()));
                System.out.println("EVAL FAIL " + question + " -> " + e.getMessage());
            }
            Thread.sleep(PAUSE_MS);
        }

        write(rows);
        assertThat(rows).anyMatch(r -> r.report() != null);
    }

    private static void write(List<Row> rows) throws IOException {
        int proposed = 0;
        int verified = 0;
        int completed = 0;
        StringBuilder table = new StringBuilder();
        for (Row r : rows) {
            if (r.report() == null) {
                table.append("| ").append(r.question()).append(" | - | - | - | failed: ").append(r.failure()).append(" |\n");
                continue;
            }
            completed++;
            Report.Stats s = r.report().stats();
            proposed += s.claimsProposed();
            verified += s.claimsVerified();
            table.append(String.format("| %s | %d | %d | %.0f%% | %d sources |%n", r.question(), s.claimsProposed(),
                    s.claimsVerified(), s.verifiedRate() * 100, s.sources()));
        }
        double rate = proposed == 0 ? 0 : 100.0 * verified / proposed;
        String md = "# CiteWise evaluation\n\n"
                + "Run on " + LocalDate.now() + " with live sources and the Groq free tier.\n\n"
                + "**" + String.format("%.0f%%", rate) + " of proposed claims survived verification** ("
                + verified + " of " + proposed + " claims, " + completed + " of " + rows.size() + " questions completed).\n\n"
                + "A claim survives only if a quote it cites is found word-for-word in the full text of its source. "
                + "The rest are dropped before the reader sees them, so every claim in a report is proven; "
                + "this rate measures how often the writer's draft was already well-supported.\n\n"
                + "| Question | Claims proposed | Claims verified | Rate | Sources |\n|---|---|---|---|---|\n" + table;
        Files.writeString(Path.of("../docs/EVAL.md"), md, StandardCharsets.UTF_8);
    }
}
