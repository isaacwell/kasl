# 단일 페이지형 기능

레코드 하나를 수정하는 기능입니다(인사말, 비전, 오시는 길). 샘플은 백엔드 `examples/demo-site/backend/src/main/java/org/example/demo/examplepage`, 프론트 `examples/demo-site/frontend/src/features/example-page`입니다.

관리자가 수정할 내용이 없는 페이지(코드에 포함된 고정 내용)는 이 유형이 아니라 고정 페이지입니다([public-screen.md](public-screen.md) "고정 페이지").

| 항목 | 내용 |
| --- | --- |
| 스키마 | 공통 열 + `locale text NOT NULL UNIQUE` + 기능의 필드 + (본문이 있으면) `body`, `html_sanitizer_version`. **언어마다 행이 하나**입니다 |
| 엔티티 | `extends BaseEntity`. 공개 상태와 휴지통이 없습니다 |
| 공개 상태 | 없습니다. **저장하면 바로 공개입니다.** 저장할 때 본문을 붙이기 전에 `files.setOwnerVisibility(owner, OwnerVisibility.PUBLIC)`을 호출합니다. 그래서 설명 요청 상태의 이미지가 포함된 본문은 저장되지 않습니다(409). 편집 화면은 `BodyField`의 `imageDescriptionStates`로 그 선택지를 제외합니다 |
| 등록 | 메뉴의 동작은 `VIEW`, `UPDATE`만. `ContentType.of(…).publicContent().withHtmlColumns("body")`(공개 범위는 반드시 선택합니다) |
| 처음 저장 | 그 언어판의 행이 없으면 저장할 때 만듭니다. 스키마 변경 파일에서 미리 추가하지 않습니다 |

## API (계약 테스트가 전제하는 모양)

| 메소드와 주소 | 권한 | 내용 |
| --- | --- | --- |
| `GET /api/public/<기능>?locale` | 누구나 | 그 언어판. 아직 저장한 적이 없으면 404 |
| `GET /api/admin/<기능>?locale` | `VIEW` | 편집 화면에 채울 값. 저장한 적이 없으면 빈 값과 `version: null` |
| `PUT /api/admin/<기능>` | `UPDATE` | 저장. 요청에 `locale`과 `version`(처음 저장이면 `null`). 이미 있는데 `version` 없이 보내면 409 |

주소에 id가 없습니다. 한 사이트에 이런 페이지가 여럿이면 페이지마다 기능을 만들지 말고 한 테이블에 `slug`를 두는 게시물형이나 기본 게시판을 검토합니다.

## 화면

| 화면 | 내용 | 샘플 |
| --- | --- | --- |
| 관리자 편집 | 화면 하나입니다. 언어판은 탭(`AdminTabs`)으로 선택하고 주소의 `?locale=`에 둡니다. 저장하지 않은 변경이 있으면 다른 언어판으로 가기 전에 묻습니다. 처음 저장하는 언어판은 `version: null`을 그대로 보냅니다 | `admin/ExamplePageAdminEditPage.tsx` |
| 공개 | 라우트의 제목은 `dataTitle`로 관리자가 정한 제목에서 만듭니다. 그 언어판을 아직 저장하지 않았으면 404 화면입니다 | `ExamplePagePage.tsx`, `index.ts` |

만드는 법은 [admin-screen.md](admin-screen.md)와 [public-screen.md](public-screen.md).

## 테스트

`SinglePageContractTest`를 상속하고 `contentType()`, `adminPath()`, `publicPath()`, `pagePath()`(공개 화면의 주소), `request(sample)`, `updateAction()`을 채웁니다. 공개 화면의 첫 HTML은 `<기능>PublicPages`(`PublicPageProvider`)가 담당합니다: 그 언어판을 아직 저장하지 않았으면 404이고 sitemap에도 포함하지 않습니다.
