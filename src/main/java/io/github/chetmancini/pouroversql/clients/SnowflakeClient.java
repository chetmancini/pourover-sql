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

import javax.sql.DataSource;
import java.util.Properties;

/**
 * Provide facilities for querying Snowflake. Custom properties (for example
 * {@code warehouse}, {@code role}, {@code schema}) are passed to the driver.
 *
 * Connection setup is unit-tested; it has not been exercised against a live Snowflake account.
 *
 * @author  Chet Mancini
 * @since   2019-03-31
 */
public class SnowflakeClient extends AbstractSQLClient {

    private static final String DEFAULT_HOST = "localhost";

    /**
     * Constructor
     * @param params connection settings.
     */
    public SnowflakeClient(ConnectionParams params) {
        super(params);
    }

    @Override
    protected DataSource initDataSource() {
        Properties props = this.driverProperties();
        if (this.params.database() != null) {
            props.setProperty("db", this.params.database());
        }
        String host = this.host(DEFAULT_HOST);
        String port = this.params.port() != null ? ":" + this.params.port() : "";
        return new DriverManagerDataSource("jdbc:snowflake://" + host + port, props);
    }

    @Override
    protected String getDriverName() {
        return "net.snowflake.client.jdbc.SnowflakeDriver";
    }
}
