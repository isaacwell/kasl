package dev.isaacwell.kasl.newsite;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** 도메인에서 Java 패키지 만들기와 패키지 검증. */
class SitePackagesTest {

    @Nested
    @DisplayName("fromDomain 테스트")
    class FromDomainTest {

        @ParameterizedTest(name = "{0} + {1} → {2}")
        @CsvSource({
                // 실제 도메인: 뒤집기만 한다(사이트 코드를 덧붙이지 않는다)
                "myorg.or.kr, church, kr.or.myorg", "www.myorg.or.kr, church, kr.or.myorg",
                "youth.myorg.or.kr, church, kr.or.myorg.youth", "my-church.or.kr, church, kr.or.my_church",
                "2026expo.kr, church, kr._2026expo", "114.myorg.kr, church, kr.myorg._114",
                "new.myorg.kr, church, kr.myorg.new_", "true.kr, church, kr.true_", "church.no, church, no.church",
                "xn--3e0b707e.kr, church, kr.xn__3e0b707e", "a--b.kr, church, kr.a__b", "1-a.kr, church, kr._1_a",
                "www.kr, church, kr.www", "con.myorg.kr, church, kr.myorg.con_",
                "lpt1.myorg.kr, church, kr.myorg.lpt1_",
                // 개발용 도메인: 뒤집고 사이트 코드를 덧붙인다(끝 세그먼트가 사이트 코드면 덧붙이지 않는다)
                "example.org, church, org.example.church", "church.example.org, church, org.example.church",
                "www.example.org, church, org.example.church", "site.test, church, test.site.church",
                "example.or.kr, church, kr.or.example.church", "example.org, demo, org.example.demo",
                "myorg.local, church, local.myorg.church", "nas.home.arpa, church, arpa.home.nas.church",
                "example.no, church, no.example.church", "example.org, con, org.example.con_"})
        @DisplayName("도메인을 뒤집고 세그먼트를 Java 낱말로 바꾸며, 개발용 도메인이면 사이트 코드를 덧붙인다")
        void fromDomain_domain_derivesPackage(String domain, String code, String expected) {
            // When
            SitePackages.Derived derived = SitePackages.fromDomain(domain, code);

            // Then
            assertThat(derived.packageName()).isEqualTo(expected);
            assertThat(SitePackages.packageError(derived.packageName(), false)).isNull();
            assertThat(SiteQuestions.validate(SiteQuestions.PACKAGE_NAME, derived.packageName())).isNull();
        }

        @Test
        @DisplayName("개발용 도메인이면 만든 패키지 안내에 개발용 도메인 경고를, 국제화 도메인이면 그 사정을 함께 내고, 명령줄에는 덮어쓰는 법을 더한다")
        void fromDomain_developmentAndIdn_addsNotices() {
            // When
            SitePackages.Derived development = SitePackages.fromDomain("example.org", "church");
            SitePackages.Derived idn = SitePackages.fromDomain("xn--3e0b707e.kr", "church");
            SitePackages.Derived real = SitePackages.fromDomain("myorg.or.kr", "church");

            // Then
            assertThat(development.notices()).hasSize(2);
            assertThat(development.notices()
                    .get(1)).contains("개발용 도메인")
                    .doesNotContain("--set");
            assertThat(development.commandNotices()).hasSize(2)
                    .last()
                    .asString()
                    .contains("개발용 도메인", "--set package_name=");
            assertThat(idn.notices()).hasSize(2);
            assertThat(idn.notices()
                    .get(1)).contains("국제화 도메인")
                    .doesNotContain("--set");
            assertThat(real.commandNotices()).isEqualTo(real.notices());
            assertThat(real.notices()).containsExactly("Java 패키지: kr.or.myorg (도메인에서 만들었습니다)");
        }

        @ParameterizedTest
        @ValueSource(strings = {"kasl.isaacwell.dev", "sub.kasl.isaacwell.dev", "example.java", "myorg.javax",
                "192.0.2.1", "203.0.113.1"})
        @DisplayName("KASL·Java 표준의 패키지가 되거나 IP 주소 모양이면 만들지 않고 --set package_name을 안내한다")
        void fromDomain_forbiddenOrIp_throwsInvalid(String domain) {
            // When, Then
            assertThatThrownBy(() -> SitePackages.fromDomain(domain, "church"))
                    .isInstanceOfSatisfying(NewSiteException.class, e -> {
                        assertThat(e.exitCode()).isEqualTo(NewSiteException.INVALID);
                        assertThat(e.getMessage()).contains("--set package_name=");
                    });
        }

