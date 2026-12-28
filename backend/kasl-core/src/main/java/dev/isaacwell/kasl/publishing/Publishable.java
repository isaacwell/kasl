package dev.isaacwell.kasl.publishing;

import dev.isaacwell.kasl.core.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.MappedSuperclass;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * 공개 상태가 있는 글의 상위 클래스: 공개 상태, 게시 시각, 예약 시각, 언어, 번역 묶음.
 *
 * <p>
 * 테이블에는 {@link BaseEntity}의 열에 더해 아래 열이 있어야 한다.
 *
 * <pre>
 * status text NOT NULL,          -- DRAFT / SCHEDULED / PUBLISHED / HIDDEN (CHECK로 묶는다)
 * published_at timestamptz,
 * scheduled_at timestamptz,
 * locale text NOT NULL,
 * translation_group_id uuid
 * </pre>
 *
 * <p>
 * <b>상태는 엔티티에서 직접 바꿀 수 없다.</b> {@link Publishing#change}와 {@link Publishing#schedule}만 바꾼다. 상태가 바뀔 때 함께 일어나야 하는 일(설명 없는
 * 이미지 검사, 파일 공개 범위, 감사 기록, 복원 뒤 다시 적용 기록)을 기능마다 다시 쓰지 않게 하고, 빠뜨릴 수 없게 하기 위해서다.
 *
 * <p>
 * 글은 언어마다 따로 만든다. 같은 글의 번역끼리는 번역 묶음 값이 같고, 공개 상태는 언어마다 따로다.
 */
@MappedSuperclass
public abstract class Publishable extends BaseEntity {

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PublishStatus status = PublishStatus.DRAFT;

    @Column
    private @Nullable Instant publishedAt;

    @Column
    private @Nullable Instant scheduledAt;

    @Column(nullable = false, updatable = false)
    private String locale;

    @Column
    private @Nullable UUID translationGroupId;

    /**
     * JPA용. 기능 코드는 언어를 받는 생성자를 쓴다.
     */
    protected Publishable() {
        this.locale = Locale.KOREAN.toLanguageTag();
    }

    /**
     * @param locale
     *            글의 언어. 만든 뒤에는 바꾸지 않는다(다른 언어의 글은 새 글이다)
     */
    protected Publishable(Locale locale) {
        this.locale = locale.toLanguageTag();
    }

    /**
     * 공개 상태.
     */
    public PublishStatus getStatus() {
        return status;
    }

    /**
     * 처음 공개한 시각. 공개한 적이 없으면 {@code null}. 숨겼다가 다시 공개해도 바뀌지 않는다(목록의 날짜가 흔들리지 않게).
     */
    public @Nullable Instant getPublishedAt() {
        return publishedAt;
    }

    /**
     * 공개하기로 예약한 시각. 예약 상태가 아니면 {@code null}.
     */
    public @Nullable Instant getScheduledAt() {
        return scheduledAt;
    }

    /**
     * 글의 언어(BCP 47, 예: {@code ko}, {@code zh-Hans}).
     */
    public String getLocale() {
        return locale;
    }

    /**
     * 번역 묶음. 번역이 없으면 {@code null}.
     */
    public @Nullable UUID getTranslationGroupId() {
        return translationGroupId;
    }

    /**
     * 번역 묶음에 넣는다("번역 만들기"가 원문과 새 글에 같은 값을 준다).
     */
    public void joinTranslationGroup(UUID groupId) {
        this.translationGroupId = groupId;
    }

    /**
     * 방문자에게 보이는 상태인지.
     */
    public boolean isPublished() {
        return status == PublishStatus.PUBLISHED;
    }

    void applyStatus(PublishStatus newStatus, @Nullable Instant newPublishedAt, @Nullable Instant newScheduledAt) {
        this.status = newStatus;
        this.publishedAt = newPublishedAt;
        this.scheduledAt = newScheduledAt;
    }
}
