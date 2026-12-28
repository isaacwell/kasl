package dev.isaacwell.kasl.html;

import com.fasterxml.jackson.annotation.JsonValue;

/**
 * 코어가 정화해 다시 지은 본문 출력본. 화면과 첫 HTML({@code PageBody})에 이스케이프 없이 그대로 넣어도 되는 HTML은 이 타입뿐이다.
 *
 * <p>
 * 사이트 코드는 이 타입의 값을 받아 응답 record와 {@code PageBody}에 넘기기만 하고 만들지 않는다. 값은 {@code HtmlBodies.render}·{@code renderPreview}와
 * 회원 모듈의 {@code MemberBodies.render}가 돌려준다. 사이트가 스스로 만든 HTML(외부 자료를 바꾼 것 등)도 {@code HtmlBodies.render}에 넘긴다: 그 HTML을 허용
 * 목록으로 정화해 이 타입으로 돌려준다.
 *
 * <p>
 * JSON으로는 문자열 하나다. 요청으로는 받지 못한다: 이 타입의 필드가 든 record를 요청 본문으로 쓰면 읽기에 실패한다. 저장하지도 않는다: 이미지 주소처럼 낼 때마다 달라지는 값이 들어 있다. 저장하는
 * 것은 {@code SavedBody}다.
 *
 * <p>
 * record가 아니다: record의 생성자는 record보다 좁게 둘 수 없어 누구나 문자열을 감쌀 수 있게 된다.
 */
public final class RenderedHtml {

    private static final RenderedHtml EMPTY = new RenderedHtml("");

    private final String value;

    private RenderedHtml(String value) {
        this.value = value;
    }

    /**
     * 이미 정화해 다시 지은 HTML을 출력본으로 표시한다. <b>여기서는 정화하지 않는다.</b> 코어의 출력 코드만 부른다: 다른 코어·모듈 코드와 사이트 코드가 부르면
     * {@code KaslArchitectureRules}의 구조 검사가 실패한다. 메서드 이름은 Jackson이 문자열을 읽는 데 스스로 고르는 이름({@code valueOf},
     * {@code fromString})이 아니어야 한다.
     *
     * @param html
     *            정화기를 거친 HTML이나 다른 출력본에서 만든 HTML. 더한 글자는 모두 이스케이프한 것
     */
    public static RenderedHtml ofSanitized(String html) {
        return html.isEmpty() ? EMPTY : new RenderedHtml(html);
    }

    /** 빈 출력본. */
    public static RenderedHtml empty() {
        return EMPTY;
    }

    /** HTML 글자. */
    @JsonValue
    public String value() {
        return value;
    }

    /** 내용이 없는지. */
    public boolean isEmpty() {
        return value.isEmpty();
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof RenderedHtml html && value.equals(html.value);
    }

    @Override
    public int hashCode() {
        return value.hashCode();
    }

    /** 본문이 로그에 남지 않게 길이만 낸다. HTML 글자는 {@link #value()}로 꺼낸다. */
    @Override
    public String toString() {
        return "RenderedHtml[" + value.length() + "]";
    }
}
