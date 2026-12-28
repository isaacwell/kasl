package dev.isaacwell.kasl.board.aitestapp;

import dev.isaacwell.kasl.files.Owner;
import dev.isaacwell.kasl.publishing.AiAssistKind;
import dev.isaacwell.kasl.publishing.AiAssistMarks;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

/**
 * AI 모듈을 넣은 사이트 역할의 테스트용 앱: {@code kasl-ai} 없이 코어의 {@link AiAssistMarks}만 메모리로 구현해, 게시판이 저장 요청의 {@code aiAssist}를 약속대로
 * 다루는지 본다.
 */
@SpringBootApplication
public class BoardAiTestApplication {

    @Bean
    InMemoryMarks inMemoryMarks() {
        return new InMemoryMarks();
    }

    /** 메모리에 두는 AI 도움 기록(공개 표시는 AI 번역만). */
    public static final class InMemoryMarks implements AiAssistMarks {

        private final Map<Owner, AiAssistKind> marks = new LinkedHashMap<>();

        @Override
        public synchronized void mark(Owner owner, AiAssistKind kind) {
            if (marks.get(owner) != AiAssistKind.TRANSLATION) {
                marks.put(owner, kind);
            }
            if (kind == AiAssistKind.TRANSLATION) {
                marks.put(owner, kind);
            }
        }

        @Override
        public synchronized Optional<AiAssistKind> find(Owner owner) {
            return Optional.ofNullable(marks.get(owner));
        }

        @Override
        public synchronized Map<Long, AiAssistKind> findAll(String ownerType, Collection<Long> ids) {
            Map<Long, AiAssistKind> found = new LinkedHashMap<>();
            for (Long id : ids) {
                AiAssistKind kind = marks.get(Owner.of(ownerType, id));
                if (kind != null) {
                    found.put(id, kind);
                }
            }
            return found;
        }

        @Override
        public synchronized Optional<AiAssistKind> publicLabel(Owner owner) {
            return find(owner).filter(kind -> kind == AiAssistKind.TRANSLATION);
        }

        @Override
        public synchronized void clear(Owner owner) {
            marks.remove(owner);
        }

        @Override
        public synchronized void clearWriting(Owner owner) {
            if (marks.get(owner) == AiAssistKind.WRITING) {
                marks.remove(owner);
            }
        }

        /** 테스트가 서로 영향을 주지 않게 비운다. */
        public synchronized void reset() {
            marks.clear();
        }
    }
}
