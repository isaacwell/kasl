package dev.isaacwell.kasl.tags;

import dev.isaacwell.kasl.core.InvalidInputException;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * 태그 이름의 정규화 규칙. 저장({@link Tags#set})과 공개 주소의 태그 찾기가 같은 규칙을 쓴다.
 *
 * <ol>
 * <li>유니코드 NFC로 맞춘다(같은 글자가 다른 바이트로 저장되지 않게).
 * <li>보이지 않는 서식 문자(폭 없는 공백, 방향 바꿈 문자 등)와 제어 문자를 지운다.
 * <li>공백 문자가 이어지면 빈칸 하나로 줄이고 앞뒤 공백을 지운다.
 * <li>앞에 붙은 {@code #}을 뗀다({@code #행사} → {@code 행사}).
 * <li>비었으면 버린다. {@value #MAX_LENGTH}자(코드 포인트)를 넘거나 {@value #FORBIDDEN} 중 하나가 들어 있으면 거부한다(주소의 한 구간에 들어가는 값이다).
 * </ol>
 * 비교하기는 대소문자를 가리지 않는다({@link #key}: 소문자, {@code Locale.ROOT}). 보이는 이름은 처음 쓴 모양을 따른다.
 */
final class TagNames {

    /** 태그 하나의 최대 길이(코드 포인트). */
    public static final int MAX_LENGTH = 30;

    /** 글 하나에 붙일 수 있는 태그 수. */
    public static final int MAX_TAGS = 10;

    /** 태그에 쓸 수 없는 글자(주소의 구간, 쿼리, 조각을 깨거나 목록 구분으로 읽히는 글자). */
    public static final String FORBIDDEN = "/\\?#%,";

    private TagNames() {
    }

    /**
     * 이름 하나를 정규화한다.
     *
     * @return 보이는 이름. 다듬은 결과가 비었으면 빈 값
     * @throws InvalidInputException
     *             너무 길거나 쓸 수 없는 글자가 있을 때(항목 {@code field})
     */
    public static Optional<String> normalize(@Nullable String raw, String field) {
        String name = clean(raw);
        if (name.isEmpty()) {
            return Optional.empty();
        }
        if (name.codePointCount(0, name.length()) > MAX_LENGTH) {
            throw InvalidInputException.of(field, "kasl.tags.error.too-long", MAX_LENGTH);
        }
        for (int index = 0; index < name.length(); index++) {
            if (FORBIDDEN.indexOf(name.charAt(index)) >= 0) {
                throw InvalidInputException.of(field, "kasl.tags.error.invalid-char");
            }
        }
        return Optional.of(name);
    }

    /**
     * 요청의 태그 목록을 정규화한다: 빈 이름은 버리고, 비교하는 값이 같은 이름은 처음 것만 남긴다(순서 유지).
     *
     * @param raw
     *            요청의 값. {@code null}이면 빈 목록이다
     * @param field
     *            오류를 붙일 요청 항목의 이름(예: {@code tags})
     * @throws InvalidInputException
     *             이름 하나가 규칙에 어긋나거나 {@value #MAX_TAGS}개를 넘을 때
     */
    public static List<String> normalizeAll(@Nullable List<String> raw, String field) {
        Map<String, String> byKey = new LinkedHashMap<>();
        if (raw != null) {
            for (String value : raw) {
                normalize(value, field).ifPresent(name -> byKey.putIfAbsent(key(name), name));
            }
        }
        if (byKey.size() > MAX_TAGS) {
            throw InvalidInputException.of(field, "kasl.tags.error.too-many", MAX_TAGS);
        }
        return new ArrayList<>(byKey.values());
    }

    /**
     * 비교하는 값: 정규화한 이름을 소문자로 바꾼 것. 저장된 {@code tag_key}와 같은 규칙이다.
     */
    public static String key(String name) {
        return name.toLowerCase(Locale.ROOT);
    }

    /**
     * 주소에서 받은 태그(공개 태그별 목록)를 비교하는 값으로 바꾼다. 규칙에 어긋나는 값이면 빈 값이다(그런 태그는 없다).
     */
    public static Optional<String> keyOf(@Nullable String raw) {
        try {
            return normalize(raw, "tag").map(TagNames::key);
        } catch (InvalidInputException e) {
            return Optional.empty();
        }
    }

    private static String clean(@Nullable String raw) {
        if (raw == null) {
            return "";
        }
        String text = Normalizer.normalize(raw, Normalizer.Form.NFC);
        StringBuilder cleaned = new StringBuilder(text.length());
        boolean space = false;
        for (int index = 0; index < text.length();) {
            int codePoint = text.codePointAt(index);
            index += Character.charCount(codePoint);
            int type = Character.getType(codePoint);
            if (Character.isWhitespace(codePoint) || Character.isSpaceChar(codePoint)) {
                space = true;
                continue;
            }
            if (type == Character.FORMAT || type == Character.CONTROL || type == Character.UNASSIGNED
                    || type == Character.PRIVATE_USE || type == Character.SURROGATE) {
                continue;
            }
            if (space && !cleaned.isEmpty()) {
                cleaned.append(' ');
            }
            space = false;
            cleaned.appendCodePoint(codePoint);
        }
        int start = 0;
        while (start < cleaned.length() && (cleaned.charAt(start) == '#' || cleaned.charAt(start) == ' ')) {
            start++;
        }
        return cleaned.substring(start);
    }
}
