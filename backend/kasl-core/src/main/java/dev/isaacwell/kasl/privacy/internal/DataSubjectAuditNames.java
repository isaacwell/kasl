package dev.isaacwell.kasl.privacy.internal;

import dev.isaacwell.kasl.audit.AuditNameSource;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.privacy.DataSubjectCandidate;
import dev.isaacwell.kasl.privacy.DataSubjectKind;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 정보주체 종류({@link DataSubjectKind})를 감사 로그의 이름 찾기({@link AuditNameSource})로 잇는다. 감사 로그 화면이 폼 제출·비회원 댓글·사이트 종류의 번호도 지금
 * 이름으로 보이고 이름으로 찾게 한다. 같은 종류의 {@link AuditNameSource}가 따로 있으면(회원 모듈의 회원) 그것을 쓴다.
 */
public final class DataSubjectAuditNames implements AuditNameSource {

    private final DataSubjectKind kind;

    private DataSubjectAuditNames(DataSubjectKind kind) {
        this.kind = kind;
    }

    /**
     * 따로 등록된 이름 찾기에 등록된 종류의 어댑터를 더한다.
     *
     * @param registered
     *            따로 등록된 이름 찾기
     * @param kinds
     *            정보주체 종류
     */
    public static List<AuditNameSource> merge(List<AuditNameSource> registered, List<DataSubjectKind> kinds) {
        Set<String> known = registered.stream()
                .map(AuditNameSource::type)
                .collect(Collectors.toSet());
        List<AuditNameSource> merged = new ArrayList<>(registered);
        for (DataSubjectKind kind : kinds) {
            if (known.add(kind.type())) {
                merged.add(new DataSubjectAuditNames(kind));
            }
        }
        return merged;
    }

    @Override
    public String type() {
        return kind.type();
    }

    @Override
    public Map<Long, String> names(Collection<Long> ids) {
        Map<Long, String> names = new LinkedHashMap<>();
        if (ids.isEmpty()) {
            return names;
        }
        kind.search()
                .describe(ids)
                .forEach(candidate -> names.put(candidate.id(), candidate.label()));
        return names;
    }

    @Override
    public List<Long> search(String text, int limit) {
        if (text.isBlank()) {
            return List.of();
        }
        List<Long> ids = new ArrayList<>();
        // 찾기는 한 번에 한 페이지까지만 주므로 상한을 채울 때까지 페이지를 넘긴다
        PageRequestParams page = new PageRequestParams(1, Math.min(limit, PageRequestParams.MAX_SIZE));
        while (ids.size() < limit) {
            PageResponse<DataSubjectCandidate> found = kind.search()
                    .search(text, page);
            found.items()
                    .forEach(candidate -> ids.add(candidate.id()));
            if (page.page() >= found.totalPages()) {
                break;
            }
            page = new PageRequestParams(page.page() + 1, page.size());
        }
        return ids.stream()
                .limit(limit)
                .toList();
    }
}
