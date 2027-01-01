# 사이트 안내

KASL로 사이트를 만들고, 개발하고, 업그레이드하고, 배포하는 개발자를 위한 안내입니다. 처음이면 아래 순서대로 읽습니다.

| 순서 | 문서 | 하는 일 |
| --- | --- | --- |
| 1. 시작 | [new-site.md](new-site.md) | 새 사이트 만들기, 운영 방식 선택하기, 처음 한 번, 개발 PC에서 실행하기, 관리자 주소, 설정, 선택 모듈 |
| 2. 개발 | [develop.md](develop.md) | 기본 개발 순서(`./kasl` 명령), 기능 만들기, Claude Code 스킬, 지켜야 할 규칙과 주의 사항 |
| 3. 테스트 | [testing.md](testing.md) | 단위·통합 테스트와 계약 테스트, 실제 서버 E2E, 정적 분석, 접근성 점검, 검사 시점 |
| 4. 배포 | [release-deploy.md](release-deploy.md) | 릴리스 빌드 VM에서 다시 빌드, 운영자 PC로 옮기기, 운영 방식별 배포(단계별 명령) |
| 치트 시트 | [commands.md](commands.md) | `./kasl` 명령과 서버 명령을 한 페이지에 |

그 밖의 문서:

| 문서 | 내용 |
| --- | --- |
| [opening-checklist.md](opening-checklist.md) | 사이트를 열기 전에 사이트 프로젝트에서 확인할 것(규모·대상 기준부터, 운영 방식별 운영 환경) |
| [selling.md](selling.md) | 물건이나 유료 서비스를 판매하는 사이트: 설정, 주문·결제 모듈, 결제대행 업체 연결, 거래 기록, 지원하지 않는 판매, 화면을 만들 때 확인할 법령 |
| [upgrade.md](upgrade.md) | KASL 버전 올리기(`./kasl upgrade`, 운영 방식별로 운영 환경 맞추기, 배포)와 KASL이 지키는 약속 |
| [external-postgresql.md](external-postgresql.md) | 자체 DBA가 운영하는 PostgreSQL에 붙기(`DB_MODE=external`): DBA가 갖출 것과 실행할 SQL, 운영자가 할 일, 책임 나누기, 스키마 변경, 백업과 복구, 한계 |
| [운영 환경 조건](../environment/README.md) | 앱이 운영 환경에서 기대는 조건, 권장 인프라(`kaslInfra=recommended\|none`)와 역할별로 변경할 때 지킬 약속, 권장 인프라 없이 배포할 때의 법적 의무 |

사이트 프로젝트의 `README.md`와 `.claude/kasl/KASL.md`는 짧게 두고 이 문서들을 가리킵니다. 이 폴더와 [레시피](../recipes/README.md)는 그 사이트의 KASL 버전에 맞는 사본이 사이트 프로젝트의 `.claude/kasl/docs/`에 포함되어 있습니다(KASL이 관리하는 파일). 사본 밖의 KASL 문서(운영 환경 조건, 운영자 설명서)는 사이트가 사용하는 KASL 버전(`gradle.properties`의 `kaslVersion`)과 같은 태그(`v<버전>`)의 KASL 저장소에서 확인합니다.

기능을 만드는 법은 [레시피](../recipes/README.md)에 있습니다. KASL의 기본값(화면 배치, 토큰, 진입 HTML, 덮어쓸 수 있는 백엔드 빈)을 변경하는 법은 [overrides.md](../recipes/overrides.md)입니다.

## 두 운영 방식

사이트를 만들 때 생성기의 질문 `infra`로 선택하고 `gradle.properties`의 `kaslInfra`에 기록됩니다.

