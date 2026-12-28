package dev.isaacwell.kasl.core;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/**
 * {@link BaseEntity}를 테스트하는 엔티티. 스키마를 적지 않았으므로 기본 스키마({@code site})의 테이블을 쓴다.
 */
@Entity
@Table(name = "test_note")
public class TestNote extends BaseEntity {

    @Column(nullable = false)
    private String title;

    protected TestNote() {
        this.title = "";
    }

    public TestNote(String title) {
        this.title = title;
    }

    public String getTitle() {
        return title;
    }

    public void changeTitle(String title) {
        this.title = title;
    }
}
