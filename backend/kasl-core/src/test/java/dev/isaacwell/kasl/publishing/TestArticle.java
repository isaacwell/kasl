package dev.isaacwell.kasl.publishing;

import dev.isaacwell.kasl.trash.Trashable;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Locale;
import org.hibernate.annotations.SQLRestriction;
import org.jspecify.annotations.Nullable;

/**
 * 공개 상태와 휴지통이 있는 테스트용 글.
 */
@Entity
@Table(name = "test_article")
@SQLRestriction("deleted_at is null")
public class TestArticle extends Publishable implements Trashable {

    @Column(nullable = false)
    private String title;

    @Column
    private @Nullable String slug;

    @Column(nullable = false)
    private String body = "";

    @Column(nullable = false)
    private int htmlSanitizerVersion;

    @Column
    private @Nullable Instant deletedAt;

    @Column
    private @Nullable Long deletedBy;

    protected TestArticle() {
        this.title = "";
    }

    public TestArticle(String title) {
        super(Locale.KOREAN);
        this.title = title;
    }

    public TestArticle(Locale locale, String title) {
        super(locale);
        this.title = title;
    }

    public String getTitle() {
        return title;
    }

    public String getBody() {
        return body;
    }

    public int getHtmlSanitizerVersion() {
        return htmlSanitizerVersion;
    }

    public void changeBody(String html, int sanitizerVersion) {
        this.body = html;
        this.htmlSanitizerVersion = sanitizerVersion;
    }

    public void changeSlug(@Nullable String newSlug) {
        this.slug = newSlug;
    }

    public @Nullable String getSlug() {
        return slug;
    }

    @Override
    public @Nullable Instant getDeletedAt() {
        return deletedAt;
    }

    public @Nullable Long getDeletedBy() {
        return deletedBy;
    }

    @Override
    public void markDeleted(Instant at, @Nullable Long by) {
        this.deletedAt = at;
        this.deletedBy = by;
    }
}
