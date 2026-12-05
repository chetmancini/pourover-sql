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

package io.github.chetmancini.pouroversql.util;

import io.github.chetmancini.pouroversql.FormatOptions;

import java.sql.Array;
import java.sql.Blob;
import java.sql.Clob;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.SQLXML;
import java.time.temporal.TemporalAccessor;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Plain-JDBC helpers for reading result sets.
 */
public final class ResultSets {

    private ResultSets() {
    }

    /**
     * Map the current row to a map keyed by column label, in column order.
     * If two columns share a label the later one wins. SQL NULL maps to null.
     *
     * <p>Values are materialized while the row is current, so the map stays usable after the
     * connection closes:
     * <ul>
     *   <li>SQL {@link Array} values and direct Java arrays become {@link List}s (nested arrays nest;
     *       {@code byte[]} remains Base64);</li>
     *   <li>{@link Clob} and {@link SQLXML} become a {@link String};</li>
     *   <li>{@link Blob} and {@code byte[]} become a Base64 string (RFC 4648, no line breaks);</li>
     *   <li>any other value whose class is not from {@code java.*} or {@code javax.*} (for example
     *       a driver's {@code PGobject}) becomes its {@code toString()}, unless it is a
     *       {@link Number}, {@link java.util.Date} or {@link TemporalAccessor};</li>
     *   <li>everything else (strings, numbers, booleans, dates and times) is returned as is.</li>
     * </ul>
     * Array, Clob, SQLXML and Blob locators are freed after reading.
     * @param rs a ResultSet positioned on a row
     * @return the row as an ordered map
     * @throws SQLException on JDBC errors
     */
    public static Map<String, Object> toMap(ResultSet rs) throws SQLException {
        return new RowMapping(rs, FormatOptions.defaults()).mapCurrentRow();
    }

    /**
     * Cached column labels and formatted output keys for one result set. Duplicate raw labels keep
     * their first output position, and the later column's value wins when a row is mapped.
     */
    public static final class RowMapping {
        private final ResultSet rs;
        private final List<String> outputKeys;
        private final String[] physicalKeys;

        /**
         * Read and cache the labels and formatted output keys for one result set.
         * @param rs a result set whose metadata remains valid while this mapping is used
         * @param options the output-key formatting options
         * @throws SQLException on JDBC metadata errors
         * @throws IllegalStateException if distinct raw labels format to the same output key
         */
        public RowMapping(ResultSet rs, FormatOptions options) throws SQLException {
            this.rs = rs;
            ResultSetMetaData meta = rs.getMetaData();
            int columns = meta.getColumnCount();
            List<String> rawLabels = new ArrayList<>(columns);
            Map<String, Object> uniqueLabels = new LinkedHashMap<>(columns * 2);
            for (int i = 1; i <= columns; i++) {
                String rawLabel = label(meta, i);
                rawLabels.add(rawLabel);
                uniqueLabels.putIfAbsent(rawLabel, null);
            }
            Map<String, Object> formattedLabels = options.formatKeys(uniqueLabels);
            this.outputKeys = List.copyOf(formattedLabels.keySet());
            Map<String, String> formattedByRaw = new LinkedHashMap<>(uniqueLabels.size() * 2);
            Iterator<String> rawKeys = uniqueLabels.keySet().iterator();
            Iterator<String> formattedKeys = formattedLabels.keySet().iterator();
            while (rawKeys.hasNext()) {
                formattedByRaw.put(rawKeys.next(), formattedKeys.next());
            }
            this.physicalKeys = new String[columns];
            for (int i = 0; i < columns; i++) {
                this.physicalKeys[i] = formattedByRaw.get(rawLabels.get(i));
            }
        }

        /**
         * Return the cached formatted output keys without reading JDBC metadata again.
         * @return an immutable ordered list of unique output keys
         */
        public List<String> outputKeys() {
            return outputKeys;
        }

