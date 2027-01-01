package dev.isaacwell.kasl.member;

import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * 회원이 올린 파일의 용량을 집계하는 범위. 기본은 회원 본인이고, 여러 회원이 함께 관리하는 단체(동호회 등)의 용량으로 집계하려면 사이트가 정한 종류와 번호로 만든다. 그 회원이 그 범위에 올려도 되는지는
 * {@link MemberUploadQuotas}가 판단한다.
 */
public final class MemberUploadScope {

    private static final Pattern VALUE = Pattern.compile("([a-z][a-z0-9-]{0,49}):([0-9]{1,18})");

    private static final MemberUploadScope OWN = new MemberUploadScope("", 0);

    private final String type;

    private final long id;

    private MemberUploadScope(String type, long id) {
        this.type = type;
        this.id = id;
    }

    /** 회원 본인. */
    public static MemberUploadScope own() {
        return OWN;
    }

    /**
     * 사이트가 정한 범위.
     *
     * @param type
     *            종류. 소문자로 시작하고 소문자, 숫자, 붙임표만 사용한다(50자까지. 예: {@code club})
     * @param id
     *            번호(0 이상)
     */
    public static MemberUploadScope of(String type, long id) {
        return parse(type + ":" + id)
                .orElseThrow(() -> new IllegalArgumentException(
                        "회원 업로드의 범위가 규칙에 맞지 않습니다(예: club, 12): " + type + ", " + id));
    }

    /**
     * 요청의 값({@code club:12})을 읽는다. 없거나 비었으면 회원 본인이고, 형식이 맞지 않으면 빈 값이다.
     */
    public static Optional<MemberUploadScope> parse(@Nullable String value) {
        if (value == null || value.isEmpty()) {
            return Optional.of(OWN);
        }
        Matcher matcher = VALUE.matcher(value);
        return matcher.matches()
                ? Optional.of(new MemberUploadScope(matcher.group(1), Long.parseLong(matcher.group(2))))
                : Optional.empty();
    }

    /** 회원 본인인지. */
    public boolean isOwn() {
        return type.isEmpty();
    }

    /** 종류. 회원 본인이면 빈 글이다. */
    public String type() {
        return type;
    }

    /** 번호. 회원 본인이면 0이다. */
    public long id() {
        return id;
    }

    /** 요청에 넣는 값({@code club:12}). 회원 본인이면 빈 글이다. */
    public String value() {
        return isOwn() ? "" : type + ":" + id;
    }

    @Override
    public boolean equals(@Nullable Object other) {
        return other instanceof MemberUploadScope scope && scope.type.equals(type) && scope.id == id;
    }

    @Override
    public int hashCode() {
        return 31 * type.hashCode() + Long.hashCode(id);
    }

    @Override
    public String toString() {
        return "MemberUploadScope[" + (isOwn() ? "own" : value()) + "]";
    }
}
