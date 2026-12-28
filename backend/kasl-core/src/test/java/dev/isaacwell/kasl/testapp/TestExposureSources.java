package dev.isaacwell.kasl.testapp;

import dev.isaacwell.kasl.exposure.ExposureAuthorNotifier;
import dev.isaacwell.kasl.exposure.ExposureDeletion;
import dev.isaacwell.kasl.exposure.ExposureSource;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import org.jspecify.annotations.Nullable;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 테스트용 노출 점검 출처: 글이 없고, {@link #FAILING}을 켜면 점검 중에 오류를 낸다(한 종류의 실패가 다른 종류를 막지 않는지 본다).
 */
@Configuration(proxyBeanMethods = false)
public class TestExposureSources {

    /** 글을 지웠다고 회원에게 알린 것(회원 id, 종류 이름의 키, 쓴 때). 쓴 테스트가 비운다. */
    public static final List<String> NOTIFIED = new CopyOnWriteArrayList<>();

    /** 켜면 {@code scan}이 오류를 낸다. 쓴 테스트가 끈다. */
    public static final AtomicBoolean FAILING = new AtomicBoolean();

    /** 테스트용 출처의 종류 이름. */
    public static final String TYPE = "test-exposure-source";

    @Bean
    ExposureSource testExposureSource() {
        return new ExposureSource() {

            @Override
            public String type() {
                return TYPE;
            }

            @Override
            public String nameKey() {
                return "test.exposure-note.delete-notice";
            }

            @Override
            public List<Item> scan(long afterId, int limit) {
                if (FAILING.get()) {
                    throw new IllegalStateException("시험용 점검 실패");
                }
                return List.of();
            }

            @Override
            public @Nullable String hide(long id) {
                return null;
            }

            @Override
            public void unhide(long id, @Nullable String before) {
                // 가릴 글이 없다
            }

            @Override
            public TargetState state(long id) {
                return TargetState.GONE;
            }

            @Override
            public ExposureDeletion deletion() {
                return ExposureDeletion.onScreen(id -> "/test-exposure/" + id);
            }

            @Override
            public boolean adminEditable() {
                return false;
            }
        };
    }

    /** 관리 화면이 없어 노출 점검 화면에서 지우는 출처. 글은 {@link Notes}에 둔다. */
    @Bean
    ExposureSource testExposureNotes() {
        return new Notes();
    }

    /** 회원 모듈 대신 받은 알림을 모아 두는 것. */
    @Bean
    ExposureAuthorNotifier testExposureAuthorNotifier() {
        return (memberId, kindNameKey, writtenAt) -> NOTIFIED.add(memberId + " " + kindNameKey + " " + writtenAt);
    }

    /** 메모리에 둔 글. 삭제에는 테스트 메뉴의 삭제 권한이 있어야 하고, 지운 뒤에도 되돌릴 수 있다고 알린다. */
    public static final class Notes implements ExposureSource, ExposureDeletion.OnFindings {

        /** 종류 이름. */
        public static final String TYPE = "test-exposure-note";

        /** 글의 id → 상태. 쓴 테스트가 비운다. */
        public static final Map<Long, TargetState> STATES = new ConcurrentHashMap<>();

        /** 글의 id → 쓴 회원과 쓴 때. 없는 글은 회원이 쓴 글이 아니다. 쓴 테스트가 비운다. */
        public static final Map<Long, ExposureDeletion.Author> AUTHORS = new ConcurrentHashMap<>();

        /** 켜면 {@code delete}가 글을 남긴 채 돌아온다(잘못 만든 기능). 쓴 테스트가 끈다. */
        public static final AtomicBoolean DELETE_NOTHING = new AtomicBoolean();

        @Override
        public String type() {
            return TYPE;
        }

        @Override
        public String nameKey() {
            return "test.exposure-note.delete-notice";
        }

        @Override
        public List<Item> scan(long afterId, int limit) {
            return STATES.entrySet()
                    .stream()
                    .filter(entry -> entry.getKey() > afterId && entry.getValue() == TargetState.VISIBLE)
                    .sorted(Map.Entry.comparingByKey())
                    .limit(limit)
                    .map(entry -> new Item(entry.getKey(), "메모", Map.of("body", "900101-1234560")))
                    .toList();
        }

        @Override
        public ExposureDeletion.@Nullable Content content(long id) {
            return STATES.getOrDefault(id, TargetState.GONE) == TargetState.GONE
                    ? null
                    : new ExposureDeletion.Content("메모", "번호는 900101-1234560");
        }

        @Override
        public @Nullable String hide(long id) {
            STATES.put(id, TargetState.HIDDEN);
            return null;
        }

        @Override
        public void unhide(long id, @Nullable String before) {
            STATES.put(id, TargetState.VISIBLE);
        }

        @Override
        public TargetState state(long id) {
            return STATES.getOrDefault(id, TargetState.GONE);
        }

        @Override
        public ExposureDeletion deletion() {
            return this;
        }

        @Override
        public boolean adminEditable() {
            return false;
        }

        @Override
        public String menu() {
            return TestAdminFeatures.MENU;
        }

        @Override
        public boolean restorable() {
            return true;
        }

        @Override
        public String noticeKey() {
            return "test.exposure-note.delete-notice";
        }

        @Override
        public ExposureDeletion.@Nullable Author author(long id) {
            return AUTHORS.get(id);
        }

        @Override
        public void delete(long id) {
            if (!DELETE_NOTHING.get()) {
                STATES.remove(id);
            }
        }
    }
}
