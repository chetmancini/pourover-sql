/*
Copyright 2019-present, Simon Data, Inc.

Licensed under the Apache License, Version 2.0 (the "License");
you may not use this file except in compliance with the License.
You may obtain a copy of the License at:
http://www.apache.org/licenses/LICENSE-2.0

Unless required by applicable law or agreed to in writing, software
distributed under the License is distributed on an "AS IS" BASIS,
WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
See the License for the specific language governing permissions and
limitations under the License.
 */
package io.github.chetmancini.pouroversql.clients;

import io.github.chetmancini.pouroversql.ConnectionParams;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.sql.DataSource;
import java.util.Locale;
import java.util.Objects;
import java.util.Properties;
import java.util.function.Consumer;

/**
 * Subclass for all different engine types. Each subclass turns {@link ConnectionParams}
 * into an engine-specific {@link DataSource}.
 */
public abstract class AbstractSQLClient implements SQLClient {

    private static final Logger logger = LoggerFactory.getLogger(AbstractSQLClient.class);

    protected final ConnectionParams params;
    private final Properties properties;
    private final EngineDrivers.DriverInfo driver;

    /**
     * Constructor
     * @param params connection settings.
     * @param engine the built-in engine whose driver and defaults this client uses
     */
    AbstractSQLClient(ConnectionParams params, SqlEngine engine) {
        this.params = Objects.requireNonNull(params, "params");
        this.driver = Objects.requireNonNull(EngineDrivers.forEngine(Objects.requireNonNull(engine, "engine")), "driver");
        // properties() returns a fresh copy owned by this client; read it repeatedly without recopying.
        this.properties = params.properties();
    }

    protected abstract DataSource initDataSource();

    @Override
    public DataSource dataSource() {
        this.loadDriver();
        return this.initDataSource();
    }

    /**
     * Best-effort driver registration. A missing driver is not fatal here: DriverManager
     * may still find it via service discovery, and a real failure surfaces on connect.
     */
    private void loadDriver() {
        try {
            Class.forName(this.driver.driverClass());
        } catch (ClassNotFoundException | LinkageError e) {
            logger.debug("JDBC driver class not found: {}", this.driver.driverClass());
        }
    }

    protected String host() {
        return params.host() != null ? params.host() : this.driver.defaultHost();
    }

    protected int port() {
        return params.port() != null ? params.port() : this.driver.defaultPort();
    }

    protected String stringProperty(String key) {
        return properties.getProperty(key);
    }

    protected Boolean booleanProperty(String key) {
        return toBooleanObject(properties.getProperty(key));
    }

    protected void applyStringProperty(String key, Consumer<String> setter) {
        String value = stringProperty(key);
        if (value != null) {
            setter.accept(value);
        }
    }

    protected void applyBooleanProperty(String key, Consumer<Boolean> setter) {
        Boolean value = booleanProperty(key);
        if (value != null) {
            setter.accept(value);
        }
    }

    /**
     * Builds driver connection properties: every custom property, then user and password.
     */
    protected Properties driverProperties() {
        Properties props = new Properties();
        props.putAll(properties);
        if (params.user() != null) {
            props.setProperty("user", params.user());
        }
        if (params.password() != null) {
            props.setProperty("password", params.password());
        }
        return props;
    }

    private static Boolean toBooleanObject(String value) {
        if (value == null) {
            return null;
        }
        return switch (value.trim().toLowerCase(Locale.ROOT)) {
            case "true", "t", "yes", "y", "on", "1" -> Boolean.TRUE;
            case "false", "f", "no", "n", "off", "0" -> Boolean.FALSE;
            default -> null;
        };
    }
}
