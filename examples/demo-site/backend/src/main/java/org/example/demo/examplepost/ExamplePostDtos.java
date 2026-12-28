package org.example.demo.examplepost;

import dev.isaacwell.kasl.files.BodyRequest;
import dev.isaacwell.kasl.files.BodyView;
import dev.isaacwell.kasl.files.PublicDocument;
import dev.isaacwell.kasl.html.RenderedHtml;
import dev.isaacwell.kasl.publishing.AiAssistClaim;
import dev.isaacwell.kasl.publishing.AiAssistKind;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.publishing.PublishStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * 견본 게시물의 요청과 응답. 요청 본문의 이름은 {@code Request}로 끝낸다(명세의 null 표기 규칙이 이 이름을 본다).
 */
public final class ExamplePostDtos {

    /** 행사 장소의 최대 글자 수. 화면의 입력 칸도 같은 값이다. */
    static final int MAX_VENUE_LENGTH = 100;

    private ExamplePostDtos() {
    }

    /**
     * 등록·수정 요청.
     *
     * @param title
     *            제목
     * @param body
     *            에디터 본문(저장본 HTML과 이미지 설명)
     * @param attachmentFileIds
     *            첨부 문서의 파일 id(순서대로). 보내지 않으면 첨부가 없는 것으로 본다
     * @param locale
     *            글의 언어. 등록할 때만 본다(없으면 기본 언어). 만든 뒤에는 바꾸지 않는다
     * @param version
     *            수정할 때 화면이 읽은 글의 버전. 등록할 때는 보지 않는다
     * @param aiAssist
     *            AI 제안을 썼는지 알리는 약속: {@code WRITING}이면 도움 기록을 남기고, {@code NONE}이면 작성 보조 기록을 지우고, 보내지 않으면 그대로 둔다. AI 모듈이
     *            없는 사이트에서는 아무 일도 없다
     * @param tags
     *            태그(붙일 순서). 코어가 정규화한다(앞뒤 공백, 대소문자를 가리지 않는 중복, 30자·10개). 보내지 않으면 태그를 모두 뗀다
     * @param startsOn
     *            행사 시작일({@code YYYY-MM-DD})
     * @param endsOn
     *            행사 종료일. 보내지 않으면 하루 행사다. 시작일보다 앞서면 400이다
     * @param venue
     *            행사 장소
     */
    public record ExamplePostRequest(@NotBlank @Size(max = 200) String title, @NotNull @Valid BodyRequest body,
            @Nullable List<@NotBlank @Size(max = 64) String> attachmentFileIds, @Nullable String locale,
            @Nullable Long version, @Nullable AiAssistClaim aiAssist,
            @Nullable @Size(max = 50) List<@NotNull @Size(max = 100) String> tags, @NotNull LocalDate startsOn,
            @Nullable LocalDate endsOn, @NotBlank @Size(max = MAX_VENUE_LENGTH) String venue) {
    }

    /**
     * 관리자 목록의 한 줄.
     */
    public record ExamplePostAdminItem(long id, String title, String locale, PublishStatus status,
            @Nullable Instant publishedAt, @Nullable Instant scheduledAt, Instant updatedAt, long version,
            @Nullable AiAssistKind aiAssist, LocalDate startsOn, @Nullable LocalDate endsOn, String venue) {

        static ExamplePostAdminItem from(ExamplePost post, @Nullable AiAssistKind aiAssist) {
            return new ExamplePostAdminItem(idOf(post), post.getTitle(), post.getLocale(), post.getStatus(),
                    post.getPublishedAt(), post.getScheduledAt(), updatedAtOf(post), post.getVersion(), aiAssist,
                    post.getStartsOn(), post.getEndsOn(), post.getVenue());
        }
    }

    /**
     * 관리자 화면의 첨부 문서 한 줄.
     */
    public record ExamplePostAttachment(String fileId, String name, long sizeBytes) {
    }

