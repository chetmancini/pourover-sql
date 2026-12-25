/*
 * Copyright 2026 Chet Mancini
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package io.github.chetmancini.pouroversql.clients;

/**
 * Driver class, diagnostics and connection defaults for each built-in engine.
 */
final class EngineDrivers {

    private static final String LOCALHOST = "localhost";

    record DriverInfo(String driverClass, String displayName, String artifact, String defaultHost, int defaultPort) {
    }

    private static final DriverInfo ATHENA = new DriverInfo(
            "com.amazon.athena.jdbc.AthenaDriver",
            "Athena",
            "the official AWS Athena JDBC driver (downloaded from AWS, not on Maven Central)",
            null,
            0);
    private static final DriverInfo SQLSERVER = new DriverInfo(
            "com.microsoft.sqlserver.jdbc.SQLServerDriver",
            "SQL Server",
            "com.microsoft.sqlserver:mssql-jdbc",
            LOCALHOST,
            1433);
    private static final DriverInfo MYSQL = new DriverInfo(
            "com.mysql.cj.jdbc.Driver",
            "MySQL",
            "com.mysql:mysql-connector-j",
            LOCALHOST,
            3306);
    private static final DriverInfo POSTGRESQL = new DriverInfo(
            "org.postgresql.Driver",
            "PostgreSQL",
            "org.postgresql:postgresql",
            LOCALHOST,
            5432);
    private static final DriverInfo REDSHIFT = new DriverInfo(
            "com.amazon.redshift.Driver",
            "Redshift",
            "com.amazon.redshift:redshift-jdbc42",
            LOCALHOST,
            5439);
    private static final DriverInfo INFORMIX = new DriverInfo(
            "com.informix.jdbc.IfxDriver",
            "Informix",
            "com.ibm.informix:jdbc",
            LOCALHOST,
            1526);
    private static final DriverInfo SNOWFLAKE = new DriverInfo(
            "net.snowflake.client.jdbc.SnowflakeDriver",
            "Snowflake",
            "net.snowflake:snowflake-jdbc",
            LOCALHOST,
            0);

    private EngineDrivers() {
    }

    static DriverInfo forEngine(SqlEngine engine) {
        return switch (engine) {
            case ATHENA -> ATHENA;
            case SQLSERVER -> SQLSERVER;
            case MYSQL -> MYSQL;
            case POSTGRESQL -> POSTGRESQL;
            case REDSHIFT -> REDSHIFT;
            case INFORMIX -> INFORMIX;
            case SNOWFLAKE -> SNOWFLAKE;
            case ORACLE, BIGQUERY -> null;
        };
    }
}
