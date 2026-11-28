package com.devisri.citewise.source;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Component;

/** Wikipedia: background and definitions (plain-text intro of the best matching articles). */
@Component
public class WikipediaSource implements Source {

    private final SourceFetcher fetcher;
    private final ObjectMapper mapper;

    public WikipediaSource(SourceFetcher fetcher, ObjectMapper mapper) {
        this.fetcher = fetcher;
        this.mapper = mapper;
    }

    @Override
    public String name() {
        return "wikipedia";
    }

    @Override
    public List<SourceDocument> search(String query, int limit) {
        String url = "https://en.wikipedia.org/w/api.php?action=query&generator=search&gsrsearch=" + TextUtil.enc(query)
                + "&gsrlimit=" + limit
                + "&prop=extracts&exintro=1&explaintext=1&exlimit=max&format=json&redirects=1";
        JsonNode pages = TextUtil.json(mapper, fetcher.get(url), name()).path("query").path("pages");

        List<JsonNode> sorted = new ArrayList<>();
        pages.forEach(sorted::add);
        sorted.sort(Comparator.comparingInt(p -> p.path("index").asInt(Integer.MAX_VALUE)));

        List<SourceDocument> documents = new ArrayList<>();
        for (JsonNode page : sorted) {
            String title = TextUtil.text(page, "title");
            String text = TextUtil.collapse(TextUtil.text(page, "extract"));
            if (title.isEmpty() || text.isEmpty()) {
                continue;
            }
            String pageUrl = "https://en.wikipedia.org/wiki/" + TextUtil.enc(title.replace(' ', '_'));
            documents.add(new SourceDocument(name(), title, pageUrl, TextUtil.clip(text), ""));
        }
        return documents.size() > limit ? documents.subList(0, limit) : documents;
    }
}
