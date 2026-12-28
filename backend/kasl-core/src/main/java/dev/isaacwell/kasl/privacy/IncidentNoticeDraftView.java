package dev.isaacwell.kasl.privacy;

import dev.isaacwell.kasl.core.ModuleApi;
import dev.isaacwell.kasl.privacy.IncidentNoticeDraftGenerator.OfficerContact;
import dev.isaacwell.kasl.privacy.PrivacyIncident.Group;
import dev.isaacwell.kasl.privacy.PrivacyIncident.NoticeKind;
import dev.isaacwell.kasl.privacy.PrivacyIncident.NoticePurpose;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * 통지문 화면이 읽는 값.
 *
 * @param draft
 *            통지문. 아직 없으면 {@code null}
 * @param known
 *            묻지 않고 보이는 사실
 * @param locales
 *            사이트의 언어(기본 언어가 맨 앞)
 * @param headings
 *            언어 → 칸 → 고정된 제목
 * @param missing
 *            통지문마다 빠진 필수 칸. 하나라도 있으면 보내지 않는다
 * @param problems
 *            메일을 보낼 수 없는 이유({@link IncidentNoticeDrafts}의 상수)
 * @param outdated
 *            사고 기록이나 처리방침이 바뀌어, 지금 답으로 다시 만들면 달라지는 칸(직접 고친 칸은 빼고)
 * @param contactWarnings
 *            연락처 칸이 아닌데 이메일 주소나 전화번호가 보이는 칸
 * @param postingStale
 *            게시문을 만든 뒤에 이메일 통지문이 바뀌었는지
 * @param previousGroups
 *            이 통지문에 앞서 관련된 통지를 이메일로 받은 사람이 있는 유출 대상. 보낼 때 "앞선 통지를 받은 사람"만 고를 수 있다
 * @param groupsWithoutMail
 *            아직 이메일 통지 기록이 없는 유출 대상. 새 통지문을 시작하면 지금 통지문으로는 보낼 수 없다고 알린다
 * @param sentWithThisDraft
 *            이 통지문으로 알린 통지 수
 * @param sentBeforeLastEdit
 *            그 가운데 지금 글과 다른 글로 알린 수
 */
@ModuleApi
public record IncidentNoticeDraftView(@Nullable IncidentNoticeDraft draft, Known known, List<LocaleView> locales,
        Map<String, Map<String, String>> headings, List<TextBlocks> missing, List<String> problems,
        List<TextBlocks> outdated, List<TextBlocks> contactWarnings, boolean postingStale,
        List<Group> previousGroups, List<Group> groupsWithoutMail, int sentWithThisDraft, int sentBeforeLastEdit) {

    /**
     * 사고 기록과 처리방침에서 온 사실.
     *
     * @param kindChoices
     *            지금 고를 수 있는 통지의 종류. 하나면 묻지 않는다
     * @param knownAt
     *            알게 된 때
     * @param breachConfirmedAt
     *            유출 가능성으로 적은 사고에서 유출을 확인한 때
     * @param groups
     *            유출 대상
     * @param possible
     *            사고의 종류가 유출 가능성인지
     * @param siteName
     *            사이트 이름
     * @param processorName
     *            개인정보처리자의 이름
     * @param officer
     *            처리방침의 보호책임자 연락처
     * @param contactKnown
     *            처리방침의 연락처만으로 "담당 부서와 연락처"를 채울 수 있는지. 아니면 묻는다
     * @param reported
     *            보호위원회에 신고했는지
     * @param intrusionReported
     *            침해사고를 신고했는지
     * @param occurredNote
     *            사고 기록의 "유출 시점과 경위". 내부 메모일 수 있어 질문에 미리 채우지 않고, 관리자가 버튼으로 가져온다
     * @param previousNotice
     *            마지막으로 한 통지
     */
    public record Known(List<KindChoice> kindChoices, Instant knownAt, @Nullable Instant breachConfirmedAt,
            List<Group> groups,
            boolean possible, String siteName, @Nullable String processorName, OfficerContact officer,
            boolean contactKnown,
            boolean reported, boolean intrusionReported, @Nullable String occurredNote,
            @Nullable PreviousNotice previousNotice) {
    }

    /**
     * 통지의 종류와 목적.
     *
     * @param kind
     *            종류
     * @param purpose
     *            추가 통지의 목적
     */
    public record KindChoice(NoticeKind kind, @Nullable NoticePurpose purpose) {
    }

    /**
     * 마지막으로 한 통지.
     *
     * @param kind
     *            종류
     * @param sentAt
     *            알린 때
     */
    public record PreviousNotice(NoticeKind kind, Instant sentAt) {
    }

    /**
     * 사이트의 언어.
     *
     * @param tag
     *            언어 태그
     * @param label
     *            한국어 이름
     * @param isDefault
     *            기본 언어인지
     */
    public record LocaleView(String tag, String label, boolean isDefault) {
    }

    /**
     * 한 통지문의 칸들.
     *
     * @param variant
     *            대상
     * @param locale
     *            언어
     * @param blocks
     *            칸
     */
    public record TextBlocks(String variant, String locale, List<String> blocks) {
    }
}
