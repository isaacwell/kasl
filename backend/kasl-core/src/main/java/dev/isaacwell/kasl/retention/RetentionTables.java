package dev.isaacwell.kasl.retention;

import dev.isaacwell.kasl.publishing.ContentType;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * DB 테이블의 보관 성격 선언. 사이트와 모듈은 스키마 변경 파일로 만든 <b>테이블마다</b> 이 빈으로 성격을 밝힌다. 실제 DB의 테이블 목록과 선언을 앱 시작과 테스트에서 맞춰
 * 보고({@link RetentionTableCheck}), 선언 없는 테이블이 있으면 앱이 시작하지 않는다.
 *
 * <p>
 * 까닭: 이 선언이 없으면, 콘텐츠 종류가 아닌 자기 테이블을 만들어 기한 삭제·본인 삭제를 하면서 자동 삭제 보류의 등록·확인을 빠뜨려도 컴파일·시작·테스트가 모두 통과한다. 그러면 영장 보전 요청이 와도 그
 * 자료에 보류를 걸 수 없고 예약 작업이 지운다. 테이블을 만들 때 이 선언을 피할 수 없게 해, 보류 종류를 등록할지 그 자리에서 정하게 한다.
 *
 * <ul>
 * <li>{@link #heldBy(RetentionHoldType, String, String...)}: 그 테이블의 행을 기한·본인 삭제로 지우고, 지우기 전에 그 보류 종류로 보류를 묻는다. 종류는 빈으로
 * 등록한 객체를 넘긴다(이름을 다시 적지 않는다).
 * <li>{@link #contentOf(ContentType, String, String...)}: 콘텐츠 종류에 딸린 테이블(첨부, 항목 등). 콘텐츠 종류의 엔티티 테이블은 자동으로 선언된 것으로 보므로
 * 적지 않는다. 글의 영구 삭제는 코어가 보류를 묻는다.
 * <li>{@link #notHeld(String, String, String...)}: 보류할 개인정보·글이 없거나(설정, 코드값, 집계), 법이 정한 대로 지우고 보류를 묻지 않는 일회성 데이터(세션,
 * 토큰). 이유를 꼭 적는다.
 * </ul>
 *
 * <pre>
 * &#64;Bean
 * RetentionTables counselTables(RetentionHoldType counselRetentionHoldType) {
 *     return RetentionTables.heldBy(counselRetentionHoldType, "site.counsel", "site.counsel_reply");
 * }
 *
 * &#64;Bean
 * RetentionTables churchSettingTables() {
 *     return RetentionTables.notHeld("예배 시간 같은 설정 값만 있다. 개인정보와 글이 없다", "site.service_time");
 * }
 * </pre>
 */
public final class RetentionTables {

    /** 스키마를 붙인 테이블 이름. */
    private static final Pattern TABLE = Pattern.compile("[a-z_][a-z0-9_]{0,62}\\.[a-z_][a-z0-9_]{0,62}");

    /** {@code 열: 이유}. */
    private static final Pattern TEXT_COLUMN = Pattern.compile("([a-z_][a-z0-9_]{0,62}):\\s*(\\S.*)");

    private final Kind kind;

    private final List<String> tables;

    private final @Nullable RetentionHoldType holdType;

    private final @Nullable String contentType;

    private final @Nullable String reason;

    private final Map<String, String> textColumns;

    private RetentionTables(Kind kind, List<String> tables, @Nullable RetentionHoldType holdType,
            @Nullable String contentType, @Nullable String reason) {
        this(kind, tables, holdType, contentType, reason, Map.of());
    }

    private RetentionTables(Kind kind, List<String> tables, @Nullable RetentionHoldType holdType,
            @Nullable String contentType, @Nullable String reason, Map<String, String> textColumns) {
        for (String table : tables) {
            if (!TABLE.matcher(table)
                    .matches()) {
                throw new IllegalArgumentException("테이블은 스키마를 붙여 소문자로 지정하세요(예: site.counsel): " + table);
            }
        }
        this.kind = kind;
        this.tables = List.copyOf(tables);
        this.holdType = holdType;
        this.contentType = contentType;
        this.reason = reason;
        this.textColumns = Map.copyOf(textColumns);
    }

    /**
     * 그 보류 종류로 지키는 테이블. 그 테이블의 행을 지우는 작업(기한 삭제, 본인 삭제, 탈퇴)은 지우기 전에 이 종류로 보류를 묻는다({@link RetentionHolds}).
     *
     * @param holdType
     *            빈으로 등록한 보류 종류(그 빈을 받아 넘긴다)
     * @param table
     *            스키마를 붙인 테이블 이름(예: {@code site.counsel})
     * @param more
     *            같은 종류로 지키는 다른 테이블(딸린 표)
     */
    public static RetentionTables heldBy(RetentionHoldType holdType, String table, String... more) {
        return new RetentionTables(Kind.HELD, join(table, more), holdType, null, null);
    }

    /**
     * 콘텐츠 종류에 딸린 테이블. 글의 영구 삭제와 함께 지워지고 코어가 그 전에 보류를 묻는다. 콘텐츠 종류의 엔티티 테이블({@link ContentType#table()})은 자동으로 선언된 것으로
     * 보므로 여기에 적지 않는다.
     *
     * @param contentType
     *            콘텐츠 종류
     * @param table
     *            딸린 테이블
     * @param more
     *            더 딸린 테이블
     */
    public static RetentionTables contentOf(ContentType<?> contentType, String table, String... more) {
        return new RetentionTables(Kind.CONTENT, join(table, more), null, contentType.type(), null);
    }

    /**
     * 보류 대상이 아닌 테이블. 보류할 개인정보·글이 없거나(설정, 코드값, 집계, 다른 표에서 다시 만들 수 있는 값), 잃어도 되는 일회성 데이터(세션, 일회용 토큰, 횟수 제한)라 보류를 묻지 않고
     * 지운다. 이유는 꼭 적는다: 나중에 읽는 사람이 왜 보류 대상이 아닌지 알 수 있어야 한다.
     *
     * @param reason
     *            보류 대상이 아닌 이유(비울 수 없다)
     * @param table
     *            테이블
     * @param more
     *            같은 이유의 다른 테이블
     */
    public static RetentionTables notHeld(String reason, String table, String... more) {
        if (reason.isBlank()) {
            throw new IllegalArgumentException("보류 대상이 아닌 이유를 작성하세요: " + table);
        }
        return new RetentionTables(Kind.NOT_HELD, join(table, more), null, null, reason.strip());
    }

    /**
     * {@link #notHeld} 테이블의 긴 글 열에 개인정보나 사람이 작성한 글이 없는 이유를 열마다 적는다. 길이 제한이 없거나 200자를 넘는 문자 열은 그런 글이 들어갈 수 있으므로, 이유를 적지
     * 않으면 앱이 시작할 때 경고로 알린다.
     *
     * <pre>
     * RetentionTables.notHeld("지점의 안내 정보만 있다", "site.branch")
     *         .withTextColumns("directions: 관리자가 작성하는 찾아오는 길. 개인정보가 없다");
     * </pre>
     *
     * @param column
     *            {@code "열: 이유"}. 이 선언의 모든 테이블에서 그 이름의 열에 적용된다
     * @param more
     *            다른 열
     */
    public RetentionTables withTextColumns(String column, String... more) {
        if (kind != Kind.NOT_HELD) {
            throw new IllegalStateException("withTextColumns는 notHeld로 선언한 테이블에만 사용합니다: " + tables);
        }
        Map<String, String> all = new LinkedHashMap<>(textColumns);
        for (String text : join(column, more)) {
            Matcher matcher = TEXT_COLUMN.matcher(text);
            if (!matcher.matches()) {
                throw new IllegalArgumentException("열과 이유를 \"열: 이유\" 형식으로 작성하세요(예: \"directions: 찾아오는 길\"): " + text);
            }
            all.put(matcher.group(1), matcher.group(2));
        }
        return new RetentionTables(kind, tables, holdType, contentType, reason, all);
    }

    /**
     * 코어가 스스로 선언하는 테이블. 공개하지 않는다: 코어의 테이블은 코어가 지키는 방식(보류 종류, 휴지통, 파기 함수)이 여러 가지라 한 줄의 이유로 묶는다.
     */
    static RetentionTables core(String reason, List<String> tables) {
        return new RetentionTables(Kind.CORE, tables, null, null, reason);
    }

    /** 선언의 종류. */
    public Kind kind() {
        return kind;
    }

    /** 선언한 테이블(스키마를 붙인 이름). */
    public List<String> tables() {
        return tables;
    }

    /** {@link Kind#HELD}일 때 지키는 보류 종류. */
    public @Nullable RetentionHoldType holdType() {
        return holdType;
    }

    /** {@link Kind#CONTENT}일 때 콘텐츠 종류의 이름. */
    public @Nullable String contentType() {
        return contentType;
    }

    /** {@link Kind#NOT_HELD}·{@link Kind#CORE}일 때의 이유. */
    public @Nullable String reason() {
        return reason;
    }

    /** {@link #withTextColumns}로 이유를 적은 열. 열 이름 → 이유. */
    public Map<String, String> textColumns() {
        return textColumns;
    }

    /** 사람이 읽는 한 줄(오류 메시지에 쓴다). */
    String describe() {
        return switch (kind) {
            case HELD -> "heldBy(" + (holdType == null ? "?" : holdType.type()) + ")";
            case CONTENT -> "contentOf(" + contentType + ")";
            case NOT_HELD -> "notHeld(" + reason + ")";
            case CORE -> "core";
        };
    }

    private static List<String> join(String table, String... more) {
        List<String> all = new ArrayList<>();
        all.add(table);
        all.addAll(List.of(more));
        return all;
    }

    @Override
    public String toString() {
        return "RetentionTables[" + describe() + " " + tables + "]";
    }

    /** 선언의 종류. */
    public enum Kind {

        /** 보류 종류로 지킨다. */
        HELD,

        /** 콘텐츠 종류에 딸렸다(코어가 지킨다). */
        CONTENT,

        /** 보류 대상이 아니다(이유가 있다). */
        NOT_HELD,

        /** 코어의 테이블. */
        CORE
    }
}
