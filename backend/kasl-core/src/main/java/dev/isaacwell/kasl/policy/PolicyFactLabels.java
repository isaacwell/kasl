package dev.isaacwell.kasl.policy;

import dev.isaacwell.kasl.core.ModuleApi;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.policy.internal.PolicyTemplates;
import dev.isaacwell.kasl.policy.internal.SiteProcessingFacts;
import dev.isaacwell.kasl.privacy.ProvisionRecipients;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;

/**
 * 설정 요약의 사실({@link PolicyFact})을 관리자가 읽는 말로 바꾼다. "달라진 사이트 설정" 표와 시행할 때의 확인이 내부 이름과 값 대신 이 글을 보인다.
 *
 * <p>
 * 이름표는 사실을 내는 모듈이나 사이트의 문구 사전에 {@code kasl.policy.fact.<이름>}으로 둔다. 이름에 폼이나 기능의 이름, 행의 번호가 들어가는 사실은 {@code form.*},
 * {@code processing.*}, {@code third-party.recipient.*}, {@code wording.*} 틀을 쓴다. 값은 차례로 찾는다.
 *
 * <ol>
 * <li>{@code kasl.policy.fact.<이름>.value.<값>}: 정해진 값(예: {@code true}, {@code off})
 * <li>{@code kasl.policy.fact.<이름>.value}: {@code ;}로 나눈 값이 차례로 들어가는 틀(예: {@code {0}일})
 * <li>기간(ISO 8601), 공통 값({@code kasl.policy.fact.value.<값>}), 문구 키, 쉼표로 이은 목록
 * <li>어느 것도 아니면 값 그대로(운영 주체가 적은 글)
 * </ol>
 *
 * <p>
 * 이름표가 없는 사실은 사이트의 계약 테스트({@code SiteStartupTest})가 실패한다.
 */
@ModuleApi
public final class PolicyFactLabels {

    private static final String PREFIX = "kasl.policy.fact.";

    private static final String COMMON_VALUE = PREFIX + "value.";

    private static final String VALUE = ".value";

    private static final String FORM = "form.";

    private static final String PROCESSING = SiteProcessingFacts.PREFIX;

    private static final String LABEL_KEY = ".label-key";

    /** ISO 8601 기간. */
    private static final Pattern PERIOD = Pattern.compile("P(?:\\d+[YMWD])+|PT(?:\\d+[HMS])+");

    /** 문구나 행의 버전({@code v3}, {@code consent-2}). 틀에는 수만 넣는다. */
    private static final Pattern VERSION = Pattern.compile("(?:v|consent-)(\\d+)");

    private final MessageSource messages;

    private final PolicyTemplates templates;

    /**
     * @param messages
     *            문구 사전
     * @param templates
     *            기간을 글로 바꾸는 템플릿
     */
    public PolicyFactLabels(MessageSource messages, PolicyTemplates templates) {
        this.messages = messages;
        this.templates = templates;
    }

    /**
     * 사실의 이름표. 사전에 없으면 이름 그대로다.
     *
     * @param key
     *            사실의 이름
     * @param facts
     *            같은 요약의 사실들과 제공받는 자 목록의 값({@link PolicyRecipient#draftValues()}). 폼과 제공받는 자의 이름을 찾는 데 쓴다
     */
    public String label(String key, Map<String, String> facts) {
        String found = find(key, facts);
        return found == null ? key : found;
    }

    /** 이 사실들 가운데 이름표가 없는 것의 이름(받은 차례). */
    public List<String> unlabeled(Map<String, String> facts) {
        return facts.keySet()
                .stream()
                .filter(key -> find(key, facts) == null)
                .toList();
    }

    /**
     * 값의 이름표. 값이 없으면({@code null}) {@code null}, 바꿀 말이 없으면 값 그대로다.
     *
     * @param key
     *            사실의 이름
     * @param value
     *            값
     */
    public @Nullable String value(String key, @Nullable String value) {
        if (value == null) {
            return null;
        }
        String base = PREFIX + pattern(key) + VALUE;
        String exact = message(base + "." + value);
        if (exact != null) {
            return exact;
        }
        String[] parts = value.split(";", -1);
        Object[] arguments = new Object[parts.length];
        for (int i = 0; i < parts.length; i++) {
            Matcher version = VERSION.matcher(parts[i]);
            arguments[i] = version.matches() ? version.group(1) : known(base, parts[i], parts[i]);
        }
        String framed = message(base, arguments);
        return framed == null ? known(base, value, value) : framed;
    }

