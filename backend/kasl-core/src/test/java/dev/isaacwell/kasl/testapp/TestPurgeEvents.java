package dev.isaacwell.kasl.testapp;

import dev.isaacwell.kasl.publishing.ContentPurgedEvent;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.springframework.context.event.EventListener;

/**
 * 테스트용: 글의 영구 삭제 알림({@link ContentPurgedEvent})을 받아 둔다. 댓글처럼 글 밖에 딸린 것을 가진 모듈이 듣는 것과 같은 자리다.
 */
public class TestPurgeEvents {

    private final List<ContentPurgedEvent> received = new CopyOnWriteArrayList<>();

    @EventListener
    void on(ContentPurgedEvent event) {
        received.add(event);
    }

    /** 받은 알림(받은 순서). */
    public List<ContentPurgedEvent> received() {
        return List.copyOf(received);
    }

    /** 받은 알림을 비운다. */
    public void clear() {
        received.clear();
    }
}
