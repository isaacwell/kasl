# 사이트 개발

사이트를 만든 뒤([new-site.md](new-site.md)) 기능을 추가하고 수정하는 일상의 순서, AI 도구(Claude Code)와 일하는 법, 지켜야 할 규칙을 설명합니다. 명령만 한눈에 확인하려면 [commands.md](commands.md)를, 테스트는 [testing.md](testing.md)를 참고합니다.

명령은 사이트 프로젝트 폴더에서 `./kasl <명령>`으로 실행합니다(Windows PowerShell `.\kasl.cmd <명령>`, 명령 프롬프트 `kasl <명령>`). 처음 실행할 때 Gradle이 같은 KASL 버전의 개발 도구를 `build/kasl-dev/`에 설치하고, 그 뒤로는 바로 실행합니다.

## 기본 개발 순서

```
./kasl dev                # 개발용 컨테이너(DB, imgproxy, 이메일 수신), 백엔드, Vite 개발 서버를 함께 띄운다. Ctrl+C로 끝낸다
# … 코드를 고친다(화면은 바로 반영된다. 백엔드를 고쳤으면 Ctrl+C 뒤 다시 실행)
./kasl format             # 포맷 맞추기(백엔드 spotlessApply, 프론트 prettier)
./kasl build              # 포맷·린트·컴파일·테스트, 프론트 빌드, 실행 jar
git add …
git commit
```

- `./kasl build`가 끝에 "생성 파일이 바뀌었습니다"와 파일 목록(`frontend/src/generated/site-api.ts`, `build-settings.ts`)을 알리면 그 파일을 함께 커밋합니다. 누락하면 `./kasl check all`(CI가 있으면 CI도)이 실패합니다.
- 백엔드를 IDE에서 실행하려면(디버거, 핫스왑) `./kasl dev --no-app`. IDE에 줄 환경 변수는 `build/run-dev/ide.env`에 있습니다([new-site.md](new-site.md) "개발 PC에서 띄우기").
- 실행 jar로 운영과 같게 실행해 두려면 `./kasl start`, 끝나면 `./kasl stop`(데이터는 남습니다). 개발용 데이터를 삭제하려면 `stop` 뒤에 `./kasl reset`.
- 의존성을 변경했으면 `./kasl update dependency-locks [backend|frontend]`로 잠금 파일을 다시 작성하고 함께 커밋합니다. `./gradlew build --write-locks`는 빌드가 실패하면 잠금 파일을 작성하지 않으므로 사용하지 않습니다.
- `backend/gradle.lockfile`은 버전만 고정하고, 받은 파일의 내용은 검증하지 않습니다(`frontend/package-lock.json`은 해시로 검증합니다). 백엔드도 내용을 검증하려면 Gradle의 의존성 검증(`gradle/verification-metadata.xml`)을 사이트에서 직접 활성화합니다. 새 사이트에는 활성화되어 있지 않습니다.
- 커밋 전에 CI와 같은 검사를 모두 실행하려면 `./kasl check all`([testing.md](testing.md)). KASL이 만든 CI가 없는 사이트(`kaslCi=none`)는 직접 둔 CI가 없다면 이것이 push 전의 유일한 검사입니다.

## 기능 만들기

기능은 처음부터 작성하지 않습니다. 유형에 맞는 샘플을 복사해 이름을 변경하고 필드를 채웁니다.

```
./kasl new feature notice --type post       # 게시물형(목록 + 상세, 공개 상태)
./kasl new feature staff --type ordered     # 정렬 목록형(개수가 적고 순서를 직접 정함)
./kasl new feature greeting --type page     # 단일 페이지형(레코드 하나)
./kasl extract samples                      # 이 KASL 버전의 샘플 전체를 build/kasl-samples/에 꺼낸다(git 제외)
```