    /** 값 하나(목록이면 요소마다)의 말. 모든 요소에 말이 있을 때만 바꾼다: 운영 주체가 적은 글은 그대로 둔다. */
    private String known(String base, String value, String fallback) {
        String single = single(base, value);
        if (single != null) {
            return single;
        }
        if (value.indexOf(',') < 0) {
            return fallback;
        }
        List<String> items = new ArrayList<>();
        for (String item : value.split(",", -1)) {
            String text = single(base, item);
            if (text == null) {
                return fallback;
            }
            items.add(text);
        }
        return String.join(", ", items);
    }

    private @Nullable String single(String base, String value) {
        if (PERIOD.matcher(value)
                .matches()) {
            return templates.period(value);
        }
        String own = message(base + "." + value);
        if (own != null) {
            return own;
        }
        String common = message(COMMON_VALUE + value);
        if (common != null) {
            return common;
        }
        // 폼의 이름처럼 값이 문구 키인 사실. 키는 점으로 나뉘므로 점이 없는 글은 찾지 않는다
        String text = value.indexOf('.') < 0 ? null : message(value);
        return text == null ? pair(base, value) : text;
    }

    /** 이름과 값이 붙은 요소: 폼의 항목({@code 문구 키:required}), 요일의 시간({@code mon=09:00-18:00}). */
    private @Nullable String pair(String base, String value) {
        int time = value.indexOf('=');
        if (time > 0) {
            String name = message(base + "." + value.substring(0, time));
            return name == null ? null : name + " " + value.substring(time + 1);
        }
        int mark = value.lastIndexOf(':');
        if (mark > 0) {
            String name = message(value.substring(0, mark));
            String kind = message(COMMON_VALUE + value.substring(mark + 1));
            return name == null || kind == null ? null : name + "(" + kind + ")";
        }
        return null;
    }

    private @Nullable String find(String key, Map<String, String> facts) {
        String pattern = pattern(key);
        if (pattern.equals(key)) {
            return message(PREFIX + key);
        }
        String argument;
        if (key.startsWith(FORM)) {
            String form = key.substring(0, key.lastIndexOf('.'));
            String labelKey = facts.get(form + LABEL_KEY);
            String label = labelKey == null ? null : message(labelKey);
            argument = label == null ? form.substring(FORM.length()) : label;
        } else if (key.startsWith(PROCESSING)) {
            String processing = key.substring(0, key.lastIndexOf('.'));
            String name = facts.get(processing + SiteProcessingFacts.NAME);
            argument = name == null ? processing.substring(PROCESSING.length()) : name;
        } else {
            // 제공받는 자는 지금 목록에 있으면 이름, 목록에서 뺀 자리면 번호다
            String id = key.substring(key.lastIndexOf('.') + 1);
            String name = facts.get(PolicyRecipient.PREFIX + id + ".name");
            argument = name == null ? id : name;
        }
        return message(PREFIX + pattern, argument);
    }

    /** 이름표를 찾을 이름. 폼이나 기능의 이름, 행의 번호가 들어간 사실은 그 자리를 {@code *}로 바꾼 틀이다. */
    private static String pattern(String key) {
        if (key.startsWith(FORM)) {
            return FORM + "*" + key.substring(key.lastIndexOf('.'));
        }
        if (key.startsWith(PROCESSING)) {
            return PROCESSING + "*" + key.substring(key.lastIndexOf('.'));
        }
        for (String prefix : List.of(ProvisionRecipients.FACT_PREFIX, PolicyTemplates.WORDING_FACT_PREFIX)) {
            if (key.startsWith(prefix)) {
                return prefix + "*";
            }
        }
        return key;
    }

    private @Nullable String message(String key, Object... arguments) {
        return messages.getMessage(key, arguments, null, KaslLocales.ADMIN_LOCALE);
    }
}
