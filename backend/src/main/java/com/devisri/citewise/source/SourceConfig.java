package com.devisri.citewise.source;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(SourceProperties.class)
public class SourceConfig {
}
