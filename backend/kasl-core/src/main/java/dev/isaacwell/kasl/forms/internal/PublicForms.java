package dev.isaacwell.kasl.forms.internal;

import dev.isaacwell.kasl.auth.AdminMenu;
import dev.isaacwell.kasl.auth.AdminMenuGroup;
import dev.isaacwell.kasl.auth.AdminMenuZone;
import dev.isaacwell.kasl.compliance.ComplianceCheck;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.forms.FormField;
import dev.isaacwell.kasl.forms.PublicForm;
import dev.isaacwell.kasl.security.PermissionAction;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;

/**
 * 등록된 공개 폼({@link PublicForm} 빈) 전부.
 */
public final class PublicForms {

    private final Map<String, PublicForm> byKey = new LinkedHashMap<>();

    /**
     * @param forms
     *            등록된 폼
     * @throws IllegalStateException
     *             같은 이름의 폼이 둘일 때
     */
    public PublicForms(List<PublicForm> forms) {
        for (PublicForm form : forms) {
            if (byKey.putIfAbsent(form.key(), form) != null) {
                throw new IllegalStateException("같은 이름의 공개 폼이 두 번 등록됐습니다: " + form.key());
            }
        }
    }

    /**
     * 폼 정의가 가리키는 메시지 키가 모두 기본 언어의 사전에 있는지 본다: 폼 이름, 수집·이용 목적, 국외 이전 안내, 다른 연락 방법, 항목의 레이블·도움말
     * ({@link FormField#withHelp(String)}), 선택지의 레이블. 빠진 키는 화면에 키 그대로 나가고(도움말은 개인정보를 적지 말라는 안내처럼 입력 전에 읽어야 하는 글이다) 개발자가
     * 놓치기 쉬우므로 시작을 막는다.
     *
     * @param messages
     *            문구 사전
     * @param defaultLocale
     *            사이트의 기본 언어
     * @throws IllegalStateException
     *             사전에 없는 키가 있을 때
     */
    public void requireMessages(MessageSource messages, Locale defaultLocale) {
        List<String> missing = new ArrayList<>();
        for (PublicForm form : byKey.values()) {
            check(messages, defaultLocale, form.key() + " 이름", form.labelKey(), missing);
            check(messages, defaultLocale, form.key() + " 목적(purpose)", form.purposeKey(), missing);
            check(messages, defaultLocale, form.key() + " 다른 연락 방법(alternativeContact)",
                    form.alternativeContactKey(), missing);
            for (FormField field : form.fields()) {
                String where = form.key() + "." + field.name();
                check(messages, defaultLocale, where + " 레이블", field.labelKey(), missing);
                check(messages, defaultLocale, where + " 도움말(withHelp)", field.helpKey(), missing);
                for (FormField.FormOption option : field.options()) {
                    check(messages, defaultLocale, where + " 선택지 " + option.value(), option.labelKey(), missing);
                }
            }
        }
        if (!missing.isEmpty()) {
            throw new IllegalStateException("공개 폼 정의의 메시지 키가 문구 사전에 없습니다. 사이트 사전(messages/site…)에 문구를 두세요: "
                    + String.join(", ", missing));
        }
    }

    private static void check(MessageSource messages, Locale locale, String where, @Nullable String key,
            List<String> missing) {
        if (key != null && messages.getMessage(key, null, null, locale) == null) {
            missing.add(where + " → " + key);
        }
    }

    /**
     * 등록된 폼 전부(등록한 순서).
     */
    public List<PublicForm> all() {
        return List.copyOf(byKey.values());
    }

    /**
     * 이름으로 찾는다.
     */
    public Optional<PublicForm> find(String key) {
        return Optional.ofNullable(byKey.get(key));
    }

    /**
     * 이름으로 찾는다.
     *
     * @throws NotFoundException
     *             등록하지 않은 폼일 때
     */
    public PublicForm require(String key) {
        return find(key).orElseThrow(NotFoundException::new);
    }

    /**
     * 폼마다의 관리자 메뉴. 개인정보를 받는 폼은 "개인정보 처리" 메뉴로 표시된다: 기본 역할 "콘텐츠 담당자"에 들어가지 않고 열람이 감사 로그에 남는다. 사이트가 정의한 폼이므로 "사이트 기능" 구역에
     * 둔다. 동작은 조회, 수정(처리 상태), 삭제(파기)다. 내려받기는 두지 않는다.
     */
    public List<AdminMenu> adminMenus() {
        List<AdminMenu> menus = new ArrayList<>();
        int order = 900;
        for (PublicForm form : byKey.values()) {
            menus.add(new AdminMenu(form.menu(), form.labelKey(), AdminMenuGroup.ENGAGEMENT,
                    EnumSet.of(PermissionAction.VIEW, PermissionAction.UPDATE, PermissionAction.DELETE),
                    form.collectsPersonalData(), AdminMenuZone.SITE, order++));
        }
        return menus;
    }

    /**
     * 권장 값 검사: "계약 체결 과정" 폼의 보유 기간이 {@link PublicForm#PRE_CONTRACT_RETENTION_RECOMMENDED}보다 길면 시작 로그와 점검 알림으로 경고한다.
     * 사이트가 정한 보유 기간은 그대로 쓴다.
     */
    public List<ComplianceCheck> complianceChecks() {
        return byKey.values()
                .stream()
                .filter(PublicForm::preContract)
                .map(form -> ComplianceCheck.atMost("form." + form.key() + ".retention",
                        "KASL 권장 값(법령에 일수 없음, 방향: R-PIPA 제15조 ① 4호 해설)", form.retention(),
                        PublicForm.PRE_CONTRACT_RETENTION_RECOMMENDED)
                        .recommended())
                .toList();
    }
}
