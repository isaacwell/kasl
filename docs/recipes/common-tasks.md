# 하려는 일로 찾기

사이트에 추가하려는 것을 왼쪽 열에서 찾아, 사용할 타입과 부품, 샘플, 설명이 있는 곳을 확인합니다. 직접 만들기 전에 먼저 확인합니다.

- **샘플**은 데모 사이트의 폴더 이름입니다. 백엔드는 `examples/demo-site/backend/src/main/java/org/example/demo/<이름>/`, 테스트는 `examples/demo-site/backend/src/test/java/org/example/demo/<이름>/`, 프론트는 `examples/demo-site/frontend/src/` 아래입니다. 샘플 열이 "없음"이면 설명에 있는 예제 코드를 참고합니다.
- 여기에 없는 일은 [README.md](README.md)의 "코어가 제공하는 기능"과 [modules.md](modules.md)를 확인합니다.
- KASL에 자리가 없는 일은 맨 아래 [이 버전에서 할 수 없는 일](#이-버전에서-할-수-없는-일)에 있습니다. 우회하는 코드를 만들지 말고 KASL에 요청합니다.

## 공개 화면과 메뉴

| 하려는 일 | 사용할 것 | 샘플 | 설명 |
| --- | --- | --- | --- |
| 고정 페이지 추가 | `src/site.ts`의 라우트, `render: 'prerender'` | `pages/about` | [고정 페이지](public-screen.md#고정-페이지) |
| 주 메뉴와 푸터 링크 변경 | `defineSite`의 `menu`, `footer` | `site.ts` | [사이트 선언](overrides.md#프론트-사이트-선언-srcsitets) |
| 머리글이나 푸터의 자리 채우기 | `./kasl site customize layout --wrap` | `ui/SiteLayout.tsx` | [덮어쓰기 자리](overrides.md#프론트-덮어쓰기-자리) |
| 팝업존 놓기 | `PopupZoneSlot` | `pages/home` | [팝업존 자리](public-screen.md#팝업존-자리) |
| 팝업존의 "전체 보기"를 목록 화면으로 연결, 넘김 버튼을 아이콘으로 변경 | `PopupZoneSlot`의 `allHref`, `showAll`, `buttons` | 없음 | [팝업존 자리](public-screen.md#팝업존-자리) |
| 첫 화면에 게시판의 최근 글 보이기 | `BoardFeature.postsApiPath`, `BoardPosts`, `boardPostsUrl` | `home`, `pages/home` | [게시판의 최근 글을 첫 화면에 보이기](README.md#게시판의-최근-글을-첫-화면에-보이기) |
| 주소를 변경한 글의 옛 주소 연결 | `Redirects.moved` | 없음 | [기능 코드의 공통 규칙](README.md#기능-코드의-공통-규칙) |

## 첫 HTML과 검색엔진

| 하려는 일 | 사용할 것 | 샘플 | 설명 |
| --- | --- | --- | --- |
| 화면마다 제목, 설명, 첫 HTML 정하기 | `PublicPageProvider`, `PageMeta`, `PageBody` | `examplepost` | [공개 화면의 첫 HTML](README.md#공개-화면의-첫-html-기능publicpages) |
| 모든 화면이 함께 사용하는 초기 데이터 | `LayoutDataProvider` | 없음 | [공개 화면의 첫 HTML](README.md#공개-화면의-첫-html-기능publicpages) |
| sitemap에 주소 넣기 | `PublicPageProvider.sitemapEntries`, `SitemapEntry` | `examplepost` | [공개 화면의 첫 HTML](README.md#공개-화면의-첫-html-기능publicpages) |
| RSS 내보내기 | `RssFeedProvider` | `examplepost` | [RSS](post.md#rss-선택) |
| 구조화 데이터(JSON-LD) 넣기 | `PageMeta.withJsonLd` | 없음 | [구조화 데이터](README.md#구조화-데이터-json-ld) |
| 공유 그림 정하기 | `PageMeta.withImage`, 사이트 전체의 기본 그림은 설정 `kasl.seo.share-image` | `examplepost` | [공개 화면의 첫 HTML](README.md#공개-화면의-첫-html-기능publicpages) |

## 글과 게시판

| 하려는 일 | 사용할 것 | 샘플 | 설명 |
| --- | --- | --- | --- |
| 제목, 본문, 첨부로 충분한 게시판 추가 | 설정 `kasl.board.boards`와 메뉴 한 줄 | `application.yaml` | [기본 게시판](modules.md#기본-게시판-kasl-board) |
| 자기 항목이 있는 글(행사, 앨범) | `./kasl new feature <기능> --type post` | `examplepost` | [게시물형 기능](post.md) |
| 순서를 정하는 목록(배너, 연혁) | `--type ordered`, `Reorder` | `exampleordered` | [정렬 목록형 기능](ordered.md) |
| 한 쪽짜리 내용(인사말) | `--type page` | `examplepage` | [단일 페이지형 기능](page.md) |
| 한 쪽짜리 내용을 배포 직후부터 공개하기(처음 내용) | `InitialContent` | `examplepage/ExamplePageInitialContentTest` | [처음 내용 등록하기](page.md#처음-내용-등록하기) |
| 예약 공개, 공개 상태 변경 | `Publishable`, `Publishing` | `examplepost` | [코어가 제공하는 기능](README.md#코어가-제공하는-기능-직접-만들지-않습니다) |
| 휴지통 | `Trashable`, `Trash` | `examplepost` | [코어가 제공하는 기능](README.md#코어가-제공하는-기능-직접-만들지-않습니다) |
| 태그 | `Tags`, `TagsField`, `TagList` | `examplepost` | [태그](post.md#태그-선택) |
| 조회수 | `ViewCounts` | `examplepost` | [코어가 제공하는 기능](README.md#코어가-제공하는-기능-직접-만들지-않습니다) |
| 다른 언어판과 번역 만들기 | 프론트 기능 선언의 `translations` | `examplepost` | [AI 도움 표시와 번역 만들기](post.md#ai-도움-표시와-번역-만들기-선택) |
| 팝업존 이미지의 "글로 보기" 모양 변경, 카드 안에서 펼치기 | `PopupZoneSlot`의 `imageText`, `classNames.imageText` | 없음 | [팝업존 자리](public-screen.md#팝업존-자리) |
| 공지가 있을 때만 미리 만든 첫 화면에 자리 확보 | `PublicPage.withFlag`, `PopupZone.addTo` | `home` | [고정 페이지](public-screen.md#고정-페이지) |
| 머리글에 로고 표시 | `DefaultLayout`의 `parts.brandMark` | `src/ui/SiteLayout.tsx` | [머리글의 로고](public-screen.md#머리글의-로고) |
| 좁은 화면의 메뉴를 접지 않기, 꺼낸 배치에서 접기 | `DefaultLayout`의 `collapseMenu`, `CollapsibleMenu` | | [레이아웃](public-screen.md#레이아웃) |
| 목록의 페이지 이동(누르면 목록의 처음으로) | `PageNav`의 `listId`, 직접 만들면 `pageNavState` | `examplepost` | [목록: 쪽과 검색](public-screen.md#목록-쪽과-검색) |
| 목록에서 검색 | `SearchPattern`, `PageRequestParams` | `examplepost` | [목록: 쪽과 검색](public-screen.md#목록-쪽과-검색) |
| 방문자 AI가 찾는 글로 등록 | `ContentType`의 `publicContentWithSearch()` | `examplepost` | [공개 범위와 공개 검색](README.md#공개-범위와-공개-검색-publiccontentpubliccontentwithsearchmembersonly) |

## 댓글과 신고

| 하려는 일 | 사용할 것 | 샘플 | 설명 |
| --- | --- | --- | --- |
| 기능의 글에 댓글 붙이기 | `CommentTarget`, `ContentEnd` | `examplepost` | [댓글](post.md#댓글-선택-kasl-comment) |
| 회원만 열람하는 글의 댓글 | `CommentTarget`, `ContentVisibility.membersOnly` | `memberpost` | [회원만 보는 글의 댓글](post.md#회원만-보는-글의-댓글) |
| 목록에 댓글 수 보이기 | `CommentCounts` | 없음 | [목록에 댓글 수 보이기](post.md#목록에-댓글-수-보이기) |
| 글을 신고 대상으로 등록 | `ReportTarget`, `ReportDialog` | `memberpost` | [신고](modules.md#신고) |
| 작성자에게 조치를 표시하고 의견 받기 | `ReportLookup.authorMeasures`, `AuthorMeasureNotice` | `openpost`, `features/open-post` | [조치에 대한 게시자의 의견 받기](modules.md#조치에-대한-게시자의-의견-받기) |
| 신고된 글의 수정과 삭제 제한 | `ReportEditPolicy`, `ReportEdits`, `ContentPurges` | `memberpost` | [신고 처리 중의 수정](modules.md#신고-처리-중의-수정), [신고 처리 중의 삭제](modules.md#신고-처리-중의-삭제) |

## 회원과 가입

| 하려는 일 | 사용할 것 | 샘플 | 설명 |
| --- | --- | --- | --- |
| 회원만 열람하는 화면 | `MemberOnlyPages`, `/api/member/…`, `useMemberLoginRedirect` | `memberpost` | [회원만 보는 콘텐츠](modules.md#회원만-보는-콘텐츠) |
| 회원의 이메일, 닉네임, 가입일 조회 | `MemberLookup` | `memberpost` | [회원에게 알림 메일 보내기](member-mail.md) |
| 회원이 글을 작성하는 기능 | `MemberBodies`, `MemberBodyField`, `MemberUploads` | `memberpost` | [회원이 글을 쓰는 기능의 본문](member-writing.md) |
| 회원의 글을 비회원에게 공개하기(숨길 때 이미지까지 차단) | `StoredFiles.setOwnerVisibility`, `PublicPageProvider`, `MemberPublicContentContractTest` | `openpost`, `features/open-post` | [비회원에게 공개하는 회원 글](member-writing.md#비회원에게-공개하는-회원-글) |
| 탈퇴할 때 회원의 글 정리 | `MemberContentHandler` | `memberpost` | [탈퇴](modules.md#탈퇴) |
| 가입 방식 정하기(바로, 승인, 초대, 닫기) | 설정 `kasl.member.signup-mode` | `application.yaml` | [회원](modules.md#회원-kasl-member) |
| 선택 동의 항목 추가 | `MemberConsentItem`, `MemberConsentCheck` | `member` | [회원](modules.md#회원-kasl-member) |
| 회원 정보에 항목 추가(선택 목록, 날짜, 체크, 수, 여러 줄) | `MemberExtension`, `@MemberField` | `member`의 `ClubProfileExtension` | [회원 정보에 항목 더하기](modules.md#회원-정보에-항목-더하기) |
| 내 정보에 알림 설정이나 신청 내역 추가 | `defineFeature({ memberSections })` | `features/member-post` | [내 정보에 구역 더하기](modules.md#내-정보에-구역-더하기) |
| 관리자가 회원마다 정하는 값(등급 등)을 회원 상세에 추가 | `defineFeatureAdmin({ memberDetailSections })` | `clubgrade`, `features/club-grade` | [관리자 회원 상세에 구역 더하기](modules.md#관리자-회원-상세에-구역-더하기) |
| 소셜 로그인 | `SocialLoginProvider` | 테스트의 `sociallogin` | [소셜 로그인 제공자 연결하기](external-services.md#소셜-로그인-제공자-연결하기) |
| 본인인증 업체 연결 | `IdentityVerifier` | `member`의 `DevIdentityVerifier` | [본인인증 업체 연동과 만 14세 미만 가입](modules.md#본인인증-업체-연동과-만-14세-미만-가입) |

## 방문자에게서 받기

| 하려는 일 | 사용할 것 | 샘플 | 설명 |
| --- | --- | --- | --- |
| 문의나 신청 받기(동의, 접수 목록, 파기, 답변) | `PublicForm` | `contact`, `pages/contact` | [공개 폼](public-screen.md#공개-폼) |
| 폼에서 날짜와 인원·수량 받기 | `FormField.date`, `FormField.number`의 `withMin`·`withMax` | `seminar`, `pages/seminar` | [공개 폼](public-screen.md#공개-폼) |
| 접수할 때 정원 확인하기, 자리 잡기 | `PublicFormHandler`, `PublicFormSubmission` | `seminar` | [접수할 때 사이트가 할 일](public-screen.md#접수할-때-사이트가-할-일) |
| 만 14세 미만의 신청 제한하기 | 할 일 없음. 동의를 받는 폼에 코어가 확인을 추가합니다 | `contact` | [공개 폼](public-screen.md#공개-폼) |
| 답변으로 계산하거나 파일을 만들어 돌려주기 | `@PublicWrite`의 `NOT_STORED`, `usePublicWrite` | `estimatesheet`, `features/estimate-sheet` | [비회원이 쓰는 주소](public-screen.md#비회원이-쓰는-주소) |
| 투표처럼 개인정보가 아닌 선택 저장하기 | `@PublicWrite`의 `NO_PERSONAL_DATA`, `usePublicWrite` | `helpfulvote`, `features/helpful-vote` | [비회원이 쓰는 주소](public-screen.md#비회원이-쓰는-주소) |

## 관리자 화면과 설정

| 하려는 일 | 사용할 것 | 샘플 | 설명 |
| --- | --- | --- | --- |
| 관리자 메뉴, 권한, 화면 추가 | `AdminMenu`, `@RequiresPermission`, `defineFeatureAdmin` | `examplepost` | [관리자 화면 만들기](admin-screen.md) |
| 운영 중에 변경하는 값을 "사이트 설정"에 추가 | `SettingKey`, `SettingDefinitions` | `clubroom` | [사이트 설정에 값 더하기](README.md#사이트-설정에-값-더하기) |
| "사이트 공개 준비"에 단계 추가 | `LaunchStepProvider`, `LaunchStep` | `clubroom` | [사이트 공개 준비에 단계 더하기](README.md#사이트-공개-준비에-단계-더하기) |
| 대시보드의 할 일로 알리기 | `ReviewAlertProvider` | 없음 | [점검 알림](README.md#점검-알림) |
| 설정으로 비활성화할 수 있는 기능 | `SettingDefinitions.of`, `AdminMenuProvider` | `clubroom` | [끌 수 있는 기능](modules.md#끌-수-있는-기능은-설정과-메뉴도-함께-빠지게-합니다) |
| 변경한 일을 감사 로그에 남기기 | `AuditLog`, `AuditEntry` | `examplepost` | [코어가 제공하는 기능](README.md#코어가-제공하는-기능-직접-만들지-않습니다) |
| 사람의 정보를 표시하는 메뉴 | `AdminMenu`의 `withPersonalData()`, `PersonalDataView` | 없음 | [개인정보를 다루는 메뉴](README.md#개인정보를-다루는-메뉴) |

## 메일과 예약 작업

| 하려는 일 | 사용할 것 | 샘플 | 설명 |
| --- | --- | --- | --- |
| 알림 메일 보내기 | `MailOutbox`, `MailTemplate`, `MailComposer` | 없음 | [메일](README.md#메일) |
| 회원에게 알림을 보내고, 받지 않을 수 있게 하기 | `MemberLookup.contact` | 없음 | [회원에게 알림 메일 보내기](member-mail.md) |
| 이메일 주소로 초대하기(회원인지 드러내지 않고) | `MemberLookup.contact`, `MailOutbox.enqueue` | 없음 | [이메일 주소로 초대하기](member-mail.md#이메일-주소로-초대하기) |
| 담당자에게 새 접수 알리기 | 공개 폼은 `PublicForm`의 `notify`, 그 밖은 받는 주소를 설정 키로 | 없음 | [관리자에게 보내는 알림 메일](README.md#관리자에게-보내는-알림-메일) |
| 여러 사람에게 보내기 | `MailOutbox.openBatch`, `enqueueInBatch` | 없음 | [여러 사람에게 보내는 메일](README.md#여러-사람에게-보내는-메일) |
| 링크나 토큰이 포함된 메일 보내기 | `MailOutbox.sendLink` | 없음 | [메일](README.md#메일) |
| 정해진 시각에 실행하기 | `@Scheduled`, `@SchedulerLock` | `clubroom` | [예약 작업](README.md#예약-작업) |
| 기한이 지난 개인정보나 글 삭제하기 | `RetentionHolds.autoDelete` | 없음 | [법적 보류와 사이트의 자동 삭제 작업](modules.md#법적-보류와-사이트의-자동-삭제-작업) |

## 파일

| 하려는 일 | 사용할 것 | 샘플 | 설명 |
| --- | --- | --- | --- |
| 글에 첨부 문서 붙이기 | `StoredFiles.link`, `AttachmentsField` | `examplepost` | [코어가 제공하는 기능](README.md#코어가-제공하는-기능-직접-만들지-않습니다) |
| 첨부하는 자리마다 허용할 형식과 크기 정하기(한 자리에만 ZIP 허용 등) | `DocumentRule`, `AttachmentsField place` | 없음 | [자리마다 허용할 형식과 크기](post.md#자리마다-허용할-형식과-크기) |
| 2MB보다 큰 파일을 받는 기능 | 코어의 업로드 API(`/api/admin/files/*`), 회원은 `MemberUploads`. 기능의 API는 받은 파일 id만 연결합니다 | `examplepost`, `memberpost` | [코어가 제공하는 기능](README.md#코어가-제공하는-기능-직접-만들지-않습니다)의 "파일 올리기" |
| 대표 이미지 같은 이미지 자리 | `ImageSlotField` | `exampleordered` | [이미지 자리](admin-screen.md#이미지-자리-대표-이미지-인물-사진) |
| 저장소, 악성 코드 검사기, 이미지 처리기 변경 | 덮어쓸 수 있는 빈 | 없음 | [덮어쓸 수 있는 빈](overrides.md#백엔드-덮어쓸-수-있는-빈) |

## 개인정보와 보관

| 하려는 일 | 사용할 것 | 샘플 | 설명 |
| --- | --- | --- | --- |
| 기능의 처리 내용을 처리방침에 넣기 | `PersonalDataProcessing` | `memberpost` | [처리방침에 처리 내용 선언하기](README.md#처리방침에-처리-내용-선언하기-personaldataprocessing) |
| 열람·삭제 요구에서 찾을 수 있게 등록 | `DataSubjectKind` | 없음 | [정보주체의 종류로 등록하기](README.md#정보주체의-종류로-등록하기-datasubjectkind) |
| 만든 테이블의 보관 성격 밝히기 | `RetentionTables` | `memberpost`, `clubroom` | [테이블의 보관 성격](modules.md#테이블의-보관-성격) |
| 위탁사 같은 사실을 처리방침에 넣기 | `PolicyFactProvider` | 없음 | [처리방침에 적히는 사실](README.md#처리방침에-적히는-사실) |
| 값을 암호화해 저장하기 | `Sealer`, `SealedColumn`, `RekeyTargetProvider` | `clubroom` | [암호화해 저장하는 열](README.md#암호화해-저장하는-열) |
| 직접 삭제한 행이 복원 뒤 되살아나지 않게 하기 | `ReplayLog`, `ReplayHandler` | `memberpost` | [다시 적용 기록](README.md#다시-적용-기록-직접-지우거나-숨기는-기능) |
| 회원의 주문과 결제 받기 | `Orders`, `OrderTransactionHandler`, `PaymentProvider` | `shop` | [주문·결제 모듈로 만들기](../site-guide/selling.md#주문결제-모듈로-만들기-kasl-commerce) |
| 주문의 거래 기록 보관하기 | `TradeRecordSource` | `sampleorder` | [거래 기록 연결](../site-guide/selling.md#거래-기록-연결) |
| 사업자 정보와 판매 선언 조회하기 | `BusinessInfoLookup`, `SalesLookup` | 없음 | [사이트의 코드에서 조회하기](../site-guide/selling.md#사이트의-코드에서-조회하기) |
| 영업일로 정한 기한 계산하기 | `BusinessDays` | 없음 | [영업일로 정한 기한 계산하기](../site-guide/selling.md#영업일로-정한-기한-계산하기) |

## 외부 서비스와 AI

| 하려는 일 | 사용할 것 | 샘플 | 설명 |
| --- | --- | --- | --- |
| 외부 업체의 API 호출하기 | `OutboundTargetProvider`, `RequiredSecretProvider` | 없음 | [외부 서비스 연동하기](external-services.md) |
| 외부 업체의 서버가 호출하는 주소(웹훅) 만들기 | `@InboundCall`, `InboundVerifier` | `partnervisit` | [외부 서버가 보내는 요청 받기](inbound-calls.md) |
| 다른 서버가 공개 API를 자주 호출하게 하기 | 설정 `kasl.security.rate-limit.callers` | 없음 | [서버 호출자 등록하기](public-api-clients.md#서버-호출자-등록하기) |
| 다른 사이트의 화면이 공개 API를 직접 호출하게 하기 | 설정 `kasl.security.cors`, 제외는 `@SameOriginOnly` | 없음 | [다른 출처의 화면에 허용하기](public-api-clients.md#다른-출처의-화면에-허용하기) |
| 관리자 챗봇과 방문자 AI 활성화하기 | 설정 `kasl.ai.admin-assistant`, `kasl.ai.visitor-assistant` | `application.yaml` | [AI](modules.md#ai-kasl-ai) |
| 기능에서 AI 작업 실행하기 | `AiTask`, `AiGateway` | 없음 | [AI](modules.md#ai-kasl-ai) |
| AI가 사이트의 자료로 답하게 하기 | `AiTool`, `AiTools` | `clubroom` | [대화에 사이트의 도구 더하기](modules.md#대화에-사이트의-도구-더하기-aitool) |

## 이 버전에서 할 수 없는 일

| 하려는 일 | 대신할 수 있는 것 |
| --- | --- |
| 결제 창이 POST로 돌아오는 주소 | 주문·결제 모듈의 결제창은 GET과 POST를 모두 받습니다. 결제를 직접 구현하는 사이트에는 없으므로 결제 창이 GET으로 돌아오게 설정합니다 |
| 기능이 만든 API에서 2MB보다 큰 요청 본문 받기(앞단에 경로 추가하기) | 큰 본문은 악성 코드 검사, 형식 확인, 용량 제한을 갖춘 코어와 회원 모듈의 업로드 주소만 받습니다. 파일은 그 주소로 먼저 올리고 기능의 API에는 파일 id만 보냅니다. 위 "파일" 표를 참고합니다 |
| 이메일 주소로 회원 찾기 | 없습니다. 주소만 입력해 회원인지 알아낼 수 있게 됩니다. 초대는 [이메일 주소로 초대하기](member-mail.md#이메일-주소로-초대하기)로 만듭니다 |
| 비회원이 폼에 파일 첨부하기 | 폼에는 글만 받고, 파일은 담당자의 이메일로 받도록 안내합니다 |
| 대시보드에 사이트의 현황 카드 추가하기 | 기능의 관리자 화면에 두고, 챙길 일이면 [점검 알림](README.md#점검-알림)으로 알립니다 |
| 가입하는 순간 사이트의 처리 실행하기 | 회원의 행이 없을 때 기본값으로 다루고, 회원이 그 기능을 처음 사용할 때 행을 만듭니다 |
