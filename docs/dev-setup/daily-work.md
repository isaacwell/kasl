# 일상 작업

OS 문서([linux.md](linux.md), [macos.md](macos.md), [windows.md](windows.md))로 개발 환경 준비를 끝까지 마친 뒤에 확인하는 문서입니다. 커밋 전 할 일, KASL 저장소에서 레시피의 검사를 실행하는 법, 공개 API와 템플릿을 변경할 때의 약속, 의존성을 변경할 때, OS 확인과 전체 검사, 자주 막히는 곳입니다. 명령마다의 한 줄 설명은 [commands.md](commands.md)에 있습니다.

검사는 세 단으로 나눕니다.

| 단 | 명령 | 어디에서, 언제 |
| --- | --- | --- |
| 일상 | `./kasl-repo format` → `./kasl-repo build`와 아래 "바꾼 것에 맞는 검사" | 모든 개발 PC에서 push하기 전에. Windows·macOS도 `build` 통과는 필수입니다 |
| OS 확인 | `./kasl-repo check os` (아래 "OS 확인") | 실제 Windows·macOS PC에서 OS에 닿는 코드를 수정했을 때, 새 PC를 준비했을 때, 마이너 릴리스 전 |
| 전체 | `./kasl-repo check all` (아래 "전체 검사") | 리눅스에서. 누가 언제 실행하는지는 아래 "전체 검사" |

전체 검사는 CI(`.github/workflows/ci.yml`)가 PR마다 실행합니다. push하기 전에 직접 실행해 보려면 리눅스에서 `./kasl-repo check all`을 사용합니다(CI의 지금 상태는 [docs/status.md](../status.md)의 "CI와 릴리스" 줄).

개발용 명령은 저장소 루트의 실행 스크립트 `./kasl-repo <동사> [하위 명령] [인자…]`로 실행합니다(Java 도구). 목록은 `./kasl-repo help`, 명령의 자세한 사용법은 `./kasl-repo help <명령>`입니다. Windows PowerShell에서는 `./kasl-repo`를 `.\kasl-repo.cmd`로, `./gradlew`를 `.\gradlew.bat`로 바꿔 읽습니다(명령 프롬프트는 `kasl-repo`).

## 커밋하기 전에

```
./kasl-repo format   # ① 포맷: 백엔드(./gradlew spotlessApply) 뒤에 프론트(npm run format, 코어 작업 공간과 데모)
./kasl-repo build    # ② 검사: 백엔드(./gradlew build) 뒤에 프론트(npm --prefix frontend run check)
```

나눠 실행하려면 `./kasl-repo format backend|frontend`, `./kasl-repo build backend|frontend`를 사용합니다. 프론트 검사는 `build backend`가 다시 만든 API 타입을 보도록 그 뒤에 실행됩니다. 테스트만 다시 실행할 때는 `./kasl-repo test unit backend --tests '*Policy*'`처럼 뒤의 인자를 Gradle에 넘깁니다.

포맷 명령은 저장소의 설정 파일대로 수정하므로 IDE에서 수정한 파일도 같은 결과가 됩니다.

변경한 것에 맞는 검사를 추가합니다.

| 변경한 것 | 더 실행할 검사 |
| --- | --- |
| 화면 | `./kasl-repo test ui core --project=webkit`(엔진 하나, 출력을 그대로 보여 줌). 프로젝트를 주지 않으면 Chromium, `--all-engines`면 세 엔진을 엔진마다 따로 함께, `demo`도 같습니다. 여러 화면이 함께 사용하는 코드를 수정했으면 관련 테스트 파일만 Firefox·WebKit으로도 바로 실행합니다(예: `./kasl-repo test ui core --project=webkit e2e/<파일>`). 전체 검사의 기본은 Chromium이라 거기서는 드러나지 않습니다. 브라우저는 컨테이너 |
| 백엔드와 화면이 함께 맞물리는 흐름 | `./kasl-repo test e2e demo`(기본 Chromium, `--all-engines`면 세 엔진) |
| API(컨트롤러, DTO) | `./kasl-repo build backend`(또는 `build`)가 코어·데모의 API 타입을 다시 만들고 변경되면 알립니다. 변경된 파일을 함께 커밋합니다 |
| 사이트 코드가 사용할 수 있는 Java 타입·멤버, 프론트 export, `kasl.*` 설정 | `./kasl-repo build`가 사이트용 API 목록(`scripts/public-api/`)을 다시 만들고 변경되면 알립니다. 목록만 확인하려면 `./kasl-repo update public-api`입니다. 변경된 목록을 함께 커밋하고 `./kasl-repo check public-api`를 실행합니다(아래 "사이트용 API 목록") |
| 스키마 변경 SQL | `./kasl-repo check schema-sql` |
| SQL을 조립하는 코드, 외부 명령 실행 등 정적 분석 규칙(semgrep)에 걸릴 수 있는 Java·TS 코드, Containerfile, 사이트 템플릿의 워크플로 | `./kasl-repo check code` (셸 스크립트의 shellcheck는 `check deploy`가 확인합니다) |
| 새 사이트의 템플릿 원본(`tools/kasl-new-site/src/main/site-template`), 데모와 템플릿이 함께 사용하는 프론트 파일(설정 래퍼 파일, 소개 페이지 샘플), KASL이 관리하는 파일의 원본 | `./kasl-repo test new-site`. 한쪽을 수정하면 다른 쪽도 똑같이 수정합니다. 템플릿을 수정했으면 이 버전의 업그레이드 안내(`tools/kasl-devtools/src/main/resources/kasl/upgrade/<버전>.txt`)도 작성합니다(아래 "공개 API와 템플릿을 바꿀 때의 약속") |
| 배포 파일, 서버 스크립트 | `./kasl-repo check deploy` |
| 공개할 문서나 파일 | `./kasl-repo check leaks` (새 파일을 아직 추적하지 않았으면 `--with-untracked`, push 전에는 `--commits origin/main..HEAD`) |

전체 검사 `./kasl-repo check all`은 리눅스에서 실행합니다(아래 "전체 검사"). Windows·macOS PC에서는 전체 검사 대신 `./kasl-repo check os`를 실행합니다(아래 "OS 확인").

실패를 숨기지 않습니다. 테스트를 삭제하거나 비활성화하지 않고, 다시 실행해서 통과시키지 않습니다(재시도 0회). 수정하지 못했으면 무엇이 왜 실패하는지 알립니다.

## 레시피의 검사를 KASL 저장소에서 돌리기

레시피([docs/recipes/](../recipes/README.md))는 사이트 프로젝트의 명령(`./kasl`)으로 기재되어 있습니다. 기능을 추가한 뒤의 검사 순서는 [docs/recipes/checks.md](../recipes/checks.md)에 있고, KASL 저장소에서 데모 사이트(`examples/demo-site`)에 기능을 추가하거나 수정할 때는 아래처럼 바꿔 읽습니다.

| 레시피의 명령 | KASL 저장소에서 |
| --- | --- |
| 사이트의 `./kasl format` | `./kasl-repo format` |
| 사이트의 `./kasl build` | `./kasl-repo build`. API 타입은 `./kasl-repo build backend`가 코어·선택 모듈·데모의 것을 모두 다시 만듭니다(데모의 `build-settings.ts`도). 변경되면 끝에 알리므로 함께 커밋합니다 |
| 사이트의 `./kasl build frontend` | `./kasl-repo build frontend`(코어 패키지와 데모) |
| 사이트의 `./kasl start`·`status`·`stop`·`dev` | `./kasl-repo demo start`·`demo status`·`demo stop`·`demo dev` |
| 사이트의 `./kasl test e2e` | `./kasl-repo test e2e demo` |
| (사이트에는 없습니다) 가짜 API로 실행되는 화면 E2E | `./kasl-repo test ui core`, `./kasl-repo test ui demo`. 한 엔진만은 `./kasl-repo test ui core --project=webkit`, `./kasl-repo test ui demo --project=webkit --project=public-webkit` |
| 사이트의 `./kasl check all` | 위 "바꾼 것에 맞는 검사"를 실행합니다. 모두 한 번에는 `./kasl-repo check all`(아래 "전체 검사") |

데모와 템플릿 원본(`tools/kasl-new-site/src/main/site-template/`)이 함께 사용하는 파일은 `./kasl-repo test new-site` ①이 같은지 확인합니다. 프론트 설정 래퍼 파일(`eslint.config.js`·`prettier.config.js`·`stylelint.config.js`·`vitest.config.ts`), 고정 페이지 샘플(`src/pages/about/AboutPage.tsx`), `new-feature` 스킬입니다. 한쪽을 수정하면 다른 쪽도 똑같이 수정합니다.

## 공개 API와 템플릿을 바꿀 때의 약속

KASL 저장소에서 사이트에 닿는 것을 변경할 때 지키는 것입니다. 사이트 쪽에서 버전을 업그레이드하는 순서는 [docs/site-guide/upgrade.md](../site-guide/upgrade.md)에 있습니다.

