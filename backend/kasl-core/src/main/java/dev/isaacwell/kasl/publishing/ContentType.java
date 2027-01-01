package dev.isaacwell.kasl.publishing;

import dev.isaacwell.kasl.publishing.ContentVisibility.MemberAccess;
import dev.isaacwell.kasl.trash.Trashable;
import jakarta.persistence.Column;
import jakarta.persistence.Table;
import java.lang.reflect.Field;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.LongPredicate;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * 기능이 코어에 알리는 콘텐츠 종류 하나. 기능마다 이 타입의 빈을 하나 등록한다.
 *
 * <p>
 * 코어는 이 정보로 기능의 테이블을 직접 다룬다: 휴지통 화면(모든 기능의 휴지통을 한 화면에), 보관 기간 뒤 영구 삭제, 예약 공개, 복원 뒤 다시 적용. 엔티티의 {@code @SQLRestriction}이
 * 휴지통 글을 가리므로 이 일들은 JPA가 아니라 SQL로 한다. 그래서 테이블과 제목 열의 이름이 필요하다.
 *
 * <p>
 * <b>글 종류에 대한 사실은 여기 한 곳에 붙인다</b>: 공개 범위(누구나·회원만), 공개 검색, 번역 만들기. 댓글({@code CommentTarget.of(콘텐츠 종류)})과 번역
 * 묶음({@link Translations})은 이 값을 읽고, 같은 사실을 따로 선언하지 않는다.
 *
 * <pre>
 * &#64;Bean
 * ContentType&lt;Notice&gt; noticeContent(ObjectProvider&lt;NoticeService&gt; notices) {
 *     return ContentType.of("notice", Notice.class, "notice", "site.notice.label", Notice::getTitle)
 *             .publicContent() // 공개 범위는 반드시 고른다: publicContent(), publicContentWithSearch(), membersOnly(access)
 *             .withHtmlColumns("body")
 *             .withTranslation(TranslationSource.of(id -&gt; notices.getObject()
 *                     .translationText(id),
 *                     (admin, sourceId, target, title, body) -&gt; notices.getObject()
 *                             .createTranslationDraft(admin, sourceId, target, title, body)));
 * }
 * </pre>
 *
 * 서비스를 쓰는 연결(번역, 회원 전용의 권한 판단)은 {@code ObjectProvider}로 늦게 꺼낸다: 서비스가 코어의 휴지통·공개 상태({@link ContentTypes})에 기대므로 종류 빈이
 * 서비스를 바로 받으면 순환이 생긴다.
 *
 * @param <T>
 *            엔티티의 타입
 */
public final class ContentType<T> {

    private static final Pattern TYPE = Pattern.compile("[a-z][a-z0-9-]{0,49}");

    private static final Pattern IDENTIFIER = Pattern.compile("[a-z][a-z0-9_]{0,62}");

    private static final String SITE_SCHEMA = "site";

    private final String type;

    private final Class<T> entityClass;

    private final String menu;

    private final String labelKey;

    private final Function<? super T, String> title;

    private final String titleColumn;

    private final List<String> htmlColumns;

    private final @Nullable String slugColumn;

    private final ContentVisibility visibility;

    private final boolean publicSearch;

    private final @Nullable TranslationSource translation;

    private final LongPredicate publicCondition;

    private ContentType(String type, Class<T> entityClass, String menu, String labelKey,
            Function<? super T, String> title, String titleColumn, List<String> htmlColumns,
            @Nullable String slugColumn, ContentVisibility visibility, boolean publicSearch,
            @Nullable TranslationSource translation, LongPredicate publicCondition) {
        if (!TYPE.matcher(type)
                .matches()) {
            throw new IllegalArgumentException("콘텐츠 종류는 소문자로 시작하고 소문자, 숫자, 붙임표만 사용할 수 있습니다: " + type);
        }
        requireIdentifier(titleColumn);
        htmlColumns.forEach(ContentType::requireIdentifier);
        if (slugColumn != null) {
            requireIdentifier(slugColumn);
        }
        Table table = entityClass.getAnnotation(Table.class);
        if (table == null || table.name()
                .isEmpty()) {
            throw new IllegalArgumentException("콘텐츠 종류의 엔티티에는 @Table(name = …)이 있어야 합니다: " + entityClass.getName());
        }
        requireIdentifier(table.name());
        if (!table.schema()
                .isEmpty()) {
            requireIdentifier(table.schema());
        }
        this.type = type;
        this.entityClass = entityClass;
        this.menu = menu;
        this.labelKey = labelKey;
        this.title = title;
        this.titleColumn = titleColumn;
        this.htmlColumns = List.copyOf(htmlColumns);
        this.slugColumn = slugColumn;
        this.visibility = visibility;
        this.publicSearch = publicSearch;
        this.translation = translation;
        this.publicCondition = publicCondition;
    }

