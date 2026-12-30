package dev.isaacwell.kasl.moderation.internal;

import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.moderation.ReportTarget;
import dev.isaacwell.kasl.retention.RetentionHoldCandidate;
import dev.isaacwell.kasl.retention.RetentionHoldTargetFinder;
import dev.isaacwell.kasl.retention.RetentionHoldTargetSearch;
import java.util.List;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/**
 * 관리자가 대신 등록하는 요청(기관·개인 요청, 법적 요청)의 대상 글 찾기. 대상의 {@link ReportTarget#targetSearch()}가 있으면 그것으로, 없으면 자동 삭제 보류의 대상
 * 찾기({@link RetentionHoldTargetFinder}: 같은 이름의 보류 종류나 콘텐츠 종류)로 찾는다. 화면은 번호를 직접 받지 않는다.
 */
public class ReportTargetSearches {

    private final Reports reports;

    private final Supplier<@Nullable RetentionHoldTargetFinder> finder;

    /**
     * @param reports
     *            신고(등록된 신고 대상)
     * @param finder
     *            보류 대상 찾기. 없는 구성이면 {@code null}
     */
    public ReportTargetSearches(Reports reports, Supplier<@Nullable RetentionHoldTargetFinder> finder) {
        this.reports = reports;
        this.finder = finder;
    }

    /**
     * 대상 글을 찾아 한 페이지와 전체 건수를 돌려준다.
     *
     * @throws NotFoundException
     *             신고 대상이 아니거나 찾을 수 없는 종류일 때
     * @throws InvalidInputException
     *             찾는 말이 비었거나 너무 길 때
     */
    public PageResponse<Found> search(String type, String query, PageRequestParams page) {
        ReportTarget target = reports.target(type);
        if (target == null) {
            throw new NotFoundException();
        }
        RetentionHoldTargetSearch own = target.targetSearch();
        PageResponse<RetentionHoldCandidate> found;
        if (own == null) {
            RetentionHoldTargetFinder shared = finder.get();
            if (shared == null || !sharedSearchable(shared, type)) {
                throw new NotFoundException();
            }
            found = shared.search(type, query, page);
        } else {
            found = own.search(RetentionHoldTargetSearch.checked(query), page);
        }
        return found.map(candidate -> new Found(candidate, target.publicPath(candidate.id())));
    }

    /**
     * 찾은 글과 그 글을 보는 공개 화면의 경로.
     *
     * @param candidate
     *            찾은 글
     * @param publicPath
     *            공개 화면의 경로. 모르거나 지금 볼 수 없으면 {@code null}
     */
    public record Found(RetentionHoldCandidate candidate, @Nullable String publicPath) {
    }

    /** 신고 메뉴는 재인증을 받지 않으므로, 원래 화면이 재인증을 받는 종류는 보류의 찾기로 찾아 주지 않는다. */
    private static boolean sharedSearchable(RetentionHoldTargetFinder shared, String type) {
        return shared.searchable(type) && !shared.requiresReauth(type);
    }

    /**
     * 찾는 방법이 없는 신고 대상의 종류. 비어 있지 않으면 웹 앱이 시작하지 않는다.
     */
    public List<String> unsearchable() {
        RetentionHoldTargetFinder shared = finder.get();
        return reports.targetTypes()
                .stream()
                .filter(type -> {
                    ReportTarget target = reports.target(type);
                    return target != null && target.targetSearch() == null
                            && (shared == null || !sharedSearchable(shared, type));
                })
                .toList();
    }

    /**
     * 찾는 방법이 없거나 찾기가 실제 DB에서 돌지 않는 신고 대상이 있으면 시작을 멈춘다.
     *
     * @throws IllegalStateException
     *             그런 종류가 있을 때
     */
    public void requireSearches() {
        List<String> missing = unsearchable();
        if (!missing.isEmpty()) {
            throw new IllegalStateException("신고 대상 " + String.join(", ", missing)
                    + "의 글을 찾는 방법이 없습니다. 관리자가 기관·법적 요청의 대상 글을 번호 대신 찾아 선택하도록"
                    + " ReportTarget.targetSearch()를 재정의하세요(RetentionHoldTargetSearch.sql(jdbcClient, SQL))."
                    + " 같은 이름의 자동 삭제 보류 종류(RetentionHoldType)나 콘텐츠 종류가 있으면 그 찾기를 사용합니다(재인증을 받는 종류는 제외하고)");
        }
        for (String type : reports.targetTypes()) {
            ReportTarget target = reports.target(type);
            RetentionHoldTargetSearch own = target == null ? null : target.targetSearch();
            if (own == null) {
                continue;
            }
            try {
                own.verify();
            } catch (IllegalStateException e) {
                throw new IllegalStateException("신고 대상 " + type + "의 ReportTarget.targetSearch()를 사용할 수 없습니다. "
                        + e.getMessage(), e);
            }
        }
    }
}
