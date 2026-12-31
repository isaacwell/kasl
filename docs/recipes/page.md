# 단일 페이지형 기능

레코드 하나를 수정하는 기능입니다(인사말, 비전, 오시는 길). 샘플은 백엔드 `examples/demo-site/backend/src/main/java/org/example/demo/examplepage`, 프론트 `examples/demo-site/frontend/src/features/example-page`입니다.

관리자가 수정할 내용이 없는 페이지(코드에 포함된 고정 내용)는 이 유형이 아니라 고정 페이지입니다([public-screen.md](public-screen.md) "고정 페이지").

| 항목 | 내용 |
| --- | --- |
| 스키마 | 공통 열 + `locale text NOT NULL UNIQUE` + 기능의 필드 + (본문이 있으면) `body`, `html_sanitizer_version`. **언어마다 행이 하나**입니다 |
| 엔티티 | `extends BaseEntity`. 공개 상태와 휴지통이 없습니다 |
| 공개 상태 | 없습니다. **저장하면 바로 공개입니다.** 저장할 때 본문을 붙이기 전에 `files.setOwnerVisibility(owner, OwnerVisibility.PUBLIC)`을 호출합니다. 그래서 설명 요청 상태의 이미지가 포함된 본문은 저장되지 않습니다(409). 편집 화면은 `BodyField`의 `imageDescriptionStates`로 그 선택지를 제외합니다 |
| 등록 | 메뉴의 동작은 `VIEW`, `UPDATE`만. `ContentType.of(…).publicContent().withHtmlColumns("body")`(공개 범위는 반드시 선택합니다) |
| 처음 저장 | 그 언어판의 행이 없으면 저장할 때 만듭니다. 스키마 변경 파일에서 미리 추가하지 않습니다. 배포한 직후부터 페이지가 열려야 하면 아래 "처음 내용 등록하기"를 사용합니다 |

## API (계약 테스트가 전제하는 모양)

| 메소드와 주소 | 권한 | 내용 |
| --- | --- | --- |
| `GET /api/public/<기능>?locale` | 누구나 | 그 언어판. 아직 저장한 적이 없으면 404 |
| `GET /api/admin/<기능>?locale` | `VIEW` | 편집 화면에 채울 값. 저장한 적이 없으면 빈 값과 `version: null` |
| `PUT /api/admin/<기능>` | `UPDATE` | 저장. 요청에 `locale`과 `version`(처음 저장이면 `null`). 이미 있는데 `version` 없이 보내면 409 |

주소에 id가 없습니다. 한 사이트에 이런 페이지가 여럿이면 페이지마다 기능을 만들지 말고 한 테이블에 `slug`를 두는 게시물형이나 기본 게시판을 검토합니다.

## 처음 내용 등록하기

아직 저장한 적이 없는 페이지는 404입니다. 메뉴에 있는 안내 페이지를 배포한 직후부터 열리게 하려면 기능 패키지에 `InitialContent` 빈을 하나 둡니다. 코어가 앱을 시작할 때 **저장한 적이 없는 언어판에만** 저장합니다.

```java
@Component
class GuideInitialContent implements InitialContent {

    private final GuideRepository repository;

    GuideInitialContent(GuideRepository repository) {
        this.repository = repository;
    }

    @Override
    public String type() {
        return GuideFeature.TYPE;
    }

    @Override
    public List<Page> pages() {
        return List.of(new Page(Locale.KOREAN, "이용 안내", "<h2>이용 시간</h2><p>내용을 준비하고 있습니다.</p>"));
    }

    @Override
    public boolean exists(Locale locale) {
        return repository.findByLocale(locale.toLanguageTag()).isPresent();
    }

    @Override
    public long create(Page page, SavedBody body) {
        Guide guide = new Guide(page.locale(), page.title());
        guide.changeBody(body.html(), body.sanitizerVersion());
        return Objects.requireNonNull(repository.save(guide).getId());
    }
}
```

- **이미 저장한 내용은 변경하지 않습니다.** 코드의 처음 내용을 나중에 수정해도 이미 저장된 사이트에는 반영되지 않습니다. 그때는 관리자 화면에서 수정합니다.
- 저장하면 **바로 공개됩니다.** 주소, 연락처, 대표자 이름처럼 확정되지 않은 사실은 넣지 않습니다. 관리자가 공개 전에 확인해야 하면 공개 준비 단계(`LaunchStepProvider`)를 함께 둡니다.
- 본문은 관리자가 저장할 때와 같은 규칙으로 정화합니다. `create`는 `page.html()`이 아니라 `body.html()`을 저장합니다. 이미지는 넣을 수 없고, 저장할 수 없는 본문이면 앱이 시작하지 않습니다(통합 테스트에서 먼저 드러납니다).
- 감사 로그는 코어가 "처음 내용 등록"으로 남깁니다. 행위자는 시스템입니다. `create`에서 따로 남기지 않습니다.
- 스키마 변경(`migrate`) 단계가 아니라 앱을 시작할 때 저장합니다. 그 단계는 테이블의 구조만 변경하는 계정으로 실행되고 사이트의 코드, 본문 정화, 감사 로그가 없습니다.
- 한 테이블에 `slug`를 둔 기능은 콘텐츠 종류가 하나라도 페이지마다 `InitialContent` 빈을 하나씩 두고 `exists`와 `create`에서 그 `slug`를 다룹니다.
- 샘플: `examples/demo-site/backend/src/test/…/examplepage/ExamplePageInitialContentTest`.

## 화면

| 화면 | 내용 | 샘플 |
| --- | --- | --- |
| 관리자 편집 | 화면 하나입니다. 언어판은 탭(`AdminTabs`)으로 선택하고 주소의 `?locale=`에 둡니다. 저장하지 않은 변경이 있으면 다른 언어판으로 가기 전에 묻습니다. 처음 저장하는 언어판은 `version: null`을 그대로 보냅니다 | `admin/ExamplePageAdminEditPage.tsx` |
| 공개 | 라우트의 제목은 `dataTitle`로 관리자가 정한 제목에서 만듭니다. 그 언어판을 아직 저장하지 않았으면 404 화면입니다 | `ExamplePagePage.tsx`, `index.ts` |

만드는 법은 [admin-screen.md](admin-screen.md)와 [public-screen.md](public-screen.md).

## 테스트

`SinglePageContractTest`를 상속하고 `contentType()`, `adminPath()`, `publicPath()`, `pagePath()`(공개 화면의 주소), `request(sample)`, `updateAction()`을 채웁니다. 공개 화면의 첫 HTML은 `<기능>PublicPages`(`PublicPageProvider`)가 담당합니다: 그 언어판을 아직 저장하지 않았으면 404이고 sitemap에도 포함하지 않습니다.