- **템플릿 원본**(`tools/kasl-new-site/src/main/site-template/`)을 변경하면 이미 만든 사이트는 KASL이 관리하는 파일 밖의 변경을 받지 못합니다. 그 버전의 업그레이드 안내(`tools/kasl-devtools/src/main/resources/kasl/upgrade/<버전>.txt`)에 사이트가 할 일을 작성합니다. `./kasl-repo test new-site` ①-3이 템플릿 지문을 직전 릴리스(`scripts/skeleton-released.txt`)와 비교해, 변경되었는데 이 버전의 안내가 없으면 실패합니다. 릴리스할 때 `./kasl-repo release freeze <버전>`이 그 버전의 지문을 한 줄 추가합니다(첫 릴리스 전에는 비어 있고 검사는 지금 지문을 표시하고 건너뜁니다).
- 안내 파일의 형식: `#` 주석, 첫 항목 앞의 머리글, 항목 `== required|advice <제목>`, 본문, 검사 `? <검사> <인자…>`. 검사는 `exists`, `absent`, `contains`, `not-contains`, `yaml-key`, `json-value`, `gradle-min`입니다(경로는 사이트 루트 기준, `*`·`**` glob 가능). 형식의 원본은 `kasl-devtools`의 `UpgradeNotes`입니다.
- **KASL이 관리하는 파일**을 변경하면 사이트의 `./kasl upgrade`가 덮어쓰므로 안내가 필요 없습니다. 레시피(`docs/recipes/`)와 사이트 안내(`docs/site-guide/`)도 KASL이 관리하는 파일(사이트의 `.claude/kasl/docs/`)입니다. 이 두 폴더의 링크는 사본 안이면 그대로, 밖이면 "KASL 저장소 `docs/…`"로 변경되므로 사본에서도 읽히게 작성합니다(`DocLinksTest`가 사본의 링크도 확인합니다). 덮어쓸 수 있는 빈과 덮어쓰기 자리의 뜻을 변경하면 안내에 작성합니다.
- 코드 변환 도구(OpenRewrite 등)는 사용하지 않습니다. 1.0.0부터는 사이트가 사용하는 API를 변경할 때 옛 API를 다음 메이저 버전까지 남깁니다. Spring이나 React 같은 외부 프레임워크에서 호환되지 않는 변경이 생기면 같은 메이저 버전에서도 남기지 못할 수 있고, 이때는 사이트가 할 일을 업그레이드 안내에 작성합니다. **사이트가 사용하는 API**는 레시피(`docs/recipes/`)와 사이트 안내(`docs/site-guide/`)가 사용하라고 안내한 Java 타입과 프론트 export, 그리고 덮어쓸 수 있는 빈의 목록(`OverridableBeans`, [recipes/overrides.md](../recipes/overrides.md))에 있는 타입입니다. 그 밖의 `public` 타입과 export는 KASL의 모듈끼리 사용하려고 열어 둔 것이라 이 약속에 들지 않고 예고 없이 변경됩니다(`internal` 패키지는 사이트가 사용하면 빌드가 실패합니다). 이 약속은 1.0.0부터 시작합니다. 0.x.x에서는 옛 API를 남기지 않고 변경할 수 있어 버전 사이에 호환성이 깨질 수 있습니다([README.md](../../README.md#지원)). 이때 사이트가 할 일은 그 버전의 업그레이드 안내에 작성합니다.

### 사이트용 API 목록: `./kasl-repo check public-api`

릴리스 사이에 사이트용 API가 모르는 사이에 변경되지 않게, 사이트 코드가 사용할 수 있는 것을 생성 파일로 커밋하고 직전 릴리스와 비교합니다. 목록은 위의 약속보다 넓습니다. 약속에 들지 않는 타입도 사이트가 사용할 수 있으면 적고, 깨지면 안내를 요구합니다.

| 파일 | 내용 | 다시 만드는 것 |
| --- | --- | --- |
| `scripts/public-api/java.txt` | `backend/kasl-*`의 public 타입과 public·protected 멤버. 패키지 이름에 `internal`이나 `autoconfigure`가 있는 타입과 `@ModuleApi`가 붙은 타입(그 안의 타입 포함)과 메서드는 제외합니다 | 백엔드 빌드 |
| `scripts/public-api/settings.txt` | `kasl.*` 설정의 이름과 타입 | 백엔드 빌드 |
| `scripts/public-api/frontend.txt` | `@isaacwell/kasl`·`@isaacwell/kasl-config`의 진입점, export 이름(값과 타입), 스타일 파일, 명령, swizzle 항목 | 프론트 빌드 |
| `scripts/public-api-released.txt` | 직전 릴리스의 세 목록 | `./kasl-repo release freeze <버전>` |

- 목록은 `./kasl-repo update public-api`로 처음 만들어 커밋합니다. 목록이 하나도 없는 동안에는 빌드가 목록을 만들지 않고 검사는 건너뜁니다. 하나라도 있으면 빌드가 셋을 모두 다시 만들고, 커밋된 것과 다르면 전체 검사의 `backend`·`frontend` 단계가 실패합니다. 목록이 없으면 `release freeze`도 중단됩니다. 첫 릴리스 뒤에는 목록이 없으면 `check public-api`가 실패합니다.
- 목록에 `@ModuleApi` 타입이나 내부 패키지의 타입이 인자, 반환값 등으로 노출되면 백엔드 빌드가 실패합니다. 그 타입에서 `@ModuleApi`를 떼거나, 드러내는 타입이나 메서드에도 `@ModuleApi`를 붙입니다.
- 추가된 것은 그대로 통과합니다. 없어진 것, 시그니처나 타입이 변경된 것, 사이트가 구현하는 타입에 추가된 추상 메서드는 깨지는 변경입니다. 그 이름이 이 버전의 업그레이드 안내에 나와야 통과합니다.
- 안내에 작성하는 이름: Java는 `Trash.moveToTrash`처럼 타입과 멤버(타입 이름만 적어도 됩니다. 생성자는 타입 이름), 프론트는 `@isaacwell/kasl/site`의 `BodyHtml`처럼 진입점과 export를 한 항목에 함께, 설정은 `kasl.admin.path`처럼 전체 이름입니다. 주석과 검사 줄(`?`)에 작성한 이름은 세지 않습니다.
- 1.0.0부터는 같은 메이저 버전 안에서 없어지거나 변경된 API가 직전 릴리스에서 `@Deprecated`(프론트는 JSDoc `@deprecated`)였어야 합니다. 0.x.x에서는 안내만 요구합니다. 위의 약속("다음 메이저 버전까지")보다 느슨하므로, 1.0.0을 내기 전에 같은 메이저 버전에서 API를 없애면 외부 프레임워크 때문이라는 이유를 작성해야 통과하게 수정합니다.
- 버전 번호가 릴리스한 버전 그대로인데 목록이 달라지면 실패합니다. 릴리스한 뒤의 첫 API 변경 전에 버전 번호를 높입니다.
- 찾지 못하는 것: Java의 `throws`와 null 표시, 프론트 함수의 인자와 props의 모양, 설정의 기본값과 enum 값, 목록·맵 설정 안의 항목 이름, Gradle 플러그인의 설정, 동작만 변경된 것. 이런 변경은 만드는 사람이 안내에 작성합니다.

릴리스할 때의 차례:

1. `./kasl-repo check public-api`가 알리는 이름을 모두 업그레이드 안내에 작성합니다.
2. `./kasl-repo release freeze <버전>`이 목록을 다시 만들어 커밋된 것과 같은지, 깨지는 변경이 안내에 있는지 본 뒤 `scripts/public-api-released.txt`를 그 버전의 목록으로 교체합니다. 다른 고정 파일과 함께 커밋합니다.

## 의존성을 바꿀 때

### 백엔드: 잠금 파일과 검증 파일

Gradle은 모듈마다 `gradle.lockfile`에 받을 라이브러리의 정확한 버전을 적어 두고(의존성 잠금), 받은 모든 산출물(라이브러리, 플러그인, Spotless·Error Prone 같은 도구, 각각의 POM)의 sha256을 검증 파일과 비교합니다(의존성 검증). 의존성을 변경하면 둘을 함께 수정합니다. 루트에서:

```
./kasl-repo update dependency-locks backend   # 잠금 파일 → 검증 파일 두 개(빈 Gradle 캐시) → 엄격한 검증으로 확인 (몇 분)
```

- 명령은 세 단계를 차례로 하고, 어느 단계든 실패하면 0이 아닌 코드로 끝납니다(하나만 하는 옵션은 없습니다):
  1. **잠금 파일**: `./gradlew --dependency-verification lenient --write-locks kaslResolveLockGraph`. 새로 추가한 의존성은 아직 검증 파일에 없어 엄격하면 실패하므로 검증을 느슨하게(lenient) 합니다. 그동안 실행되는 코드를 줄이려고 빌드가 아니라 명령이 잠시 두는 init 스크립트의 작업으로 모든 프로젝트(포함 빌드 포함)의 풀 수 있는 설정의 **의존성 그래프만** 풉니다: 컴파일·테스트·플러그인 작업을 실행하지 않고 jar도 받지 않습니다(빌드 스크립트와 Gradle 플러그인을 읽는 것은 피할 수 없습니다). 모든 설정을 풀므로 빌드가 항상 풀지는 않는 설정(커버리지의 jacoco)도 잠급니다.
  2. **검증 파일**: 빈 Gradle 캐시로 새로 받아 다시 만듭니다. 이미 채워진 캐시(`~/.gradle`)에서 `--write-verification-metadata`를 실행하면 Gradle이 처음 받을 때만 읽는 부모 POM과 BOM(`jackson-base`, `junit-bom` 등)이 빠지고, 그 파일로는 캐시가 빈 새 PC에서만 빌드가 실패합니다(2026-12-11). 작업 폴더를 `build/check-verification-metadata/`에 복사하고 빈 임시 캐시로 루트 빌드와 `backend/gradle-plugin`을 따로 쓰기 모드로 실행한 뒤, 추가한 항목의 목록을 표시하고 작업 폴더의 검증 파일 두 개를 교체합니다. **이미 기재된 산출물(같은 그룹:이름:버전의 같은 파일)의 체크섬이 달라졌거나 누락되었으면 저장소의 산출물이 변경되었다는 신호로 보고 파일을 변경하지 않고 실패합니다.** 출처와 대조해 이유가 확인될 때만 `--accept-changed-checksums`를 붙여 다시 실행합니다.
  3. **엄격한 확인**: `./gradlew --dependency-verification strict kaslResolveLockFiles`로 모든 설정의 파일을 받습니다. 이 PC의 캐시에 포함된 산출물이 새 검증 파일과 맞는지, 잠금 파일이 의존성과 맞는지를 명령이 직접 확인합니다.
- 이 명령은 시작할 때 개발용 명령 자신도 빌드합니다. 그 빌드가 옛 잠금 파일이나 검증 파일 때문에 실패하면(Spring Boot나 Gradle 플러그인의 버전을 변경한 직후) 실행 스크립트가 그렇다고 알리고, 잠금 파일을 새로 생성하면서 느슨한 검증으로 다시 빌드한 뒤 위 세 단계를 이어서 합니다. 이 명령만 그렇게 합니다. 다른 명령은 이 명령이 끝날 때까지 Gradle의 오류로 중단됩니다.
- 파일을 수정하지 않고 누락된 항목·달라진 체크섬만 확인하려면 `./kasl-repo check dependency-locks backend`(있으면 1로 끝납니다. 전체 검사의 `dependency-locks` 단계).
- 명령을 사용할 수 없을 때 직접 하려면 빈 `GRADLE_USER_HOME`을 지정하고 `./gradlew --write-verification-metadata sha256 build publishAllPublicationsToLocalRepository :demo-site:bootJar -Pkasl.coverage=true -x test -x frontendInstall -x frontendBuild -x frontendCheck -x frontendGenApi -x apiTypesInstall -x generateCoreApiTypes -x generateDemoApiTypes`, 새 빈 캐시로 `./gradlew -p backend/gradle-plugin --write-verification-metadata sha256 build publishAllPublicationsToLocalRepository`를 실행합니다.
- 새 항목의 sha256은 출처와 대조합니다: Maven Central(`repo.maven.apache.org`)의 같은 파일을 받아 sha256을 내고, 그 저장소의 `.sha1`과도 맞는지 확인합니다. 플러그인 포털에서만 오는 것은 포털(`plugins.gradle.org/m2`)에서 받습니다. 맞지 않으면 추가하지 않습니다.
- jar에 라이선스 원문이 없는 라이브러리는 원문을 `backend/gradle-plugin/src/main/resources/kasl/license-texts/`에 두고 고지 파일에 싣습니다. 그런 라이브러리를 추가하거나 버전을 업그레이드하면 그 모듈의 `checkKaslLicenseTexts`와 데모의 `ThirdPartyNoticesTest`가 실패합니다. 사이트의 실행 jar에 들어가지 않는 모듈(`kasl-test`, `kasl-infra-tools`)은 확인하지 않습니다. 그 버전의 태그에서 원문을 받아 비교하고 `index.tsv`의 버전·주소·sha256을 수정합니다.
- 잠금 파일: `backend/*/gradle.lockfile`, `examples/demo-site/backend/gradle.lockfile`, `settings-gradle.lockfile`, `backend/gradle-plugin`의 잠금 파일.
- 검증 파일: `gradle/verification-metadata.xml`, `backend/gradle-plugin/gradle/verification-metadata.xml`.
- `git diff`로 새 항목의 이름과 버전이 변경한 것과 맞는지 보고, 잠금 파일·검증 파일을 함께 커밋합니다.
- 쓰기 모드는 항목을 추가하기만 하고 사용하지 않게 된 항목을 삭제하지 않습니다. 많이 쌓이면 `<components>`를 비운 파일에서 위 명령으로 다시 만듭니다(맨 위의 `<configuration>`은 그대로 두고, 아래의 `groovy-bom` 체크섬은 다시 추가합니다).

#### Gradle을 올릴 때: `groovy-bom`의 체크섬

STS·IntelliJ는 저장소를 가져올 때 Gradle에 든 Groovy와 같은 버전의 `groovy-bom`을 받습니다. 빌드는 그 버전을 받지 않으므로 `./kasl-repo update dependency-locks`가 추가해 주지 않습니다. Gradle을 올려 Groovy 버전이 변경되면 빌드의 테스트(`GradleGroovyVerificationTest`)가 추가할 버전을 알리며 실패합니다. Maven Central에서 `groovy-bom-<버전>.module`과 `.pom`을 받아 위와 같이 sha256을 대조하고, 검증 파일 두 개에 모두 추가합니다. 옛 버전의 항목은 빌드가 사용하지 않으면 삭제합니다.

### 라이선스 검사

새 의존성의 라이선스는 빌드가 확인합니다: 백엔드는 모듈마다 `checkKaslLicenses`(결과 `build/kasl/licenses/*.txt`), 프론트는 `kasl()` Vite 플러그인을 사용하는 빌드(데모·샘플 사이트)입니다. GPL·AGPL·LGPL·SSPL·BUSL 같은 라이선스나 판정할 수 없는 라이선스(정보 없음 포함)면 실패합니다. 다른 라이브러리를 선택하는 것이 먼저입니다. 라이선스를 확인해 받아들일 수 있으면 사유와 함께 예외로 작성합니다: 사이트는 `kasl { licenses { allow("group:name", "사유") } }`, 화면은 `kasl({ licenses: { allow: { "패키지": "사유" } } })`. KASL의 라이브러리 모듈에는 예외를 두지 않습니다(사이트에 그대로 따라갑니다).

### 프론트: `package-lock.json`

`./kasl-repo update dependency-locks frontend`(`frontend/`에서 `npm install`)로 `package-lock.json`을 수정합니다. `frontend/.npmrc`의 `save-exact=true` 때문에 버전은 범위가 아닌 정확한 값으로 기록됩니다. `npm ci`는 `package-lock.json`과 `package.json`이 어긋나면 실패하므로, 두 파일을 함께 커밋합니다. 어긋나지 않았는지는 `./kasl-repo check dependency-locks frontend`로 확인합니다: `package.json`·`package-lock.json`·`.npmrc`와 워크스페이스의 `package.json`을 임시 폴더(`build/check-dependency-locks-frontend`, 끝나면 삭제합니다)에 복사해 `npm install --package-lock-only --ignore-scripts --prefer-offline`으로 잠금 파일을 다시 생성하고 원래 것과 비교합니다(설치하지 않습니다). 다르면 추가되거나 빠지거나 버전이 변경된 패키지를 표시하고 1로 끝납니다(`npm ci --dry-run`은 `package.json`에서 제외한 의존성이 잠금 파일에 남아도 통과해서 사용하지 않습니다). npm이 레지스트리에 닿지 못하면 어긋남이 아니라 "확인하지 못했습니다"(종료 코드 4)입니다. 대상 없이 `./kasl-repo update dependency-locks`·`./kasl-repo check dependency-locks`면 백엔드 다음 프론트입니다.

### Dependabot PR 받기

GitHub Dependabot이 주 1회(월요일) 의존성 갱신 PR을 엽니다. 설정은 `.github/dependabot.yml`입니다. 생태계는 Gradle(`gradle/libs.versions.toml`), npm(`frontend/`), GitHub Actions, Containerfile 두 개(앱 기반 이미지, 리눅스 검사 상자)입니다. 배포 뒤 7일이 지난 버전만 엽니다(cooldown). 자동 병합은 없습니다.

- Dependabot PR은 버전 줄만 수정합니다. Gradle 검증 파일은 수정하지 못하므로 CI의 `backend`·`dependency-locks` 단계가 실패합니다. 이 실패가 "잠금 파일을 덧붙일 차례"라는 신호입니다.
- 그 브랜치를 받아 `./kasl-repo update dependency-locks`를 실행하고, 위 "백엔드: 잠금 파일과 검증 파일"대로 새 항목의 sha256을 출처와 대조합니다. 데모(`examples/demo-site/frontend/package.json`)와 새 사이트 템플릿(`frontend/package.json.tmpl`)의 같은 패키지 버전도 맞춥니다. 어긋나면 빌드의 테스트가 실패합니다. 리눅스 검사 상자의 기반 이미지가 변경되었으면 같은 파일의 `UBUNTU_SNAPSHOT`도 옮깁니다. 앱 기반 이미지가 변경되었으면 아래 "앱 기반 이미지를 올릴 때"를 따릅니다. 그다음 `./kasl-repo build`를 통과시키고 서명한 커밋으로 그 브랜치에 push합니다.
- 잠금 파일 커밋은 항상 같은 개발 계정이 push하고, 승인은 다른 사람이 합니다. 마지막 push를 한 사람은 승인할 수 없습니다.
- Dependabot은 다른 사람이 push한 PR을 스스로 rebase하지 않습니다. 충돌하면 PR에 `@dependabot recreate`라고 작성해 다시 만들게 하고 위 단계를 다시 합니다.
- 보안 갱신 PR은 7일을 기다리지 않고 열립니다. 7일이 안 된 버전이면 HIGH 이상이고 공개된 취약점을 수정하는 버전인지 보고, 근거(취약점 번호·공지·날짜)를 PR에 작성한 뒤에만 병합합니다.
- Gradle wrapper와 `@playwright/test`는 Dependabot에서 제외했습니다. 다른 사본(새 사이트 템플릿의 wrapper와 체크섬, 브라우저 이미지 `IMAGE_BROWSERS`)과 함께 올려야 하기 때문입니다. 아래 주간 점검이 알립니다.

### 고정 버전 주간 점검: `./kasl-repo check pins`

Dependabot이 보지 못하는 고정 값이 있습니다. 검사 도구·운영·개발 이미지 목록(`.env`)의 이미지와 공식 릴리스, Node(`frontend/.nvmrc`), Gradle wrapper, 테스트가 고정한 이미지, 새 사이트 템플릿 워크플로의 Action입니다. 이 값들은 `./kasl-repo check pins`가 확인합니다. 대상 목록은 `scripts/pins.txt`입니다.

- 배포 뒤 7일이 지난 새 버전이나, 같은 태그로 다시 올린 지 7일이 지난 새 빌드(다이제스트)가 있으면 실패합니다. 7일이 안 된 것은 "기다림"으로 풀리는 날과 함께 표시합니다.
- 고정한 이미지마다 수정할 수 있는 HIGH 이상 취약점도 확인합니다. 고정 버전의 trivy 컨테이너가 레지스트리의 `linux/amd64` 이미지를 읽으므로 Podman이 필요합니다. 새 버전만 확인하려면 `--no-scan`을 붙입니다. 받아들인 취약점은 `scripts/pins-accepted.txt`에 CVE 번호나 `<경로>|<패키지>|<버전>`(trivy가 알리는 자리) 한 줄로, 만료일(오늘부터 90일 안)과 근거를 함께 작성합니다. 만료일이 지나면 다시 실패하고, 받아들인 건수와 번호는 요약에 항상 표시됩니다.
- 앱 이미지는 KASL이 기반 이미지의 패키지를 수정해 만들므로, 취약점을 기반 이미지가 아니라 `linux/amd64`로 실제로 만든 이미지에서 확인합니다(`scripts/pins.txt`의 `scan=built`). x86_64 에뮬레이션이 없는 ARM PC에서는 이 줄이 "확인 못함"이 됩니다. jar 안의 라이브러리는 여기서 확인하지 않습니다(Dependabot이 확인합니다).
- 바깥(레지스트리, PyPI, GitHub, nodejs.org, services.gradle.org)에 닿지 못해 확인하지 못한 것만 있으면 4로 끝납니다.
- 고정 값은 변경하지 않습니다. 실패를 확인하고 태그·다이제스트·주석의 확인 날짜를 함께 변경하는 PR을 엽니다. 같은 값이 여러 파일에 있으면 모두 변경합니다(예: 운영·개발 이미지 목록과 DB Containerfile의 PostgreSQL).
- 결과가 날짜에 따라 달라지므로 전체 검사(`check all`)에는 추가하지 않았습니다. `.github/workflows/pins.yml`이 매주 월요일에 실행하고 결과 표를 작업 요약에 남깁니다.
- 새 고정 값을 추가하면 `scripts/pins.txt`에도 한 줄 추가합니다. 누락되면 빌드의 테스트가 실패합니다.

### 앱 기반 이미지를 올릴 때

앱 이미지의 Containerfile(`tools/kasl-devtools/src/main/resources/dev/isaacwell/kasl/devtools/release/Containerfile`)은 기반 이미지에 남은 취약점을 두 가지로 없앱니다. 사용하지 않는 도구(pebble)를 삭제하고, Ubuntu가 수정한 패키지를 날짜로 고정한 스냅숏(`UBUNTU_SNAPSHOT`)에서 받아 올립니다.

**새 기반 이미지가 나왔을 때** (주간 점검의 "새 빌드"나 Dependabot PR)

1. 올린 지 7일이 지난 다이제스트로 `FROM`과 그 위 주석의 날짜를 변경합니다.
2. 패키지 갱신(`UBUNTU_SNAPSHOT`과 `apt-get` 줄)을 삭제하고 `./kasl-repo check pins`를 실행합니다. `containerfile-release`에 취약점이 없으면 삭제한 채로 둡니다. 남았으면 갱신을 되살리고 남은 패키지만 지정합니다.
3. pebble을 삭제하는 줄은 기반 이미지에 `/usr/bin/pebble`이 있는 동안 둡니다.
4. `./kasl-repo test new-site --image`로 앱이 시작하는지 확인합니다.

**새 기반 이미지가 나오기 전에 새 취약점이 나왔을 때** (주간 점검의 `containerfile-release` "취약점")

1. Ubuntu 패키지이면 수정한 버전의 공지일(USN)을 보고, 공지된 지 7일이 지난 뒤에 `UBUNTU_SNAPSHOT`을 그 버전이 포함된 시각으로 옮깁니다. 스냅숏의 시각은 오늘보다 7일 이상 앞으로 둡니다. 그러면 함께 받는 버전도 모두 출시된 지 7일이 지난 것입니다. HIGH 이상이고 공개된 취약점을 수정하는 버전이면 기다리지 않아도 됩니다(근거를 PR에 작성합니다).
2. 그 패키지가 `apt-get install` 줄에 없으면 추가하고, 주석의 공지 번호와 날짜를 수정합니다.
3. Ubuntu 패키지가 아니면 앱이 사용하는지 보고, 사용하지 않는 도구이면 삭제합니다.
4. `./kasl-repo check pins`와 `./kasl-repo test new-site --image`로 확인하고, KASL 새 버전을 냅니다. 사이트는 `kaslVersion`을 올려야 수정한 이미지를 만듭니다.

앱 이미지의 취약점은 `scripts/pins-accepted.txt`에 추가하지 않습니다. 사이트의 릴리스 검사에는 받아들임 목록이 없어, 적어도 사이트에서는 그대로 실패합니다.

## 법령 확인: `./kasl-repo check laws`

KASL이 반영한 법령·고시·안내서·표준의 버전, 시행일, 원문을 대조한 날은 `scripts/laws.txt`에 있습니다. 형식은 그 파일의 머리말에 있습니다. 공개 파일이 여기와 다른 번호나 안내서 버전을 인용하면 빌드의 테스트(`LawCitationsTest`)가 실패합니다. 여러 법령이 같은 번호를 사용하면 인용 앞의 법령 이름으로 가립니다. 앞에 법령 이름이 없거나 약칭으로 작성한 인용과 고시·규칙의 번호는 가리지 못합니다.

| 결과 | 뜻 | 할 일 |
| --- | --- | --- |
| 다름 | 현행의 번호나 시행일이 `no`·`ef`와 다릅니다 | 변경된 조문을 확인하고 반영한 뒤 줄을 수정합니다 |
| 모르는 시행 예정 | 공포됐지만 아직 시행되지 않은 버전이 목록에 없거나, 그 시행일의 `next` 줄에 번호가 없습니다(`no=-`) | 변경되는 조문을 보고 `next` 줄에 번호와 할 일을 작성합니다. 같은 날 시행되는 개정이 둘이면 줄도 둘입니다 |
| 시행일 지남 | `next`의 시행일이 되었습니다 | 할 일을 마치고 `next` 줄을 삭제합니다 |
| 정기 점검 때 | 원문을 대조한 날에서 6개월이 다음 달 2일 전에 됩니다 | 아래 순서로 원문을 다시 대조합니다 |
| 확인 못함 | 조회하지 못했거나, 적어 둔 시행 예정이 응답에 없습니다. 같다는 뜻이 아닙니다 | 다시 실행합니다. 시행 예정이 계속 없으면 시행일이 변경되었는지 확인합니다. 이것만 있으면 4로 끝납니다 |

- 조회에는 국가법령정보센터 Open API의 인증 값이 필요합니다. 환경 변수 `KASL_LAW_API_KEY`로 지정하고 저장소에 기재하지 않습니다. 신청할 때 등록한 PC에서만 응답이 옵니다.
- 고시 등 행정규칙은 API가 시행 예정을 알리지 않습니다. 시행된 뒤에만 "다름"으로 압니다.
- `.github/workflows/laws.yml`이 매월 2일에 `--offline`으로 실행합니다. 날짜만 보므로, 현행 버전은 유지보수자가 등록한 PC에서 매월 한 번 조회합니다.

### 1월과 7월의 정기 점검

1. 등록한 PC에서 `./kasl-repo check laws`를 실행합니다.
2. `scripts/laws.txt`를 `checked`가 오래된 줄부터 확인합니다. 법령·고시는 변경된 조문과 `at`의 파일이 인용한 조문을 현행 본문과 비교합니다. 안내서·표준·약관은 발행처에서 새 버전이 나왔는지 보고, 나왔으면 원문을 받아 비교합니다.
3. API가 알리지 않는 것도 확인합니다: 고시의 행정예고, 입법예고, 개인정보보호위원회의 결정례와 법령 해석, 다음 반기의 선거일(`ComplianceDefaults.ELECTION_DAYS`).
4. 변경된 것을 코드·문구·문서에 반영합니다. 처리방침이나 내부 관리계획의 초안 문구가 변경되면 `PolicyTemplates.WORDING_REVISION`을 올립니다.
5. 번호를 변경하기 전에 옛 번호를 저장소에서 검색해(`git grep -n <옛 번호>`) 기재된 자리를 모두 확인합니다. 빌드의 테스트가 놓치는 자리가 있습니다(위). 그다음 줄마다 `no`·`ef`·`checked`·`next`를 수정합니다. 원문을 대조하지 않은 줄의 `checked`는 변경하지 않습니다.
6. `CHANGELOG.md`의 "법령 반영"과, 사이트가 할 일이 있으면 업그레이드 안내를 작성합니다(아래).
7. GitHub의 Actions 화면에서 `laws`·`pins`·`ci`·`release-rehearsal`의 예약이 활성화되어 있고 마지막 실행이 35일 안인지 확인합니다. 공개 저장소의 예약은 60일 동안 활동이 없으면 비활성화됩니다.

### 릴리스 조건

`./kasl-repo release freeze`와 릴리스 워크플로는 마이너·패치 릴리스 모두 아래를 확인합니다. 하나라도 맞지 않으면 중단됩니다. 미리 확인하려면 `./kasl-repo check laws --offline --release <버전>`입니다.

- 모든 줄에 `checked`가 있고, 가장 오래된 날에서 6개월이 지나지 않았습니다.
- 시행일이 된 `next` 줄이 남아 있지 않습니다.
- `CHANGELOG.md`의 그 버전 구역에 "### 법령 반영"이 있고, 그 안의 "법령 확인 기준일:" 뒤에 날짜(`2027-01-12` 형식)가 있습니다.

### 사이트에 알리는 형식

`CHANGELOG.md`의 버전 구역마다 "법령 반영"을 둡니다. 항목마다 법령·조문·번호·시행일, 변경된 것, 사이트가 할 일을 작성합니다. 기준일은 `scripts/laws.txt`에서 가장 오래된 `checked`입니다.

```markdown
### 법령 반영

- **<법령> 제…조** (<번호>, <시행일> 시행): 무엇이 바뀌었는지
  - 바뀐 것: 고친 화면·문구·값
  - 사이트가 할 일: 할 일. 업그레이드 안내에 항목이 있습니다
- 법령 확인 기준일: <날짜> (`scripts/laws.txt`)
```

변경된 것이 없으면 "이 버전에서 반영한 법령 변경은 없습니다."와 기준일만 작성합니다.

업그레이드 안내(`tools/kasl-devtools/src/main/resources/kasl/upgrade/<버전>.txt`)의 제목은 "법령 반영:"으로 시작합니다. 사이트 파일로 확인할 수 있는 일은 `required`와 검사로, 고객사와 정할 일은 `advice`로 작성합니다.

```
== advice 법령 반영: <바뀐 것> (<법령이나 안내서의 버전>)
무엇이 왜 바뀌었는지, 시행일, 고객사에 알릴 것

== required 법령 반영: <설정 이름>을 정해야 합니다 (<법령> 제…조, <시행일> 시행)
? yaml-key config/application.yml kasl.…
```

## OS 확인: `./kasl-repo check os`

Windows·macOS에서 OS에 따라 달라지는 경로(프로세스 실행과 인자, 경로·인코딩, 컨테이너 엔진 연결, 이 PC와 컨테이너 사이의 길)를 기존 명령으로 확인합니다. 아래 단계를 차례로 실행하고 처음 실패한 단계에서 중단됩니다. 함께 실행하지 않습니다.

| 단계 | 명령 |
| --- | --- |
| `doctor` | `./kasl-repo doctor` |
| `build` | `./kasl-repo build` |
| `new-site` | `./kasl-repo test new-site --image --with-demo --check-generated` |
| `e2e-chromium` | `./kasl-repo test e2e demo --project=chromium` |
| `ui-demo-chromium` | `./kasl-repo test ui demo --project=chromium` |
| `deploy` | `./kasl-repo check deploy` |

- 단계마다 걸린 시간을 찍습니다. Windows 16GB PC에서는 모두 1.5~2시간쯤 걸립니다(지켜보지 않고 실행해도 됩니다).
- 건너뛴 단계(종료 코드 77)는 통과로 치지 않습니다.
- 모두 통과하면 마지막에 결과 한 줄을 찍습니다. 모양은 `kasl-os-check version=<버전> os=<windows|macos|linux> arch=<amd64|arm64> commit=<커밋 해시> date=<yyyy-MM-dd>`입니다.
- 이 줄을 그대로 `scripts/os-checked.txt`에 추가해 커밋합니다. Windows에서는 줄을 복사해 옮깁니다.
- 마이너 릴리스(`x.y.0`)의 `./kasl-repo release freeze`는 Windows와 macOS의 마지막 줄을 확인합니다. 줄이 없거나, 커밋하지 않은 변경이 있던 트리의 줄이거나, 그 커밋 뒤로 OS에 따라 달라지는 경로가 변경되었으면 중단됩니다. 패치 릴리스(`x.y.z`, z가 0이 아님)는 확인하지 않습니다.
- OS에 따라 달라지는 경로의 목록은 `tools/kasl-repo-tools`의 `releasefreeze.OsGate.SENSITIVE_PATHS` 한 곳에 있습니다.
- `demo dev`를 Ctrl+C로 종료하는 것은 자동으로 확인하지 않습니다. 각 OS 문서의 직접 확인할 항목을 확인합니다.

## 릴리스 태그 달기

태그 `v<버전>`을 push하면 릴리스 워크플로(`.github/workflows/release.yml`)가 전체 검사, 패키지 만들기, 첨부 파일로 새 사이트 확인, 배포를 차례로 합니다. 배포는 `release` 환경의 승인을 받은 뒤에 시작합니다. 패키지 만들기와 새 사이트 확인은 태그를 달기 전에 예행 검사(`.github/workflows/release-rehearsal.yml`)로 실행해 볼 수 있습니다.

1. `README.md`, `docs/status.md`, npm 패키지의 README(`frontend/packages/kasl`, `frontend/packages/kasl-config`)에 작성한 지금 버전을 릴리스할 버전으로 맞추고, `./kasl-repo release freeze <버전>`의 결과를 커밋한 PR을 `main`에 병합합니다. 버전이 다르게 기재되어 있으면 `release freeze`가 아무것도 고정하지 않고 중단됩니다.
2. 태그를 달 커밋에서 `main`의 CI(`ci`)가 통과했는지 확인합니다.
3. GitHub의 Actions 화면에서 `release-rehearsal`을 `main`으로 실행하고(Run workflow), 통과했는지와 실행의 커밋이 태그를 달 커밋과 같은지 확인합니다. 실패하면 태그를 달지 않고 수정한 뒤 다시 실행합니다.
4. 그 커밋에 태그를 달고 push합니다.
5. 배포가 끝나면 다음 변경을 병합하기 전에 버전 번호를 다음 버전으로 높입니다(`gradle.properties`, 프론트 패키지들의 `package.json`과 잠금 파일, 데모 사이트의 `package.json`). 그 버전의 업그레이드 안내와 `CHANGELOG.md`의 구역도 만듭니다. 릴리스한 버전 번호 그대로 템플릿이나 사이트용 API가 변경되면 전체 검사가 실패합니다.

- 예행 검사는 매일 밤에도 `main`에서 실행됩니다. 밤의 결과는 그 뒤에 병합한 것과 법령 확인 조건을 확인하지 않으므로 3번을 대신하지 않습니다.
- 릴리스 워크플로의 두 작업을 수정한 PR은 병합하기 전에 그 브랜치를 선택해 실행해 봅니다. 이때 법령 확인 조건은 건너뜁니다.
- 예행 검사는 배포하지 않습니다. 서명, Maven Central·npm 배포, 출처 증명, GitHub 릴리스는 확인하지 못합니다.
- 병합한 직후에 태그를 달면 `main`의 CI와 릴리스 실행의 전체 검사가 GitHub의 [동시 실행 한도](https://docs.github.com/en/actions/reference/limits)를 나눠 사용해서 둘 다 늦어집니다. 예행 검사도 같은 한도를 사용합니다. 2번이 끝난 뒤에 3번, 3번이 끝난 뒤에 4번을 합니다.

## 전체 검사: `./kasl-repo check all`

모든 검사를 명령 하나로 실행하고 요약합니다. 루트에서:

```
./kasl-repo check all               # 모든 검사(화면 E2E와 실제 서버 E2E는 Chromium)
./kasl-repo check all --all-engines # 화면 E2E와 실제 서버 E2E를 세 엔진으로
./kasl-repo check all --list        # 단계 목록
./kasl-repo check all --strict      # 릴리스·공개 전: 세 엔진으로, 모든 단계가 돌고 건너뛴 검사가 하나도 없어야 통과
```

전체 검사는 리눅스에서 실행합니다. CI가 PR·main·매일 밤에 단계마다 작업 하나로 나눠 실행합니다(`.github/workflows/ci.yml`). Windows·macOS에서도 명령은 돌지만 권하지 않습니다. Windows·macOS에서는 `check os`를 실행합니다.

화면 E2E(`ui-*`)와 실제 서버 E2E(`e2e`)의 기본은 Chromium 하나입니다. Firefox·WebKit의 단계는 요약에 "돌리지 않음(기본은 Chromium)"으로 나오고, "브라우저 엔진" 줄이 실행하지 않은 엔진을 알립니다. 건너뛴 검사로 세지 않고 실패도 아닙니다. 세 엔진은 `--all-engines`, 릴리스·공개 전의 `--strict`, CI에서 실행됩니다.

CI는 모든 단계를 `--fail-on-skipped`로 실행합니다. 건너뛴 검사가 하나라도 있으면 실패합니다.

CI의 리눅스 검사 작업은 Gradle 의존성을 캐시에서 받습니다. 작업마다 모두 새로 받으면 Maven 저장소가 요청이 많다며 거절(429)하기 때문입니다. 규칙은 다음과 같습니다.

- 캐시는 `main`에서 실행되는 작업 하나(`gradle-cache`)만 저장합니다. PR과 태그의 실행은 읽기만 합니다. PR의 코드가 채운 캐시를 다른 작업이 읽지 않게 하기 위해서입니다.
- 받은 의존성만 담습니다. 작업은 받은 캐시의 파일을 의존성 검증 파일의 sha256과 대조해 맞지 않는 것을 삭제하고, Gradle의 의존성 검증도 그대로 활성화해 둡니다.
- 의존성을 변경한 PR은 가장 최근의 캐시를 받아 변경된 것만 새로 받습니다. 캐시를 받지 못하면 모두 새로 받습니다. 새 캐시는 병합한 뒤 `main`의 실행이 저장합니다.
- `dependency-locks` 작업, Windows·macOS 작업, 배포할 패키지를 만드는 `release.yml`의 작업과 `release-rehearsal.yml`에는 캐시가 없습니다. 이 작업이 429로 실패하면 **Re-run failed jobs**로 다시 실행합니다.

### 앞 단계

`manual-operator` → `backend`와 `leaks`(함께) → `frontend` 차례로 실행됩니다(`--jobs 1`이면 하나씩). `leaks`는 git이 무시하지 않는 파일만 읽고 `backend`는 무시되는 빌드 폴더에만 기록해서 서로 부딪히지 않습니다. `backend`와 `frontend`는 겹치지 않습니다.

| 단계 | 하는 일 |
| --- | --- |
| `leaks` | `./kasl-repo check leaks`: 공개했을 때 새면 안 되는 내용. gitleaks로 현재 트리(추적하는 파일과 무시하지 않는 새 파일)의 비밀 값을 찾고(`check all`에서는 이력을 확인하지 않습니다. push할 커밋까지 확인할 때는 `./kasl-repo check leaks --commits origin/main..HEAD`: gitleaks가 그 범위의 커밋을 훑고, 범위의 커밋이 건드린 파일도 공개하면 안 되는 경로 규칙으로 확인합니다. CI의 leaks 작업이 PR마다 실행합니다), 이어서 규칙 검사(비밀 값·개인정보 형식, 내부 주소·홈 경로, 금지 단어, 공개하면 안 되는 경로) |
| `manual-operator` | `./kasl-repo check manual operator`: 운영자 설명서 원고(`docs/manual/operator`)의 머리말·조건·변수·링크가 맞는지, 이미지를 사용하지 않았는지(브라우저 없이). `frontend/`의 `npm ci`가 필요합니다(없으면 이 단계가 먼저 합니다) |
| `backend` | `./kasl-repo build backend --rerun-tests --check-generated`(`./gradlew cleanTest build`: 앞선 결과를 사용하지 않고 테스트를 처음부터. 다시 만든 생성 파일(코어·데모의 API 타입, 데모 `build-settings.ts`, 사이트용 API 목록의 Java와 설정)이 실행 전과 다르면 실패합니다). 검사 도구의 자기 검사(검사가 일부러 깨뜨린 입력에 실패하는지)도 `tools/`의 JUnit 테스트로 여기서 실행됩니다 |
| `frontend` | `./kasl-repo build frontend --check-generated`(`frontend/`에서 `npm run check`: 코어 빌드 뒤에 린트·단위 테스트·데모 검사를 함께. 다시 만든 사이트용 API 목록의 프론트 export가 실행 전과 다르면 실패합니다). `backend`가 다시 만든 API 타입을 보도록 그 뒤에 실행됩니다 |

이어서 준비 단계(`prepare`)가 대기열 작업이 함께 읽을 산출물(코어 프론트 `dist`, 데모 `dist`, 데모 실행 jar, 스타일 가이드 E2E 번들)을 한 번만 만듭니다(기록 `build/check-all/prepare.log`). 작업은 이것을 다시 만들지 않습니다. 준비가 실패하면 그것이 필요한 작업은 실행되지 않고 실패로 기록됩니다.

### 대기열: 예산에 맞춰 함께

나머지 작업(기본 열, 세 엔진이면 열넷)은 한 대기열에서 실행됩니다. 예상 시간이 긴 작업부터 줄을 세우고, 작업이 시작하거나 끝날 때마다 비용(CPU, 메모리)이 남은 예산에 들어가는 작업을 모두 시작합니다. 예산은 CPU 수 − 1과 사용할 수 있는 메모리 − 2GB이고(macOS·Windows는 podman machine의 크기도 확인합니다), 대기열을 시작할 때 잽니다.

| 작업 | 하는 일 |
| --- | --- |
| `ui-core-chromium`, `ui-core-firefox`, `ui-core-webkit` | `./kasl-repo test ui core --project=<엔진> --workers=N`: 코어 화면 E2E (가짜 API, axe)를 엔진 하나로. 브라우저는 컨테이너 |
| `ui-demo-chromium`, `ui-demo-firefox`, `ui-demo-webkit` | `./kasl-repo test ui demo --project=<엔진> --project=public-<엔진> --workers=N`: 데모 사이트 화면 E2E를 엔진 하나로 |
| `e2e` | `./kasl-repo test e2e demo --project=chromium`(세 엔진이면 `--all-engines`): 데모 사이트를 실제로 실행한 E2E |
| `new-site` | `./kasl-repo test new-site --image --with-demo --check-generated`(템플릿의 생성 파일이 다시 만든 것과 다르면 실패하고 템플릿에 기록하지 않습니다): 새 사이트 생성기(jar)로 사이트를 만들어 빌드·기동·실제 서버 E2E(공개 준비를 끝까지 마치고 첫 글을 올리는 것 포함)·업그레이드 안내 왕복·이미지·릴리스 빌드까지. 운영 방식 두 구성(권장 인프라의 `deploy/site.conf`·`ops check site-conf`·`ops add server`, `kaslInfra=none`의 빌드·개발 도구)을 함께 확인합니다 |
| `upgrade` | `./kasl-repo test upgrade`: 릴리스된 기준선에 `migrate`와 앱 기동 |
| `deploy` | `./kasl-repo check deploy`: 배포 파일과 서버 스크립트의 정적 검사 |
| `code` | `./kasl-repo check code`: 정적 분석(semgrep과 규칙의 샘플, hadolint, 사이트 템플릿과 저장소(`.github/workflows/`) 워크플로의 actionlint·zizmor). 받지 못한 도구는 건너뛴 검사로 기록합니다 |
| `schema-sql` | `./kasl-repo check schema-sql`: 스키마 변경 SQL (squawk) |
| `public-api` | `./kasl-repo check public-api`: 커밋된 사이트용 API 목록을 직전 릴리스와 비교해, 깨지는 변경이 업그레이드 안내에 적혔는지 |
| `dependency-locks` | `./kasl-repo check dependency-locks`: 작업 폴더의 복사본을 빈 Gradle 캐시로 빌드해 의존성 검증 파일에 누락된 항목(부모 POM, BOM 등)이 없는지 (검증 파일·잠금 파일·빌드 스크립트·플러그인 소스가 마지막 통과 때와 같으면 바로 끝납니다)와 `package-lock.json`이 `package.json`과 맞는지 |

- 대기열을 시작하기 전에 계획 표(`== 대기열 계획 (예산: …)`, 작업마다 일꾼 수·CPU·메모리·예상 시간)를 찍습니다. 화면 E2E의 브라우저 일꾼 수는 이때 전체 예산으로 한 번 정하고 실행 중에는 변경하지 않습니다(유지보수자의 개발 VM은 Chromium·Firefox 3, WebKit 2). 실행마다 같은 일꾼 수라야 결과를 비교할 수 있습니다.
- 작업이 시작하면 `== ui-core-webkit 시작 (일꾼 2, 함께 도는 작업: e2e, ui-core-firefox)`, 끝나면 `== ui-core-webkit 통과 (1116초)`를 찍습니다. 실패하면 기록의 마지막 15줄을 함께 찍고 나머지 작업은 계속 실행됩니다.
- 작업끼리 겹치지 않습니다: 브라우저는 작업마다 자기 컨테이너이고, 선택한 포트는 PC 전체에 예약하며(`Ports`), 컨테이너 이름은 작업마다 다릅니다(`demoe2e-<작업 트리 id>-`, `tplchk<실행 id>`, `demoupg-<작업 트리 id>-`, `kasl-dev-browsers-<pid>-`). Vite 의존성 캐시(`KASL_VITE_CACHE_DIR`)와 결과 폴더는 묶음·엔진마다 따로이고, 데모 `dist`는 준비 단계가 만들고 작업은 읽기만 합니다.
- 다른 작업 트리의 검사와 함께 실행해도 됩니다: `new-site`는 실행마다 다른 사이트 코드(`tplchk<실행 id>`)로 컨테이너·볼륨·이미지를 만들고 자기 것(과 끝난 실행이 남긴 것)만 삭제합니다. `deploy`의 Caddy 실험(고정 서브넷)은 PC 전체 잠금(`~/.cache/kasl-dev/locks`)으로 한 번에 하나만 실행됩니다. `e2e`와 `upgrade`는 컨테이너·볼륨 이름에 작업 트리 id(루트 경로의 해시 8글자)를 붙이고 상태 폴더가 작업 트리의 `build/` 아래라 다른 작업 트리와 겹치지 않습니다. 같은 작업 트리에서 겹치면(예: `./kasl-repo check all`이 실행되는 중에 `./kasl-repo test e2e demo`) 늦게 시작한 쪽이 "이 작업 트리에서 다른 … 실행이 이미 돌고 있다"로 중단됩니다. `demo start`·`demo dev`는 `test e2e demo`와 컨테이너·데이터가 따로라 함께 돌아도 됩니다.
- 비용표는 `tools/kasl-repo-tools`의 `taskqueue.Costs`, 대기열의 순서를 정하는 예상 시간은 `Stages.ESTIMATE`에 잰 날·잰 PC와 함께 있습니다. 명령마다의 어림 시간은 [commands.md](commands.md)에 있습니다.

### 걸리는 시간

유지보수자의 리눅스 개발 VM(CPU 12개, 메모리 31GB)에서 세 엔진을 모두 실행하면(`--all-engines`, `--strict`) 약 47분입니다. 기본(Chromium)은 아직 재지 않았습니다. 실제 서버 E2E 하나가 약 19분이라 그 앞의 단계를 더해 25~30분으로 예상합니다. `--jobs 1`로 모든 단계를 차례로 실행하면 더 걸립니다.

같은 PC에서 다른 무거운 작업이 돌고 있으면 더 걸립니다. 그때는 `--jobs`로 동시 작업 수를 줄입니다. 예산은 대기열을 시작할 때 사용할 수 있는 메모리로 정하고 `== 자원 (CPU …, 쓸 수 있는 메모리 …GB)` 한 줄로 알립니다(macOS·Windows는 줄 끝에 `podman machine CPU …·메모리 …GB`가 붙습니다). 앞서 돈 다른 빌드의 Gradle 데몬과 작업자가 많이 남아 있으면 예산이 줄어듭니다(`./gradlew --status`로 확인하고 자기가 실행한 것만 내립니다). 그 수와 메모리는 바로 아래 `실행 중인 Gradle 데몬 N개·worker(Gradle Worker Daemon) M개(…)` 줄에 표시됩니다(이 PC 전체를 셉니다: 다른 작업 트리와 다른 프로젝트의 것도 들어갑니다. 판정에는 사용하지 않습니다). 컴파일은 데몬 안에서 하므로 worker는 보통 0개입니다. `./kasl-repo check …`의 실행 스크립트가 시작한 Gradle 데몬은 쉰 지 1분 뒤에 스스로 끝납니다.

앞 단계의 `backend`는 테스트 JVM을 PC에 맞는 만큼만 동시에 실행합니다. 빌드 기록의 `테스트 JVM: 동시에 N개까지(…)`가 정한 값입니다. 변경하려면 환경 변수 `KASL_TEST_JVMS=<수>`를 지정합니다(`check all`이 단계에 넘깁니다. `./gradlew`만 실행할 때는 `-Pkasl.testJvms=<수>`도 됩니다).

### 동시에 도는 수: 테스트 JVM과 podman machine

- 동시에 실행되는 테스트 JVM의 수는 min(CPU 수, (사용할 수 있는 메모리 − 2GB) / 1.5GB)입니다(적어도 1). 빌드를 시작할 때 한 번 재고, 사용할 수 있는 메모리를 읽지 못하면 전체 메모리의 절반으로 잡고 그렇게 표시합니다. `./gradlew help`로도 정한 값을 확인합니다.
- macOS·Windows는 컨테이너가 podman machine 안에서 돌므로 머신도 함께 확인합니다: min(머신의 CPU 수, (머신의 메모리 − 1GB) / 384MB)가 상한입니다. `podman info`의 `host.cpus`·`host.memTotal`(머신 안의 값)을 읽습니다. 384MB는 테스트 JVM 하나의 PostgreSQL(약 300MB)에 여유를 더한 값입니다. 머신이 꺼져 있어 읽지 못하면 이 PC 기준만 사용하고 줄에 "컨테이너 VM을 읽지 못해"라고 표시합니다. 리눅스는 컨테이너가 이 PC에서 바로 돌아 머신을 확인하지 않습니다.
- `KASL_TEST_JVMS`(또는 `-Pkasl.testJvms`)가 1이면 테스트 작업을 하나씩 실행합니다.
- macOS·Windows에서 `check all`의 대기열과 엔진을 함께 실행하는 `test ui`는 브라우저와 DB 컨테이너를 머신에서 실행하므로 예산이 머신 크기에도 묶입니다. CPU는 min(이 PC, 머신) − 1입니다. 메모리는 이 PC 몫과 머신 몫을 합친 한 묶음(이 PC의 사용할 수 있는 메모리 − 2GB)으로 셉니다. 머신이 사용하는 메모리도 이 PC에서 나가기 때문입니다. 머신 크기(전체 − 2GB)는 그 가운데 컨테이너 몫의 상한으로만 사용합니다. 머신이 이 PC보다 작아 예산이 줄면 `== 자원 (…)` 줄 아래에 "예산이 작아 동시 작업이 줄었습니다"와 키우는 법을 찍습니다(아래 "옵션"의 `--jobs`).
- 그 OS에서 사용할 수 있는 메모리를 재는 법과 머신을 키우는 법은 [macos.md](macos.md#머신-크기와-동시-실행-수), [windows.md](windows.md#머신-크기와-동시-실행-수)에 있습니다.

### 옵션

| 옵션 | 뜻 |
| --- | --- |
| `--jobs N` | 대기열에서 동시에 실행되는 작업 수의 상한. 주지 않으면 예산(CPU, 메모리)만으로 정합니다. `--jobs 1`이면 예상 시간이 긴 순서대로 하나씩 실행하고, 브라우저 일꾼 수는 혼자 실행할 때의 값으로 정합니다. macOS·Windows는 브라우저 컨테이너가 podman machine 안에서 돌므로 머신의 CPU·메모리도 예산에 들어갑니다. 머신이 이 PC보다 작아 예산이 줄었으면 "예산이 작아 동시 작업이 줄었습니다"와 머신을 키우는 명령(`podman machine stop` / `podman machine set --cpus <수> --memory <MiB>` / `podman machine start`)을 함께 찍습니다. Windows의 WSL2 머신은 `podman machine set`이 크기를 변경하지 못하므로 `%USERPROFILE%\.wslconfig`에 입력할 값과 `wsl --shutdown` 뒤 `podman machine start`를 찍습니다(머신 종류를 읽지 못하면 두 방법을 모두, [windows.md](windows.md#머신-크기와-동시-실행-수)). 머신을 읽지 못하면(`podman info`) 이 PC 기준만 사용하고 그렇다고 표시합니다 |
| `--only a,b` / `--skip a,b` | 단계를 선택하거나 제외합니다. 이름: `leaks`, `manual-operator`, `backend`, `frontend`, `ui-core-chromium`, `ui-core-firefox`, `ui-core-webkit`, `ui-demo-chromium`, `ui-demo-firefox`, `ui-demo-webkit`, `e2e`, `new-site`, `upgrade`, `deploy`, `code`, `schema-sql`, `public-api`, `dependency-locks`. 묶음 이름 `ui`(화면 E2E 여섯), `ui-core`, `ui-demo`도 받습니다. 묶음 이름은 기본이면 그 가운데 Chromium만 실행하고, Firefox·WebKit은 단계 이름을 그대로 적거나(`--only ui-core-webkit`) `--all-engines`를 함께 줍니다 |
| `--all-engines` | 화면 E2E와 실제 서버 E2E를 세 엔진(Chromium, Firefox, WebKit)으로 실행합니다. 주지 않으면 Chromium 하나입니다(`--strict`면 주지 않아도 세 엔진) |
| `--fail-fast` | 한 단계가 실패하면 새 작업을 시작하지 않습니다(이미 돌고 있는 작업은 끝까지 기다립니다) |
| `--trace-first-run` | 화면 E2E와 `e2e`를 첫 실행부터 기록합니다(실패한 테스트의 trace를 남기고 다시 실행하지 않습니다). 기본은 trace·스크린샷 없이 실행하고 실패한 테스트만 기록을 활성화하고 다시 실행하는 것입니다: 다시 실행해 통과해도 실패이고 요약에 "불안정 의심"으로 기록됩니다. 결과는 테스트마다 재현·불안정 의심·확인 못 함으로 나뉘어 단계의 결과에 수로 기록됩니다. 원인은 다시 실행한 결과 폴더(화면 E2E는 `<결과 폴더>-rerun/`, `e2e`는 `test-results/real[-<스택>]-<구성>-rerun/`)의 trace·스크린샷으로 확인합니다. 첫 실패의 오류 문구는 화면에 짧게 찍히고, 그때의 화면 구조(`error-context.md`)는 `build/check-all/<단계>-first-failures/`에 남습니다. CI는 이 폴더를 첨부로 올립니다. 공개되는 자료이므로 테스트가 알린 비밀 값과 개인정보 형식은 가립니다. 첫 실패의 trace가 필요할 때 이 옵션으로 다시 실행합니다 |
| `--clean-clone` | 현재 커밋을 `build/clean-clone`에 복제해 그 안에서 실행합니다. 커밋하지 않은 변경은 들어가지 않습니다. "내 PC에서만 되는" 상태가 아닌지 확인할 때 사용합니다. 끝나면 복제본을 삭제하고, 실패하면 남깁니다 |
| `--public-tree` | 지금 커밋에서 공개 트리를 `build/public-check/tree`에 꺼내 그 안에서 같은 옵션에 `--strict`를 추가해 실행합니다. 꺼낼 때의 확인(커밋하지 않은 변경, 규칙 검사, 자리 표시, `NOTICE`, 제외 경로)에 하나라도 걸리면 실행하지 않습니다. 끝나면 꺼낸 트리를 삭제하고, 실패하면 남깁니다. `--clean-clone`과 함께 사용하지 않습니다 |
| `--fail-on-skipped` | 선택한 단계 안에 건너뛴 검사가 하나라도 있으면 실패합니다. `--only`·`--skip`으로 제외한 단계는 세지 않습니다(CI처럼 단계를 나눠 실행할 때) |
| `--strict` | `--fail-on-skipped`에 추가해 `--skip`·`--only`로 제외한 단계도 건너뜀으로 셉니다. 모든 단계가 돌고 건너뛴 검사가 하나도 없어야 통과합니다. 화면 E2E와 실제 서버 E2E는 세 엔진으로 실행됩니다 |
| `--require-gitleaks` | gitleaks 이미지를 받지 못하면 건너뛰지 않고 실패합니다(`--strict`와 `--fail-on-skipped`는 gitleaks를 받지 못한 것도 건너뛴 검사로 세어 실패합니다) |
| `--list` | 단계 이름을 차례로 찍고 끝냅니다 |

- 단계마다 기록이 `build/check-all/<단계>.log`에 남습니다. 하나라도 실패하면 종료 코드 1입니다.
- Ctrl+C로 중단하면 새 작업을 시작하지 않고 돌고 있는 작업의 정리(컨테이너 내리기 등)가 끝날 때까지 기다립니다(최대 180초, 한 번 더 누르면 바로 끝냅니다).
- 이름이 `KASL_`로 시작하는 환경 변수는 단계를 실행하기 전에 삭제합니다(삭제한 이름을 알립니다). 남기는 것은 포트와 컨테이너 도구를 선택하는 변수(`KASL_E2E_PORT`, `KASL_DEMO_E2E_PORT`, `KASL_DEMO_PUBLIC_E2E_PORT`, `KASL_DEMO_PORT`, `KASL_CONTAINER`)와 테스트 JVM의 수(`KASL_TEST_JVMS`), `npm run check`의 동시 부분 수(`KASL_CHECK_JOBS`)뿐입니다.

### 요약에서 "건너뛴 검사"를 읽습니다

돌지 못한 검사는 실패가 아니라 `SKIPPED: <검사>: <이유>` 줄로 남아 요약에 모입니다. "전체 검사 통과"는 건너뛴 검사가 하나도 없을 때만 그 글자 그대로 표시됩니다.

`--check-generated`는 실행 전의 작업 트리와 비교합니다. 그래서 `build`가 이미 다시 만든 생성 파일을 커밋하지 않은 채 실행하면 통과합니다. 이때 요약에 커밋되지 않은 생성 파일을 알리는 줄이 하나 붙습니다(git이 있을 때만, 실패는 아닙니다). 그 파일을 함께 커밋합니다.

| 흔한 건너뜀 | 채우는 법 |
| --- | --- |
| gitleaks 이미지를 받지 못했습니다 | 인터넷 연결과 Podman을 확인하고 다시 실행합니다(고정 이미지는 `tools/kasl-devtools/src/main/resources/kasl/check-images.env`) |
| squawk를 받지 못했습니다 | uv를 설치하고(없으면) 인터넷 연결을 확인한 뒤 다시 실행합니다(고정 버전은 `check-images.env`의 `PYPI_SQUAWK`) |
| 브라우저 컨테이너 이미지를 받지 못했습니다(`check all`은 브라우저 단계를 선택했으면 시작하기 전에 받고, 받지 못하면 건너뛰지 않고 중단됩니다) | 인터넷 연결과 Podman을 확인하고 다시 실행합니다. 미리 받으려면 `./kasl-repo pull images browsers` |

통과한 단계는 `./kasl-repo check expected`가 그 기록의 "돌지 않은 테스트의 수"를 고정값(`scripts/check-expected.txt`)과 비교합니다. 이 명령은 `./kasl-repo check all`이 호출하는 것이라 명령 목록에는 표시되지 않고 `./kasl-repo help check`에만 표시됩니다.

## 개발용 명령과 서버 스크립트

저장소의 명령은 어디에서 돌리느냐에 따라 세 묶음입니다. 개발 PC와 운영자 PC의 명령은 Java 도구(`tools/`, [README](../../tools/kasl-devtools/README.md))이고, 서버에서 실행되는 것만 bash입니다.

| 어디에서 | 실행하는 법 | 명령의 설명 |
| --- | --- | --- |
| 개발 PC(KASL 저장소) | 루트의 `./kasl-repo <명령>`(Windows `.\kasl-repo.cmd <명령>`). `scripts/`에는 검사가 읽는 데이터 파일만 있습니다 | [commands.md](commands.md), `./kasl-repo help <명령>`. 자세한 동작은 [build-and-run.md](build-and-run.md) |
| 운영자 PC(사이트 프로젝트 폴더) | 사이트 루트의 `./kasl ops <명령>`(Windows `.\kasl.cmd ops <명령>`). 사이트의 KASL 버전과 같은 버전의 도구와 서버 도구 번들을 Gradle이 받아 사용합니다. 릴리스 빌드 VM의 `release build`, CI의 `check all`, 버전을 업그레이드한 뒤의 `upgrade`도 같은 실행 스크립트의 명령입니다 | [사이트 명령 치트 시트](../site-guide/commands.md), [릴리스와 배포](../site-guide/release-deploy.md), [버전 올리기](../site-guide/upgrade.md), [운영자 설명서](../manual/operator/) |
| 서버 | 서버 스크립트(`infra/server/`)와 서버 명령 `kasl-cmd` | [infra/server/README.md](../../infra/server/README.md)(구성), 설정 순서는 [운영자 설명서 "서버 준비"](../manual/operator/02-server-setup.md) |

KASL 저장소의 `./kasl-repo`에는 `ops` 명령이 없습니다. 운영 명령과 서버 도구를 수정해 테스트하는 순서(번들은 `./kasl-repo build server-tools`)는 [infra/kasl-infra-tools/README.md](../../infra/kasl-infra-tools/README.md) "KASL 저장소에서 고쳐 테스트하기"입니다.

## 자주 막히는 곳

### 도구와 순서

| 증상 | 원인 | 해결 |
| --- | --- | --- |
| `npm ci`가 엔진이 맞지 않는다며 중단됩니다 | Node가 22.12 이상 25 미만이 아닙니다(`engine-strict`) | Node 24를 설치합니다. fnm이면 `frontend/`에서 `fnm install`, `fnm use` 뒤 명령을 다시 실행합니다. Gradle이 호출하는 npm만 그렇다면 옛 Node의 PATH를 쥔 Gradle 데몬을 `./gradlew --stop`으로 내립니다 |
| Gradle이 Java 25 toolchain을 찾지 못합니다 | JDK 25가 없습니다. 자동 다운로드는 비활성화되어 있습니다 | JDK 25를 설치하고(OS 문서의 2절) `java -version`과 `javac -version`이 25인지 확인합니다 |
| Gradle이 시작하자마자 "Cannot find a Java installation on your machine (…) matching: {languageVersion=25, …}. Toolchain auto-provisioning is not enabled."로 중단됩니다 | `gradle/gradle-daemon-jvm.properties`(`toolchainVersion=25`)에 맞는 JDK 25를 찾지 못했습니다(내려받지 않습니다) | `JAVA_HOME`(Windows는 시스템 환경 변수)을 JDK 25로 두거나, 사용자 폴더의 `~/.gradle/gradle.properties`에 `org.gradle.java.installations.paths=<JDK 25 폴더>`를 지정합니다. 이 파일은 IDE의 Gradle JVM 설정보다 우선합니다 |
| `compileJava`가 "Java 컴파일이 Gradle 데몬 밖에서 돌았습니다"로 실패합니다 | `gradle.properties`의 `org.gradle.jvmargs`나 `gradle/gradle-daemon-jvm.properties`가 누락되었거나, IDE·명령이 `-Dorg.gradle.jvmargs`로 다른 인자를 주었습니다 | 메시지대로 수정한 뒤 `./gradlew --stop`으로 옛 데몬을 중지합니다 |
| Node나 JDK 버전을 변경했는데 Gradle이 옛 버전을 사용합니다 | 옛 데몬이 실행할 때의 PATH를 쥐고 있습니다 | `./gradlew --stop` 뒤 새 터미널에서 다시 실행합니다 |
| 통합 테스트가 컨테이너 환경을 찾지 못합니다 | Podman 사용자 소켓이 비활성화되어 있거나 `DOCKER_HOST`가 없습니다 | 리눅스: `systemctl --user enable --now podman.socket`. macOS: podman machine을 실행하고 `DOCKER_HOST`를 지정합니다([macos.md](macos.md)). Windows: podman machine을 실행합니다. 기본 파이프를 다른 프로그램이 차지했으면 `DOCKER_HOST`를 저장합니다([windows.md](windows.md) 4-4) |
| `./kasl-repo build backend`가 "API 명세가 없습니다"로 중단됩니다 | 백엔드 테스트가 명세를 만들지 않았습니다(테스트를 건너뛴 경우 등) | 테스트를 제외하지 않고 루트에서 `./kasl-repo build backend`를 다시 실행합니다 |
| "Playwright가 설치되어 있지 않습니다" 등 프론트 의존성이 없다는 오류 | 프론트 의존성이 설치되지 않았거나 설치된 파일이 누락되었습니다 | `frontend/node_modules`가 있으면 삭제하고 명령을 다시 실행합니다. `./kasl-repo`의 프론트를 사용하는 명령(`build manual operator`·`check manual operator`, `build`, `test unit`, `format`, `test ui`, `test e2e demo`, `demo start`·`dev`, `styleguide dev`, `build packages`, `new site`, `check all`)은 없거나 `package-lock.json`과 다르면 스스로 설치합니다 |
| `/tmp`(RAM인 tmpfs일 수 있습니다)가 커져 메모리가 줄어듭니다 | 예전 실행이나 셸에서 직접 호출한 npm·Playwright가 `/tmp/node-compile-cache`, `/tmp/playwright-transform-cache-<uid>`에 캐시를 쌓았습니다. 개발용 명령과 Gradle은 `build/` 아래에 둡니다 | 두 폴더를 삭제합니다. 셸에서 직접 호출하는 것도 옮기려면 셸 설정에서 `NODE_COMPILE_CACHE`·`PLAYWRIGHT_TRANSFORM_CACHE_DIR`를 정합니다 |
| 전에 받아 둔 Playwright 브라우저가 남아 있습니다(리눅스 `~/.cache/ms-playwright`, macOS `~/Library/Caches/ms-playwright`, Windows `%LOCALAPPDATA%\ms-playwright`) | 화면 E2E도 설명서 PDF도 컨테이너의 브라우저를 사용해서 이 폴더를 사용하지 않습니다 | 삭제하려면(선택) `frontend/`에서 `npx playwright uninstall --all` |
| `npm ci`가 잠금 파일이 맞지 않는다며 실패합니다 | `package.json`만 수정하고 `package-lock.json`을 수정하지 않았습니다 | `./kasl-repo update dependency-locks frontend`로 잠금 파일을 수정합니다 |

npm과 Gradle의 정확한 오류 문구는 도구의 버전에 따라 다르므로 그대로 옮기지 않았습니다.

### 포트, 실행해 둔 것, 버전 어긋남

| 증상 | 원인 | 해결 |
| --- | --- | --- |
| `frontend/`에서 `npm run e2e`를 직접 호출했을 때 개발 서버가 뜨지 않습니다 | 직접 호출하면 정해진 포트(코어 5331, 데모 5351·5352)를 `--strictPort`로 사용합니다. 그 포트를 다른 작업이 사용하고 있습니다 | 검사에는 `./kasl-repo test ui core\|demo`를 사용합니다(빈 포트를 스스로 선택합니다). 직접 호출할 때는 `ss -ltn`으로 보고 `KASL_E2E_PORT`, `KASL_DEMO_E2E_PORT`, `KASL_DEMO_PUBLIC_E2E_PORT`로 변경합니다. `./kasl-repo styleguide dev`는 5330부터 빈 포트를 찾고, `--port`로 정한 포트가 사용되고 있을 때만 실패합니다 |
| "앱(백엔드)이 start로 실행 중입니다" | `./kasl-repo demo start`로 실행한 앱이 떠 있는데 `demo dev`를 실행했습니다 | `./kasl-repo demo stop` 뒤 다시 실행합니다 |
| 관리자 로그인 선택 창에 같은 이름(`dev-owner`)의 패스키가 여러 개 보이고, 선택하면 "이 화면에 등록되지 않은 패스키입니다"로 실패합니다 | `./kasl-repo demo reset` 뒤 다시 실행하면 서버 DB는 비지만 iCloud 키체인·Chrome 비밀번호 관리자·Windows Hello에 등록한 패스키는 남습니다. RP ID가 포트와 관계없는 `localhost`라 다른 포트·작업 트리의 것도 섞입니다 | 가장 최근에 등록한 것을 선택합니다. 예전 것은 로그인 화면의 **삭제하는 법 보기**대로 패스키가 저장된 곳(암호 앱, Google 비밀번호 관리자, Windows 설정 → 계정 → 패스키)에서 `localhost`를 찾아 삭제합니다(기기에 자동으로 알리지 않습니다). 처음부터 쌓이지 않게 하려면 Chrome 개발자 도구의 WebAuthn 탭(가상 인증기)을 사용합니다([build-and-run.md](build-and-run.md#손으로-패스키를-쓸-때-가상-인증기와-초기화-뒤의-예전-패스키)) |
| "PostgreSQL이 시작되지 않았습니다" | DB 컨테이너가 시작하지 못했습니다 | 메시지가 안내하는 `podman logs <컨테이너>`로 원인을 확인합니다 |
| 화면 E2E가 "설치된 Playwright(…)와 브라우저 컨테이너 이미지의 버전(…)이 다릅니다"로 중단됩니다 | `@playwright/test`와 이미지의 Playwright 버전이 다릅니다 | Playwright를 올릴 때 kasl-devtools의 `kasl/dev-images.env`(`IMAGE_BROWSERS`)의 태그와 다이제스트를 함께 변경합니다(`DevImagesTest`가 어긋남을 잡습니다) |

- 같은 PC에서 다른 작업이 함께 돌아도 개발용 컨테이너, `./kasl-repo test e2e demo`·`test ui`·`demo start`·`demo dev`·`styleguide dev`는 스스로 빈 포트를 선택합니다. 포트를 직접 정할 때만(`--app-port`, `--web-port`, `--port`, 위의 환경 변수) `ss -ltn`으로 먼저 확인합니다.
- 컨테이너나 볼륨을 정리할 때는 명령(`./kasl-repo demo stop`, 그 뒤 `./kasl-repo demo reset`)을 사용합니다. 다른 작업의 것까지 삭제하는 전체 정리 명령(`podman system prune` 등)은 사용하지 않습니다. 명령이 강제로 끝나 남은 브라우저 컨테이너(`kasl-dev-browsers-<pid>-…`)는 다음 화면 E2E와 `./kasl-repo test e2e demo`가 시작할 때 주인 프로세스가 없는 것만 삭제합니다.
