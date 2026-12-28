package dev.isaacwell.kasl.web;

import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.audit.AuditActorType;
import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.audit.internal.AuditContextProvider;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.core.SearchPattern;
import dev.isaacwell.kasl.core.internal.ShortCache;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.web.internal.LivePaths;
import dev.isaacwell.kasl.web.internal.RedirectRepository;
import dev.isaacwell.kasl.web.internal.RedirectRuleSet;
import dev.isaacwell.kasl.web.internal.RouteTable;
import dev.isaacwell.kasl.web.internal.SiteAuditAction;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.UriUtils;

/**
 * 옛 주소 리다이렉트. 주소가 바뀐 페이지의 옛 주소를 새 주소로 301로 보내, 검색 결과와 다른 사이트의 링크가 끊기지 않게 한다.
 *
 * <ul>
 * <li><b>살아 있는 페이지가 먼저다.</b> 규칙은 404가 될 요청에서만 찾는다({@link #locate}). 공개된 글이 있는 주소는 규칙이 있어도 보내지 않는다.
 * <li><b>사이트 안으로만 보낸다.</b> 새 경로는 {@code /}로 시작하는 경로만 받고, 요청의 뒷부분을 이어 만든 주소도 보내기 전에 다시 본다(다른 사이트로 보내는 열린 리다이렉트를 만들지
 * 않는다). API, 관리자 주소, 번들 파일 폴더는 옛 경로로도 새 경로로도 쓸 수 없다.
 * <li><b>사슬을 만들지 않는다.</b> 새 경로가 다른 규칙의 옛 경로면 그 규칙의 끝으로 바로 보내고, 새 규칙의 옛 경로를 가리키던 규칙들은 새 목적지로 고친다. 돌고 도는 규칙은 거부한다. 다만 지금
 * 쓰는 고정 주소({@link LivePaths#fixed})에서는 멈춘다: 그 주소를 옛 경로로 둔 규칙은 페이지가 없어지기 전에는 적용되지 않으므로, 따라가면 멀쩡한 페이지로 갈 링크를 다른 곳으로 보낸다.
 * <li><b>지금 쓰는 주소를 옛 경로로 넣는 것은 막지 않고 알린다</b>({@link #oldPathLive}): 페이지를 없애기 전에 미리 넣는 일이 있다. 새 경로가 사이트에 없는 주소일 때도 알리기만
 * 한다 ({@link #newPathKnown}).
 * <li><b>언어 접두어 없이 저장한다.</b> 규칙 하나가 모든 언어 버전에 적용된다: {@code /en/old}는 접두어를 떼고 찾은 뒤 다시 붙여 {@code /en/new}로 보낸다. 새 경로가 스스로
 * 언어 접두어로 시작하면 그대로 보낸다.
 * <li>기능이 주소를 바꿀 때(게시판의 주소 이름 변경 등)는 같은 트랜잭션에서 {@link #moved}를 불러 자동으로 남긴다.
 * </ul>
 *
 * <p>
 * <b>캐시</b>: 규칙 전부를 한 번에 읽어 {@value #CACHE_SECONDS}초 동안 쓴다(설정 저장소와 같은 방식). 이 인스턴스에서 바꾸면 커밋 뒤 바로 비운다. 404는 봇 때문에 드물지 않아
 * 요청마다 DB를 치지 않게 한 것이다.
 */
public class Redirects {

    /** 경로의 최대 길이(글자 수). */
    public static final int MAX_PATH_LENGTH = 500;

    /** 메모의 최대 길이. */
    public static final int MAX_NOTE_LENGTH = 200;

    /** 관리자 메뉴의 키. */
    public static final String MENU = "redirect";

    /** 관리자 화면에서 넣은 규칙의 출처. */
    public static final String SOURCE_ADMIN = "admin";

    /** 감사 로그의 대상 종류. */
    public static final String TARGET = "redirect";

    static final int CACHE_SECONDS = 10;

    private static final Logger log = LoggerFactory.getLogger(Redirects.class);

    private static final Duration CACHE_TTL = Duration.ofSeconds(CACHE_SECONDS);

    private static final List<String> RESERVED = List.of("/api", "/assets");

    private final RedirectRepository repository;

    private final AuditLog auditLog;

    private final AuditContextProvider contextProvider;

    private final KaslLocales locales;

    private final @Nullable String adminPath;

    private final Supplier<LivePaths> livePaths;

    private final Clock clock;

