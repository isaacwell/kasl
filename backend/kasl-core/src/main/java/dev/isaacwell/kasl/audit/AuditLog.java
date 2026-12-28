package dev.isaacwell.kasl.audit;

import dev.isaacwell.kasl.audit.internal.AuditContext;
import dev.isaacwell.kasl.audit.internal.AuditContextProvider;
import dev.isaacwell.kasl.audit.internal.AuditLogRepository;
import dev.isaacwell.kasl.core.internal.Json;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 감사 로그를 기록하고 조회한다.
 *
 * <p>
 * 기록은 두 가지다.
 *
 * <ul>
 * <li>{@link #record(AuditEntry)}: 업무 작업의 기록. 호출한 쪽의 트랜잭션에 함께 들어가 작업이 롤백되면 기록도 남지 않는다.
 * <li>{@link #recordInNewTransaction(AuditEntry)}: 실패 기록(로그인 실패, 권한 거부)처럼 본 작업의 결과와 관계없이 남아야 하는 기록. 별도 트랜잭션으로 바로 커밋한다.
 * </ul>
 *
 * <p>
 * IP 주소와 User-Agent는 관리자가 한 일과 {@link AuditActionType#keepsClientInfoOfNonAdmins()}가 참인 작업에만 저장한다. 회원·비회원이 한 일과 자동 처리에는
 * 저장하지 않는다.
 *
 * <p>
 * {@code app} 계정은 {@code audit_log}에 열을 지정한 INSERT와 SELECT만 할 수 있어 JPA 엔티티가 아니라 {@link JdbcClient}로 쓴다(SQL은 내부 저장소
 * {@link AuditLogRepository}). {@code id}와 {@code occurred_at}은 DB가 정한다. 그래서 기록 시각은 {@code Clock} 빈이 아니라 DB의 시각이다.
 */
public class AuditLog {

    private final AuditLogRepository repository;

    private final AuditContextProvider contextProvider;

    private final TransactionTemplate newTransaction;

    /**
     * @param jdbcClient
     *            {@code app} 계정의 연결
     * @param transactionManager
     *            앱의 트랜잭션 관리자. 업무 코드와 같은 관리자여야 같은 트랜잭션에 들어간다
     * @param contextProvider
     *            지금의 행위자와 요청 정보
     */
    public AuditLog(JdbcClient jdbcClient, PlatformTransactionManager transactionManager,
            AuditContextProvider contextProvider) {
        this.repository = new AuditLogRepository(jdbcClient);
        this.contextProvider = contextProvider;
        this.newTransaction = new TransactionTemplate(transactionManager);
        this.newTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /**
     * 업무 작업을 호출한 쪽과 <b>같은 트랜잭션</b>에 기록한다. 작업이 롤백되면 기록도 남지 않는다.
     *
     * <p>
     * 진행 중인 트랜잭션이 없으면 거부한다. 트랜잭션 없이 기록하면 기록만 따로 커밋되어, 작업은 실패했는데 "했다"는 기록이 남을 수 있다. 실수로 {@code @Transactional}을 빠뜨린 것을
     * 바로 알 수 있게 예외를 던진다. 작업과 따로 남겨야 하는 기록은 {@link #recordInNewTransaction(AuditEntry)}를 쓴다.
     *
     * @return 기록의 id
     * @throws IllegalStateException
     *             진행 중인 트랜잭션이 없을 때
     */
    public long record(AuditEntry entry) {
        if (!TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("AuditLog.record는 트랜잭션 안에서 불러야 합니다(작업과 같은 트랜잭션에 기록). "
                    + "작업과 따로 남길 기록은 recordInNewTransaction을 쓰세요: " + entry.action()
                            .code());
        }
        return insert(entry);
    }

    /**
     * <b>별도 트랜잭션</b>({@code REQUIRES_NEW})으로 기록하고 바로 커밋한다. 호출한 쪽의 트랜잭션이 롤백되어도 남는다.
     *
     * <p>
     * 로그인 실패, 권한 거부 같은 실패 기록과, 응답 직전에 남기는 개인정보 열람 기록, 트랜잭션을 스스로 나눠 쓰는 서버 명령의 실행 기록에 쓴다. 연결을 하나 더 쓰므로 업무 작업의 기록에는 쓰지
     * 않는다.
     *
     * @return 기록의 id
     */
    public long recordInNewTransaction(AuditEntry entry) {
        Long id = newTransaction.execute(status -> insert(entry));
        if (id == null) {
            throw new IllegalStateException("감사 기록의 id를 받지 못했습니다");
        }
        return id;
    }

    /**
     * 조건에 맞는 기록을 최신 순(id 내림차순)으로 한 쪽 읽는다. 정렬은 바꿀 수 없다({@code pageable}의 정렬은 무시한다).
     */
    public Page<AuditRecord> find(AuditLogQuery query, Pageable pageable) {
        return repository.find(query, pageable);
    }

    /**
     * id로 기록 하나를 읽는다. 파기됐거나 없으면 비어 있다.
     */
    public Optional<AuditRecord> findById(long id) {
        return repository.findById(id);
    }

    /**
     * 조건에 맞는 기록의 수.
     */
    public long count(AuditLogQuery query) {
        return repository.count(query);
    }

    /**
     * 지금 감사 로그에 한 번이라도 나온 작업 종류 코드(이름순). 조회 화면의 필터가 쓴다.
     *
     * <p>
     * 작업 종류는 코어·선택 모듈·사이트의 enum에 흩어져 있어 한곳에서 셀 수 없으므로 기록에서 읽는다. 행을 다 훑지 않도록 {@code (action, occurred_at)} 인덱스를 값마다 한 번씩
     * 건너뛰며 읽는다.
     */
    public List<String> distinctActions() {
        return repository.distinctActions();
    }

    /**
     * 지금 감사 로그에 한 번이라도 나온 대상 종류(이름순). {@code (target_type, target_id)} 인덱스를 값마다 한 번씩 건너뛰며 읽는다.
     */
    public List<String> distinctTargetTypes() {
        return repository.distinctTargetTypes();
    }

    /**
     * 지금 감사 로그에 나온 자동 처리의 이름들(이름순). 행위자를 표시 이름으로 찾을 때 쓴다.
     */
    public List<String> distinctSystemActorNames() {
        return repository.distinctSystemActorNames();
    }

    private long insert(AuditEntry entry) {
        AuditContext context = contextProvider.current();
        AuditActor actor = entry.actor() != null ? entry.actor() : context.actor();
        AuditScope.Scope scope = AuditScope.current();
        AuditChannel channel = entry.channel() != null
                ? entry.channel()
                : scope != null ? scope.channel() : context.channel();
        Map<String, @Nullable Object> merged = new LinkedHashMap<>();
        if (scope != null) {
            merged.putAll(scope.detail());
        }
        merged.putAll(entry.detail());
        String detail = merged.isEmpty() ? null : Json.write(merged);
        // 회원과 비회원이 한 일에는 접속지를 남기지 않는다. 남기는 작업은 작업 종류가 스스로 밝힌 것뿐이다.
        boolean keepsClientInfo = actor.type() == AuditActorType.ADMIN || entry.action()
                .keepsClientInfoOfNonAdmins();
        return repository.insert(entry, actor, channel, detail, keepsClientInfo ? context.ip() : null,
                keepsClientInfo ? context.userAgent() : null);
    }
}
