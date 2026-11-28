package com.devisri.citewise.source;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

/** Stack Overflow (via the Stack Exchange API): practical problems that have an accepted answer. */
@Component
public class StackExchangeSource implements Source {

    private final SourceFetcher fetcher;
    private final ObjectMapper mapper;

    public StackExchangeSource(SourceFetcher fetcher, ObjectMapper mapper) {
        this.fetcher = fetcher;
        this.mapper = mapper;
    }

    @Override
    public String name() {
        return "stackexchange";
    }

    @Override
    public List<SourceDocument> search(String query, int limit) {
        String url = "https://api.stackexchange.com/2.3/search/advanced?order=desc&sort=relevance&q=" + TextUtil.enc(query)
                + "&site=stackoverflow&accepted=True&filter=withbody&pagesize=" + limit;
        JsonNode items = TextUtil.json(mapper, fetcher.get(url), name()).path("items");

        List<SourceDocument> documents = new ArrayList<>();
        for (JsonNode question : items) {
            String title = TextUtil.unescape(TextUtil.text(question, "title"));
            String link = TextUtil.text(question, "link");
            String body = TextUtil.stripHtml(TextUtil.text(question, "body"));
            if (title.isEmpty() || link.isEmpty() || body.isEmpty()) {
                continue;
            }
            documents.add(new SourceDocument(name(), title, link, TextUtil.clip(body),
                    "score " + question.path("score").asInt(0)));
            if (documents.size() >= limit) {
                break;
            }
        }
        return documents;
    }
}
