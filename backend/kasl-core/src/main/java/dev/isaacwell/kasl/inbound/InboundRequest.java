package dev.isaacwell.kasl.inbound;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.json.JsonMapper;

/**
 * 외부 서버가 보낸, 아직 확인하지 않은 요청. {@link InboundVerifier}만 받는다.
 */
public final class InboundRequest {

    private final String path;

    private final Map<String, List<String>> headers;

    private final InboundPayload payload;

    private InboundRequest(String path, Map<String, List<String>> headers, InboundPayload payload) {
        this.path = path;
        Map<String, List<String>> copy = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        headers.forEach((name, values) -> copy.put(name, List.copyOf(values)));
        this.headers = copy;
        this.payload = payload;
    }

    /**
     * 요청을 만든다. 코어와 {@link InboundVerifier}의 단위 테스트가 사용한다.
     *
     * @param path
     *            경로
     * @param headers
     *            헤더
     * @param body
     *            본문의 원문
     * @param json
     *            JSON을 읽는 도구
     */
    public static InboundRequest of(String path, Map<String, List<String>> headers, byte[] body, JsonMapper json) {
        return new InboundRequest(path, headers, new InboundPayload(body, json, null));
    }

    /** 요청 경로. */
    public String path() {
        return path;
    }

    /**
     * 헤더 하나에 여러 값이 있을 때 구분자로 나눈 값. 앞뒤의 공백은 제외한다. 비밀 값을 교체하는 동안 업체가 두 서명을 함께 보내는 규격에
     * 사용한다({@link HmacSignature#matchesAnyHex}). 헤더가 없거나 같은 이름이 둘 이상이면 빈 목록이다.
     *
     * @param name
     *            헤더의 이름
     * @param separator
     *            값 사이의 글(예: {@code ","})
     */
    public List<String> headerValues(String name, String separator) {
        String value = header(name);
        if (value == null) {
            return List.of();
        }
        return Pattern.compile(separator, Pattern.LITERAL)
                .splitAsStream(value)
                .map(String::strip)
                .filter(part -> !part.isEmpty())
                .toList();
    }

    /**
     * 헤더의 값. 이름의 대소문자는 구분하지 않는다. 없거나 <b>같은 이름이 둘 이상이면</b> {@code null}이다: 어느 값을 믿을지 정할 수 없기 때문이다.
     */
    public @Nullable String header(String name) {
        List<String> values = headers.get(name);
        return values == null || values.size() != 1 ? null : values.getFirst();
    }

    /** 본문의 원문. 서명은 이 값으로 확인한다. */
    public byte[] body() {
        return payload.bytes();
    }

    /** 본문을 UTF-8 글로 읽은 값. */
    public String bodyText() {
        return payload.text();
    }

    /**
     * 본문의 JSON을 읽는다. 모르는 항목은 무시한다. 형식이 다르면 예외가 발생하고 요청은 거부된다.
     */
    public <T> T json(Class<T> type) {
        return payload.json(type);
    }

    /**
     * 폼 형식({@code application/x-www-form-urlencoded}) 본문의 값. 없거나 같은 이름이 둘 이상이면 {@code null}이다.
     */
    public @Nullable String formValue(String name) {
        return payload.formValue(name);
    }

    /**
     * 업체가 이벤트 번호를 제공하지 않을 때 대신 사용할 번호: 본문과 {@code signedParts}의 SHA-256.
     *
     * <p>
     * 본문만으로 만들면 내용이 같은 다른 이벤트를 중복으로 보고 처리하지 않는다. 서명 시각을 함께 넣으면 그런 이벤트는 구분되지만, 업체가 다시 보낼 때 시각을 새로 정하면 같은 이벤트를 두 번 처리한다.
     * 업체의 재전송 방식을 확인해 정하고, 처리 메소드는 두 번 실행되어도 결과가 같게 구현한다.
     *
     * @param signedParts
     *            본문과 함께 번호를 정할 값(예: 서명 시각)
     */
    public String contentId(@Nullable String... signedParts) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            for (String part : signedParts) {
                byte[] bytes = (part == null ? "" : part).getBytes(StandardCharsets.UTF_8);
                // 길이를 함께 넣어 값의 경계가 다른 요청이 같은 번호가 되지 않게 한다
                digest.update(ByteBuffer.allocate(Integer.BYTES)
                        .putInt(bytes.length)
                        .array());
                digest.update(bytes);
            }
            return "sha256:" + HexFormat.of()
                    .formatHex(digest.digest(payload.bytes()));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256을 사용할 수 없습니다", e);
        }
    }

    /** 헤더와 본문은 적지 않는다. */
    @Override
    public String toString() {
        return String.format(Locale.ROOT, "InboundRequest[path=%s, body=%d bytes]", path, payload.bytes().length);
    }
}