- `new feature`는 백엔드 패키지와 테스트, 스키마 변경 파일, 문구 파일, 프론트 기능 폴더, 화면 테스트를 만들고 끝에 남은 일(등록할 줄, 메뉴 순서, 검증 순서)을 알립니다. 등록 파일(`src/site.ts`, `src/i18n.ts`, `test/kasl.test.ts`)은 수정하지 않으므로 알린 줄을 직접 추가합니다. 이미 있는 이름이면 아무 파일도 만들지 않고 중단됩니다.
- 평범한 게시판(제목, 본문, 첨부, 분류)이면 기능을 만들지 않고 기본 게시판 모듈의 설정(`kasl.board.boards`)과 메뉴에 게시판을 추가합니다([modules.md](../recipes/modules.md) "기본 게시판"). 게시판의 추가·삭제와 주소 변경은 관리자 화면에 없습니다.
- 방문자가 개인정보를 내는 폼은 기능이 아니라 공개 폼(`PublicForm`)입니다([public-screen.md](../recipes/public-screen.md) "공개 폼"). 보낸 내용을 저장하지 않는 계산·파일 만들기와 개인정보가 없는 투표는 `@PublicWrite`로 만듭니다(같은 문서 "비회원이 쓰는 주소").
- 순서와 규칙은 [레시피](../recipes/README.md)에 있습니다: 유형별 백엔드([post.md](../recipes/post.md), [ordered.md](../recipes/ordered.md), [page.md](../recipes/page.md)), 관리자 화면([admin-screen.md](../recipes/admin-screen.md)), 공개 화면([public-screen.md](../recipes/public-screen.md)), 부품([components.md](../recipes/components.md)), 검사 순서([checks.md](../recipes/checks.md)).
- 선택 모듈(게시판, 회원, 댓글, 신고, AI)은 [modules.md](../recipes/modules.md), KASL의 기본값(화면 배치, 토큰, 진입 HTML, 덮어쓸 수 있는 백엔드 빈)을 변경하는 법은 [overrides.md](../recipes/overrides.md)입니다. 무엇이 활성화되어 있고 무엇을 덮어썼는지는 `./kasl site conditions`로 확인합니다.

## AI 도구와 일하기 (Claude Code)

사이트 프로젝트에는 Claude Code가 읽는 파일이 포함되어 있습니다.

| 파일 | 하는 일 | 직접 수정 |
| --- | --- | --- |
| `CLAUDE.md` | 사이트의 지침. 첫 줄에서 KASL 공통 지침(`@.claude/kasl/KASL.md`)을 가져오고, 그 아래에 이 사이트만의 규칙과 결정을 작성합니다 | 가능 |
| `.claude/kasl/KASL.md` | KASL 공통 지침: 요청을 받았을 때 챙길 것, 핵심 가치, 명령, 버전과 업그레이드, 규칙 | 불가(KASL이 관리) |
| `.claude/kasl/docs/` | 이 사이트의 KASL 버전의 레시피와 사이트 안내 사본(이 폴더의 문서) | 불가(KASL이 관리) |
| `.claude/skills/new-feature/` | 기능 만들기 스킬 | 불가(KASL이 관리) |
| `.claude/skills/a11y-review/` | 접근성 점검표 스킬 | 불가(KASL이 관리) |

KASL이 관리하는 파일은 `./kasl upgrade`가 KASL 버전의 원본으로 덮어쓰고, 직접 수정하면 빌드가 실패합니다. 사이트의 규칙은 `CLAUDE.md`에, 사이트의 문서는 `docs/` 같은 다른 폴더에 둡니다(`.claude/kasl/docs/`에 둔 파일은 `./kasl upgrade`가 삭제합니다).

원하는 것만 말하면 됩니다. "공지 기능 추가해 줘"라고 하면 Claude Code가 처음 한 번의 준비가 됐는지 보고, 사이트 소개가 없으면 한 번 묻고, 필드와 권한을 확인받아 기능을 만든 뒤 빌드까지 통과시킵니다. 사람은 처음의 확인에 답하고 만든 화면을 확인합니다.

### `new-feature` 스킬

