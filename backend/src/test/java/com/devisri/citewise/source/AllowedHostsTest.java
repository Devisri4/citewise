package com.devisri.citewise.source;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class AllowedHostsTest {

    private final AllowedHosts allowed = new AllowedHosts();

    @ParameterizedTest
    @ValueSource(strings = {
            "https://en.wikipedia.org/w/api.php?x=1",
            "https://export.arxiv.org/api/query?search_query=all:x",
            "https://api.openalex.org/works?search=x",
            "https://hn.algolia.com/api/v1/search?query=x",
            "https://api.github.com/search/repositories?q=x",
            "https://api.stackexchange.com/2.3/search/advanced?q=x",
            "https://API.GitHub.com/search/repositories"})
    void allowsTheSixSources(String url) {
        assertThat(allowed.check(url)).isNotNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "https://evil.com/",
            "http://api.github.com/search",                  // not https
            "https://api.github.com.evil.com/",              // look-alike host
            "https://evil.com/api.github.com",               // allowed name only in the path
            "https://api.github.com@evil.com/",              // credentials trick: real host is evil.com
            "https://user:pw@api.github.com/",               // credentials not allowed at all
            "https://localhost/",
            "https://127.0.0.1/",
            "https://169.254.169.254/latest/meta-data/",     // cloud metadata address
            "https://[::1]/",
            "file:///etc/passwd",
            "ftp://api.github.com/",
            "//api.github.com/",                             // no scheme
            "not a url"})
    void rejectsEverythingElse(String url) {
        assertThatThrownBy(() -> allowed.check(url)).isInstanceOf(SourceNotAllowedException.class);
    }
}
