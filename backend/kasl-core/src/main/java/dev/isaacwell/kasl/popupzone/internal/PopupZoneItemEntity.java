package dev.isaacwell.kasl.popupzone.internal;

import dev.isaacwell.kasl.core.BaseEntity;
import dev.isaacwell.kasl.core.Sortable;
import dev.isaacwell.kasl.popupzone.PopupZonePlacement;
import dev.isaacwell.kasl.popupzone.PopupZoneState;
import dev.isaacwell.kasl.trash.Trashable;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import org.hibernate.annotations.SQLRestriction;
import org.jspecify.annotations.Nullable;

/**
 * 팝업존 공지 하나. 정렬 목록형이다: 공개 상태는 없고(게시 기간이 대신한다) 관리자가 순서를 정하며, 지우면 휴지통으로 간다.
 *
 * <p>
 * 이미지는 필드로 두지 않고 {@code Owner.of("popup-zone", id)}의 {@code image} 자리에 연결한다.
 */
@Entity
@Table(schema = "kasl", name = "popup_zone_item")
@SQLRestriction("deleted_at is null")
public class PopupZoneItemEntity extends BaseEntity implements Trashable, Sortable {

    @Column(nullable = false)
    private String title;

    @Column
    private @Nullable String bodyText;

    @Column
    private @Nullable String linkUrl;

    @Column(nullable = false)
    private boolean newWindow;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PopupZonePlacement placement;

    @Column(nullable = false, updatable = false)
    private String locale;

    @Column(nullable = false)
    private Instant startsAt;

    @Column
    private @Nullable Instant endsAt;

    @Column(nullable = false)
    private int sortOrder;

    @Column
    private @Nullable Instant deletedAt;

    @Column
    private @Nullable Long deletedBy;

    /** JPA용. */
    protected PopupZoneItemEntity() {
        this.title = "";
        this.placement = PopupZonePlacement.TOP;
        this.locale = "ko";
        this.startsAt = Instant.EPOCH;
    }

    /**
     * @param locale
     *            공지의 언어(BCP 47). 만든 뒤에는 바꾸지 않는다
     * @param sortOrder
     *            목록에서의 순서. 새 공지는 맨 끝에 둔다
     */
    public PopupZoneItemEntity(String locale, String title, PopupZonePlacement placement, Instant startsAt,
            int sortOrder) {
        this.locale = locale;
        this.title = title;
        this.placement = placement;
        this.startsAt = startsAt;
        this.sortOrder = sortOrder;
    }

    public String getTitle() {
        return title;
    }

    public @Nullable String getBodyText() {
        return bodyText;
    }

    public @Nullable String getLinkUrl() {
        return linkUrl;
    }

    public boolean isNewWindow() {
        return newWindow;
    }

    public PopupZonePlacement getPlacement() {
        return placement;
    }

    public String getLocale() {
        return locale;
    }

    public Instant getStartsAt() {
        return startsAt;
    }

    public @Nullable Instant getEndsAt() {
        return endsAt;
    }

    /**
     * 내용과 게시 기간을 바꾼다.
     */
    public void change(String newTitle, @Nullable String newBodyText,
            @Nullable String newLinkUrl, boolean opensNewWindow, PopupZonePlacement newPlacement, Instant newStartsAt,
            @Nullable Instant newEndsAt) {
        this.title = newTitle;
        this.bodyText = newBodyText;
        this.linkUrl = newLinkUrl;
        this.newWindow = opensNewWindow;
        this.placement = newPlacement;
        this.startsAt = newStartsAt;
        this.endsAt = newEndsAt;
    }

    /**
     * 그 시각의 게시 상태. 시작 시각은 포함하고 끝 시각은 포함하지 않는다.
     */
    public PopupZoneState stateAt(Instant now) {
        if (now.isBefore(startsAt)) {
            return PopupZoneState.SCHEDULED;
        }
        Instant end = endsAt;
        if (end != null && !now.isBefore(end)) {
            return PopupZoneState.ENDED;
        }
        return PopupZoneState.ACTIVE;
    }

    @Override
    public int getSortOrder() {
        return sortOrder;
    }

    @Override
    public void changeSortOrder(int newSortOrder) {
        this.sortOrder = newSortOrder;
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