- 요청 예시: "공지 기능 만들어 줘", "교역자 소개 추가", "인사말 페이지 추가" 같은 요청. Claude Code에서 `/new-feature`로 실행해도 됩니다.
- 하는 일: 유형·필드·권한·주소를 먼저 정해 `docs/features.md`에 작성하고 확인을 받은 뒤, `./kasl new feature`로 샘플을 복사하고 백엔드(스키마, 엔티티, API, 등록), API 타입, 프론트(관리자 화면, 공개 화면, 문구)를 채우고 마지막에 검증(`./kasl build`, 실행해서 확인)을 합니다.
- 직접 할 일: 처음의 결정(유형, 필드, 개인정보를 다루는지, 관리자 메뉴의 묶음과 순서)에 답하고, 만든 화면을 직접 실행해 봅니다. 스킬과 레시피가 다르면 레시피가 맞습니다.

### `a11y-review` 스킬

- 요청 예시: "접근성 점검해 줘", "출시 전 접근성 점검표 만들어 줘", "이 브랜치 화면 접근성 봐 줘". `/a11y-review`로 실행해도 됩니다.
- 하는 일: 범위(변경된 화면 또는 전체)를 정하고, 자동 검사 결과(`./kasl build frontend`, E2E)를 모으고, 코드와 문구를 한국형 웹 콘텐츠 접근성 지침(KWCAG 2.2) 33개 항목과 WCAG 2.2 AA 추가 기준으로 읽어 문제 후보와 확인 방법을 작성한 점검표를 `docs/a11y/YYYY-MM-DD-<범위>.md`에 작성합니다.
- 직접 할 일: **판정은 스킬이 하지 않습니다.** 점검표의 확인 방법대로 화면 낭독기 같은 보조기기로 직접 확인하고 판정란을 채웁니다([testing.md](testing.md) "접근성 점검").

### 견본과 문서는 저장소 안에 있습니다

레시피가 가리키는 샘플(`build/kasl-samples/…`)은 `./kasl extract samples`가 저장소 안에 꺼내고, KASL 문서의 사본은 `.claude/kasl/docs/`에 있습니다. 홈 폴더나 캐시 폴더에 꺼내지 않습니다. 그래서 AI 도구의 파일 권한을 사이트 프로젝트 폴더 안으로 제한해도 기능 만들기에 필요한 것을 모두 읽을 수 있습니다. 사본에 없는 KASL 문서(운영 환경 조건, 운영자 설명서)는 글에 "KASL 저장소 `docs/…`"로 기재되어 있고, 이 사이트의 `kaslVersion` 태그의 KASL 저장소에 있습니다.

## 개발 규칙

`.claude/kasl/KASL.md` "규칙"이 원본입니다. 사람이 읽기 쉽게 묶고, **빌드가 잡는 것과 잡지 않는 것**을 나눴습니다. 잡지 않는 것은 리뷰에서 사람이 확인합니다.