    /**
     * 종류 등록을 시작한다. 이어서 공개 범위를 고른다({@link VisibilityStep}). 제목 열은 {@code title}로 본다.
     *
     * @param type
     *            종류 이름. 파일 소유자 종류({@code Owner.of(type, id)}), 감사 기록의 대상 종류, 휴지통 API의 주소에 같은 값을 쓴다
     * @param entityClass
     *            엔티티. {@link Publishable}이면 공개 상태가 있는 종류, {@link Trashable}이면 휴지통을 쓰는 종류다
     * @param menu
     *            이 종류를 다루는 관리자 메뉴의 키. 휴지통의 복구 권한({@code DELETE})을 이 메뉴로 본다
     * @param labelKey
     *            종류 이름의 메시지 키(휴지통 화면의 "공지" 등)
     * @param title
     *            글의 제목을 얻는 방법. 감사 기록의 대상 이름에 쓴다
     */
    public static <T> VisibilityStep<T> of(String type, Class<T> entityClass, String menu, String labelKey,
            Function<? super T, String> title) {
        return new VisibilityStep<>(type, entityClass, menu, labelKey, title);
    }

    /**
     * 등록의 첫 단계: 공개 범위를 고른다. <b>기본값이 없다</b>: 고르지 않으면 {@code ContentType}이 되지 않아 컴파일되지 않는다. 기본을 "공개"로 두면 회원만 보는 글을 빠뜨린
     * 실수가 댓글의 공개 API로 새고, 기본을 "회원 전용"으로 두면 공개 글을 빠뜨린 실수가 드러나지 않은 채 기능을 막는다. 둘 다 조용한 실수라 고르게 한다(댓글 대상과 같은 까닭).
     *
     * <p>
     * 공개 검색(방문자 AI의 지식)은 누구나 보는 콘텐츠에서만 고른다: 회원만 보는 콘텐츠를 공개 검색에 넣는 모양은 API에 없다.
     *
     * @param <T>
     *            엔티티의 타입
     */
    public static final class VisibilityStep<T> {

        private final String type;

        private final Class<T> entityClass;

        private final String menu;

        private final String labelKey;

        private final Function<? super T, String> title;

        private VisibilityStep(String type, Class<T> entityClass, String menu, String labelKey,
                Function<? super T, String> title) {
            this.type = type;
            this.entityClass = entityClass;
            this.menu = menu;
            this.labelKey = labelKey;
            this.title = title;
        }

        /**
         * 누구나 보는 콘텐츠. 공개 검색에는 넣지 않는다.
         */
        public ContentType<T> publicContent() {
            return create(ContentVisibility.publicContent(), false);
        }

        /**
         * 누구나 보는 콘텐츠이고, 공개된 글을 공개 검색({@link PublicContentSearch}: 방문자 AI의 지식)에 넣는다. <b>명시적으로 고른 종류만</b> 검색된다.
         *
         * <p>
         * 고를 수 있는 종류: 공개 상태({@code PUBLISHED})이면 로그인 없이 누구나 공개 API로 읽을 수 있는 글. 공개 상태가 "누구나 본다"를 뜻하지 않는 종류(묶음마다 공개 범위가
         * 다른 글, 따로 승인을 거치는 글)에는 고르지 않는다. 검색은 상태·언어·휴지통만 보고 그 종류만의 규칙은 모른다.
         *
         * @throws IllegalStateException
         *             공개 상태가 없는 종류일 때
         */
        public ContentType<T> publicContentWithSearch() {
            if (!Publishable.class.isAssignableFrom(entityClass)) {
                throw new IllegalStateException("공개 상태가 없는 종류는 공개 검색에 추가할 수 없습니다: " + type);
            }
            return create(ContentVisibility.publicContent(), true);
        }

