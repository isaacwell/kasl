package org.example.demo.openpost;

import dev.isaacwell.kasl.exposure.ExposureFinding;
import dev.isaacwell.kasl.files.BodyView;
import dev.isaacwell.kasl.files.ImageDescriptionRequest;
import dev.isaacwell.kasl.files.ImageDescriptionView;
import dev.isaacwell.kasl.files.PublicImage;
import dev.isaacwell.kasl.html.RenderedHtml;
import dev.isaacwell.kasl.member.MemberBodyRequest;
import dev.isaacwell.kasl.moderation.AuthorMeasure;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * 회원 이야기 견본의 요청과 응답. 공개 응답과 작성자의 응답은 타입을 나눈다: 공개 응답에는 작성자에게만 보낼 값(조치 내역, 편집용 본문, 숨긴 이유)의 항목 자체가 없다.
 */
public final class OpenPostDtos {

    private OpenPostDtos() {
    }

    /** 숨긴 글의 자리에 표시할 사실. DB에는 신고에 따른 조치({@link #BLOCKED}, {@link #REMOVED})만 저장한다. */
    public enum OpenPostMeasure {

        /** 임시조치 또는 즉시 차단. 해제할 수 있다. */
        BLOCKED,

        /** 삭제. */
        REMOVED,

        /** 관리자가 "개인정보 노출 점검"에서 숨겼다(응답에만 사용한다). 이유는 보내지 않는다: 드러난 개인정보를 찾아보게 만든다. */
        HIDDEN
    }

    /**
     * 글 등록과 수정의 요청.
     *
     * @param title
     *            제목
     * @param body
     *            편집기의 본문과 이미지 설명
     * @param cover
     *            대표 이미지와 설명. 없으면 {@code null}이고, 수정할 때 {@code null}이면 이미 있던 이미지를 제거한다
     * @param version
     *            수정할 때 화면이 읽은 버전({@link OpenPostMine#version()}). 현재 버전과 다르거나 없으면 409다. 등록할 때는 사용하지 않는다
     */
    public record OpenPostRequest(@NotBlank @Size(max = 100) String title, @NotNull @Valid MemberBodyRequest body,
            @Valid @Nullable ImageDescriptionRequest cover, @Nullable Long version) {
    }

    /**
     * 공개 목록의 글 하나. 숨긴 글이면 {@code id}, {@code measure}, {@code createdAt}만 있다.
     *
     * @param id
     *            글의 id
     * @param title
     *            제목. 숨긴 글이면 {@code null}
     * @param authorName
     *            작성자의 현재 닉네임. 탈퇴한 회원이거나 숨긴 글이면 {@code null}
     * @param cover
     *            대표 이미지. 없거나 숨긴 글이면 {@code null}
     * @param measure
     *            숨긴 글의 자리에 표시할 사실. 공개된 글이면 {@code null}
     * @param createdAt
     *            작성 일시
     * @param editedAt
     *            마지막으로 수정한 일시. 수정한 적이 없거나 숨긴 글이면 {@code null}
     */
    public record OpenPostItem(long id, @Nullable String title, @Nullable String authorName,
            @Nullable PublicImage cover, @Nullable OpenPostMeasure measure, Instant createdAt,
            @Nullable Instant editedAt) {
    }

    /**
     * 공개된 글 하나. 로그인 여부와 관계없이 같은 응답이다: 첫 HTML의 초기 데이터와 같은 값이어야 한다.
     *
     * @param id
     *            글의 id
     * @param title
     *            제목. 숨긴 글이면 {@code null}
     * @param renderedHtml
     *            정화한 본문. 숨긴 글이면 {@code null}
     * @param authorName
     *            작성자의 현재 닉네임. 탈퇴한 회원이거나 숨긴 글이면 {@code null}
     * @param cover
     *            대표 이미지. 없거나 숨긴 글이면 {@code null}
     * @param measure
     *            숨긴 글의 자리에 표시할 사실. 공개된 글이면 {@code null}
     * @param blockBasis
     *            법적 요청에 따라 숨긴 글이면 그 근거의 이름({@code ReportLookup.legalBlockBasis}). 아니면 {@code null}
     * @param createdAt
     *            작성 일시
     * @param editedAt
     *            마지막으로 수정한 일시. 수정한 적이 없거나 숨긴 글이면 {@code null}
     */
    public record OpenPostDetail(long id, @Nullable String title, @Nullable RenderedHtml renderedHtml,
            @Nullable String authorName, @Nullable PublicImage cover, @Nullable OpenPostMeasure measure,
            @Nullable String blockBasis, Instant createdAt, @Nullable Instant editedAt) {
    }