| 규칙 | 어기면 |
| --- | --- |
| 코어의 내부 패키지(`dev.isaacwell.kasl.*.internal`)와 자동 구성 패키지(`dev.isaacwell.kasl.autoconfigure`), `@ModuleApi`가 붙은 타입(KASL 모듈끼리만 사용하는 타입)을 사용하지 않습니다. 코어를 수정하지 않고, 필요한 것이 없으면 KASL에 요청합니다 | 빌드 실패(계약 테스트의 경계 규칙). 프론트는 코어의 공개 진입점(`@isaacwell/kasl/…`) 밖을 가져오면 린트 실패 |
| 기능 하나가 패키지 하나입니다. 기능 패키지끼리 서로 참조하지 않습니다. 프론트는 다른 기능을 그 기능의 `index.ts`로만 가져옵니다 | 빌드 실패(경계 규칙, 린트) |
| 화면에 표시될 문구는 코드에 직접 작성하지 않고 메시지 키로 작성합니다(백엔드 `messages/site/<기능>.properties`, 프론트 기능의 `messages.ts`) | 프론트는 린트 실패(한글 문구 직접 쓰기). 백엔드 코드의 문자열은 잡지 않습니다. 문구 파일의 잘못된 인코딩과 여러 문구 파일에 같은 키를 둔 것은 빌드 실패 |
| 색 값·Tailwind 임의 값을 직접 작성하지 않고 토큰을 사용합니다(토큰을 변경하려면 `src/ui/tokens.css`). 입력란에 placeholder를 사용하지 않습니다 | 린트 실패 |
| 공개 화면 코드는 관리자 코드(`admin/`, `@isaacwell/kasl/admin`)를 가져오지 않습니다 | 린트와 빌드 실패 |
| API 경로는 `/api/public/**`(GET만. 비회원의 쓰기는 `/api/public/site/` 아래의 `@PublicWrite`만), 외부 서버가 호출하는 `/api/inbound/**`(`@InboundCall`만), `/api/admin/**`(회원 모듈을 활성화한 사이트는 `/api/member/**`도)뿐입니다. 관리자 API에는 등록한 메뉴의 `@RequiresPermission(menu, action)`을 붙이고 `@SuperAdminOnly`·`@AuthenticatedOnly`는 사용하지 않습니다 | 앱이 시작하지 않습니다(계약 테스트의 앱 시작, 경계 규칙) |
| 보안 설정 클래스, `@EntityScan`, `@EnableJpaRepositories`를 만들지 않습니다. 코어의 빈은 KASL이 공개한 덮어쓸 수 있는 빈만 변경합니다 | 보안 빈을 변경하면 앱이 시작하지 않습니다 |
| Spring Cache, 직접 만든 `DataSource`, AI 공급자의 SDK를 사이트 코드에서 사용하지 않습니다 | 빌드 실패(경계 규칙) |
| 스키마 변경 파일로 만든 테이블마다 보관 성격을 선언합니다([modules.md](../recipes/modules.md) "테이블의 보관 성격") | 앱이 시작하지 않습니다 |
| **법에서 온 값**(보관 기간, 법정 기한 같은 숫자)을 사이트 코드에 박지 않습니다. 법령 값은 코어가 한 곳(`dev.isaacwell.kasl.compliance.ComplianceDefaults`)에 두고, 사이트가 선택할 값은 `application.yaml`의 `kasl.legal`에 둡니다([new-site.md](new-site.md) "운영 주체의 법적 성격"). 사이트 기능에 새 법정 값이 필요하면 KASL에 요청합니다 | 설정으로 변경할 수 있는 법정 값을 법보다 느슨하게 변경하면 앱이 시작하지 않습니다. 사이트 코드에 박은 숫자는 잡지 않습니다 |
| DB는 실제 PostgreSQL 18만 사용합니다. 한 번 배포한 스키마 변경 파일은 수정하지 않습니다 | H2는 운영 jar에 들어가면 빌드 실패(테스트에서 사용하는 것은 잡지 않습니다). 배포한 파일을 수정하면 이미 적용된 DB에서 Flyway의 검증(체크섬 비교)이 스키마 변경을 중단합니다 |
| KASL이 관리하는 파일(`kasl`, CI 워크플로, `.claude/kasl/`, KASL 스킬 등)을 수정하지 않습니다 | 빌드 실패(`checkKaslManagedFiles`) |
| 생성 파일(`frontend/src/generated/`)은 직접 수정하지 않고, 변경되면 함께 커밋합니다 | `./kasl check all`(CI)과 릴리스 빌드 실패 |
| 비밀 값을 저장소에 추가하지 않습니다 | `./kasl check leaks`(CI) 실패. 관리자 주소는 빌드 파일에 들어가면 빌드 실패 |
| Lombok을 사용하지 않습니다(DTO는 record). 모든 패키지에 `package-info.java`로 `@NullMarked`를 둡니다 | 잡지 않습니다. `@NullMarked`를 둔 패키지만 NullAway가 null 오류를 컴파일 오류로 잡습니다 |
| 아코디언·탭·대화상자 같은 위젯을 직접 만들지 않고 KASL 부품을 사용합니다([components.md](../recipes/components.md)) | 잡지 않습니다 |
| 회원이 올린 글을 관리자가 숨기거나 삭제하는 기능을 만들면 사유를 받고 작성자에게 이메일로 알립니다(이용약관 초안 제12조 ⑧) | 잡지 않습니다. 노출 점검 화면에서 삭제한 글은 KASL이 알립니다 |
| 자기 테이블에 공개 글을 두는 기능은 `ExposureSource` 빈을 등록하고, 글을 저장할 때 `Exposures.checkWrite`를 호출합니다([member-writing.md](../recipes/member-writing.md)). 등록을 누락하면 매일 밤의 개인정보 노출 점검에서, 호출을 누락하면 저장할 때의 노출 경고에서 그 글이 누락됩니다. 콘텐츠 종류(`ContentType`)로 등록한 기능은 KASL이 점검하므로 필요하지 않습니다 | 잡지 않습니다. 빌드와 시작 검사도 알리지 않습니다 |
| 직접 삭제하거나 숨기는 기능은 같은 트랜잭션에서 다시 적용 기록(`ReplayLog.record`)을 남깁니다([레시피](../recipes/README.md) "다시 적용 기록") | 잡지 않습니다 |
| 테스트는 인증을 우회하지 않습니다. 테스트를 삭제하거나 비활성화하지 않습니다. 다시 시도해서 통과시키지 않습니다 | E2E는 다시 시도하지 않게 설정되어 있습니다(`retries: 0`). 나머지는 잡지 않습니다 |

