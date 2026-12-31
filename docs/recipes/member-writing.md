# 회원이 글을 쓰는 기능의 본문

회원이 작성하는 본문도 관리자와 **같은 편집기**를 사용합니다. 화면은 `MemberBodyField`, 서버는 `MemberBodies`가 담당합니다. 예시는 데모 사이트의 "동호회 게시판"(백엔드 `examples/demo-site/backend/…/memberpost`, 프론트 `examples/demo-site/frontend/src/features/member-post/`)입니다. 비회원에게도 공개하는 글은 [아래](#비회원에게-공개하는-회원-글)에서 설명합니다. 회원만 열람하는 글의 접근 권한, 신고, 탈퇴, 법적 보류는 [modules.md](modules.md) "회원만 보는 콘텐츠"에 있습니다.

댓글처럼 짧은 글은 편집기를 사용하지 않고 글자만 받습니다.

## 관리자의 본문과 다른 것

| 항목 | 회원의 본문 | 이유 |
| --- | --- | --- |
| 이미지 | 글을 작성하는 회원이 업로드한 이미지만 추가합니다. 회원 업로드(`kasl.member.upload.enabled`)를 비활성화한 사이트에는 이미지 버튼이 없습니다 | 다른 사람의 비공개 파일을 자기 글에 붙여 볼 수 없게 합니다 |
| 이미지 설명 | 대체 텍스트 입력과 장식용 이미지 가운데 선택합니다. "설명 요청"은 없습니다 | "설명 요청"은 관리자끼리 나누어 일하는 절차입니다 |
| AI의 제안, 다른 글 이미지의 사본 | 없습니다 | 관리자 권한이 필요합니다 |
| 웹 접근성 검사 | 제목 없는 표, 자막을 확인하지 않은 동영상 등은 "안내"로 표시하고 저장을 차단하지 않습니다. 이미지마다 대체 텍스트를 입력하거나 장식용을 선택하는 것만 필수입니다 | 입력하는 자리와 안내는 관리자와 같게 주고, 회원의 글을 접근성 문제로 거부하지 않습니다 |
| 한도 | HTML 200,000자, 태그 20,000개, 표의 셀을 모두 합쳐 4,000개, 이미지 20개, 동영상 10개(`HtmlBodies.MEMBER_MAX_…`). 길이와 태그 수는 정화한 저장본에도 적용합니다 | 누구나 가입해 보낼 수 있는 요청이라 서버가 처리하는 양을 제한합니다 |
| 횟수 | 회원 한 명이 10분에 20번까지 작성하고 수정합니다(`kasl.member.writing.member-per-ten-minutes`). `MemberBodies`로 저장하는 기능을 모두 합쳐 세고, 넘으면 429입니다 | 회원 API에는 공통 한도가 없어 계정 하나로 글을 끝없이 쌓을 수 있습니다 |
| 바깥 링크 | 내보낼 때 `rel="ugc nofollow noopener"`를 붙입니다 | 검색 순위를 올리려는 광고 글을 줄입니다 |

허용하는 태그와 속성, 정화 규칙, 동영상 출처의 허용 목록은 같습니다.

## 서버

1. 스키마에 본문과 정화 규칙의 버전을 함께 둡니다: `body text NOT NULL`, `html_sanitizer_version integer NOT NULL`. 버전이 있어야 정화 규칙이 변경된 뒤 옛 글을 찾아 다시 정화할 수 있습니다.
2. 글의 파일 소유자 종류에 회원이 작성하는 본문임을 표시합니다: `FileOwnerType.superAdminOnly("club-post").withMemberBody(repository::isEditable)`. 표시하지 않으면 `MemberBodies.save`가 거부하고, 표시한 종류를 관리자의 본문처럼 저장해도 거부합니다. 넘기는 함수는 글쓴이가 지금 그 글을 수정할 수 있는지 답합니다. 신고로 가렸거나 삭제한 글이면 거짓이고, 그런 글에만 사용된 이미지는 올린 회원에게도 편집용 주소를 제공하지 않습니다.
3. 요청의 본문은 `MemberBodyRequest body`로 받고 `MemberBodies.save`가 돌려준 값만 저장합니다.

```java
// 컨트롤러: 트랜잭션을 열기 전에 쓰기 횟수를 센다. 빠뜨리면 save가 세지만, 그때는 요청 하나가 DB 연결 둘을 겹쳐 잡는다
bodies.countWrite(member);

// 고칠 때: 회원이 바뀌었는지 먼저 보고, 글 행을 잠근 뒤 글쓴이 본인인지 확인한다
bodies.requireSameWriter(member, request.body());
if (!row.writtenBy(member)) {
    throw new ForbiddenException();
}

// 글을 저장하는 트랜잭션 안에서
SavedBody saved = bodies.save(member, owner, request.body());
if (saved.isEmpty()) {
    throw new InvalidInputException(List.of(FieldMessage.of("body.html", "kasl.validation.required")));
}
exposures.checkWrite(owner, Map.of("title", title, "body", bodies.exposureText(owner, saved.html())));
repository.fillBody(id, saved); // body와 html_sanitizer_version
```

4. 내보낼 때도 `MemberBodies`를 거칩니다.

| 보는 사람 | 메소드 | 내용 |
| --- | --- | --- |
| 글을 읽는 회원 | `render(owner, html, locale)` | 다시 정화한 HTML(`RenderedHtml`). 응답의 항목도 이 타입으로 두고 이름은 `renderedHtml`로 합니다. 비공개 이미지는 서명된 임시 주소로 나갑니다. 그 글을 읽어도 되는 회원인지 먼저 확인합니다 |
| 글쓴이(수정 화면) | `forEdit(owner, html)` | 편집기에 넣을 저장본과 이미지 설명. 글쓴이 본인에게만 내보냅니다 |
| 관리자(신고, 노출 점검, 법적 보류 사본) | `reviewText(owner, html, locale)` | 글자만 있습니다. 관리자 화면에서 회원의 링크·이미지·동영상이 살아 움직이지 않습니다. 이미지는 따로 서명된 주소로 붙입니다 |
| 개인정보 노출 검사 | `exposureText(owner, html)` | 이미지의 대체 텍스트와 이미지 내용, 전화·이메일 링크의 번호와 주소까지 든 글자. 쓰기, 수정하기, 점검(`ExposureSource`)이 모두 이 값을 넘깁니다 |

5. `MemberBodies.save`는 **이 회원이 그 글을 수정해도 되는지 알지 못합니다.** 수정하는 경로마다 글쓴이 본인인지 확인하고, 아니면 403이나 404로 답합니다. 계약 테스트가 다른 회원으로 수정해 봅니다.
6. 본문 입력란은 글을 쓰기 시작한 회원의 id(`writerId`)를 함께 보냅니다. 다른 탭에서 다른 회원이 로그인해 지금의 회원과 다르면 `save`가 409 `writer-changed`로 거부합니다. 차단하지 않으면 앞 회원의 글이 뒤 회원의 이름으로 올라갑니다. 이 값이 없으면 비교를 건너뛰지 않고 400으로 거부합니다. 권한의 근거로는 사용하지 않습니다.
7. 글을 삭제하는 모든 경로에서 `StoredFiles.unlinkAll(owner)`를 호출합니다. 본문에서 삭제한 이미지는 저장할 때 자동으로 연결이 끊깁니다.

### 정화를 빠뜨리지 않게 막는 것

- 사이트 코드가 `BodyRequest.html()`이나 `MemberBodyRequest.html()`로 정화하지 않은 HTML을 꺼내거나 `SavedBody`를 직접 만들면 사이트의 구조 검사(`KaslArchitectureRulesTest`)가 실패합니다. 저장본은 `HtmlBodies`나 `MemberBodies`가 돌려준 `SavedBody`에서만 얻습니다. 본문을 `String` 필드로 받는 코드는 이 검사가 알아보지 못하므로, 요청의 본문은 반드시 `MemberBodyRequest`로 받습니다.
- 화면에 HTML로 표시하는 값은 `RenderedHtml`뿐입니다. 저장본(`String`)을 응답에 그대로 실으면 화면의 `BodyHtml`에서 타입 검사가 실패합니다([README.md](README.md#html은-renderedhtml로만-내보냅니다)).
- `withMemberBody`로 등록한 종류마다 계약 테스트가 있어야 합니다. `kasl-test`의 `MemberBodyContractTest`를 상속해 글 쓰기, 다른 회원으로 수정, 읽기의 방법만 구현하면 스크립트와 허용하지 않는 태그·주소의 제거, 남의 파일 번호의 거부, 허용하지 않는 동영상 출처의 거부, 바깥 링크의 `rel`, 남의 글 수정의 거부(403이나 404), 회원이 변경된 저장의 거부(409), `writerId`가 없는 저장의 거부(400), 횟수 초과(429)를 확인합니다. 하위 클래스가 없으면 시작 계약 테스트(`KaslStartupTest`)가 실패합니다.

## 화면

```tsx
const body = useRef<MemberBodyFieldHandle>(null);
const [saveError, setSaveError] = useState<unknown>(null);

<MemberBodyField
  label={t('site.club-post.field.body')}
  required
  initialValue={post.editBody}
  version={post.version}
  saveError={saveError}
  handleRef={body}
  onChange={() => setBodyChanged(true)}
  draftTitle={title}
  onRestoreTitle={setTitle}
/>;

// 저장할 때
const request = body.current?.read();
if (request === null || request === undefined) return; // 칸이 이유를 보이고 고칠 자리로 초점을 옮겼습니다
await api.put(url, { title, body: request, version: body.current?.baseVersion(version) });
body.current?.saved();
```

- 편집기의 코드, 문구, 스타일은 이 입력란이 화면에 놓일 때 받습니다. 글을 읽기만 하는 방문자는 받지 않습니다. 편집기를 공개 첫 묶음에 포함하면 빌드가 실패합니다.
- 다른 입력란에도 오류가 있어 저장하지 않을 때는 `read()` 대신 `check()`를 호출합니다. 본문의 오류를 입력란 아래에 보이되 초점은 옮기지 않습니다. `useForm`을 사용하면 `checkBody: () => body.current?.check() ?? true`를 지정합니다: 다른 입력란이 막혔을 때 폼이 호출하고, 화면 낭독기에 알리는 오류 수에 본문도 셉니다.
- 서버가 본문을 거부한 오류인지는 `isMemberBodyError(error)`로 확인합니다. 그 오류를 `saveError`로 넘기면 입력란이 이유와 수정할 곳을 표시합니다.
- `read()`가 돌려준 값을 그대로 보냅니다. 저장이 409 `writer-changed`로 실패했는지는 `isWriterChanged(error)`로 확인합니다. 폼의 내용을 삭제하지 말고, 글을 쓰기 시작한 회원으로 다른 탭에서 다시 로그인한 뒤 이 화면에서 저장하면 된다고 안내합니다. 작성하는 사이 로그인이 끝났는지(401)는 `@isaacwell/kasl/api`의 `isSessionEnded(error)`로 확인합니다. 이때도 폼의 내용을 삭제하지 말고 로그인 화면(`MEMBER_LOGIN_PATH`)을 새 창으로 여는 링크(`NewWindowLink`)를 함께 표시합니다.
- 편집기는 폼이 놓인 자리의 너비를 모두 사용합니다(폼에 `fieldClassNames.form`을 사용할 때). 제목 입력란을 편집기와 같은 너비로 두려면 `max-w-none`을 추가합니다. 나머지 입력란은 48rem까지입니다.
- 작성하던 본문은 `draftTitle`로 넘긴 제목과 함께 이 탭에 자동으로 보관합니다. 제목이 있는 글이면 `draftTitle`과 `onRestoreTitle`을 모두 줍니다. 주지 않으면 복구할 때 제목이 사라집니다. 세션이 끝나 다시 로그인하고 돌아오면 복구할지 묻고, 저장하거나 로그아웃하거나 다른 화면으로 떠나면 삭제합니다. 같은 탭에서 다른 회원이 로그인해도 앞 회원의 것을 삭제합니다. 글을 저장한 뒤 `saved()`를 호출합니다. 떠나기 전에 묻는 `useLeaveConfirm`에는 `keptAfterSession: true`를 지정합니다: 세션이 끝나 로그인 화면으로 갈 때는 묻지 않습니다.
- 본문을 표시할 때는 서버가 준 `RenderedHtml`을 `BodyHtml`로 그립니다. 모양은 관리자가 작성한 글과 같습니다.
- 미리보기나 대화상자를 사이트가 따로 만들지 않습니다. 이미지·표·동영상·링크의 입력 자리는 편집기에 있습니다.

## 본문 밖의 이미지

대표 이미지나 사진첩의 사진처럼 본문 밖에 두는 이미지는 화면의 `MemberImageField`로 받고 서버의 `MemberImages`로 저장합니다. 입력란은 관리자 화면의 이미지 입력란과 같은 부품이고, 파일 선택과 끌어 놓기, 형식·크기 검사, 미리보기, 이미지 설명을 함께 처리합니다. 규칙은 본문의 이미지와 같습니다. 이미지마다 대체 텍스트를 입력하거나 장식용을 선택해야 하고, "설명 요청"은 없습니다. 설명은 글, 자리, 파일의 연결마다 저장합니다.

```tsx
const cover = useRef<MemberImageFieldHandle>(null);

<MemberImageField
  label={t('site.club-post.field.cover')}
  slot="card"
  initialValue={post?.cover}
  handleRef={cover}
  error={coverError}
  onChange={() => setChanged(true)}
/>;

// 저장할 때
const read = cover.current?.read();
if (read === null || read === undefined) return; // 입력란이 이유를 보이고 초점을 옮겼습니다
await api.put(url, { title, cover: read.image });
```

- `slot`은 회원에게 허용한 이미지 슬롯(`kasl.member.upload.slots`)이어야 합니다. 허용하지 않은 슬롯이면 업로드할 수 없다고 표시하고 브라우저 콘솔에 설정 이름을 알립니다.
- `read()`는 이미지가 없으면 `{ image: null }`을 돌려줍니다. 업로드가 끝나지 않았거나, 이미지 설명을 정하지 않았거나, `required`인데 이미지가 없으면 `null`입니다. `check()`는 이유만 표시하고 초점을 옮기지 않습니다.
- 회원 업로드를 비활성화한 사이트에서는 업로드할 수 없다고 표시하고, 이미 붙어 있던 이미지는 그대로 저장합니다.

- 단체의 용량으로 집계하려면 `scope`를 지정합니다([단체의 용량으로 집계하기](#단체의-용량으로-집계하기)).
- 이미지가 여러 장이면 이미지마다 이 부품을 하나씩 두고 `label`을 서로 다르게 정합니다(예: "사진 2"). 저장할 때 값이 있는 이미지만 순서대로 모아 보냅니다.

서버는 요청의 값을 `@Valid @Nullable ImageDescriptionRequest cover`로 받습니다. 여러 장이면 `@Size(max = 20) List<@Valid @NotNull ImageDescriptionRequest> photos`로 받습니다.

```java
// 컨트롤러: 본문이 없는 기능이면 쓰기 횟수를 직접 센다(MemberBodies.save를 호출하는 기능은 본문에서 이미 센다)
bodies.countWrite(member);

// 글을 저장하는 트랜잭션 안에서, 이 회원이 이 글을 수정해도 되는지 확인한 뒤
ImageDescriptionRequest cover = request.cover();
images.save(member, owner, "cover", "cover", cover == null ? List.of() : List.of(cover));
```

| 필요한 것 | 호출 |
| --- | --- |
| 누구나 열람하는 글의 응답 | `storedFiles.publicImages(owner, "cover")`. 대체 텍스트와 크기별 주소가 있는 `PublicImage`이고, 화면은 `ResponsiveImage`로 표시합니다. 목록은 글마다 호출하지 않고 `storedFiles.publicImages(글들의 owner, "cover")`로 한 번에 읽습니다 |
| 회원만 열람하는 글의 응답 | 접근 권한을 확인한 뒤 `storedFiles.signedImages(owner, "cover")`. 서명된 임시 주소로 내보냅니다 |
| 사진마다 기능의 행(촬영일, 순서 등)이 따로 있을 때 | `storedFiles.publicImagesByFile(owner, "photo")`. 파일 id로 찾습니다 |
| 글쓴이의 수정 화면 | `images.forEdit(owner, "cover")`. 항목을 `MemberImageField`의 `initialValue`로 넘깁니다. 그 글을 수정할 수 있는 회원에게만 내보냅니다 |

- `save`는 그 자리의 이미지를 목록과 같게 맞춥니다. 목록에 없는 이미지는 연결이 끊기고, 빈 목록이면 모두 끊깁니다.
- 새로 붙이는 이미지는 저장하는 회원이 올린 것만 받습니다. 이미 붙어 있던 이미지는 다른 회원이 올린 것이어도 유지합니다. 다른 회원이 올린 이미지의 미리보기는 입력란에 표시되지 않습니다.
- `StoredFiles.link`로만 연결해 온 글에는 설명이 없습니다. 이미지는 그대로 표시되고, 글쓴이가 글을 수정할 때 설명을 입력해야 저장됩니다.
- 이미지의 대체 텍스트와 이미지 내용도 회원이 작성한 글이므로 개인정보 노출 검사(`Exposures`)에 넘기는 값에 포함합니다.

## 비회원에게 공개하는 회원 글

회원이 작성한 글을 로그인하지 않은 방문자와 검색 엔진에도 공개하는 기능입니다. 예시는 데모 사이트의 "회원 이야기"(백엔드 `examples/demo-site/backend/…/openpost`, 프론트 `examples/demo-site/frontend/src/features/open-post/`)입니다. 회원만 열람하는 글과 달리 첫 HTML, sitemap, RSS, 공개 이미지 주소에도 내용이 나가므로, **글을 숨길 때 이 경로를 모두 함께 차단해야 합니다.**

### 공개 조건을 한 곳에 두기

글을 숨기는 이유는 신고에 따른 조치, 개인정보 노출, 보호자 동의 대기, 작성자의 삭제처럼 여럿이고 서로 겹칩니다. 이유마다 열을 따로 두고, "모든 이유가 없을 때만 공개"를 판단하는 함수를 하나만 만듭니다(`OpenPostRepository.Row.open()`). 조회, sitemap, RSS, 댓글, `ReportTarget.visibleToOthers`, 파일의 공개 상태가 모두 이 조건을 사용합니다.

글의 상태를 변경하는 모든 메소드는 같은 트랜잭션에서 파일의 공개 상태를 이 조건에 맞춥니다.

```java
/** 글의 상태를 변경한 뒤 항상 호출한다. 이유가 겹친 글은 하나를 해제해도 공개되지 않는다. */
private void syncFiles(long id) {
    boolean open = repository.findRow(id)
            .filter(Row::open)
            .isPresent();
    files.setOwnerVisibility(owner(id), open ? OwnerVisibility.PUBLIC : OwnerVisibility.PRIVATE);
}
```

- 화면에서 이미지를 제외하는 것만으로는 부족합니다. 이미지 주소를 저장해 둔 사람은 계속 열 수 있습니다. 비공개로 변경하면 주소가 404가 되고, CDN의 캐시도 삭제를 요청합니다.
- 이미 이미지를 받은 브라우저에는 `kasl.media.browser-max-age`(기본 1일)까지 사본이 남을 수 있습니다.
- 같은 파일을 공개된 다른 글에서도 사용하면 그 글 때문에 주소가 계속 열립니다.
- sitemap은 잠시 저장해 두고 제공하므로 숨긴 글의 **주소**가 갱신 전까지 남을 수 있습니다. 제목과 내용은 들어 있지 않습니다.

### 숨긴 글의 자리

| 상태 | 방문자에게 제공하는 것 |
| --- | --- |
| 신고에 따라 숨기거나 삭제한 글, 개인정보 노출로 숨긴 글 | 목록과 상세에 자리를 남기고 숨긴 사실만 알립니다(상태 코드 200, 첫 HTML은 `noindex`). 제목, 내용, 작성자, 이미지는 응답에 넣지 않습니다. 이유는 [개인정보 노출로 숨긴 글의 자리](modules.md#개인정보-노출로-숨긴-글의-자리)와 같습니다 |
| 보호자 동의를 기다리는 회원의 글, 작성자가 삭제한 글 | 목록에서 제외하고 404로 답합니다 |

### 공개 응답과 작성자의 응답 나누기

- 공개 응답(`/api/public/…`)은 로그인 여부와 관계없이 같아야 합니다. 첫 HTML에 넣은 초기 데이터와 화면의 조회가 같은 값이어야 하고, 회원마다 다른 값이 캐시에 남지 않습니다. "내 글인지"는 회원 API로 따로 조회하고, 화면은 `useMemberHint()`가 참일 때만 호출합니다.
- 작성자에게만 알릴 값(조치 내역, 숨긴 이유, 편집용 본문)은 회원 전용 화면인 "내 글"에서 제공합니다. 주소를 `MemberOnlyPages`에 등록하고, 변경된 이용약관에 동의하지 않은 회원도 자신의 글과 조치를 확인하고 삭제할 수 있게 조회와 삭제에는 `@CurrentMember(whileTermsUnagreed = true)`를 붙입니다.
- 조치 내역은 `ReportLookup.authorMeasures(종류, id)`를 화면을 표시할 때마다 조회하고 저장해 두지 않습니다. 화면은 `AuthorMeasureNotice`로 표시하고 `target`을 넘겨 의견을 받습니다([조치에 대한 게시자의 의견 받기](modules.md#조치에-대한-게시자의-의견-받기)).
- 이메일을 읽지 않은 작성자도 알 수 있게 "확인하지 않은 조치"를 표시하려면, `ReportTarget`이 받는 조치 문맥에서 작성자에게 알리는 조치인지(`disclosure`) 확인한 뒤에 표시를 남깁니다. 작성자에게 알리지 않기로 한 조치까지 표시하면 신고가 있었다는 사실이 드러납니다.
- 작성 화면에는 등록하면 바로 누구나 열람한다는 것을 입력하기 전에 알립니다. 탈퇴할 때 글을 남기면 계속 공개된다는 것은 `MemberContentHandler.withdrawalNotices`로 탈퇴 화면에 알립니다.
- 개인정보 처리방침의 처리 내용(`PersonalDataProcessing`)에는 닉네임과 글을 "로그인하지 않은 방문자를 포함한 모든 사람"이 열람한다고 적습니다.

### 계약 테스트

`kasl-test`의 `MemberPublicContentContractTest`를 상속해 글 등록, 방문자의 조회 경로(상세, 목록, 첫 HTML 등), 작성자의 삭제를 구현합니다. 임시조치와 해제, 삭제, 개인정보 노출로 숨김, 두 이유가 겹친 상태, 보호자 동의 대기, 작성자의 삭제, 신고 처리 중의 삭제, 탈퇴에서 다음을 확인합니다.

- 글의 제목·본문·작성자·이미지 주소가 어느 조회 경로에도 없는지
- 공개되었을 때의 이미지 주소가 모두 404인지, 캐시의 삭제를 요청했는지
- 해제하면 글과 이미지가 다시 공개되는지

`withMemberBody`로 등록한 종류를 비회원도 조회하는 신고 대상(`ReportTarget`)으로 등록했는데 하위 클래스가 없으면 시작 계약 테스트(`KaslStartupTest`)가 실패합니다. 본문 없이 이미지만 받는 종류는 찾아내지 못하므로 직접 상속합니다. 샘플은 데모의 `OpenPostPublicContentContractTest`입니다.

## 문서 첨부

회원의 글에 PDF 같은 문서를 첨부하려면 다음을 설정합니다. 기본은 비활성화이고, 회원 업로드(`kasl.member.upload.enabled`)를 활성화한 사이트에서만 사용할 수 있습니다.

| 설정(`kasl.member.upload.documents.…`) | 기본값 | 내용 |
| --- | --- | --- |
| `enabled` | `false` | 회원의 문서 업로드. 활성화하면 이용약관 초안의 게시물 종류와 기능에 문서가 추가되고, 이용약관에 "갱신 필요"가 표시됩니다 |
| `max-size` | `10MB` | 문서 하나의 크기. `kasl.files.document-max-size`보다 크면 시작하지 않습니다 |
| `types` | `pdf,hwpx,docx,xlsx,pptx,txt` | 받는 형식. `hwp`, `doc`, `xls`, `ppt`는 추가할 수 있습니다. `zip`은 사이트 전체에서 허용했어도 회원에게는 받지 않습니다 |

관리자의 첨부와 같은 악성프로그램 검사, 매크로 확인, 형식 판정을 거칩니다. 검사기가 응답하지 않으면 저장하지 않습니다. 업로드 횟수는 이미지와 합산합니다. **다음은 확인하지 않습니다.**

- HWP·HWPX 문서에 있는 스크립트와, 문서 안의 링크
- 문서의 내용에 있는 개인정보. 저장할 때의 노출 경고와 매일 밤의 점검도 문서의 내용은 읽지 않습니다.
- 불법촬영물 등의 해시 대조. 이미지에만 적용합니다. 문서를 신고로 삭제할 때는 기능의 삭제 처리에서 `StoredFiles.unlinkAll(owner)`를 호출해야 파일이 함께 삭제됩니다.

```java
// 글을 저장하는 트랜잭션 안에서, 이 회원이 이 글을 수정해도 되는지 확인한 뒤.
// 이미 첨부되어 있던 문서는 다른 구성원이 올린 것이어도 유지하고, 새로 첨부하는 것만 본인이 올린 파일인지 확인한다
Set<String> attached = files.links(owner, "document")
        .stream()
        .map(link -> link.file().id())
        .collect(Collectors.toSet());
uploads.requireLinkable(member, request.fileIds()
        .stream()
        .filter(id -> !attached.contains(id))
        .toList());
files.link(owner, "document", request.fileIds());
```

업로드한 문서는 비공개 임시 파일이고, 글에 첨부하지 않으면 24시간 뒤 삭제됩니다. 누구나 열람하는 글은 `files.publicDocuments(owner, "document")`로, 회원만 열람하는 글은 접근 권한을 확인한 뒤 `files.signedDocuments(owner, "document")`로 내보냅니다. 문서는 브라우저에서 열리지 않고 항상 내려받게 되며, 검색 결과에 나오지 않도록 `X-Robots-Tag: noindex`를 붙입니다.

```tsx
const [documents, setDocuments] = useState<MemberDocument[]>([]);

<MemberDocumentUpload label={t('site.club.post.documents')} value={documents} onChange={setDocuments} />;

// 저장할 때
await api.post(url, { fileIds: documents.map((document) => document.fileId) });
```

글을 읽는 화면에서는 첨부 목록 앞에 `<MemberDocumentCaution />`을 두어 회원이 올린 파일임을 알립니다.

### 단체의 용량으로 집계하기

기본은 올린 회원의 용량(`kasl.member.upload.quota`)으로 집계합니다. 여러 회원이 함께 관리하는 단체의 용량으로 집계하려면 `MemberUploadQuotas` 빈을 등록하고, 화면에서 범위를 지정합니다(`<MemberDocumentUpload scope={`club:${club.id}`} …/>`). 이미지 업로드 API와 사용량 조회도 같은 `scope`를 받습니다.

```java
@Bean
MemberUploadQuotas clubUploadQuotas(ClubMembers clubMembers) {
    return (member, scope) -> scope.type().equals("club") && clubMembers.isManager(scope.id(), member.id())
            ? Optional.of(new MemberUploadAllowance(scope, DataSize.ofGigabytes(1)))
            : Optional.empty();
}
```

- **범위의 번호는 회원이 보낸 값입니다.** 그 단체에 업로드할 수 있는 회원인지 반드시 확인합니다. 확인하지 않으면 아무 회원이나 다른 단체의 용량을 채울 수 있습니다. 빈 값을 반환하면 403입니다.
- 구성원이 아닌 회원이 그 범위로 업로드하면 403인지 확인하는 테스트를 작성합니다. KASL은 이 확인이 빠진 것을 찾지 못합니다.
- 회원이 탈퇴하면 단체의 용량으로 집계한 파일은 회원과의 연결만 끊기고, 파일이 삭제될 때까지 단체의 사용량에 남습니다.
