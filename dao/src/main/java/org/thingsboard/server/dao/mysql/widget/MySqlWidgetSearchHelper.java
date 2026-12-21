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

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.thingsboard.server.common.data.page.PageLink;
import org.thingsboard.server.common.data.page.SortOrder;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

final class MySqlWidgetSearchHelper {

    private static final int MAX_TAG_CANDIDATES = 16;

    private MySqlWidgetSearchHelper() {
    }

    static String buildTagMatchCondition(String tagsColumn, String searchText, MapSqlParameterSource params, String paramPrefix) {
        if (searchText == null || searchText.trim().isEmpty()) {
            return "1 = 0";
        }
        String normalized = searchText.trim().toLowerCase(Locale.ROOT);
        String[] words = normalized.split("\\s+");
        Set<String> candidates = new LinkedHashSet<>();
        candidates.add(normalized);
        int maxGram = Math.min(words.length, 4);
        for (int len = 1; len <= maxGram && candidates.size() < MAX_TAG_CANDIDATES; len++) {
            for (int start = 0; start + len <= words.length && candidates.size() < MAX_TAG_CANDIDATES; start++) {
                StringBuilder phrase = new StringBuilder();
                for (int k = 0; k < len; k++) {
                    if (k > 0) {
                        phrase.append(' ');
                    }
                    phrase.append(words[start + k]);
                }
                candidates.add(phrase.toString());
            }
        }
        List<String> checks = new ArrayList<>(candidates.size());
        int idx = 0;
        for (String candidate : candidates) {
            String paramName = paramPrefix + idx++;
            params.addValue(paramName, candidate);
            checks.add("JSON_CONTAINS(LOWER(" + tagsColumn + "), JSON_QUOTE(:" + paramName + "))");
        }
        return "(" + tagsColumn + " IS NOT NULL AND JSON_VALID(" + tagsColumn + ") AND (" + String.join(" OR ", checks) + "))";
    }

    static String buildOrderByClause(PageLink pageLink, String tableAlias, Map<String, String> allowedColumns, String defaultColumn) {
        SortOrder sortOrder = pageLink.getSortOrder();
        String col = defaultColumn;
        String dir = "ASC";
        if (sortOrder != null) {
            if (sortOrder.getProperty() != null) {
                col = allowedColumns.getOrDefault(sortOrder.getProperty(), defaultColumn);
            }
            if (sortOrder.getDirection() == SortOrder.Direction.DESC) {
                dir = "DESC";
            }
        }
        return tableAlias + "." + col + " " + dir;
    }

}
