package dev.isaacwell.kasl.mail;

import dev.isaacwell.kasl.core.ModuleApi;
import dev.isaacwell.kasl.core.internal.Sha256;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * 받는 사람이 보게 될 메일의 미리보기. 실제로 보내는 메일을 만드는 코드의 결과({@link MailMessage})에서만 만든다. 본문은 일반 텍스트이고, HTML 본문도 같은 문단이다.
 *
 * @param from
 *            발신 주소. 메일이 아닌 글(홈페이지 게시문)이면 {@code null}
 * @param subject
 *            제목
 * @param text
 *            본문 전체
 * @param hash
 *            제목과 본문의 SHA-256. 보내는 요청에 담아, 확인한 글과 보내는 글이 같은지 서버가 대조한다
 */
@ModuleApi
public record MailPreview(@Nullable String from, String subject, String text, String hash) {

    /** 실제로 보낼 메일의 미리보기. */
    public static MailPreview of(MailMessage message, String from) {
        return of(from, message.subject(), message.text());
    }

    /** 제목과 본문의 미리보기. */
    public static MailPreview of(@Nullable String from, String subject, String text) {
        return new MailPreview(from, subject, text, Sha256.hex(subject + "\n" + text));
    }

    /** 언어가 여럿인 메일을 한꺼번에 확인한 해시: 언어 순서로 이은 해시의 SHA-256. */
    public static String combinedHash(List<MailPreview> previews) {
        return Sha256.hex(String.join("\n", previews.stream()
                .map(MailPreview::hash)
                .toList()));
    }
}