- **권장 인프라**(`kaslInfra=recommended`): KASL이 보안상 권장하는 서버 구성의 참고 구현(같은 버전의 서버 도구 번들)을 사용합니다. 사이트 프로젝트에 `deploy/site.conf`가 있고 `ops` 명령이 함께 설치됩니다. 서버는 운영자 설명서(`docs/manual/operator/`)의 순서로 갖춥니다.
- **자체 방식**(`kaslInfra=none`): 서버·장비·배포 절차를 직접 갖춥니다. 사이트 프로젝트에 운영 설정 파일이 없고, 앱이 기대는 조건과 대신 갖출 법적 의무는 [운영 환경 조건](../environment/README.md)에 있습니다.

방식마다 받는 것(명령, 릴리스 산출물)과 나중에 변경하는 법은 [new-site.md](new-site.md) "운영 방식 고르기"의 표에 있습니다.

## 사이트 프로젝트의 구조

사이트에는 사이트가 정하거나 수정하는 파일만 있습니다. 나머지는 같은 버전의 KASL 의존성(Gradle 플러그인과 `kasl-bom`, npm의 `@isaacwell/kasl`·`@isaacwell/kasl-config`, 개발 도구 `kasl-devtools`, 서버 도구 번들)이 줍니다.

| 구분 | 파일 |
| --- | --- |
| 사이트 값 | `settings.gradle.kts`, `gradle.properties`(`kaslVersion`, `kaslUpgradedVersion`, `kaslInfra`), `backend/build.gradle.kts`(선택 모듈), `frontend/package.json`, `backend/src/main/resources/application.yaml`(사이트 값만), (권장 인프라) `deploy/site.conf`(새 사이트 생성기가 만듭니다) |
| 래퍼 파일 | `SiteApplication.java`, `package-info.java`, `frontend/src/site.ts`(`defineSite`), `frontend/test/kasl.test.ts`(`kaslSuites()`), 한 줄짜리 프론트 설정(`vite.config.ts`, `vitest.config.ts`, `eslint.config.js`, `stylelint.config.js`, `prettier.config.js`), `CLAUDE.md`(사이트 규칙 + `@.claude/kasl/KASL.md`), `README.md` |
| KASL이 관리하는 파일 | 실행 스크립트 `kasl`·`kasl.cmd`, CI 워크플로(`gradle.properties`의 `kaslCi`가 선택한 곳의 파일: `.github/workflows/ci.yml` 또는 `.forgejo/workflows/ci.yml`·`.forgejo/actionlint.yaml`, `none`이면 없음), `renovate.json`, `.claude/skills/`의 KASL 스킬, `.claude/kasl/KASL.md`, KASL 문서의 사본 `.claude/kasl/docs/`(레시피와 사이트 안내. 원본에 없는 파일은 `./kasl upgrade`가 삭제합니다), Gradle wrapper와 데몬 JVM 설정(`gradle/gradle-daemon-jvm.properties`), `frontend/src/kasl-env.d.ts`. 수정하지 않습니다: 다르면 빌드가 실패하고 `./kasl upgrade`가 그 버전의 원본으로 덮어씁니다. `.gitattributes`가 `.claude/kasl/`를 생성된 파일(`linguist-generated`)로 표시해 업그레이드 PR의 diff를 접습니다. `renovate.json`은 KASL이 관리하는 파일을 수정하지 않고 KASL 버전도 업그레이드하지 않습니다(대시보드에 알리기만 합니다) |
| 실행 스크립트 | 루트의 `kasl`(Windows `kasl.cmd`). 같은 버전의 `kasl-devtools`를 받아 실행합니다. KASL이 관리하는 파일이라 KASL 버전을 업그레이드하면 `./kasl upgrade`가 함께 변경합니다 |
| 사이트가 추가하는 것 | 기능(`backend/…/<기능>/`, `frontend/src/features/<기능>/`), 고정 페이지(`frontend/src/pages/`), 문구(프론트는 기능마다 `frontend/src/features/<기능>/messages.ts`와 공통 `frontend/src/i18n.ts`, 백엔드는 기능마다 `messages/site/<기능>.properties`), 덮어쓰기 파일(`frontend/src/ui/tokens.css` 등), 사이트 E2E(`frontend/e2e/real/`) |

