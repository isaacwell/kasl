package org.example.demo.memberpost;

import dev.isaacwell.kasl.exposure.ExposureFinding;
import dev.isaacwell.kasl.files.BodyView;
import dev.isaacwell.kasl.html.RenderedHtml;
import dev.isaacwell.kasl.member.MemberBodyRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * 회원 글 견본의 요청과 응답.
 */
public final class MemberPostDtos {

    private MemberPostDtos() {
    }

    /**
     * 글에 한 조치. 화면은 이 값으로 "가려진 게시물입니다", "삭제된 게시물입니다"를 보여 준다. DB에는 신고에 따른 조치({@link #BLOCKED}, {@link #REMOVED})만 저장한다.
     */
    public enum MemberPostMeasure {

        /** 임시조치(또는 불법촬영물 등 신고의 즉시 차단). 관리자가 되돌릴 수 있다. */
        BLOCKED,

        /** 삭제. */
        REMOVED,

        /**
         * 관리자가 "개인정보 노출 점검"에서 숨긴 글을 글쓴이가 아닌 회원이 볼 때(응답에만 쓰고 저장하지 않는다). 숨긴 사실만 알리고 까닭은 보내지 않는다: 개인정보가 드러나 숨겼다고 알리면 그 정보를
         * 찾아보게 만든다.
         */
        HIDDEN
    }

    /**
     * 새 글 알림 설정. 요청과 응답이 같다.
     *
     * @param notice
     *            새 글이 등록되면 이메일로 알릴지
     */
    public record MemberPostNoticeSetting(@NotNull Boolean notice) {
    }

    /**
     * 글 쓰기 요청.
     *
     * @param title
     *            제목
     * @param body
     *            편집기가 낸 본문과 이미지 설명. 서버가 정화하고, 새로 넣은 이미지는 이 회원이 올린 파일이어야 한다({@code MemberBodies.save})
     */
    public record MemberPostRequest(@NotBlank @Size(max = 100) String title, @NotNull @Valid MemberBodyRequest body) {
    }

    /**
     * 글 고치기 요청: 제목과 본문.
     *
     * @param title
     *            제목
     * @param body
     *            편집기가 낸 본문과 이미지 설명({@link MemberPostRequest}와 같다). 본문에서 뺀 이미지는 연결을 풀고 다른 글이 쓰지 않으면 지운다
     * @param version
     *            화면이 읽은 버전({@code MemberPostDetail.version}). 지금 버전과 다르거나 보내지 않으면 409다
     */
    public record MemberPostEditRequest(@NotBlank @Size(max = 100) String title,
            @NotNull @Valid MemberBodyRequest body, @Nullable Long version) {
    }

    /**
     * 개인정보 노출로 가린 글의 이유. 글쓴이 본인에게만 간다. 찾은 값은 없다.
     *
     * @param found
     *            가릴 때 찾은 것(자리·종류·등급별 건수)
     * @param authorEditedAt
     *            글쓴이가 고쳐 관리자의 확인을 기다리면 그 때. 아니면 {@code null}
     */
    public record MemberPostHiddenNotice(List<ExposureFinding> found, @Nullable Instant authorEditedAt) {

        /** 목록을 바뀌지 않게 복사한다. */
        public MemberPostHiddenNotice {
            found = List.copyOf(found);
        }
    }

    /**
     * 목록의 한 줄.
     *
     * @param id
     *            글의 id
     * @param title
     *            제목. 조치한 글이면 {@code null}(숨긴 글도). 다만 가린 내 글이면 어느 글인지 알 수 있게 제목이 온다(불법촬영물 등으로 신고된 글은 오지 않는다)
     * @param authorName
     *            글쓴이의 닉네임. 탈퇴한 회원이거나, 개인정보 노출로 숨긴 글을 다른 회원이 볼 때는 {@code null}
     * @param mine
     *            지금 로그인한 회원이 쓴 글인지
     * @param measure
     *            글에 한 조치. 없으면 {@code null}. 개인정보 노출로 숨긴 글은 글쓴이가 아닌 회원에게만 {@link MemberPostMeasure#HIDDEN}이다
     * @param createdAt
     *            쓴 시각
     * @param editedAt
     *            글쓴이가 마지막으로 고친 시각(화면의 "수정됨"). 고친 적이 없으면 {@code null}
     * @param exposureHidden
     *            개인정보 노출로 가린 내 글인지. 다른 회원에게는 늘 거짓이고 {@code measure}로 숨긴 사실만 알린다
     * @param exposureEdited
     *            가린 내 글을 고쳐 관리자의 확인을 기다리는지. 다른 회원에게는 늘 거짓이다
     */
    public record MemberPostItem(long id, @Nullable String title, @Nullable String authorName, boolean mine,
            @Nullable MemberPostMeasure measure, Instant createdAt, @Nullable Instant editedAt,
            boolean exposureHidden, boolean exposureEdited) {
    }

    /**
     * 글 하나.
     *
     * @param id
     *            글의 id
     * @param title
     *            제목. 조치한 글이면 {@code null}(숨긴 글도)
     * @param renderedHtml
     *            화면에 그릴 본문(HTML, 서버가 정화한 것). 이미지는 서명된 임시 주소라 저장하지 않는다. 조치한 글이면 {@code null}
     * @param authorName
     *            글쓴이의 닉네임. 탈퇴한 회원이거나, 개인정보 노출로 숨긴 글을 다른 회원이 볼 때는 {@code null}
     * @param mine
     *            지금 로그인한 회원이 쓴 글인지
     * @param measure
     *            글에 한 조치. 없으면 {@code null}. 개인정보 노출로 숨긴 글은 글쓴이가 아닌 회원에게만 {@link MemberPostMeasure#HIDDEN}이다
     * @param createdAt
     *            쓴 시각
     * @param editedAt
     *            글쓴이가 마지막으로 고친 시각(화면의 "수정됨"). 고친 적이 없으면 {@code null}
     * @param blockBasis
     *            기관 요청이나 저작권 게시중단으로 가렸으면 그 근거({@code ReportLookup.legalBlockBasis}). 화면이 근거별 안내(이의신청·재개 요청 방법)를 고른다.
     *            아니면 {@code null}
     * @param editBody
     *            편집기에 넣을 본문(저장본과 이미지 설명). 글쓴이 본인에게만 간다. 그 밖에는 {@code null}
     * @param exposureHidden
     *            개인정보 노출로 가린 글이면 그 이유. 글쓴이 본인에게만 간다(다른 회원에게는 {@code measure}로 숨긴 사실만 알린다). 아니면 {@code null}
     * @param version
     *            버전. 고칠 때 함께 보낸다. 글쓴이 본인에게만 간다: 다른 회원에게는 쓸 일이 없는 값이라 {@code null}이다
     */
    public record MemberPostDetail(long id, @Nullable String title, @Nullable RenderedHtml renderedHtml,
            @Nullable String authorName,
            boolean mine, @Nullable MemberPostMeasure measure, Instant createdAt,
            @Nullable Instant editedAt, @Nullable String blockBasis, @Nullable BodyView editBody,
            @Nullable MemberPostHiddenNotice exposureHidden, @Nullable Long version) {
    }
}
