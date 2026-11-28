package com.devisri.citewise.source;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/** OpenAlex: paper search with citation counts. Abstracts arrive as an inverted index and are rebuilt. */
@Component
public class OpenAlexSource implements Source {

    private final SourceFetcher fetcher;
    private final ObjectMapper mapper;
    private final SourceProperties properties;

    public OpenAlexSource(SourceFetcher fetcher, ObjectMapper mapper, SourceProperties properties) {
        this.fetcher = fetcher;
        this.mapper = mapper;
        this.properties = properties;
    }

    @Override
    public String name() {
        return "openalex";
    }

    @Override
    public List<SourceDocument> search(String query, int limit) {
        String url = "https://api.openalex.org/works?search=" + TextUtil.enc(query)
                + "&per-page=" + limit
                + "&select=id,doi,display_name,publication_year,cited_by_count,abstract_inverted_index";
        if (!properties.openalexApiKey().isBlank()) {
            url += "&api_key=" + TextUtil.enc(properties.openalexApiKey());
        }
        JsonNode results = TextUtil.json(mapper, fetcher.get(url), name()).path("results");

        List<SourceDocument> documents = new ArrayList<>();
        for (JsonNode work : results) {
            String title = TextUtil.text(work, "display_name");
            String abstractText = rebuildAbstract(work.path("abstract_inverted_index"));
            String link = TextUtil.text(work, "doi");
            if (link.isEmpty()) {
                link = TextUtil.text(work, "id");
            }
            if (title.isEmpty() || abstractText.isEmpty() || link.isEmpty()) {
                continue;
            }
            String detail = "cited by " + work.path("cited_by_count").asInt(0)
                    + (work.hasNonNull("publication_year") ? ", " + work.path("publication_year").asInt() : "");
            documents.add(new SourceDocument(name(), title, link, TextUtil.clip(abstractText), detail));
            if (documents.size() >= limit) {
                break;
            }
        }
        return documents;
    }

    /** OpenAlex stores {"word": [positions]}; put each word back at its positions. */
    static String rebuildAbstract(JsonNode inverted) {
        if (inverted == null || !inverted.isObject()) {
            return "";
        }
        int size = 0;
        for (JsonNode positions : inverted) {
            for (JsonNode p : positions) {
                size = Math.max(size, p.asInt() + 1);
            }
        }
        if (size == 0 || size > 20_000) {
            return "";
        }
        String[] words = new String[size];
        Iterator<Map.Entry<String, JsonNode>> fields = inverted.fields();
        while (fields.hasNext()) {
            Map.Entry<String, JsonNode> field = fields.next();
            for (JsonNode p : field.getValue()) {
                words[p.asInt()] = field.getKey();
            }
        }
        StringBuilder out = new StringBuilder();
        for (String word : words) {
            if (word != null) {
                out.append(word).append(' ');
            }
        }
        return TextUtil.collapse(out.toString());
    }
}
