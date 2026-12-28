package dev.isaacwell.kasl.publishing;

import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * 번역 묶음 API의 응답 모양.
 */
public final class TranslationViews {

    private TranslationViews() {
    }

    /**
     * 같은 묶음의 글 하나.
     *
     * @param aiAssist
     *            AI 도움. 없으면 {@code null}(AI 모듈이 없는 사이트도 {@code null})
     */
    public record Entry(long id, String locale, PublishStatus status, String title,
            @Nullable AiAssistKind aiAssist) {
    }

    /**
     * 켠 언어 하나의 상태. {@code entry}가 없으면 그 언어의 번역이 아직 없다.
     *
     * @param source
     *            지금 보는 글 자신의 언어다(편집 화면의 "이 글")
     * @param original
     *            그 언어의 글이 <b>묶음의 원문</b>이다: 번역이 여기서 시작됐다. 묶음에서 가장 먼저 만든 글이고(번역 글은 원문 뒤에만 생긴다), 번역이 아직 없는 글은 자기 자신이 원문이다.
     *            켠 언어 가운데 하나의 칸만 참이고, 원문이 휴지통에 있거나 원문의 언어를 사이트가 껐으면 어느 칸도 참이 아니다
     * @param trashed
     *            그 언어의 글이 휴지통에 있다({@code entry}는 없다)
     */
    public record LocaleSlot(String locale, boolean source, boolean original, @Nullable Entry entry,
            boolean trashed) {
    }

    /**
     * 글 하나의 번역 현황.
     *
     * @param translatable
     *            이 종류가 "번역 만들기"를 지원하고 이 관리자가 만들 수 있다
     * @param originalId
     *            묶음의 원문인 글의 id(번역이 아직 없으면 이 글). 휴지통에 있는 글일 수 있다
     * @param originalLocale
     *            원문의 언어
     * @param sameAsOriginal
     *            이 글에서 원문과 글자가 똑같은 부분: 번역하지 않고 남은 것일 수 있어 화면이 확인하라고 알린다(공개는 막지 않는다). 이 글이 원문이거나 원문이 휴지통에 있으면 빈 목록이다
     */
    public record Overview(String type, long id, String locale, @Nullable UUID groupId, boolean translatable,
            long originalId, String originalLocale, List<LocaleSlot> locales, List<TranslationPart> sameAsOriginal) {
    }

    /** 글에서 번역하는 부분. */
    public enum TranslationPart {

        /** 제목. */
        TITLE,

        /** 본문의 글자(태그는 보지 않는다). */
        BODY,

        /** 이미지 설명. */
        IMAGES
    }
}