        /**
         * 회원만 보는 콘텐츠. 글의 API는 회원 영역({@code /api/member/**})에, 화면 주소는 {@code MemberOnlyPages}에 둔다. 댓글은 회원 영역으로만 나가고 비회원
         * 댓글을 받지 않으며, 공개 검색에 넣을 수 없다.
         *
         * <p>
         * 기능이 경로나 목록을 빠뜨려도 코어가 막는다: 공개 노출 경로(공개 API의 읽기, {@code /api} 밖의 요청, 첫 HTML, sitemap, RSS)에서 이 종류의 테이블(엔티티의
         * {@code @Table})을 읽는 SQL은 JPA든 {@code JdbcClient}든 JDBC 층에서 멈추고 없는 글과 같은 404로 답한다(sitemap은 그 제공자를 뺀다). 글을 공개해도
         * 파일은 비공개로 남는다(이미지는 {@code StoredFiles.signedImages}).
         *
         * @param access
         *            그 회원이 그 글을 볼 수 있는지({@link ContentVisibility.MemberAccess}). 모든 회원이 보는 글이면
         *            {@code (id, memberId) -> true}
         */
        public ContentType<T> membersOnly(MemberAccess access) {
            // 엔티티의 @Table을 먼저 검사한 뒤 그 테이블을 공개 범위에 넣는다(테이블을 다시 적지 않는다)
            String table = create(ContentVisibility.publicContent(), false).table();
            return create(ContentVisibility.membersOnlyType(access, table), false);
        }

        private ContentType<T> create(ContentVisibility visibility, boolean publicSearch) {
            return new ContentType<>(type, entityClass, menu, labelKey, title, "title", List.of(), null, visibility,
                    publicSearch, null, id -> true);
        }
    }

    /**
     * 제목이 {@code title}이 아닌 열에 있을 때.
     */
    public ContentType<T> withTitleColumn(String column) {
        return new ContentType<>(type, entityClass, menu, labelKey, title, column, htmlColumns, slugColumn, visibility,
                publicSearch, translation, publicCondition);
    }

    /**
     * 정화된 HTML이 든 열을 알린다. 하나라도 있으면 테이블에 {@code html_sanitizer_version} 열이 있어야 한다.
     */
    public ContentType<T> withHtmlColumns(String... columns) {
        return new ContentType<>(type, entityClass, menu, labelKey, title, titleColumn, List.of(columns), slugColumn,
                visibility, publicSearch, translation, publicCondition);
    }

    /**
     * slug가 든 열을 알린다. 그 열에는 "삭제되지 않은 것끼리만 고유"한 부분 인덱스를 둔다({@code WHERE deleted_at IS NULL}). 휴지통에서 복구할 때 같은 slug의 글이
     * 그사이 생긴 충돌을 화면이 가려 알리고, 새 slug를 받아 복구할 수 있다.
     */
    public ContentType<T> withSlugColumn(String column) {
        return new ContentType<>(type, entityClass, menu, labelKey, title, titleColumn, htmlColumns, column, visibility,
                publicSearch, translation, publicCondition);
    }

    /**
     * "번역 만들기"를 지원한다. 관리자 화면의 [번역 만들기]와 번역 API({@link Translations})가 이 종류에 열린다. 서비스는 {@code ObjectProvider}로 늦게
     * 꺼낸다(클래스 설명의 예).
     *
     * @throws IllegalStateException
     *             공개 상태가 없는 종류일 때(번역 묶음은 {@link Publishable}의 열이다)
     */
    public ContentType<T> withTranslation(TranslationSource source) {
        if (!publishable()) {
            throw new IllegalStateException("공개 상태가 없는 종류는 번역 만들기를 지원할 수 없습니다: " + type);
        }
        return new ContentType<>(type, entityClass, menu, labelKey, title, titleColumn, htmlColumns, slugColumn,
                visibility, publicSearch, source, publicCondition);
    }

