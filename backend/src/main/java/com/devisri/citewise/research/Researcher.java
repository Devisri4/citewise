package com.devisri.citewise.research;

import com.devisri.citewise.ai.AiException;
import com.devisri.citewise.plan.Planner.ResearchPlan;
import com.devisri.citewise.plan.Planner.SubQuestion;
import com.devisri.citewise.source.Source;
import com.devisri.citewise.source.SourceDocument;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.Semaphore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Stage 2: every sub-question is researched in parallel on virtual threads. Each researcher searches its
 * sources at the same time, reads what it found and extracts quoted notes.
 */
@Service
public class Researcher {

    private static final Logger log = LoggerFactory.getLogger(Researcher.class);

    /** What one sub-question produced. */
    private record SubResult(List<Note> notes, List<SourceDocument> documents, List<String> warnings, AiException aiError) {
    }

    private final Map<String, Source> sources = new LinkedHashMap<>();
    private final NoteExtractor extractor;
    private final ResearchProperties props;
    private final Semaphore aiPermits;

    public Researcher(List<Source> sourceList, NoteExtractor extractor, ResearchProperties props) {
        sourceList.forEach(s -> sources.put(s.name(), s));
        this.extractor = extractor;
        this.props = props;
        this.aiPermits = new Semaphore(props.aiConcurrency());
    }

    public ResearchResult research(ResearchPlan plan, ProgressListener progress) {
        List<SubResult> results = new ArrayList<>();
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<SubResult>> futures = plan.subQuestions().stream()
                    .map(sq -> executor.submit(() -> researchOne(sq, executor, progress)))
                    .toList();
            for (Future<SubResult> f : futures) {
                results.add(f.get());
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Research was interrupted", e);
        } catch (ExecutionException e) {
            throw e.getCause() instanceof RuntimeException re ? re : new IllegalStateException(e.getCause());
        }
        return combine(results);
    }

    private ResearchResult combine(List<SubResult> results) {
        List<Note> notes = new ArrayList<>();
        Map<String, SourceDocument> documents = new LinkedHashMap<>();
        List<String> warnings = new ArrayList<>();
        AiException firstAiError = null;
        for (SubResult r : results) {
            for (Note n : r.notes()) {
                notes.add(n.withId("N" + (notes.size() + 1)));
            }
            r.documents().forEach(d -> documents.putIfAbsent(d.url(), d));
            warnings.addAll(r.warnings());
            if (firstAiError == null) {
                firstAiError = r.aiError();
            }
        }
        if (notes.isEmpty() && firstAiError != null) {
            throw firstAiError; // nothing usable and the AI is the reason: tell the user why
        }
        if (firstAiError != null) {
            warnings.add("Some sources could not be read by the AI, so the report may be less complete.");
        }
        return new ResearchResult(List.copyOf(notes), Map.copyOf(documents), warnings.stream().distinct().toList());
    }

    private SubResult researchOne(SubQuestion sq, ExecutorService executor, ProgressListener progress) {
        progress.on("searching", "Searching " + String.join(", ", sq.sources()) + " for: " + sq.question());
        List<String> warnings = new ArrayList<>();
        Map<String, Future<List<SourceDocument>>> searches = new LinkedHashMap<>();
        for (String name : sq.sources()) {
            Source source = sources.get(name);
            if (source != null) {
                searches.put(name, executor.submit(() -> searchWithFallback(source, sq.searchQuery())));
            }
        }
        Map<String, List<SourceDocument>> found = new LinkedHashMap<>();
        searches.forEach((name, future) -> {
            try {
                found.put(name, future.get());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (ExecutionException e) {
                log.warn("Source {} failed: {}", name, e.getCause().getMessage());
                warnings.add("Could not read " + name + " (it may be down or rate limited).");
            }
        });

        found.forEach((name, docs) -> log.info("Search '{}' on {} returned {} documents", sq.searchQuery(), name, docs.size()));
        List<SourceDocument> chosen = interleave(found, props.maxDocsPerQuestion());
        if (chosen.isEmpty()) {
            return new SubResult(List.of(), List.of(), warnings, null);
        }
        progress.on("reading", "Reading " + chosen.size() + " sources for: " + sq.question());
        try {
            aiPermits.acquire();
            try {
                List<Note> notes = extractor.extract(sq.question(), chosen);
                return new SubResult(notes, chosen, warnings, null);
            } finally {
                aiPermits.release();
            }
        } catch (AiException e) {
            return new SubResult(List.of(), chosen, warnings, e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new SubResult(List.of(), chosen, warnings, null);
        }
    }

    /**
     * Most sources need every query word to match, so a long query often finds nothing. When a search comes back
     * empty it is retried with fewer words. Errors are not retried (a rate-limited source should not be hit harder).
     */
    private List<SourceDocument> searchWithFallback(Source source, String query) {
        for (String q : withFallbacks(query)) {
            List<SourceDocument> docs = source.search(q, props.resultsPerSource());
            if (!docs.isEmpty()) {
                return docs;
            }
        }
        return List.of();
    }

    /** At most 3 attempts (free APIs have tight limits): the full query, its first two words, its first word. */
    static List<String> withFallbacks(String query) {
        String[] words = query == null ? new String[0] : query.strip().split("\\s+");
        Set<String> queries = new java.util.LinkedHashSet<>();
        if (words.length == 0 || words[0].isEmpty()) {
            return List.of();
        }
        queries.add(String.join(" ", words));
        queries.add(String.join(" ", java.util.Arrays.copyOf(words, Math.min(2, words.length))));
        queries.add(words[0]);
        return List.copyOf(queries);
    }

    /** Takes one document from each source in turn, so one chatty source cannot crowd out the others. */
    static List<SourceDocument> interleave(Map<String, List<SourceDocument>> bySource, int max) {
        List<SourceDocument> chosen = new ArrayList<>();
        Set<String> urls = new HashSet<>();
        for (int round = 0; chosen.size() < max; round++) {
            boolean any = false;
            for (List<SourceDocument> docs : bySource.values()) {
                if (round < docs.size()) {
                    any = true;
                    SourceDocument d = docs.get(round);
                    if (chosen.size() < max && urls.add(d.url())) {
                        chosen.add(d);
                    }
                }
            }
            if (!any) {
                break;
            }
        }
        return chosen;
    }
}
