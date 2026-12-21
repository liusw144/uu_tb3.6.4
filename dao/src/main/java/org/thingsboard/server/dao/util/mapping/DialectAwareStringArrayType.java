/**
 * Copyright © 2016-2024 The Thingsboard Authors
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
package org.thingsboard.server.dao.util.mapping;

import org.hibernate.HibernateException;
import org.hibernate.engine.spi.SharedSessionContractImplementor;
import org.hibernate.usertype.UserType;
import org.thingsboard.common.util.JacksonUtil;
import org.thingsboard.server.dao.ThingsboardMySQLDialect;

import java.io.Serializable;
import java.sql.Array;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.Arrays;

/**
 * Dialect-aware Hibernate UserType for String[] columns (e.g. widget_type.tags).
 * Uses native PostgreSQL text[] on PostgreSQL and JSON array text on MySQL.
 */
public class DialectAwareStringArrayType implements UserType {

    private static final int[] SQL_TYPES = new int[]{Types.VARCHAR};

    @Override
    public int[] sqlTypes() {
        return SQL_TYPES;
    }

    @Override
    public Class<String[]> returnedClass() {
        return String[].class;
    }

    @Override
    public boolean equals(Object x, Object y) throws HibernateException {
        if (x == y) {
            return true;
        }
        if (x == null || y == null) {
            return false;
        }
        return Arrays.equals((String[]) x, (String[]) y);
    }

    @Override
    public int hashCode(Object x) throws HibernateException {
        return Arrays.hashCode((String[]) x);
    }

    @Override
    public Object nullSafeGet(ResultSet rs, String[] names, SharedSessionContractImplementor session, Object owner)
            throws HibernateException, SQLException {
        if (isMySql(session)) {
            String raw = rs.getString(names[0]);
            if (raw == null) {
                return null;
            }
            String trimmed = raw.trim();
            if (trimmed.isEmpty()) {
                return new String[0];
            }
            if (trimmed.startsWith("[")) {
                return JacksonUtil.fromString(trimmed, String[].class);
            }
            return trimmed.split(",");
        }
        Array array = rs.getArray(names[0]);
        if (array == null) {
            return null;
        }
        Object arr = array.getArray();
        if (arr == null) {
            return null;
        }
        if (arr instanceof String[]) {
            return arr;
        }
        Object[] objArr = (Object[]) arr;
        String[] result = new String[objArr.length];
        for (int i = 0; i < objArr.length; i++) {
            result[i] = objArr[i] != null ? objArr[i].toString() : null;
        }
        return result;
    }

    @Override
    public void nullSafeSet(PreparedStatement st, Object value, int index, SharedSessionContractImplementor session)
            throws HibernateException, SQLException {
        if (isMySql(session)) {
            if (value == null) {
                st.setNull(index, Types.VARCHAR);
            } else {
                st.setString(index, JacksonUtil.toString(value));
            }
            return;
        }
        if (value == null) {
            st.setNull(index, Types.ARRAY);
        } else {
            String[] castValue = (String[]) value;
            Array sqlArray = st.getConnection().createArrayOf("text", castValue);
            st.setArray(index, sqlArray);
        }
    }

    @Override
    public Object deepCopy(Object value) throws HibernateException {
        if (value == null) {
            return null;
        }
        String[] arr = (String[]) value;
        return Arrays.copyOf(arr, arr.length);
    }

    @Override
    public boolean isMutable() {
        return true;
    }

    @Override
    public Serializable disassemble(Object value) throws HibernateException {
        return (String[]) deepCopy(value);
    }

    @Override
    public Object assemble(Serializable cached, Object owner) throws HibernateException {
        return deepCopy(cached);
    }

    @Override
    public Object replace(Object original, Object target, Object owner) throws HibernateException {
        return deepCopy(original);
    }

    private boolean isMySql(SharedSessionContractImplementor session) {
        return session != null
                && session.getJdbcServices() != null
                && session.getJdbcServices().getDialect() instanceof ThingsboardMySQLDialect;
    }

}