    private final ShortCache<RedirectRuleSet> cache = new ShortCache<>(CACHE_TTL);

    /**
     * @param repository
     *            규칙 저장소
     * @param auditLog
     *            감사 로그
     * @param contextProvider
     *            지금의 행위자({@code created_by}에 쓴다)
     * @param locales
     *            켠 언어
     * @param adminPath
     *            관리자 화면의 주소. 규칙에 쓸 수 없는 경로다
     * @param livePaths
     *            지금 사이트에 있는 주소. 라우트 표는 이 서비스보다 늦게 만들어질 수 있어(제공자가 기능의 서비스를, 기능이 이 서비스를 쓴다) 쓸 때 꺼낸다
     * @param clock
     *            현재 시각의 출처
     */
    public Redirects(RedirectRepository repository, AuditLog auditLog, AuditContextProvider contextProvider,
            KaslLocales locales, @Nullable String adminPath, Supplier<LivePaths> livePaths, Clock clock) {
        this.repository = repository;
        this.auditLog = auditLog;
        this.contextProvider = contextProvider;
        this.locales = locales;
        this.adminPath = adminPath;
        this.livePaths = livePaths;
        this.clock = clock;
    }

    /**
     * 없는 주소가 될 요청을 보낼 곳을 찾는다.
     *
     * @param requestPath
     *            컨텍스트 경로를 뺀 요청 경로(인코딩된 그대로, 쿼리 없이)
     * @return {@code Location}에 넣을 경로(인코딩한 것, 컨텍스트 경로 없이). 맞는 규칙이 없으면 빈 값
     */
    public Optional<String> locate(String requestPath) {
        String path;
        try {
            path = UriUtils.decode(requestPath, StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
        String prefix = locales.pathPrefix(locales.fromPath(path));
        String base = path.equals(prefix) ? "/" : path.substring(prefix.length());
        RedirectRuleSet rules = rules();
        String target = rules.resolve(base);
        if (target == null || leavesSite(target)) {
            return Optional.empty();
        }
        // 규칙을 넣은 뒤에 페이지가 없어져 생긴 사슬은 여기서 한 번에 간다.
        String end = rules.resolveFully(target, livePaths.get()::fixed);
        if (end != null) {
            target = end;
        }
        if (leavesSite(target)) {
            return Optional.empty();
        }
        if (!prefix.isEmpty() && locales.pathPrefix(locales.fromPath(target))
                .isEmpty()) {
            target = RouteTable.localized(target, prefix);
        }
        if (target.equals(path)) {
            return Optional.empty();
        }
        return Optional.of(UriUtils.encodePath(target, StandardCharsets.UTF_8));
    }

    /**
     * 브라우저가 다른 사이트의 주소로 읽을 수 있는 경로인지. 저장된 새 경로는 검사를 거쳤지만 접두 규칙은 요청의 뒷부분을 이어 붙이므로 만든 뒤에 다시 본다. 방화벽이 {@code //}가 든 요청을 먼저
     * 막지만 거기에 기대지 않는다.
     */
    private static boolean leavesSite(String target) {
        return target.startsWith("//") || target.contains("\\");
    }

    /**
     * 관리자가 규칙을 더한다. 감사 로그에 남는다.
     *
     * @throws InvalidInputException
     *             경로가 사이트 안의 경로가 아니거나({@code oldPath}·{@code newPath}), 쓸 수 없는 경로거나, 옛 경로와 새 경로가 같거나, 돌고 도는 규칙이 될 때
     * @throws ConflictException
     *             같은 옛 경로의 규칙이 이미 있을 때
     */
    @Transactional
    public RedirectRule add(RedirectRequest request) {
        String oldPath = normalize("oldPath", request.oldPath(), true);
        String requested = normalize("newPath", request.newPath(), false);
        boolean prefix = Boolean.TRUE.equals(request.prefix());
        LivePaths live = livePaths.get();
        RedirectRuleSet rules = RedirectRuleSet.of(repository.findAll());
        // 새 경로가 다른 규칙의 옛 경로면 그 규칙의 끝으로 바로 보낸다(사슬을 만들지 않는다). 지금 쓰는 주소에서는 멈춘다.
        String newPath = rules.resolveFully(requested, live::fixed);
        // 돌고 도는지는 지금 쓰는 주소인지와 관계없이 본다: 그 페이지가 없어지면 돌기 시작한다.
        String end = rules.resolveFully(requested);
        if (oldPath.equals(requested)) {
            throw InvalidInputException.of("newPath", "kasl.redirect.error.same");
        }
        if (newPath == null || end == null || leadsBack(newPath, oldPath, prefix) || leadsBack(end, oldPath, prefix)) {
            throw InvalidInputException.of("newPath", "kasl.redirect.error.loop");
        }
        if (repository.findByOldPath(oldPath)
                .isPresent()) {
            throw new ConflictException("kasl.redirect.error.exists");
        }
        String note = request.note();
        return save(oldPath, newPath, prefix, SOURCE_ADMIN, note == null || note.isBlank() ? null : note.strip(),
                live.fixed(oldPath));
    }

    private static boolean leadsBack(String target, String oldPath, boolean prefix) {
        return target.equals(oldPath) || (prefix && RedirectRuleSet.isUnder(target, oldPath));
    }

    /**
     * 규칙의 옛 경로가 지금 쓰는 고정 주소인지. 참이면 살아 있는 페이지가 먼저라 그 페이지가 없어진 뒤부터 적용된다(접두 규칙은 그 아래의 없는 주소에는 지금도 적용된다).
     */
    public boolean oldPathLive(RedirectRule rule) {
        return livePaths.get()
                .fixed(rule.oldPath());
    }

    /**
     * 규칙의 새 경로가 사이트에 있을 수 있는 주소인지. 글 주소처럼 데이터로 정해지는 주소는 모양만 보므로, 참이어도 그 글이 있다는 뜻은 아니다. 거짓이면 어디에도 없는 주소다.
     */
    public boolean newPathKnown(RedirectRule rule) {
        return livePaths.get()
                .known(rule.newPath(), rule.prefix());
    }

    /**
     * 기능이 주소를 바꿨을 때 부른다(같은 트랜잭션에서): 옛 주소를 새 주소로 보내는 규칙을 남긴다. 새 주소는 지금 살아 있는 주소이므로, 그 주소에 걸려 있던 옛 규칙(이름을 되돌린 경우)은 지운다.
     * 같은 옛 경로의 규칙이 있으면 새 값으로 바꾼다.
     *
     * <p>
     * 규칙으로 쓸 수 없는 경로면 경고만 남기고 넘어간다: 주소를 바꾸는 일 자체가 리다이렉트 때문에 실패하지 않게 한다.
     *
     * @param oldPath
     *            옛 경로(언어 접두어 없이)
     * @param newPath
     *            새 경로(언어 접두어 없이)
     * @param prefix
     *            그 아래의 주소까지 함께 옮겼는지(게시판의 주소 이름처럼 아래에 글 주소가 달린 경우)
     * @param source
     *            규칙을 남기는 기능의 이름(소문자와 붙임표, 예: {@code board})
     */
    @Transactional
    public void moved(String oldPath, String newPath, boolean prefix, String source) {
        String from;
        String to;
        try {
            from = normalize("oldPath", oldPath, true);
            to = normalize("newPath", newPath, false);
        } catch (InvalidInputException e) {
            log.warn("옛 주소 리다이렉트로 남길 수 없는 경로라 건너뜁니다: 출처 {}", source);
            return;
        }
        if (from.equals(to) || (prefix && RedirectRuleSet.isUnder(to, from))) {
            return;
        }
        repository.deleteByOldPath(to);
        save(from, to, prefix, source, null, false);
    }

    /**
     * 규칙을 지운다. 감사 로그에 남는다.
     *
     * @throws NotFoundException
     *             그런 규칙이 없을 때
     */
    @Transactional
    public void remove(long id) {
        RedirectRule rule = repository.find(id)
                .orElseThrow(NotFoundException::new);
        repository.delete(id);
        auditLog.record(AuditEntry.builder(SiteAuditAction.REDIRECT_REMOVE)
                .target(TARGET, id, rule.oldPath())
                .detail("oldPath", rule.oldPath())
                .detail("newPath", rule.newPath())
                .detail("prefix", rule.prefix())
                .detail("source", rule.source())
                .build());
        cache.invalidateAfterCompletion();
    }

    /**
     * 규칙 하나.
     */
    @Transactional(readOnly = true)
    public Optional<RedirectRule> find(long id) {
        return repository.find(id);
    }

    /**
     * 규칙 목록의 한 쪽(최근에 넣은 것부터).
     *
     * @param query
     *            옛 경로·새 경로·메모에 들어 있는 글. 비어 있으면 전부
     */
    @Transactional(readOnly = true)
    public PageResponse<RedirectRule> list(@Nullable String query, PageRequestParams page) {
        String pattern = SearchPattern.contains(query)
                .orElse("");
        return PageResponse.of(repository.list(pattern, page.offset(), page.size()), page, repository.count(pattern));
    }

    private RedirectRule save(String oldPath, String newPath, boolean prefix, String source, @Nullable String note,
            boolean live) {
        // 이 옛 경로를 가리키던 규칙들을 새 목적지로 고친다. 고치면 자기 자신으로 가게 될 규칙은 지운다.
        // 옛 경로가 지금 쓰는 주소면 그 주소를 가리키던 규칙은 그대로 둔다: 그 페이지가 아직 있다.
        int removed = 0;
        int retargeted = 0;
        if (prefix) {
            removed = repository.deleteWouldLoop(oldPath, newPath, true, !live);
            retargeted = repository.retargetUnder(oldPath, newPath, !live);
        } else if (!live) {
            removed = repository.deleteWouldLoop(oldPath, newPath, false, true);
            retargeted = repository.retargetExact(oldPath, newPath);
        }
        Instant now = clock.instant();
        long id = repository.upsert(oldPath, newPath, prefix, source, note, currentAdminId(), now);
        auditLog.record(AuditEntry.builder(SiteAuditAction.REDIRECT_ADD)
                .target(TARGET, id, oldPath)
                .detail("oldPath", oldPath)
                .detail("newPath", newPath)
                .detail("prefix", prefix)
                .detail("source", source)
                .detail("retargeted", retargeted)
                .detail("removed", removed)
                .build());
        cache.invalidateAfterCompletion();
        return repository.find(id)
                .orElseThrow();
    }

    /**
     * 경로를 저장하는 모양으로 다듬고 검사한다: 퍼센트 인코딩을 풀고, 끝의 빗금을 뗀다.
     */
    private String normalize(String field, String raw, boolean old) {
        String path;
        try {
            path = UriUtils.decode(raw.strip(), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            throw InvalidInputException.of(field, "kasl.redirect.error.invalid");
        }
        if (!path.startsWith("/") || path.contains("//") || path.contains("\\")) {
            // "//host"나 "https://…"는 다른 사이트로 가는 주소다.
            throw InvalidInputException.of(field, "kasl.redirect.error.not-a-path");
        }
        if (path.contains("?") || path.contains("#")) {
            throw InvalidInputException.of(field, "kasl.redirect.error.query");
        }
        while (path.length() > 1 && path.endsWith("/")) {
            path = path.substring(0, path.length() - 1);
        }
        if (path.length() > MAX_PATH_LENGTH) {
            throw InvalidInputException.of(field, "kasl.redirect.error.too-long", MAX_PATH_LENGTH);
        }
        for (String segment : path.split("/", -1)) {
            if (segment.equals(".") || segment.equals("..")) {
                throw InvalidInputException.of(field, "kasl.redirect.error.invalid");
            }
        }
        if (path.chars()
                .anyMatch(Character::isISOControl)) {
            throw InvalidInputException.of(field, "kasl.redirect.error.invalid");
        }
        List<String> reserved = new ArrayList<>(RESERVED);
        if (adminPath != null) {
            reserved.add(adminPath);
        }
        for (String prefix : reserved) {
            if (RedirectRuleSet.isUnder(path, prefix)) {
                throw InvalidInputException.of(field, "kasl.redirect.error.reserved");
            }
        }
        if (old) {
            if (path.equals("/")) {
                throw InvalidInputException.of(field, "kasl.redirect.error.root");
            }
            Locale locale = locales.fromPath(path);
            if (!locale.equals(locales.defaultLocale())) {
                throw InvalidInputException.of(field, "kasl.redirect.error.locale-prefix");
            }
        }
        return path;
    }

    private RedirectRuleSet rules() {
        return cache.get(clock.instant(), () -> RedirectRuleSet.of(repository.findAll()));
    }

    /**
     * 메모리에 둔 규칙을 버린다. 다음 조회 때 DB에서 다시 읽는다. 테이블을 직접 고친 뒤(테스트, 복원)에 부른다.
     */
    public void invalidate() {
        cache.invalidate();
    }

    private @Nullable Long currentAdminId() {
        AuditActor actor = contextProvider.current()
                .actor();
        return actor.type() == AuditActorType.ADMIN ? actor.id() : null;
    }
}
