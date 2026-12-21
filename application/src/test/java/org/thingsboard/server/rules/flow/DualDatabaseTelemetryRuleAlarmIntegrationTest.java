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
package org.thingsboard.server.rules.flow;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.extern.slf4j.Slf4j;
import org.awaitility.Awaitility;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;
import org.thingsboard.common.util.JacksonUtil;
import org.thingsboard.rule.engine.action.TbClearAlarmNode;
import org.thingsboard.rule.engine.action.TbClearAlarmNodeConfiguration;
import org.thingsboard.rule.engine.action.TbCreateAlarmNode;
import org.thingsboard.rule.engine.action.TbCreateAlarmNodeConfiguration;
import org.thingsboard.rule.engine.filter.TbJsFilterNode;
import org.thingsboard.rule.engine.filter.TbJsFilterNodeConfiguration;
import org.thingsboard.rule.engine.telemetry.TbMsgTimeseriesNode;
import org.thingsboard.rule.engine.telemetry.TbMsgTimeseriesNodeConfiguration;
import org.thingsboard.server.common.data.Device;
import org.thingsboard.server.common.data.DeviceProfile;
import org.thingsboard.server.common.data.DeviceProfileType;
import org.thingsboard.server.common.data.DeviceTransportType;
import org.thingsboard.server.common.data.EntitySubtype;
import org.thingsboard.server.common.data.EntityType;
import org.thingsboard.server.common.data.EntityView;
import org.thingsboard.server.common.data.EventInfo;
import org.thingsboard.server.common.data.Tenant;
import org.thingsboard.server.common.data.User;
import org.thingsboard.server.common.data.alarm.AlarmComment;
import org.thingsboard.server.common.data.alarm.AlarmCommentType;
import org.thingsboard.server.common.data.alarm.AlarmInfo;
import org.thingsboard.server.common.data.alarm.AlarmSeverity;
import org.thingsboard.server.common.data.alarm.AlarmStatus;
import org.thingsboard.server.common.data.asset.Asset;
import org.thingsboard.server.common.data.device.profile.DefaultDeviceProfileConfiguration;
import org.thingsboard.server.common.data.device.profile.DefaultDeviceProfileTransportConfiguration;
import org.thingsboard.server.common.data.device.profile.DeviceProfileData;
import org.thingsboard.server.common.data.event.EventType;
import org.thingsboard.server.common.data.objects.TelemetryEntityView;
import org.thingsboard.server.common.data.page.PageData;
import org.thingsboard.server.common.data.page.TimePageLink;
import org.thingsboard.server.common.data.query.AlarmData;
import org.thingsboard.server.common.data.query.AlarmDataPageLink;
import org.thingsboard.server.common.data.query.AlarmDataQuery;
import org.thingsboard.server.common.data.query.EntityData;
import org.thingsboard.server.common.data.query.EntityDataPageLink;
import org.thingsboard.server.common.data.query.EntityDataQuery;
import org.thingsboard.server.common.data.query.EntityKey;
import org.thingsboard.server.common.data.query.EntityKeyType;
import org.thingsboard.server.common.data.query.RelationsQueryFilter;
import org.thingsboard.server.common.data.query.SingleEntityFilter;
import org.thingsboard.server.common.data.relation.EntityRelation;
import org.thingsboard.server.common.data.relation.EntitySearchDirection;
import org.thingsboard.server.common.data.relation.RelationEntityTypeFilter;
import org.thingsboard.server.common.data.rule.NodeConnectionInfo;
import org.thingsboard.server.common.data.rule.RuleChain;
import org.thingsboard.server.common.data.rule.RuleChainMetaData;
import org.thingsboard.server.common.data.rule.RuleNode;
import org.thingsboard.server.common.data.script.ScriptLanguage;
import org.thingsboard.server.common.data.security.Authority;
import org.thingsboard.server.common.data.security.DeviceCredentials;
import org.thingsboard.server.controller.AbstractControllerTest;
import org.thingsboard.server.dao.service.DaoSqlTest;