        @Test
        @DisplayName("만든 패키지가 정확히 100자면 받고 101자면 거부한다")
        void fromDomain_lengthBoundary_rejectsOver100() {
            // Given: a(60자).b(n자).kr → kr.b….a…, 길이 3 + n + 1 + 60
            String exact = "a".repeat(60) + "." + "b".repeat(36) + ".kr";
            String overDomain = "a".repeat(60) + "." + "b".repeat(37) + ".kr";

            // When
            SitePackages.Derived derived = SitePackages.fromDomain(exact, "church");

            // Then
            assertThat(derived.packageName()).hasSize(SitePackages.MAX_LENGTH);
            assertThatThrownBy(() -> SitePackages.fromDomain(overDomain, "church"))
                    .isInstanceOfSatisfying(NewSiteException.class, e -> assertThat(e.getMessage()).contains("100자까지"));
        }

        @Test
        @DisplayName("도메인 검증을 지난 무작위 도메인은 늘 검증을 지나는 패키지가 되거나 정해진 이유(IP 모양, 길이, 금지 패키지)로만 거부된다 (고정 시드)")
        void fromDomain_randomValidDomains_validOrKnownRejection() {
            // Given
            Random random = new Random(20261220L);
            String letters = "abcdefghijklmnopqrstuvwxyz0123456789";
            List<String> problems = new ArrayList<>();

            // When
            for (int round = 0; round < 5000; round++) {
                int labels = 2 + random.nextInt(4);
                List<String> parts = new ArrayList<>();
                for (int label = 0; label < labels; label++) {
                    int length = 1 + random.nextInt(random.nextInt(10) == 0 ? 63 : 8);
                    StringBuilder part = new StringBuilder();
                    for (int i = 0; i < length; i++) {
                        boolean edge = i == 0 || i == length - 1;
                        part.append(!edge && random.nextInt(6) == 0
                                ? '-'
                                : letters.charAt(random.nextInt(letters
                                        .length())));
                    }
                    parts.add(random.nextInt(30) == 0
                            ? List.of("www", "con", "class", "example", "xn--3e0b", "_")
                                    .get(random.nextInt(5))
                            : part.toString());
                }
                String domain = String.join(".", parts);
                if (SiteQuestions.validate(SiteQuestions.SITE_DOMAIN, domain) != null) {
                    continue;
                }
                try {
                    String name = SitePackages.fromDomain(domain, "church")
                            .packageName();
                    if (SiteQuestions.validate(SiteQuestions.PACKAGE_NAME, name) != null) {
                        problems.add(domain + " → " + name);
                    }
                } catch (NewSiteException e) {
                    String message = String.valueOf(e.getMessage());
                    if (!message.contains("IP 주소 모양") && !message.contains("100자까지") && !message.contains(
                            "사용할 수 없습니다 (")) {
                        problems.add(domain + ": " + message);
                    }
                }
            }

            // Then
            assertThat(problems).isEmpty();
        }
    }

    @Nested
    @DisplayName("packageError 테스트")
    class PackageErrorTest {

        @ParameterizedTest
        @ValueSource(strings = {"kr.or.church", "kr._2026expo", "no.example", "org.yes.on", "kr.or.church_2",
                "kr.xn__3e0b707e", "kr.example.new_"})
        @DisplayName("밑줄로 시작하는 낱말과 YAML 낱말(yes·no·on·off)이 든 패키지는 받는다")
        void packageError_goodName_null(String name) {
            // When, Then
            assertThat(SitePackages.packageError(name, false)).isNull();
        }

        @ParameterizedTest
        @CsvSource({"org._.site, Java에서 특별한 뜻", "org.example.class, Java에서 특별한 뜻", "org.var.site, Java에서 특별한 뜻",
                "org.con.site, Windows의 장치 이름", "org.com9.site, Windows의 장치 이름", "dev.isaacwell.kasl, 사용할 수 없습니다",
                "dev.isaacwell.kasl.site, 사용할 수 없습니다", "java.site, 사용할 수 없습니다", "javax.site, 사용할 수 없습니다",
                "kr.1church, 패키지 이름 형식", "Kr.church, 패키지 이름 형식", "kr..church, 패키지 이름 형식",
                "church, 패키지 이름 형식"})
        @DisplayName("예약어·Windows 장치 이름·프레임워크와 Java 표준 패키지·형식에 맞지 않는 이름은 거부한다(변환하지 않는다)")
        void packageError_badName_message(String name, String message) {
            // When, Then
            assertThat(SitePackages.packageError(name, false)).contains(message);
        }

        @Test
        @DisplayName("낱말 하나는 이미 있는 사이트의 group을 읽을 때만 받는다")
        void packageError_singleSegment_dependsOnFlag() {
            // When, Then
            assertThat(SitePackages.packageError("church", true)).isNull();
            assertThat(SitePackages.packageError("javaapp", true)).isNull();
            assertThat(SitePackages.packageError("java", true)).contains("사용할 수 없습니다");
        }
    }
}
