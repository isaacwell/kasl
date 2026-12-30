package dev.isaacwell.kasl.forms;

import dev.isaacwell.kasl.core.InvalidInputException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Locale;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * 접수 처리기({@link PublicFormHandler})가 받는 접수 하나. 값은 폼 정의의 검사를 통과한 것이다. 폼에 없는 항목의 이름이나 종류가 다른 메소드로 읽으면
 * {@link IllegalArgumentException}이 나와 항목 이름을 잘못 적은 것이 첫 실행에서 드러난다.
 */
public final class PublicFormSubmission {

    private final PublicForm form;

    private final long id;

    private final Locale locale;

    private final Instant receivedAt;

    private final Map<String, Object> values;

    /**
     * 코어가 만든다. 사이트는 처리기의 테스트에서만 직접 만든다.
     *
     * @param form
     *            폼 정의
     * @param id
     *            접수 번호
     * @param locale
     *            제출한 화면의 언어
     * @param receivedAt
     *            받은 시각
     * @param values
     *            항목 이름과 값. 예/아니요는 {@link Boolean}, 나머지는 글이고, 비운 선택 항목은 없다
     */
    public PublicFormSubmission(PublicForm form, long id, Locale locale, Instant receivedAt,
            Map<String, Object> values) {
        this.form = form;
        this.id = id;
        this.locale = locale;
        this.receivedAt = receivedAt;
        this.values = Map.copyOf(values);
    }

    /**
     * 접수 번호. 사이트의 테이블에는 값을 복사하지 않고 이 번호를 저장한다. 관리자의 접수 상세 주소({@code /forms/<폼 이름>/<접수 번호>})에도 쓰인다.
     */
    public long id() {
        return id;
    }

    /** 폼 이름. */
    public String form() {
        return form.key();
    }

    /** 제출한 화면의 언어. */
    public Locale locale() {
        return locale;
    }

    /** 받은 시각. */
    public Instant receivedAt() {
        return receivedAt;
    }

    /**
     * 글·이메일·전화번호·선택 항목의 값. 선택 항목은 선택지의 저장하는 값이다. 방문자가 비운 항목이면 빈 글이다.
     */
    public String value(String name) {
        FormFieldType type = type(name);
        if (type == FormFieldType.CHECKBOX || type == FormFieldType.DATE || type == FormFieldType.NUMBER) {
            throw wrongType(name);
        }
        return values.get(name) instanceof String text ? text : "";
    }

    /**
     * 날짜 항목의 값. 방문자가 비운 항목이면 {@code null}.
     */
    public @Nullable LocalDate date(String name) {
        if (type(name) != FormFieldType.DATE) {
            throw wrongType(name);
        }
        return values.get(name) instanceof String text ? LocalDate.parse(text) : null;
    }

    /**
     * 수 항목의 값. 방문자가 비운 항목이면 {@code null}.
     */
    public @Nullable Long number(String name) {
        if (type(name) != FormFieldType.NUMBER) {
            throw wrongType(name);
        }
        return values.get(name) instanceof String text ? Long.valueOf(text) : null;
    }

    /**
     * 예/아니요 항목에 체크했는지.
     */
    public boolean checked(String name) {
        if (type(name) != FormFieldType.CHECKBOX) {
            throw wrongType(name);
        }
        return Boolean.TRUE.equals(values.get(name));
    }

    /**
     * 이 접수를 거절하는 예외를 만든다. 처리기가 던지면 접수는 저장되지 않고, 화면이 그 항목 옆에 문구를 보이며 입력한 값은 그대로 둔다.
     *
     * <pre>
     * throw submission.rejected("people", "site.seminar.error.full", left);
     * </pre>
     *
     * @param name
     *            고칠 항목의 이름
     * @param messageKey
     *            방문자가 어떻게 고칠지 알리는 문구의 메시지 키
     * @param arguments
     *            문구에 넣을 값
     */
    public InvalidInputException rejected(String name, String messageKey, Object... arguments) {
        type(name);
        return InvalidInputException.of("values." + name, messageKey, arguments);
    }

    private FormFieldType type(String name) {
        return form.fields()
                .stream()
                .filter(field -> field.name()
                        .equals(name))
                .map(FormField::type)
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("폼 " + form.key() + "에 없는 항목입니다: " + name));
    }

    private IllegalArgumentException wrongType(String name) {
        return new IllegalArgumentException(
                "항목의 종류와 읽는 메소드가 맞지 않습니다. 날짜는 date, 수는 number, 예/아니요는 checked, 나머지는 value로 읽으세요: "
                        + form.key() + "." + name);
    }
}
