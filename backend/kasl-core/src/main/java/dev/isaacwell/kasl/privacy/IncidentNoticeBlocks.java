package dev.isaacwell.kasl.privacy;

import dev.isaacwell.kasl.core.ModuleApi;
import dev.isaacwell.kasl.privacy.PrivacyIncident.NoticeKind;
import dev.isaacwell.kasl.privacy.PrivacyIncident.NoticePurpose;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * 유출 통지문을 이루는 칸과, 통지의 종류마다 꼭 있어야 하는 칸 (개인정보 보호법 제34조 ①, 시행령 제39조 ②, 제39조의2 ②, 제39조의3 ③). 칸의 제목은 서버가 붙이고 고칠 수 없으므로, 법정
 * 항목이 빠졌는지는 칸이 비었는지로 확실히 안다.
 */
@ModuleApi
public final class IncidentNoticeBlocks {

    /** 머리말. */
    public static final String INTRO = "intro";

    /** 추가로 확인된 내용. */
    public static final String UPDATE = "update";

    /** 바로잡는 내용. */
    public static final String CORRECTION = "correction";

    /** 확인 결과. */
    public static final String RESULT = "result";

    /** 유출된 개인정보 항목(1호). */
    public static final String LEAKED_ITEMS = "leakedItems";

    /** 유출된 시점과 경위(2호). */
    public static final String WHEN_AND_HOW = "whenAndHow";

    /** 피해를 줄이기 위해 할 수 있는 일(3호). */
    public static final String MITIGATION = "mitigation";

    /** 대응조치와 피해 구제절차(4호). */
    public static final String RESPONSE = "response";

    /** 담당 부서와 연락처(5호). */
    public static final String CONTACT = "contact";

    /** 법적 권리와 행사 방법(6호). 유출 통지에만 있다. */
    public static final String RIGHTS = "rights";

    /** 확정되면 다시 알리겠다는 사실(시행령 제39조의2 ② 4호). 유출 가능성 통지에만 있다. */
    public static final String FOLLOW_UP = "followUp";

    /** 맺음말. */
    public static final String CLOSING = "closing";

    /** 통지문에 들어가는 순서. */
    public static final List<String> ORDER = List.of(INTRO, UPDATE, CORRECTION, RESULT, LEAKED_ITEMS, WHEN_AND_HOW,
            MITIGATION, RESPONSE, CONTACT, RIGHTS, FOLLOW_UP, CLOSING);

    /** 유출 대상마다 달라지는 칸. 다른 대상의 통지문에 같은 글을 저장하지 않는다. */
    public static final List<String> PER_GROUP = List.of(LEAKED_ITEMS, MITIGATION);

    /** 초안이 채우지 못해 관리자가 써야 하는 자리. 남아 있으면 빠진 칸으로 센다. */
    private static final Pattern PLACEHOLDER = Pattern.compile("\\[(작성 필요|To be written):");

    private IncidentNoticeBlocks() {
    }

    /** 꼭 있어야 하는 칸. */
    public static List<String> required(NoticeKind kind, @Nullable NoticePurpose purpose) {
        return switch (kind) {
            case BREACH -> List.of(INTRO, LEAKED_ITEMS, WHEN_AND_HOW, MITIGATION, RESPONSE, CONTACT, RIGHTS);
            case POSSIBILITY -> List.of(INTRO, LEAKED_ITEMS, WHEN_AND_HOW, MITIGATION, RESPONSE, CONTACT, FOLLOW_UP);
            case FOLLOW_UP -> List.of(INTRO, purpose == NoticePurpose.CORRECTION ? CORRECTION : UPDATE, CONTACT);
            case NOT_LEAKED -> List.of(INTRO, RESULT, CONTACT);
        };
    }

    /**
     * 비었거나, 쓸 자리가 남았거나, 다른 언어의 글이 그대로 있는 필수 칸.
     *
     * @param untranslated
     *            기본 언어로 쓴 글이 그대로 있는 칸. 필수가 아닌 칸도 센다(한 통에 두 언어를 섞지 않는다)
     */
    public static List<String> missing(NoticeKind kind, @Nullable NoticePurpose purpose, Map<String, String> blocks,
            List<String> untranslated) {
        List<String> required = required(kind, purpose);
        List<String> missing = new ArrayList<>();
        for (String id : ORDER) {
            String text = blocks.get(id);
            boolean blank = text == null || text.isBlank();
            if ((required.contains(id) && blank) || (!blank && (untranslated.contains(id) || PLACEHOLDER.matcher(text)
                    .find()))) {
                missing.add(id);
            }
        }
        return missing;
    }

    /** 줄바꿈을 한 가지로 맞추고 앞뒤 공백을 뗀 글. 비었으면 {@code null}. */
    static @Nullable String clean(@Nullable String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        return text.replace("\r\n", "\n")
                .replace('\r', '\n')
                .strip();
    }
}
