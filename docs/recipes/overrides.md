# KASL 기본값 바꾸기 (덮어쓰기)

사이트는 KASL이 주는 기본값을 그대로 사용하고, 변경할 것만 정해진 자리에서 덮어씁니다(Spring Boot의 자동 구성과 같은 방식). 정해진 자리 밖에서 KASL의 동작을 변경하면 버전을 업그레이드할 때 알림 없이 깨질 수 있습니다. 변경하려는 것이 이 문서에 없으면 KASL에 요청합니다.

| Spring Boot | 백엔드 | 프론트 |
| --- | --- | --- |
| 자동 구성 | 코어와 선택 모듈의 자동 구성 | 기본 셸: 진입 HTML·진입 파일(가상 파일), 배치, 토큰, 첫 화면, 404, 스타일 가이드, 코어 라우트 |
| 스타터 | 모듈 의존성(`kasl-board` 등) | `defineSite({ modules: [board()] })`. 백엔드 의존성과 같은지 빌드의 `checkKaslModules`가 확인합니다 |
| `@ConditionalOnMissingBean` | 아래 "백엔드: 덮어쓸 수 있는 빈" | 아래 "프론트: 덮어쓰기 자리", `defineSite`의 항목, swizzle |
| 사용자 속성 | `application.yaml`에는 사이트 값만. 속성의 설명은 IDE가 표시합니다. 사이트가 만든 설정(`@ConfigurationProperties`를 붙인 record)도 Javadoc의 `@param`에 작성한 설명이 빌드할 때 자동으로 설명 파일이 됩니다(`kaslConfigurationMetadata`). 사이트의 설정은 `kasl.` 밖의 자기 접두어에 둡니다(`kasl.` 아래에 KASL과 설치한 모듈이 모르는 이름이 있으면 앱이 시작하지 않습니다) | `src/ui/tokens.css`에는 변경할 변수만, `src/ui/site.css`에는 추가할 규칙만 |
| 조건 평가 보고(`--debug`) | `./kasl site conditions` | 같은 명령, `KASL_DEBUG=1 npm run build` |

## 백엔드: 덮어쓸 수 있는 빈

KASL의 자동 구성은 아래 빈을 "사이트에 같은 타입의 빈이 없을 때만" 만듭니다. 사이트가 그 타입의 빈(`@Bean` 또는 `@Component`)을 두면 KASL의 것 대신 사이트의 것이 사용됩니다. 목록의 원본은 코어의 `dev.isaacwell.kasl.autoconfigure.OverridableBeans`(`ALLOWED`)입니다.

| 타입 | 쓰임과 기본값 |
| --- | --- |
| `java.time.Clock` | 현재 시각의 출처. 기본은 UTC 시스템 시계 |
| `dev.isaacwell.kasl.files.FileStore` | 업로드 파일의 저장소. 기본은 서버 폴더(`kasl.files.dir`) |
| `dev.isaacwell.kasl.files.MalwareScanner` | 업로드 파일의 악성 코드 검사. 기본은 clamd. 운영 환경은 테스트 전용 구현(`testOnly()`가 참)을 받지 않습니다. 지킬 약속은 인터페이스의 javadoc |
| `dev.isaacwell.kasl.files.ImageProcessor` | 이미지 변환. 기본은 imgproxy. 운영 환경은 테스트 전용 구현을 받지 않습니다. 시작 처리는 `start()`, 지킬 약속은 인터페이스의 javadoc |
| `dev.isaacwell.kasl.files.ImageIngest` | 업로드한 이미지를 사본 너비에 맞춰 받는 방법 |
| `dev.isaacwell.kasl.files.CachePurger` | CDN 캐시 비우기. 기본은 `kasl.cache-purge.provider`(`cloudflare`·`none`, 운영 환경은 꼭 작성합니다) |
| `dev.isaacwell.kasl.mail.MailSender` | 메일 보내기. 기본은 SMTP. 실패의 종류를 예외로 나눕니다. 지킬 약속은 인터페이스의 javadoc |
| `net.javacrumbs.shedlock.core.LockProvider` | 예약 작업의 잠금(ShedLock). 기본은 `kasl.shedlock` 테이블 |

앱이 시작할 때 사이트가 덮어쓴 빈을 확인합니다.