        /**
         * Map the current row using the cached output keys and the materialization rules documented
         * by {@link #toMap(ResultSet)}. The result set must be positioned on a row, and SQL NULL maps
         * to null.
         * @return a new ordered map for the current row
         * @throws SQLException on JDBC read or value-materialization errors
         */
        public Map<String, Object> mapCurrentRow() throws SQLException {
            Map<String, Object> row = new LinkedHashMap<>(physicalKeys.length * 2);
            for (int i = 0; i < physicalKeys.length; i++) {
                row.put(physicalKeys[i], materialize(rs.getObject(i + 1)));
            }
            return row;
        }
    }

    private static Object materialize(Object value) throws SQLException {
        return switch (value) {
            case null -> null;
            case Array array -> {
                try {
                    yield materializeArray(array.getArray());
                } finally {
                    free(array::free);
                }
            }
            case Clob clob -> {
                try {
                    long length = clob.length();
                    yield length == 0 ? "" : clob.getSubString(1, Math.toIntExact(length));
                } finally {
                    free(clob::free);
                }
            }
            case SQLXML xml -> {
                try {
                    yield xml.getString();
                } finally {
                    free(xml::free);
                }
            }
            case Blob blob -> {
                try {
                    long length = blob.length();
                    yield base64(length == 0 ? new byte[0] : blob.getBytes(1, Math.toIntExact(length)));
                } finally {
                    free(blob::free);
                }
            }
            case byte[] bytes -> base64(bytes);
            case Number number -> number;
            case java.util.Date date -> date;
            case TemporalAccessor temporal -> temporal;
            case Object array when array.getClass().isArray() -> materializeArray(array);
            case Object platform when isPlatformType(platform.getClass()) -> platform;
            default -> value.toString();
        };
    }

    private static List<Object> materializeArray(Object array) throws SQLException {
        if (array == null) {
            return null;
        }
        if (!array.getClass().isArray()) {
            List<Object> single = new ArrayList<>(1);
            single.add(materialize(array));
            return single;
        }
        int length = java.lang.reflect.Array.getLength(array);
        List<Object> list = new ArrayList<>(length);
        for (int i = 0; i < length; i++) {
            Object element = java.lang.reflect.Array.get(array, i);
            // Multi-dimensional arrays (pgjdbc returns Integer[][]) nest; byte[] stays a Base64 leaf.
            boolean nested = element != null && element.getClass().isArray() && !(element instanceof byte[]);
            list.add(nested ? materializeArray(element) : materialize(element));
        }
        return list;
    }

    private static String base64(byte[] bytes) {
        return Base64.getEncoder().encodeToString(bytes);
    }

    private static boolean isPlatformType(Class<?> type) {
        String name = type.getName();
        return name.startsWith("java.") || name.startsWith("javax.");
    }

    @FunctionalInterface
    private interface SqlAction {
        void run() throws SQLException;
    }

    /** Frees a locator; drivers that do not support free() are ignored. */
    private static void free(SqlAction action) {
        try {
            action.run();
        } catch (SQLException | UnsupportedOperationException | AbstractMethodError e) {
            // Best effort: the value has already been read.
        }
    }

    /**
     * The distinct column labels of a result, in column order, using the same naming as
     * {@link #toMap(ResultSet)} (a repeated label appears once, at its first position).
     * @param rs a ResultSet
     * @return the column labels
     * @throws SQLException on JDBC errors
     */
    public static List<String> columnLabels(ResultSet rs) throws SQLException {
        ResultSetMetaData meta = rs.getMetaData();
        Set<String> labels = new LinkedHashSet<>();
        for (int i = 1; i <= meta.getColumnCount(); i++) {
            labels.add(label(meta, i));
        }
        return new ArrayList<>(labels);
    }

    private static String label(ResultSetMetaData meta, int column) throws SQLException {
        String label = meta.getColumnLabel(column);
        if (label == null || label.isEmpty()) {
            label = meta.getColumnName(column);
        }
        return label;
    }
}