    /**
     * 관리자 상세(편집 화면에 넣을 값).
     *
     * @param body
     *            에디터에 넣을 본문(저장본과 이미지 설명)
     * @param missingDescriptions
     *            설명이 필요한 이미지 수. 0이 아니면 공개할 수 없다
     * @param aiAssist
     *            받은 AI 도움({@code WRITING}·{@code TRANSLATION}). 없으면 {@code null}
     * @param tags
     *            태그(붙인 순서)
     * @param endsOn
     *            행사 종료일. 하루 행사면 {@code null}
     */
    public record ExamplePostAdminDetail(long id, String title, String locale, PublishStatus status,
            @Nullable Instant publishedAt, @Nullable Instant scheduledAt, BodyView body,
            List<ExamplePostAttachment> attachments, int missingDescriptions, Instant updatedAt, long version,
            @Nullable AiAssistKind aiAssist, List<String> tags, LocalDate startsOn, @Nullable LocalDate endsOn,
            String venue) {
    }

    /**
     * 공개 목록의 한 줄.
     *
     * @param endsOn
     *            행사 종료일. 하루 행사면 {@code null}
     */
    public record ExamplePostSummary(long id, String title, @Nullable Instant publishedAt, LocalDate startsOn,
            @Nullable LocalDate endsOn, String venue) {

        static ExamplePostSummary from(ExamplePost post) {
            return new ExamplePostSummary(idOf(post), post.getTitle(), post.getPublishedAt(), post.getStartsOn(),
                    post.getEndsOn(), post.getVenue());
        }
    }

    /**
     * 공개 상세. 관리자 미리보기도 같은 모양이다(주소만 서명된 임시 주소).
     *
     * @param renderedHtml
     *            화면에 그대로 넣는 출력본(이미지 주소와 대체 텍스트가 채워져 있다)
     * @param views
     *            조회수. 미리보기는 세지 않고 지금 값만 보여 준다. 글을 영구 삭제하면 코어가 함께 지운다
     * @param aiAssist
     *            공개 표시: {@code TRANSLATION}이면 "AI 번역"을 표시한다(작성 보조는 사이트가 켠 경우에만 나온다). 표시할 것이 없으면 {@code null}
     * @param tags
     *            태그(붙인 순서). 공개 글의 태그만 나간다(이 응답은 공개 글에만 있다)
     * @param endsOn
     *            행사 종료일. 하루 행사면 {@code null}
     */
    public record ExamplePostDetail(long id, String title, String locale, @Nullable Instant publishedAt,
            RenderedHtml renderedHtml, List<PublicDocument> attachments, long views, @Nullable AiAssistKind aiAssist,
            List<String> tags, LocalDate startsOn, @Nullable LocalDate endsOn, String venue) {
    }

    /**
     * 공개 태그별 목록.
     *
     * @param tag
     *            태그의 보이는 이름(주소의 값이 아니라 저장된 모양)
     * @param posts
     *            그 태그가 붙은 공개 글(최근 공개순)
     */
    public record ExamplePostTagPage(String tag, PageResponse<ExamplePostSummary> posts) {
    }

    /**
     * sitemap에 넣을 공개 글 하나.
     *
     * @param translationGroupId
     *            번역 묶음. 번역이 없으면 {@code null}
     */
    public record ExamplePostSitemapItem(long id, @Nullable Instant updatedAt, @Nullable UUID translationGroupId) {
    }

    static long idOf(ExamplePost post) {
        Long id = post.getId();
        if (id == null) {
            throw new IllegalStateException("아직 저장하지 않은 글입니다");
        }
        return id;
    }

    static Instant updatedAtOf(ExamplePost post) {
        Instant updatedAt = post.getUpdatedAt();
        if (updatedAt == null) {
            throw new IllegalStateException("아직 저장하지 않은 글입니다");
        }
        return updatedAt;
    }
}
