# 정렬 목록형 기능

개수가 적고 관리자가 순서를 직접 정하는 기능입니다(배너, 교역자, 연혁, 사업 분야. 데모의 샘플은 화면에서 "사업 분야"입니다). 샘플은 백엔드 `examples/demo-site/backend/src/main/java/org/example/demo/exampleordered`, 프론트 `examples/demo-site/frontend/src/features/example-ordered`입니다.

게시물형과 다른 점만 설명합니다.

| 항목 | 내용 |
| --- | --- |
| 스키마 | 공통 열 + `sort_order integer NOT NULL` + (휴지통을 사용하면) `deleted_at`, `deleted_by`. 공개 상태의 열이 없습니다 |
| 엔티티 | `extends BaseEntity implements Trashable, Sortable` + `@SQLRestriction("deleted_at is null")` |
| 공개 상태 | 없습니다. **휴지통에 없으면 공개입니다.** 만들 때 `files.setOwnerVisibility(owner, OwnerVisibility.PUBLIC)`을 파일을 붙이기 전에 호출합니다 |
| 등록 | `ContentType.of(…).publicContent().withTitleColumn("name")`(공개 범위는 반드시 선택합니다. 제목 열이 `title`이 아닐 때 `withTitleColumn`) |
| 순서 | 새 항목은 맨 끝(`max(sort_order) + 1`). 순서 변경은 `Reorder.apply(repository.findAll(), ids)`. 목록이 지금의 항목과 맞지 않으면 400입니다 |
| 이미지 | 요청에 `ImageDescriptionRequest`(파일 id와 설명)를 받고 `images.save(admin, owner, "image", "image", 목록)`. 공개 응답은 `files.publicImages(owner, "image")`의 `PublicImage` |
| 목록 | 쪽을 나누지 않고 `sort_order, id` 순서로 전부 |

## API (계약 테스트가 전제하는 모양)

| 메소드와 주소 | 권한 | 내용 |
| --- | --- | --- |
| `GET /api/public/<기능>-items` | 누구나 | 순서대로 놓인 배열 |
| `GET /api/admin/<기능>-items`, `GET …/{id}` | `VIEW` | 목록, 한 건 |
| `POST /api/admin/<기능>-items` | `CREATE` | 등록 → 201 |
| `PUT /api/admin/<기능>-items/{id}` | `UPDATE` | 수정. 요청에 `version` |
| `PUT /api/admin/<기능>-items/order` | `UPDATE` | 순서 변경. `{ "ids": [3, 1, 2] }`(항목 전부를 한 번씩) |
| `DELETE /api/admin/<기능>-items/{id}` | `DELETE` | 휴지통으로 → 204 |

휴지통을 사용하지 않고 바로 삭제하는 기능은 권하지 않습니다. 그렇게 하려면 삭제한 것이 백업 복원 뒤에 되살아나지 않도록 다시 적용 처리기(`ReplayHandler`)를 직접 등록해야 합니다.

## 화면

| 화면 | 내용 | 샘플 |
| --- | --- | --- |
| 관리자 목록 | 목록이 곧 순서 변경 화면입니다. `ReorderList`와 `useReorderSave`로 옮기는 즉시 저장합니다(`PUT …/order`). 위로·아래로 버튼으로 옮기므로 키보드만으로 됩니다 | `admin/ExampleOrderedAdminListPage.tsx` |
| 관리자 편집 | 이미지 자리는 `ImageSlotField`. 공개 상태가 없어 서버가 "설명 요청" 이미지를 받지 않으므로 `descriptionStates={['DESCRIBED', 'DECORATIVE']}`로 선택지에서 제외합니다. 저장하면 목록으로 돌아갑니다 | `admin/ExampleOrderedAdminEditPage.tsx` |
| 공개 | 상세가 없는 목록 하나. 이미지는 `<Image file slot sizes>`로 그립니다. 라우트는 `render: 'server'` | `ExampleOrderedListPage.tsx` |

만드는 법은 [admin-screen.md](admin-screen.md)와 [public-screen.md](public-screen.md).

## 테스트

`OrderedContractTest`를 상속하고 `contentType()`, `adminPath()`, `publicPath()`, `pagePath()`(공개 화면의 주소), `request(name)`, `createAction()`을 채웁니다. 공개 화면의 첫 HTML은 `<기능>PublicPages`(`PublicPageProvider`)가 담당합니다: 상세 화면이 없으므로 항목의 이름과 설명을 `PageBody.withText`로 넘깁니다.
