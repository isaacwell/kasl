package dev.isaacwell.kasl.retention.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.retention.HoldSnapshotSource;
import dev.isaacwell.kasl.retention.RetentionHoldCandidate;
import dev.isaacwell.kasl.retention.RetentionHoldTargetSearch;
import dev.isaacwell.kasl.retention.HoldTargetReauth;
import dev.isaacwell.kasl.retention.RetentionHoldType;
import dev.isaacwell.kasl.retention.RetentionHoldOperations;
import dev.isaacwell.kasl.test.TestHoldSnapshots;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 보류 대상 찾기: 등록한 종류는 그 종류에 묶인 찾기로 찾는다. 찾기 없는 종류는 공개 API로 만들 수 없다.
 */
class RetentionHoldTargetsTest {

    private static final HoldSnapshotSource NO_SNAPSHOT = TestHoldSnapshots.none();

    private static RetentionHoldTargets createTargets(RetentionHoldOperations holds) {
        JdbcClient jdbcClient = mock(JdbcClient.class);
        return new RetentionHoldTargets(holds, List::of, jdbcClient);
    }

    /** 받은 말을 적어 두고 정한 결과를 돌려주는 찾기. */
    private static RetentionHoldTargetSearch createSearch(List<String> queries, RetentionHoldCandidate... found) {
        return new RetentionHoldTargetSearch() {

            @Override
            public PageResponse<RetentionHoldCandidate> search(String query, PageRequestParams page) {
                queries.add(query);
                return PageResponse.of(List.of(found), page, found.length);
            }

            @Override
            public Optional<RetentionHoldCandidate> find(long id) {
                return Optional.empty();
            }
        };
    }

    @Nested
    @DisplayName("requiresReauth 테스트")
    class RequiresReauthTest {

        @Test
        @DisplayName("종류를 등록할 때 정한 대로 답한다")
        void requiresReauth_registeredTypes_followsRegistration() {
            // Given
            RetentionHoldOperations holds = mock(RetentionHoldOperations.class);
            when(holds.types()).thenReturn(List.of(RetentionHoldType.of("visit", "site.visit.name",
                    HoldTargetReauth.NOT_REQUIRED, createSearch(new ArrayList<>()), NO_SNAPSHOT),
                    RetentionHoldType.of(
                            "counsel", "site.counsel.name", HoldTargetReauth.REQUIRED, createSearch(new ArrayList<>()),
                            NO_SNAPSHOT)));
            RetentionHoldTargets targets = createTargets(holds);

            // When
            List<Boolean> required = List.of(targets.requiresReauth("visit"), targets.requiresReauth("counsel"));

            // Then
            assertThat(required).containsExactly(false, true);
        }
    }

    @Nested
    @DisplayName("requireDistinctTypes 테스트")
    class RequireDistinctTypesTest {

        @ParameterizedTest
        @ValueSource(strings = {"counsel", RetentionHoldOperations.ACCESS_LOG_TYPE})
        @DisplayName("등록한 이름이 겹치거나 KASL이 스스로 넣는 이름이면 거부한다")
        void requireDistinctTypes_takenName_throws(String name) {
            // Given
            List<RetentionHoldType> types = List.of(RetentionHoldType.of("counsel", "site.counsel.name",
                    HoldTargetReauth.NOT_REQUIRED, createSearch(new ArrayList<>()), NO_SNAPSHOT),
                    RetentionHoldType.of(name, "site.visit.name", HoldTargetReauth.NOT_REQUIRED,
                            createSearch(new ArrayList<>()), NO_SNAPSHOT));

            // When, Then
            assertThatThrownBy(() -> RetentionHoldTargets.requireDistinctTypes(types))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining(name);
        }
    }

    @Nested
    @DisplayName("search 테스트")
    class SearchTest {

        @Test
        @DisplayName("등록한 종류는 그 종류에 묶인 찾기에 앞뒤 공백을 뗀 말을 넘기고, 다른 종류의 찾기는 부르지 않는다")
        void search_registeredType_usesBoundSearch() {
            // Given
            List<String> visitQueries = new ArrayList<>();
            List<String> counselQueries = new ArrayList<>();
            RetentionHoldType visit = RetentionHoldType.of("visit", "site.visit.name", HoldTargetReauth.NOT_REQUIRED,
                    createSearch(visitQueries,
                            new RetentionHoldCandidate(7, "방문 신청", null, null, null, null)),
                    NO_SNAPSHOT);
            RetentionHoldType counsel = RetentionHoldType.of("counsel", "site.counsel.name", HoldTargetReauth.REQUIRED,
                    createSearch(counselQueries), NO_SNAPSHOT);
            RetentionHoldOperations holds = mock(RetentionHoldOperations.class);
            when(holds.types()).thenReturn(List.of(counsel, visit));
            RetentionHoldTargets targets = createTargets(holds);

            // When
            List<RetentionHoldCandidate> found = targets.search("visit", "  홍길동 ", PageRequestParams.first())
                    .items();

            // Then
            assertThat(found).extracting(RetentionHoldCandidate::id)
                    .containsExactly(7L);
            assertThat(visitQueries).containsExactly("홍길동");
            assertThat(counselQueries).isEmpty();
        }

        @Test
        @DisplayName("보류를 걸 수 없는 종류는 찾지 않고 404로 답한다")
        void search_unknownType_throwsNotFound() {
            // Given
            RetentionHoldOperations holds = mock(RetentionHoldOperations.class);
            when(holds.types())
                    .thenReturn(List.of(RetentionHoldType.of("visit", "site.visit.name", HoldTargetReauth.NOT_REQUIRED,
                            createSearch(new ArrayList<>()), NO_SNAPSHOT)));
            RetentionHoldTargets targets = createTargets(holds);

            // When / Then
            assertThatThrownBy(() -> targets.search("counsel", "홍길동", PageRequestParams.first()))
                    .isInstanceOf(NotFoundException.class);
        }
    }
}
