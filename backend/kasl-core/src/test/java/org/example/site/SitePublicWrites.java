package org.example.site;

import dev.isaacwell.kasl.core.TestNote;
import dev.isaacwell.kasl.core.TestNoteRepository;
import dev.isaacwell.kasl.security.PublicWrite;
import dev.isaacwell.kasl.security.PublicWriteData;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import org.jspecify.annotations.Nullable;
import org.springframework.context.annotation.Import;
import org.springframework.core.task.AsyncTaskExecutor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * 사이트가 둔 비회원 쓰기 API.
 */
@Import({SitePublicWrites.Echo.class, SitePublicWrites.Relay.class, SitePublicWrites.NotStored.class})
public class SitePublicWrites {

    /** 받은 글의 길이를 돌려주는 주소. 1분에 3번, 하루 5번, 본문 1KB. */
    public static final String ECHO = "/api/public/site/echo";

    /** 받은 요청을 {@link #ECHO}로 넘기는 주소. */
    public static final String RELAY = "/api/public/site/relay";

    /** 저장하지 않는다고 선언하고 DB에 쓰려 하는 주소. */
    public static final String NOT_STORED = "/api/public/site/not-stored";

    @RestController
    public static class Echo {

        private final AtomicInteger count = new AtomicInteger();

        @PublicWrite(kind = "echo", limit = 3, windowMinutes = 1, dailyLimit = 5, data = PublicWriteData.NOT_STORED, maxBodyKb = 1)
        @PostMapping(ECHO)
        ResponseEntity<String> echo(@Valid @RequestBody(required = false) @Nullable EchoRequest request) {
            count.incrementAndGet();
            String text = request == null ? null : request.text();
            return ResponseEntity.ok()
                    .cacheControl(CacheControl.maxAge(java.time.Duration.ofHours(1))
                            .cachePublic())
                    .body(text == null ? "-" : String.valueOf(text.length()));
        }

        /** 같은 자리의 읽기는 선언 없이 둔다. */
        @GetMapping(ECHO)
        String read() {
            return "읽기";
        }

        /** 처리기가 불린 횟수. */
        public int count() {
            return count.get();
        }

        /** 센 것을 비운다. */
        public void reset() {
            count.set(0);
        }
    }

    /** 보낸 글. */
    public record EchoRequest(@Size(max = 2000) @Nullable String text) {
    }

    @Controller
    public static class Relay {

        @PublicWrite(kind = "relay", limit = 60, windowMinutes = 1, dailyLimit = 5000, data = PublicWriteData.NOT_STORED)
        @PostMapping(RELAY)
        String relay(@Valid @RequestBody EchoRequest request) {
            return "forward:" + ECHO;
        }
    }

    /** DB에 쓰는 방법. */
    public enum How {
        READ, JDBC, JPA_SAVE, JPA_CHANGE, NEW_TRANSACTION, ASYNC, MEMBERS_ONLY
    }

    /** 고른 방법. */
    public record HowRequest(@NotNull How how) {
    }

    @RestController
    public static class NotStored {

        private static final String INSERT = "INSERT INTO site.test_note (title, created_at, updated_at, version) VALUES ('비회원 쓰기', now(), now(), 0)";

        private final JdbcClient jdbc;

        private final TestNoteRepository notes;

        private final PlatformTransactionManager transactions;

        private final AsyncTaskExecutor executor;

        NotStored(JdbcClient jdbc, TestNoteRepository notes, PlatformTransactionManager transactions,
                AsyncTaskExecutor executor) {
            this.jdbc = jdbc;
            this.notes = notes;
            this.transactions = transactions;
            this.executor = executor;
        }

        @PublicWrite(kind = "not-stored", limit = 60, windowMinutes = 1, dailyLimit = 5000, data = PublicWriteData.NOT_STORED)
        @PostMapping(NOT_STORED)
        long write(@Valid @RequestBody HowRequest request) {
            TransactionTemplate transaction = new TransactionTemplate(transactions);
            switch (request.how()) {
                case READ -> {
                    return notes.count();
                }
                case JDBC -> insert();
                case JPA_SAVE -> notes.save(new TestNote("비회원 쓰기"));
                case JPA_CHANGE -> transaction.executeWithoutResult(status -> notes.findAll()
                        .forEach(note -> note.changeTitle("바꿈")));
                case NEW_TRANSACTION -> {
                    transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
                    transaction.executeWithoutResult(status -> insert());
                }
                case ASYNC -> CompletableFuture.runAsync(this::insert, executor)
                        .join();
                case MEMBERS_ONLY -> {
                    return jdbc.sql("SELECT count(*) FROM site.test_member_note")
                            .query(Long.class)
                            .single();
                }
            }
            return -1;
        }

        private void insert() {
            jdbc.sql(INSERT)
                    .update();
        }
    }
}
