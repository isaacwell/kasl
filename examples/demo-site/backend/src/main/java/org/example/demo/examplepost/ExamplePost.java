package org.example.demo.examplepost;

import dev.isaacwell.kasl.publishing.Publishable;
import dev.isaacwell.kasl.trash.Trashable;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Locale;
import org.hibernate.annotations.SQLRestriction;
import org.jspecify.annotations.Nullable;

/**
 * 견본 게시물. 공개 상태·언어는 {@link Publishable}이, id·시각·버전은 그 위의 {@code BaseEntity}가 갖는다.
 *
 * <p>
 * {@code @SQLRestriction}이 휴지통 글을 모든 조회에서 뺀다. 파일(본문 이미지, 첨부)을 가리키는 필드는 없다: 파일은 {@code Owner.of("example-post", id)}로
 * 연결한다.
 *
 * <p>
 * 행사 날짜({@code startsOn}·{@code endsOn})와 장소({@code venue})는 기본 게시판에 없는 이 기능만의 필드다. 날짜는 시각이 없는 {@link LocalDate}라 시간대에
 * 따라 하루가 밀리지 않는다.
 */
@Entity
@Table(name = "example_post")
@SQLRestriction("deleted_at is null")
public class ExamplePost extends Publishable implements Trashable {

    @Column(nullable = false)
    private String title;

    @Column(nullable = false)
    private String body = "";

    @Column(nullable = false)
    private int htmlSanitizerVersion;

    @Column(nullable = false)
    private LocalDate startsOn;

    /** 비어 있으면 하루 행사다. */
    @Column
    private @Nullable LocalDate endsOn;

    @Column(nullable = false)
    private String venue;

    @Column
    private @Nullable Instant deletedAt;

    @Column
    private @Nullable Long deletedBy;

    /** JPA용. */
    protected ExamplePost() {
        this.title = "";
        this.startsOn = LocalDate.EPOCH;
        this.venue = "";
    }

    /**
     * @param locale
     *            글의 언어
     * @param title
     *            제목
     * @param startsOn
     *            행사 시작일
     * @param endsOn
     *            행사 종료일. 하루 행사면 {@code null}
     * @param venue
     *            행사 장소
     */
    public ExamplePost(Locale locale, String title, LocalDate startsOn, @Nullable LocalDate endsOn, String venue) {
        super(locale);
        this.title = title;
        this.startsOn = startsOn;
        this.endsOn = endsOn;
        this.venue = venue;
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

    public LocalDate getStartsOn() {
        return startsOn;
    }

    /**
     * 행사 종료일. 하루 행사면 {@code null}이다.
     */
    public @Nullable LocalDate getEndsOn() {
        return endsOn;
    }

    public String getVenue() {
        return venue;
    }

    public void changeTitle(String newTitle) {
        this.title = newTitle;
    }

    /**
     * 행사 날짜와 장소를 바꾼다. 종료일이 시작일보다 앞서지 않는지는 서비스가 먼저 본다(DB의 제약도 막는다).
     */
    public void changeEvent(LocalDate newStartsOn, @Nullable LocalDate newEndsOn, String newVenue) {
        this.startsOn = newStartsOn;
        this.endsOn = newEndsOn;
        this.venue = newVenue;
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
