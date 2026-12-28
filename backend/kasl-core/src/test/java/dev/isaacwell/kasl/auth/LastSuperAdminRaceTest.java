package dev.isaacwell.kasl.auth;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.auth.internal.AdminAuthentication;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.TestAdmin;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 마지막 최고관리자 보호가 동시에 온 두 요청에서도 지켜지는지.
 *
 * <p>
 * 최고관리자 둘이 같은 순간에 서로를 중지(또는 강등)하면, 두 트랜잭션이 모두 상대가 남아 있다고 보고 커밋해 최고관리자가 하나도 남지 않을 수 있다.
 *
 * <p>
 * 순서는 래치로 강제한다. 첫 트랜잭션이 상대를 중지하고 <b>커밋하지 않은 채</b> 멈춰 있는 동안 둘째 트랜잭션을 돌린다. 첫 트랜잭션은 둘째가 끝났거나(보호가 없을 때) 둘째가 잠금을 기다리는 것이 DB에
 * 보일 때(보호가 있을 때) 커밋한다. 어느 쪽이든 순서가 정해져 있고, 시간에 따라 달라지는 것은 실패를 알리는 상한뿐이다.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class LastSuperAdminRaceTest {

    private static final Duration LIMIT = Duration.ofSeconds(30);

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private AdminAccounts accounts;

    @Autowired
    private AdminRoles roles;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void cleanUp() {
        AuthTestSupport.cleanUp();
        clock.reset();
    }

    private static JdbcClient db() {
        return JdbcClient.create(KaslPostgres.shared()
                .database()
                .superuserDataSource());
    }

    private static void actAs(TestAdmin admin) {
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(new AdminAuthentication(admin.id(), admin.username()));
        SecurityContextHolder.setContext(context);
    }

    private static boolean someoneWaitsForLock() {
        return db().sql("SELECT count(*) FROM pg_locks WHERE NOT granted")
                .query(Long.class)
                .single() > 0;
    }

    private static long activeSuperAdmins(long superRoleId) {
        return db().sql("SELECT count(*) FROM kasl.admin_user WHERE admin_role_id = :role AND status <> 'DISABLED'")
                .param("role", superRoleId)
                .query(Long.class)
                .single();
    }

    /**
     * 두 관리자가 동시에 서로에게 같은 일을 한다. 첫째는 일을 하고 커밋 전에 멈추고, 그동안 둘째가 돈다.
     *
     * @return 두 작업의 결과(성공이면 {@code "ok"}, 마지막 최고관리자 보호에 걸렸으면 {@code "last-super-admin"})
     */
    private List<String> runAgainstEachOther(TestAdmin first, TestAdmin second, Consumer<TestAdmin> actionOnTarget) {
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);
        CountDownLatch firstActed = new CountDownLatch(1);
        CountDownLatch secondFinished = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<String> firstResult = executor.submit(() -> {
                actAs(first);
                try {
                    return transaction.execute(status -> {
                        actionOnTarget.accept(second);
                        firstActed.countDown();
                        waitUntilSecondFinishedOrBlocked(secondFinished);
                        return "ok";
                    });
                } catch (ConflictException e) {
                    return "last-super-admin";
                } finally {
                    firstActed.countDown();
                    SecurityContextHolder.clearContext();
                }
            });
            Future<String> secondResult = executor.submit(() -> {
                actAs(second);
                try {
                    if (!firstActed.await(LIMIT.toSeconds(), TimeUnit.SECONDS)) {
                        throw new IllegalStateException("첫 트랜잭션이 일을 하지 않았습니다");
                    }
                    transaction.executeWithoutResult(status -> actionOnTarget.accept(first));
                    return "ok";
                } catch (ConflictException e) {
                    return "last-super-admin";
                } finally {
                    secondFinished.countDown();
                    SecurityContextHolder.clearContext();
                }
            });
            return List.of(firstResult.get(LIMIT.toSeconds() * 2, TimeUnit.SECONDS),
                    secondResult.get(LIMIT.toSeconds() * 2, TimeUnit.SECONDS));
        } catch (InterruptedException e) {
            Thread.currentThread()
                    .interrupt();
            throw new IllegalStateException(e);
        } catch (ExecutionException | TimeoutException e) {
            throw new IllegalStateException(e);
        } finally {
            executor.shutdownNow();
        }
    }

    /** 둘째가 끝났거나(보호가 없다), 둘째가 잠금을 기다리는 것이 DB에 보일 때(보호가 있다)까지 커밋을 미룬다. */
    private static void waitUntilSecondFinishedOrBlocked(CountDownLatch secondFinished) {
        long deadline = System.nanoTime() + LIMIT.toNanos();
        try {
            while (!secondFinished.await(20, TimeUnit.MILLISECONDS)) {
                if (someoneWaitsForLock()) {
                    return;
                }
                if (System.nanoTime() > deadline) {
                    throw new IllegalStateException("둘째 트랜잭션이 끝나지도 잠금을 기다리지도 않습니다");
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread()
                    .interrupt();
            throw new IllegalStateException(e);
        }
    }

    @Nested
    @DisplayName("suspend 테스트")
    class SuspendTest {

        @Test
        @DisplayName("최고관리자 둘이 동시에 서로를 중지해도 최고관리자가 하나는 남는다")
        void suspend_twoSuperAdminsSuspendEachOther_oneRemains() {
            // Given
            TestAdmin first = admins.createSuperAdmin();
            TestAdmin second = admins.createSuperAdmin();

            // When
            runAgainstEachOther(first, second, target -> accounts.suspend(target.id(), "동시 중지 시험"));

            // Then
            assertThat(activeSuperAdmins(first.roleId())).isEqualTo(1);
        }

        @Test
        @DisplayName("동시에 서로를 중지하면 먼저 한 쪽은 되고 나중 쪽은 마지막 최고관리자 보호(409)에 걸린다")
        void suspend_twoSuperAdminsSuspendEachOther_secondRejected() {
            // Given
            TestAdmin first = admins.createSuperAdmin();
            TestAdmin second = admins.createSuperAdmin();

            // When
            List<String> results = runAgainstEachOther(first, second,
                    target -> accounts.suspend(target.id(), "동시 중지 시험"));

            // Then
            assertThat(results).containsExactly("ok", "last-super-admin");
        }
    }

    @Nested
    @DisplayName("changeRole 테스트")
    class ChangeRoleTest {

        @Test
        @DisplayName("최고관리자 둘이 동시에 서로를 다른 역할로 바꿔도 최고관리자가 하나는 남는다")
        void changeRole_twoSuperAdminsDemoteEachOther_oneRemains() {
            // Given
            TestAdmin first = admins.createSuperAdmin();
            TestAdmin second = admins.createSuperAdmin();
            long editorRoleId = roles.create("편집자", null, Set.of(), "테스트")
                    .id();

            // When
            runAgainstEachOther(first, second,
                    target -> accounts.changeRole(target.id(), editorRoleId, "동시 강등 시험"));

            // Then
            assertThat(activeSuperAdmins(first.roleId())).isEqualTo(1);
        }

        @Test
        @DisplayName("한쪽은 상대를 중지하고 다른 쪽은 상대를 강등해도 최고관리자가 하나는 남는다")
        void changeRole_oneSuspendsOtherDemotes_oneRemains() {
            // Given
            TestAdmin first = admins.createSuperAdmin();
            TestAdmin second = admins.createSuperAdmin();
            long editorRoleId = roles.create("편집자", null, Set.of(), "테스트")
                    .id();

            // When
            runAgainstEachOther(first, second, target -> {
                if (target.id() == second.id()) {
                    accounts.suspend(target.id(), "동시 시험");
                } else {
                    accounts.changeRole(target.id(), editorRoleId, "동시 시험");
                }
            });

            // Then
            assertThat(activeSuperAdmins(first.roleId())).isEqualTo(1);
        }
    }
}