어떤 방법으로 만들지 정하기 어려우면 `.claude/kasl/KASL.md`의 "KASL의 핵심 가치"를 기준으로 선택합니다.

## 주의 사항

- **관리자 주소와 첫 관리자 설정 링크는 비밀처럼 다룹니다.** `build/run-dev/setup-link`의 링크, 관리자 주소(`kasl.admin.path`)를 대화·이슈·로그·스크린샷에 붙이지 않습니다.
- **`application.yaml`에 비밀 값과 접속 정보를 추가하지 않습니다.** 운영 값은 서버가 환경 변수와 비밀 값 폴더로 줍니다([운영 환경 조건](../environment/README.md) "앱 설정 키").
- **`kaslInfra`는 사람이 정한 값입니다.** 운영 방식을 변경하는 일이라 AI 도구가 수정하지 않게 합니다(`.claude/kasl/KASL.md`에도 기재되어 있습니다).
- **프론트 라우트와 백엔드 `PublicPageProvider`의 주소가 어긋나면 앱이 시작하지 않는데, 백엔드 테스트로는 드러나지 않습니다.** 기능을 넘기기 전에 `./kasl start`로 한 번 실행해 봅니다([checks.md](../recipes/checks.md) "띄워서 확인").
- **KASL 버전은 백엔드와 프론트를 함께 올립니다**(`gradle.properties`의 `kaslVersion`, `frontend/package.json`의 KASL 두 패키지). 다르면 빌드가 중단됩니다. 올린 뒤 `./kasl upgrade`([upgrade.md](upgrade.md)).
- **Windows**: 백엔드 문구 사전(`.properties`)은 UTF-8입니다. STS(이클립스)는 기본이 ISO-8859-1이므로 설정을 변경합니다([new-site.md](new-site.md) "설정"). 명령줄에 한글이 아닌 특수 문자가 포함된 값은 답변 파일로 지정합니다.
- **정적 분석 도구(gitleaks, semgrep 등)는 설치하지 않아도 됩니다.** 이 PC에 같은 버전이 있으면 그것을, 없으면 고정 버전의 컨테이너 이미지를 사용합니다. 예외는 그 줄이나 바로 윗줄에 `nosemgrep: <규칙 id> -- <이유>`로 작성합니다.
