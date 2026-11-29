package com.devisri.citewise.source;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

/** GitHub: real projects and their popularity (the repository description is the readable text). */
@Component
public class GitHubSource implements Source {

    private final SourceFetcher fetcher;
    private final ObjectMapper mapper;

    public GitHubSource(SourceFetcher fetcher, ObjectMapper mapper) {
        this.fetcher = fetcher;
        this.mapper = mapper;
    }

    @Override
    public String name() {
        return "github";
    }

    @Override
    public List<SourceDocument> search(String query, int limit) {
        String url = "https://api.github.com/search/repositories?q=" + TextUtil.enc(query)
                + "&sort=stars&order=desc&per_page=" + limit;
        JsonNode items = TextUtil.json(mapper, fetcher.get(url), name()).path("items");

        List<SourceDocument> documents = new ArrayList<>();
        for (JsonNode repo : items) {
            String name = TextUtil.text(repo, "full_name");
            String link = TextUtil.text(repo, "html_url");
            String description = TextUtil.collapse(TextUtil.text(repo, "description"));
            if (name.isEmpty() || link.isEmpty() || description.isEmpty()) {
                continue;
            }
            documents.add(new SourceDocument(this.name(), name, link, TextUtil.clip(description),
                    repo.path("stargazers_count").asInt(0) + " stars"));
            if (documents.size() >= limit) {
                break;
            }
        }
        return documents;
    }
}
