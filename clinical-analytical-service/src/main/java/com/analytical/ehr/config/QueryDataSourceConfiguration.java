package com.analytical.ehr.config;

import com.zaxxer.hikari.HikariDataSource;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;

import javax.sql.DataSource;
import java.util.regex.Pattern;

@Configuration
public class QueryDataSourceConfiguration {
    private static final Pattern SAFE_ROLE = Pattern.compile("[a-z][a-z0-9_]*");

    @Bean
    @Primary
    public JdbcTemplate jdbcTemplate(DataSource dataSource) {
        return new JdbcTemplate(dataSource);
    }

    @Bean(name = "queryJdbcTemplate")
    public JdbcTemplate queryJdbcTemplate(
            @Qualifier("jdbcTemplate") JdbcTemplate writer,
            @Value("${query.readonly.enabled:true}") boolean enabled,
            @Value("${query.readonly.provision-role:true}") boolean provisionRole,
            @Value("${query.readonly.username:amr_query_reader}") String username,
            @Value("${query.readonly.password:${QUERY_DB_PASSWORD:}}") String password,
            @Value("${DB_PASSWORD:}") String writerPassword,
            @Value("${DB_URL}") String url,
            @Value("${query.readonly.pool-size:5}") int poolSize,
            @Value("${query.readonly.work-mem-mb:64}") int workMemMb) {
        if (!enabled) throw new IllegalStateException("Read-only query datasource must remain enabled");
        if (!SAFE_ROLE.matcher(username).matches() || password.isBlank()) {
            throw new IllegalStateException("Configure a valid read-only query database username and password");
        }
        if (!writerPassword.isBlank() && password.equals(writerPassword)) {
            throw new IllegalStateException("The read-only query database password must differ from the writer password");
        }
        if (workMemMb < 4 || workMemMb > 256) {
            throw new IllegalStateException("Read-only query work memory must be between 4 and 256 MiB");
        }
        if (provisionRole) provision(writer, username, password);
        HikariDataSource source = new HikariDataSource();
        source.setJdbcUrl(url);
        source.setUsername(username);
        source.setPassword(password);
        source.setReadOnly(true);
        source.setConnectionInitSql("SET work_mem = '" + workMemMb + "MB'");
        source.setMaximumPoolSize(Math.max(1, Math.min(poolSize, 10)));
        source.setPoolName("readonly-query-pool");
        JdbcTemplate queryTemplate = new JdbcTemplate(source);
        queryTemplate.setQueryTimeout(30);
        return queryTemplate;
    }

    private void provision(JdbcTemplate writer, String username, String password) {
        String role = '"' + username + '"';
        String escapedPassword = password.replace("'", "''");
        Boolean roleExists = writer.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = ?)", Boolean.class, username);
        writer.execute((Boolean.TRUE.equals(roleExists) ? "ALTER ROLE " : "CREATE ROLE ")
                + role + " LOGIN PASSWORD '" + escapedPassword + "'");
        String database = writer.queryForObject("SELECT current_database()", String.class);
        String quotedDatabase = "\"" + database.replace("\"", "\"\"") + "\"";
        writer.execute("GRANT CONNECT ON DATABASE " + quotedDatabase + " TO " + role);
        writer.execute("GRANT USAGE ON SCHEMA public TO " + role);
        writer.execute("REVOKE ALL PRIVILEGES ON ALL TABLES IN SCHEMA public FROM " + role);
        writer.execute("GRANT SELECT ON ALL TABLES IN SCHEMA public TO " + role);
        writer.execute("ALTER DEFAULT PRIVILEGES IN SCHEMA public REVOKE ALL ON TABLES FROM " + role);
        writer.execute("ALTER DEFAULT PRIVILEGES IN SCHEMA public GRANT SELECT ON TABLES TO " + role);
        Boolean unsafe = writer.queryForObject("""
                SELECT EXISTS (
                    SELECT 1 FROM pg_roles r
                    WHERE (r.rolsuper OR r.rolbypassrls)
                      AND pg_has_role(?::name, r.oid, 'MEMBER')
                ) OR EXISTS (
                    SELECT 1 FROM pg_class c
                    JOIN pg_namespace n ON n.oid = c.relnamespace
                    WHERE n.nspname = 'public'
                      AND c.relkind IN ('r', 'p', 'm')
                      AND pg_has_role(?::name, c.relowner, 'MEMBER')
                )
                """, Boolean.class, username, username);
        if (Boolean.TRUE.equals(unsafe)) {
            throw new IllegalStateException("Read-only query database role must not be privileged or own analytical relations");
        }
    }
}
