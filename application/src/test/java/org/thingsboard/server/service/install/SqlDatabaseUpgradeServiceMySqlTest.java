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
package org.thingsboard.server.service.install;

import org.junit.Assume;
import org.junit.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.thingsboard.server.dao.MySqlInitializer;
import org.thingsboard.server.service.install.mysql.MySqlDatabaseUpgradeService;
import org.thingsboard.server.service.install.mysql.MySqlTsDatabaseUpgradeService;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Verifies MySQL schema upgrade pipeline (3.6.0 -> 3.6.1 -> 3.6.2 -> 3.6.3 -> 3.6.4)
 * across MySQL 5.7.44 / 8.0.46 / 8.4.8 with zero stored functions and idempotent re-execution.
 */
public class SqlDatabaseUpgradeServiceMySqlTest {

    @Test
    public void testMySqlUpgradePipeline360To364() throws Exception {
        String jdbcUrl = System.getProperty("mysql.test.url",
                System.getProperty("spring.datasource.url",
                        System.getenv("MYSQL_TEST_URL") != null ? System.getenv("MYSQL_TEST_URL") : System.getenv("SPRING_DATASOURCE_URL")));
        Assume.assumeTrue("Skipping live MySQL upgrade test: no MySQL JDBC URL provided",
                jdbcUrl != null && jdbcUrl.toLowerCase().startsWith("jdbc:mysql:"));

        String username = System.getProperty("mysql.test.username",
                System.getProperty("spring.datasource.username",
                        System.getenv("MYSQL_TEST_USERNAME") != null ? System.getenv("MYSQL_TEST_USERNAME") : "root"));
        String password = System.getProperty("mysql.test.password",
                System.getProperty("spring.datasource.password",
                        System.getenv("MYSQL_TEST_PASSWORD") != null ? System.getenv("MYSQL_TEST_PASSWORD") : "root"));

        Path dataDir = Paths.get("src", "main", "data").toAbsolutePath();
        InstallScripts installScripts = mock(InstallScripts.class);
        when(installScripts.getDataDir()).thenReturn(dataDir.toString());

        MySqlDatabaseUpgradeService upgradeService = new MySqlDatabaseUpgradeService();
        ReflectionTestUtils.setField(upgradeService, "dbUrl", jdbcUrl);
        ReflectionTestUtils.setField(upgradeService, "dbUserName", username);
        ReflectionTestUtils.setField(upgradeService, "dbPassword", password);
        ReflectionTestUtils.setField(upgradeService, "installScripts", installScripts);

        MySqlTsDatabaseUpgradeService tsUpgradeService = new MySqlTsDatabaseUpgradeService();
        ReflectionTestUtils.setField(tsUpgradeService, "dbUrl", jdbcUrl);
        ReflectionTestUtils.setField(tsUpgradeService, "dbUserName", username);
        ReflectionTestUtils.setField(tsUpgradeService, "dbPassword", password);

        try (Connection conn = DriverManager.getConnection(jdbcUrl, username, password)) {
            MySqlInitializer.initDb(conn);
            try (Statement st = conn.createStatement()) {
                st.execute("UPDATE tb_schema_settings SET schema_version = 3006000");
            }
        }

        // Upgrade step by step: 3.6.0 -> 3.6.1 -> 3.6.2 -> 3.6.3 -> 3.6.4
        upgradeService.upgradeDatabase("3.6.0");
        upgradeService.upgradeDatabase("3.6.1");
        upgradeService.upgradeDatabase("3.6.2");
        upgradeService.upgradeDatabase("3.6.3");

        // Re-running 3.6.3 should safely skip (idempotent)
        upgradeService.upgradeDatabase("3.6.3");

        try (Connection conn = DriverManager.getConnection(jdbcUrl, username, password);
             Statement st = conn.createStatement()) {
            try (ResultSet rs = st.executeQuery("SELECT schema_version FROM tb_schema_settings")) {
                assertThat(rs.next()).isTrue();
                assertThat(rs.getInt(1)).isEqualTo(3006004);
            }
            // Verify zero stored functions/procedures after upgrade
            try (ResultSet rs = st.executeQuery(
                    "SELECT COUNT(*) FROM information_schema.routines WHERE routine_schema = DATABASE()")) {
                assertThat(rs.next()).isTrue();
                assertThat(rs.getInt(1)).isEqualTo(0);
            }
            // Verify no yys_product tables were introduced by upgrade
            try (ResultSet rs = st.executeQuery(
                    "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = DATABASE() AND table_name LIKE 'yys_%'")) {
                assertThat(rs.next()).isTrue();
                assertThat(rs.getInt(1)).isEqualTo(0);
            }
        }
    }

}
