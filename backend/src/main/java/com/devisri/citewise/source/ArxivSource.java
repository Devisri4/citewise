package com.devisri.citewise.source;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import org.springframework.stereotype.Component;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/** arXiv: research papers. The API answers in Atom XML; the abstract is the readable text. */
@Component
public class ArxivSource implements Source {

    private static final String ATOM = "http://www.w3.org/2005/Atom";

    private static final Set<String> FILLER_WORDS = Set.of("vs", "versus", "the", "and", "for", "with", "what", "how",
            "why", "when", "which", "who", "is", "are", "was", "were", "of", "in", "on", "to", "an", "or", "does", "do",
            "can", "between", "about", "from", "that", "this", "use", "using");

    private final SourceFetcher fetcher;

    public ArxivSource(SourceFetcher fetcher) {
        this.fetcher = fetcher;
    }

    @Override
    public String name() {
        return "arxiv";
    }

    @Override
    public List<SourceDocument> search(String query, int limit) {
        // "kafka rabbitmq" becomes all:kafka AND all:rabbitmq (arXiv would otherwise OR the words)
        // filler words ("vs", "the", "what") match no paper, so they would make the AND search return nothing
        String terms = Arrays.stream(query.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}-]+"))
                .filter(t -> t.length() > 1 && !FILLER_WORDS.contains(t))
                .limit(6)
                .map(t -> "all:" + t)
                .collect(Collectors.joining(" AND "));
        if (terms.isEmpty()) {
            return List.of();
        }
        String url = "https://export.arxiv.org/api/query?search_query=" + TextUtil.enc(terms)
                + "&start=0&max_results=" + limit + "&sortBy=relevance";
        Document doc = parse(fetcher.get(url));

        List<SourceDocument> documents = new ArrayList<>();
        NodeList entries = doc.getElementsByTagNameNS(ATOM, "entry");
        for (int i = 0; i < entries.getLength() && documents.size() < limit; i++) {
            Element entry = (Element) entries.item(i);
            String title = TextUtil.collapse(child(entry, "title"));
            String summary = TextUtil.collapse(child(entry, "summary"));
            String id = child(entry, "id").trim();
            if (title.isEmpty() || summary.isEmpty() || id.isEmpty()) {
                continue;
            }
            String link = id.replaceFirst("^http://", "https://");
            documents.add(new SourceDocument(name(), title, link, TextUtil.clip(summary), ""));
        }
        return documents;
    }

    private static String child(Element entry, String tag) {
        NodeList nodes = entry.getElementsByTagNameNS(ATOM, tag);
        return nodes.getLength() == 0 ? "" : nodes.item(0).getTextContent();
    }

    private static Document parse(String xml) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            // XML from the internet is untrusted: no DTDs, so no external-entity (XXE) attacks
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            return factory.newDocumentBuilder().parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new SourceException("arxiv returned a response that is not valid XML", e);
        }
    }
}