| 덮어쓴 빈 | 결과 |
| --- | --- |
| 위 목록의 빈 | 그대로 사용합니다. 버전을 업그레이드할 때 이 자리가 변경되면 업그레이드 안내로 알립니다 |
| 목록 밖의 KASL 빈(예: 감사 로그의 요청 문맥) | 앱은 뜨지만 시작할 때 경고(WARN)를 남깁니다. 다음 버전에서 그 자리가 없어지거나 뜻이 변경되어도 알리지 않습니다 |
| 보안 빈: `AuthenticationManager`, `SecurityContextRepository`, 세션 쿠키(`CookieSerializer`), 관리자 권한 판정(`AdminPermissionEvaluator`), 패스키 검증(`PasskeyVerifier`) | **앱이 시작하지 않습니다**("사이트는 KASL의 보안 빈을 덮어쓰지 않는다"). 보안 설정(`SecurityFilterChain`)을 사이트가 두지 못하는 것과 같은 규칙입니다 |

- 위 목록은 KASL의 빈을 **변경하는** 자리입니다. KASL에 기본 구현이 없어 사이트가 **추가하는** 연결 지점 빈(본인인증 업체 `IdentityVerifier`, 소셜 로그인 `SocialLoginProvider`, 회원 부가 정보 `MemberExtension` 등)은 덮어쓰기가 아니고 경고도 없습니다. 추가하는 법은 [modules.md](modules.md)(본인인증과 만 14세 미만 가입은 "본인인증 업체 연동과 만 14세 미만 가입")에 있습니다.
- KASL 코드(패키지 `dev.isaacwell.kasl`)가 정의한 빈은 덮어쓰기로 처리하지 않습니다. `kasl-test`가 테스트용으로 교체하는 시계·검사기·이미지 처리기도 같습니다.
- 빈이 아닌 설정은 `application.yaml`의 `kasl.*` 속성으로 변경합니다. IDE가 속성의 설명과 기본값을 표시합니다.
- 코어의 서버 문구(`messages/kasl/` 아래 영역별 파일)와 선택 모듈의 서버 문구는 같은 키를 사이트 사전(`messages/site.properties`)에 작성해 변경합니다. 찾는 순서는 사이트 사전 → 사이트 기능 사전(`messages/site/<기능>.properties`) → 모듈 사전 → 코어 사전입니다. 덮어쓰기는 기능의 문구 파일이 아니라 `site.properties`에 모아 둡니다(사이트 안에서 같은 키가 두 파일에 있으면 빌드가 실패합니다).

## 프론트: 사이트 선언 (`src/site.ts`)

사이트의 프론트는 `src/site.ts` 하나가 `defineSite`(`@isaacwell/kasl/site`)로 선언합니다. KASL의 Vite 플러그인(`kasl()`)이 이 파일로 공개 화면과 관리자 화면의 진입 파일을 만듭니다.

| 항목 | 내용 | 없으면 |
| --- | --- | --- |
| `name` | 사이트 이름(머리글, 탭 제목). 서버가 첫 HTML에 포함한 이름(관리자가 설정에서 정한 값)이 있으면 그것이 사용됩니다 | 꼭 지정합니다 |
| `i18n` | 사이트 사전(`src/i18n.ts`의 `i18n`). 활성화한 언어마다 사전이 있는지 빌드가 확인합니다 | |
| `modules` | 사용하는 선택 모듈의 사이트 묶음(`board()`, `moderation()`, `member()`, `comment()`, `ai()`). 백엔드 의존성과 같아야 합니다 | 모듈 없음 |
| `features` | 사이트 기능의 공개 쪽(`src/features/<id>/index.ts`의 `default`, `defineFeature({ id, routes })`). 관리자 쪽(`admin/index.ts`의 `default`, `defineFeatureAdmin(…)`)은 여기 있는 기능만 폴더 이름으로 자동으로 등록됩니다 | 기능 없음 |
| `routes` | 기능 밖의 고정 페이지. 라우트마다 제목과 `render`를 지정합니다 | `/`가 없으면 KASL의 기본 첫 화면 |
| `menu` | 주 메뉴(`{ path, label, id? }`, 게시판은 `{ board: '<slug>', id? }`) | 라우트의 `menu`를 선언 순서대로 |
| `footer` | 연락처 줄(`lines`)과 푸터 링크 줄의 링크(`links`: 선택 모듈의 링크 앞, 사이트맵·처리방침 링크 앞. 사이트맵 페이지의 "그 밖의 페이지"에도 들어갑니다) | 비어 있음 |
| `layout` | 배치 부품. 파일 `src/ui/SiteLayout.tsx`가 있으면 그것이 이깁니다 | KASL의 기본 배치(`DefaultLayout`) |
| `notFound` | 없는 주소의 화면. `<PageHeading>`을 갖춰야 합니다 | KASL의 기본 404 |

