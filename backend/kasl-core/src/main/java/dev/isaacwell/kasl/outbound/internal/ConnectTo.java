package dev.isaacwell.kasl.outbound.internal;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 연결할 주소를 바꾸는 규칙 하나. curl의 {@code --connect-to}와 같은 형식 {@code 원래호스트:원래포트:연결호스트:연결포트}로 적는다. 원래 호스트는 이름만 받는다(IPv6 주소는 쓰지
 * 않는다).
 *
 * @param host
 *            원래 호스트(소문자)
 * @param port
 *            원래 포트
 * @param connectHost
 *            실제로 연결할 호스트(권장 인프라에서는 아웃바운드 프록시의 주소)
 * @param connectPort
 *            실제로 연결할 포트
 */
public record ConnectTo(String host, int port, String connectHost, int connectPort) {

    private static final Pattern FORM = Pattern
            .compile(
                    "([A-Za-z0-9]([A-Za-z0-9_-]*[A-Za-z0-9])?(\\.[A-Za-z0-9_-]+)*):(\\d{1,5}):([A-Za-z0-9.-]+):(\\d{1,5})");

    /**
     * 값을 검사한다.
     */
    public ConnectTo {
        host = host.toLowerCase(Locale.ROOT);
        checkPort(port);
        checkPort(connectPort);
    }

    /**
     * {@code 원래호스트:원래포트:연결호스트:연결포트}를 읽는다.
     *
     * @throws IllegalArgumentException
     *             형식이 틀리면
     */
    public static ConnectTo parse(String value) {
        Matcher m = FORM.matcher(value.trim());
        if (!m.matches()) {
            throw new IllegalArgumentException(
                    "kasl.outbound.connect-to는 '원래호스트:원래포트:연결호스트:연결포트' 형식입니다: " + value);
        }
        return new ConnectTo(m.group(1), Integer.parseInt(m.group(4)), m.group(5), Integer.parseInt(m.group(6)));
    }

    /**
     * 이 규칙이 원래 주소에 맞는지. 호스트는 대소문자를 가리지 않는다.
     */
    public boolean matches(String targetHost, int targetPort) {
        return port == targetPort && host.equalsIgnoreCase(targetHost);
    }

    private static void checkPort(int value) {
        if (value < 1 || value > 65535) {
            throw new IllegalArgumentException("포트는 1~65535여야 합니다: " + value);
        }
    }
}
