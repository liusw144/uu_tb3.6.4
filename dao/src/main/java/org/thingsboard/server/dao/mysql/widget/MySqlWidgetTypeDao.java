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
package org.thingsboard.server.dao.mysql.widget;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;
import org.thingsboard.common.util.JacksonUtil;
import org.thingsboard.server.common.data.StringUtils;
import org.thingsboard.server.common.data.id.TenantId;
import org.thingsboard.server.common.data.id.WidgetTypeId;
import org.thingsboard.server.common.data.page.PageData;
import org.thingsboard.server.common.data.page.PageLink;
import org.thingsboard.server.common.data.widget.DeprecatedFilter;
import org.thingsboard.server.common.data.widget.WidgetTypeDetails;
import org.thingsboard.server.common.data.widget.WidgetTypeInfo;
import org.thingsboard.server.dao.DaoUtil;
import org.thingsboard.server.dao.sql.widget.JpaWidgetTypeDao;
import org.thingsboard.server.dao.util.MySqlDao;
import org.thingsboard.server.dao.util.SqlDao;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.thingsboard.server.dao.model.ModelConstants.NULL_UUID;

@Component
@SqlDao
@MySqlDao
public class MySqlWidgetTypeDao extends JpaWidgetTypeDao {

    private static final Map<String, String> ALLOWED_SORT_COLUMNS = Map.of(
            "id", "id",
            "createdTime", "created_time",
            "tenantId", "tenant_id",
            "fqn", "fqn",
            "name", "name",
            "deprecated", "deprecated",
            "widgetType", "widget_type"
    );

    @Autowired
    private MySqlWidgetTypeRepository mySqlWidgetTypeRepository;

    @Autowired
    private MySqlWidgetTypeInfoRepository mySqlWidgetTypeInfoRepository;

    @Autowired
    private NamedParameterJdbcTemplate jdbcTemplate;

    @Override
    public PageData<WidgetTypeInfo> findSystemWidgetTypes(TenantId tenantId, boolean fullSearch, DeprecatedFilter deprecatedFilter, List<String> widgetTypes, PageLink pageLink) {
        return queryWidgetTypeInfos(Collections.singletonList(NULL_UUID), null, fullSearch, deprecatedFilter, widgetTypes, pageLink);
    }

    @Override
    public PageData<WidgetTypeInfo> findAllTenantWidgetTypesByTenantId(UUID tenantId, boolean fullSearch, DeprecatedFilter deprecatedFilter, List<String> widgetTypes, PageLink pageLink) {
        return queryWidgetTypeInfos(Arrays.asList(tenantId, NULL_UUID), null, fullSearch, deprecatedFilter, widgetTypes, pageLink);
    }

    @Override
    public PageData<WidgetTypeInfo> findTenantWidgetTypesByTenantId(UUID tenantId, boolean fullSearch, DeprecatedFilter deprecatedFilter, List<String> widgetTypes, PageLink pageLink) {
        return queryWidgetTypeInfos(Collections.singletonList(tenantId), null, fullSearch, deprecatedFilter, widgetTypes, pageLink);
    }

    @Override
    public PageData<WidgetTypeInfo> findWidgetTypesInfosByWidgetsBundleId(UUID tenantId, UUID widgetsBundleId, boolean fullSearch, DeprecatedFilter deprecatedFilter, List<String> widgetTypes, PageLink pageLink) {
        return queryWidgetTypeInfos(null, widgetsBundleId, fullSearch, deprecatedFilter, widgetTypes, pageLink);
    }

    @Override
    public List<WidgetTypeDetails> findWidgetTypesInfosByTenantIdAndResourceId(UUID tenantId, UUID tbResourceId) {
        return DaoUtil.convertDataList(mySqlWidgetTypeRepository.findWidgetTypesInfosByTenantIdAndResourceId(tenantId, tbResourceId));
    }

    @Override
    public List<WidgetTypeInfo> findByTenantAndImageLink(TenantId tenantId, String imageUrl, int limit) {
        return DaoUtil.convertDataList(mySqlWidgetTypeInfoRepository.findByTenantAndImageUrl(tenantId.getId(), imageUrl, limit));
    }

    @Override
    public List<WidgetTypeInfo> findByImageLink(String imageUrl, int limit) {
        return DaoUtil.convertDataList(mySqlWidgetTypeInfoRepository.findByImageUrl(imageUrl, limit));
    }

