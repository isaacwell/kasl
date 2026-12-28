package dev.isaacwell.kasl.member.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * DB에 두는 IP 해시. 페퍼는 지어낸 값이고 주소는 문서용 대역이다.
 */
class MemberIpHasherTest {

    private static final String PEPPER = "test-pepper-not-real-0123456789-abcdef";

    private static final String OLD_PEPPER = "old-test-pepper-not-real-0123456789-abc";

    @Nested
    @DisplayName("hash 테스트")
    class HashTest {

        @Test
        @DisplayName("같은 값이라도 페퍼가 다르면 해시가 다르다(키 없이는 주소를 넣어 보아 맞힐 수 없다)")
        void hash_differentPepper_differs() {
            // Given
            MemberIpHasher first = new MemberIpHasher(PEPPER, List.of());
            MemberIpHasher second = new MemberIpHasher(OLD_PEPPER, List.of());

            // When
            String hash = first.hash(MemberIpHasher.LOGIN, "203.0.113.7");

            // Then
            assertThat(hash).matches("[0-9a-f]{64}")
                    .isNotEqualTo(second.hash(MemberIpHasher.LOGIN, "203.0.113.7"));
        }

        @Test
        @DisplayName("같은 값이라도 용도가 다르면 해시가 다르다(다른 용도의 기록과 서로 잇지 못한다)")
        void hash_differentPurpose_differs() {
            // Given
            MemberIpHasher hasher = new MemberIpHasher(PEPPER, List.of());

            // When
            String login = hasher.hash(MemberIpHasher.LOGIN, "203.0.113.7");

            // Then
            assertThat(login).isNotEqualTo(hasher.hash("other", "203.0.113.7"));
        }
    }

    @Nested
    @DisplayName("candidates 테스트")
    class CandidatesTest {

        @Test
        @DisplayName("예전 페퍼를 남겨 두면 그 페퍼로 만든 해시도 후보에 들고, 지금 페퍼의 해시가 맨 앞이다")
        void candidates_withPreviousPepper_includesOldHashAfterCurrent() {
            // Given
            MemberIpHasher before = new MemberIpHasher(OLD_PEPPER, List.of());
            MemberIpHasher after = new MemberIpHasher(PEPPER, List.of(OLD_PEPPER));

            // When
            List<String> candidates = after.candidates(MemberIpHasher.LOGIN, "7:203.0.113.7");

            // Then
            assertThat(candidates).containsExactly(after.hash(MemberIpHasher.LOGIN, "7:203.0.113.7"), before.hash(
                    MemberIpHasher.LOGIN, "7:203.0.113.7"));
        }
    }

    @Nested
    @DisplayName("unit 테스트")
    class UnitTest {

        @Test
        @DisplayName("IPv4는 주소 하나, IPv6는 /64 대역을 방문자 하나의 단위로 본다")
        void unit_ipv4AndIpv6_returnsAddressOrPrefix() {
            // Given
            String ipv6 = "2001:db8:1:2:aaaa:bbbb:cccc:dddd";

            // When
            List<String> units = List.of(MemberIpHasher.unit("203.0.113.7"), MemberIpHasher.unit(ipv6));

            // Then
            assertThat(units).containsExactly("203.0.113.7", "2001:db8:1:2::/64");
        }
    }
}
