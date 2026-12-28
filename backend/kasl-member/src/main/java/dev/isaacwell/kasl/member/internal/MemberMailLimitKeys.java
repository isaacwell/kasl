package dev.isaacwell.kasl.member.internal;

import dev.isaacwell.kasl.security.KeyedHasher;
import dev.isaacwell.kasl.security.ServerKeys;

/**
 * 주소마다의 메일 한도의 키. 횟수 제한 표({@code kasl.rate_limit})와 한도 초기화의 감사 기록({@code addressKey})에 주소 대신 남는다.
 *
 * <p>
 * 키는 <b>정규화한 주소</b>({@link MemberAccounts#normalizeEmail})의 키 있는 해시다: 서버 키에서 {@value #PURPOSE}로 파생한 키의 HMAC-SHA256(16진수
 * 64자). 키 없는 SHA-256은 후보 주소를 넣어 보면 대조되어(감사 로그는 3년 남는다) 가명 처리가 되지 못한다. 마스터 키를 변경하면 이 키도 바뀌어 한도가 한 번 초기화될 뿐이다.
 */
public final class MemberMailLimitKeys {

    /** 키를 파생하는 용도 이름. */
    public static final String PURPOSE = "kasl.member.mail-limit.v1";

    private final KeyedHasher hasher;

    /**
     * @param serverKeys
     *            서버 키
     */
    public MemberMailLimitKeys(ServerKeys serverKeys) {
        this.hasher = new KeyedHasher(serverKeys, PURPOSE);
    }

    /**
     * 정규화한 주소의 한도 키.
     */
    public String of(String normalizedEmail) {
        return hasher.hash(normalizedEmail);
    }
}
