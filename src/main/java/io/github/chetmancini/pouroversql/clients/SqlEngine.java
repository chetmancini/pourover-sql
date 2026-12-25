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

import java.util.Locale;

/**
 * The type of database to connect to.
 */
public enum SqlEngine {
    ATHENA,
    SQLSERVER,
    MYSQL,
    POSTGRESQL,
    ORACLE,
    INFORMIX,
    REDSHIFT,
    BIGQUERY,
    SNOWFLAKE;

    private static String normalizeName(String name) {
        String cleaned = name.toUpperCase(Locale.ROOT).replace(' ', '_');
        return switch (cleaned) {
            case "AWSATHENA", "AWS_ATHENA" -> ATHENA.name();
            case "AZURE", "SQL_SERVER", "MS_SQL", "MICROSOFT_SQL_SERVER", "MS_SQL_SERVER", "MSSQL" ->
                    SQLSERVER.name();
            case "MARIADB", "MARIA" -> MYSQL.name();
            case "ORACLE_DB" -> ORACLE.name();
            case "POSTGRES" -> POSTGRESQL.name();
            case "IBM_INFORMIX" -> INFORMIX.name();
            default -> cleaned;
        };
    }

    /**
     * Case-insensitive lookup that also accepts common aliases (for example
     * {@code mssql}, {@code mariadb}, {@code postgres} and names with spaces).
     * @param name the engine name, or null
     * @return the matching engine, or null when the name is unknown or null
     */
    public static SqlEngine byName(String name) {
        if (name == null) {
            return null;
        }
        String normalized = normalizeName(name);
        try {
            return SqlEngine.valueOf(normalized);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

}
