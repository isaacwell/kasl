package dev.isaacwell.kasl.policy.internal;

import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.html.RenderedHtml;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.policy.PolicyDocuments;
import dev.isaacwell.kasl.policy.PolicyKind;
import dev.isaacwell.kasl.policy.PolicyStatus;
import dev.isaacwell.kasl.policy.PolicyViews.PublicPolicyComparisonSide;
import dev.isaacwell.kasl.policy.PolicyViews.PublicPolicyComparisonView;
import dev.isaacwell.kasl.policy.PolicyViews.PublicPolicyPeriod;
import dev.isaacwell.kasl.policy.PolicyViews.PublicPolicyUpcoming;
import dev.isaacwell.kasl.policy.PolicyViews.PublicPolicyVersionView;
import dev.isaacwell.kasl.policy.PolicyViews.PublicPolicyView;
import dev.isaacwell.kasl.web.PageBody;
import dev.isaacwell.kasl.web.PageMeta;
import dev.isaacwell.kasl.web.PublicPage;
import dev.isaacwell.kasl.web.PublicPageProvider;
import dev.isaacwell.kasl.web.PublicPageRequest;
import dev.isaacwell.kasl.web.SitemapEntry;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.BiFunction;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;

/**
 * 버전마다 공개하는 문서(처리방침, 이용약관)의 첫 HTML이 함께 쓰는 기본 구조: {@code <주소>}는 시행 중인 버전과 이전 버전의 목록, {@code <주소>/:version}은 이전 버전과 예고 중인
 * 버전, {@code <주소>/:version/comparison}은 그 버전과 직전 버전의 비교다. 문서마다 다른 것은 주소, 문구, 공개 API다.
 *
 * <p>
 * 코어가 내놓는 주소라 프론트 빌드의 라우트 목록에 없어도 앱이 시작한다({@link #routeRequired()}). 그때는 이 주소가 404이고 sitemap에도 들어가지 않는다.
 */
abstract class VersionedPolicyPages implements PublicPageProvider {

    private final PolicyDocuments documents;

    private final MessageSource messages;

    private final PolicyKind kind;

    private final String path;

    private final String messagePrefix;

    private final String versionsApi;

    private final BiFunction<Integer, Locale, PublicPolicyVersionView> versions;

    private final BiFunction<Integer, Locale, PublicPolicyComparisonView> comparisons;

    /**
     * @param documents
     *            문서 서비스
     * @param messages
     *            문구 사전
     * @param kind
     *            문서의 종류
     * @param path
     *            시행 중인 버전의 주소
     * @param messagePrefix
     *            공개 화면 문구의 키 앞부분(예: {@code kasl.policy.public.})
     * @param versionsApi
     *            버전 하나의 공개 API 주소(버전 번호 앞까지)
     * @param versions
     *            버전 하나를 읽는 메소드
     * @param comparisons
     *            버전 하나와 직전 버전을 함께 읽는 메소드
     */
    VersionedPolicyPages(PolicyDocuments documents, MessageSource messages, PolicyKind kind, String path,
            String messagePrefix, String versionsApi, BiFunction<Integer, Locale, PublicPolicyVersionView> versions,
            BiFunction<Integer, Locale, PublicPolicyComparisonView> comparisons) {
        this.documents = documents;
        this.messages = messages;
        this.kind = kind;
        this.path = path;
        this.messagePrefix = messagePrefix;
        this.versionsApi = versionsApi;
        this.versions = versions;
        this.comparisons = comparisons;
    }

    /** 시행 중인 버전의 화면. */
    abstract PublicPage current(PublicPageRequest request);

    @Override
    public final List<String> patterns() {
        return List.of(path, path + "/:version", path + "/:version" + PolicyPublicController.COMPARISON);
    }

    @Override
    public final boolean routeRequired() {
        return false;
    }

    @Override
    public final Optional<PublicPage> page(PublicPageRequest request) {
        if (request.pattern()
                .equals(path)) {
            return Optional.of(current(request));
        }
        Locale locale = request.locale();
        Optional<Long> version = request.longParam("version");
        if (version.isEmpty() || version.get() > Integer.MAX_VALUE) {
            return Optional.empty();
        }
        int number = version.get()
                .intValue();
        try {
            return Optional.of(request.pattern()
                    .endsWith(PolicyPublicController.COMPARISON)
                            ? comparison(request, comparisons.apply(number, locale))
                            : version(request, versions.apply(number, locale)));
        } catch (NotFoundException e) {
            return Optional.empty();
        }
    }

