package dev.isaacwell.kasl.commerce.internal.subscription;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;

/**
 * 구매자가 금액 변경에 동의하는 화면의 문구. 서버가 문구와 해시를 내려 주고, 응답이 같은 해시를 보냈는지 대조한다.
 *
 * @param messageKey
 *            문구의 키
 * @param text
 *            문구
 * @param hash
 *            언어, 키, 문구의 해시
 */
record ConsentText(String messageKey, String text, String hash) {

    static ConsentText of(Locale locale, String messageKey, String text) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest((locale.toLanguageTag() + "\n" + messageKey + "\n" + text).getBytes(
                            StandardCharsets.UTF_8));
            return new ConsentText(messageKey, text, HexFormat.of()
                    .formatHex(digest));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256을 사용할 수 없습니다", e);
        }
    }
}