배포 템플릿(Quadlet·Caddy·systemd 템플릿, `images.env`, 규모 값)은 사이트 프로젝트에 없습니다: 프레임워크와 떼어 낸 선택형 **권장 인프라**의 서버 도구 번들(같은 버전)에 있고, 권장 인프라 사이트에는 `deploy/site.conf`만 둡니다. 자체 방식 사이트에는 `deploy/`가 없습니다. 권장 인프라를 사용하지 않거나 역할 일부를 자체 구성으로 변경할 때의 조건은 [운영 환경 조건](../environment/README.md)에 있습니다.

## 사이트 전용 설정에 탭 붙이기

관리자 "사이트 설정" 화면은 설정을 묶음별 탭으로 나눕니다. 사이트가 정의한 설정 키(`SettingKey`)는 `group(…)`으로 탭을 선택합니다. 붙이지 않으면 맨 뒤의 "기타" 탭에 들어갑니다. 키를 만들어 등록하는 방법은 [사이트 설정에 값 더하기](../recipes/README.md#사이트-설정에-값-더하기)에 있습니다.

- 코어의 탭에 넣기: `SettingGroup.BASIC`(기본 정보), `PRIVACY`(개인정보 처리방침), `SEARCH`(검색·AI 수집), `SECURITY`(보안·접근), `REVIEW`(정기 점검), `AI`
- 탭을 추가하기: 사이트가 묶음을 만들고 같은 상수를 여러 키에 사용합니다. 순서는 코어 묶음(100~500) 뒤인 600 이상을 권합니다. 제목은 사이트 문구 사전(`messages/site/<기능>.properties`)에 둡니다

```java
public static final SettingGroup WORSHIP = new SettingGroup("worship", "site.settings.group.worship", 600);

public static final SettingKey<String> SERVICE_TIMES = SettingKey
        .builder("worship.service-times", SettingTypes.STRING, "")
        .group(WORSHIP)
        .build();
```

```properties
site.settings.group.worship=예배 안내
```

- id는 소문자·숫자·붙임표이고 화면 주소의 `?tab=worship`이 됩니다. 관리자 화면의 다른 곳에서 그 탭으로 보내려면 `settingsTabPath('worship')`(`@isaacwell/kasl/admin`)를 사용합니다.
- 같은 id에 다른 제목 키나 순서를 주면 앱이 시작하지 않습니다. 코어 묶음의 id(`basic`, `privacy`, `search`, `security`, `review`, `ai`, `other`)는 사용하지 않습니다(코어 상수를 사용합니다).
- 값의 형식은 되도록 `SettingTypes`에서 선택합니다. 사이트 설정 화면은 직접 만든 형식(`SettingType`의 `format()`이 `json`)의 입력란을 그리지 못합니다. 그런 키는 수정하는 화면의 주소(`screen("/화면 주소")`)를 적거나, 관리자가 수정하지 않는 값이면 `internal()`을 지정합니다. 둘 다 없으면 앱이 시작하지 않습니다.

## 백업에서 빼는 테이블

사이트가 만든 테이블은 따로 아무것도 하지 않아도 매일 덤프에 들어갑니다: 덤프 계정(`backup`)이 `migrator`가 만든 모든 테이블을 읽습니다. 제외해야 하는 것은 드물고, 기준은 하나입니다.

| 데이터 | 하는 일 |
| --- | --- |
| **잃어도 되는 일회성 데이터**: 세션, 일회용 토큰·인증 코드, 횟수 제한 카운터, 다시 만들 수 있는 캐시 | 그 테이블을 만든 스키마 변경 파일에서 `SELECT kasl.backup_exclude('site.<테이블>');`을 호출합니다. 덤프 계정이 그 테이블을 읽지 못하게 되고, 덤프에는 구조만 담깁니다. 복원한 DB에는 빈 테이블로 돌아옵니다 |
| **비밀이지만 복원에 필요한 데이터**: 연락처, 외부 서비스의 자격 증명, 본인확인 결과처럼 잃으면 업무가 끊기는 값 | 제외하지 않습니다. 앱에서 암호화해 저장합니다(코어의 `dev.isaacwell.kasl.security.Sealer`: 서버 키에서 파생한 키의 AES-256-GCM. 신고인 연락처와 비회원 댓글의 통지용 이메일이 이렇게 저장됩니다). 백업에는 암호문만 남습니다. `Sealer`를 만들 때 암호화한 값을 둘 열을 모두 적고(`new Sealer(keys, "applicant.contact", "site.applicant.contact_sealed")`), 암호화할 때마다 어느 열에 둘 값인지 줍니다. 그 열마다 `SealedColumn`을 만들어 `RekeyTargetProvider` 빈으로 등록합니다. 마스터 키를 변경했을 때 앱이 그 열을 새 키로 다시 암호화하는 데 사용합니다. 등록하지 않은 열이 있으면 앱이 시작하지 않고, `Sealer`에 지정하지 않은 열의 값은 암호화되지 않고 오류가 납니다 |
| 그 밖의 모든 테이블 | 아무것도 하지 않습니다 |

- 토큰은 되도록 해시만 저장합니다(코어의 토큰·복구 코드, 회원 세션이 그렇습니다). 평문이 꼭 있어야 하는 일회성 값만 덤프에서 제외합니다.
- 한 테이블에 일회성 값과 지켜야 할 값이 섞여 있으면 테이블을 나눕니다. 덤프에서 제외하는 단위는 테이블입니다.
- `kasl.backup_exclude`는 `kasl`·`site` 스키마의 테이블만 받고, 스키마 변경(`migrator`)에서만 호출할 수 있습니다. 앱 계정은 목록을 수정하지 못합니다.
- `backup`의 권한을 `REVOKE`로 직접 거두지 않습니다: 목록에 없는 테이블을 읽지 못하면 덤프가 중단됩니다. 사이트의 계약 테스트(`SiteStartupTest`, 빌드가 만들어 추가합니다)가 "목록 밖의 모든 테이블을 `backup`이 읽고, 목록의 테이블은 읽지 못한다"를 확인합니다.
- 되돌리려면 새 스키마 변경 파일에서 목록의 행을 삭제하고(`DELETE FROM kasl.backup_exclusion WHERE schema_name = 'site' AND table_name = '<테이블>';`) `GRANT SELECT ON site.<테이블> TO ${backup_role};`을 실행합니다.

## 명령

명령의 목록은 [commands.md](commands.md)(치트 시트)에 있고, 이 PC에서는 `./kasl help`(구역별 목록)와 `./kasl help <명령>`(사용법)으로 확인합니다. 매일 사용하는 순서는 [develop.md](develop.md), 테스트는 [testing.md](testing.md)입니다.

정적 분석 도구는 설치하지 않아도 됩니다(도구와 예외를 작성하는 방법은 [checks.md](../recipes/checks.md) "정적 분석과 비밀 값"). 사이트 CI의 정적 분석 작업(`CI=true`)은 러너에 같은 버전이 없으면 uv(semgrep·zizmor·squawk, PyPI)와 sha256을 고정한 공식 릴리스(gitleaks·shellcheck·hadolint·actionlint, GitHub 릴리스)로 받습니다. 그래서 러너에 uv와 tar가 있고 PyPI·GitHub 릴리스로 나가는 길이 열려 있어야 하며, 받지 못하면 건너뛰지 않고 실패합니다.

개발용 명령은 처음 실행할 때 Gradle(`:backend:installKaslDev`)이 `build/kasl-dev/`에 설치하고, 그 뒤로는 최신인지만 확인하고 바로 실행합니다. JDK 25가 필요합니다(`JAVA_HOME` 또는 `PATH`의 `java`). 컨테이너는 루트 없는 Podman(macOS·Windows는 podman machine)으로 실행합니다. 통합 테스트는 Testcontainers로 PostgreSQL 18을 실행하므로 루트 없는 Podman 소켓이 필요합니다(빌드가 `DOCKER_HOST`를 잡습니다).
