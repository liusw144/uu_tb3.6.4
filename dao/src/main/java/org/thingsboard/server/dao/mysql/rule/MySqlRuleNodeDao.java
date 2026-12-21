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
package org.thingsboard.server.dao.mysql.rule;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.thingsboard.server.common.data.id.TenantId;
import org.thingsboard.server.common.data.page.PageData;
import org.thingsboard.server.common.data.page.PageLink;
import org.thingsboard.server.common.data.rule.RuleNode;
import org.thingsboard.server.dao.DaoUtil;
import org.thingsboard.server.dao.sql.rule.JpaRuleNodeDao;
import org.thingsboard.server.dao.util.MySqlDao;
import org.thingsboard.server.dao.util.SqlDao;

import java.util.List;
import java.util.Map;
import java.util.Objects;

@Component
@SqlDao
@MySqlDao
public class MySqlRuleNodeDao extends JpaRuleNodeDao {

    private static final Map<String, String> NATIVE_COLUMN_MAP = Map.of(
            "createdTime", "created_time",
            "ruleChainId", "rule_chain_id",
            "configurationVersion", "configuration_version",
            "debugMode", "debug_mode",
            "singletonMode", "singleton_mode",
            "queueName", "queue_name",
            "externalId", "external_id"
    );

    @Autowired
    private MySqlRuleNodeRepository mySqlRuleNodeRepository;

    @Override
    public List<RuleNode> findRuleNodesByTenantIdAndType(TenantId tenantId, String type, String configurationSearch) {
        return DaoUtil.convertDataList(mySqlRuleNodeRepository.findRuleNodesByTenantIdAndType(tenantId.getId(), type, configurationSearch));
    }

    @Override
    public PageData<RuleNode> findAllRuleNodesByType(String type, PageLink pageLink) {
        return DaoUtil.toPageData(mySqlRuleNodeRepository.findAllRuleNodesByType(
                type,
                Objects.toString(pageLink.getTextSearch(), ""),
                DaoUtil.toPageable(pageLink, NATIVE_COLUMN_MAP)));
    }

    @Override
    public PageData<RuleNode> findAllRuleNodesByTypeAndVersionLessThan(String type, int version, PageLink pageLink) {
        return DaoUtil.toPageData(mySqlRuleNodeRepository.findAllRuleNodesByTypeAndVersionLessThan(
                type,
                version,
                Objects.toString(pageLink.getTextSearch(), ""),
                DaoUtil.toPageable(pageLink, NATIVE_COLUMN_MAP)));
    }

}
