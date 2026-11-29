package com.devisri.citewise.plan;

import com.devisri.citewise.ai.AiException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Service;

/** Stage 1 of a report: one AI call turns the user's question into a few sub-questions to research. */
@Service
public class Planner {

    /** The source names the researchers know (must match {@code Source.name()}). */
    public static final List<String> KNOWN_SOURCES =
            List.of("wikipedia", "arxiv", "openalex", "hackernews", "github", "stackexchange");

    static final int MAX_SUB_QUESTIONS = 5;

    static final String SYSTEM_PROMPT = """
            You plan research for a technical question. Split it into 3 to 5 focused sub-questions that,
            answered together, answer the whole question. Do not answer anything yourself.

            For each sub-question give:
            - question: the sub-question in plain words
            - searchQuery: 2 to 6 keywords to search for it (no full sentences, no operators)
            - sources: the 1 to 3 best places to look, only from this list:
              wikipedia (background, definitions), arxiv (research papers), openalex (papers with citation counts),
              hackernews (developer opinions and experience), github (real projects and popularity),
              stackexchange (practical problems and answers)

            Also give title: a short title for the report (max 10 words).
            """;

    /** One thing to research. */
    public record SubQuestion(String question, String searchQuery, List<String> sources) {
    }

    /** What the AI returns; also the cleaned result. */
    public record ResearchPlan(String title, List<SubQuestion> subQuestions) {
    }

    private final ChatClient chat;

    public Planner(ChatClient.Builder chatBuilder) {
        this.chat = chatBuilder.build();
    }

    public ResearchPlan plan(String question) {
        ResearchPlan raw;
        try {
            raw = chat.prompt().system(SYSTEM_PROMPT).user(question).call().entity(ResearchPlan.class);
        } catch (RuntimeException e) {
            throw AiException.from(e, "The AI could not plan this question. Please try again.");
        }
        return clean(raw, question);
    }

    /**
     * Trims, caps and repairs what the model returned; never trusts its sizes, names or formatting.
     * If nothing usable came back, researches the original question directly instead of failing.
     */
    static ResearchPlan clean(ResearchPlan raw, String question) {
        String original = question.strip();
        List<SubQuestion> cleaned = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        if (raw != null && raw.subQuestions() != null) {
            for (SubQuestion sq : raw.subQuestions()) {
                if (sq == null || sq.question() == null || sq.question().isBlank() || cleaned.size() >= MAX_SUB_QUESTIONS) {
                    continue;
                }
                String text = limit(sq.question().strip(), 200);
                if (!seen.add(text.toLowerCase(Locale.ROOT))) {
                    continue;
                }
                String query = sq.searchQuery() == null || sq.searchQuery().isBlank() ? text : limit(sq.searchQuery().strip(), 100);
                cleaned.add(new SubQuestion(text, query, cleanSources(sq.sources())));
            }
        }
        if (cleaned.isEmpty()) {
            cleaned.add(new SubQuestion(limit(original, 200), limit(original, 100), KNOWN_SOURCES));
        }
        String title = raw == null || raw.title() == null || raw.title().isBlank() ? original : raw.title().strip();
        return new ResearchPlan(limit(title, 120), List.copyOf(cleaned));
    }

    private static List<String> cleanSources(List<String> given) {
        Set<String> chosen = new LinkedHashSet<>();
        if (given != null) {
            for (String s : given) {
                String name = s == null ? "" : s.strip().toLowerCase(Locale.ROOT);
                if (KNOWN_SOURCES.contains(name) && chosen.size() < 3) {
                    chosen.add(name);
                }
            }
        }
        return chosen.isEmpty() ? KNOWN_SOURCES : List.copyOf(chosen);
    }

    private static String limit(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max).strip();
    }
}
