package dev.isaacwell.kasl.mail;

import jakarta.mail.internet.AddressException;
import jakarta.mail.internet.InternetAddress;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * 사람이 넣은 이메일 주소의 검사와 정규화를 한 곳에 둔다.
 *
 * <p>
 * 받는 사람 <b>하나의 addr-spec</b>({@code 로컬@도메인})만 받는다. 표시 이름({@code 이름 <주소>}), 주석({@code (…)}), 꺾쇠, 쉼표(여러 사람), 그룹
 * 문법({@code 이름:주소;}), 따옴표 로컬 부분, 주소 리터럴({@code [127.0.0.1]}), 제어 문자와 공백은 받지 않는다. 메일 라이브러리는 이런 값을 풀어 다른 주소로 보내므로, 입력한
 * 글자와 실제 받는 사람이 달라져 "주소마다의 한도"나 "주소의 고유성"을 우회할 수 있기 때문이다. 정규식을 통과한 값도 {@code InternetAddress(값, true)}로 풀어 표시 이름이 없고
 * 주소가 입력과 같을 때만 받는다.
 *
 * <p>
 * 정규화는 앞뒤 공백을 떼고 <b>도메인만</b> 소문자로 바꾼다. 로컬 부분은 표준상 대소문자를 가릴 수 있어 그대로 둔다. {@code +태그}와 Gmail의 점도 실제로 다른 주소이므로 건드리지 않는다.
 * 회원처럼 주소 전체를 소문자로 비교하는 기능은 이 결과를 다시 소문자로 바꿔 쓴다. ASCII 주소만 받는다(국제화 도메인은 퓨니코드로 적는다).
 */
public final class EmailAddresses {

    /** 주소의 최대 길이(RFC 5321의 경로 한도에서 꺾쇠 둘을 뺀 값). */
    public static final int MAX_LENGTH = 254;

    private static final int MAX_LOCAL_LENGTH = 64;

    private static final String ATOM = "[A-Za-z0-9!#$%&'*+/=?^_`{|}~-]+";

    private static final String LABEL = "[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?";

    private static final Pattern ADDR_SPEC = Pattern
            .compile(ATOM + "(?:\\." + ATOM + ")*@" + LABEL + "(?:\\." + LABEL + ")+");

    private EmailAddresses() {
    }

    /**
     * 사람이 넣은 주소를 다듬는다: 앞뒤 공백을 떼고 받는 사람 하나의 주소인지 보고 도메인을 소문자로 바꾼다.
     *
     * @param raw
     *            입력값
     * @return 다듬은 주소. 받을 수 없는 값이면 빈 값
     */
    public static Optional<String> normalize(@Nullable String raw) {
        if (raw == null) {
            return Optional.empty();
        }
        String stripped = raw.strip();
        if (!isAddrSpec(stripped)) {
            return Optional.empty();
        }
        int at = stripped.lastIndexOf('@');
        return Optional.of(stripped.substring(0, at + 1) + stripped.substring(at + 1)
                .toLowerCase(Locale.ROOT));
    }

    /**
     * 값이 그대로 받는 사람 하나의 주소인지(다듬지 않는다). 메일을 보내기 직전의 마지막 확인에 쓴다.
     */
    public static boolean isAddrSpec(String address) {
        if (address.length() > MAX_LENGTH || !ADDR_SPEC.matcher(address)
                .matches() || address.indexOf('@') > MAX_LOCAL_LENGTH) {
            return false;
        }
        try {
            InternetAddress parsed = new InternetAddress(address, true);
            return parsed.getPersonal() == null && address.equals(parsed.getAddress());
        } catch (AddressException e) {
            return false;
        }
    }
}
