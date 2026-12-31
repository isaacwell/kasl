package dev.isaacwell.kasl.policy.internal;

import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.policy.MemberNickname;
import dev.isaacwell.kasl.policy.PersonalDataProcessing;
import dev.isaacwell.kasl.policy.PolicyFact;
import dev.isaacwell.kasl.policy.PolicyFactProvider;
import dev.isaacwell.kasl.retention.RetentionSchedule;
import dev.isaacwell.kasl.retention.internal.RetentionPeriods;
import dev.isaacwell.kasl.settings.Settings;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;

/**
 * 사이트 기능의 개인정보 처리 선언({@link PersonalDataProcessing})을 처리방침의 사실로 낸다: {@code processing.<이름>.<부분>}.
 *
 * <p>
 * 문구의 키가 아니라 푼 글을 낸다: 개발자가 목적이나 보유 기간의 글만 고쳐도 시행 중인 버전에 "갱신 필요"가 뜬다.
 */
public final class SiteProcessingFacts implements PolicyFactProvider {

    /** 사실 이름의 앞부분. */
    public static final String PREFIX = "processing.";

    /** 기능의 이름. */
    public static final String NAME = ".name";

    /** 수집·이용의 근거({@code ProcessingBasis}의 코드). 이 사실이 있으면 선언이 있는 것이다. */
    static final String BASIS = ".basis";

    static final String LAW = ".law";

    /** 어떤 사람의 정보인지({@code ProcessingSubjects}의 코드). */
    static final String SUBJECTS = ".subjects";

    /** 정보주체에게 이메일을 보내면 {@code true}. */
    static final String EMAILS = ".emails";

    static final String PURPOSE = ".purpose";

    static final String ITEMS = ".items";

    static final String RETENTION = ".retention";

    /** 닉네임을 볼 수 있는 사람. 닉네임을 다른 사람에게 보이는 기능만 있다. */
    static final String NICKNAME_AUDIENCE = ".nickname-audience";

    /** 닉네임과 함께 보이는 정보. */
    static final String NICKNAME_SHOWN = ".nickname-shown";

    static final String CHILD_PURPOSE = ".child-purpose";

    static final String CHILD_ITEMS = ".child-items";

    static final String CHILD_RETENTION = ".child-retention";

    private final List<PersonalDataProcessing> declarations;

    private final MessageSource messages;

    private final @Nullable Settings settings;

    /**
     * @param declarations
     *            사이트가 등록한 선언
     * @param messages
     *            문구 사전
     * @param settings
     *            보관 기간을 설정으로 정한 선언이 읽는 설정 저장소. 그런 선언이 없으면 {@code null}이어도 된다
     */
    public SiteProcessingFacts(List<PersonalDataProcessing> declarations, MessageSource messages,
            @Nullable Settings settings) {
        this.declarations = List.copyOf(declarations);
        this.messages = messages;
        this.settings = settings;
    }

    @Override
    public List<PolicyFact> facts() {
        List<PolicyFact> facts = new ArrayList<>();
        for (PersonalDataProcessing declaration : declarations) {
            String prefix = PREFIX + declaration.key();
            facts.add(PolicyFact.of(prefix + BASIS, declaration.basis()
                    .code()));
            facts.add(PolicyFact.of(prefix + SUBJECTS, declaration.subjects()
                    .code()));
            facts.add(PolicyFact.of(prefix + EMAILS, Boolean.toString(declaration.emails())));
            add(facts, declaration, NAME, "name");
            add(facts, declaration, PURPOSE, "purpose");
            add(facts, declaration, ITEMS, "items");
            addRetention(facts, declaration, RETENTION, "retention", true);
            if (PersonalDataProcessingCheck.needsLaw(declaration)) {
                add(facts, declaration, LAW, "law");
            }
            if (declaration.nickname() == MemberNickname.SHOWN_TO_OTHERS) {
                add(facts, declaration, NICKNAME_AUDIENCE, "nickname.audience");
                add(facts, declaration, NICKNAME_SHOWN, "nickname.shown");
            }
            add(facts, declaration, CHILD_PURPOSE, "child.purpose");
            add(facts, declaration, CHILD_ITEMS, "child.items");
            // 쉬운 말에는 이유를 덧붙이지 않는다: 이유는 어른이 읽는 말이다
            addRetention(facts, declaration, CHILD_RETENTION, "child.retention", false);
        }
        return facts;
    }

    private void add(List<PolicyFact> facts, PersonalDataProcessing declaration, String part, String message) {
        String text = message(messages, declaration, message);
        if (text != null) {
            facts.add(PolicyFact.of(PREFIX + declaration.key() + part, text));
        }
    }

    /** 보유 기간. 연결한 기한 삭제 선언의 지금 기간을 자리 표시에 넣고 이유를 덧붙인다. */
    private void addRetention(List<PolicyFact> facts, PersonalDataProcessing declaration, String part, String message,
            boolean withReasons) {
        String text = message(messages, declaration, message);
        if (text == null) {
            return;
        }
        List<RetentionSchedule> schedules = declaration.schedules();
        PolicyTemplates periods = new PolicyTemplates(messages);
        Set<String> reasons = new LinkedHashSet<>();
        for (int i = 0; i < schedules.size(); i++) {
            text = text.replace("{" + i + "}",
                    periods.period(RetentionPeriods.current(schedules.get(i), settings).toString()));
            String reason = messages.getMessage(schedules.get(i)
                    .keep()
                    .reasonKey(), null, null, KaslLocales.ADMIN_LOCALE);
            if (reason != null && !reason.isBlank()) {
                reasons.add(reason.strip());
            }
        }
        if (withReasons && !reasons.isEmpty()) {
            text = messages.getMessage("kasl.policy.site-processing.retention-reason",
                    new Object[]{text, String.join(", ", reasons)}, KaslLocales.ADMIN_LOCALE);
        }
        facts.add(PolicyFact.of(PREFIX + declaration.key() + part, text));
    }

    /** 선언의 문구 하나(한국어). 없거나 비었으면 {@code null}. */
    static @Nullable String message(MessageSource messages, PersonalDataProcessing declaration, String name) {
        String text = messages.getMessage(declaration.messagePrefix() + "." + name, null, null,
                KaslLocales.ADMIN_LOCALE);
        return text == null || text.isBlank() ? null : text.strip();
    }
}
