package dev.isaacwell.kasl.audit.internal;

import dev.isaacwell.kasl.audit.AuditActionType;
import dev.isaacwell.kasl.i18n.KaslLocales;
import org.springframework.context.MessageSource;

/**
 * 감사 기록의 작업 코드를 관리자가 읽는 이름으로 바꾸는 한 곳. 감사 로그 화면, 대시보드의 최근 활동, 점검 기록 내보내기, 소명 요청이 모두 이것을 쓴다.
 *
 * <p>
 * DB에는 코드만 남으므로 {@link AuditActionType#messageKey()}를 거꾸로 찾을 수 없다. 그래서 정해 둔 두 접두어만 본다: 코어·모듈의 작업은
 * {@code kasl.audit.action.<코드>}, 사이트 기능의 작업은 {@code site.audit.action.<코드>}({@code docs/recipes/README.md}). 사이트가
 * {@code messageKey()}에서 다른 접두어를 쓰면 그 작업은 코드 그대로 보인다.
 */
public final class AuditActionLabels {

    private static final String CORE_PREFIX = "kasl.audit.action.";

    private static final String SITE_PREFIX = "site.audit.action.";

    private AuditActionLabels() {
    }

    /**
     * 작업의 이름. 두 접두어 모두에 문구가 없으면 코드 그대로.
     *
     * @param messages
     *            문구
     * @param action
     *            DB에 남은 작업 코드
     */
    public static String label(MessageSource messages, String action) {
        String found = messages.getMessage(CORE_PREFIX + action, null, null, KaslLocales.ADMIN_LOCALE);
        if (found == null) {
            found = messages.getMessage(SITE_PREFIX + action, null, null, KaslLocales.ADMIN_LOCALE);
        }
        return found == null ? action : found;
    }
}
