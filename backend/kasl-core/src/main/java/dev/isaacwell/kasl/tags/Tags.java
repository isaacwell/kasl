package dev.isaacwell.kasl.tags;

import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.core.SearchPattern;
import dev.isaacwell.kasl.files.Owner;
import dev.isaacwell.kasl.publishing.ContentType;
import dev.isaacwell.kasl.publishing.ContentTypes;
import dev.isaacwell.kasl.tags.internal.TagStore;
import dev.isaacwell.kasl.tags.internal.TagStore.Row;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.transaction.annotation.Transactional;

/**
 * 글의 태그 (코어 공통 부품, {@code docs/recipes/post.md} "태그"). 쓰려는 기능만 부른다.
 *
 * <pre>
 * // 등록·수정: 요청의 태그를 정규화해 저장한다(바뀌었으면 감사 기록)
 * tags.set(Owner.of("notice", id), locale, request.tags());
 * // 공개 상세: 공개 글이라는 것을 확인한 뒤에 그 글의 태그를 싣는다
 * List&lt;String&gt; names = tags.names(Owner.of("notice", id));
 * // 공개 태그 목록과 태그별 글 목록: 공개 글에 붙은 것만
 * tags.publicTags("notice", locale);
 * tags.publishedIds("notice", locale, tag, page);
 * </pre>
 *
 * <ul>
 * <li><b>저장</b>: 글 테이블이 아니라 {@code kasl.content_tag}에 둔다(조회수와 같은 소유자 표기). 글을 영구 삭제하면 코어의 휴지통이 함께 지운다.
 * <li><b>언어</b>: 태그는 글의 언어에 속한다. 공개 목록은 요청한 언어의 글에 붙은 태그만 보인다.
 * <li><b>정규화</b>: {@link TagNames}. 대소문자를 가리지 않고 비교하며, 같은 기능·언어에 이미 쓰인 태그면 그 모양으로 저장한다.
 * <li><b>공개 범위</b>: 공개 쪽 메소드는 기능의 테이블과 이어 공개 상태({@code PUBLISHED})이고 휴지통 밖인 글만 본다. 임시·예약·숨김 글에만 붙은 태그는 공개 목록에도, 태그별 목록의
 * 이름에도 나오지 않는다(공개 전 글의 주제가 새지 않게).
 * </ul>
 * 공개 상태 밖의 규칙(회원만 보는 글, 묶음마다 공개 범위가 다른 글)이 있는 기능은 공개 쪽 메소드를 쓰지 않거나 결과를 다시 거른다.
 */
@Transactional
public class Tags {

    /** 공개 태그 목록의 최대 길이. */
    public static final int MAX_PUBLIC_TAGS = 200;

    /** 관리자 입력 제안의 최대 수. */
    public static final int MAX_SUGGESTIONS = 20;

    private final TagStore store;

    private final ContentTypes types;

    private final AuditLog auditLog;

    /**
     * @param store
     *            태그 테이블의 SQL
     * @param types
     *            등록된 콘텐츠 종류(공개 쪽 조회가 기능의 테이블을 찾는다)
     * @param auditLog
     *            감사 로그
     */
    public Tags(TagStore store, ContentTypes types, AuditLog auditLog) {
        this.store = store;
        this.types = types;
        this.auditLog = auditLog;
    }

    /**
     * 글의 태그를 요청의 값으로 바꾼다. 정규화({@link TagNames#normalizeAll})한 뒤, 같은 기능·언어에 이미 쓰인 태그는 그 모양으로 저장한다. 바뀐 것이 있으면 감사
     * 기록({@link TagAuditAction#CHANGE})을 남긴다.
     *
     * @param locale
     *            글의 언어
     * @param names
     *            요청의 태그. {@code null}이면 모두 뗀다
     * @return 저장한 태그(붙인 순서)
     * @throws dev.isaacwell.kasl.core.InvalidInputException
     *             규칙에 어긋날 때(항목 {@code tags})
     */
    public List<String> set(Owner owner, Locale locale, @Nullable List<String> names) {
        return set(owner, locale, names, "tags");
    }

