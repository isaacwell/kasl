package dev.isaacwell.kasl.privacy;

import dev.isaacwell.kasl.core.ModuleApi;
import dev.isaacwell.kasl.privacy.PrivacyIncident.IncidentKind;
import dev.isaacwell.kasl.privacy.PrivacyIncident.NoticeKind;
import dev.isaacwell.kasl.privacy.PrivacyIncident.NoticePurpose;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * 사고의 통지문: 작성 중이거나 지금 쓰는 것. 사고에 한 벌만 두고 모든 통지 경로가 함께 쓴다. 이미 보낸 글은 통지 기록({@link PrivacyIncident.Notice#contents()})에 따로
 * 남는다.
 *
 * @param kind
 *            통지의 종류
 * @param purpose
 *            추가 통지의 목적. 그 밖의 종류는 {@code null}
 * @param incidentKind
 *            이 통지문을 시작할 때 사고의 종류. 그 뒤에 사고의 종류가 바뀌면 이 통지문은 사실과 다르다
 * @param answers
 *            질문의 답
 * @param texts
 *            대상({@link #ALL}, 유출 대상의 이름, {@link #POSTING}) → 언어 → 글
 * @param languages
 *            기본 언어 밖의 언어마다 그 언어의 통지문을 쓰는지. 고르지 않은 언어는 없다
 * @param postingBuiltFrom
 *            게시문을 만든 때의 이메일 통지문의 해시
 * @param basisNoticeId
 *            이 통지문을 시작할 때 가장 나중에 적힌 통지 기록. 그 뒤의 기록이 이 통지문으로 알린 것이다
 * @param version
 *            버전
 * @param createdAt
 *            시작한 시각
 * @param updatedAt
 *            마지막으로 고친 시각
 * @param updatedByName
 *            마지막으로 고친 관리자
 */
@ModuleApi
public record IncidentNoticeDraft(NoticeKind kind, @Nullable NoticePurpose purpose, IncidentKind incidentKind,
        IncidentNoticeAnswers answers,
        Map<String, Map<String, DraftText>> texts, Map<String, LanguageChoice> languages,
        @Nullable String postingBuiltFrom, @Nullable Long basisNoticeId, long version, Instant createdAt,
        Instant updatedAt, String updatedByName) {

    /** 대상: 모든 유출 대상에게 같은 통지문. */
    public static final String ALL = "ALL";

    /** 대상: 홈페이지 게시문. */
    public static final String POSTING = "POSTING";

    /** 통지 기록의 대상: 이 화면의 통지문이 아닌 다른 글로 알렸다. */
    public static final String OTHER_TEXT = "OTHER_TEXT";

    /** {@link DraftText#edited()}에서 제목을 가리키는 이름. */
    public static final String SUBJECT = "subject";

    /** 게시문을 뺀 대상(적힌 순서와 상관없음). */
    public List<String> mailVariants() {
        return texts.keySet()
                .stream()
                .filter(variant -> !POSTING.equals(variant))
                .toList();
    }

    /** 기본 언어 밖의 언어의 통지문. */
    public enum LanguageChoice {

        /** 그 언어의 통지문을 쓴다. */
        WRITE,

        /** 쓰지 않고 기본 언어의 통지문을 보낸다. */
        DEFAULT
    }

    /**
     * 한 대상·한 언어의 글.
     *
     * @param subject
     *            제목(사이트 이름을 붙이기 전)
     * @param blocks
     *            칸 → 글({@link IncidentNoticeBlocks#ORDER}의 순서)
     * @param edited
     *            관리자가 직접 고친 칸. 답이 바뀌어도 다시 만들지 않는다
     * @param untranslated
     *            기본 언어로 쓴 글이 그대로 있는 칸
     */
    public record DraftText(String subject, Map<String, String> blocks, List<String> edited,
            List<String> untranslated) {

        /** 칸을 통지문의 순서로 맞춘다(DB의 jsonb는 키의 순서를 지키지 않는다). */
        public DraftText {
            Map<String, String> ordered = new LinkedHashMap<>();
            for (String id : IncidentNoticeBlocks.ORDER) {
                String text = blocks.get(id);
                if (text != null) {
                    ordered.put(id, text);
                }
            }
            blocks = ordered;
            edited = List.copyOf(edited);
            untranslated = List.copyOf(untranslated);
        }
    }
}