코어가 언제나 추가하는 라우트: 개인정보 처리방침(`/privacy`, `/privacy/:version`, `/privacy/:version/comparison`, `/privacy/children`), 1:1 문의의 답변 보기(`/form-reply`), 개발 서버에서만 스타일 가이드(`/styleguide`). 선택 모듈의 사이트 묶음은 자기 라우트(신고 모듈은 이용약관 `/terms`, `/terms/:version`, `/terms/:version/comparison`과 저작권 보호 안내 `/copyright`)와 배치 부품(회원 링크, 세션 만료 예고, 방문자 AI)을 추가합니다([modules.md](modules.md)).

`vite.config.ts`는 `plugins: [kasl()]` 한 줄입니다. 개발 서버의 포트는 환경 변수 `KASL_DEV_PORT`(기본 5173), 백엔드 주소는 `KASL_DEV_BACKEND`(기본 `http://localhost:8080`)로 변경하고, 옵션 `kasl({ dev: { port, backend, adminBase } })`로도 줍니다. 빌드는 관리자 주소(`KASL_ADMIN_PATH`, 사이트의 Gradle 빌드가 `application.yaml`의 `kasl.admin.path`를 넘깁니다)가 빌드 파일에 없는지 확인합니다. 공개 화면에 관리자 문구가 섞여도 빌드가 중단됩니다. 문구 키를 설명하는 글이라 공개 화면에 키가 있어야 하면 `kasl({ adminMessages: { allow: { 'kasl.admin.name': '사유' } } })`로 그 키만 허용합니다. 방문자가 처음 받는 스크립트의 크기는 빌드 기록에 나오고, `kasl({ firstLoadLimit: 250 })`처럼 상한(gzip KB)을 지정하면 넘을 때 빌드가 중단됩니다([public-screen.md](public-screen.md) "화면을 열 때 코드 받기"). 그 밖의 프론트 설정 파일(`vitest.config.ts`, `eslint.config.js`, `stylelint.config.js`, `prettier.config.js`)도 `@isaacwell/kasl-config`를 호출하는 래퍼 파일입니다.

## 프론트: 덮어쓰기 자리

정해진 경로(사이트 `frontend/` 기준)에 실제 파일을 두면 KASL의 기본값 대신 그 파일이 사용됩니다. 개발 서버, 빌드, 프리렌더, 조건 보고가 모두 같은 판정을 사용합니다. 목록의 원본은 `@isaacwell/kasl/vite`의 `SITE_SLOTS`입니다.

| 자리 | 파일 | 기본값의 원본 | 방식 | swizzle |
| --- | --- | --- | --- | --- |
| `index-html` | `index.html` | `@isaacwell/kasl/vite`(가상 진입 HTML) | 통째로 바꿈 | `--copy` |
| `admin-html` | `admin.html` | `@isaacwell/kasl/vite`(가상 진입 HTML) | 통째로 바꿈 | `--copy` |
| `layout` | `src/ui/SiteLayout.tsx` | `@isaacwell/kasl/site-ui`(`DefaultLayout`) | 통째로 바꿈 | `--wrap`(권장), `--copy` |
| `tokens` | `src/ui/tokens.css` | `@isaacwell/kasl/styles/public-tokens.css` | 기본값 뒤에 붙음 | `--copy` |
| `site-css` | `src/ui/site.css` | `@isaacwell/kasl/styles/public.css` | 기본값 뒤에 붙음 | 없음(파일을 만듭니다) |
| `favicon` | `public/favicon.svg` | `@isaacwell/kasl/assets/favicon.svg` | 통째로 바꿈 | `--copy` |

