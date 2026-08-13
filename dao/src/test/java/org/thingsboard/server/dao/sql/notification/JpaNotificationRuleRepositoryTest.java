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
package org.thingsboard.server.dao.sql.notification;

import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.thingsboard.server.common.data.notification.rule.trigger.config.NotificationRuleTriggerType;
import org.thingsboard.server.common.data.notification.NotificationType;
import org.thingsboard.common.util.JacksonUtil;
import org.thingsboard.server.dao.AbstractJpaDaoTest;
import org.thingsboard.server.dao.model.sql.NotificationRuleEntity;
import org.thingsboard.server.dao.model.sql.NotificationTemplateEntity;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

public class JpaNotificationRuleRepositoryTest extends AbstractJpaDaoTest {

    @Autowired
    private NotificationRuleRepository repository;

    @Autowired
    private NotificationTemplateRepository templateRepository;

    @Test
    public void shouldFindRecipientIdInsideJsonConfiguration() {
        UUID tenantId = UUID.randomUUID();
        UUID targetId = UUID.randomUUID();
        NotificationTemplateEntity template = new NotificationTemplateEntity();
        template.setId(UUID.randomUUID());
        template.setCreatedTime(System.currentTimeMillis());
        template.setTenantId(tenantId);
        template.setName("MySQL recipients lookup template");
        template.setNotificationType(NotificationType.GENERAL);
        template.setConfiguration(JacksonUtil.newObjectNode());
        templateRepository.saveAndFlush(template);
        NotificationRuleEntity rule = new NotificationRuleEntity();
        rule.setId(UUID.randomUUID());
        rule.setCreatedTime(System.currentTimeMillis());
        rule.setTenantId(tenantId);
        rule.setName("MySQL recipients lookup");
        rule.setEnabled(true);
        rule.setTemplateId(template.getId());
        rule.setTriggerType(NotificationRuleTriggerType.ENTITY_ACTION);
        rule.setTriggerConfig(JacksonUtil.newObjectNode());
        ObjectNode recipientsConfig = JacksonUtil.newObjectNode();
        recipientsConfig.putArray("targets").add(targetId.toString());
        rule.setRecipientsConfig(recipientsConfig);
        repository.saveAndFlush(rule);

        assertThat(repository.countByTenantIdAndRecipientsConfigContaining(tenantId, targetId.toString())).isOne();
        assertThat(repository.countByTenantIdAndRecipientsConfigContaining(tenantId, UUID.randomUUID().toString())).isZero();
        assertThat(repository.countByTenantIdAndRecipientsConfigContaining(UUID.randomUUID(), targetId.toString())).isZero();

        repository.delete(rule);
        templateRepository.delete(template);
    }
}
