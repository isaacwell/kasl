package dev.isaacwell.kasl.publishing.internal;

import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.audit.AuditChannel;
import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.files.SavedBody;
import dev.isaacwell.kasl.html.HtmlSanitizer;
import dev.isaacwell.kasl.html.SanitizedHtml;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.publishing.ContentAuditAction;
import dev.isaacwell.kasl.publishing.ContentTypes;
import dev.isaacwell.kasl.publishing.InitialContent;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 앱을 시작할 때 {@link InitialContent}의 처음 내용을 저장한다.
 *
 * <p>
 * {@code migrate} 모드가 아니라 앱에서 하는 이유: {@code migrate} 모드는 테이블의 구조를 변경하는 계정({@code migrator})만 가지고 사이트의 빈과 정화기, 감사 로그 없이
 * 실행된다. 처음 내용은 구조가 아니라 자료이므로, 관리자가 저장할 때와 같은 계정({@code app})과 같은 정화 규칙으로 저장하고 감사 로그를 남긴다.
 */
public class InitialContents implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(InitialContents.class);

    /** 감사 로그의 행위자 이름. */
    static final String ACTOR = "initial-content";

    /** 앱이 여럿일 때 처음 내용을 하나만 저장하게 하는 권고 잠금("kasl" + "init"). */
    private static final long LOCK = 0x6B61736C_696E6974L;

    private final List<InitialContent> contents;

    private final ContentTypes types;

    private final KaslLocales locales;

    private final HtmlSanitizer sanitizer;

    private final AuditLog auditLog;

    private final JdbcClient jdbcClient;

    private final TransactionTemplate transaction;

    /**
     * @param contents
     *            사이트가 등록한 처음 내용
     * @param types
     *            등록된 콘텐츠 종류
     * @param locales
     *            사이트가 사용하는 언어
     * @param sanitizer
     *            HTML 정화
     * @param auditLog
     *            감사 로그
     * @param jdbcClient
     *            잠금을 얻는 DB
     * @param transactionManager
     *            언어판 하나를 저장하는 트랜잭션
     */
    public InitialContents(List<InitialContent> contents, ContentTypes types, KaslLocales locales,
            HtmlSanitizer sanitizer, AuditLog auditLog, JdbcClient jdbcClient,
            PlatformTransactionManager transactionManager) {
        this.contents = List.copyOf(contents);
        this.types = types;
        this.locales = locales;
        this.sanitizer = sanitizer;
        this.auditLog = auditLog;
        this.jdbcClient = jdbcClient;
        this.transaction = new TransactionTemplate(transactionManager);
    }

    @Override
    public void run(ApplicationArguments args) {
        createMissing();
    }

    /**
     * 저장한 적이 없는 언어판에만 처음 내용을 저장한다.
     *
     * @return 이번에 저장한 언어판의 수
     * @throws IllegalStateException
     *             처음 내용의 선언이 잘못되었을 때. 이미 저장한 언어판이어도 확인하므로 개발할 때 드러난다
     */
    public int createMissing() {
        int created = 0;
        for (InitialContent content : contents) {
            for (Map.Entry<InitialContent.Page, SavedBody> page : prepare(content).entrySet()) {
                if (Boolean.TRUE.equals(transaction.execute(status -> create(content, page.getKey(), page
                        .getValue())))) {
                    created++;
                }
            }
        }
        return created;
    }

    private Map<InitialContent.Page, SavedBody> prepare(InitialContent content) {
        String type = content.type();
        if (types.find(type)
                .isEmpty()) {
            throw new IllegalStateException("처음 내용의 콘텐츠 종류를 등록하지 않았습니다(ContentType 빈): " + type);
        }
        Map<InitialContent.Page, SavedBody> pages = new LinkedHashMap<>();
        Set<Locale> seen = new HashSet<>();
        for (InitialContent.Page page : content.pages()) {
            String name = type + " " + page.locale()
                    .toLanguageTag();
            if (locales.find(page.locale()
                    .toLanguageTag())
                    .isEmpty()) {
                throw new IllegalStateException("처음 내용의 언어를 사이트가 사용하지 않습니다(kasl.i18n): " + name);
            }
            if (!seen.add(page.locale())) {
                throw new IllegalStateException("처음 내용에 같은 언어판이 두 번 있습니다: " + name);
            }
            SanitizedHtml sanitized = sanitizer.sanitize(page.html());
            if (!sanitized.clean()) {
                throw new IllegalStateException("처음 내용의 본문을 저장할 수 없습니다: " + name + ", 문제 " + sanitized.issues()
                        .keySet());
            }
            if (!sanitized.fileIds()
                    .isEmpty() || sanitized.droppedImages() > 0) {
                throw new IllegalStateException("처음 내용의 본문에는 이미지를 넣을 수 없습니다. 이미지는 관리자 화면에서 올립니다: " + name);
            }
            pages.put(page, new SavedBody(sanitized.html(), sanitized.version()));
        }
        return pages;
    }

    private boolean create(InitialContent content, InitialContent.Page page, SavedBody body) {
        jdbcClient.sql("SELECT pg_advisory_xact_lock(:key)")
                .param("key", LOCK)
                .query((result, rowNumber) -> 0)
                .single();
        if (content.exists(page.locale())) {
            return false;
        }
        long id = content.create(page, body);
        String locale = page.locale()
                .toLanguageTag();
        if (!content.exists(page.locale())) {
            // 저장한 것을 찾지 못하는 선언이면 앱을 시작할 때마다 같은 글이 늘어난다
            throw new IllegalStateException(
                    "처음 내용을 저장했지만 exists가 찾지 못합니다. exists와 create가 같은 언어판을 다루는지 확인하세요: " + content
                            .type() + " " + locale);
        }
        auditLog.record(AuditEntry.builder(ContentAuditAction.INITIAL)
                .actor(AuditActor.system(ACTOR))
                .channel(AuditChannel.SYSTEM)
                .target(content.type(), id, page.title())
                .detail("locale", locale)
                .build());
        log.info("처음 내용을 등록했습니다: {} {}", content.type(), locale);
        return true;
    }
}
