# 선택 모듈 켜기

선택 모듈(기본 게시판 `kasl-board`, 회원 `kasl-member`, 댓글 `kasl-comment`, 신고 `kasl-moderation`, 주문·결제 `kasl-commerce`, AI `kasl-ai`)을 추가하고 사용하는 방법입니다. 어떤 모듈이 필요한지는 [new-site.md](../site-guide/new-site.md#선택-모듈-켜기) "선택 모듈 켜기"를 참고해 정합니다. 새로 만든 사이트에는 선택 모듈이 없습니다. 추가하려면 백엔드 의존성, 프론트의 사이트 선언(`src/site.ts`의 `modules`), 운영 설정 세 가지를 함께 변경합니다. 참고할 예는 선택 모듈을 모두 추가한 데모 사이트입니다.

| 자리 | 예시 |
| --- | --- |
| 백엔드 의존성 | `examples/demo-site/backend/build.gradle.kts` |
| 모듈 설정 | `examples/demo-site/backend/src/main/resources/application.yaml` |
| 프론트의 모듈 선언 | `examples/demo-site/frontend/src/site.ts`의 `modules: [board(), moderation(), member(), comment(), ai()]` |
| 운영 설정 | (권장 인프라) 사이트의 `deploy/site.conf`, `deploy/README.md`(새 사이트 생성기가 만듭니다. 원본: KASL의 `tools/kasl-new-site/src/main/site-template/deploy/`) |

## 공통 순서

1. `backend/build.gradle.kts`의 `dependencies`에 모듈을 추가합니다(템플릿에 주석으로 둔 줄을 풉니다. 버전은 `kasl-bom`이 정합니다). 추가하면 그 모듈의 메뉴, API, 스키마 변경(`db/kasl-<모듈>`)이 함께 활성화됩니다.
2. `frontend/src/site.ts`의 `modules`에 그 모듈의 사이트 묶음을 추가합니다: `board()`(`@isaacwell/kasl/board/site`), `moderation()`(`@isaacwell/kasl/moderation/site`), `member()`(`@isaacwell/kasl/member/site`), `comment()`(`@isaacwell/kasl/comment/site`), `commerce()`(`@isaacwell/kasl/commerce/site`), `ai()`(`@isaacwell/kasl/ai/site`). 회원·댓글 모듈은 신고 모듈(`kasl-moderation`)을 데려오므로 빌드 파일에 작성하지 않아도 `moderation()`을 함께 추가합니다. 백엔드 의존성과 `modules`가 다르면 빌드의 `checkKaslModules`가 실패합니다.
3. `application.yaml`에 그 모듈의 설정을 작성합니다. 비밀 값은 작성하지 않습니다. 회원·댓글·신고 모듈을 추가하면 `kasl.legal.request-documents-retention-months`와 `request-documents-retention-reason`(기관 요청의 연락처와 받은 서류를 보관하는 기간과 이유)도 있어야 합니다. 사이트를 만들 때 `later`로 답했으면 주석으로만 있으므로, 고객과 정해 값을 입력합니다. 없으면 앱이 시작하지 않고 테스트도 모두 실패합니다.
4. `./kasl update dependency-locks backend`(`./gradlew backend:dependencies --write-locks`)로 잠금 파일(`backend/gradle.lockfile`)을 갱신해 함께 커밋합니다. `./gradlew build --write-locks`는 사용하지 않습니다([checks.md](checks.md) "검사 순서"). 잠금 파일을 갱신하기 전에는 `./kasl build`도 "not part of the dependency lock state"로 실패합니다.
5. `./kasl build`가 `src/generated/site-api.ts`를 다시 만듭니다(모듈의 API가 명세에 추가됩니다). 변경된 파일을 함께 커밋합니다. 모듈의 공개 주소(게시판 `/boards/:slug`, `/boards/:slug/:id` 등)도 이 파일에 함께 기록되고, KASL 기본 테스트가 프론트의 라우트와 비교합니다.
6. 운영: 권장 인프라 사이트(`kaslInfra=recommended`)는 `deploy/site.conf`의 `MODULES`에 모듈 이름을 공백으로 나눠 작성합니다. 서버 도구가 여기 기재된 모듈의 비밀 값만 앱에 연결합니다. 사이트 기능의 비밀 값은 `SITE_SECRETS`에 작성합니다([external-services.md](external-services.md)). `./kasl ops check site-conf`가 `MODULES`를 백엔드 의존성과 비교해 다르면 실패합니다(생성기는 `MODULES`를 비워 두므로 모듈을 활성화할 때 함께 작성합니다). 자체 방식 사이트(`kaslInfra=none`)는 모듈의 비밀 값을 앱의 비밀 값 폴더에 둡니다([운영 환경 조건](../environment/README.md) "비밀 값").
7. 스키마가 변경되므로 배포할 때 `migrate`가 모듈의 변경을 실행합니다(코어 → 선택 모듈 → 사이트 순서).

사이트 묶음 하나가 공개 라우트와 기본 배치에 추가할 부품을 함께 냅니다. 관리자 화면은 여기에 없습니다: KASL이 만든 관리자 진입 파일이 `site.ts`가 가져온 모듈의 관리자 묶음(`@isaacwell/kasl/<모듈>/admin`)만 따로 불러옵니다(사용하지 않는 모듈의 코드와 문구는 관리자 번들에 들어가지 않습니다). 사이트가 관리자 화면을 연결할 일은 없습니다.

| 모듈 | 백엔드 의존성 | `site.ts`의 `modules` | 공개 화면과 배치에 추가되는 것 | `MODULES`와 비밀 값 |
| --- | --- | --- | --- | --- |
| 기본 게시판 | `dev.isaacwell.kasl:kasl-board` | `board()` | 라우트 `/boards/:slug`, `/boards/:slug/:id`. 관리자 메뉴는 글 `board`와 게시판의 설명·분류 `board-settings`. 게시판은 `kasl.board.boards`에 작성합니다 | `board`. 비밀 값 없음 |
| 신고 | (회원·댓글 모듈이 데려옵니다. 혼자 사용하려면 `dev.isaacwell.kasl:kasl-moderation`) | `moderation()` | 이용약관(`/terms`)과 저작권 보호 안내(`/copyright`), 두 화면의 푸터 링크. 신고 대화상자 `ReportDialog`는 글을 표시하는 화면이 둡니다(접수하면 글이 가려질 수 있으므로 `onReported`에서 글을 다시 읽습니다). 관리자 메뉴 `reports`(신고 처리)와 이용약관. 회원 모듈이 없고 `ReportTarget`을 하나도 등록하지 않았으면(판매하는 사이트 제외) 이용약관을 만들 수 없고 푸터와 사이트맵에도 "이용약관" 링크가 표시되지 않습니다. 신고 대상을 등록하면 표시됩니다 | `moderation`. 비밀 값 없음(키는 서버 키에서 파생) |
| 회원 | `dev.isaacwell.kasl:kasl-member` | `member()` | 회원 화면(`/member/…`), 머리글의 로그인·내 정보 링크(`headerEnd`), 머리글 아래의 변경된 이용약관 안내(`notices`), 배치 끝의 세션 만료 예고(`end`) | `member`. `kasl.member.password-pepper`(32자 이상) |
| 댓글 | `dev.isaacwell.kasl:kasl-comment` | `comment()` | 글 상세의 본문 뒤 자리(`ContentEnd`)에 댓글, 메일 링크 화면(`/comment-delete`, `/comment-email-remove`, `/comment-notice-off`, `/comment-post-notice-off`), 회원 모듈이 있으면 내 정보의 "문의와 기록" 탭에 "내가 작성한 댓글"과 "댓글 알림"(`memberSections`). 관리자 메뉴 `comments`·`comment-settings` | `comment`. 비밀 값 없음 |
| 주문·결제 | `dev.isaacwell.kasl:kasl-commerce`. 개발과 테스트에는 `testAndDevelopmentOnly`로 `kasl-commerce-mock`도 | `commerce()` | 구매자 화면(`/orders/…`), 내 정보의 "문의와 기록" 탭에 "주문 내역" 링크. 관리자 메뉴 `commerce-orders`·`commerce-refunds`, 정기 결제를 판매하면 `commerce-subscriptions` | `commerce`. 모듈의 비밀 값은 없고, 결제대행 업체의 키는 `SITE_SECRETS`에 작성합니다 |
| AI | `dev.isaacwell.kasl:kasl-ai`와 공급자 모듈 하나(`kasl-ai-anthropic` 또는 `kasl-ai-openai`) | `ai()` | 본문 뒤, 푸터 앞의 방문자 AI(`afterMain`). 관리자 화면에서는 챗봇을 여는 버튼이 상단 막대에, 번역 용어집과 사용량이 메뉴의 "설정" 묶음에 놓입니다 | `ai`, `AI_PROVIDER`(`anthropic`·`openai`), `AI_KEYS`(관리자 키 밖에 추가할 키: `visitor`·`member`). `kasl.ai.<공급자>.api-key.admin`(늘), `.visitor`(방문자 AI를 활성화하면), `.member` |

```ts
// src/site.ts
import { ai } from '@isaacwell/kasl/ai/site';
import { board } from '@isaacwell/kasl/board/site';
import { comment } from '@isaacwell/kasl/comment/site';
import { commerce } from '@isaacwell/kasl/commerce/site';
import { member } from '@isaacwell/kasl/member/site';
import { moderation } from '@isaacwell/kasl/moderation/site';

export default defineSite({
  …,
  modules: [board(), moderation(), member(), comment(), commerce(), ai()],
});
```

- 화면의 모양은 묶음의 옵션으로 변경합니다: `board({ loading, failed, notFound, classNames })`, `member({ … })`(`createMemberRoutes`의 옵션). 주지 않으면 KASL 기본 부품과 클래스입니다.
- 회원 링크와 방문자 AI는 기본 배치에 자동으로 추가됩니다(이 동작은 변경될 수 있습니다). 배치를 꺼낸(`./kasl site customize layout --copy`) 사이트에는 추가되지 않으므로 사이트가 직접 둡니다([overrides.md](overrides.md)).

### 끌 수 있는 기능은 설정과 메뉴도 함께 빠지게 합니다

설정 파일로 활성화하거나 비활성화하는 기능을 만들면, 비활성화된 동안 그 기능의 설정과 메뉴가 관리자 화면에 남지 않게 등록합니다. 관리자는 표시되는 설정이 동작한다고 생각하므로, 변경해도 아무 일이 없는 설정을 표시하지 않습니다.

- **설정**: 키는 비활성화되어 있어도 등록하고, 지금 사용하는 키인지를 함께 알립니다. 등록하지 않으면 그 키를 읽는 코드가 실패합니다. 사용하지 않는 키는 사이트 설정 화면과 그 API에 표시되지 않습니다(404). 저장된 값은 삭제되지 않아 기능을 다시 활성화하면 전에 정한 값으로 표시됩니다.
- **메뉴**: `AdminMenu` 대신 `AdminMenuProvider`를 등록하고, 비활성화되어 있으면 메뉴를 내놓지 않는 대신 `withheldMenuKeys()`로 키를 알립니다. 왼쪽 메뉴, 역할의 권한 표, "역할에 배정되지 않은 메뉴" 안내에서 함께 제외됩니다. 역할에 저장된 그 메뉴의 권한은 남아 있어 다시 활성화하면 그대로 사용합니다. 키를 알리지 않으면 그 메뉴 키로 권한을 선언한 API 때문에 앱이 시작하지 않습니다.
- **나머지**: 점검 알림(`ReviewAlertProvider`), 공개 준비 단계(`LaunchStepProvider`), 처리방침의 사실(`PolicyFactProvider`)은 비활성화되어 있으면 빈 목록을 내놓습니다. 선택 모듈이면 `PolicyFactProvider.disabledModules()`로 모듈 이름도 알립니다.
- **테스트**: 기능을 비활성화한 앱을 실행해 `GET /api/admin/settings`에 그 기능의 키가 없고 `AdminMenus`에 메뉴가 없는지 확인합니다.

화면이 없는 샘플은 `examples/demo-site/backend/…/clubroom`입니다(`demo.club-room.enabled`로 활성화합니다. 설정, 공개 준비 단계, AI 도구가 함께 제외됩니다).

```java
@Bean
SettingDefinitions bookingSettings(BookingProperties properties) {
    return SettingDefinitions.of(BookingSettings.all(), key -> properties.enabled());
}

@Bean
AdminMenuProvider bookingMenu(BookingProperties properties) {
    return new AdminMenuProvider() {

        @Override
        public List<AdminMenu> adminMenus() {
            return properties.enabled() ? List.of(BookingMenus.BOOKING) : List.of();
        }

        @Override
        public List<String> withheldMenuKeys() {
            return properties.enabled() ? List.of() : List.of(BookingMenus.BOOKING.key());
        }
    };
}
```

## 기본 게시판 (`kasl-board`)

- 평범한 게시판(제목, 본문, 첨부, 분류, 상단 고정, 공개 상태)은 기능을 만들지 않고 `application.yaml`의 `kasl.board.boards`에 작성합니다. 메뉴에는 `{ board: '<slug>' }`로 추가합니다. 주소와 이름은 설정에서 오므로 메뉴에 다시 작성하지 않습니다(예시: 데모의 `notice`).

  ```yaml
  kasl:
    board:
      boards:                # 적은 순서가 게시판의 순서입니다
        - slug: notice       # 공개 주소 /boards/notice
          name: { ko: 공지사항, en: Notices }   # 켠 언어마다 적습니다
        - slug: archive
          name: { ko: 자료실, en: Downloads }
          former-slugs: [library]   # 주소를 바꿨을 때만: 옛 주소
  ```

  ```ts
  // frontend/src/site.ts
  menu: [{ board: 'notice' }, { board: 'archive' }],
  ```

- 게시판의 추가·삭제와 이름·주소·순서는 메뉴와 함께 개발자가 정합니다. 관리자 화면에는 그 기능이 없고, 관리자는 글을 작성하고 게시판의 설명과 분류를 정합니다.
- `./kasl build`가 게시판 목록을 `src/generated/build-settings.ts`에 추가합니다. 함께 커밋합니다.
- 메뉴와 설정이 어긋나면 이렇게 드러납니다.

  | 어긋남 | 결과 |
  | --- | --- |
  | 메뉴나 푸터가 설정에 없는 게시판을 가리킴, `/boards/<slug>`를 주소로 직접 적음 | 개발 서버, 프론트 빌드와 테스트가 오류로 중단됩니다 |
  | 설정에 있는 게시판이 메뉴와 푸터 어디에도 없음 | 프론트 빌드와 개발 서버가 경고합니다. 일부러 숨긴 게시판이면 그대로 두어도 됩니다 |
  | 주소 형식이 틀림, 주소가 겹침, 활성화한 언어의 이름이 빠짐 | 빌드가 실패하고 앱이 시작하지 않습니다 |
  | 프론트를 빌드한 설정과 앱을 실행한 설정의 게시판이 다름 | 앱이 시작하지 않습니다 |

- **주소를 변경할 때**는 `slug`를 새 이름으로 수정하고 옛 이름을 `former-slugs`에 추가합니다. 앱이 시작할 때 글을 그대로 둔 채 주소를 변경하고, 옛 주소로 들어온 방문자를 새 주소로 보냅니다(301). `former-slugs`를 작성하지 않으면 새 게시판이 생기고 옛 게시판의 글은 방문자에게 표시되지 않습니다.
- **게시판을 없앨 때**는 설정과 메뉴에서 삭제합니다. 글은 삭제하지 않습니다: 방문자에게 표시되지 않을 뿐이고(목록, 상세, sitemap, 댓글, 첨부 파일), 관리자 화면에 "사이트에서 사용하지 않음"으로 남아 관리자가 글을 다른 게시판이나 휴지통으로 옮깁니다. 시작 로그에도 경고가 남습니다. 설정에 다시 작성하면 글이 다시 표시됩니다.
- 공개 주소는 `/boards/:slug`와 `/boards/:slug/:id`입니다.
- `modules`에 `board()`를 추가하지 않으면 그 주소는 404입니다(모듈의 제공자는 라우트가 없으면 사용되지 않고, `checkKaslModules`가 먼저 차단합니다).
- 관리자 메뉴는 글 `board`와 게시판의 설명·분류 `board-settings` 둘입니다.
- 사이트 코드가 게시글을 가리킬 때는 이름을 글자로 작성하지 않고 `BoardFeature`(`dev.isaacwell.kasl.board`)의 상수와 메소드를 사용합니다. 글자를 틀리면 오류 없이 파일이나 기록을 찾지 못합니다.

  | 이름 | 사용하는 자리 |
  | --- | --- |
  | `POST_TYPE` | 게시글의 종류: 파일 소유자 `Owner.of(BoardFeature.POST_TYPE, id)`, 조회수, 태그, 감사 기록의 대상, 휴지통 주소 |
  | `ATTACHMENT_ROLE` | 첨부 문서의 자리: `files.publicDocuments(owner, BoardFeature.ATTACHMENT_ROLE)` |
  | `MENU`, `SETTINGS_MENU` | 권한의 메뉴: `@RequiresPermission(menu = BoardFeature.MENU, action = PermissionAction.VIEW)` |
  | `BOARD_TYPE` | 게시판(설명과 분류)의 감사 기록 대상 |
  | `postsApiPath(slug)` | 글 목록 API의 주소: 첫 화면처럼 게시판 밖의 화면이 최근 글을 초기 데이터로 실을 때. 값은 `BoardPosts.findPublished`로 얻습니다([README.md](README.md) "게시판의 최근 글을 첫 화면에 보이기") |
  | `SLUG_PATTERN`, `REDIRECT_SOURCE` | 게시판 주소 이름의 형식(정규식), 옛 주소 리다이렉트에 남는 출처 |

  `POST_TYPE`만으로는 그 글이 공개인지 알 수 없습니다. 방문자에게 내보내기 전에 글이 공개 상태인지 확인합니다.

## 회원 (`kasl-member`)

- 설정은 `kasl.member.*`입니다: 가입 방식 `signup-mode`(`open`·`approval`·`invite`·`closed`. `invite`와 `closed`에서는 머리글과 로그인 화면에 "회원 가입" 링크가 표시되지 않습니다), 만 14세 미만 `under-14`(`block`이 기본. 법정대리인 동의 `guardian-consent`를 활성화하면 관리 화면에 "아동용 개인정보 안내"가 생기고 `/privacy/children`에 공개합니다, `public-screen.md`. 활성화하는 법은 아래 "본인인증 업체 연동과 만 14세 미만 가입"), 회원 업로드 `upload.enabled`(기본 꺼짐. 활성화하려면 media 도메인의 등록 도메인이 본 사이트와 달라야 하고, 같으면 앱이 시작하지 않습니다), 회원의 문서 업로드 `upload.documents.enabled`(기본 꺼짐, [member-writing.md](member-writing.md#문서-첨부)), 로그인 유지 `keep-login.enabled`(기본 켬, 비활성화하면 로그인 화면의 선택과 내 정보의 기기 목록이 사라집니다)·`keep-login.validity`(기본 30일, 1~30일).
- 회원 화면(`/member/…`: 가입, 로그인, 메일의 링크로 여는 화면(재설정, 초대), 내 정보)은 `createMemberRoutes`가 내놓습니다. 가입과 이메일 변경은 메일의 링크가 아니라 같은 화면에 입력하는 6자리 인증 코드입니다: 확인 링크 화면(`/member/verify-email`, `/member/confirm-email`)은 없습니다. 가입 화면은 이메일 → 코드 → 정보의 세 단계이고 사이트가 따로 맞출 것은 없습니다. 내용이 코드에 있어 `prerender`입니다. 모양은 `member({ classNames })`로 넘깁니다(주지 않으면 KASL 기본 `memberClassNames`).
- 기본 배치의 로그인·내 정보 링크(`member()`가 추가합니다)는 `useMemberHint()`로 구분합니다(첫 HTML에서는 언제나 "로그인"). 배치를 꺼내 직접 둘 때도 같은 훅을 사용하고, 링크 이름 같은 회원 문구는 `useMemberT()`(`@isaacwell/kasl/member`)로 읽습니다.
- 머리글에서 "회원 가입"만 제외하려면 `member({ headerSignup: false })`로 지정합니다. 머리글에는 "로그인"만 남고, 방문자는 로그인 화면의 가입 링크로 갑니다. 가입을 받지 않으려면 이것이 아니라 `signup-mode`를 변경합니다.
- 사이트의 화면에 가입 링크를 두려면 `SignupLink`(`@isaacwell/kasl/member`)를 사용합니다. 방문자의 가입을 받지 않는 사이트(`invite`, `closed`)에서는 표시하지 않습니다. 가입 방식은 서버가 첫 HTML에 기재하므로 API(`signup-options`)를 호출하지 않아도 되고, 미리 만든 HTML의 링크는 화면이 준비되기 전에도 숨깁니다. 글과 모양은 `<SignupLink className={buttonClass}>가입하고 시작하기</SignupLink>`처럼 지정하고, 지정하지 않은 글은 "회원 가입"입니다. 로그인한 회원에게 숨기려면 `useMemberHint()`와 함께 사용합니다.
- 가입을 받지 않을 때 다른 링크를 표시하려면 `useSignupEntry()`로 구분합니다: `useSignupEntry() ? <SignupLink /> : <Link to={to('/contact')}>문의하기</Link>`. 화면이 준비되기 전에는 두 경우 모두 참이고, 가입 링크가 있던 자리는 비어 있습니다. 직접 만든 링크에 훅만 사용하면 준비 전에 링크가 잠깐 표시되므로, 그 링크에 `data-kasl-signup-entry=""`를 지정합니다.
- 로그아웃 버튼을 내 정보 밖(머리글 등)에도 두려면 `useMemberLogout()`(`@isaacwell/kasl/member`)을 사용합니다. 내 정보의 [로그아웃]과 같은 과정입니다: 저장하지 않은 입력이 있으면(`useLeaveConfirm`을 사용하는 폼) 먼저 확인하고, 자동 보관한 작성 내용과 로그인 표시, 받아 둔 내 정보를 삭제한 뒤 `afterLogout`(기본 `/`)으로 이동하며 결과를 알립니다. `createMemberApi().logout()`만 호출하면 머리글이 로그인한 상태로 남습니다.

  ```tsx
  function LogoutButton() {
    const t = useSiteT();
    const loggedIn = useMemberHint();
    const { logout, busy, error } = useMemberLogout();
    if (!loggedIn) return null;
    return (
      <>
        <button type="button" aria-disabled={busy ? true : undefined} onClick={logout}>
          {t('site.header.logout')}
        </button>
        {error !== null && <p role="alert">{t('site.header.logout.failed')}</p>}
      </>
    );
  }
  ```

- 내 정보(`/member/me`)는 탭 네 개입니다. 사이트 화면이나 메일에서 어느 탭으로 보내려면 `memberMeTabPath('profile' | 'records' | 'security' | 'withdraw')`(`@isaacwell/kasl/member`)로 주소를 만듭니다. 탭의 모양은 `member({ classNames })`의 `tabs`로 변경합니다.
- 소셜 로그인에서 돌아오는 라우트(`/member/social/callback/:provider`)는 `member()`(`createMemberRoutes`)가 항상 내놓고, 백엔드의 회원 모듈이 그 주소의 첫 HTML을 담당합니다. 따로 활성화할 것이 없습니다: 백엔드에 `SocialLoginProvider` 빈을 등록한 사이트에서만 소셜 버튼과 계정 연결이 보이고, 등록하지 않은 제공자의 주소는 404입니다.
- 사이트 기능이 로그인한 회원을 알아야 하면 컨트롤러 인자 `@CurrentMember MemberPrincipal`을 사용합니다. 회원 정보에 항목을 추가하려면 `MemberExtension` 빈(탈퇴 등으로 회원을 파기할 때 회원 모듈이 `delete`를 호출하고, 그 뒤에도 `find`가 값을 돌려주면 파기가 실패합니다. 항목의 이름과 필수·선택은 개인정보 처리방침의 초안에 자동으로 들어갑니다. 아래 설명을 참고합니다), 선택 수집 항목은 `MemberConsentItem` 빈입니다(`nameKey`는 상태 줄과 버튼에 사용하는 짧은 명사형 이름, `labelKey`는 가입 화면의 동의 문구, `dataKey`는 그 동의로 처리하는 개인정보 항목(예: "생년월일, 이메일 주소"). 이름과 항목은 개인정보 처리방침 초안의 행으로 자동으로 들어가고, `dataKey`가 없으면 앱이 시작하지 않습니다. 회원이 동의를 철회하면 그 동의로만 받은 정보는 사이트가 삭제합니다. "[선택]" 같은 표시는 화면이 붙이므로 문구에 작성하지 않습니다). 닉네임으로 사용할 수 없는 단어를 추가하려면 `ReservedNameSource` 빈을 등록하고, 닉네임을 받는 사이트 기능은 `ReservedNames`를 주입받아 같은 검사를 사용합니다. 이름 `sensitive-membership`은 예약돼 있습니다: 회원 사실이 민감정보인 사이트(`kasl.legal.sensitive-membership`이 예)이면 회원 모듈이 이 별도 동의를 스스로 추가하므로, 사이트가 같은 이름의 항목을 등록하면 앱이 시작하지 않습니다.
- **부가 정보의 항목은 개인정보 처리방침에 자동으로 들어갑니다.** 관리자에게 다시 묻지 않으므로 코드의 선언이 곧 처리방침의 내용입니다. `@MemberField`의 `label`이 항목 이름이 되고, `requiredAtSignup()`이 참이면서 비울 수 없는 항목(`@Nullable`이 아니거나 `@NotBlank`처럼 빈 값을 거부하는 검증이 있는 항목)은 필수, 나머지는 선택으로 기재합니다. 민감정보로 분류한 항목은 별도 동의를 받는 처리로 따로 적고, 빈 값을 거부하는 검증을 붙이면 앱이 시작하지 않습니다. 항목을 추가하거나 제외하거나 분류나 필수 여부를 변경하면 처리방침에 "갱신 필요"가 뜨므로 새 버전을 시행합니다. `label`의 문구만 변경하면 뜨지 않습니다. 만 14세 미만의 가입을 받는 사이트는 아동용 안내에도 같은 이름이 표시되므로 `label`을 어린이가 알아볼 말로 짓습니다.
- **부가 정보로 권한을 구분하지 않습니다.** `MemberExtension`의 값은 회원 본인이 가입할 때 입력하고 내 정보에서 언제든 수정합니다(관리자는 볼 수만 있습니다). "직분"이나 "등급" 같은 항목을 이곳에 두고 그 값으로 볼 수 있는 글이나 할 수 있는 일을 구분하면 회원이 스스로 권한을 올릴 수 있습니다. 관리자가 정하는 값은 사이트의 다른 테이블에 두고 관리자 회원 상세에 추가한 구역에서 수정합니다(아래 "관리자 회원 상세에 구역 더하기").
- **회원이 사용하는 기능에는 회원별 횟수 제한을 둡니다.** 코어는 `/api/member/**`에 공통 한도를 걸지 않습니다. 컨트롤러에서 서비스를 호출하기 전에 `RateLimiter.hit(정책, "member:" + id)`로 세고 넘으면 `RateLimitExceededException`을 던집니다(429). 샘플은 데모 `memberpost/MemberPostController`입니다.
- **사이트의 테이블이 외래 키로 가리켜도 되는 KASL의 테이블은 `kasl.member(id)`뿐입니다**(`REFERENCES kasl.member (id)`). 그 밖의 `kasl`·`kasl_audit` 테이블과 열은 버전 사이에 예고 없이 변경됩니다. 가리키면 시작 계약 테스트(`KaslStartupTest`)가 실패하고 스키마 변경 파일, 외래 키, 수정할 방법을 알립니다.
- 회원의 이메일·닉네임을 로그와 감사 기록에 남기지 않습니다. `MemberFeature.subjectRef(id)`만 남깁니다.
- 이용약관: `moderation()`을 추가하면(회원·댓글 모듈을 사용하는 사이트는 항상 추가합니다) 공개 화면 `/terms`(시행 중인 버전)와 `/terms/:version`(이전 버전과 예고 중인 버전), `/terms/:version/comparison`(이전 버전과의 비교), 푸터의 "이용약관" 링크, 관리자 메뉴 "이용약관"이 생깁니다. 본문은 최고관리자가 관리자 화면에서 초안 작성 도우미로 만들거나 직접 작성해서 시행합니다. 도우미의 초안은 가입 방식, 댓글(비회원 댓글 포함), 이미지 업로드 같은 사이트 구성에 맞춘 조항을 넣고, 회원 모듈이 없는 사이트에는 방문자의 게시물만 다루는 초안을 줍니다. 초안은 사이트 설정의 사이트 이름과 개인정보처리자의 이름을 사용합니다. 사이트가 만들 것은 없습니다. 시행하기 전의 `/terms`는 "준비 중"이고, 회원 가입과 비회원 댓글도 받지 않습니다. 가입할 때는 시행 중인 버전에 동의해야 하고(필수), 동의한 버전과 시각은 회원 정보에 남습니다. 약관에는 신고·임시조치의 절차를 밝혀야 하고(정보통신망법 제44조의2 ⑤), 시행 전 확인 목록이 이 항목을 묻습니다. 시행할 때 "회원에게 불리한 변경"이라고 답하면 시행일을 30일 뒤부터만 정할 수 있습니다. 변경은 이용약관 화면과 내 정보에 예고하고 이메일은 보내지 않습니다(업종의 법이 통지를 요구하면 사이트에서 만듭니다: [규모·대상별 검토 사항](../scale-thresholds.md) 27번). 그 버전이 시행되면, 앞 버전에 동의한 회원은 다시 동의할 때까지 회원 기능을 사용할 수 없습니다. 이때 `/api/member/**`는 내 정보와 인증을 제외하고 403 `terms-agreement-required`이고, 공개 화면은 비회원과 같게 표시됩니다. 미성년 회원이 보호자의 동의 없이 다시 동의했다가 취소를 요청하면, 관리자가 회원 상세의 [약관 재동의 취소]로 전에 동의한 버전으로 되돌리고 회원에게 이메일이 갑니다.
- **회원이 자기 글을 삭제하는 주소에는 `@CurrentMember(whileTermsUnagreed = true)`를 붙입니다.** 변경된 약관에 동의하지 않은 회원도 자기가 작성한 것을 확인하고 삭제할 수 있어야 합니다. 자기 것을 확인하고 삭제하는 주소에만 붙이고 작성·수정에는 붙이지 않습니다. 붙이지 않은 주소는 모두 차단됩니다. 남의 글도 함께 표시되는 목록·상세에는 붙이지 말고 내 것만 주는 주소를 따로 둡니다. 화면은 `useMemberTermsUnagreed()`(`@isaacwell/kasl/member`)로 구분해 작성 양식을 그리지 않습니다. 샘플은 데모 `memberpost/MemberPostController`의 `/mine`과 삭제입니다.
- **2단계 로그인은 회원이 내 정보의 "로그인과 보안"에서 스스로 활성화합니다.** 사이트가 설정하거나 만들 것은 없습니다. 활성화한 회원이 비밀번호나 소셜 계정으로 로그인하면 등록한 패스키나 이메일의 6자리 인증 코드로 한 번 더 확인합니다. 패스키 로그인과 로그인 유지 중인 기기에는 다시 묻지 않습니다. 활성화한 회원은 패스키를 등록하거나 이메일을 변경하거나 탈퇴할 때에도 비밀번호에 더해 지금 이메일의 인증 코드나 등록한 패스키로 한 번 더 확인합니다. 코드가 이메일로 가므로 실제 메일 발송 설정이 되어 있어야 합니다(개발 PC에서는 실행할 때 안내하는 "이메일 보기" 주소(mailpit)에서 코드를 확인합니다). 이메일도 패스키도 사용할 수 없게 된 회원은 관리자가 본인인지 확인한 뒤 회원 상세의 [2단계 로그인 비활성화]로 풉니다.
- 사이트가 로그인 화면을 직접 만들었으면 `POST /api/member/auth/login`의 403 `two-step-required`도 다뤄야 합니다. KASL의 로그인 화면을 그대로 사용하면 따로 할 일이 없습니다. 내 정보 화면을 직접 만들었으면 패스키 등록과 이메일 변경의 403 `second-check-required`도 다룹니다.
- 한 주소로 가는 회원 메일(인증 코드, 재설정 링크)은 한 시간 5통·하루 30통입니다. 2단계 로그인의 인증 코드는 따로 세며 한 시간 10통·하루 50통입니다. 코드를 받지 못했다는 연락은 관리자가 회원 관리 화면의 "메일 발송 한도 초기화"로 풉니다(본인 확인 뒤, 사유 필수).

### 회원 정보에 항목 더하기

직분, 활동 지역, 기수처럼 회원마다 하나인 정보는 `MemberExtension` 빈으로 추가합니다. 사이트가 만드는 것은 record, 테이블, 저장과 조회뿐이고, 가입 화면과 내 정보의 입력란, 관리자 회원 상세의 표시, 처리방침 초안의 항목은 KASL이 이 정의로 만듭니다. 샘플은 데모 `member/ClubProfileExtension`입니다.

```java
public record ClubProfile(
        @MemberField(value = MemberFieldClass.GENERAL, label = "site.member.club.region") @Nullable ClubRegion region,
        @MemberField(value = MemberFieldClass.GENERAL, label = "site.member.club.term") @Nullable @Min(1) @Max(99) Integer term,
        @MemberField(value = MemberFieldClass.GENERAL, label = "site.member.club.intro", multiline = true) @Nullable @Size(max = 300) String intro) {
}
```

| 항목의 타입 | 입력란 | 덧붙이는 것 |
| --- | --- | --- |
| `String` | 한 줄 | `@Size(max)`의 길이를 넘으면 화면이 알립니다. `@MemberField(multiline = true)`면 여러 줄입니다 |
| `enum` | 선택 목록 | 선택지의 이름은 메시지 키 `<label>.<상수>`(예: `site.member.club.region.SOUTH`)입니다 |
| `LocalDate` | 날짜 | 지난 날짜만 받는 것 같은 조건은 `@Past` 등으로 겁니다. 서버가 그 입력란의 오류로 알립니다 |
| `boolean`, `Boolean` | 체크 | 체크하지 않아도 저장됩니다. `@Nullable Boolean`은 답한 적이 없는 것(`null`)과 체크하지 않은 것(`false`)을 구분합니다 |
| `Integer`, `Long` | 정수 | `@Min`·`@Max`의 범위를 도움말로 알립니다. 범위가 없으면 음수도 받습니다 |

- **테이블**: 회원 번호를 기본 키로 하고 `REFERENCES kasl.member (id) ON DELETE CASCADE`로 가리킵니다. 지금 값만 저장하고 회원과 함께 삭제하는 테이블이면 `RetentionTables.notHeld("이유", "site.<테이블>")`로 보관 성격을 선언합니다(아래 "테이블의 보관 성격"). 누락하면 앱이 시작하지 않습니다. 처리방침에 추가하는 `PersonalDataProcessing`은 선언하지 않습니다: 항목이 `@MemberField`에서 자동으로 들어갑니다. 샘플은 데모 `member/DemoMemberFeature`입니다.
- **그 밖의 타입이면 앱이 시작하지 않습니다**: `int`·`long`(비워 둔 것과 0을 구분할 수 없음), `BigDecimal`, `List`, 다른 record. 선택지의 이름이 문구 사전에 없을 때도 시작하지 않습니다.
- **동의는 여기서 받지 않습니다.** 체크 항목에 `@AssertTrue`를 붙이면 앱이 시작하지 않습니다. 동의는 `MemberConsentItem`으로 받아야 문구의 버전과 동의한 시각이 남고 회원이 철회할 수 있습니다.
- **민감정보**(건강, 종교, 노동조합·정당의 가입 등)는 `MemberFieldClass.SENSITIVE`로 분류합니다. KASL이 별도 동의(개인정보 보호법 제23조 ①)를 받고, 동의하지 않은 회원에게서는 받지 않으며, 동의를 철회하면 그 항목의 값을 비웁니다. 그래서 비울 수 있는 타입(`@Nullable`, `boolean` 대신 `Boolean`)이어야 합니다.
- **`find`에서 읽지 못하는 값을 `null`로 변환하지 않습니다.** enum의 상수를 없앤 뒤에 옛 이름이 저장된 행을 만나면 예외가 나게 둡니다. 그러면 내 정보와 회원 상세는 그대로 열리고, 그 부가 정보만 "불러오지 못했다"고 알리며 저장을 받지 않습니다(서버 로그에 부가 정보의 이름과 회원 번호가 남습니다). `null`로 변환하면 회원이 다른 항목을 저장할 때 남아 있던 값이 말없이 삭제됩니다. 상수를 없애거나 이름을 변경할 때는 저장된 값을 옮기는 스키마 변경을 함께 추가합니다.
- 범위나 길이를 나중에 좁히면, 전에 저장된 값은 그대로 표시하고 회원이 그 부가 정보를 저장할 때 그 입력란의 오류로 알립니다.

### 내 정보에 구역 더하기

알림 설정, 신청 내역처럼 사이트의 기능이 회원마다 갖는 것은 회원의 내 정보(`/member/me`)에 구역으로 추가합니다. 기능의 공개 선언에 `memberSections`를 지정합니다.

```ts
export default defineFeature({
  id: 'member-post',
  routes: memberPostRoutes,
  memberSections: [
    {
      id: 'member-post-notice',
      tab: 'records',
      title: i18n.text('site.member-post.notice.title'),
      component: lazyPage<MemberSectionProps>(
        async () => (await import('./MemberPostNotice.tsx')).MemberPostNotice,
      ),
    },
  ],
});
```

- `tab`은 `profile`("기본 정보와 동의")이나 `records`("문의와 기록")입니다. 본인 확인이 있는 "로그인과 보안"과 "회원 탈퇴"에는 추가할 수 없습니다. 구역은 그 탭의 KASL 구역 뒤에 놓입니다.
- **구역의 틀은 KASL이 그립니다.** 제목(`<h2>`)과 구역의 이름, 저장한 결과를 알리는 자리는 `component`에 다시 만들지 않습니다. 안에 제목이 필요하면 `<h3>`부터 사용합니다.
- 저장했으면 `notify(문구)`를 호출합니다. 구역의 끝에 글로 남고 화면 낭독기가 읽으며, 누른 버튼이 저장한 뒤 사라졌으면 초점이 구역의 제목으로 옮겨 갑니다. 저장하지 못한 것은 `notify`로 알리지 않고 누른 자리 가까이에 `role="alert"`로 남깁니다.
- 저장 버튼이 따로 있는 입력란이면 `useReportUnsaved(바꾼 값이 있는지)`(`@isaacwell/kasl/headless`)를 호출합니다. 저장하지 않고 화면을 떠나려는 회원에게 내 정보가 한 번 확인합니다.
- 모양은 `memberClassNames`(`@isaacwell/kasl/member/site`)를 사용하면 다른 구역과 같습니다.
- API는 `/api/member/<기능>/…`에 두고 회원을 `@CurrentMember MemberPrincipal`로 받습니다. **회원 번호를 주소나 요청의 값으로 받지 않습니다**: 다른 회원의 값을 읽거나 변경할 수 있게 됩니다. 내 정보는 변경된 이용약관에 아직 동의하지 않은 회원에게도 열리므로 `@CurrentMember(whileTermsUnagreed = true)`로 받습니다. 붙이지 않으면 그 회원의 화면에서 구역을 불러오지 못합니다.
- 회원마다의 값을 저장하는 테이블은 `kasl.member(id)`를 `ON DELETE CASCADE`로 가리키고 `RetentionTables`와 `PersonalDataProcessing`에 선언합니다. `RetentionTables`를 누락하면 앱이 시작하지 않지만, `notHeld`로 선언한 테이블의 `PersonalDataProcessing`을 누락한 것은 KASL이 알 수 없어 그 처리가 처리방침에서 누락됩니다.
- 회원 모듈이 없는데 `memberSections`를 지정했거나 `id`가 다른 기능과 겹치면 빌드가 실패합니다.
- 구역 하나가 오류를 내도 내 정보의 나머지는 그대로 표시됩니다. 그 자리에는 표시하지 못했다는 안내가 남습니다.

회원마다 하나인 입력 항목(활동 지역, 기수)이면 구역이 아니라 위의 부가 정보로 추가합니다. 가입 화면, 관리자 회원 상세, 처리방침 초안에도 함께 들어갑니다.

### 관리자 회원 상세에 구역 더하기

동호회 등급처럼 관리자가 회원마다 정하는 값은 관리자 회원 상세의 "회원 정보" 탭에 구역으로 추가합니다. 회원 본인이 수정하는 부가 정보(`MemberExtension`)에는 두지 않습니다. 샘플은 데모 `clubgrade/`와 `features/club-grade/`입니다.

```ts
// src/features/club-grade/admin/index.ts
export default defineFeatureAdmin({
  routes: [],
  memberDetailSections: [
    {
      id: 'club-grade',
      title: i18n.text('site.club-grade.title'),
      menu: 'club-grade',
      component: ClubGradeSection,
    },
  ],
});
```

- **메뉴를 개인정보를 다루는 메뉴로 등록합니다**: `AdminMenu.site("club-grade", …).withPersonalData()`. 구역의 API는 `/api/admin/` 아래에 두고 그 메뉴로 `@RequiresPermission`을 붙이며, 조회 응답은 `PersonalDataView`를 구현합니다. 그래야 누가 어느 회원의 정보를 열람했는지 감사 로그에 남습니다. 구현하지 않은 응답이 있으면 앱이 시작하지 않습니다.
- `withPersonalData()`를 누락하면 시작 검사가 그 API를 확인하지 않고 열람 기록도 남지 않습니다. 그래서 회원 상세가 구역의 내용 대신 등록이 맞지 않다는 안내를 표시하고 브라우저 콘솔에 수정할 곳을 출력합니다.
- 구역은 `menu`의 조회 권한이 있는 관리자에게만 표시됩니다. 회원 관리(`members`)의 권한과는 따로이므로 역할에 두 권한을 모두 부여합니다. 화면에 없어도 주소로 호출할 수 있으니 서버의 `@RequiresPermission`은 꼭 붙입니다.
- `component`는 `MemberDetailSectionProps`(`@isaacwell/kasl/admin`)를 받습니다. `memberId`는 화면에 표시된 회원의 번호이고, `status`는 구역의 끝에 있는 상태 줄입니다: 저장을 시작할 때 `status.start()`, 끝나면 `status.succeed()`, 실패하면 `status.fail(오류)`를 호출합니다. 제목(`<h2>`)과 상태 줄은 다시 만들지 않습니다.
- 저장하지 않은 입력이 있으면 `useUnsavedInput(바꾼 값이 있는지)`로 알립니다. 회원 상세가 떠나기 전에 한 번 확인하므로 `useLeaveGuard`나 `AdminForm`의 `guardLeave`는 사용하지 않습니다.
- 변경하는 API는 감사 로그에 `subjectRef(MemberFeature.subjectRef(id))`로 남깁니다. 테이블은 `kasl.member(id)`를 `ON DELETE CASCADE`로 가리키고 `RetentionTables`와 `PersonalDataProcessing`에 선언합니다.
- 회원 모듈이 없는데 `memberDetailSections`를 지정했거나 `id`가 겹치면 관리자 화면이 시작하지 않습니다. 빌드는 이것을 찾지 못하므로 관리자 화면을 한 번 열어 확인합니다.

### 본인인증 업체 연동과 만 14세 미만 가입

KASL에는 본인인증 업체의 구현이 없습니다. 사이트가 업체와 계약하고 연동을 추가합니다. 회원의 본인인증(내 정보)과 만 14세 미만의 그 자리 보호자 동의(휴대폰 본인인증, 시행령 제17조의2 ① 3호)가 같은 연동을 사용합니다.

| 할 일 | 방법 |
| --- | --- |
| 백엔드 빈 | `IdentityVerifier`(`dev.isaacwell.kasl.member`)를 구현해 빈으로 등록합니다. 사이트 안의 독립 패키지(`integration/<업체>/`)에 둡니다. `provider()`는 소문자·숫자·붙임표 |
| 인증 창을 여는 값 | `startParameters(requestId)`가 업체 요청에 KASL의 요청 번호를 실어 만듭니다(비밀 값은 포함하지 않습니다: 화면으로 나갑니다) |
| 결과 검증 | `verify(requestId, response)`가 업체의 결과를 **서버에서** 복호화·검증하고, 결과 안의 요청 번호가 `requestId`와 같은지 **반드시 대조**합니다. 다르거나 위조·만료면 빈 값 |
| 결과의 항목 | `VerifiedIdentity(di, ci, name, adult)`. 보호자 동의는 `adult`(성인인지, 업체 연동이 판정)가 참이어야 받습니다. 이름은 대조하지 않습니다(보호자 이름을 받지 않습니다). 생년월일은 넘기지 않습니다. 업체 연동이 `adult`를 채우지 않으면 보호자 동의를 받을 수 없습니다 |
| 비밀 값 | DI의 HMAC 키 `kasl.member.identity.di-hmac-key`(32자 이상). 업체 연동이 있는 운영 환경에서는 없으면 앱이 시작하지 않습니다. 권장 인프라에서는 `deploy/site.conf`에 `MEMBER_IDENTITY=yes`를 작성해야 이 값이 앱에 연결됩니다. 한 번 정하면 변경하지 않습니다(변경하면 같은 사람인지 대조할 수 없습니다). 업체가 준 키는 사이트의 비밀 값입니다: `RequiredSecretProvider`로 등록하고 `SITE_SECRETS`에 이름을 작성합니다([external-services.md](external-services.md) "비밀 값") |
| 프론트 | `member({ verifyIdentity, identityLabels, guardianNotice })`. `verifyIdentity(start)`는 업체의 인증 창을 열고 업체가 돌려준 값을 그대로(풀지 않고) 돌려주는 함수입니다. 사용자가 창을 닫거나 취소하면 `null`을 돌려줍니다(화면이 취소했다고 알립니다. 오류를 던지면 "실패했습니다"로 표시합니다). 내 정보의 본인인증과 가입·로그인·내 정보 안의 보호자 동의 단계(`GuardianConsentStep`)가 함께 사용합니다. 없으면 만 14세 미만 가입을 받지 않는다고 안내합니다 |
| 만 14세 미만 가입 활성화하기 | `kasl.member.under-14: guardian-consent`와 위의 빈. 빈이 없으면 앱은 뜨지만 만 14세 미만 가입은 받지 않고 가입 화면이 그 이유를 알립니다. 프론트에는 아동 안내(`GuardianNotice`, 법 제22조의2 ③)에 사용할 사이트 이름과 연락처를 `guardianNotice: { siteName, contact }`로 넘깁니다(없으면 역시 받지 않습니다). 아동용 개인정보 안내(`/privacy/children`)를 관리 화면에서 시행합니다 |
| 나이를 속인 가입 | 관리자가 회원 상세에서 "만 14세 미만 확인됨"으로 표시하면 계정의 이용이 중지되고 기한 안에 보호자 동의를 받아야 합니다. 기한은 `kasl.member.guardian-required-deadline`(기본이자 상한 5일. 동의 없이 모인 아동의 정보라 표준 개인정보 보호지침 제13조 ②의 5일에 맞췄습니다. 줄이기만 할 수 있고 늘리면 앱이 시작하지 않습니다). 본인인증 연결이 없는 사이트도 표시할 수 있고, 그 회원은 기한에 삭제된다고 안내받습니다 |
| 업체의 주소와 키 | 업체 API의 주소는 `OutboundTargetProvider`, 업체가 준 키는 `RequiredSecretProvider`로 알립니다. 권장 인프라에서 키를 등록하는 데에는 제한이 있으니 먼저 읽습니다: [external-services.md](external-services.md) |
| 테스트 | 실제 업체와 통신하지 않는 가짜 구현을 사이트의 테스트 설정에만 둡니다(결과 값 안의 요청 번호를 대조하는 모양까지 흉내 냅니다). 샘플은 `backend/kasl-member`의 테스트용 앱 `MemberTestApplication.FakeIdentityVerifier`입니다. 인증을 우회하는 경로를 운영 코드에 두지 않습니다 |

보호자 동의는 가입하는 그 자리에서 받습니다: 아동이 "만 14세 미만"을 선택하면 보호자가 그 화면에서 가입과 개인정보 처리의 확인 문구 둘을 체크하고 휴대폰 본인인증을 한 뒤에야 아동의 이메일·닉네임·비밀번호를 받습니다. 동의를 기다리는 계정, 보호자 메일과 링크는 없습니다. 만 14세가 되기 전의 새 동의(선택 항목의 새 버전 등)도 같은 방식으로 보호자가 함께 하고, 회원이 내 정보에서 "만 14세가 되었습니다"로 변경한 뒤에는 본인이 합니다. 동의 뒤 법정대리인의 열람·정정·삭제·철회와 "동의한 적 없다"는 이의는 사이트에 요청하고 관리자가 처리합니다(회원 상세의 안내 `kasl.members.guardianRequests.*`).

### 회원만 보는 콘텐츠

예시: 백엔드 `examples/demo-site/backend/…/memberpost`, 프론트 `examples/demo-site/frontend/src/features/member-post/`. 데모 화면의 이름은 "동호회 게시판"이고, **회원이 글을 작성하는 기능**의 샘플입니다. 본문을 작성하는 편집기와 저장은 [member-writing.md](member-writing.md)에 있습니다. 관리자가 글을 작성하는 게시판은 `kasl-board`가 담당합니다. 회원의 글을 비회원에게도 공개하려면 [비회원에게 공개하는 회원 글](member-writing.md#비회원에게-공개하는-회원-글)을 따릅니다.

#### 화면과 API

| 할 일 | 방법 |
| --- | --- |
| API | `/api/public`이 아니라 `/api/member/<기능>`에 둡니다. 로그인 없이는 401이고 응답은 `no-store`입니다. 공개 상태(`Publishable`)에 "회원 공개" 값을 추가하지 않습니다 |
| 화면의 주소 | 백엔드에 `MemberOnlyPages.of("/member-posts", "/member-posts/new", "/member-posts/:id", "/member-posts/:id/edit")` 빈. 첫 HTML과 sitemap에 내용이 나가지 않습니다 |
| 프론트 라우트 | `render: 'server'`이고 제목은 **고정 문구**입니다(글의 제목을 `dataTitle`로 내지 않습니다: 첫 HTML에 실리지 않는 값입니다) |
| 로그인하지 않은 방문자 | 화면이 `useMemberLoginRedirect(error)`로 `/member/login?next=<지금 경로>`로 보냅니다 |
| 회원에게 알림 메일 | 주소와 언어는 `MemberLookup.contact(회원 번호)`로 보낼 때마다 조회합니다. 가입 시각은 `MemberLookup.joinedAt`입니다. 비활성화하는 방법과 처리방침까지 [member-mail.md](member-mail.md)에 있습니다 |
| 글쓰기 화면 | 폼 위에 `IllegalFilmingNotice`를 둡니다(불법촬영물 게시는 처벌 대상이라는 사전 안내) |
| 동의 항목 | 선택 동의 항목을 근거로 처리하는 기능은 `MemberConsentCheck.agreedToCurrent`를 확인합니다. 문구의 버전을 올리면 다시 동의한 회원만 참입니다. 그 항목 없이 못 하는 기능만 `requireCurrent`로 차단합니다 |
| 회원이 직접 삭제하는 글 | 기능이 다시 적용 기록과 처리기를 둡니다([README.md](README.md) "다시 적용 기록") |
| 공개 범위·공개 검색 | 콘텐츠 종류면 `ContentType.of(…).membersOnly(권한 판단)`으로 등록합니다. 공개 검색에 추가하는 길이 없습니다([README.md](README.md) "공개 범위와 공개 검색") |

#### 화면 나누기

- 목록, 글 하나, 글 쓰기, 글 수정을 저마다 다른 주소의 화면으로 둡니다. 목록이나 글 아래에 글 쓰기 폼을 붙이면 댓글 입력란처럼 보입니다.
- 글 쓰기와 글 수정 화면은 폼을 보이기 전에 회원 영역의 API로 로그인과 약관 동의를 확인하고, 폼을 표시한 뒤에는 다시 받기에 실패해도 폼을 치우지 않습니다.
- 작성하던 내용이 있으면 `useLeaveConfirm`(`@isaacwell/kasl/site`)으로 떠나기 전에 묻습니다.

#### 파일

- 비공개로 둔 채 `StoredFiles.signedImages`로 내보냅니다.
- 회원이 작성하는 본문과 그 안의 이미지는 `MemberBodies`가 정화하고 그 회원이 업로드한 이미지인지 확인합니다([member-writing.md](member-writing.md)).
- 본문 밖의 이미지(대표 사진 등)는 화면의 `MemberImageField`로 받고 `MemberImages.save`로 저장합니다([member-writing.md](member-writing.md) "본문 밖의 이미지").
- 그 밖의 파일을 붙일 때는 `StoredFiles.link` 앞에서 `MemberUploads.requireLinkable(회원, 파일 id)`를 호출합니다.
- 글을 삭제할 때는 같은 트랜잭션에서 `StoredFiles.unlinkAll(글)`을 호출합니다. 호출하지 않으면 파일이 남아, 자동으로 작성하는 개인정보 처리방침의 "그 파일을 붙인 글이 모두 삭제되면 파기합니다"와 어긋납니다.

#### 글쓴이의 이름

글에는 회원 번호만 저장하고 닉네임은 저장하지 않습니다. 저장해 두면 닉네임을 변경한 회원의 옛 닉네임이 옛 글에 남습니다.

목록은 한 페이지의 회원 번호를 모아 `MemberLookup.nicknames(회원 번호 목록)`으로 지금 닉네임을 한 번에 조회합니다. 결과에 없는 회원은 탈퇴한 회원입니다.

#### 탈퇴

회원을 가리키는 열을 `kasl.member (id)` 외래 키로 두고 `MemberContentHandler` 빈을 등록합니다. 사이트의 테스트가 탈퇴 뒤에 `MemberPurgeInspector.remainingRows`가 비었는지 확인합니다.

회원이 "모두 삭제"를 선택해도 남는 내용이 있으면 `MemberContentHandler`에 안내를 선언합니다. 탈퇴 화면과 마지막 확인 대화상자가 건수와 이유를 표시하고, "모두 삭제합니다"라는 문구를 안내한 내용을 제외한다는 문구로 변경합니다. 탈퇴의 감사 기록에도 기능 이름과 건수가 남습니다.

```java
@Override
public Set<String> withdrawalNoticeKeys() {
    return Set.of("site.club-notice.withdrawal.kept");
}

@Override
public List<WithdrawalNotice> withdrawalNotices(long memberId) {
    return List.of(WithdrawalNotice.keptRegardless("site.club-notice.withdrawal.kept",
            repository.countClubNoticesBy(memberId)));
}
```

```properties
site.club-notice.withdrawal.kept=동호회 이름으로 게시한 공지이므로 작성자 정보만 삭제하고 내용은 남깁니다. 삭제하려면 탈퇴하기 전에 동호회 관리자에게 요청해 주세요.
```

- **회원 자신의 글에는 사용하지 않습니다.** 회원은 자기 개인정보의 삭제를 요구할 수 있습니다(개인정보 보호법 제36조). 단체의 이름으로 게시한 글처럼 회원 개인의 글이 아닌 것에만 사용하고, `detach`가 작성자와의 연결을 끊습니다.
- 문구에 남는 이유와, 삭제하려면 탈퇴 전에 누구에게 요청해야 하는지를 적습니다. `{0}`에는 건수가 들어갑니다.
- 0건이면 표시하지 않습니다. 남는 것이 없고 알릴 내용만 있으면 `WithdrawalNotice.info("문구 키")`를 사용합니다.
- 선언한 키의 문구가 활성화한 언어 가운데 하나라도 없으면 앱이 시작하지 않습니다.

#### 이용이 정지된 회원의 글

정지된 회원은 로그인 화면에서 본인 확인을 마친 뒤 자기 글 삭제와 탈퇴만 할 수 있습니다. 그 화면에 기능의 글이 나오도록 `MemberContentHandler`의 세 메소드를 **반드시** 구현합니다(기본 구현이 없습니다).

- `ownContentNameKey()`: 회원에게 표시되는 기능 이름의 문구 키입니다(활성화한 언어마다 문구를 둡니다).
- `ownContent(회원, 건너뛸 수, 개수)`: 그 회원이 작성한 글을 최신순으로 돌려줍니다. 요약은 `OwnContent.summarize(글자)`로 만들고, 신고로 조치되어 본인에게도 내용을 표시하지 않는 글은 요약을 빈 문자열로 둡니다.
- `deleteOwn(회원, id)`: **회원이 화면에서 직접 삭제할 때 사용하는 서비스 메소드를 그대로** 호출하고(신고 처리 중의 보관과 다시 적용 기록이 같아야 합니다), 트랜잭션은 구현이 열며, 없는 글과 남의 글은 `NotFoundException`입니다.

샘플은 데모 `memberpost/MemberPostService`입니다.

#### 탈퇴하며 남긴 글의 삭제 요구

선택입니다. 코어 `dev.isaacwell.kasl.privacy.WithdrawnContent` 빈을 등록하면 관리자가 정보주체 요구 화면에서 그 기능의 글을 공개 주소로 찾아 삭제합니다.

- `find`: 탈퇴한 회원의 글(회원이 작성했는데 작성자 연결이 없는 글)만 찾습니다.
- `idFromPath`: 공개 주소에서 id를 얻습니다.
- `eraseCheck`·`erase`: 관리자 삭제와 같은 보류 확인(`ContentPurges.confirmAdminPurge`)과 신고 잠금(`ContentPurges.hold(owner, ADMIN)`)을 거칩니다.

샘플은 데모 `memberpost/MemberPostService`입니다.

#### "보호자 동의 필요" 회원의 글

`MemberContentHandler.hideAuthorContent`·`showAuthorContent`를 구현합니다.

- 그 회원의 글에 신고·탈퇴와 따로의 표시(샘플은 `author_hidden`)를 두고, 목록·상세·검색 등 다른 사람이 읽는 모든 경로에서 제외합니다. 내용과 작성자는 그대로 둡니다.
- 기한 안에 보호자 동의가 없어 계정을 파기할 때는 `detach(회원, DELETE)`와 바로 이은 `purgeDetached()`로 글도 함께 파기합니다.

#### 신고

신고 모듈(`kasl-moderation`)의 기능입니다. 접수·차단·기간·알림·기록, 불법촬영물의 세부 사유와 정식 신고서, 심의·결과 통지·신고 기록 내려받기·기관 요청 등록은 모듈이 합니다. 기능은 백엔드에 `ReportTarget` 빈을 등록하고 화면에 신고 버튼과 대화상자를 둡니다.

| `ReportTarget`의 메소드 | 정하는 것 |
| --- | --- |
| `publicPath(id)` | 글의 공개 경로. 구현하면 불법촬영물 신고의 유통 위치로 남습니다 |
| `visibility()` | 공개 범위. 기본 구현이 없어 반드시 구현합니다(아래) |
| `nameKey()` | 관리자 신고 목록에 표시될 종류 이름의 메시지 키(예: `site.member-post.name`). 구현하지 않으면 메뉴·콘텐츠 종류의 이름이나 키가 표시됩니다 |
| `title(id)` | 관리자 신고 목록에 표시될 짧은 제목. 구현하지 않으면 표시되지 않습니다. 불법촬영물 등 신고와 차단한 글의 제목은 신고 모듈이 가립니다 |
| `targetSearch()` | 관리자가 기관·법적 요청의 대상 글을 찾아 선택하는 방법. 같은 이름의 보류 종류(`RetentionHoldType`)나 콘텐츠 종류가 없으면 재정의합니다(`RetentionHoldTargetSearch.sql(jdbcClient, SQL)`). 찾는 방법이 없는 신고 대상이 있으면 앱이 시작하지 않습니다 |

공개 범위 `visibility()`:

- 회원만 열람하는 글이면 `ContentVisibility.membersOnly(권한 판단, "site.<테이블>", …)`입니다. 글을 담은 테이블은 필수 인자입니다(아래 "코어의 안전망"). 비회원 신고에 글이 있는지 드러내지 않습니다.
- 콘텐츠 종류가 아닌 방문자의 글은 이것이 공개 범위를 지정하는 한 곳입니다. 콘텐츠 종류의 글이면 그 종류의 `visibility()`를 돌려줍니다.
- 그 글에 댓글을 붙이면 `CommentTarget.of(이 신고 대상, 메뉴)`로 등록해 공개 범위를 읽게 합니다.

화면:

- [이 글 신고] 버튼(`aria-haspopup="dialog"`)과 신고 대화상자 `ReportDialog`(`@isaacwell/kasl/moderation`)를 둡니다. 댓글 신고와 같은 방식입니다(샘플 `MemberPostDetailPage`).
- 신고하는 사이 글이 가려질 수 있으므로, 가려진 글의 안내를 표시할 때에도 같은 대화상자를 함께 그려 입력하던 정식 신고서를 지킵니다.
- 회원만 열람하는 화면이면 `signedIn`을 넘깁니다(권리침해 신고의 이메일 입력란을 그리지 않습니다).

#### 신고 처리 중의 수정

`ReportTarget.editPolicy()`는 **기본 구현이 없습니다**.

- **수정하는 경로가 하나라도 있으면**(작성자 본인이나 관리자) `ReportEditPolicy.guarded()`를 돌려주고, **수정하는 모든 경로에서** 자기 행을 잠근 뒤 덮어쓰기 전에 `ReportEdits.check(이 신고 대상 빈, id, ReportEdits.Editor.AUTHOR 또는 ADMIN)`을 호출합니다. 처리 중인 신고가 있으면 409 `under-report`이고, 문구는 신고 모듈이 정합니다.
- **수정하는 경로가 없으면** `ReportEditPolicy.notEditable("이유")`로 밝힙니다.
- **관리자 화면**의 조회 응답에는 `ReportEdits.blockingReportId(…)`의 값을 `editBlockedByReport`·`pendingReportId`로 실어 수정 버튼을 누르기 전에 차단하고 신고 상세(`/reports/{id}`)로 연결합니다(샘플: 댓글 상세의 "운영자 답글 고치기").
- **테스트**: 기능 테스트에서 `ReportEditContractTest`(`kasl-test`)를 상속해 경로마다 대상을 만들고 수정하는 방법을 구현합니다. `guarded()`인데 하위 클래스가 없으면 시작 계약 테스트 `KaslStartupTest`가 실패합니다. 회원만 열람하는 글이면 비회원의 신고를 받지 않으므로 `reporter(n)`를 재정의해 로그인한 회원을 돌려줍니다.

샘플은 데모 `memberpost`의 `MemberPostReportEditContractTest`와 글쓴이의 수정 `MemberPostService.update`(`PUT /api/member/member-posts/{id}`)입니다. `update`의 순서는 이렇습니다.

1. 행 잠금
2. 본인 확인
3. `ReportEdits.check`
4. 조치·보호자 동의 대기 글은 이유마다의 409
5. 노출 검사(개인정보 노출로 가린 글은 `Exposures.checkAuthorEdit`)
6. 이미지 연결
7. 저장과 "수정됨"의 `editedAt`

#### 신고 처리 중의 삭제

`ReportTarget`의 `finishDeletion(id)`, `heldContent(id)`, `heldDeletionIds()`는 **기본 구현이 없습니다**: 반드시 구현합니다. 글이 삭제되는 방식에 따라 셋 가운데 하나입니다.

| 메소드 | ⓐ 글쓴이가 직접 삭제할 수 있는 글(휴지통 없음) | ⓑ 휴지통을 사용하는 글 | ⓒ 삭제되지 않는 글 |
| --- | --- | --- | --- |
| `finishDeletion(id)` | `ContentPurges.release(owner)`만 호출합니다 | `ReportTarget.nothingToFinish()` | `ReportTarget.nothingToFinish()` |
| `heldContent(id)` | 잠가 둔 내용. 관리자 신고 상세에만 나갑니다 | `ContentPurges.heldContent(owner)`를 옮깁니다 | `ReportTarget.nothingHeld()` |
| `heldDeletionIds()` | `ContentPurges.hold`로 코어에 맡겼으면 `ReportTarget.noHeldDeletions()` | `ReportTarget.noHeldDeletions()` | 잠가 둘 글이 없으므로 `ReportTarget.noHeldDeletions()` |

`heldDeletionIds()`는 기능이 스스로 잠가 둔 글의 id입니다. 신고 모듈의 매일 점검이 신고가 이미 끝난 것을 찾아 `finishDeletion`을 다시 호출합니다. 코어에 맡긴 글(ⓐ의 `ContentPurges.hold`)과 ⓑ는 코어의 매시 작업이 다시 확인합니다.

**ⓐ 글쓴이가 직접 삭제할 수 있는 글**에서 할 일:

1. **작성자 쪽의 모든 삭제**(본인 삭제, `detach(회원, DELETE)`·`purgeDetached()`, 다시 적용의 삭제)에서 내용을 비우기 전에 `ReportLookup.holdDeletion(종류, id, DeletionCause.AUTHOR)`을 호출하고 이어서 `ContentPurges.hold(owner, ContentPurgeCause.AUTHOR)`를 묻습니다. 자기 행을 잠그기 전에, 삭제하는 트랜잭션 안에서 호출합니다.
2. `hold`가 참이면 그 글이나 그 글의 댓글에 처리 중인 신고가 있는 것입니다. 내용·파일·작성자를 삭제하지 않고 잠가 둡니다(샘플은 `hidden`과 `delete_requested_at`).
3. 응답과 그 뒤의 화면은 삭제한 글과 똑같아야 합니다(신고 중임을 글쓴이에게 드러내지 않습니다).
4. `HeldPurgeHandler` 빈(`handles`·`finishPurge`·`heldContent`)으로 마무리를 담당합니다. `finishPurge`는 이번에 삭제했으면 참, 이미 없으면 거짓을 돌려줍니다. 참이면 코어가 파기 기록에 드는 감사 기록을 남기므로 기능은 따로 남기지 않습니다.
5. `finishDeletion(id)`이 `ContentPurges.release(owner)`를 호출해도 댓글의 신고가 남았으면 그때까지 기다립니다. 해제로 끝나도 되살리지 않습니다.

**ⓑ 휴지통을 사용하는 글**은 신고 대상의 종류 이름을 콘텐츠 종류(`ContentType`) 이름과 같게 등록하면 끝입니다. 코어의 휴지통이 영구 삭제 전에 스스로 묻고, 처리 중인 신고가 있으면 남겼다가 신고가 끝나면 삭제합니다(샘플: `TrashedReportTargetTest.BoardPostReports`).

잠가 둔 내용은 신고 처리가 끝나기 전에는 자동으로 삭제되지 않습니다(요청 뒤 7일이 지나면 점검 알림과 주 1회 운영 알림 메일). 관리자 삭제와 신고 조치의 `remove`는 지금처럼 바로 삭제합니다. 댓글은 모듈이 이미 따릅니다. 샘플은 `MemberPostService`와 `MemberPostTest.DeleteHoldTest`입니다.

#### 신고 상세의 미리보기

선택입니다. `ReportTarget.preview(id)`를 재정의하면 관리자 신고 상세에 그 글의 본문이 표시됩니다(기본 `null`: 유통 위치의 링크만).

- 본문은 **글자만** 담습니다(HTML 본문이면 태그를 걷은 글자로).
- 이미지·첨부는 `PreviewLink(이름, IMAGE 또는 ATTACHMENT, 주소)`로 지정하면 열지 않고 링크로만 표시됩니다(회원만 열람하는 글의 파일은 `StoredFiles.signedImages`의 서명된 임시 주소).
- 신고할 수 없는 글과 다른 사람에게서 가린 글(보호자 동의 대기, 개인정보 노출로 가림 등)에는 `null`을 돌려줍니다.
- 접을지와 열람 기록은 신고 모듈이 정합니다.

샘플은 데모 `MemberPostService.preview`입니다.

#### 받는 신고 사유와 접수한 뒤의 처리 정하기

선택입니다. 재정의하지 않으면 모든 사유를 받고, 불법촬영물등 신고는 접수하면서 바로 숨김 처리합니다.

| `ReportTarget`의 메소드 | 정하는 것 |
| --- | --- |
| `reasons()` | 받는 사유. 일부를 받지 않으려면 `ReportReasons.except(이유, 제외할 사유…)`를 돌려줍니다. 불법촬영물등과 권리침해는 법이 신고와 삭제요청을 정한 사유라 제외할 수 없습니다 |
| `illegalFilmingIntake()` | 숨김 처리하면 게시물 하나가 아니라 서비스 단위(고객의 사이트 전체, 상점 전체 등)가 중단되는 종류만 `IllegalFilmingIntake.alertOnReceipt(이유)`를 돌려줍니다. 숨김 처리하지 않고 운영 담당자에게 이메일로 바로 알리고, 처리할 때까지 한 시간마다 다시 알립니다. 이유는 관리자 화면에 그대로 표시됩니다 |
| `autoBlockGroup(id)` | 비회원의 신고로 바로 숨김 처리하는 수를 따로 제한하는 묶음(고객 번호 등). 한 고객에 대한 신고가 사이트 전체의 상한을 소진하지 않게 합니다. 값에 개인정보를 넣지 않습니다 |

- 사유를 제외하면 화면의 `ReportDialog`에 `otherReasonGuide`를 넘겨 그 문제를 어디에 알려야 하는지 안내합니다.
- 게시물·댓글처럼 하나를 가리키는 종류에는 `alertOnReceipt`를 사용하지 않습니다. 불법촬영물등은 인식하면 지체 없이 조치해야 합니다(전기통신사업법 제22조의5 ①). 운영 알림을 받는 사람이 없으면 이 종류도 접수하면서 바로 숨김 처리합니다.
- 관리자가 "불법촬영물이 아님"을 확인하는 문구를 종류에 맞게 정하려면 메시지 키 `kasl.report.confirm-not-illegal.<종류>`를 사이트의 문구 파일에 넣습니다.

#### 다른 도메인에 있는 글의 주소

글이 이 사이트가 아니라 고객의 도메인에 있으면 `publicAddress(id)`로 전체 주소를 돌려줍니다. 신고의 유통 위치와 심의 요청에 실제 게시 주소가 남습니다. 주소의 호스트를 `kasl.report.location-hosts`에 적습니다. 고객이 추가될 때마다 호스트가 늘어나면 `ReportLocationHosts` 빈을 등록해 허용할 호스트를 판단합니다. 허용하지 않은 주소는 기록하지 않으며, 방문자의 신고는 위치 없이 접수하고 점검 알림에 표시합니다.

#### 사이트의 관리자 화면에서 직접 조치하기

선택입니다. 신고 처리 메뉴의 "직접 조치" 대신 사이트가 만든 관리자 화면에서 조치하려면 `OperatorMeasures`를 주입받아 `temporaryBlock`, `remove`, `release`를 호출합니다. 처리 기록, 감사 기록, 게시자에게 보내는 이메일, 30일 상한이 신고 처리 메뉴와 같습니다.

- 신고 처리 메뉴(`reports`)의 수정 권한은 `OperatorMeasures`가 확인합니다. 권한이 없으면 403입니다.
- 불법촬영물등은 신고 처리 메뉴에서만 조치합니다.
- 처리 중인 신고가 있으면 409입니다. 임시조치한 글을 삭제하려면 신고 처리 메뉴에서 삭제하거나 먼저 `release`로 해제합니다.
- 게시자와 관계없이 운영 주체가 조치하려면 그 기준과 절차가 이용약관에 있어야 합니다.

#### 조치의 내용에 따라 다르게 처리하기

선택입니다. 차단·해제·삭제의 이유나 기한에 따라 처리가 달라지는 기능은 `ReportMeasureContext`를 받는 메소드를 재정의합니다: `block(id, context)`, `unblock(id, context)`, `remove(id, context)`, 백업에서 복원한 뒤에 사용하는 `blockForReplay(id, context)`, `removeForReplay(id, context)`. 재정의하지 않으면 `block(id)` 등 기존 메소드가 호출됩니다.

| `ReportMeasureContext`의 값 | 뜻 |
| --- | --- |
| `ground()` | 조치의 출처. `REPORT`(방문자·회원의 신고), `REQUEST`(관리자가 대신 등록한 요청), `OPERATOR`(운영자의 직접 조치), `LEGAL_REQUEST`(기관 등의 법적 요청, 저작권 게시중단) |
| `reason()` | 접수할 때 선택한 사유 |
| `illegalFilming()` | 불법촬영물등에 대한 조치인지(관리자가 처리하면서 표시한 신고 포함) |
| `automatic()` | 접수에 따라 자동으로 차단한 것인지 |
| `disclosure()` | 게시자에게 알려도 되는 범위(아래) |
| `until()` | 임시조치가 끝나는 시각 |
| `replay()` | 복원 뒤의 다시 적용인지. 참이면 메일이나 알림을 보내지 않습니다 |
| `legalBasis()` | 법적 요청의 근거 이름 |

- 기능이 게시자에게 따로 알림을 보내면 `disclosure()`를 따릅니다. `DISCLOSED`이면 조치의 종류와 기한까지, `HIDDEN_FACT_ONLY`이면 숨김 처리되었거나 삭제되었다는 사실만 알립니다(불법촬영물등은 사유를 알리면 신고한 사람이 드러날 수 있습니다). `NOT_NOTIFIED`이면 알림을 보내지 않습니다.
- 신고를 저장하기 전에 호출될 수 있으므로 이 메소드 안에서 `ReportLookup`으로 같은 신고를 조회하지 않습니다.
- 테스트에서는 `ReportMeasureContext.forTest(출처, 범위)`로 만듭니다.

#### 게시자에게 조치와 기한 표시

선택입니다. 본인의 글이 언제까지 숨김 처리되는지를 "내 글"의 상세나 조치 내역에 표시하려면 백엔드에서 `ReportLookup.authorMeasures(종류, id)`를 호출해 응답에 그대로 싣고, 화면에 `AuthorMeasureNotice`(`@isaacwell/kasl/moderation`)를 둡니다.

- **게시자 화면에는 `authorMeasures`만 사용합니다.** 신고한 사람, 사유, 신고 내용, 처리 메모는 항목이 없습니다. 불법촬영물등에 대한 조치는 숨김 처리되었다는 사실만 돌려주고, 처리하기 전의 신고와 조치하지 않기로 한 신고는 돌려주지 않습니다.
- 호출하기 전에 요청한 회원이 그 글의 게시자인지 확인합니다.
- `block(id, context)`에서 받은 값을 저장해 두었다가 표시하지 않습니다. 관리자가 나중에 불법촬영물등으로 표시하면 표시해도 되는 범위가 줄어드는데, 저장한 값은 이전 내용을 계속 표시합니다. 화면을 만들 때마다 조회합니다.
- `notified()`가 거짓이면 게시자에게 개별 통지를 하지 않기로 한 법적 요청입니다. 화면에는 표시해도 되지만 메일이나 알림은 보내지 않습니다.
- 신고 처리 기록의 보관 기간이 지나면 조회되지 않습니다. 더 오래 표시하려고 직접 저장하면 보관 기간을 정하고 처리방침에 선언합니다.
- 사이트의 **관리자 화면**에는 `ReportLookup.measures(종류, id)`를 사용합니다. 사유와 신고 번호가 들어 있으므로 `reports` 메뉴의 열람 권한을 확인한 뒤 호출하고, 게시자나 방문자에게 보내는 응답에는 싣지 않습니다.

#### 조치에 대한 게시자의 의견 받기

선택입니다. 설정하지 않으면 조치를 알리는 이메일에 사이트의 문의처를 안내합니다. 의견 제출 화면으로 받으려면 두 곳에 같은 주소를 설정합니다. 한쪽에만 있으면 서버가 시작하지 않습니다.

1. `application.yaml`: `kasl.report.objection.page-path: /report-objection`
2. `src/site.ts`: `moderation({ objectionPath: '/report-objection' })`

그다음 최고관리자가 사이트 설정의 "신고 처리"에서 "의견 제출 화면으로 안내"와 삭제한 글에 대한 의견을 받는 날수를 정합니다. 정하기 전에는 문의처를 안내하고 화면은 404입니다. 정한 기간은 이용약관에도 적습니다.

- 게시자는 이메일의 링크로 한 번 제출합니다. 회원 게시자는 로그인해야 합니다. 관리자는 신고 상세에서 의견을 확인하고, 조치를 해제·삭제·유지하면서 회신합니다. 회신은 이메일로 게시자에게 그대로 발송됩니다.
- "내 글"의 상세에서도 받으려면 `AuthorMeasureNotice`에 `target={{ type, id }}`를 넘깁니다. 의견을 제출할 수 있는 조치에 버튼과 대화상자가 표시됩니다. 모양은 `reportObjectionClassNames`(`@isaacwell/kasl/moderation/site`)를 넘깁니다. 샘플은 데모의 `features/open-post/OpenPostMinePages.tsx`입니다.
- 삭제하면서 비회원 게시자의 이메일 주소를 함께 지우는 글은 회신할 주소가 남지 않으므로 링크 대신 문의처를 안내합니다.

#### 해제한 뒤의 공개 여부

`ReportTarget.visibleToOthers(id)`는 **기본 구현이 없습니다**. 지금 다른 사람이 그 글의 내용을 볼 수 있으면 참을 돌려줍니다. 신고를 해제할 때 신고 모듈이 `unblock` 뒤에 물어, 거짓이면 글쓴이와 신고인의 메일과 관리자 화면에 "다시 볼 수 있게 했습니다" 대신 해제했지만 계속 볼 수 없다고 알립니다.

- 공개 화면(회원만 열람하는 글이면 회원의 화면)의 읽기가 사용하는 조건을 그대로 사용합니다. 신고로 차단한 글뿐 아니라 관리자가 숨긴 글, 임시·예약 글, 휴지통의 글, 보호자 동의 대기나 개인정보 노출로 가린 글, 삭제를 요청받아 잠가 둔 글도 거짓입니다.
- `exists(id)`는 차단한 글에도 참이므로 대신 사용하지 않습니다.
- 기능이 스스로 글을 숨기며 글쓴이에게 알렸다면, 숨김을 푸는 트랜잭션에서 글의 행을 잠그기 전에 `ReportLookup.authorKnowsHidden(종류, id)`를 호출합니다. 신고로도 가려 둔 글이 나중에 다시 공개될 때 신고 모듈이 글쓴이에게 알립니다.

샘플은 데모 `MemberPostService.visibleToOthers`와 `MemberPostTest`의 상태별 테스트입니다.

#### 조치 메일의 글 주소

여러 언어 사이트에서 필요하면 구현합니다. `ReportTarget.pageLocale(id, reader)`를 재정의하면 조치를 알리는 메일에 그 언어의 화면 주소(`/en/…`)를 기재합니다. 글에 언어가 없으면 `reader`(받는 사람의 언어)를, 번역마다 글이 따로면 그 글의 언어를 돌려줍니다. 재정의하지 않으면 `publicPath(id)`의 주소를 그대로 기재합니다.

#### 개인정보 노출로 숨긴 글의 자리

관리자가 "개인정보 노출 점검"에서 숨긴 글은 다른 사람의 목록과 상세에 **자리를 남기고 숨긴 사실만** 알립니다. 회원이나 방문자가 작성한 글을 운영자가 스스로 가리면 신고에 따른 임시조치와 같이 조치한 사실을 게시판에 알려야 합니다(정보통신망법 제44조의3 ②가 준용하는 제44조의2 ② 후단).

- 없는 글(404)이라고 하거나 목록에서 제외하지 않습니다.
- 그 자리의 응답에는 제목·내용·글쓴이를 싣지 않고, 화면은 "숨김 처리된 게시물입니다", "사이트 관리자가 이 게시물을 숨겼습니다"처럼 표시합니다.
- 개인정보가 드러나 숨겼다는 이유는 글쓴이에게만 알립니다. 다른 사람에게 알리면 드러난 정보를 찾아보게 만듭니다.
- 글쓴이가 없다고 "탈퇴한 회원"으로 표시되지 않게 합니다.
- 신고로도 조치한 글이면 신고의 조치를 알립니다.
- 댓글은 차단합니다.

기능 테스트에서 `ExposureHiddenContractTest`(`kasl-test`)를 상속해 글을 만드는 방법과 다른 사람이 읽는 경로(상세, 목록 등)를 지정합니다. `ExposureSource`를 등록했는데 하위 클래스가 없으면 시작 계약 테스트 `KaslStartupTest`가 실패합니다. 운영자만 사용하는 종류처럼 자리를 남길 의무가 없으면 `noPlaceReason()`으로 이유를 밝힙니다.

샘플은 데모 `MemberPostService.get`·`list`와 `MemberPostExposureHiddenContractTest`입니다.

#### 개인정보 노출로 가린 글의 작성자 수정

노출 점검에서 가린 글도 작성자는 수정할 수 있게 합니다.

- **읽기**: 글을 읽는 API는 가린 글의 내용을 작성자에게만 주고 `Exposures.hiddenNotice(대상)`의 이유(종류·건수)를 함께 싣습니다. 다른 사람에게는 위의 "개인정보 노출로 숨긴 글의 자리"를 표시합니다.
- **작성자의 목록**: 가린 표시와 함께 제목을 남겨 찾아갈 수 있게 합니다.
- **공개 화면**: `site-ui`의 `ExposureHiddenNotice`로 이유와 "고친 글은 관리자가 확인한 뒤 다시 보입니다"를 표시합니다.
- **저장**: `Exposures.checkWrite` 대신 `Exposures.checkAuthorEdit(대상, 칸)`을 호출합니다. 바로 다시 검사해 찾은 것이 있으면 확인 헤더 없이는 422 경고이고, 저장하면 점검 목록에 "작성자가 수정함"으로 올라갑니다.
- **숨김 해제**: 글은 가린 채로 두고, 숨김 해제는 관리자만 합니다.

관리자는 숨긴 때부터 30일(정보통신망법 제44조의3 제2항, 제44조의2 제4항) 안에 삭제, 수정한 뒤 공개, 숨김 해제 가운데 하나를 선택해야 하고, 작성자가 수정해도 기한은 늘지 않습니다.

샘플은 데모 `MemberPostService.get`·`update`·`exposureState`·`deleteForExposure`와 `MemberPostExposureSource`입니다.

#### 가린 기록을 글의 상태와 맞추기 (`ExposureSource`)

가린 기록은 글이 가려져 있는 동안 남고, 밤마다의 점검이 글의 지금 상태와 맞춥니다.

- `ExposureSource.state(id)`(기본 구현이 없습니다)에서 없거나 삭제한 글은 `GONE`, 가려진 글은 `HIDDEN`, 그 밖은 `VISIBLE`을 돌려줍니다.
- 글을 삭제하는 트랜잭션에서 `ContentPurges.purged(대상)`를 호출하거나(휴지통 없이 삭제하는 글) `Exposures.targetDeleted(대상)`를 호출하면 기록이 그 자리에서 삭제됩니다.
- 점검 화면이 아닌 곳에서 숨긴 글을 다시 표시하는 동작이 있으면 그 트랜잭션에서 `Exposures.targetShown(대상)`을 호출합니다. 커밋 직전에 지금 내용으로 다시 검사해 기록과 기한 알림을 그 자리에서 맞춥니다(콘텐츠 종류의 공개는 코어가 호출합니다).
- `adminEditable()`(기본 구현이 없습니다)에는 관리자가 관리 화면에서 내용을 수정해 다시 공개할 수 있는지를 지정합니다.

#### 노출 점검에서 글을 지우는 길 (`ExposureDeletion`)

관리자가 기한 안에 글을 삭제할 수 있어야 하므로, 삭제하는 방법을 `ExposureSource.deletion()`(기본 구현이 없습니다)에 꼭 지정합니다. 글을 삭제할 수 있는 관리 화면이 있으면 `ExposureDeletion.onScreen(id -> 주소)`로 그 화면을 지정하고, 없으면 `ExposureDeletion.OnFindings`를 구현해 점검 화면에서 바로 삭제하게 합니다.

| `OnFindings`의 메소드 | 작성하는 것 |
| --- | --- |
| `menu()` | 삭제 권한을 볼 관리자 메뉴. 메뉴가 없는 기능은 `null`이고 최고관리자만 삭제합니다 |
| `restorable()` | 되돌릴 수 있는지 |
| `noticeKey()` | 함께 삭제되는 것을 알리는 문장의 메시지 키 |
| `author(id)` | 글을 작성한 회원과 작성 시각. 삭제한 뒤 이 회원에게 이메일로 알립니다 |
| `content(id)` | 관리자가 점검 화면의 [내용 보기]로 읽을 글의 지금 내용(글자만). 신고로 조치했거나 보호자 동의를 기다리는 글처럼 다른 이유로 닫아 둔 글이면 `null`을 돌려주고, 화면이 열 수 없는 글이라고 알립니다 |
| `delete(id)` | 기능의 기존 삭제 경로를 호출합니다 |

- 코어는 `content(id)`를 처리할 일이 남은 행에서만 호출하고 여는 것을 접속기록에 남깁니다.
- 권한, 처리 중인 신고(글이나 그 글의 댓글에 있으면 409로 거부합니다), 보류, 사유와 감사 기록, 작성자에게 보내는 이메일, 점검 행 삭제는 코어가 하므로 기능이 다시 하지 않습니다.
- 메뉴가 등록되지 않았거나 삭제 동작이 없을 때, 문구가 없을 때는 앱이 시작하지 않습니다.
- `delete`를 호출한 뒤에도 글이 남아 있으면(`state`가 `GONE`이 아니면) 전체를 되돌립니다.

#### 코어의 안전망

회원만 열람하는 글(콘텐츠 종류, 그리고 신고 대상의 `visibility()`에 테이블을 지정한 회원 글)은 API를 공개 영역이나 `/api` 밖에 잘못 두거나 공개 화면 제공자·sitemap·RSS에 넣어도 코어가 차단합니다.

- 공개 노출 경로에서 그 테이블을 읽는 SQL은 JPA든 `JdbcClient`든 404(sitemap은 그 제공자를 제외합니다)이고 ERROR 로그에 수정하는 법이 남습니다.
- 공개해도 파일은 비공개로 남습니다(회원 글은 파일 소유자 종류를 신고 대상과 같은 이름으로).
- 테이블 이름이 틀리거나 보관 성격 선언이 없으면 앱이 시작하지 않습니다.

코어가 보지 못하는 것은 직접 피합니다.

- 다른 스레드로 넘기는 읽기는 Spring의 실행기(`@Async`, 주입받은 `TaskExecutor`)로만 넘깁니다. `new Thread`, `CompletableFuture.supplyAsync`·`runAsync`의 기본 풀, 병렬 스트림(`parallelStream`)에서 회원 전용 글을 읽지 않습니다.
- 실행기 빈을 따로 만들면 주입받은 `ThreadPoolTaskExecutorBuilder`(또는 `SimpleAsyncTaskExecutorBuilder`)로 만듭니다. 코어의 작업 장식이 붙습니다. `new ThreadPoolTaskExecutor()`로 만들면 붙지 않습니다.
- 정적 필드 같은 손수 만든 캐시에 회원 전용 글을 담지 않습니다. Spring Cache와 직접 만든 `DataSource`·`DriverManager`는 경계 규칙이 차단합니다.

## 댓글 (`kasl-comment`)

- 백엔드 의존성은 `kasl-comment` 하나입니다(신고 모듈이 따라옵니다). 회원 모듈이 있으면 회원 댓글과 댓글 알림(내 댓글의 답글, 내 글의 새 댓글)이, 게시판 모듈이 있으면 게시판마다 댓글이 자동으로 활성화됩니다. 회원 모듈이 없으면 비회원 댓글만 받습니다. 비회원은 이메일을 입력하면 그 주소로 받은 인증 코드를 입력해야 댓글이 등록되고, 따로 동의하면 답글 알림을 받습니다. 비회원의 글쓰기는 지원하지 않습니다.
- 댓글을 받을 기능은 `CommentTarget` 빈과 상세 화면의 `<ContentEnd type id />`를 둡니다([post.md](post.md) "댓글"). 댓글 대상은 콘텐츠 종류(`CommentTarget.of(contentType)`)나 신고 대상(`CommentTarget.of(reportTarget, 메뉴)`)에서 종류 이름과 공개 범위를 읽습니다: 공개 범위는 그 글을 등록할 때 한 번만 선택합니다([post.md](post.md) "회원만 보는 글의 댓글"). 기본 게시판은 모듈이 이미 붙였고 관리자 화면 "댓글 설정"에서 게시판마다 활성화합니다(기본 끔).
- 설정은 `kasl.comment.*`입니다: 작성자 IP 해시 보관 `ip-hash-retention`(기본 `7d`, 1~30일), 본문 길이 `body-max-length`(1000, 상한 3000), 링크 수 `link-limit`(2), 최소 작성 시간 `min-write-time`(3초), 삭제 확인 링크 요청 한도 `delete-link-per-address-hour`(3)·`delete-link-per-address-day`(10)·`delete-link-per-comment-hour`(3), 관리자 답글 이름 `admin-display-name`(운영자), 사용할 수 없는 닉네임 `reserved-nicknames`(회원의 닉네임에도 적용됩니다. 한글 단어는 닉네임이 담고 있으면 차단하고, 영문자로만 된 단어는 단어 단위로 차단합니다: `admin2`와 `Admin_Kim`은 차단하고 `badminton`은 받습니다. `siteadmin`처럼 이어 붙인 것까지 차단하려면 그 단어를 추가합니다), 불법촬영물 사전 안내 `illegal-filming-notice`(기본 켬. **사전조치의무사업자에 해당하는 사이트는 비활성화하지 않습니다**: 유통방지 고시 제8조).
- 비회원 댓글을 활성화하면 처리방침 초안에 "비회원 댓글" 행이 생깁니다. 비회원 댓글도 신고·임시조치 대상이라 그 내용과 절차를 미리 이용약관에 밝혀야 합니다(정보통신망법 제44조의2 ⑤). 그래서 회원 모듈이 없어도 관리자 화면에 "이용약관"이 있고, 처리방침과 이용약관을 모두 시행해야 비회원 댓글을 받습니다. 비회원 댓글을 비활성화한 채 처리방침을 시행했거나, 회원 모듈이 있는 사이트에서 비활성화한 채 이용약관을 시행했으면, 비회원 댓글을 활성화한 뒤 그 문서의 새 버전을 시행해야 받습니다. 관리자 화면(대시보드, 댓글 관리, 댓글 설정, 문서 목록)이 무엇 때문에 받지 않는지 알립니다. 그 전에는 비회원의 댓글 양식 자리에 준비 중이라는 안내가 보이고, 서버는 409(`privacy-policy-required`, `terms-required`)로 거부합니다. 초안 작성 도우미의 초안에는 비회원 댓글의 조치 절차가 포함되어 있습니다.
- 화면의 모양은 `comment({ classNames })`로 변경합니다. 본문은 글자로만 그리고 링크는 `rel="nofollow ugc"`입니다(사이트가 HTML로 그리지 않습니다).

## 주문·결제 (`kasl-commerce`)

- 백엔드 의존성은 `kasl-commerce`와 `kasl-member`입니다. 회원의 주문만 받습니다. 사이트는 `Orders.place`로 주문을 만들고 `OrderTransactionHandler`로 주문의 처리를 연결합니다. 처음부터 따라 하는 순서와 결제대행 업체를 연결하는 방법은 [물건이나 유료 서비스를 판매하는 사이트](../site-guide/selling.md#주문결제-모듈로-만들기-kasl-commerce)에 있습니다.
- 필수 설정은 `kasl.commerce.payment.provider`와 판매 선언(`kasl.legal.sales.*`)입니다. `kinds`가 `[none]`이거나 `buyers`가 `anyone`이면 앱이 시작하지 않습니다. 정기 결제를 선언하면 `provider`에 지정한 구현이 `RecurringPaymentProvider`여야 합니다.
- KASL에는 실제 결제대행 업체의 구현이 없습니다. 개발하는 동안에는 `testAndDevelopmentOnly("dev.isaacwell.kasl:kasl-commerce-mock")`을 선언하고 `provider: mock`을 지정합니다. 이렇게 선언한 모듈은 개발용 실행과 테스트에만 포함되고 배포하는 실행 jar에는 포함되지 않습니다. `implementation`으로 선언하면 빌드가 실패합니다.
- 계약 기록과 대금결제·공급 기록의 보관은 모듈이 등록합니다. 불만·분쟁 기록과 표시·광고 기록의 `TradeRecordSource`는 사이트가 등록합니다.
- 사이트의 코드가 환급의 결과를 처리하면 [실패한 환급의 금액 정정](../site-guide/selling.md#실패한-환급의-금액-정정)을 함께 확인합니다. 더 환급할 금액이 없게 정정하면 `refunded`가 호출되지 않습니다.
- 구매자 화면의 주소(`/orders`)는 변경할 수 없으므로 사이트의 라우트와 겹치지 않게 합니다.

## AI (`kasl-ai`)

- 백엔드 의존성은 `kasl-ai`와 **공급자 모듈 하나**입니다. 템플릿의 `backend/build.gradle.kts`에 주석으로 둔 줄을 풉니다:

  ```kotlin
  implementation("dev.isaacwell.kasl:kasl-ai")
  implementation("dev.isaacwell.kasl:kasl-ai-anthropic") // 또는 kasl-ai-openai
  ```

  설정의 `kasl.ai.provider`와 포함된 모듈이 다르거나, 공급자 모듈을 둘 추가하면 앱이 시작하지 않습니다. 개발용 `fake`는 모듈이 없어도 개발 환경에서만 사용합니다.
- 의존성을 넣어도 `kasl.ai.enabled`를 활성화하기 전에는 공급자를 호출하지 않고, 관리자 화면에 AI의 설정과 메뉴가 표시되지 않습니다. 실제 사이트는 `provider`, `model`을 작성합니다(코드에 기본 모델이 없습니다). 작업은 `kasl.ai.tasks.<이름>.enabled`로 하나씩 활성화합니다.
- **키는 쓰임마다 따로입니다**: 관리자 키 `kasl.ai.<공급자>.api-key.admin`은 늘, 방문자 AI를 활성화하면 방문자 키 `.visitor`가 따로 있어야 합니다(관리자 키와 같으면 시작하지 않습니다). 운영에서는 `site.conf`의 `AI_KEYS=visitor`처럼 작성하고 `kasl-secret`으로 키를 등록합니다. **앱은 금액을 세지 않습니다**: 금액 한도와 알림은 공급자 콘솔에서 키(프로젝트·작업 공간)마다 정합니다. 공급자가 그 키의 한도로 거절하면 그 키 쪽만 중단되고 점검 알림 `ai-quota`가 뜹니다.
- 대체 텍스트 제안이 이미지를 보내는 것은 최고관리자가 사이트 설정 "대체 텍스트 제안에 이미지 보내기"로 활성화합니다(기본 꺼짐, 처리방침의 사실에 반영됩니다). 방문자·챗봇의 횟수 한도도 사이트 설정에서 정해 둔 범위 안에서 변경합니다. 설정 파일의 값은 처음 값입니다.
- 관리자 챗봇은 `kasl.ai.admin-assistant.enabled`, 방문자 AI는 `kasl.ai.visitor-assistant.enabled`로 따로 활성화합니다. 방문자의 질문은 외부 AI 서비스로 전송되므로, 처리방침을 시행하기 전에는 방문자 AI가 질문을 받지 않습니다: 대화 창에 이유를 알리는 안내가 표시되고 서버는 409(`privacy-policy-required`)로 거부합니다. 처리방침을 시행한 뒤 방문자 AI를 활성화하거나 공급자(`provider`), 이전받는 자(`transfer.recipient`), 국가(`transfer.country`)를 변경해 배포해도 같습니다: 최고관리자가 변경된 설정을 반영한 새 버전을 시행할 때까지 질문을 받지 않으므로, 배포하기 전에 고객에게 알립니다. 관리자 기능은 그 전에도 사용할 수 있습니다. 미성년자가 방문자 AI를 이용할 수 있는 사이트는 활성화하기 전에 AI 서비스 업체의 약관과 이용 정책에서 미성년자 이용 조건을 확인합니다. 업체에 따라 사이트가 미성년자의 부모나 보호자에게서 동의를 받아야 하거나, 사이트가 이용자의 연령을 확인하고 유해한 내용을 걸러 내는 조치를 갖춰야 합니다.
- **처리방침의 위탁·국외 이전 항목은 사이트가 작성합니다**. 공급자와 맺은 계약(데이터 처리 조건)을 보고 `application.yaml`의 `kasl.ai.transfer`에 작성합니다: `recipient`(계약서의 법인 이름), `country`(국가), `retention`(입력의 보유·이용 기간), `training`(`not-used`·`used`, 학습에 사용하면 `training-note`에 거부 방법)은 꼭 적고, `contact`(연락처), `basis`(「개인정보 보호법」 제28조의8제1항의 해당 호), `items`·`method`(KASL 문장 대신 사용할 때)는 필요하면 작성합니다. `retention`에는 업체의 기본 보존 기간과 함께 예외도 작성합니다(예: 업체가 이용 정책 위반으로 표시한 입력을 더 오래 보관하는 기간, 사이트가 업체와 맺은 무보존 계약). `country`에는 업체가 입력을 보관하는 국가와 처리하는 국가를 모두 작성합니다. 업체의 데이터 처리 부속서, 데이터 보존 안내, 하위 처리자 목록에서 확인합니다. `recipient`는 사이트가 있는 지역에 따라 계약 상대 법인이 다르므로 약관의 계약 당사자 조항에서 확인합니다. AI를 활성화했는데 꼭 작성할 항목이 비면 **운영 환경에서는 앱이 시작하지 않고** 개발 환경에서는 경고만 남깁니다. 작성한 값은 처리방침 초안의 수탁자 표, 국외 이전 표, 생성형 AI 부록, 아동용 안내에 들어가고, 값을 변경하면 처리방침 화면에 "갱신 필요"가 뜹니다. `recipient`나 `country`를 변경하면 새 버전을 시행할 때까지 방문자 AI가 질문을 받지 않습니다.

  ```yaml
  kasl:
    ai:
      transfer:
        country: (이전되는 국가)
        retention: (입력의 보유·이용 기간)
        training: not-used
  ```
- 관리자 화면의 AI 부품(작성 보조, 대체 텍스트 제안, 번역 초안)은 `modules`에 `ai()`가 있으면 관리자 진입 파일이 코어 화면에 끼웁니다(`createAiAdmin()`의 `extensions`). 서버가 AI를 사용할 수 없다고 답하는 동안에는 AI 버튼이 하나도 표시되지 않습니다. 기능의 편집 화면은 `WritingAssistSlot`과 `ImageContext`에 편집 대상 `target={{ menu: '<메뉴 키>', id: 글 id 또는 null }}`을 넘깁니다: 그 글을 수정할 권한(새 글은 `CREATE`, 있는 글은 `UPDATE`)이 없으면 버튼을 그리지 않고, 서버도 같은 권한을 확인합니다. `target`을 넘기지 않으면 버튼이 없습니다.
- 번역 용어집은 관리자 화면 "AI 번역 용어집"(`/ai/glossary`, 메뉴 `ai-glossary`의 권한)에서 수정합니다. `kasl.ai.translation`은 처음 값입니다.
- 방문자 AI(`<VisitorAssistant>`)는 `ai()`가 기본 배치의 본문 뒤에 둡니다. 상태를 서버가 모든 공개 페이지의 첫 HTML에 실어 주므로 페이지가 뜰 때 API를 호출하지 않고, 활성화하지 않은 사이트에서는 아무것도 그리지 않습니다.
- 사이트는 공급자의 SDK나 HTTP로 공급자를 직접 호출하지 않습니다. AI 호출은 `AiGateway`로만 나갑니다(`SiteArchitectureTest`가 SDK 패키지를 차단합니다). 사이트 고유 작업은 `AiTask` 빈으로 등록합니다.
- 기능의 글에 "AI 도움" 표시와 번역 만들기를 붙이는 법은 `post.md`.
- 실제 공급자 호출은 아직 한 번도 확인하지 않았습니다(개발용 가짜 공급자 `fake`와 로컬 가짜 서버로만 확인했습니다). `fake`는 개발 환경에서만 사용할 수 있고 운영 환경에서 활성화하면 앱이 시작하지 않습니다.

### 대화에 사이트의 도구 더하기 (`AiTool`)

관리자 챗봇과 방문자 AI는 **도구**로 확인한 것만 근거로 답합니다. 사이트 기능의 자료를 답하게 하거나 관리자가 챗봇으로 일을 시키게 하려면 `AiTool` 빈(`dev.isaacwell.kasl.ai`)을 등록합니다. 서비스 메소드가 자동으로 도구가 되는 일은 없습니다. 등록한 도구는 그 대화를 활성화한 사이트(방문자 AI는 `kasl.ai.visitor-assistant.enabled`, 관리자 챗봇은 `kasl.ai.admin-assistant.enabled`)에서 바로 사용되고, 도구마다 활성화하는 설정은 없습니다.

**먼저 도구가 필요한지 확인합니다.** 공개 글은 콘텐츠 종류에 `.publicContentWithSearch()`를 붙이면 방문자 AI가 이미 찾습니다([README.md](README.md) "공개 범위와 공개 검색"). 도구는 콘텐츠 종류가 아닌 자료(운영 시간, 예약할 수 있는 자리 등)나 관리자의 일에만 만듭니다.

샘플은 `examples/demo-site/backend/…/clubroom`의 `ClubRoomFeature.clubRoomGuideTool`입니다. 이용 안내만 답하고 출입 번호는 답하지 않으며, `ClubRoomTest`가 그것을 확인합니다. 아래는 조회 도구와 변경 도구를 모두 보인 예입니다.

```java
/** 방문자 AI: 공개된 운영 시간을 답한다. */
@Bean
AiTool openingHoursTool(OpeningHoursService hours) {
    return AiTools.read("opening_hours", AiToolAudience.VISITOR,
            "시설의 요일별 운영 시간을 돌려준다. 언제 여는지 묻는 질문에 쓴다.", """
                    {"type":"object","properties":{},"additionalProperties":false}""",
            "site.opening-hours.tool.read", AiTaskPermission.anyAdmin(),
            (context, arguments) -> hours.publishedAsText(context.locale()));
}

/** 관리자 챗봇: 휴관일을 더한다. 관리자가 [실행]을 누른 뒤에 실행된다. */
@Bean
AiTool addClosedDayTool(OpeningHoursService hours) {
    return AiTools.write("add_closed_day", "휴관일 하루를 더한다. 실행하려면 관리자의 확인이 필요하다.", """
            {"type":"object","properties":{"date":{"type":"string","description":"날짜(yyyy-MM-dd)"}},
             "required":["date"],"additionalProperties":false}""",
            "site.opening-hours.tool.add-closed-day",
            AiTaskPermission.of("opening-hours", PermissionAction.UPDATE),
            (context, arguments) -> new AiToolSummary("site.opening-hours.tool.add-closed-day.summary",
                    List.of(date(arguments).toString())),
            (context, arguments) -> {
                hours.addClosedDay(context.requireAdmin(), date(arguments));
                return "휴관일을 더했습니다.";
            });
}

private static LocalDate date(Map<String, Object> arguments) {
    try {
        return LocalDate.parse(String.valueOf(arguments.get("date")));
    } catch (DateTimeParseException e) {
        throw new AiToolException("날짜는 2027-01-15처럼 적어야 합니다.");
    }
}
```

```properties
# messages/site/opening-hours.properties
site.opening-hours.tool.read=운영 시간 보기
site.opening-hours.tool.add-closed-day=휴관일 더하기
site.opening-hours.tool.add-closed-day.summary={0}을(를) 휴관일로 더합니다.
```

| 정하는 것 | 규칙 |
| --- | --- |
| 이름 | 소문자로 시작하고 소문자, 숫자, 밑줄만 사용합니다(64자까지). 코어의 도구 `usage_summary`, `translation_status`, `create_translation_draft`, `search_public_content`와 겹치지 않게 합니다 |
| 대화(`AiToolAudience`) | `ADMIN`은 관리자 챗봇, `VISITOR`는 방문자 AI. 둘 다 사용하려면 이름이 다른 도구 둘을 만듭니다 |
| 조회와 변경(`AiToolRisk`) | `AiTools.read`는 바로 실행합니다. `AiTools.write`는 관리자 챗봇에만 사용하고, 실행할 내용을 카드로 표시한 뒤 관리자가 [실행]을 눌러야 실행합니다 |
| 설명 | 모델이 언제 호출할지 정하는 글입니다. 무엇을 돌려주는지와 어떤 질문에 사용하는지를 작성합니다 |
| 입력 스키마 | JSON 객체 스키마. 맞지 않는 인자로는 실행되지 않습니다. 그래도 날짜의 형식이나 글이 있는지처럼 스키마로 다 적지 못한 것은 도구가 확인합니다. 정수는 `((Number) 값).longValue()`로 읽습니다 |
| 표시 이름 | 메시지 키. 챗봇 화면에 호출한 도구의 이름으로 표시됩니다 |
| 결과 | 글로 돌려줍니다. 6,000자가 넘으면 잘리므로 필요한 것만 추립니다 |

지켜야 할 것:

- **결과는 외부 AI 업체로 전송됩니다.** 이름, 연락처, 신청 내용 같은 개인정보와 비밀 값을 돌려주지 않습니다. 전화번호·이메일처럼 모양이 정해진 것은 코어가 가리지만 이름이나 본문의 내용은 가리지 못합니다. 개인정보 처리 메뉴의 자료를 돌려주는 도구는 만들지 않습니다. 도구에는 그 메뉴의 열람 기록이 남지 않습니다.
- **방문자 도구는 공개 API와 같은 서비스 메소드를 호출합니다.** 임시·예약·숨김·휴지통 글과 회원만 열람하는 글을 돌려주지 않습니다. 방문자 도구에서는 `context.admin()`이 `null`이고 권한 인자는 사용되지 않습니다(`AiTaskPermission.anyAdmin()`을 지정합니다).
- **관리자 도구의 권한은 그 일을 하는 화면과 같은 메뉴와 동작으로 지정합니다**(`AiTaskPermission.of(메뉴, 동작)`). 코어는 권한이 있는 관리자에게만 도구를 제공하고 변경은 실행 직전에 다시 확인합니다. 글마다 권한이 다르면 서비스가 `context.requireAdmin()`으로 확인합니다. `anyAdmin()`은 로그인한 관리자 모두에게 보여도 되는 자료에만 사용합니다.
- **도구로 만들지 않는 것**: 재인증을 받는 일(`@RequiresReauth`), 계정과 권한의 변경, 영구 삭제, 보안 설정.
- **변경 도구의 카드에는 무엇이 변경되는지를 표시합니다.** 관리자는 카드만 확인하고 실행을 정합니다. 번호 대신 제목과 이름을 넣고, 대상이 없으면 카드를 만들 때 `AiToolException`을 던집니다(카드가 뜨지 않습니다).
- **감사 기록**: 관리자 도구를 호출한 것, 카드를 표시한 것, 실행·거절·실패한 것은 코어가 도구 이름과 함께 남깁니다. 인자와 변경된 내용은 남기지 않으므로 변경한 서비스가 평소처럼 `auditLog.record`로 남깁니다. 그 기록에는 AI 챗봇을 거쳤다는 표시가 자동으로 붙습니다. 방문자 도구를 호출한 것은 감사 로그에 남지 않습니다.
- **`AiToolException`의 메시지는 모델에게 그대로 전해집니다.** SQL, 파일 경로, 사람 이름을 포함하지 않습니다. 그 밖의 예외는 로그에만 자세히 남고 모델에게는 실패했다고만 전합니다.

틀렸을 때 드러나는 모습:

| 틀린 것 | 드러나는 곳 |
| --- | --- |
| 이름의 모양이 틀림, 이름이 겹침, 입력 스키마가 JSON 스키마가 아님, 방문자 도구를 변경 도구로 만듦, `AiTaskPermission.editing()`을 씀 | 앱이 시작하지 않고 도구 이름을 알립니다 |
| 도구나 AI 작업(`AiTask`)의 표시 이름 키가 한국어 문구 파일에 없음 | 앱이 시작하지 않고 도구 이름과 없는 키를 알립니다 |
| 도구나 AI 작업의 메뉴 키나 동작을 등록한 `AdminMenu`와 다르게 적음 | 앱이 시작하지 않고 가까운 메뉴 키나 그 메뉴에 있는 동작을 알립니다 |
| 비공개 자료나 개인정보를 돌려줌 | **앱이 차단하지 못합니다.** 아래처럼 테스트로 확인합니다 |

```java
@Test
@DisplayName("방문자 도구는 공개한 운영 시간만 답한다")
void openingHoursTool_unpublishedHours_areNotReturned() {
    // Given: 공개한 운영 시간과 공개하지 않은 운영 시간을 만든다

    // When
    String answer = openingHoursTool.execute(new AiToolContext(null, Locale.KOREAN, "test"), Map.of());

    // Then
    assertThat(answer).contains("월요일 09:00")
            .doesNotContain("공개 전");
}
```

화면에서는 개발용 공급자 `fake`로 확인합니다. 질문에 `/tool opening_hours {}`처럼 도구 이름과 인자를 입력하면 그 도구를 호출하고 결과를 답변에 붙입니다. 실제 모델이 설명을 읽고 도구를 알맞게 호출하는지는 `fake`로 알 수 없습니다.

## 법적 보류와 사이트의 자동 삭제 작업

최고관리자는 관리자 화면 "법적 보류"에서 대상을 정해 자동 삭제에서 잠시 제외할 수 있습니다. 자동 삭제에서 빠지는 것은 근거가 "기타"인 보류가 걸린 것뿐입니다: 영장·법원 명령이나 법령상 보존 의무의 보류는 걸 때 그 시점 내용을 사본으로 두고, 원본은 기간대로 삭제합니다. 아래의 묻는 메소드가 이 구분을 대신 합니다. 휴지통을 사용하는 글, `ContentPurges.hold`를 묻는 삭제, 폼 제출, 회원, 댓글, 거래 기록, 개인정보 기록(정보주체 요구, 유출 사고, 제공), 신고 기록, 기관 요청 기록은 KASL이 지킵니다. 침해사고 기록은 보류의 대상으로 정할 수 없고, 연결한 유출 사고의 기록이 남아 있는 동안 함께 남습니다.

기한이 지난 **행을 삭제하기만** 하면 예약 작업을 만들지 않고 `RetentionSchedule`로 선언합니다(바로 아래). 익명화하거나, 파일을 함께 삭제하거나, 다른 곳에 옮겨 보관하는 작업만 직접 만듭니다.

### 기한이 지난 행 삭제하기 (`RetentionSchedule`)

```java
@Bean
RetentionSchedule counselExpiry(@Qualifier("counselRetentionHoldType") RetentionHoldType counsel) {
    return RetentionSchedule.of("counsel-expiry", "site.counsel", "closed_at") // 이름, 테이블, 기준 시각 열
            .keepFor(Period.ofYears(1), "site.counsel.policy.retention-reason")
            .heldBy(counsel)
            .onlyWhere("status = 'CLOSED'")              // 선택: 삭제할 행의 조건
            .memberColumn("member_id", "created_at");    // 회원이 작성한 행이면: 회원, 작성 시각
}

@Bean
PersonalDataProcessing counselProcessing(RetentionSchedule counselExpiry) {
    return PersonalDataProcessing.of(…)
            .withTables("site.counsel")
            .withRetention(counselExpiry);
}
```

```properties
site.counsel.policy.retention=상담이 끝난 날부터 {0}
site.counsel.policy.retention-reason=같은 문제로 다시 상담할 때 앞선 상담을 확인하기 위해
```

코어가 매시 한 번 기한이 지난 행을 삭제하고, 보류된 것을 제외하고, 백업에서 복원한 뒤 며칠은 쉬고, 감사 로그에 선언의 이름과 건수를 남깁니다. 처리방침에는 `상담이 끝난 날부터 1년 (보관 이유: …)`이 들어갑니다.

기간은 성격에 따라 하나를 선택합니다. 계산하는 방향이 반대이므로 바꾸어 사용하면 법을 어깁니다.

| 선택하는 것 | 언제 | 삭제하는 시각 |
| --- | --- | --- |
| `keepFor(기간, 이유 키)` | 이 기간까지만 보관합니다(상한). 필요 없어진 개인정보는 지체 없이 파기해야 합니다(「개인정보 보호법」 제21조 ①) | 기한보다 최대 1시간 이릅니다. 기한을 넘기지 않습니다 |
| `keepFor(설정 키, 이유 키)` | 위와 같고, 관리자가 사이트 설정에서 일수를 정합니다. 설정은 최고관리자만, 사유를 입력해야 변경할 수 있고, 1 이상만 받아야 합니다(`requiresReason()`, `range(1, …)`, 0을 거부하는 `validator`) | 위와 같습니다 |
| `keepAtLeast(기간, 이유 키)` | 법령이 정한 기간 동안 반드시 보존합니다(최소). 이유 문구에 법령과 조문을 적습니다 | 기간의 마지막 날이 끝난 뒤(한국 시간 0시 이후)입니다. 하루도 일찍 삭제하지 않습니다 |

- 보류 대상이 아닌 테이블(`RetentionTables.notHeld`)이면 `heldBy` 대신 `notHeld("이유")`를 사용합니다. 테이블의 선언과 다르면 앱이 시작하지 않습니다.
- 회원이 작성한 행에 `memberColumn`을 지정하지 않으면 **회원에게 걸린 보류를 확인하지 못하고 삭제합니다.** KASL이 찾아내지 못하므로 직접 확인합니다.
- 딸린 테이블(예: `site.counsel_reply`)은 외래 키의 `ON DELETE CASCADE`로 함께 삭제되게 합니다. 딸린 테이블만 따로 삭제하면 `holdTargetColumn("counsel_id")`로 보류의 대상 번호가 들어 있는 열을 지정합니다.
- 파일을 붙인 행에는 사용하지 않습니다. 행만 삭제되고 파일이 남습니다. `StoredFiles.unlinkAll`을 호출하는 작업을 직접 만듭니다.
- 테이블에 `bigint` 형식의 `id` 열이 있어야 하고, 시각의 열은 `timestamptz`여야 합니다. 기준 시각이 비어 있는 행은 삭제하지 않습니다.
- 앱이 시작할 때 열, 조건의 SQL, 문구, 설정, 처리방침의 연결을 확인하고, 맞지 않으면 시작하지 않고 고칠 곳을 알립니다.
- 보관 기간을 변경해도 이미 시행한 처리방침의 본문은 그대로입니다. "갱신 필요"가 표시되므로 관리자가 새 버전을 시행합니다.

### 예약 작업을 직접 만들 때

개인정보나 글을 기한으로 처리하는 작업을 직접 만들면 다음을 합니다.

1. 삭제하는 코드를 `RetentionHolds.autoDelete(held -> …)`에 넘깁니다. 보류된 대상은 이 안의 `held`로만 알 수 있습니다: 삭제할 목록에서 `held.heldIds("<종류>")`의 id를 제외하고, 회원이 작성한 것이면 `held.memberScopes()`(회원, 기간)에 드는 것도 제외합니다. 삭제한 수를 돌려주고, 건너뛴 건수를 로그에 남깁니다. 백업에서 복원하면 백업 뒤에 등록한 보류가 사라지므로, 앱이 다시 열린 날과 그 뒤 3일 동안은 코어가 넘긴 코드를 호출하지 않고 0을 돌려줍니다. 최고관리자가 보류를 다시 등록할 시간이고, 밀린 것은 그 뒤의 실행이 삭제합니다. 따로 할 일은 없습니다. 본인이 요구한 삭제와 관리자의 삭제는 늦어지면 안 되므로 여기에 추가하지 않습니다.
2. 그 종류를 대상 찾기, 사본을 내주는 쪽과 함께 `RetentionHoldType.of("<종류>", "<표시 이름의 메시지 키>", 재인증, 찾기, 사본)` 빈으로 등록합니다. 재인증(`HoldTargetReauth`)에는 그 기록을 원래 표시하는 관리자 화면이 재인증을 받으면(`@RequiresReauth`) `REQUIRED`, 받지 않으면 `NOT_REQUIRED`를 넘깁니다. 감사 로그의 대상 찾기처럼 재인증 없이 여는 화면도 `REQUIRED`인 종류는 재인증한 관리자에게만 찾아 줍니다. 사본을 내주는 쪽(`HoldSnapshotSource`)은 영장·법원 명령이나 법령상 보존 의무의 보류를 등록하는 순간 대상의 지금 저장된 내용(항목과 첨부 파일)을 돌려주고, 회원이 작성하는 종류면 `MemberAuthored.by(회원과 기간으로 찾기)`, 아니면 `MemberAuthored.none("이유")`를 정합니다. 계약 테스트는 kasl-test의 `HoldSnapshotContractTest`를 상속하고 `targetType()`이 그 종류 이름을 돌려줍니다. 하위 클래스가 없는 종류가 있으면 시작 계약 테스트 `KaslStartupTest`가 그 종류 이름과 함께 실패합니다. 등록하지 않은 종류에는 보류를 걸 수 없습니다(받기만 하고 지키지 못하는 보류를 만들지 않습니다). 대상 하나를 둘로 나누는 기능이 있으면 나누는 트랜잭션에서 `RetentionHolds.carryOver("<종류>", 원래 id, 새 id)`로 보류를 이어 걸고, 종류에는 `.lockedBy(id -> 나눌 때와 같은 행을 잠그기)`를 붙입니다. 찾기는 필수 인자라 누락하면 컴파일되지 않습니다. 최고관리자가 보류 등록 화면에서 제목·이름·이메일 같은 말로 찾아 선택합니다(번호를 직접 입력하는 입력란은 없습니다).
3. 찾기(`RetentionHoldTargetSearch`)는 SQL 한 줄이면 `RetentionHoldTargetSearch.sql(jdbcClient, SQL)`로 만듭니다(종류의 이름은 종류가 정하므로 다시 작성하지 않습니다). 더 복잡하면 기능의 internal 패키지에 구현 클래스를 둡니다(`search`와 `find`). SQL은 `id`, `label`(대상을 알아볼 이름·제목), `date`(작성일. 날짜나 시각, 없는 종류면 `CAST(NULL AS date)`)를 반드시 읽습니다. 있으면 `author`(작성자), `status`(상태 이름의 메시지 키), `email`(가려서 표시합니다), `detail`(그 밖에 선택하는 데 필요한 글)도 읽습니다. 읽지 않은 열은 화면의 표에도 없습니다. 매개변수는 `:pattern`(`ILIKE :pattern ESCAPE '\'`), `:exact`(검색어 그대로), `:id`(숫자로 찾을 때의 번호, 반드시 `id = :id`로 작성합니다)입니다. 정렬(최근 날짜, 같으면 큰 번호부터)과 페이지, 전체 건수는 코어가 붙이므로 `ORDER BY`와 `LIMIT`은 작성하지 않습니다. 필수 열이 없거나 모르는 이름의 열이 있거나 SQL이 실행되지 않으면 앱이 시작하지 않고 그 이름을 알립니다. SQL은 기능의 저장소 클래스에 둡니다. 결과를 확인하는 것은 코어가 페이지마다 개인정보 열람으로 기록합니다. 콘텐츠 종류(`ContentType`)는 코어가 제목으로 찾으므로 필요 없습니다. 샘플은 데모 `memberpost/MemberPostFeature`(`memberPostRetentionType`)와 `MemberPostRepository.HOLD_SEARCH_SQL`입니다.

```java
@Transactional
public int purgeExpired() {
    Instant limit = clock.instant()
            .minus(RETENTION);
    // 쉬는 동안에는 부르지 않는다. 지우는 SQL은 held로 받은 번호를 뺀다
    return holds.autoDelete(held -> counsels.deleteBefore(limit, held.heldIds("counsel")));
}
```

```java
@Bean
RetentionHoldType counselRetentionHoldType(JdbcClient jdbcClient, CounselRepository counsels) {
    return RetentionHoldType.of("counsel", "site.counsel.name", HoldTargetReauth.NOT_REQUIRED,
            RetentionHoldTargetSearch.sql(jdbcClient, CounselRepository.HOLD_SEARCH_SQL),
            new CounselHoldSnapshots(counsels)); // HoldSnapshotSource: snapshot(id)와 memberAuthored()
}
```

샘플은 데모 `memberpost/MemberPostHoldSnapshots`입니다(제목, 본문, 행 그대로와 글의 이미지, `MemberAuthored.by`). 사본에는 로그인에 사용하는 인증 정보(비밀번호 해시, 토큰 등)를 포함하지 않습니다.

### 관리자의 직접 삭제

근거가 "기타"인 보류가 대상을 덮으면(직접 걸렸거나, 작성한 회원에 걸려 작성일을 덮으면) 이유를 받아 감사에 남긴 뒤 삭제합니다. 영장·법원 명령이나 법령상 보존 의무의 보류는 관리자의 삭제를 차단하지 않습니다: 걸 때 뜬 사본이 보존 스키마에 남고 보류 상세에서 찾습니다. 휴지통을 사용하는 글은 코어가 담당합니다(목록의 `purgeCheck`). 휴지통 없이 관리자가 바로 삭제하는 기능은 두 가지를 합니다.

1. 화면이 누르기 전에 알 수 있게 `RetentionHolds.adminDeletionCheck("<종류>", id, 쓴 회원 id, 쓴 시각)`(관리자가 작성한 것이면 `adminDeletionCheck("<종류>", id)`)(`FREE`, `REASON_REQUIRED`)를 응답에 추가합니다. `REASON_REQUIRED`면 이유를 받습니다.
2. 삭제하기 전에 `RetentionHolds.confirmAdminDeletion("<종류>", id, 쓴 회원 id, 쓴 시각, 이유)`을 호출합니다. "기타"인데 이유가 없으면 400을 던지고, 통과하면 보류마다 감사 `retention.hold.admin-delete`를 남깁니다.

`ContentPurgeGuard`를 직접 만든 사이트는 새 기본 메서드 `adminPurgeCheck`·`confirmAdminPurge`(기본은 차단하지 않음)를 필요할 때만 덮어씁니다.

### 보류 중의 신고 삭제

신고 처리의 삭제는 영장·법원 명령이나 법령상 보존 의무의 보류가 걸린 글에도 평소대로 삭제합니다: 보류를 걸 때 뜬 사본이 보류 상세의 "보관한 사본"에 남습니다. 기능이 할 일은 `ReportTarget.fileOwner(id)`(글의 파일이 연결된 소유자, 기본 `Owner.of(type(), id)`)를 맞게 두는 것입니다. 불법촬영물등으로 삭제한 글이면 신고 모듈이 이 소유자로 같은 파일을 찾아 격리하고 사본에 열람 제한을 표시합니다. 파일을 다른 소유자 이름으로 연결하는 기능은 이 메소드를 재정의합니다.

### 보류 중의 본인 수정·삭제

본인의 수정·삭제·탈퇴는 **보류를 확인하지 않고 평소대로 처리합니다**. 영장·법원 명령이나 법령상 보존 의무의 보류는 등록하는 순간 대상의 그때 내용을 사본으로 떠 두므로(위 "법적 보류와 사이트의 자동 삭제 작업"의 `HoldSnapshotSource`), 본인이 수정하거나 삭제해도 사본은 그대로입니다. 근거가 "기타"인 보류는 사본을 뜨지 않고 본인의 삭제를 어떤 경로에서도 차단하지 않습니다(법적 근거 없이 본인이 삭제한 정보를 남기지 않습니다). 본인의 응답·화면이 보류가 있든 없든 같으므로 보류가 드러나지 않습니다. 회원이 자기 글을 수정하고 삭제할 수 있는 기능은 두 가지를 합니다.

1. 본인이 삭제하는 곳(직접 삭제, 다시 적용, `MemberContentHandler.detach`의 `DELETE`)은 신고 처리 중의 삭제만 묻습니다: `ReportLookup.holdDeletion(종류, id, AUTHOR)` 뒤에 휴지통 없이 삭제하는 기능은 `ContentPurges.hold(owner, ContentPurgeCause.AUTHOR)`로 묻고(이유가 `AUTHOR`라 법적 보류는 붙잡지 않습니다. 관리자의 삭제는 `ADMIN`, 기간이 지나 삭제하는 예약 작업은 `SYSTEM`, 다시 적용 기록이 다시 삭제하는 것은 `REPLAY`입니다. `SYSTEM`만 복원한 뒤 며칠을 쉽니다), 참이면 내용을 잠가 두었다가 `HeldPurgeHandler.finishPurge`로 마무리합니다. 법적 보류에 따로 묻지 않습니다(샘플 `examples/demo-site`의 `memberpost/MemberPostService`).
2. 회원 보류가 그 회원이 작성한 것을 함께 뜨도록 종류의 사본(`HoldSnapshotSource.memberAuthored()`)에 `MemberAuthored.by(…)`를 지정합니다. 사본에는 수정한 표시처럼 행에 있는 값을 모두 포함합니다(샘플은 행 그대로를 `to_jsonb`로 저장합니다).

본인 삭제의 완료 문구는 보류가 있든 없든 하나로 사용합니다: "삭제했습니다. 법령에 따라 보존해야 하는 정보는 분리 보관 뒤 파기합니다." 수정하기 전 내용은 따로 남기지 않습니다(수정마다 이력을 남기는 것은 과한 보관입니다). 계약 테스트 `HoldSnapshotContractTest`의 `editTarget`·`deleteTarget`에 본인의 실제 수정·삭제 API를 지정하면 "고치거나 지워도 사본은 처음 내용 그대로"를 확인합니다(샘플 `MemberPostHoldSnapshotContractTest`).

### 테이블의 보관 성격

스키마 변경 파일로 만든 **테이블마다** `RetentionTables` 빈으로 보관 성격을 밝힙니다. 앱이 시작할 때(웹 앱 모드) DB의 `site`·`kasl`·`kasl_audit` 스키마의 테이블과 선언을 맞춰 보고, 선언 없는 테이블, 선언했지만 없는 테이블(이름이 틀렸습니다), 두 번 선언한 테이블, 빈으로 등록하지 않은 보류 종류를 가리킨 선언이 있으면 시작하지 않습니다. 배포를 되돌려 앱보다 새 버전의 스키마에서 시작할 때만 예외입니다: 새 버전의 스키마 변경이 적용된 스키마에 있는 선언 없는 테이블은 시작을 중단하지 않고, 로그와 운영 알림 이메일로 테이블 이름과 해야 할 일을 알립니다(그 앱은 그 테이블의 보관 기간과 보류를 처리하지 않습니다). 사이트의 시작 계약 테스트(`SiteStartupTest`)도 같은 것을 확인합니다. 콘텐츠 종류가 아닌 자기 테이블을 만들어 기한·본인 삭제를 하면서 보류를 누락하는 일을 테이블을 만드는 자리에서 차단합니다.

| 선언 | 언제 |
| --- | --- |
| (선언하지 않음) | 콘텐츠 종류(`ContentType`)의 엔티티 테이블. 자동으로 선언됩니다 |
| `RetentionTables.contentOf(콘텐츠 종류, "site.<테이블>", …)` | 콘텐츠 종류에 딸린 테이블(항목, 연결 표). 글의 영구 삭제와 함께 삭제되고 코어가 그 전에 보류를 묻습니다 |
| `RetentionTables.heldBy(보류 종류 빈, "site.<테이블>", …)` | 행을 기한·본인 삭제·탈퇴로 삭제하는 개인정보·글. 삭제하기 전에 그 종류로 보류를 묻습니다(위 "법적 보류와 사이트의 자동 삭제 작업"). 이 테이블은 처리방침에 기재할 처리 내용도 `PersonalDataProcessing`으로 선언해야 앱이 시작합니다([README.md](README.md) "처리방침에 처리 내용 선언하기") |
| (`TradeRecordSource.tables()`에 적음) | 주문·결제처럼 법이 보존하게 한 거래 기록. 따로 선언하지 않습니다. [물건이나 유료 서비스를 판매하는 사이트](../site-guide/selling.md)의 "거래 기록 연결" |
| `RetentionTables.notHeld("이유", "site.<테이블>", …)` | 보류할 개인정보·글이 없거나(설정, 코드값, 집계), 잃어도 되는 일회성 데이터(세션, 일회용 토큰, 횟수 제한). 이유는 비울 수 없습니다. 길이 제한이 없거나 200자를 넘는 문자 열이 있으면 시작 로그에 경고가 남습니다(아래) |

```java
@Bean
RetentionTables counselTables(@Qualifier("counselRetentionHoldType") RetentionHoldType counsel) {
    return RetentionTables.heldBy(counsel, "site.counsel", "site.counsel_reply");
}

@Bean
RetentionTables serviceTimeTables() {
    return RetentionTables.notHeld("예배 시간 설정 값만 있다. 개인정보와 글이 없다", "site.service_time");
}
```

테이블 이름은 스키마를 붙여 소문자로 작성합니다. 보류 종류는 빈으로 등록한 객체를 넘깁니다(이름을 다시 작성하지 않습니다). 테스트 앱이 테스트 전용 테이블을 만들면 그 테스트 앱도 `notHeld("테스트용 테이블", …)`로 선언합니다(`kasl-test`는 한 JVM의 테스트 앱이 한 DB를 함께 사용하므로 시작 검사를 비활성화하고 `SiteStartupTest`와 `KaslRetentionTables.findProblems`로 따로 확인합니다). 운영에서는 `kasl.retention.table-check=false`로 비활성화할 수 없습니다.

`notHeld`로 선언한 `site` 스키마의 테이블에 긴 글을 저장할 수 있는 열이 있으면, 개인정보나 사람이 작성한 글이 보류와 처리방침에서 모두 빠질 수 있으므로 시작 로그에 경고합니다. 그런 글을 저장하면 `heldBy`로 변경하고, 아니면 열마다 이유를 적습니다.

```java
RetentionTables.notHeld("지점의 안내 정보만 있다", "site.branch")
        .withTextColumns("directions: 관리자가 작성하는 찾아오는 길. 개인정보가 없다");
```

길이를 200자 이하로 제한하거나 정해진 값만 받는 `CHECK` 제약이 있는 열은 알리지 않습니다. 새 사이트는 테스트에서 `KaslRetentionTables.findTextColumnWarnings(context)`가 비어 있는지 확인하면 누락하지 않습니다.


## 자주 틀리는 점

| 틀리는 것 | 결과와 맞는 것 |
| --- | --- |
| AI를 활성화하고 `kasl.ai.transfer`의 국가·보유 기간·학습 사용을 작성하지 않음 | 운영 환경에서 앱이 시작하지 않습니다(빈 설정 이름이 오류에 표시됩니다). 개발 환경은 경고만 남깁니다 |
| 의존성만 추가하고 `site.conf`의 `MODULES`에 작성하지 않음 | `./kasl ops check site-conf`가 실패합니다. 그대로 올리면 운영에서 앱에 그 모듈의 비밀 값(회원의 페퍼, AI의 API 키)이 연결되지 않습니다 |
| 의존성만 추가하고 `site.ts`의 `modules`에 추가하지 않음(또는 그 반대) | `checkKaslModules`가 빌드를 중지합니다. 둘을 함께 변경합니다 |
| 모듈을 추가한 뒤 변경된 API 타입을 커밋하지 않음 | `./kasl build`가 `site-api.ts`를 다시 만들고 알립니다. 커밋하지 않으면 CI의 `check all`이 실패합니다 |
| 모듈을 추가하고 잠금 파일을 `./gradlew build --write-locks`로 갱신하려 함 | 빌드가 중간에 실패하면 잠금 파일이 그대로입니다. `./kasl update dependency-locks backend`(`./gradlew backend:dependencies --write-locks`)를 사용합니다 |
| 회원·댓글 모듈을 추가하고 `site.ts`에 `moderation()`을 추가하지 않음 | `checkKaslModules`가 "kasl-member나 kasl-comment가 kasl-moderation 모듈을 데려오는데…"로 중단됩니다. 관리자 화면에 신고 처리 메뉴가 없게 됩니다 |
| 공개 화면이 `@isaacwell/kasl/board/admin` 같은 관리자 진입점을 가져옴 | 공개 번들에 관리자 코드가 섞여 빌드가 실패합니다. 공개 화면은 `/board`·`/member`·`/ai`, 관리자 화면은 `/board/admin`·`/member/admin`·`/ai/admin` |
| 방문 분석이나 광고 도구의 스크립트를 붙이고(`kasl.security.csp.script-src`에 출처를 더함) 처리방침을 그대로 둠 | 처리방침 초안은 "정보주체를 추적하거나 광고에 이용하는 쿠키를 사용하지 않습니다"라고 적으므로 사실과 달라집니다. 관리자 화면 "개인정보 처리방침"에서 "개인정보 자동 수집 장치" 항목의 이 문장(만 14세 미만 가입을 활성화했으면 아동용 안내도)을 실제에 맞게 수정하고, 그 도구가 방문자의 행태정보를 모으면 수집·이용과 거부 방법을 추가합니다(개인정보 보호법 제30조 제1항 제7호). 초안은 사이트가 붙인 스크립트를 알지 못합니다. `kasl.analytics.cloudflare-web-analytics`로 활성화하는 Cloudflare Web Analytics는 쿠키를 사용하지 않고 초안에 자동으로 기재됩니다 |
| 회원 업로드를 활성화했는데 media 도메인이 본 사이트와 같은 등록 도메인 | 앱이 시작하지 않습니다 |
| 스키마 변경 파일로 테이블을 추가하고 `RetentionTables` 빈으로 선언하지 않음 | 앱이 "보관 성격을 선언하지 않은 테이블이 있다"로 시작하지 않습니다. 위 "테이블의 보관 성격" |
| `heldBy`로 선언한 테이블의 처리 내용을 `PersonalDataProcessing`으로 선언하지 않음 | 앱이 테이블 이름을 알리고 시작하지 않습니다. [README.md](README.md) "처리방침에 처리 내용 선언하기" |
| `@RequiresPermission(menu = …)`의 메뉴 키를 등록한 `AdminMenu`와 다르게 적음 | 앱이 시작하지 않습니다(가까운 등록된 키를 알립니다). 수정하지 않으면 그 API는 최고관리자만 호출할 수 있었습니다 |
