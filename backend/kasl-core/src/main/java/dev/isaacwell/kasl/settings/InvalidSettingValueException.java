package dev.isaacwell.kasl.settings;

import dev.isaacwell.kasl.compliance.ComplianceCheck;
import java.util.List;

/**
 * 받아들일 수 없는 설정 값을 저장하려 할 때 던진다.
 */
public class InvalidSettingValueException extends RuntimeException {

    /** 사유가 필요한 키인데 사유가 없다. */
    public static final String REASON_REQUIRED = "kasl.settings.error.reason-required";

    /** 법정 기준보다 느슨한 값이다. */
    public static final String COMPLIANCE = "kasl.settings.error.compliance";

    /** 언어를 줄 수 없는 키에 언어를 줬거나 그 반대다. */
    public static final String LOCALE = "kasl.settings.error.locale";

    /** 꼭 채워야 하는 값을 비우려 했다. */
    public static final String REQUIRED = "kasl.settings.error.required";

    private final String keyName;

    private final String messageKey;

    private final transient List<Object> arguments;

    private final transient List<ComplianceCheck> violations;

    /**
     * @param keyName
     *            설정 키 이름
     * @param messageKey
     *            사용자에게 보일 이유의 메시지 키
     * @param violations
     *            어긴 법정 기준. 없으면 빈 목록
     */
    public InvalidSettingValueException(String keyName, String messageKey, List<ComplianceCheck> violations) {
        this(keyName, new SettingProblem(messageKey, List.of()), violations);
    }

    /**
     * @param keyName
     *            설정 키 이름
     * @param problem
     *            사용자에게 보일 이유
     */
    public InvalidSettingValueException(String keyName, SettingProblem problem) {
        this(keyName, problem, List.of());
    }

    private InvalidSettingValueException(String keyName, SettingProblem problem, List<ComplianceCheck> violations) {
        super("설정 값을 저장할 수 없습니다: " + keyName + " (" + problem.messageKey() + ")" + describe(violations));
        this.keyName = keyName;
        this.messageKey = problem.messageKey();
        this.arguments = problem.arguments();
        this.violations = List.copyOf(violations);
    }

    /**
     * 거부된 설정 키의 이름. 여러 키를 한 번에 바꾸는 화면이 어느 칸의 오류인지 고를 때 쓴다.
     */
    public String keyName() {
        return keyName;
    }

    /**
     * 사용자에게 보일 이유의 메시지 키.
     */
    public String messageKey() {
        return messageKey;
    }

    /**
     * 메시지의 자리 값.
     */
    public List<Object> arguments() {
        return arguments;
    }

    /**
     * 어긴 법정 기준.
     */
    public List<ComplianceCheck> violations() {
        return violations;
    }

    private static String describe(List<ComplianceCheck> violations) {
        if (violations.isEmpty()) {
            return "";
        }
        StringBuilder text = new StringBuilder();
        for (ComplianceCheck check : violations) {
            text.append("; ")
                    .append(check.describe());
        }
        return text.toString();
    }
}