    /**
     * 공개된 글을 열람하는 회원에 따라 달라지는 값. 공개 응답에 넣지 않고 로그인한 화면이 따로 조회한다.
     *
     * @param mine
     *            로그인한 회원이 작성한 글인지
     */
    public record OpenPostViewer(boolean mine) {
    }

    /**
     * 내 글 목록의 글 하나.
     *
     * @param id
     *            글의 id
     * @param title
     *            제목. 삭제된 글과 불법촬영물등으로 신고된 글이면 {@code null}
     * @param measure
     *            신고에 따른 조치. 없으면 {@code null}
     * @param unreadMeasure
     *            아직 확인하지 않은 조치나 해제가 있는지
     * @param exposureHidden
     *            개인정보 노출로 숨긴 글인지
     * @param exposureEdited
     *            숨긴 글을 수정해 관리자의 확인을 기다리는지
     * @param createdAt
     *            작성 일시
     * @param editedAt
     *            마지막으로 수정한 일시. 수정한 적이 없으면 {@code null}
     */
    public record OpenPostMineItem(long id, @Nullable String title, @Nullable OpenPostMeasure measure,
            boolean unreadMeasure, boolean exposureHidden, boolean exposureEdited, Instant createdAt,
            @Nullable Instant editedAt) {
    }

    /**
     * 내 글 하나. 작성자 본인에게만 보낸다.
     *
     * @param id
     *            글의 id
     * @param title
     *            제목. 삭제된 글과 불법촬영물등으로 신고된 글이면 {@code null}
     * @param renderedHtml
     *            정화한 본문. 조치된 글이면 {@code null}
     * @param cover
     *            대표 이미지(서명된 임시 주소). 없거나 조치된 글이면 {@code null}
     * @param measure
     *            신고에 따른 조치. 없으면 {@code null}
     * @param measures
     *            조치 내역(최근 것부터). 화면을 만들 때마다 신고 모듈에서 조회한 값이다
     * @param unreadMeasure
     *            아직 확인하지 않은 조치나 해제가 있는지
     * @param hiddenNotice
     *            개인정보 노출로 숨긴 글이면 그 이유. 아니면 {@code null}
     * @param createdAt
     *            작성 일시
     * @param editedAt
     *            마지막으로 수정한 일시. 수정한 적이 없으면 {@code null}
     * @param editBody
     *            편집기에 넣을 본문. 조치된 글이면 {@code null}
     * @param editCover
     *            이미지 입력란에 넣을 대표 이미지. 없거나 조치된 글이면 {@code null}
     * @param version
     *            수정할 때 함께 보낼 버전
     */
    public record OpenPostMine(long id, @Nullable String title, @Nullable RenderedHtml renderedHtml,
            @Nullable PublicImage cover, @Nullable OpenPostMeasure measure, List<AuthorMeasure> measures,
            boolean unreadMeasure, @Nullable OpenPostHiddenNotice hiddenNotice, Instant createdAt,
            @Nullable Instant editedAt, @Nullable BodyView editBody, @Nullable ImageDescriptionView editCover,
            long version) {

        /** 목록을 변경되지 않게 복사한다. */
        public OpenPostMine {
            measures = List.copyOf(measures);
        }
    }

    /**
     * 개인정보 노출로 숨긴 이유. 찾은 값은 들어 있지 않다.
     *
     * @param found
     *            숨길 때 찾은 것(자리·종류·등급별 건수)
     * @param authorEditedAt
     *            작성자가 수정해 관리자의 확인을 기다리면 그 시각. 아니면 {@code null}
     */
    public record OpenPostHiddenNotice(List<ExposureFinding> found, @Nullable Instant authorEditedAt) {

        /** 목록을 변경되지 않게 복사한다. */
        public OpenPostHiddenNotice {
            found = List.copyOf(found);
        }
    }
}
