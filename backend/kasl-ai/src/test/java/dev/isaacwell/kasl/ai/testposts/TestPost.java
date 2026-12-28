package dev.isaacwell.kasl.ai.testposts;

import dev.isaacwell.kasl.publishing.Publishable;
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
@Table(name = "test_post")
@SQLRestriction("deleted_at is null")
public class TestPost extends Publishable implements Trashable {

    @Column(nullable = false)
    private String title;

    @Column(nullable = false)
    private String body = "";

    @Column(nullable = false)
    private int htmlSanitizerVersion;

    @Column
    private @Nullable Instant deletedAt;

    @Column
    private @Nullable Long deletedBy;

    protected TestPost() {
        this.title = "";
    }

    public TestPost(Locale locale, String title) {
        super(locale);
        this.title = title;
    }

    public String getTitle() {
        return title;
    }

    public String getBody() {
        return body;
    }

    public void changeBody(String html, int sanitizerVersion) {
        this.body = html;
        this.htmlSanitizerVersion = sanitizerVersion;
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
