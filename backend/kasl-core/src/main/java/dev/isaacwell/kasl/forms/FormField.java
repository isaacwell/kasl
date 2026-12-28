package dev.isaacwell.kasl.forms;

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
 *            관리자의 접수 목록에 이 항목의 값을 보이는지({@link #asListColumn()}). 한 줄 글·선택·예/아니요 항목만 되고, 개인정보 항목·이메일·전화번호·여러 줄 글에 켜면 앱이
 *            시작하지 않는다(안전성 확보조치 기준 제12조 ①의 출력 항목 최소화)
 * @param helpKey
 *            레이블 아래에 보일 도움말의 메시지 키({@link #withHelp(String)}). 없으면 {@code null}
 */
public record FormField(String name, FormFieldType type, String labelKey, boolean required, boolean personalData,
        int maxLength, List<FormOption> options, boolean listColumn, @Nullable String helpKey) {

    /** 한 줄 항목의 기본 글자 수 상한. */
    public static final int DEFAULT_MAX_LENGTH = 200;

    /** 여러 줄 항목의 기본 글자 수 상한. */
    public static final int DEFAULT_MULTILINE_MAX_LENGTH = 2000;

    private static final Pattern NAME = Pattern.compile("[a-z][a-zA-Z0-9]{0,39}");

    /**
     * 값을 검증한다.
     */
    public FormField {
        if (!NAME.matcher(name)
                .matches()) {
            throw new IllegalArgumentException("폼 항목의 이름은 영문 소문자로 시작하고 영문·숫자만 쓸 수 있습니다: " + name);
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
                    "접수 목록에 보일 항목(asListColumn)으로 개인정보 항목·이메일·전화번호·여러 줄 글은 지정할 수 없습니다: " + name);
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

    /** 필수 항목으로 만든다. */
    public FormField asRequired() {
        return new FormField(name, type, labelKey, true, personalData, maxLength, options, listColumn, helpKey);
    }

    /** 개인정보 항목으로 표시한다(이름, 주소처럼 종류만으로는 알 수 없는 항목). */
    public FormField asPersonalData() {
        return new FormField(name, type, labelKey, required, true, maxLength, options, listColumn, helpKey);
    }

    /** 글자 수 상한을 정한다. */
    public FormField withMaxLength(int newMaxLength) {
        return new FormField(name, type, labelKey, required, personalData, newMaxLength, options, listColumn, helpKey);
    }

    /**
     * 관리자의 접수 목록에 이 항목의 값을 보인다. 목록은 접수를 가려 처리 순서를 정하는 화면이라 그 용도에 필요한 항목(문의 제목, 문의 종류)만 고른다. 폼 하나에
     * {@value PublicForm#MAX_LIST_COLUMNS}개까지다.
     *
     * <ul>
     * <li>개인정보 항목({@link #asPersonalData()})·이메일·전화번호·여러 줄 글은 지정할 수 없다(앱이 시작하지 않는다)
     * <li>한 줄 글의 값은 서버가 목록을 낼 때마다 개인정보 패턴(주민등록번호, 전화번호, 이메일 등)을 검사해 걸리면 그 행의 값을 가린다. 관리자도 접수마다 목록에서 가릴 수 있다
     * <li>선택 항목은 선택지의 글, 예/아니요 항목은 예·아니요로 보인다
     * </ul>
     */
    public FormField asListColumn() {
        return new FormField(name, type, labelKey, required, personalData, maxLength, options, true, helpKey);
    }

    /**
     * 레이블 아래, 입력란 위에 보일 도움말을 붙인다(예: 제목에 개인정보를 적지 말라는 안내). 문구는 메시지 키로 둔다. 기본 언어의 사전에 그 키가 없으면 앱이 시작하지 않는다.
     *
     * @param newHelpKey
     *            도움말의 메시지 키
     */
    public FormField withHelp(String newHelpKey) {
        return new FormField(name, type, labelKey, required, personalData, maxLength, options, listColumn,
                newHelpKey);
    }
}
