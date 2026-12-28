package dev.isaacwell.kasl.audit.internal;

import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.i18n.TypeNames;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;

/**
 * 감사 기록에 남은 대상의 이름을 관리자가 읽는 글로 바꾸는 한 곳. 감사 로그 화면과 소명 요청이 쓴다.
 *
 * <p>
 * 보류처럼 다른 기록을 가리키는 작업은 이름 자리에 참조({@code member:2})를 남긴다. 기록은 봉인되어 고치지 않으므로 보일 때 "회원 2번"으로 바꾼다. 닉네임은 찾아 넣지 않는다: 감사 로그를
 * 여는 것만으로 보류 대상자의 개인정보를 열람하게 하지 않는다.
 */
public final class AuditTargetLabels {

    private static final Pattern REFERENCE = Pattern.compile("([a-z][a-z0-9-]*):(\\d+)");

    /** 정책 문서의 이름 자리에 남은 종류와 버전({@code TERMS v2}). */
    private static final Pattern POLICY_VERSION = Pattern.compile("([A-Z_]+)(?: v(\\d+))?");

    private static final Pattern NUMBER = Pattern.compile("\\d+");

    /** 번호 대신 이름표가 있는 코드를 남기는 대상 종류 → 이름표를 찾는 문구 키의 앞과 뒤. */
    private static final Map<String, CodeLabel> CODES = Map.of("setting", new CodeLabel("kasl.settings.key.",
            ".label"), "ai-task", new CodeLabel("kasl.ai.task.", ""), "host-job",
            new CodeLabel(
                    "kasl.host-job.label.", ""));

    private record CodeLabel(String prefix, String suffix) {
    }

    private AuditTargetLabels() {
    }

    /**
     * 대상의 보일 이름. 설정 이름·폼 이름·문서 종류 같은 내부 코드는 관리자가 아는 이름으로 바꾸고, 번호가 아닌 대상은 번호처럼 읽히지 않게 이름으로 준다.
     *
     * @param messages
     *            문구
     * @param typeNames
     *            종류의 이름
     * @param targetType
     *            기록에 남은 대상의 종류
     * @param targetId
     *            기록에 남은 대상의 번호나 코드
     * @param targetLabel
     *            기록에 남은 대상의 이름
     * @return 보일 이름. 번호로만 가리킬 대상이면 {@code null}
     */
    public static @Nullable String name(MessageSource messages, TypeNames typeNames, @Nullable String targetType,
            @Nullable String targetId, @Nullable String targetLabel) {
        if (targetLabel != null) {
            if ("form-submission".equals(targetType) && targetId != null) {
                // 이름 자리에 남은 것은 폼의 내부 이름이다. 종류 이름과 접수 번호로 충분하다
                return null;
            }
            if ("policy-document".equals(targetType)) {
                return policyDocument(messages, targetLabel);
            }
            return label(messages, typeNames, targetLabel);
        }
        if (targetId == null || NUMBER.matcher(targetId)
                .matches()) {
            return null;
        }
        CodeLabel code = targetType == null ? null : CODES.get(targetType);
        String found = code == null
                ? null
                : messages.getMessage(code.prefix() + targetId + code.suffix(), null, null, KaslLocales.ADMIN_LOCALE);
        return found == null ? targetId : found;
    }

    private static String policyDocument(MessageSource messages, String label) {
        Matcher version = POLICY_VERSION.matcher(label);
        if (!version.matches()) {
            return label;
        }
        String kind = messages.getMessage("kasl.audit.target.policy-document." + version.group(1), null, null,
                KaslLocales.ADMIN_LOCALE);
        if (kind == null) {
            return label;
        }
        return version.group(2) == null
                ? kind
                : messages.getMessage("kasl.audit.target.policy-document.version", new Object[]{kind, version.group(2)},
                        KaslLocales.ADMIN_LOCALE);
    }

    /**
     * 보일 이름. 참조가 아니거나 이름을 모르는 종류면 남은 글 그대로다.
     *
     * @param messages
     *            문구
     * @param typeNames
     *            종류의 이름
     * @param label
     *            기록에 남은 대상의 이름
     */
    private static String label(MessageSource messages, TypeNames typeNames, String label) {
        Matcher reference = REFERENCE.matcher(label);
        if (!reference.matches()) {
            return label;
        }
        String typeName = typeNames.find(reference.group(1));
        if (typeName == null) {
            return label;
        }
        return messages.getMessage("kasl.audit.target.reference", new Object[]{typeName, reference.group(2)},
                KaslLocales.ADMIN_LOCALE);
    }
}