    private PublicPage version(PublicPageRequest request, PublicPolicyVersionView view) {
        Locale locale = request.locale();
        String title = text("title", locale);
        String versionTitle = text(titleKey(view.status()), locale, view.version());
        // 시행 중인 버전의 주소는 버전 번호가 없는 주소다. 버전별 주소는 색인하지 않는다(같은 글이 두 주소로 색인되지 않게).
        PageMeta meta = PageMeta.titled(versionTitle)
                .withBreadcrumb(path, title)
                .withNoindex();
        return PublicPage.of(meta, PageBody.titled(versionTitle)
                .withDate(view.effectiveFrom())
                .withHtml(view.renderedHtml())
                .withLink(path, title))
                .withData(request.apiUrl(versionsApi + "/" + view.version()), view);
    }

    /** 비교표는 화면이 만들므로 첫 HTML에는 안내와 두 버전의 링크를 둔다: JS가 없어도 두 본문을 차례로 읽을 수 있다. */
    private PublicPage comparison(PublicPageRequest request, PublicPolicyComparisonView view) {
        Locale locale = request.locale();
        PublicPolicyComparisonSide previous = view.previous();
        PublicPolicyComparisonSide target = view.target();
        String documentTitle = text("title", locale);
        String title = text("comparison-title", locale, target.version(), previous.version());
        PageMeta meta = PageMeta.titled(title)
                .withBreadcrumb(path, documentTitle)
                .withNoindex();
        return PublicPage.of(meta, PageBody.titled(title)
                .withText(text("comparison-text", locale))
                .withLink(path + "/" + previous.version(), text("version-title", locale, previous.version()))
                .withLink(path + "/" + target.version(), text(titleKey(target.status()), locale, target.version()))
                .withLink(path, documentTitle))
                .withData(request.apiUrl(versionsApi + "/" + target.version() + PolicyPublicController.COMPARISON),
                        view);
    }

    private static String titleKey(PolicyStatus status) {
        return status == PolicyStatus.SCHEDULED ? "upcoming-title" : "version-title";
    }

    @Override
    public final List<SitemapEntry> sitemapEntries(Locale locale) {
        return documents.current(kind)
                .map(current -> List.of(SitemapEntry.of(path, current.effectiveFrom())))
                .orElse(List.of());
    }

    /** 시행한 버전이 없을 때의 "준비 중". 같은 빈 화면이 색인되지 않게 한다. */
    final PublicPage preparing(Locale locale) {
        String title = text("title", locale);
        return PublicPage.of(PageMeta.titled(title)
                .withNoindex(),
                PageBody.titled(title)
                        .withText(text("preparing", locale)));
    }

    /** 시행 중인 버전: 본문, 예고 중인 다음 버전과 이전 버전의 링크. 초기 데이터는 붙이지 않는다. */
    final PublicPage inForce(PublicPolicyView view, Locale locale) {
        // 제목에 처리자 이름을 붙인다(처리방침은 작성지침 권장). 이름은 그 버전을 시행할 때 저장한 사실이다
        String heading = titleOf(view.processorName(), locale);
        PageBody body = PageBody.titled(heading)
                .withDate(view.effectiveFrom())
                .withHtml(inForceHtml(view, locale));
        PublicPolicyUpcoming upcoming = view.upcoming();
        if (upcoming != null) {
            body = body.withLink(path + "/" + upcoming.version(), text("upcoming-link", locale, upcoming.version(),
                    date(upcoming.effectiveFrom())));
        }
        for (PublicPolicyPeriod period : view.previousVersions()) {
            body = body.withLink(path + "/" + period.version(), text("previous-link", locale, period.version(),
                    date(period.effectiveFrom()), date(period.effectiveTo())));
        }
        return PublicPage.of(PageMeta.titled(heading), body);
    }

    /** 시행 중인 버전의 본문. 시행일 바로 뒤에 온다. */
    RenderedHtml inForceHtml(PublicPolicyView view, Locale locale) {
        return view.renderedHtml();
    }

    /** 제목: 처리자 이름이 있으면 "〈이름〉 개인정보 처리방침"처럼 이름을 붙이고, 없으면 문서의 이름만 적는다. */
    private String titleOf(@Nullable String processorName, Locale locale) {
        return processorName == null ? text("title", locale) : text("title-of", locale, processorName);
    }

    private static String date(Instant instant) {
        return KstTime.toDate(instant)
                .toString();
    }

    final String text(String key, Locale locale, Object... arguments) {
        return messages.getMessage(messagePrefix + key, arguments, locale);
    }
}
