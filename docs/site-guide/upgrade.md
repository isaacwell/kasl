# KASL 버전 올리기

사이트 프로젝트를 KASL의 새 버전으로 업그레이드하는 순서입니다. 권장 인프라의 서버를 새 버전에 맞추는 절차(서버 도구, 배포 설정, 외부 이미지)는 운영자 설명서 [KASL 버전 올리기](../manual/operator/09-upgrade.md)에 있습니다. 자체 방식은 아래 ["자체 방식"](#자체-방식-kaslinfranone)만 확인하면 됩니다.

사이트는 KASL 버전 하나(`gradle.properties`의 `kaslVersion`, `frontend/package.json`의 `@isaacwell/kasl`·`@isaacwell/kasl-config` 버전)만 정합니다. Gradle 플러그인, 코어와 선택 모듈, 프론트 패키지, 개발용 명령(`./kasl`), 권장 인프라 사이트(`kaslInfra=recommended`)는 서버 도구 번들까지 그 버전으로 따라옵니다. 사이트가 수정한 템플릿 파일의 변경은 그 버전의 **업그레이드 안내**가 알리고 검사합니다. 템플릿을 다시 합치는 일은 없습니다.

## 순서

1. **버전을 업그레이드합니다**: `gradle.properties`의 `kaslVersion`과 `frontend/package.json`의 KASL 두 패키지 버전을 새 버전으로 함께 업그레이드합니다. 둘이 다르면 빌드(`checkKaslNpmVersions`)가 중단됩니다. 새 버전의 변경 내역(CHANGELOG)을 읽습니다.
2. **`./kasl upgrade`**: 한 번 실행하면 두 일을 차례로 합니다. ① KASL이 관리하는 파일([README.md](README.md) "사이트 프로젝트의 구조"의 목록. `kaslCi`가 선택하지 않은 곳의 KASL CI 파일과 새 버전에 없는 KASL 문서의 사본은 삭제합니다)과 KASL이 관리하는 npm 버전(템플릿의 `package.json`에 기재된 의존성·`overrides`·`engines`, KASL 두 패키지의 버전)을 그 버전의 원본으로 덮어씁니다. KASL이 관리하는 파일은 사이트가 수정하지 않으므로 합칠 일이 없습니다. 사이트가 추가한 npm 의존성과 스크립트는 건드리지 않습니다. KASL이 관리하는 파일 맞추기가 실패하면 ②로 가지 않습니다. ② `kaslUpgradedVersion` 초과 `kaslVersion` 이하인 버전의 안내를 버전 순으로 표시하고 항목마다 검사를 실행합니다. 사이트가 꺼낸 부품(`kasl-swizzled` 머리말이 있는 파일)도 알립니다(`--diff`면 꺼낸 버전과 새 버전의 원본 차이). 필수 항목을 모두 마치면 `kaslUpgradedVersion`을 `kaslVersion`으로 올리고 0으로 끝납니다(이 줄을 커밋합니다). 남았으면 1이고, 그동안 `./kasl release build`가 "업그레이드 안내의 필수 항목이 남았다"로 거부합니다. `./kasl upgrade --check`는 KASL이 관리하는 파일을 비교하기만 합니다(빌드의 `checkKaslManagedFiles`가 호출합니다).
3. **잠금 파일과 생성 파일**: `./kasl update dependency-locks`([checks.md](../recipes/checks.md) "검사 순서") 뒤에 `./kasl build`(API 타입과 `build-settings.ts`를 다시 만듭니다). 변경된 생성 파일을 함께 커밋합니다.
4. **E2E와 태그**: `./kasl test e2e`를 실행하고 커밋, 태그를 붙입니다. 그 커밋의 CI가 통과해야 합니다(`kaslCi=none`이면 그 커밋에서 `./kasl check all --strict`가 통과해야 합니다).
5. **운영 환경을 새 버전에 맞춥니다**: 운영 방식에 따라 아래 "권장 인프라" 또는 "자체 방식"을 합니다.
6. **배포**: [release-deploy.md](release-deploy.md)의 순서(릴리스 빌드 VM에서 `release build` → `release load` → 운영 방식에 따른 배포).

### 권장 인프라 (`kaslInfra=recommended`)

- **서버 도구를 먼저 업데이트합니다**: 배포하기 **전에** 운영자 PC에서 `./kasl ops install server-tools <서버 별칭>`을 실행합니다. 배포 명령은 서버 도구의 버전이 사이트의 `kaslVersion`과 다르면 중단됩니다. 순서와 이어서 할 일(배포 설정 업로드, 앱 밖의 서비스 다시 시작)은 운영자 설명서 [KASL 버전 올리기의 "서버 도구 업데이트"](../manual/operator/09-upgrade.md#2-서버-도구-업데이트)부터 따릅니다.
- `./kasl ops check site-conf`로 `deploy/site.conf`를 새 버전의 규칙으로 확인합니다(모르는 이름과 맞지 않는 조합은 `[문제]`입니다).

### 자체 방식 (`kaslInfra=none`)

- 새 버전의 [운영 환경 조건](../environment/README.md)을 직전 버전의 것과 비교합니다(같은 저장소의 두 태그 사이 `docs/environment/`의 차이). 앱 설정 키, 실행 차례, 포트·헤더·경로, 바깥 서비스가 변경되었으면 자체 서버·장비를 먼저 맞춥니다. 새 버전의 변경 내역(CHANGELOG)도 운영 환경에 닿는 항목을 확인합니다.

## 업그레이드 안내 읽기

`./kasl upgrade`의 항목은 `[필수]` 또는 `[권고]`와 상태(`마침`, `남음`, 검사가 없는 항목은 `확인할 것`)로 표시됩니다.

- **필수**(required): 남아 있으면 릴리스 빌드가 거부합니다. 삭제할 파일(옛 스크립트), 꼭 만들 파일(`src/site.ts`), 최소 버전(Gradle) 같은 것입니다.
- **권고**(advice): 알리기만 합니다. 남겨 두면 그 파일이 덮어쓰기로 쓰이거나 경고가 납니다.
- 검사는 파일이 있는지·없는지, 파일에 글이 있는지·없는지, YAML 키, JSON 값, Gradle wrapper의 최소 버전을 확인합니다. 검사가 모두 통과한 항목이 마친 항목입니다.

## 꺼낸 부품(swizzle)

`./kasl site customize … --wrap`으로 감싼 배치는 기본 배치가 변경되면 함께 따라옵니다. `--copy`로 꺼낸 파일은 사이트의 것이라 따라오지 않습니다: `./kasl upgrade --diff`로 꺼낸 버전과 새 버전의 원본 차이를 확인하고 직접 옮깁니다. 꺼낸 파일의 머리말(`kasl-swizzled <부품> <방식> from <버전>`)을 삭제하면 이 비교를 할 수 없습니다([overrides.md](../recipes/overrides.md)).

## KASL이 지키는 약속

- 1.0.0부터는 사이트가 사용하는 API를 변경할 때 옛 API를 다음 메이저 버전까지 남깁니다. Spring이나 React 같은 외부 프레임워크에서 호환되지 않는 변경이 생기면 같은 메이저 버전에서도 남기지 못할 수 있고, 이때는 사이트가 할 일을 업그레이드 안내에 작성합니다. 0.x.x에서는 이 약속이 없어 버전 사이에 호환성이 깨질 수 있습니다. 레시피와 이 안내서가 쓰라고 한 타입·export와 [overrides.md](../recipes/overrides.md)의 덮어쓸 수 있는 빈만 이 약속의 대상입니다. 그 밖의 `public` 타입을 사용하면 다음 버전에서 변경될 수 있습니다.
- 코드 변환 도구(OpenRewrite 등)는 사용하지 않습니다. 사이트가 할 일은 그 버전의 업그레이드 안내가 알리고 검사합니다(위 "업그레이드 안내 읽기").
- KASL 저장소에서 템플릿 원본이나 사이트가 사용하는 API를 변경하는 쪽이 지킬 것은 [docs/dev-setup/daily-work.md](../dev-setup/daily-work.md) "공개 API와 템플릿을 바꿀 때의 약속"에 있습니다.
