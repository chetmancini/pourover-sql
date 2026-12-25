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
package io.github.chetmancini.pouroversql;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;

/**
 * Borrows a JDBC connection for one query, owns the read-only transaction wrapper, and closes the
 * query resources, transaction and connection in that order.
 */
final class ManagedConnection implements AutoCloseable {

    private static final Logger logger = LoggerFactory.getLogger(ManagedConnection.class);

    private final Connection connection;
    private final boolean managedTransaction;

    private ManagedConnection(Connection connection, boolean managedTransaction) {
        this.connection = connection;
        this.managedTransaction = managedTransaction;
    }

    static ManagedConnection open(DataSource dataSource) throws SQLException {
        Connection connection = dataSource.getConnection();
        try {
            return new ManagedConnection(connection, beginTransaction(connection));
        } catch (SQLException | RuntimeException | Error e) {
            closeAfterFailure(e, connection);
            throw e;
        }
    }

    PreparedStatement prepare(String sql, QueryOptions options) throws SQLException {
        PreparedStatement statement = connection.prepareStatement(sql);
        try {
            statement.setFetchSize(options.fetchSize());
            if (options.timeoutSeconds() != null) {
                statement.setQueryTimeout(options.timeoutSeconds());
            }
            if (options.maxRows() != null) {
                statement.setMaxRows(options.maxRows());
            }
            return statement;
        } catch (SQLException | RuntimeException e) {
            closeAfterFailure(e, statement);
            throw e;
        }
    }

    /**
     * Closes the given resources, then ends the transaction and closes the connection. Every
     * resource is attempted even when an earlier close fails; failures are combined by suppression.
     */
    void closeResources(AutoCloseable... resources) throws SQLException {
        SQLException failure = null;
        for (AutoCloseable resource : resources) {
            if (resource == null) {
                continue;
            }
            try {
                resource.close();
            } catch (Exception e) {
                failure = addFailure(failure, e);
            }
        }
        try {
            endTransaction();
        } catch (Exception e) {
            failure = addFailure(failure, e);
        }
        try {
            connection.close();
        } catch (Exception e) {
            failure = addFailure(failure, e);
        }
        if (failure != null) {
            throw failure;
        }
    }

    @Override
    public void close() throws SQLException {
        closeResources();
    }

    /**
     * Turns autocommit off so drivers honor fetchSize with a cursor (PostgreSQL ignores it in
     * autocommit mode and loads the whole result into memory), but only when the connection
     * arrived with autocommit on. A connection already in a transaction belongs to the caller
     * (for example a transaction-aware or single-connection DataSource) and is left untouched.
     * A driver that refuses to turn autocommit off (Informix databases without logging) runs the
     * query in autocommit mode.
     */
    private static boolean beginTransaction(Connection connection) throws SQLException {
        if (!connection.getAutoCommit()) {
            return false;
        }
        try {
            connection.setAutoCommit(false);
            return true;
        } catch (SQLException e) {
            logger.debug("Driver rejected autocommit off (SQLState {}); running in autocommit mode", e.getSQLState());
            return false;
        }
    }

    /**
     * Rolls back the read-only transaction and restores autocommit so a pooled connection is
     * returned as it was lent. Failures are logged, not thrown, so they never mask the query outcome.
     */
    private void endTransaction() {
        if (!managedTransaction) {
            return;
        }
        try {
            connection.rollback();
        } catch (SQLException e) {
            logger.debug("Could not roll back the read-only transaction (SQLState {})", e.getSQLState());
        }
        try {
            connection.setAutoCommit(true);
        } catch (SQLException e) {
            logger.debug("Could not restore autocommit (SQLState {})", e.getSQLState());
        }
    }

    private static SQLException addFailure(SQLException failure, Exception e) {
        SQLException current = e instanceof SQLException sqlException ? sqlException : new SQLException(e);
        if (failure == null) {
            return current;
        }
        failure.addSuppressed(current);
        return failure;
    }

    static void closeAfterFailure(Throwable failure, AutoCloseable... resources) {
        for (AutoCloseable resource : resources) {
            if (resource == null) {
                continue;
            }
            try {
                resource.close();
            } catch (Exception e) {
                failure.addSuppressed(e);
            }
        }
    }
}
