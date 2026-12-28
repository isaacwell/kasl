// KASL이 Maven 저장소에 내보내는 모든 산출물의 공통 설정: Maven Central이 요구하는 POM 정보와 서명.
// 라이브러리 모듈(dev.isaacwell.kasl.library), kasl-bom, kasl-infra-server, Gradle 플러그인(backend/gradle-plugin)이
// apply(from = …)로 이 파일 하나를 쓴다(같은 값을 네 곳에 적지 않는다).
//
// - POM: name, description, url, licenses, developers, scm, issueManagement. 저장소 주소와 개발자 이름은 공개 저장소의 값이다
//   (개발자 이름은 NOTICE의 저작권자와 같은 상호에 패키지 그룹 dev.isaacwell과 이어지는 영문 이름을 함께 적는다).
// - 서명: 환경 변수 KASL_SIGNING_KEY(ASCII armor 비밀 키)가 있을 때만 모든 출판물에 .asc를 붙인다(KASL_SIGNING_PASSWORD는 그 암호).
//   없으면 서명하지 않는다(개발 PC의 build packages, new site). 키는 저장소에 두지 않는다: 릴리스 워크플로가 비밀 값으로 넘긴다.
import org.gradle.api.publish.PublishingExtension
import org.gradle.api.publish.maven.MavenPublication
import org.gradle.plugins.signing.SigningExtension

// 공개 저장소의 주소
val kaslRepositoryUrl = "https://github.com/isaacwell/kasl"

configure<PublishingExtension> {
    publications.withType<MavenPublication>().configureEach {
        val publication = this
        pom {
            name.convention(project.provider { publication.artifactId })
            description.convention(project.provider { project.description ?: "KASL ${publication.artifactId}" })
            url.set(kaslRepositoryUrl)
            licenses {
                license {
                    name.set("Apache-2.0")
                    url.set("https://www.apache.org/licenses/LICENSE-2.0.txt")
                    distribution.set("repo")
                }
            }
            developers {
                developer {
                    id.set("isaacwell")
                    name.set("아이작웰 스튜디오 (IsaacWell Studio)")
                    url.set("https://github.com/isaacwell")
                }
            }
            scm {
                url.set(kaslRepositoryUrl)
                connection.set("scm:git:$kaslRepositoryUrl.git")
                developerConnection.set("scm:git:$kaslRepositoryUrl.git")
            }
            issueManagement {
                system.set("GitHub Issues")
                url.set("$kaslRepositoryUrl/issues")
            }
        }
    }
}

// signing 플러그인은 키가 있을 때만 붙인다. 붙어 있기만 해도 Kotlin Gradle 플러그인(backend/gradle-plugin의 kotlin-dsl)이
// 쓰지 않는 PGP 도우미 작업과 Bouncy Castle 구성(kotlinBouncyCastleConfiguration)을 더하고, 빈 캐시의 검증 파일 검사
// (--write-verification-metadata는 해석할 수 있는 구성을 모두 해석한다)가 그 버전을 요구한다. 서명 자체는 Gradle 배포판에
// 든 Bouncy Castle을 쓰므로 키가 있어도 그 구성은 해석되지 않는다
val signingKey = providers.environmentVariable("KASL_SIGNING_KEY")
if (signingKey.orNull.isNullOrBlank().not()) {
    apply(plugin = "signing")
    configure<SigningExtension> {
        useInMemoryPgpKeys(signingKey.get(), providers.environmentVariable("KASL_SIGNING_PASSWORD").orNull ?: "")
        sign(the<PublishingExtension>().publications)
    }
}
