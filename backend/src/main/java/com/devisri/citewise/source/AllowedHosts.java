package com.devisri.citewise.source;

import java.net.URI;
import java.util.Locale;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * The allowlist: the only hosts CiteWise may ever call. Nothing the user types becomes a host, and
 * redirects are never followed, so there is no way to point the server at an internal address (SSRF).
 */
@Component
public class AllowedHosts {

    public static final Set<String> DEFAULT_HOSTS = Set.of(
            "en.wikipedia.org",
            "export.arxiv.org",
            "api.openalex.org",
            "hn.algolia.com",
            "api.github.com",
            "api.stackexchange.com");

    private final Set<String> hosts;
    private final boolean requireHttps;

    public AllowedHosts() {
        this(DEFAULT_HOSTS, true);
    }

    /** Test-only way to allow a local test server; production always uses the default constructor. */
    AllowedHosts(Set<String> hosts, boolean requireHttps) {
        this.hosts = Set.copyOf(hosts);
        this.requireHttps = requireHttps;
    }

    /** Returns the parsed URI if it is allowed, otherwise throws {@link SourceNotAllowedException}. */
    public URI check(String url) {
        URI uri;
        try {
            uri = URI.create(url);
        } catch (IllegalArgumentException e) {
            throw new SourceNotAllowedException("Not a valid URL");
        }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        boolean schemeOk = scheme.equals("https") || (!requireHttps && scheme.equals("http"));
        if (!schemeOk) {
            throw new SourceNotAllowedException("Only https URLs are allowed");
        }
        if (uri.getRawUserInfo() != null) {
            throw new SourceNotAllowedException("URLs with credentials are not allowed");
        }
        String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
        if (!hosts.contains(host)) {
            throw new SourceNotAllowedException("Host is not on the allowlist: " + host);
        }
        return uri;
    }
}
