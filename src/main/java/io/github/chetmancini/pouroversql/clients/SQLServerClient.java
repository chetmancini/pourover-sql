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

import com.microsoft.sqlserver.jdbc.SQLServerDataSource;
import io.github.chetmancini.pouroversql.ConnectionParams;

import javax.sql.DataSource;

/**
 * Client for SQLServer. Supported custom properties are listed on {@link ConnectionParams}.
 * Omitted {@code encrypt} follows the JDBC driver default (enabled in the tested driver), while
 * {@code trustServerCertificate} defaults to {@code false}. Set {@code encrypt=false} to opt out.
 */
public class SQLServerClient extends AbstractSQLClient {

    private static final int DEFAULT_PORT = 1433;
    private static final String DEFAULT_HOST = "localhost";

    /**
     * Constructor
     * @param params connection settings.
     */
    public SQLServerClient(ConnectionParams params) {
        super(params);
    }

    private boolean flag(String key) {
        Boolean value = this.booleanProperty(key);
        return value != null && value;
    }

    @Override
    public DataSource initDataSource() {
        SQLServerDataSource ds = new SQLServerDataSource();
        ds.setUser(this.params.user());
        ds.setPassword(this.params.password());
        ds.setServerName(this.host(DEFAULT_HOST));
        ds.setPortNumber(this.port(DEFAULT_PORT));
        ds.setDatabaseName(this.params.database());

        Boolean encrypt = this.booleanProperty("encrypt");
        if (encrypt != null) {
            // String overload: setEncrypt(boolean) is deprecated for removal in mssql-jdbc.
            ds.setEncrypt(Boolean.toString(encrypt));
        }
        ds.setTrustServerCertificate(this.flag("trustServerCertificate"));
        this.applyStringProperty("trustStore", ds::setTrustStore);
        this.applyStringProperty("trustStorePassword", ds::setTrustStorePassword);
        this.applyStringProperty("trustStoreType", ds::setTrustStoreType);
        this.applyStringProperty("accessToken", ds::setAccessToken);
        this.applyStringProperty("authentication", ds::setAuthentication);
        this.applyStringProperty("authenticationScheme", ds::setAuthenticationScheme);
        this.applyStringProperty("columnEncryptionSetting", ds::setColumnEncryptionSetting);
        this.applyStringProperty("failoverPartner", ds::setFailoverPartner);
        this.applyBooleanProperty("integratedSecurity", ds::setIntegratedSecurity);
        this.applyStringProperty("hostNameInCertificate", ds::setHostNameInCertificate);
        return ds;
    }

    @Override
    protected String getDriverName() {
        return "com.microsoft.sqlserver.jdbc.SQLServerDriver";
    }

}
