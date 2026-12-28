package dev.isaacwell.kasl.policy;

import dev.isaacwell.kasl.core.ModuleApi;
import dev.isaacwell.kasl.policy.internal.PolicyRecipientSource;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import org.jspecify.annotations.Nullable;

/**
 * 처리방침 초안의 "제3자 제공"·"추가적인 이용·제공 판단 기준"·국외 이전 절과 아동용 안내에 적는 제공받는 자 하나. 제공받는 자 목록(개인정보 기능)이 쓰는 중인 항목마다
 * 내놓는다({@link PolicyRecipientSource}).
 *
 * <p>
 * 이 값은 초안 템플릿에만 넘기고 버전의 사실({@link PolicyFact})에는 남기지 않는다(연락처가 담길 수 있다). "갱신 필요"는 목록이 따로 내놓는 사실로 뜬다.
 *
 * @param id
 *            목록 항목 번호
 * @param name
 *            제공받는 자
 * @param contact
 *            제공받는 자의 연락처. 없으면 {@code null}
 * @param purpose
 *            제공받는 자의 이용 목적
 * @param items
 *            제공하는 항목
 * @param retention
 *            제공받는 자의 보유·이용 기간. 없으면 {@code null}
 * @param article
 *            근거 조문({@code A17_1_1}, {@code A17_1_2}, {@code A17_4}, {@code A18_2})
 * @param item
 *            근거의 호(제17조 ① 2호이면 제15조 ①의 호). 없으면 {@code null}
 * @param note
 *            근거 법령 등 덧붙인 근거 글. 없으면 {@code null}
 * @param consent
 *            정보주체의 동의를 받아 제공하는지(제17조 ① 1호, 제18조 ② 1호)
 * @param continuous
 *            계속 제공하는지
 * @param overseas
 *            국외 제공인지
 * @param judgement
 *            판단 글(제17조 ④의 네 고려 사항, 제15조 ① 6호의 정당한 이익). 이름 순서
 */
@ModuleApi
public record PolicyRecipient(long id, String name, @Nullable String contact, String purpose, String items,
        @Nullable String retention, String article, @Nullable Integer item, @Nullable String note, boolean consent,
        boolean continuous, boolean overseas, Map<String, String> judgement) {

    /** 템플릿에 넘기는 값의 이름 앞부분. 사실의 이름과 겹치지 않는다. */
    public static final String PREFIX = "draft.recipient.";

    private static final String JUDGEMENT = "judgement.";

    public PolicyRecipient {
        judgement = Map.copyOf(judgement);
    }

    /** 템플릿의 입력에 넣을 값(이름은 {@code draft.recipient.<id>.<칸>}). */
    public Map<String, String> draftValues() {
        Map<String, String> values = new LinkedHashMap<>();
        String head = PREFIX + id + ".";
        values.put(head + "name", name);
        put(values, head + "contact", contact);
        values.put(head + "purpose", purpose);
        values.put(head + "items", items);
        put(values, head + "retention", retention);
        values.put(head + "article", article);
        put(values, head + "item", item == null ? null : item.toString());
        put(values, head + "note", note);
        values.put(head + "consent", Boolean.toString(consent));
        values.put(head + "continuous", Boolean.toString(continuous));
        values.put(head + "overseas", Boolean.toString(overseas));
        judgement.forEach((key, value) -> values.put(head + JUDGEMENT + key, value));
        return values;
    }

    /** 템플릿의 입력에서 다시 읽는다(번호 순서). */
    public static List<PolicyRecipient> fromDraftValues(Map<String, String> input) {
        TreeSet<Long> ids = new TreeSet<>();
        for (String key : input.keySet()) {
            if (key.startsWith(PREFIX) && key.endsWith(".name")) {
                String id = key.substring(PREFIX.length(), key.length() - ".name".length());
                if (id.chars()
                        .allMatch(Character::isDigit) && !id.isEmpty()) {
                    ids.add(Long.parseLong(id));
                }
            }
        }
        List<PolicyRecipient> recipients = new ArrayList<>();
        for (long id : ids) {
            String head = PREFIX + id + ".";
            Map<String, String> judgement = new LinkedHashMap<>();
            input.forEach((key, value) -> {
                if (key.startsWith(head + JUDGEMENT)) {
                    judgement.put(key.substring((head + JUDGEMENT).length()), value);
                }
            });
            String item = input.get(head + "item");
            recipients.add(new PolicyRecipient(id, input.getOrDefault(head + "name", ""), input.get(head + "contact"),
                    input.getOrDefault(head + "purpose", ""), input.getOrDefault(head + "items", ""),
                    input.get(head + "retention"), input.getOrDefault(head + "article", ""),
                    item == null ? null : Integer.valueOf(item), input.get(head + "note"),
                    Boolean.parseBoolean(input.get(head + "consent")),
                    Boolean.parseBoolean(input.get(head + "continuous")),
                    Boolean.parseBoolean(input.get(head + "overseas")), judgement));
        }
        return List.copyOf(recipients);
    }

    private static void put(Map<String, String> values, String key, @Nullable String value) {
        if (value != null) {
            values.put(key, value);
        }
    }
}