- **토큰과 규칙**: `tokens.css`에는 변경할 변수만, `site.css`에는 추가할 규칙만 작성합니다. 둘 다 KASL의 기본값 뒤에 붙으므로 tailwind나 기본 규칙을 다시 가져오지 않습니다. 변경한 토큰도 빌드가 대비를 검사합니다. 색 값은 부품에 직접 작성하지 않고 토큰으로만 사용합니다. `site.css`에서 색 토큰을 변경했거나 다른 토큰 파일이 있으면 빌드가 그 값을 보지 않으므로, 적용되는 순서대로 합쳐 직접 검사합니다: `npx kasl-contrast --merge node_modules/@isaacwell/kasl/styles/public-tokens.css src/ui/tokens.css src/ui/site.css`(`frontend/`에서 실행. 뒤 파일의 값이 앞 파일의 값을 대신하고, `@contrast` 선언은 한 파일에만 있어도 됩니다. 다크 모드를 비활성화한 사이트는 `--light-only`도 지정합니다).
- **본문 폭**: `max-w-prose`(소개, 게시판, 댓글, 폼의 최대 폭)는 `tokens.css`의 `--container-prose`를 따릅니다. 기본값 40rem(640px)은 본문 16px에서 한글 한 줄이 40자 안팎인 폭입니다.
- **공개 다크 모드**: `application.yaml`의 `kasl.theme.dark`를 변경하면 `./kasl build`(또는 `dev`)가 `build-settings.ts`를 다시 만듭니다. 진입 HTML의 `color-scheme`과 다크 테마의 규칙은 KASL이 그 값으로 맞춥니다(진입 HTML을 꺼낸 사이트는 직접 맞춥니다).
- **배치**: 먼저 `--wrap`을 사용합니다. 기본 배치를 감싸 자리만 채우므로 배치 자체(건너뛰기 링크, 머리글, 메뉴, 언어·테마 전환, 알림 자리, 푸터. 순서는 [공개 화면](public-screen.md) "레이아웃")와 선택 모듈이 추가하는 부품은 KASL을 올리면 함께 따라옵니다. 자리(화면 순서): `brandMark`(사이트 이름 앞의 로고. 지정하면 대표 색 띠를 대신합니다. [머리글의 로고](public-screen.md#머리글의-로고)), `headerEnd`(머리글 오른쪽, 언어 전환 앞. 좁은 화면에서는 "메뉴" 버튼을 눌러야 표시됩니다), `afterMain`(본문 뒤, 푸터 앞), `footerLinks`(푸터의 링크 줄, 사이트·모듈의 링크(`footer.links`) 뒤·사이트맵 링크 앞. 부품이라 사이트맵 페이지에는 들어가지 않습니다), `end`(배치의 맨 끝, 알림 영역 앞). 사이트맵에도 보여야 할 페이지의 링크는 자리가 아니라 `defineSite({ footer: { links } })`에 추가합니다. 예시: 데모 사이트의 `src/ui/SiteLayout.tsx`(사이트 이름 앞에 로고를 표시하고, 푸터에 문의 링크를 추가합니다. 문의하기는 주 메뉴에 있어 사이트맵에는 메뉴로 표시되므로 자리에 두었습니다).
- **배치와 사이트 부품이 가져오는 곳**: 동작 부품·접근성 도구·문구(`NavMenu`, `SkipLink`, `useT` 등)는 `@isaacwell/kasl/headless`, 모양을 입힌 부품은 `@isaacwell/kasl/ui`, KASL 서버·라우터에 연결된 것(`useLocalePath`, `useApiUrl`, `PageHeading`, `PRIVACY_POLICY_PATH`, 슬롯 이미지 `Image`, `PopupZone`, `DataSection`, 웹 접근성 인증마크 `AccessibilityMark`·`AccessibilityMarkFigure` 등)은 `@isaacwell/kasl/site`입니다. 통째로 복사한(--copy) 배치도 이 나눔대로 가져옵니다. 진입점별 범위는 [부품 목록](components.md) "두 단계와 진입점"입니다.
- 이름이 자리와 비슷하지만 다른 파일(대소문자, 확장자, 글자 두 개 이내의 차이)이 `src/ui/`에 있으면 빌드가 알립니다. 오타로 덮어쓰기가 조용히 안 되는 일을 차단합니다.
- 진입 HTML·진입 파일·공개 앱은 `frontend/build/kasl/`에 만들어집니다(git에 추가하지 않습니다). 직접 수정하지 않습니다.

### swizzle: 기본 부품을 사이트로 꺼내기

```
./kasl site customize                   # 꺼낼 수 있는 부품의 목록
./kasl site customize layout --wrap     # 자리 채우기(권장): 기본 부품을 감싸는 파일을 둔다
./kasl site customize layout --copy    # 전체 복사: 기본 부품의 원본을 둔다. 이 뒤로 KASL의 변경을 따라오지 않는다
```

- 꺼낼 수 있는 부품과 방식은 설치한 패키지의 `node_modules/@isaacwell/kasl/swizzle.json`에 있습니다: `layout`(wrap, copy), `tokens`, `index-html`, `admin-html`, `favicon`(copy).
- 꺼낸 파일의 첫 줄에 `kasl-swizzled <부품> <방식> from <버전>` 머리말이 들어갑니다(파일 형식에 맞는 주석). **삭제하지 않습니다**: `./kasl upgrade`가 꺼낸 부품을 알리고, `--diff`면 꺼낸 버전과 새 버전의 원본 차이를 표시합니다.
- 대상 파일이 이미 있으면 덮어쓰지 않고 중단됩니다. 다시 꺼내려면 삭제한 뒤 다시 실행합니다.
- 통째로 복사한(copy) 파일은 사이트의 것입니다. 버전을 업그레이드할 때 `./kasl upgrade --diff`로 KASL 쪽의 변경을 확인하고 직접 옮깁니다. 그래서 wrap으로 되는 일은 copy하지 않습니다.

## 그 밖의 덮어쓰기

| 무엇 | 기본값 | 덮어쓰는 법 |
| --- | --- | --- |
| 앱 이미지의 Containerfile | `kasl-devtools`의 리소스(실행 jar를 JRE 이미지에 복사만 합니다) | 사이트 루트에 `Containerfile`을 둡니다. `./kasl build image`·`./kasl release build`가 경고하고 릴리스 기록에 `CONTAINERFILE=site`를 남깁니다. DB 이미지(pgaudit)의 Containerfile은 변경할 수 없습니다 |
| 스키마 변경 파일 검사(squawk)의 설정 | `kasl-devtools`의 리소스 | 사이트 루트에 `.squawk.toml`을 둡니다(`./kasl check code`가 경고합니다) |
| 계약 테스트 | 사이트 플러그인이 다섯 개를 만들어 추가합니다 | 같은 계약을 상속한 테스트를 두거나 `kasl { siteTests { exclude("…") } }`([README.md](README.md) "테스트") |
| 점검 안내 화면 | (권장 인프라) 사이트의 `deploy/maintenance.html`. 없으면 서버 도구 번들의 기본 화면 | 사이트 디자인에 맞게 수정합니다(바깥 파일을 불러오지 않는 한 장짜리 HTML). 끝 예정 시각의 자리 `<!-- kasl:schedule -->` 한 줄을 남깁니다 |
| 장애 안내 화면 | (권장 인프라) 사이트의 `deploy/down.html`. 없으면 서버 도구 번들의 기본 화면 | 앱에 닿지 못할 때의 안내. 조건은 점검 안내 화면과 같습니다 |

KASL이 관리하는 파일(실행 스크립트, CI 워크플로, KASL 스킬과 지침, KASL 문서의 사본 `.claude/kasl/docs/` 등. 목록은 [사이트 안내](../site-guide/README.md) "사이트 프로젝트의 구조")은 덮어쓰는 자리가 아닙니다. 수정하면 빌드(`checkKaslManagedFiles`)가 실패하고, `./kasl upgrade`가 원본으로 되돌립니다.

## 무엇이 쓰이는지 보기 (조건 보고)

```
./kasl site conditions              # 개발용 실행 jar를 만들고(./gradlew bootDevJar) 백엔드와 프론트의 보고를 함께 보인다
./kasl site conditions --no-build   # 이미 만든 jar를 쓴다
```

한 줄에 JSON 하나(`{"kind", "name", "source", "where"}`)를 찍습니다. `source`는 `kasl`(기본값) 또는 `site`(사이트가 둔 것)입니다.

| `kind` | 내용 |
| --- | --- |
| `module` | 활성화된 KASL 모듈과 그 jar |
| `bean` | 덮어쓸 수 있는 자리를 채운 빈과 정의한 곳(`클래스#메소드`). 목록 밖이면 끝에 `(목록 밖)` |
| `property` | `kasl.*` 속성과 출처(파일과 줄, 환경 변수 등. 어디에서도 지정하지 않았으면 `기본값`). 값은 찍지 않습니다 |
| `slot` | 프론트의 덮어쓰기 자리마다 사용한 원본 |
| `route` | 공개 라우트마다 낸 쪽(사이트 `src/site.ts`·`src/features/<id>`, 모듈, 코어) |

- 백엔드 보고는 앱을 `--kasl.mode=conditions`로 실행해 받습니다. 개발용 DB가 떠 있어야 합니다(`./kasl start --no-app`). 없으면 그 쪽을 건너뛰고 알립니다.
- 프론트 보고는 `kasl()`이 개발 서버를 실행하거나 빌드할 때 사용하는 `frontend/build/kasl-conditions.json`입니다. `KASL_DEBUG=1 npm run build`(또는 `npm run dev`)면 빌드 기록에도 찍힙니다.
