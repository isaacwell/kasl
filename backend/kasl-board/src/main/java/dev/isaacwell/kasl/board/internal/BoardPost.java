package dev.isaacwell.kasl.board.internal;

import dev.isaacwell.kasl.publishing.Publishable;
import dev.isaacwell.kasl.trash.Trashable;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Locale;
import org.hibernate.annotations.SQLRestriction;
import org.jspecify.annotations.Nullable;

/**
 * 게시글. 공개 상태·언어는 {@link Publishable}이, id·시각·버전은 그 위의 {@code BaseEntity}가 갖는다.
 *
 * <p>
 * {@code @SQLRestriction}이 휴지통 글을 모든 조회에서 뺀다. 파일(본문 이미지, 첨부)을 가리키는 필드는 없다: 파일은 {@code Owner.of("board-post", id)}로
 * 연결한다.
 */
@Entity
@Table(schema = "kasl", name = "board_post")
@SQLRestriction("deleted_at is null")
public class BoardPost extends Publishable implements Trashable {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "board_id", nullable = false)
    private Board board;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "category_id")
    private @Nullable BoardCategory category;

    @Column(nullable = false)
    private String title;

    @Column(nullable = false)
    private String body = "";

    /** 본문의 글자(태그를 뺀 본문). DB의 트리거가 채우고 검색 조건만 쓴다. 저장하기 전의 값은 옛 값이라 getter를 두지 않는다. */
    @Column(insertable = false, updatable = false)
    private @Nullable String bodyText;

    @Column(nullable = false)
    private int htmlSanitizerVersion;

    @Column(nullable = false)
    private boolean pinned;

    @Column
    private @Nullable Instant deletedAt;

    @Column
    private @Nullable Long deletedBy;

    /** JPA용. */
    @SuppressWarnings("NullAway.Init")
    protected BoardPost() {
        this.title = "";
    }

    /**
     * @param locale
     *            글의 언어
     * @param board
     *            글이 속한 게시판
     * @param title
     *            제목
     */
    public BoardPost(Locale locale, Board board, String title) {
        super(locale);
        this.board = board;
        this.title = title;
    }

    public Board getBoard() {
        return board;
    }

    /**
     * 분류. 없으면 {@code null}(분류가 없는 게시판이거나, 분류를 정하지 않았거나, 분류가 지워졌다).
     */
    public @Nullable BoardCategory getCategory() {
        return category;
    }

    public String getTitle() {
        return title;
    }

    /**
     * 본문의 저장본(정화된 HTML). 화면에 낼 때는 {@code HtmlBodies.render}를 거친다.
     */
    public String getBody() {
        return body;
    }

    public int getHtmlSanitizerVersion() {
        return htmlSanitizerVersion;
    }

    /**
     * 상단 고정인지. 고정한 글은 공개 목록의 맨 앞에 온다.
     */
    public boolean isPinned() {
        return pinned;
    }

    /**
     * 게시판과 분류를 정한다. 분류는 그 게시판의 것이어야 한다(서비스가 확인한다).
     */
    public void place(Board newBoard, @Nullable BoardCategory newCategory) {
        this.board = newBoard;
        this.category = newCategory;
    }

    public void changeTitle(String newTitle) {
        this.title = newTitle;
    }

    public void changePinned(boolean newPinned) {
        this.pinned = newPinned;
    }

    /**
     * 본문을 바꾼다. 값은 {@code HtmlBodies.save}가 돌려준 저장본과 정화 규칙 버전이어야 한다.
     */
    public void changeBody(String sanitizedHtml, int sanitizerVersion) {
        this.body = sanitizedHtml;
        this.htmlSanitizerVersion = sanitizerVersion;
    }

    @Override
    public @Nullable Instant getDeletedAt() {
        return deletedAt;
    }

    @Override
    public void markDeleted(Instant at, @Nullable Long by) {
        this.deletedAt = at;
        this.deletedBy = by;
    }

    public @Nullable Long getDeletedBy() {
        return deletedBy;
    }
}
