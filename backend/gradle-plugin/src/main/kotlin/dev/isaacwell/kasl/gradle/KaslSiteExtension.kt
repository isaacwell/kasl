package dev.isaacwell.kasl.gradle

import org.gradle.api.Action
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.provider.SetProperty
import org.gradle.api.tasks.Nested

/**
 * 사이트 빌드의 설정(`kasl { … }`). 기본값은 템플릿으로 만든 사이트의 폴더 구조(`backend/`, `frontend/`)에 맞춰져 있어
 * 보통은 아무것도 적지 않는다.
 */
abstract class KaslSiteExtension {
    /** 프론트 폴더. 기본 `../frontend`. 폴더가 없으면 프론트에 걸린 작업은 건너뛴다. */
    abstract val frontendDir: DirectoryProperty

    /**
     * jar를 만들 때 프론트를 빌드할지(`npm run build`). 기본 `true`.
     * 끄면 이미 있는 `dist/`를 그대로 넣는다(프론트를 다른 도구가 빌드하는 저장소용).
     */
    abstract val frontendBuild: Property<Boolean>

    /** 프론트 빌드용 사이트 설정을 읽는 기본 설정 파일. 기본 `src/main/resources/application.yaml`. */
    abstract val siteYaml: RegularFileProperty

    /** 플러그인이 만들어 넣는 계약 테스트의 설정. */
    @get:Nested
    abstract val siteTests: KaslSiteTestsSpec

    /** `kasl { siteTests { exclude("architecture") } }` */
    fun siteTests(action: Action<in KaslSiteTestsSpec>) {
        action.execute(siteTests)
    }

    /** 허용 라이선스 목록 검사의 예외. */
    @get:Nested
    abstract val licenses: KaslLicensesSpec

    /** `kasl { licenses { allow("group:name", "사유") } }` */
    fun licenses(action: Action<in KaslLicensesSpec>) {
        action.execute(licenses)
    }
}

/**
 * 계약 테스트 생성(`generateKaslSiteTests`)의 설정. 빼는 이름은 [SiteContract]의 `id`다:
 * `startup`, `architecture`, `openapi`, `permissions`, `personal-data`.
 */
abstract class KaslSiteTestsSpec {
    /** 만들지 않을 계약 테스트의 이름. */
    abstract val excludes: SetProperty<String>

    /** 계약 테스트를 만들지 않는다. 이유를 빌드 파일의 주석에 적어 둔다. */
    fun exclude(vararg ids: String) {
        excludes.addAll(*ids)
    }
}
