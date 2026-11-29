package com.devisri.citewise.store;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class DatabaseConfigTest {

    @Test
    void convertsANeonUrlIntoJdbcWithSeparateUserAndPassword() {
        var jdbc = DatabaseConfig.toJdbc("postgresql://neon_user:p%40ss@ep-cool-123.aws.neon.tech/citewise?sslmode=require");

        assertThat(jdbc.url()).isEqualTo("jdbc:postgresql://ep-cool-123.aws.neon.tech/citewise?sslmode=require");
        assertThat(jdbc.user()).isEqualTo("neon_user");
        assertThat(jdbc.password()).isEqualTo("p@ss");
    }

    @Test
    void keepsAnExplicitPortAndAcceptsThePostgresScheme() {
        assertThat(DatabaseConfig.toJdbc("postgres://u:p@localhost:5433/db").url()).isEqualTo("jdbc:postgresql://localhost:5433/db");
    }

    @Test
    void passesAReadyJdbcUrlThrough() {
        var jdbc = DatabaseConfig.toJdbc("jdbc:postgresql://h/db");

        assertThat(jdbc.url()).isEqualTo("jdbc:postgresql://h/db");
        assertThat(jdbc.user()).isNull();
    }

    @Test
    void rejectsOtherSchemes() {
        assertThatThrownBy(() -> DatabaseConfig.toJdbc("mysql://u:p@h/db")).isInstanceOf(IllegalArgumentException.class);
    }
}