    /**
     * {@link #set(Owner, Locale, List)}와 같되 오류를 붙일 요청 항목의 이름을 정한다.
     */
    public List<String> set(Owner owner, Locale locale, @Nullable List<String> names, String field) {
        List<String> normalized = TagNames.normalizeAll(names, field);
        String tag = locale.toLanguageTag();
        Map<String, String> existing = store.existingNames(owner, tag, normalized.stream()
                .map(TagNames::key)
                .toList());
        List<Row> rows = new ArrayList<>();
        for (String name : normalized) {
            String key = TagNames.key(name);
            rows.add(new Row(key, existing.getOrDefault(key, name)));
        }
        List<String> before = store.find(owner)
                .stream()
                .map(Row::name)
                .toList();
        List<String> after = rows.stream()
                .map(Row::name)
                .toList();
        if (before.equals(after)) {
            return after;
        }
        store.replace(owner, tag, rows);
        auditLog.record(AuditEntry.builder(TagAuditAction.CHANGE)
                .target(owner.type(), owner.id())
                .detail("before", before)
                .detail("after", after)
                .build());
        return after;
    }

    /**
     * 글의 태그(붙인 순서). 공개 화면에 낼 때는 그 글이 공개 글인지 먼저 확인한다(공개 상세를 돌려주는 서비스 메소드 안에서 부른다).
     */
    @Transactional(readOnly = true)
    public List<String> names(Owner owner) {
        return store.find(owner)
                .stream()
                .map(Row::name)
                .toList();
    }

    /**
     * 여러 글의 태그(목록 화면용). 태그가 없는 글은 빈 목록이다.
     */
    @Transactional(readOnly = true)
    public Map<Long, List<String>> names(String ownerType, Collection<Long> ids) {
        return store.find(ownerType, ids);
    }

    /**
     * 그 언어의 <b>공개 글</b>에 붙은 태그와 글 수. 많이 쓰인 것부터 {@value #MAX_PUBLIC_TAGS}개까지.
     *
     * @param ownerType
     *            콘텐츠 종류({@code ContentType}의 이름)
     */
    @Transactional(readOnly = true)
    public List<TagCount> publicTags(String ownerType, Locale locale) {
        return store.publicTags(publishable(ownerType), locale.toLanguageTag(), MAX_PUBLIC_TAGS);
    }

    /**
     * 주소의 태그를 공개 글에 붙은 태그의 보이는 이름으로 찾는다. 공개 글에 붙은 적이 없는 태그(임시 글에만 붙은 것 포함)와 규칙에 어긋나는 값은 빈 값이다(404).
     */
    @Transactional(readOnly = true)
    public Optional<String> publicName(String ownerType, Locale locale, String tag) {
        Optional<String> key = TagNames.keyOf(tag);
        if (key.isEmpty()) {
            return Optional.empty();
        }
        return store.publicName(publishable(ownerType), locale.toLanguageTag(), key.get());
    }

    /**
     * 그 태그가 붙은 공개 글의 id 한 쪽. 최근 공개순({@code published_at} 내림차순, 같으면 id 내림차순)이다. 기능은 이 id로 글을 읽어 목록의 줄을 만든다.
     */
    @Transactional(readOnly = true)
    public PageResponse<Long> publishedIds(String ownerType, Locale locale, String tag, PageRequestParams page) {
        Optional<String> key = TagNames.keyOf(tag);
        if (key.isEmpty()) {
            return PageResponse.of(List.of(), page, 0);
        }
        ContentType<?> type = publishable(ownerType);
        String language = locale.toLanguageTag();
        long total = store.countPublished(type, language, key.get());
        List<Long> ids = total == 0
                ? List.of()
                : store.publishedIds(type, language, key.get(), page.offset(), page.size());
        return PageResponse.of(ids, page, total);
    }

    /**
     * 관리자 입력의 제안: 그 기능·언어의 글(공개 여부와 상관없이)에 쓰인 태그 중 검색어가 든 것, 많이 쓰인 것부터 {@value #MAX_SUGGESTIONS}개.
     */
    @Transactional(readOnly = true)
    public List<String> suggest(String ownerType, Locale locale, @Nullable String query) {
        Optional<String> pattern = SearchPattern.contains(query == null ? null : TagNames.key(query));
        return store.suggest(ownerType, locale.toLanguageTag(), pattern, MAX_SUGGESTIONS);
    }

    /**
     * 글의 태그를 모두 지운다. 글을 영구 삭제할 때 코어의 휴지통이 부른다. 휴지통을 거치지 않고 글을 지우는 기능(파기 등)은 직접 부른다.
     */
    public void delete(Owner owner) {
        store.delete(owner);
    }

    private ContentType<?> publishable(String ownerType) {
        ContentType<?> type = types.find(ownerType)
                .orElseThrow(() -> new IllegalArgumentException("등록하지 않은 콘텐츠 종류입니다: " + ownerType));
        if (!type.publishable()) {
            throw new IllegalArgumentException("공개 상태가 없는 종류에는 공개 태그 목록이 없습니다: " + ownerType);
        }
        return type;
    }
}