    /**
     * 공개 상태 말고도 방문자에게 보이는 조건이 더 있는 종류: 거짓인 글은 공개 상태여도 공개 검색에서 빠지고 파일이 공개되지 않는다. 공개 API와 첫 HTML은 기능이 같은 조건으로 거른다. 기능이 글이
     * 속한 묶음을 통째로 닫을 수 있을 때 쓴다(기본 게시판: 사이트 설정에서 빠진 게시판의 글). 조건이 바뀌었을 때 이미 있는 파일의 공개 범위는 기능이 맞춘다.
     *
     * @param condition
     *            글의 id로 묻는다. 서비스는 {@code ObjectProvider}로 늦게 꺼낸다
     */
    public ContentType<T> withPublicCondition(LongPredicate condition) {
        return new ContentType<>(type, entityClass, menu, labelKey, title, titleColumn, htmlColumns, slugColumn,
                visibility, publicSearch, translation, condition);
    }

    /** 종류 이름. */
    public String type() {
        return type;
    }

    /** 엔티티. */
    public Class<T> entityClass() {
        return entityClass;
    }

    /** 이 종류를 다루는 관리자 메뉴의 키. */
    public String menu() {
        return menu;
    }

    /** 종류 이름의 메시지 키. */
    public String labelKey() {
        return labelKey;
    }

    /** 글의 제목을 얻는 방법. */
    public Function<? super T, String> title() {
        return title;
    }

    /** 제목이 든 열. 휴지통 목록이 읽는다. */
    public String titleColumn() {
        return titleColumn;
    }

    /** 정화된 HTML이 든 열. */
    public List<String> htmlColumns() {
        return htmlColumns;
    }

    /** slug가 든 열. 없으면 {@code null}. */
    public @Nullable String slugColumn() {
        return slugColumn;
    }

    /** 공개 범위(등록할 때 고른 값). */
    public ContentVisibility visibility() {
        return visibility;
    }

    /** 공개된 글을 공개 검색(방문자 AI의 지식)에 넣는지({@link VisibilityStep#publicContentWithSearch()}). */
    public boolean publicSearch() {
        return publicSearch;
    }

    /** 공개 상태인 이 글이 방문자에게 보이는지({@link #withPublicCondition}). 조건이 없는 종류는 늘 참이다. */
    public boolean openToPublic(long id) {
        return publicCondition.test(id);
    }

    /** "번역 만들기"의 연결. 지원하지 않는 종류면 비어 있다({@link #withTranslation}). */
    public Optional<TranslationSource> translation() {
        return Optional.ofNullable(translation);
    }

    /**
     * 공개 상태가 있는 종류인지.
     */
    public boolean publishable() {
        return Publishable.class.isAssignableFrom(entityClass);
    }

    /**
     * 글마다 언어를 갖는 종류인지: 엔티티에 {@code locale} 열의 필드가 있다. 공개 상태가 있는 종류({@link Publishable})는 늘 갖고, 없는 종류도 가질 수 있다(팝업존). 휴지통
     * 목록과 꺼진 언어의 글 세기가 {@code locale} 열을 읽을지 정한다.
     */
    public boolean hasLocale() {
        for (Class<?> type = entityClass; type != null; type = type.getSuperclass()) {
            for (Field field : type.getDeclaredFields()) {
                Column column = field.getAnnotation(Column.class);
                String name = column == null || column.name()
                        .isEmpty() ? field.getName() : column.name();
                if (name.equals("locale")) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * 휴지통을 쓰는 종류인지.
     */
    public boolean trashable() {
        return Trashable.class.isAssignableFrom(entityClass);
    }

    /**
     * 스키마를 붙인 테이블 이름(예: {@code site.notice}). 이름은 등록할 때 형식을 검사했으므로 SQL에 그대로 쓴다.
     */
    public String table() {
        Table table = Objects.requireNonNull(entityClass.getAnnotation(Table.class));
        String schema = table.schema()
                .isEmpty() ? SITE_SCHEMA : table.schema();
        return schema + "." + table.name();
    }

    /**
     * 이 글의 제목.
     */
    public String titleOf(Object entity) {
        return title.apply(entityClass.cast(entity));
    }

    @Override
    public String toString() {
        return "ContentType[" + type + "]";
    }

    private static void requireIdentifier(String name) {
        if (!IDENTIFIER.matcher(name)
                .matches()) {
            throw new IllegalArgumentException("테이블과 열의 이름은 소문자, 숫자, 밑줄만 사용할 수 있습니다: " + name);
        }
    }
}