import javax.sql.DataSource;
import java.sql.Connection;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Full-lifecycle IoT end-to-end integration test verifying:
 * 1. Asset / DeviceProfile / Device / Relation topology modeling
 * 2. Real HTTP device telemetry ingestion (/api/v1/{token}/telemetry) with mixed data types
 * 3. Real Rule Chain execution (Save Timeseries -> TBEL Threshold Filter -> Create/Clear Alarm + Debug Events)
 * 4. Alarm propagation to parent Asset, comment, assign, acknowledge, and auto-clear on recovery telemetry
 * 5. Dynamic EntityDataQuery (relation BFS + latest telemetry) & AlarmDataQuery
 * 6. EntityView persistence with telemetry keys
 *
 * Runs identically against PostgreSQL and MySQL (5.7.44 / 8.0.46 / 8.4.8) via hot-plug auto-detection.
 */
@Slf4j
@DaoSqlTest
@TestPropertySource(properties = {
        "transport.http.enabled=true"
})
public class DualDatabaseTelemetryRuleAlarmIntegrationTest extends AbstractControllerTest {

    private static final String ALARM_TYPE = "High Temperature";

    @Autowired
    private DataSource dataSource;

    private Tenant savedTenant;
    private User tenantAdmin;

    @Before
    public void beforeTest() throws Exception {
        try (Connection conn = dataSource.getConnection()) {
            log.info("Running DualDatabaseTelemetryRuleAlarmIntegrationTest against: {} {}",
                    conn.getMetaData().getDatabaseProductName(),
                    conn.getMetaData().getDatabaseProductVersion());
        }

        loginSysAdmin();

        Tenant tenant = new Tenant();
        tenant.setTitle("Dual-DB IoT E2E Tenant");
        savedTenant = doPost("/api/tenant", tenant, Tenant.class);
        assertThat(savedTenant).isNotNull();

        tenantAdmin = new User();
        tenantAdmin.setAuthority(Authority.TENANT_ADMIN);
        tenantAdmin.setTenantId(savedTenant.getId());
        tenantAdmin.setEmail("e2e-admin@thingsboard.org");
        tenantAdmin.setFirstName("E2E");
        tenantAdmin.setLastName("Admin");
        tenantAdmin = createUserAndLogin(tenantAdmin, "testPassword1");
    }

    @After
    public void afterTest() throws Exception {
        loginSysAdmin();
        if (savedTenant != null) {
            doDelete("/api/tenant/" + savedTenant.getId().getId())
                    .andExpect(status().isOk());
        }
    }

