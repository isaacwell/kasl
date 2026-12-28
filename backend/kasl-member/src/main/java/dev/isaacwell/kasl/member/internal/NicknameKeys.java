package dev.isaacwell.kasl.member.internal;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * 닉네임이 다른 회원의 것과 같은지 비교하는 키({@code kasl.member.nickname_key}). 저장하고 보이는 닉네임은 바꾸지 않는다.
 *
 * <p>
 * 전각·반각과 호환 글자, 대소문자, 띄어쓰기, 보이지 않는 글자만 다른 닉네임은 같은 닉네임으로 본다. 구두점·기호·숫자는 남긴다({@code kim_1}과 {@code kim1}은 다르다). 모양만 같은
 * 글자(라틴 a와 키릴 а)는 구분하지 못한다.
 */
final class NicknameKeys {

    /**
     * 지우는 글자: 서식 문자, 공백, 서식 문자로 분류되지 않지만 보이지 않는 것(한글 채움 문자, 결합 문자 연결자, 빈 점자, 모양 선택자).
     */
    private static final Pattern IGNORED = Pattern
            .compile("[\\p{Cf}\\p{Z}\\s\\u115F\\u1160\\u3164\\uFFA0\\u034F\\u2800\\uFE00-\\uFE0F]");

    private NicknameKeys() {
    }

    /**
     * 비교하는 키. 보이는 글자가 하나도 없으면 빈 문자열이다.
     */
    static String of(String nickname) {
        String visible = IGNORED.matcher(Normalizer.normalize(nickname, Normalizer.Form.NFKC))
                .replaceAll("")
                .toLowerCase(Locale.ROOT);
        // 사이에 끼어 있던 보이지 않는 글자를 지우면 나뉘어 있던 자모나 결합 문자가 이어질 수 있다
        return Normalizer.normalize(visible, Normalizer.Form.NFKC);
    }
}
