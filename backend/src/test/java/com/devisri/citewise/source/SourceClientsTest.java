package com.devisri.citewise.source;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Each client parses a response recorded from the real API (src/test/resources/fixtures); no network is used. */
class SourceClientsTest {

    private final ObjectMapper mapper = new ObjectMapper();
    private final List<String> requested = new ArrayList<>();

    private SourceFetcher fixture(String file) {
        return url -> {
            requested.add(url);
            try (var in = getClass().getResourceAsStream("/fixtures/" + file)) {
                return new String(in.readAllBytes(), StandardCharsets.UTF_8);
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
        };
    }

    @Test
    void wikipediaReturnsArticlesInRankOrderWithLinks() {
        var docs = new WikipediaSource(fixture("wikipedia.json"), mapper).search("Apache Kafka", 2);

        assertThat(docs).hasSize(2);
        assertThat(docs.get(0).title()).isEqualTo("Apache Kafka");
        assertThat(docs.get(0).url()).isEqualTo("https://en.wikipedia.org/wiki/Apache_Kafka");
        assertThat(docs.get(0).text()).startsWith("Apache Kafka is a distributed event store");
        assertThat(docs).allSatisfy(d -> assertThat(d.source()).isEqualTo("wikipedia"));
        assertThat(requested.get(0)).startsWith("https://en.wikipedia.org/w/api.php").contains("gsrsearch=Apache+Kafka");
    }

    @Test
    void arxivReadsAbstractsFromAtomXml() {
        var docs = new ArxivSource(fixture("arxiv.xml")).search("hallucination detection", 2);

        assertThat(docs).hasSize(2);
        assertThat(docs.get(0).title()).startsWith("OpenHalDet");
        assertThat(docs.get(0).url()).isEqualTo("https://arxiv.org/abs/2606.06959v1");
        assertThat(docs.get(0).text()).startsWith("Hallucination detection is essential");
        // words are joined with AND, not OR
        assertThat(requested.get(0)).contains("all%3Ahallucination+AND+all%3Adetection");
    }

    @Test
    void arxivDropsFillerWordsAndSkipsEmptyQueries() {
        new ArxivSource(fixture("arxiv.xml")).search("What is Kafka vs RabbitMQ?", 2);

        assertThat(requested.get(0)).contains("search_query=all%3Akafka+AND+all%3Arabbitmq&");
        assertThat(new ArxivSource(fixture("arxiv.xml")).search("what is the", 2)).isEmpty();
        assertThat(requested).hasSize(1); // the empty query made no request
    }

    @Test
    void arxivRejectsXmlWithADoctype() {
        SourceFetcher evil = url -> "<?xml version=\"1.0\"?><!DOCTYPE feed [<!ENTITY x SYSTEM \"file:///etc/passwd\">]><feed/>";

        assertThatThrownBy(() -> new ArxivSource(evil).search("kafka", 1)).isInstanceOf(SourceException.class);
    }

    @Test
    void openAlexRebuildsTheAbstractAndShowsCitations() {
        var docs = new OpenAlexSource(fixture("openalex.json"), mapper, new SourceProperties("", "", null))
                .search("hallucination detection", 2);

        assertThat(docs).isNotEmpty();
        var first = docs.get(0);
        assertThat(first.title()).startsWith("Hallucination Detection and Hallucination Mitigation");
        assertThat(first.url()).isEqualTo("https://doi.org/10.48550/arxiv.2401.08358");
        assertThat(first.text()).startsWith("Large language models (LLMs), including ChatGPT, Bard, and");
        assertThat(first.detail()).isEqualTo("cited by 74, 2024");
        assertThat(requested.get(0)).doesNotContain("api_key");
    }

    @Test
    void openAlexSendsTheApiKeyOnlyWhenConfigured() {
        new OpenAlexSource(fixture("openalex.json"), mapper, new SourceProperties("", "abc123", null)).search("x", 1);

        assertThat(requested.get(0)).contains("&api_key=abc123");
    }

    @Test
    void openAlexAbstractRebuildPlacesWordsAtTheirPositions() throws Exception {
        var inverted = mapper.readTree("{\"world\":[1],\"Hello\":[0],\"again\":[2,3]}");

        assertThat(OpenAlexSource.rebuildAbstract(inverted)).isEqualTo("Hello world again again");
        assertThat(OpenAlexSource.rebuildAbstract(mapper.readTree("null"))).isEmpty();
    }

    @Test
    void hackerNewsTurnsCommentHtmlIntoPlainText() {
        var docs = new HackerNewsSource(fixture("hackernews.json"), mapper).search("kafka vs rabbitmq", 2);

        assertThat(docs).isNotEmpty();
        assertThat(docs).allSatisfy(d -> {
            assertThat(d.url()).startsWith("https://news.ycombinator.com/item?id=");
            assertThat(d.text()).isNotBlank().doesNotContain("<p>", "<a ", "&#x27;", "<em>");
            assertThat(d.title()).startsWith("Comment on: ");
        });
        assertThat(docs.get(0).text()).contains("I heard comparisons with other technologies before, like RabbitMQ [1]");
    }

    @Test
    void gitHubReturnsReposWithStarCounts() {
        var docs = new GitHubSource(fixture("github.json"), mapper).search("kafka", 2);

        assertThat(docs).isNotEmpty();
        assertThat(docs).allSatisfy(d -> {
            assertThat(d.url()).startsWith("https://github.com/");
            assertThat(d.title()).contains("/");
            assertThat(d.text()).isNotBlank();
            assertThat(d.detail()).matches("\\d+ stars");
        });
        assertThat(requested.get(0)).contains("sort=stars");
    }

    @Test
    void stackExchangeReturnsCleanQuestionsWithScore() {
        var docs = new StackExchangeSource(fixture("stackexchange.json"), mapper).search("kafka vs rabbitmq", 2);

        assertThat(docs).isNotEmpty();
        assertThat(docs).allSatisfy(d -> {
            assertThat(d.url()).startsWith("https://stackoverflow.com/questions/");
            assertThat(d.title()).doesNotContain("&#", "&quot;");
            assertThat(d.text()).isNotBlank().doesNotContain("<p>", "<code>");
            assertThat(d.detail()).startsWith("score ");
        });
        assertThat(requested.get(0)).contains("accepted=True").contains("site=stackoverflow");
    }

    @Test
    void everyClientOnlyBuildsUrlsOnTheAllowlist() {
        var allowed = new AllowedHosts();
        List<Source> sources = List.of(
                new WikipediaSource(fixture("wikipedia.json"), mapper),
                new ArxivSource(fixture("arxiv.xml")),
                new OpenAlexSource(fixture("openalex.json"), mapper, new SourceProperties("", "k", null)),
                new HackerNewsSource(fixture("hackernews.json"), mapper),
                new GitHubSource(fixture("github.json"), mapper),
                new StackExchangeSource(fixture("stackexchange.json"), mapper));

        // a hostile query must stay inside the query string and never change the host
        sources.forEach(s -> s.search("a b&host=evil.com/../../ #x", 1));

        assertThat(requested).hasSize(6).allSatisfy(allowed::check);
    }

    @Test
    void badJsonBecomesASourceException() {
        SourceFetcher junk = url -> "<html>not json</html>";

        assertThatThrownBy(() -> new GitHubSource(junk, mapper).search("x", 1))
                .isInstanceOf(SourceException.class)
                .hasMessageContaining("not valid JSON");
    }

    @Test
    void stripHtmlHandlesTagsEntitiesAndWhitespace() {
        assertThat(TextUtil.stripHtml("Use <code>a &lt; b</code><p>it&#x27;s &amp; fine&#33;</p>\n\n  ok"))
                .isEqualTo("Use a < b it's & fine! ok");
        assertThat(TextUtil.clip("x".repeat(7000))).hasSize(TextUtil.MAX_TEXT);
    }
}
