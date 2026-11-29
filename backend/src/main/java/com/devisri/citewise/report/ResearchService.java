package com.devisri.citewise.report;

import com.devisri.citewise.plan.Planner;
import com.devisri.citewise.plan.Planner.ResearchPlan;
import com.devisri.citewise.report.Verifier.Verified;
import com.devisri.citewise.research.ProgressListener;
import com.devisri.citewise.research.ResearchResult;
import com.devisri.citewise.research.Researcher;
import com.devisri.citewise.store.ReportStore;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.springframework.stereotype.Service;

/** The whole pipeline: plan -> research in parallel -> write -> verify -> save. */
@Service
public class ResearchService {

    public static final int MIN_QUESTION = 10;
    public static final int MAX_QUESTION = 500;

    private final Planner planner;
    private final Researcher researcher;
    private final Writer writer;
    private final Verifier verifier;
    private final ReportStore store;

    public ResearchService(Planner planner, Researcher researcher, Writer writer, Verifier verifier, ReportStore store) {
        this.planner = planner;
        this.researcher = researcher;
        this.writer = writer;
        this.verifier = verifier;
        this.store = store;
    }

    public Report research(String rawQuestion, ProgressListener progress) {
        String question = rawQuestion == null ? "" : rawQuestion.strip();
        if (question.length() < MIN_QUESTION || question.length() > MAX_QUESTION) {
            throw new ResearchException("The question must be between " + MIN_QUESTION + " and " + MAX_QUESTION + " characters.");
        }

        progress.on("planning", "Planning the research...");
        ResearchPlan plan = planner.plan(question);
        progress.on("planning", "Planned " + plan.subQuestions().size() + " sub-questions.");

        ResearchResult research = researcher.research(plan, progress);
        if (research.notes().isEmpty()) {
            throw new ResearchException("No usable evidence was found for this question. Try rephrasing it.");
        }
        progress.on("reading", "Collected " + research.notes().size() + " quoted notes from "
                + research.documents().size() + " sources.");

        progress.on("writing", "Writing the report from the notes...");
        Writer.Draft draft = writer.write(question, research.notes());

        progress.on("verifying", "Checking every quote against its source...");
        Verified verified = verifier.verify(draft, research);
        if (verified.stats().claimsVerified() == 0) {
            throw new ResearchException("The sources did not contain enough to back a report with proof. Try rephrasing the question.");
        }

        Report report = new Report(ReportStore.newId(), question, plan.title(), Instant.now().truncatedTo(ChronoUnit.SECONDS),
                verified.bottomLine(), verified.claims(), verified.conflicts(), verified.sources(), verified.stats(),
                research.warnings(), false);
        return report.withSaved(store.save(report));
    }
}
