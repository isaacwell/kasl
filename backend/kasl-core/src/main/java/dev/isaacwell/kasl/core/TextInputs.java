package dev.isaacwell.kasl.core;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * 방문자가 보낸 글의 제어 문자 검사와, 꾸민 글자를 걷어 낸 비교.
 *
 * <p>
 * U+0000은 PostgreSQL의 {@code text}·{@code jsonb}에 넣을 수 없다. 걸러 내지 않으면 DB 오류(500)가 나고 그 값이 DB 오류 로그에 실린다. 코어는 JSON 본문의 모든
 * 글자 값에서 U+0000을 400으로 거부한다(Jackson의 글자 값 읽기). 쿼리 문자열, 폼 값, multipart의 필드·파일 이름도 요청의 앞단에서 400으로 거부한다. 그 밖의 제어 문자는 칸의
 * 종류에 따라 이 클래스로 본다: 한 줄 칸은 제어 문자를 받지 않고, 여러 줄 칸은 탭과 줄바꿈만 받는다.
 *
 * <p>
 * 방문자나 회원이 쓴 글을 받는 사이트의 API도 저장하기 전에 {@link #isSingleLine}과 {@link #isMultiline}으로 본다. 메일의 제목처럼 줄이 나뉘면 안 되는 곳에 줄바꿈이
 * 들어가거나, 로그와 화면에서 보이지 않는 글자가 섞이는 것을 막는다.
 */
public final class TextInputs {

    /** 정규화해 비교할 때 지우는 것: 보이지 않는 글자, 공백, 구두점·기호. */
    private static final Pattern MATCH_IGNORED = Pattern.compile("[\\p{Cf}\\p{Z}\\s\\p{P}\\p{S}]");

    private TextInputs() {
    }

    /**
     * 비교하기용 정규화(금지어, 쓸 수 없는 닉네임): NFKC, 소문자, 보이지 않는 글자·공백·구두점·기호 제거. 전각 글자, 폭 없는 글자, 띄어 쓴 글자도 같은 글로 본다. 저장하거나 보이는 값에는
     * 쓰지 않는다.
     */
    @ModuleApi
    public static String matchKey(String text) {
        String normalized = Normalizer.normalize(text, Normalizer.Form.NFKC)
                .toLowerCase(Locale.ROOT);
        return MATCH_IGNORED.matcher(normalized)
                .replaceAll("");
    }

    /**
     * U+0000이 있는지.
     */
    @ModuleApi
    public static boolean containsNul(String text) {
        return text.indexOf('\0') >= 0;
    }

    /**
     * 한 줄 칸에 받을 수 있는 글인지: 제어 문자(C0, DEL, C1)가 없다. 탭과 줄바꿈도 받지 않는다.
     */
    public static boolean isSingleLine(String text) {
        return text.chars()
                .noneMatch(Character::isISOControl);
    }

    /**
     * 여러 줄 칸에 받을 수 있는 글인지: 탭과 줄바꿈({@code \n}, {@code \r}) 밖의 제어 문자가 없다.
     */
    public static boolean isMultiline(String text) {
        return text.chars()
                .noneMatch(ch -> Character.isISOControl(ch) && ch != '\t' && ch != '\n' && ch != '\r');
    }
}
