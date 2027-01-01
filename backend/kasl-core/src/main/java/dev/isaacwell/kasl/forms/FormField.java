package dev.isaacwell.kasl.forms;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * 폼의 항목 하나.
 *
 * @param name
 *            항목 이름. 제출 값의 키다(영문 소문자로 시작하고 영문·숫자만, 예: {@code name}, {@code phone})
 * @param type
 *            종류
 * @param labelKey
 *            레이블의 메시지 키
 * @param required
 *            필수 항목인지
 * @param personalData
 *            개인정보 항목인지. 하나라도 있으면 그 폼은 "개인정보 처리" 메뉴가 되고 동의·보관·파기 규칙이 걸린다
 * @param maxLength
 *            글자 수 상한
 * @param options
 *            {@link FormFieldType#SELECT}의 선택지
 * @param listColumn
 *            관리자의 접수 목록에 이 항목의 값을 보이는지({@link #asListColumn()}). 한 줄 글·선택·예/아니요·날짜·수 항목만 되고, 개인정보 항목·이메일·전화번호·여러 줄 글에
 *            켜면 앱이 시작하지 않는다(안전성 확보조치 기준 제12조 ①의 출력 항목 최소화)
 * @param helpKey
 *            레이블 아래에 보일 도움말의 메시지 키({@link #withHelp(String)}). 없으면 {@code null}
 * @param min
 *            날짜·수 항목이 받는 가장 이른 날짜나 작은 수({@link #withMin(LocalDate)}, {@link #withMin(long)}). 제출 값과 같은 모양의 글이고 정하지 않았으면
 *            {@code null}
 * @param max
 *            날짜·수 항목이 받는 가장 늦은 날짜나 큰 수. 정하지 않았으면 {@code null}
 */
public record FormField(String name, FormFieldType type, String labelKey, boolean required, boolean personalData,
        int maxLength, List<FormOption> options, boolean listColumn, @Nullable String helpKey, @Nullable String min,
        @Nullable String max) {

    /** 한 줄 항목의 기본 글자 수 상한. */
    public static final int DEFAULT_MAX_LENGTH = 200;

    /** 여러 줄 항목의 기본 글자 수 상한. */
    public static final int DEFAULT_MULTILINE_MAX_LENGTH = 2000;

    /** 날짜 값의 글자 수. */
    private static final int DATE_LENGTH = 10;

    /** 수 값의 글자 수 상한: 숫자 15자리와 빼기 기호. 화면(JavaScript)이 어긋나지 않게 다루는 정수가 15자리까지다. */
    private static final int NUMBER_LENGTH = 16;

    /** 수 항목의 범위로 정할 수 있는 가장 큰 수. */
    private static final long NUMBER_LIMIT = 999_999_999_999_999L;

    private static final Pattern NAME = Pattern.compile("[a-z][a-zA-Z0-9]{0,39}");

    /**
     * 값을 검증한다.
     */
    public FormField {
        if (!NAME.matcher(name)
                .matches()) {
            throw new IllegalArgumentException("폼 항목의 이름은 영문 소문자로 시작하고 영문·숫자만 사용할 수 있습니다: " + name);
        }
        if (maxLength < 1 || maxLength > 10_000) {
            throw new IllegalArgumentException("폼 항목의 글자 수 상한이 맞지 않습니다: " + name);
        }
        options = List.copyOf(options);
        if (type == FormFieldType.SELECT && options.isEmpty()) {
            throw new IllegalArgumentException("선택 항목에는 선택지가 있어야 합니다: " + name);
        }
        if (helpKey != null && helpKey.isBlank()) {
            throw new IllegalArgumentException("폼 항목의 도움말 메시지 키가 비어 있습니다: " + name);
        }
        if (listColumn && (personalData || type == FormFieldType.EMAIL || type == FormFieldType.PHONE
                || type == FormFieldType.MULTILINE)) {
            // 목록은 접수를 가려 처리 순서를 정하는 화면이라 그 용도에 필요한 항목만 싣는다 (안전성 확보조치 기준 제12조 ①)
            throw new IllegalArgumentException(
                    "접수 목록에 표시할 항목(asListColumn)으로 개인정보 항목·이메일·전화번호·여러 줄 글은 지정할 수 없습니다: " + name);
        }
        checkRange(name, type, maxLength, min, max);
    }

    /**
     * 범위가 없는 항목을 만든다.
     */
    public FormField(String name, FormFieldType type, String labelKey, boolean required, boolean personalData,
            int maxLength, List<FormOption> options, boolean listColumn, @Nullable String helpKey) {
        this(name, type, labelKey, required, personalData, maxLength, options, listColumn, helpKey, null, null);
    }

    private static void checkRange(String name, FormFieldType type, int maxLength, @Nullable String min,
            @Nullable String max) {
        if (type != FormFieldType.DATE && type != FormFieldType.NUMBER) {
            if (min != null || max != null) {
                throw new IllegalArgumentException("범위(withMin, withMax)는 날짜 항목과 수 항목에만 정할 수 있습니다: " + name);
            }
            return;
        }
        if (maxLength != (type == FormFieldType.DATE ? DATE_LENGTH : NUMBER_LENGTH)) {
            throw new IllegalArgumentException(
                    "날짜 항목과 수 항목에는 글자 수 상한(withMaxLength)을 정할 수 없습니다. 범위(withMin, withMax)로 정하세요: " + name);
        }
        boolean empty;
        try {
            if (type == FormFieldType.DATE) {
                LocalDate from = min == null ? LocalDate.MIN : LocalDate.parse(min);
                LocalDate to = max == null ? LocalDate.MAX : LocalDate.parse(max);
                empty = to.isBefore(from);
            } else {
                long from = min == null ? 0 : Long.parseLong(min);
                long to = max == null ? NUMBER_LIMIT : Long.parseLong(max);
                if (Math.min(from, to) < -NUMBER_LIMIT || Math.max(from, to) > NUMBER_LIMIT) {
                    throw new IllegalArgumentException("수 항목의 범위는 15자리까지 정할 수 있습니다: " + name);
                }
                empty = to < from;
            }
        } catch (DateTimeParseException | NumberFormatException e) {
            throw new IllegalArgumentException("날짜·수 항목의 범위가 항목의 종류와 맞지 않습니다: " + name, e);
        }
        if (empty) {
            throw new IllegalArgumentException(
                    "날짜·수 항목의 범위에 받을 수 있는 값이 없습니다. 음수를 받는 수 항목은 가장 작은 수(withMin)를 음수로 정하세요: " + name);
        }
    }

    /**
     * 선택지 하나.
     *
     * @param value
     *            저장하는 값
     * @param labelKey
     *            보이는 글의 메시지 키
     */
    public record FormOption(String value, String labelKey) {
    }

    /** 한 줄 글 항목. */
    public static FormField text(String name, String labelKey) {
        return new FormField(name, FormFieldType.TEXT, labelKey, false, false, DEFAULT_MAX_LENGTH, List.of(), false,
                null);
    }

    /** 여러 줄 글 항목. */
    public static FormField multiline(String name, String labelKey) {
        return new FormField(name, FormFieldType.MULTILINE, labelKey, false, false, DEFAULT_MULTILINE_MAX_LENGTH,
                List.of(), false, null);
    }

    /** 이메일 항목. 개인정보로 표시된다. */
    public static FormField email(String name, String labelKey) {
        return new FormField(name, FormFieldType.EMAIL, labelKey, false, true, DEFAULT_MAX_LENGTH, List.of(), false,
                null);
    }

    /** 전화번호 항목. 개인정보로 표시된다. */
    public static FormField phone(String name, String labelKey) {
        return new FormField(name, FormFieldType.PHONE, labelKey, false, true, 30, List.of(), false, null);
    }

    /** 선택 항목. */
    public static FormField select(String name, String labelKey, List<FormOption> options) {
        return new FormField(name, FormFieldType.SELECT, labelKey, false, false, DEFAULT_MAX_LENGTH, options, false,
                null);
    }

    /** 예/아니요 항목. */
    public static FormField checkbox(String name, String labelKey) {
        return new FormField(name, FormFieldType.CHECKBOX, labelKey, false, false, DEFAULT_MAX_LENGTH, List.of(),
                false, null);
    }

    /**
     * 날짜 항목. 화면은 브라우저의 날짜 입력란으로 그리고, 달력에 있는 날짜만 받는다. 입사일이나 기념일처럼 그 사람에 관한 날짜면 {@link #asPersonalData()}를 붙인다.
     */
    public static FormField date(String name, String labelKey) {
        return new FormField(name, FormFieldType.DATE, labelKey, false, false, DATE_LENGTH, List.of(), false, null);
    }

    /**
     * 수 항목(인원, 수량, 금액). 정수만, 15자리까지 받는다. {@link #withMin(long)}을 음수로 정하지 않으면 음수는 받지 않는다. 앞의 0을 지우고 저장하므로 전화번호·회원 번호처럼
     * 셈하지 않는 번호에는 {@link #text}를 쓴다.
     */
    public static FormField number(String name, String labelKey) {
        return new FormField(name, FormFieldType.NUMBER, labelKey, false, false, NUMBER_LENGTH, List.of(), false,
                null);
    }

    /** 필수 항목으로 만든다. */
    public FormField asRequired() {
        return new FormField(name, type, labelKey, true, personalData, maxLength, options, listColumn, helpKey, min,
                max);
    }

    /** 개인정보 항목으로 표시한다(이름, 주소처럼 종류만으로는 알 수 없는 항목). */
    public FormField asPersonalData() {
        return new FormField(name, type, labelKey, required, true, maxLength, options, listColumn, helpKey, min,
                max);
    }

    /** 글자 수 상한을 정한다. */
    public FormField withMaxLength(int newMaxLength) {
        return new FormField(name, type, labelKey, required, personalData, newMaxLength, options, listColumn, helpKey,
                min,
                max);
    }

    /**
     * 관리자의 접수 목록에 이 항목의 값을 보인다. 목록은 접수를 가려 처리 순서를 정하는 화면이라 그 용도에 필요한 항목(문의 제목, 문의 종류)만 고른다. 폼 하나에
     * {@value PublicForm#MAX_LIST_COLUMNS}개까지다.
     *
     * <ul>
     * <li>개인정보 항목({@link #asPersonalData()})·이메일·전화번호·여러 줄 글은 지정할 수 없다(앱이 시작하지 않는다)
     * <li>한 줄 글의 값은 서버가 목록을 낼 때마다 개인정보 패턴(주민등록번호, 전화번호, 이메일 등)을 검사해 걸리면 그 행의 값을 가린다. 관리자도 접수마다 목록에서 가릴 수 있다
     * <li>선택 항목은 선택지의 글, 예/아니요 항목은 예·아니요로, 날짜와 수는 읽는 표기로 보인다
     * <li>수 항목의 값도 개인정보 패턴을 검사해 걸리면 가린다
     * </ul>
     */
    public FormField asListColumn() {
        return new FormField(name, type, labelKey, required, personalData, maxLength, options, true, helpKey, min, max);
    }

    /**
     * 레이블 아래, 입력란 위에 보일 도움말을 붙인다(예: 제목에 개인정보를 적지 말라는 안내). 문구는 메시지 키로 둔다. 기본 언어의 사전에 그 키가 없으면 앱이 시작하지 않는다.
     *
     * @param newHelpKey
     *            도움말의 메시지 키
     */
    public FormField withHelp(String newHelpKey) {
        return new FormField(name, type, labelKey, required, personalData, maxLength, options, listColumn,
                newHelpKey, min, max);
    }

    /**
     * 수 항목이 받는 가장 작은 수(그 수를 포함한다). 화면은 범위를 입력란 위에 안내한다.
     *
     * @throws IllegalArgumentException
     *             수 항목이 아니거나, 15자리를 넘거나, 받을 수 있는 수가 없을 때
     */
    public FormField withMin(long newMin) {
        return range(FormFieldType.NUMBER, Long.toString(newMin), max);
    }

    /**
     * 수 항목이 받는 가장 큰 수(그 수를 포함한다).
     *
     * @throws IllegalArgumentException
     *             수 항목이 아니거나, 15자리를 넘거나, 받을 수 있는 수가 없을 때
     */
    public FormField withMax(long newMax) {
        return range(FormFieldType.NUMBER, min, Long.toString(newMax));
    }

    /**
     * 날짜 항목이 받는 가장 이른 날짜(그 날을 포함한다). 폼 정의는 앱이 시작할 때 한 번 만들어지므로 {@code LocalDate.now()}를 주면 시작한 날에 멈춘다. "오늘부터"처럼 날마다
     * 달라지는 범위는 제출을 받을 때 검사한다.
     *
     * @throws IllegalArgumentException
     *             날짜 항목이 아니거나 받을 수 있는 날짜가 없을 때
     */
    public FormField withMin(LocalDate newMin) {
        return range(FormFieldType.DATE, newMin.toString(), max);
    }

    /**
     * 날짜 항목이 받는 가장 늦은 날짜(그 날을 포함한다).
     *
     * @throws IllegalArgumentException
     *             날짜 항목이 아니거나 받을 수 있는 날짜가 없을 때
     */
    public FormField withMax(LocalDate newMax) {
        return range(FormFieldType.DATE, min, newMax.toString());
    }

    private FormField range(FormFieldType expected, @Nullable String newMin, @Nullable String newMax) {
        if (type != expected) {
            throw new IllegalArgumentException("범위의 값이 항목의 종류와 맞지 않습니다. 날짜 항목에는 날짜를, 수 항목에는 수를 정하세요: " + name);
        }
        return new FormField(name, type, labelKey, required, personalData, maxLength, options, listColumn, helpKey,
                newMin, newMax);
    }
}