    private PageData<WidgetTypeInfo> queryWidgetTypeInfos(List<UUID> tenantIds, UUID widgetsBundleId,
                                                          boolean fullSearch, DeprecatedFilter deprecatedFilter,
                                                          List<String> widgetTypes, PageLink pageLink) {
        MapSqlParameterSource params = new MapSqlParameterSource();
        StringBuilder fromWhere = new StringBuilder(" FROM widget_type_info_view wti ");
        if (widgetsBundleId != null) {
            fromWhere.append("INNER JOIN widgets_bundle_widget wbw ON wbw.widget_type_id = wti.id WHERE wbw.widgets_bundle_id = :bundleId ");
            params.addValue("bundleId", widgetsBundleId.toString());
        } else if (tenantIds.size() == 1) {
            fromWhere.append("WHERE wti.tenant_id = :tenantId ");
            params.addValue("tenantId", tenantIds.get(0).toString());
        } else {
            fromWhere.append("WHERE wti.tenant_id IN (:tenantIds) ");
            params.addValue("tenantIds", Arrays.asList(tenantIds.get(0).toString(), tenantIds.get(1).toString()));
        }

        if (deprecatedFilter != null && !DeprecatedFilter.ALL.equals(deprecatedFilter)) {
            fromWhere.append("AND wti.deprecated = :deprecated ");
            params.addValue("deprecated", DeprecatedFilter.DEPRECATED.equals(deprecatedFilter) ? 1 : 0);
        }

        if (!CollectionUtils.isEmpty(widgetTypes)) {
            fromWhere.append("AND wti.widget_type IN (:widgetTypes) ");
            params.addValue("widgetTypes", widgetTypes);
        }

        String searchText = pageLink.getTextSearch();
        if (StringUtils.isNotEmpty(searchText)) {
            params.addValue("searchLike", "%" + searchText.toLowerCase() + "%");
            if (fullSearch) {
                String tagCondition = MySqlWidgetSearchHelper.buildTagMatchCondition("wti.tags", searchText, params, "wtiTag");
                fromWhere.append("AND (LOWER(wti.name) LIKE :searchLike OR LOWER(COALESCE(wti.description, '')) LIKE :searchLike OR ")
                        .append(tagCondition).append(") ");
            } else {
                fromWhere.append("AND LOWER(wti.name) LIKE :searchLike ");
            }
        }

        Long totalObj = jdbcTemplate.queryForObject("SELECT COUNT(*)" + fromWhere, params, Long.class);
        long totalElements = totalObj != null ? totalObj : 0L;
        if (totalElements == 0) {
            return PageData.emptyPageData();
        }

        StringBuilder orderBy = new StringBuilder(" ORDER BY ");
        if (widgetsBundleId != null) {
            orderBy.append("wbw.widget_type_order ASC, ");
        }
        orderBy.append(MySqlWidgetSearchHelper.buildOrderByClause(pageLink, "wti", ALLOWED_SORT_COLUMNS, "id"));

        int pageSize = pageLink.getPageSize();
        int offset = pageLink.getPage() * pageSize;
        params.addValue("limit", pageSize).addValue("offset", offset);

        List<WidgetTypeInfo> data = jdbcTemplate.query(
                "SELECT wti.*" + fromWhere + orderBy + " LIMIT :limit OFFSET :offset",
                params,
                this::mapWidgetTypeInfo);

        int totalPages = pageSize > 0 ? (int) Math.ceil((double) totalElements / pageSize) : 1;
        boolean hasNext = pageSize > 0 && totalElements > offset + data.size();
        return new PageData<>(data, totalPages, totalElements, hasNext);
    }

    private WidgetTypeInfo mapWidgetTypeInfo(ResultSet rs, int rowNum) throws SQLException {
        WidgetTypeInfo info = new WidgetTypeInfo(new WidgetTypeId(DaoUtil.toUuid(rs.getObject("id"))));
        info.setCreatedTime(rs.getLong("created_time"));
        UUID tId = DaoUtil.toUuid(rs.getObject("tenant_id"));
        if (tId != null) {
            info.setTenantId(TenantId.fromUUID(tId));
        }
        info.setFqn(rs.getString("fqn"));
        info.setName(rs.getString("name"));
        info.setDeprecated(rs.getBoolean("deprecated"));
        info.setImage(rs.getString("image"));
        info.setDescription(rs.getString("description"));
        info.setWidgetType(rs.getString("widget_type"));
        String tagsRaw = rs.getString("tags");
        if (tagsRaw != null) {
            String trimmed = tagsRaw.trim();
            if (trimmed.isEmpty()) {
                info.setTags(new String[0]);
            } else if (trimmed.startsWith("[")) {
                info.setTags(JacksonUtil.fromString(trimmed, String[].class));
            } else {
                info.setTags(trimmed.split(","));
            }
        }
        return info;
    }

}
