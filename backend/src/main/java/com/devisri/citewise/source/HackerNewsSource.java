package com.devisri.citewise.source;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

/** Hacker News (Algolia): developer opinions and experience, taken from comments. */
@Component
public class HackerNewsSource implements Source {

    private final SourceFetcher fetcher;
    private final ObjectMapper mapper;

    public HackerNewsSource(SourceFetcher fetcher, ObjectMapper mapper) {
        this.fetcher = fetcher;
        this.mapper = mapper;
    }

    @Override
    public String name() {
        return "hackernews";
    }

    @Override
    public List<SourceDocument> search(String query, int limit) {
        String url = "https://hn.algolia.com/api/v1/search?query=" + TextUtil.enc(query)
                + "&tags=comment&hitsPerPage=" + limit;
        JsonNode hits = TextUtil.json(mapper, fetcher.get(url), name()).path("hits");

        List<SourceDocument> documents = new ArrayList<>();
        for (JsonNode hit : hits) {
            String text = TextUtil.stripHtml(TextUtil.text(hit, "comment_text"));
            String id = TextUtil.text(hit, "objectID");
            if (text.isEmpty() || id.isEmpty()) {
                continue;
            }
            String story = TextUtil.unescape(TextUtil.text(hit, "story_title"));
            String title = story.isEmpty() ? "Hacker News comment" : "Comment on: " + story;
            String author = TextUtil.text(hit, "author");
            documents.add(new SourceDocument(name(), title, "https://news.ycombinator.com/item?id=" + id,
                    TextUtil.clip(text), author.isEmpty() ? "" : "by " + author));
            if (documents.size() >= limit) {
                break;
            }
        }
        return documents;
    }
}