    @Test
    public void testFullTelemetryRuleChainAndAlarmLifecycle() throws Exception {
        // 1. Build a real Rule Chain: Save Timeseries -> TBEL Filter (temperature > 80) -> Create Alarm / Clear Alarm
        RuleChain ruleChain = new RuleChain();
        ruleChain.setName("IoT Telemetry & Alarm Rule Chain");
        RuleChain savedRuleChain = doPost("/api/ruleChain", ruleChain, RuleChain.class);
        assertThat(savedRuleChain).isNotNull();

        RuleNode saveTsNode = new RuleNode();
        saveTsNode.setName("Save Timeseries");
        saveTsNode.setType(TbMsgTimeseriesNode.class.getName());
        saveTsNode.setConfiguration(JacksonUtil.valueToTree(new TbMsgTimeseriesNodeConfiguration().defaultConfiguration()));

        TbJsFilterNodeConfiguration filterConfig = new TbJsFilterNodeConfiguration().defaultConfiguration();
        filterConfig.setScriptLang(ScriptLanguage.TBEL);
        filterConfig.setTbelScript("return msg.temperature != null && msg.temperature > 80;");
        filterConfig.setJsScript("return msg.temperature != null && msg.temperature > 80;");

        RuleNode filterNode = new RuleNode();
        filterNode.setName("High Temp Filter");
        filterNode.setType(TbJsFilterNode.class.getName());
        filterNode.setDebugMode(true);
        filterNode.setConfiguration(JacksonUtil.valueToTree(filterConfig));

        TbCreateAlarmNodeConfiguration createAlarmConfig = new TbCreateAlarmNodeConfiguration().defaultConfiguration();
        createAlarmConfig.setScriptLang(ScriptLanguage.TBEL);
        createAlarmConfig.setAlarmType(ALARM_TYPE);
        createAlarmConfig.setSeverity(AlarmSeverity.CRITICAL.name());
        createAlarmConfig.setPropagate(true);
        createAlarmConfig.setPropagateToOwner(true);

        RuleNode createAlarmNode = new RuleNode();
        createAlarmNode.setName("Create High Temp Alarm");
        createAlarmNode.setType(TbCreateAlarmNode.class.getName());
        createAlarmNode.setConfiguration(JacksonUtil.valueToTree(createAlarmConfig));

        TbClearAlarmNodeConfiguration clearAlarmConfig = new TbClearAlarmNodeConfiguration().defaultConfiguration();
        clearAlarmConfig.setScriptLang(ScriptLanguage.TBEL);
        clearAlarmConfig.setAlarmType(ALARM_TYPE);

        RuleNode clearAlarmNode = new RuleNode();
        clearAlarmNode.setName("Clear High Temp Alarm");
        clearAlarmNode.setType(TbClearAlarmNode.class.getName());
        clearAlarmNode.setConfiguration(JacksonUtil.valueToTree(clearAlarmConfig));

        RuleChainMetaData metaData = new RuleChainMetaData();
        metaData.setRuleChainId(savedRuleChain.getId());
        metaData.setFirstNodeIndex(0);
        metaData.setNodes(Arrays.asList(saveTsNode, filterNode, createAlarmNode, clearAlarmNode));

        NodeConnectionInfo tsToFilter = new NodeConnectionInfo();
        tsToFilter.setFromIndex(0);
        tsToFilter.setToIndex(1);
        tsToFilter.setType("Success");

        NodeConnectionInfo filterTrueToCreate = new NodeConnectionInfo();
        filterTrueToCreate.setFromIndex(1);
        filterTrueToCreate.setToIndex(2);
        filterTrueToCreate.setType("True");

        NodeConnectionInfo filterFalseToClear = new NodeConnectionInfo();
        filterFalseToClear.setFromIndex(1);
        filterFalseToClear.setToIndex(3);
        filterFalseToClear.setType("False");

        metaData.setConnections(Arrays.asList(tsToFilter, filterTrueToCreate, filterFalseToClear));
        RuleChainMetaData savedMetaData = doPost("/api/ruleChain/metadata", metaData, RuleChainMetaData.class);
        assertThat(savedMetaData.getNodes()).hasSize(4);
        RuleNode savedFilterNode = savedMetaData.getNodes().get(1);

        // 2. Create Device Profile bound to this Rule Chain, Asset, Device, and Relation (Asset --Contains--> Device)
        DeviceProfile profile = new DeviceProfile();
        profile.setName("Thermostat-E2E-Profile");
        profile.setType(DeviceProfileType.DEFAULT);
        profile.setTransportType(DeviceTransportType.DEFAULT);
        profile.setDefaultRuleChainId(savedRuleChain.getId());
        DeviceProfileData profileData = new DeviceProfileData();
        profileData.setConfiguration(new DefaultDeviceProfileConfiguration());
        profileData.setTransportConfiguration(new DefaultDeviceProfileTransportConfiguration());
        profile.setProfileData(profileData);
        DeviceProfile savedProfile = doPost("/api/deviceProfile", profile, DeviceProfile.class);

        Asset asset = new Asset();
        asset.setName("Factory-Floor-1");
        asset.setType("Building");
        Asset savedAsset = doPost("/api/asset", asset, Asset.class);

        Device device = new Device();
        device.setName("Sensor-001");
        device.setDeviceProfileId(savedProfile.getId());
        Device savedDevice = doPost("/api/device", device, Device.class);

        EntityRelation relation = new EntityRelation(savedAsset.getId(), savedDevice.getId(), EntityRelation.CONTAINS_TYPE);
        doPost("/api/relation", relation).andExpect(status().isOk());

        DeviceCredentials credentials = doGet("/api/device/" + savedDevice.getId().getId() + "/credentials", DeviceCredentials.class);
        String accessToken = credentials.getCredentialsId();
        assertThat(accessToken).isNotBlank();

        // 3. Report #1 (Normal telemetry via real HTTP Transport API)
        long startTs = System.currentTimeMillis() - 1000;
        String normalPayload = "{\"temperature\": 24.5, \"humidity\": 55, \"online\": true, \"meta\": {\"zone\":\"A1\"}}";
        doPostAsync("/api/v1/" + accessToken + "/telemetry", normalPayload, String.class, status().isOk());

        // Verify telemetry persisted in ts_kv_latest and ts_kv
        Awaitility.await().atMost(15, TimeUnit.SECONDS).pollInterval(200, TimeUnit.MILLISECONDS).untilAsserted(() -> {
            ObjectNode latest = doGetAsync(
                    "/api/plugins/telemetry/DEVICE/" + savedDevice.getId().getId() + "/values/timeseries?keys=temperature,humidity,online,meta",
                    ObjectNode.class);
            assertThat(latest.has("temperature")).isTrue();
            assertThat(latest.get("temperature").get(0).get("value").asText()).isEqualTo("24.5");
            assertThat(latest.get("humidity").get(0).get("value").asText()).isEqualTo("55");
            assertThat(latest.get("online").get(0).get("value").asText()).isEqualTo("true");
            assertThat(JacksonUtil.toJsonNode(latest.get("meta").get(0).get("value").asText()).get("zone").asText()).isEqualTo("A1");
        });

        // Confirm no alarms triggered under normal temperature
        PageData<AlarmInfo> initialAlarms = doGetTypedWithTimePageLink(
                "/api/alarm/DEVICE/" + savedDevice.getId().getId() + "?",
                new TypeReference<PageData<AlarmInfo>>() {},
                new TimePageLink(10));
        assertThat(initialAlarms.getData()).isEmpty();

        // 4. Report #2 (Over-threshold telemetry -> Rule Chain triggers CRITICAL alarm & propagates to Asset)
        String highTempPayload = "{\"temperature\": 92.8, \"humidity\": 61, \"online\": true}";
        doPostAsync("/api/v1/" + accessToken + "/telemetry", highTempPayload, String.class, status().isOk());

        final AlarmInfo[] activeAlarmHolder = new AlarmInfo[1];
        Awaitility.await().atMost(15, TimeUnit.SECONDS).pollInterval(200, TimeUnit.MILLISECONDS).untilAsserted(() -> {
            PageData<AlarmInfo> deviceAlarms = doGetTypedWithTimePageLink(
                    "/api/alarm/DEVICE/" + savedDevice.getId().getId() + "?",
                    new TypeReference<PageData<AlarmInfo>>() {},
                    new TimePageLink(10));
            assertThat(deviceAlarms.getData()).hasSize(1);
            AlarmInfo alarm = deviceAlarms.getData().get(0);
            assertThat(alarm.getType()).isEqualTo(ALARM_TYPE);
            assertThat(alarm.getSeverity()).isEqualTo(AlarmSeverity.CRITICAL);
            assertThat(alarm.getStatus()).isEqualTo(AlarmStatus.ACTIVE_UNACK);
            assertThat(alarm.getOriginatorName()).isEqualTo("Sensor-001");
            activeAlarmHolder[0] = alarm;
        });
        AlarmInfo activeAlarm = activeAlarmHolder[0];

        // Verify alarm propagation to parent Asset (Factory-Floor-1) via entity_alarm
        PageData<AlarmInfo> assetAlarms = doGetTypedWithTimePageLink(
                "/api/alarm/ASSET/" + savedAsset.getId().getId() + "?",
                new TypeReference<PageData<AlarmInfo>>() {},
                new TimePageLink(10));
        assertThat(assetAlarms.getData()).hasSize(1);
        assertThat(assetAlarms.getData().get(0).getId()).isEqualTo(activeAlarm.getId());

        // Verify Rule Node debug events were saved
        Awaitility.await().atMost(10, TimeUnit.SECONDS).pollInterval(200, TimeUnit.MILLISECONDS).untilAsserted(() -> {
            PageData<EventInfo> debugEvents = doGetTypedWithTimePageLink(
                    "/api/events/{entityType}/{entityId}/{eventType}?tenantId={tenantId}&",
                    new TypeReference<PageData<EventInfo>>() {},
                    new TimePageLink(20),
                    EntityType.RULE_NODE, savedFilterNode.getId().getId(),
                    EventType.DEBUG_RULE_NODE.getOldName(), savedTenant.getId().getId());
            assertThat(debugEvents.getData()).isNotEmpty();
        });

        // 5. Dynamic EntityDataQuery (Relation BFS from Asset -> Device + latest temperature) & AlarmDataQuery
        RelationsQueryFilter relFilter = new RelationsQueryFilter();
        relFilter.setRootEntity(savedAsset.getId());
        relFilter.setDirection(EntitySearchDirection.FROM);
        relFilter.setMaxLevel(2);
        relFilter.setFilters(Collections.singletonList(
                new RelationEntityTypeFilter(EntityRelation.CONTAINS_TYPE, Collections.singletonList(EntityType.DEVICE))));

        EntityDataQuery entityDataQuery = new EntityDataQuery(
                relFilter,
                new EntityDataPageLink(10, 0, null, null),
                Collections.singletonList(new EntityKey(EntityKeyType.ENTITY_FIELD, "name")),
                Collections.singletonList(new EntityKey(EntityKeyType.TIME_SERIES, "temperature")),
                Collections.emptyList());

        PageData<EntityData> entityDataResult = doPostWithTypedResponse(
                "/api/entitiesQuery/find", entityDataQuery, new TypeReference<PageData<EntityData>>() {});
        assertThat(entityDataResult.getData()).hasSize(1);
        EntityData queriedDevice = entityDataResult.getData().get(0);
        assertThat(queriedDevice.getEntityId()).isEqualTo(savedDevice.getId());
        assertThat(queriedDevice.getLatest().get(EntityKeyType.TIME_SERIES).get("temperature").getValue()).isEqualTo("92.8");

        SingleEntityFilter singleDeviceFilter = new SingleEntityFilter();
        singleDeviceFilter.setSingleEntity(savedDevice.getId());
        AlarmDataPageLink alarmPageLink = new AlarmDataPageLink();
        alarmPageLink.setPageSize(10);
        alarmPageLink.setPage(0);
        alarmPageLink.setTimeWindow(TimeUnit.HOURS.toMillis(1));
        alarmPageLink.setSearchPropagatedAlarms(true);
        alarmPageLink.setSeverityList(Collections.singletonList(AlarmSeverity.CRITICAL));
        AlarmDataQuery alarmDataQuery = new AlarmDataQuery(
                singleDeviceFilter,
                alarmPageLink,
                Collections.singletonList(new EntityKey(EntityKeyType.ENTITY_FIELD, "name")),
                Collections.emptyList(),
                Collections.emptyList(),
                Arrays.asList(new EntityKey(EntityKeyType.ALARM_FIELD, "type"), new EntityKey(EntityKeyType.ALARM_FIELD, "severity")));

        JsonNode alarmDataResult = doPost("/api/alarmsQuery/find", alarmDataQuery, JsonNode.class);
        assertThat(alarmDataResult.get("data")).hasSize(1);
        assertThat(alarmDataResult.get("data").get(0).get("type").asText()).isEqualTo(ALARM_TYPE);
        assertThat(alarmDataResult.get("data").get(0).get("severity").asText()).isEqualTo(AlarmSeverity.CRITICAL.name());

        // 6. Alarm Lifecycle: Comment -> Assign -> Acknowledge
        AlarmComment comment = new AlarmComment();
        comment.setAlarmId(activeAlarm.getId());
        comment.setType(AlarmCommentType.OTHER);
        comment.setComment(JacksonUtil.newObjectNode().put("text", "Investigating high temperature alert"));
        AlarmComment savedComment = doPost("/api/alarm/" + activeAlarm.getId().getId() + "/comment", comment, AlarmComment.class);
        assertThat(savedComment.getId()).isNotNull();

        AlarmInfo assignedAlarm = readResponse(
                doPost("/api/alarm/" + activeAlarm.getId().getId() + "/assign/" + tenantAdmin.getId().getId())
                        .andExpect(status().isOk()),
                AlarmInfo.class);
        assertThat(assignedAlarm.getAssigneeId()).isEqualTo(tenantAdmin.getId());

        AlarmInfo ackedAlarm = readResponse(
                doPost("/api/alarm/" + activeAlarm.getId().getId() + "/ack")
                        .andExpect(status().isOk()),
                AlarmInfo.class);
        assertThat(ackedAlarm.getStatus()).isEqualTo(AlarmStatus.ACTIVE_ACK);

        // 7. Report #3 (Recovery telemetry -> Rule Chain auto-clears the alarm -> CLEARED_ACK)
        String recoveryPayload = "{\"temperature\": 26.2, \"humidity\": 52, \"online\": true}";
        doPostAsync("/api/v1/" + accessToken + "/telemetry", recoveryPayload, String.class, status().isOk());

        Awaitility.await().atMost(15, TimeUnit.SECONDS).pollInterval(200, TimeUnit.MILLISECONDS).untilAsserted(() -> {
            AlarmInfo refreshed = doGet("/api/alarm/info/" + activeAlarm.getId().getId(), AlarmInfo.class);
            assertThat(refreshed.getStatus()).isEqualTo(AlarmStatus.CLEARED_ACK);
            assertThat(refreshed.isCleared()).isTrue();
            assertThat(refreshed.isAcknowledged()).isTrue();
        });

        // 8. Verify historical timeseries count (3 temperature points) & Tenant alarm types & EntityView ("keys")
        long endTs = System.currentTimeMillis() + 5000;
        ObjectNode history = doGetAsync(
                "/api/plugins/telemetry/DEVICE/" + savedDevice.getId().getId()
                        + "/values/timeseries?keys=temperature&startTs=" + startTs + "&endTs=" + endTs + "&limit=10",
                ObjectNode.class);
        assertThat(history.get("temperature")).hasSize(3);

        PageData<EntitySubtype> alarmTypes = doGetTyped(
                "/api/alarm/types?pageSize=10&page=0",
                new TypeReference<PageData<EntitySubtype>>() {});
        assertThat(alarmTypes.getData()).extracting(EntitySubtype::getType).contains(ALARM_TYPE);

        EntityView entityView = new EntityView();
        entityView.setName("Sensor-001-View");
        entityView.setType("ThermostatView");
        entityView.setEntityId(savedDevice.getId());
        TelemetryEntityView keys = new TelemetryEntityView();
        keys.setTimeseries(Arrays.asList("temperature", "humidity"));
        entityView.setKeys(keys);
        EntityView savedView = doPost("/api/entityView", entityView, EntityView.class);
        assertThat(savedView.getKeys().getTimeseries()).containsExactlyInAnyOrder("temperature", "humidity");
    }

}
