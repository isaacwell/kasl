package dev.isaacwell.kasl.publishing;

import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.files.BodyRequest;
import java.util.Locale;
import java.util.function.LongFunction;

/**
 * "번역 만들기"를 지원하는 기능이 코어에 내놓는 연결 지점 ({@code docs/recipes/post.md} "AI 도움 표시와 번역 만들기"). 빈으로 따로 등록하지 않고 그 기능의 콘텐츠 종류에 붙인다:
 * {@link ContentType#withTranslation}. 종류 이름은 콘텐츠 종류의 것을 쓰므로 다시 적지 않는다.
 *
 * <p>
 * 코어({@link Translations})가 권한, 언어 확인, 번역 묶음, 감사 기록, AI 도움 기록을 맡고, 기능은 <b>번역할 글자를 내놓는 것</b>과 <b>다른 언어의 임시 글을 만드는 것</b>만
 * 한다. 번역하지 않는 값(게시판, 분류, 상단 고정, 첨부)은 원문에서 복사한다. 서비스의 메소드 둘을 잇는 것이면 {@link #of}로 만든다.
 */
public interface TranslationSource {

    /**
     * 번역할 글자.
     *
     * @throws dev.isaacwell.kasl.core.NotFoundException
     *             없는 글
     */
    TranslationText text(long id);

    /**
     * 원문({@code sourceId})에서 새 언어의 <b>임시 글</b>을 만든다: 제목과 본문은 받은 값을 쓰고 나머지는 원문에서 복사한다. 본문은 {@code HtmlBodies.save}로
     * 저장한다. 번역 묶음은 코어가 맞춘다.
     *
     * @return 새 글의 id
     */
    long createDraft(AdminPrincipal admin, long sourceId, Locale target, String title, BodyRequest body);

    /**
     * 함수 두 개로 만든다.
     *
     * @param text
     *            번역할 글자({@link #text})
     * @param drafts
     *            새 언어의 임시 글 만들기({@link #createDraft})
     */
    static TranslationSource of(LongFunction<TranslationText> text, DraftFactory drafts) {
        return new TranslationSource() {

            @Override
            public TranslationText text(long id) {
                return text.apply(id);
            }

            @Override
            public long createDraft(AdminPrincipal admin, long sourceId, Locale target, String title,
                    BodyRequest body) {
                return drafts.create(admin, sourceId, target, title, body);
            }
        };
    }

    /**
     * {@link TranslationSource#createDraft}의 함수 모양.
     */
    @FunctionalInterface
    interface DraftFactory {

        /**
         * 새 언어의 임시 글을 만든다.
         *
         * @return 새 글의 id
         */
        long create(AdminPrincipal admin, long sourceId, Locale target, String title, BodyRequest body);
    }
}
