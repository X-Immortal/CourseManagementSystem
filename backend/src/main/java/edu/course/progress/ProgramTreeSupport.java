package edu.course.progress;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.server.ResponseStatusException;

final class ProgramTreeSupport {
    private ProgramTreeSupport() {}

    static long requireUserId(Jwt jwt) {
        if (jwt == null || jwt.getSubject() == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "未获取到有效身份凭据");
        }
        try {
            return Long.parseLong(jwt.getSubject());
        } catch (NumberFormatException ex) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "账号数字标识无效");
        }
    }

    static BigDecimal scale2(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).setScale(2, RoundingMode.HALF_UP);
    }

    static String trimOrEmpty(String value) {
        return value == null ? "" : value.trim();
    }

    static Map<Long, String> buildCategoryPaths(Collection<ProgramCategory> categories) {
        Map<Long, ProgramCategory> byId = new LinkedHashMap<>();
        for (ProgramCategory c : categories) {
            byId.put(c.id, c);
        }
        Map<Long, String> paths = new LinkedHashMap<>();
        for (ProgramCategory c : categories) {
            paths.put(c.id, resolvePath(c, byId));
        }
        return paths;
    }

    private static String resolvePath(ProgramCategory category, Map<Long, ProgramCategory> byId) {
        List<String> segments = new ArrayList<>();
        Set<Long> visited = new HashSet<>();
        ProgramCategory cur = category;
        while (cur != null && visited.add(cur.id)) {
            segments.add(0, cur.name);
            cur = cur.parentId == null ? null : byId.get(cur.parentId);
        }
        return String.join(" > ", segments);
    }

    static Map<Long, List<ProgramCategory>> groupChildren(List<ProgramCategory> categories) {
        Map<Long, List<ProgramCategory>> childrenMap = new HashMap<>();
        for (ProgramCategory c : categories) {
            childrenMap.computeIfAbsent(c.parentId, ignored -> new ArrayList<>()).add(c);
        }
        return childrenMap;
    }

    static Set<Long> collectSubtreeIds(Long rootId, Map<Long, List<ProgramCategory>> childrenMap) {
        Set<Long> ids = new HashSet<>();
        collectRecursive(rootId, childrenMap, ids);
        return ids;
    }

    private static void collectRecursive(
            Long id,
            Map<Long, List<ProgramCategory>> childrenMap,
            Set<Long> out) {
        if (!out.add(id)) {
            return;
        }
        for (ProgramCategory child : childrenMap.getOrDefault(id, List.of())) {
            collectRecursive(child.id, childrenMap, out);
        }
    }
}
