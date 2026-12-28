package dev.isaacwell.kasl.publishing;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.Locale;

/**
 * 회원만 보는 콘텐츠 종류의 테스트 글. 공개 상태가 있고 휴지통은 쓰지 않는다.
 */
@Entity
@Table(name = "test_member_note")
public class TestMemberNote extends Publishable {

    @Column(nullable = false)
    private String title;

    protected TestMemberNote() {
        this.title = "";
    }

    public TestMemberNote(String title) {
        super(Locale.KOREAN);
        this.title = title;
    }

    public String getTitle() {
        return title;
    }
}
