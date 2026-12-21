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
import org.thingsboard.server.common.data.StringUtils;
import org.thingsboard.server.common.data.id.TenantId;
import org.thingsboard.server.common.data.id.WidgetsBundleId;
import org.thingsboard.server.common.data.page.PageData;
import org.thingsboard.server.common.data.page.PageLink;
import org.thingsboard.server.common.data.widget.WidgetsBundle;
import org.thingsboard.server.dao.DaoUtil;
import org.thingsboard.server.dao.sql.widget.JpaWidgetsBundleDao;
import org.thingsboard.server.dao.util.MySqlDao;
import org.thingsboard.server.dao.util.SqlDao;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.thingsboard.server.dao.model.ModelConstants.NULL_UUID;

@Component
@SqlDao
@MySqlDao
public class MySqlWidgetsBundleDao extends JpaWidgetsBundleDao {

    private static final Map<String, String> ALLOWED_SORT_COLUMNS = Map.of(
            "id", "id",
            "createdTime", "created_time",
            "tenantId", "tenant_id",
            "alias", "alias",
            "title", "title",
            "order", "widgets_bundle_order",
            "widgetsBundleOrder", "widgets_bundle_order"
    );

    @Autowired
    private NamedParameterJdbcTemplate jdbcTemplate;

    @Override
    public PageData<WidgetsBundle> findSystemWidgetsBundles(TenantId tenantId, boolean fullSearch, PageLink pageLink) {
        if (fullSearch) {
            return queryWidgetsBundlesFullSearch(Collections.singletonList(NULL_UUID), false, pageLink);
        }
        return super.findSystemWidgetsBundles(tenantId, false, pageLink);
    }

    @Override
    public PageData<WidgetsBundle> findAllTenantWidgetsBundlesByTenantId(UUID tenantId, boolean fullSearch, PageLink pageLink) {
        if (fullSearch) {
            return queryWidgetsBundlesFullSearch(Arrays.asList(tenantId, NULL_UUID), true, pageLink);
        }
        return super.findAllTenantWidgetsBundlesByTenantId(tenantId, false, pageLink);
    }

    @Override
    public PageData<WidgetsBundle> findTenantWidgetsBundlesByTenantId(UUID tenantId, boolean fullSearch, PageLink pageLink) {
        if (fullSearch) {
            return queryWidgetsBundlesFullSearch(Collections.singletonList(tenantId), true, pageLink);
        }
        return super.findTenantWidgetsBundlesByTenantId(tenantId, false, pageLink);
    }

    private PageData<WidgetsBundle> queryWidgetsBundlesFullSearch(List<UUID> tenantIds, boolean orderByBundleOrderFirst, PageLink pageLink) {
        MapSqlParameterSource params = new MapSqlParameterSource();
        StringBuilder fromWhere = new StringBuilder(" FROM widgets_bundle wb WHERE ");
        if (tenantIds.size() == 1) {
            fromWhere.append("wb.tenant_id = :tenantId ");
            params.addValue("tenantId", tenantIds.get(0).toString());
        } else {
            fromWhere.append("wb.tenant_id IN (:tenantIds) ");
            params.addValue("tenantIds", tenantIds.stream().map(UUID::toString).collect(Collectors.toList()));
        }

        String searchText = pageLink.getTextSearch();
        if (StringUtils.isNotEmpty(searchText)) {
            params.addValue("searchLike", "%" + searchText.toLowerCase() + "%");
            String tagCondition = MySqlWidgetSearchHelper.buildTagMatchCondition("wtd.tags", searchText, params, "wbTag");
            fromWhere.append("AND (LOWER(wb.title) LIKE :searchLike ")
                    .append("OR LOWER(COALESCE(wb.description, '')) LIKE :searchLike ")
                    .append("OR EXISTS (SELECT 1 FROM widgets_bundle_widget wbw ")
                    .append("INNER JOIN widget_type wtd ON wtd.id = wbw.widget_type_id ")
                    .append("WHERE wbw.widgets_bundle_id = wb.id ")
                    .append("AND (LOWER(wtd.name) LIKE :searchLike OR LOWER(COALESCE(wtd.description, '')) LIKE :searchLike OR ")
                    .append(tagCondition).append("))) ");
        }

        Long totalObj = jdbcTemplate.queryForObject("SELECT COUNT(*)" + fromWhere, params, Long.class);
        long totalElements = totalObj != null ? totalObj : 0L;
        if (totalElements == 0) {
            return PageData.emptyPageData();
        }

        StringBuilder orderBy = new StringBuilder(" ORDER BY ");
        if (orderByBundleOrderFirst) {
            orderBy.append("(wb.widgets_bundle_order IS NULL) ASC, wb.widgets_bundle_order ASC, ");
        }
        orderBy.append(MySqlWidgetSearchHelper.buildOrderByClause(pageLink, "wb", ALLOWED_SORT_COLUMNS, "id"));

        int pageSize = pageLink.getPageSize();
        int offset = pageLink.getPage() * pageSize;
        params.addValue("limit", pageSize).addValue("offset", offset);

        List<WidgetsBundle> data = jdbcTemplate.query(
                "SELECT wb.*" + fromWhere + orderBy + " LIMIT :limit OFFSET :offset",
                params,
                this::mapWidgetsBundle);

        int totalPages = pageSize > 0 ? (int) Math.ceil((double) totalElements / pageSize) : 1;
        boolean hasNext = pageSize > 0 && totalElements > offset + data.size();
        return new PageData<>(data, totalPages, totalElements, hasNext);
    }

    private WidgetsBundle mapWidgetsBundle(ResultSet rs, int rowNum) throws SQLException {
        WidgetsBundle bundle = new WidgetsBundle(new WidgetsBundleId(DaoUtil.toUuid(rs.getObject("id"))));
        bundle.setCreatedTime(rs.getLong("created_time"));
        UUID tId = DaoUtil.toUuid(rs.getObject("tenant_id"));
        if (tId != null) {
            bundle.setTenantId(TenantId.fromUUID(tId));
        }
        bundle.setAlias(rs.getString("alias"));
        bundle.setTitle(rs.getString("title"));
        bundle.setImage(rs.getString("image"));
        bundle.setDescription(rs.getString("description"));
        Object orderObj = rs.getObject("widgets_bundle_order");
        if (orderObj != null) {
            bundle.setOrder(((Number) orderObj).intValue());
        }
        UUID extId = DaoUtil.toUuid(rs.getObject("external_id"));
        if (extId != null) {
            bundle.setExternalId(new WidgetsBundleId(extId));
        }
        return bundle;
    }

}
