package dev.isaacwell.kasl.mail;

import java.util.Arrays;

/**
 * 메일에 붙이는 파일 하나 (요청서·재개 요청서의 사본).
 *
 * <p>
 * 발송 대기({@link MailOutbox#enqueue(String, MailMessage, java.util.List)})에는 내용을 넣지 않는다: 암호화 보관({@code FileVault})의 번호만
 * 두고 보낼 때 풀어 붙인다. 개인정보가 든 서류가 발송 대기 테이블과 백업에 평문으로 남지 않게 하기 위해서다.
 */
public final class MailAttachment {

    private final String filename;

    private final String contentType;

    private final byte[] content;

    /**
     * @param filename
     *            받는 사람에게 보일 파일 이름
     * @param contentType
     *            형식
     * @param content
     *            내용(복사해 둔다)
     */
    public MailAttachment(String filename, String contentType, byte[] content) {
        this.filename = filename;
        this.contentType = contentType;
        this.content = content.clone();
    }

    /** 받는 사람에게 보일 파일 이름. */
    public String filename() {
        return filename;
    }

    /** 형식. */
    public String contentType() {
        return contentType;
    }

    /** 내용의 복사본. */
    public byte[] content() {
        return content.clone();
    }

    /** 크기(바이트). */
    public int size() {
        return content.length;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof MailAttachment that && filename.equals(that.filename) && contentType.equals(
                that.contentType) && Arrays.equals(content, that.content);
    }

    @Override
    public int hashCode() {
        return 31 * (31 * filename.hashCode() + contentType.hashCode()) + Arrays.hashCode(content);
    }

    /** 이름과 내용은 로그에 찍지 않는다. */
    @Override
    public String toString() {
        return "MailAttachment[filename=****, contentType=" + contentType + ", size=" + content.length + "]";
    }
}
