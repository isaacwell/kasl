/**
 * 기본 화면 레이아웃(`@isaacwell/kasl/site-ui`)의 문구. 사이트가 덮어쓰지 않은 배치·부품·기본 페이지가 쓴다.
 * 사이트 이름과 푸터의 주소·연락처는 사이트 값이라 여기에 없다(`defineSite({ name, footer })`).
 */
export const koSiteUi = {
  'kasl.shell.nav.label': '주 메뉴',
  'kasl.shell.nav.toggle': '메뉴',
  'kasl.shell.notice.result': '처리 결과 안내',
  'kasl.shell.notice.language': '제공 언어 안내',
  'kasl.shell.language.label': '언어',
  // 공개 화면의 "선명하게"(대비 높이기). 관리자 화면의 같은 선택과 문구를 맞춘다
  'kasl.shell.contrast.label': '선명하게',
  'kasl.shell.contrast.on': '선명하게 보기를 활성화했습니다.',
  'kasl.shell.contrast.off': '선명하게 보기를 비활성화했습니다.',
  'kasl.shell.footer.privacy': '개인정보 처리방침',
  'kasl.shell.siteMap.privacyRequest': '개인정보 열람·정정·삭제·처리정지 요구',
  // 사이트맵 페이지 (`/site-map`, 2.4.5 여러 방법). 검색엔진용 `sitemap.xml`과 다른, 방문자가 읽는 페이지다
  'kasl.shell.siteMap.title': '사이트맵',
  'kasl.shell.siteMap.description': '이 사이트의 모든 메뉴와 페이지를 한 화면에 모아 표시합니다.',
  'kasl.shell.siteMap.lead': '주 메뉴의 모든 항목과 그 밖의 페이지를 한곳에 모았습니다.',
  'kasl.shell.siteMap.more': '그 밖의 페이지',
  'kasl.shell.notFound.title': '페이지를 찾을 수 없습니다',
  'kasl.shell.notFound.body': '주소가 변경되었거나 삭제된 페이지입니다.',
  'kasl.shell.notFound.pendingTitle': '준비 중인 페이지입니다',
  'kasl.shell.notFound.pending': '메뉴에는 있지만 아직 내용이 등록되지 않았습니다.',
  'kasl.shell.notFound.home': '첫 화면으로 가기',
  'kasl.shell.attachments.title': '첨부 파일',
  'kasl.shell.tags.label': '태그',
  'kasl.shell.popupZone.title': '알림',

  // 기본 첫 화면: 사이트가 `/` 라우트를 아직 두지 않았을 때 보인다
  'kasl.shell.home.title': '첫 화면',
  'kasl.shell.home.description': '사이트의 첫 화면입니다.',
  'kasl.shell.home.lead': '사이트를 찾아 주셔서 고맙습니다.',
  'kasl.shell.home.welcome.title': '어서 오세요',
  'kasl.shell.home.welcome.body': '홈페이지를 방문해 주셔서 감사합니다.',

  // 스타일 가이드 (개발 서버에서만 열린다)
  'kasl.shell.styleguide.title': '스타일 가이드',
  'kasl.shell.styleguide.description': '이 사이트의 토큰과 공개 화면 부품을 한 화면에 표시합니다.',
  'kasl.shell.styleguide.lead':
    '현재 토큰 값으로 그린 부품입니다. 개발 서버에서만 열리고 배포하는 빌드에는 들어가지 않습니다.',
  'kasl.shell.styleguide.colors': '색 토큰',
  'kasl.shell.styleguide.colors.sample': '가나다 Aa 123',
  'kasl.shell.styleguide.type': '글자',
  'kasl.shell.styleguide.type.heading': '제목 글자',
  'kasl.shell.styleguide.type.body': '본문 글자입니다. 읽기 좋은 너비와 줄 간격을 확인합니다.',
  'kasl.shell.styleguide.type.muted': '보조 글자 (날짜, 도움말)',
  'kasl.shell.styleguide.type.link': '글 안의 링크',
  'kasl.shell.styleguide.controls': '누르는 요소와 입력란',
  'kasl.shell.styleguide.controls.primary': '기본 버튼',
  'kasl.shell.styleguide.controls.subtle': '보조 버튼',
  'kasl.shell.styleguide.controls.input': '입력란',
  'kasl.shell.styleguide.controls.invalid': '오류가 난 입력란',
  'kasl.shell.styleguide.controls.invalidMessage': '오류 안내는 색만이 아니라 글로 알립니다.',
  'kasl.shell.styleguide.states': '상태 화면',
  'kasl.shell.styleguide.pagination': '페이지 이동',
  'kasl.shell.styleguide.slots': '이미지 슬롯',
  'kasl.shell.styleguide.slots.caption': '이미지 슬롯의 표시 너비와 사본 너비',
  'kasl.shell.styleguide.slots.name': '이름',
  'kasl.shell.styleguide.slots.displayWidth': '표시 너비',
  'kasl.shell.styleguide.slots.variants': '사본 너비',
  'kasl.shell.styleguide.slots.aspect': '비율',
  'kasl.shell.styleguide.slots.anyAspect': '자유',
  'kasl.shell.styleguide.components': '기본 UI 부품',
  'kasl.shell.styleguide.components.lead':
    '관리자 화면과 같은 부품(@isaacwell/kasl/ui)을 이 사이트의 토큰으로 그렸습니다.',
  'kasl.shell.styleguide.components.q1': '모임은 언제 하나요?',
  'kasl.shell.styleguide.components.a1': '매달 둘째 토요일 오후 2시에 모입니다.',
  'kasl.shell.styleguide.components.q2': '누구나 참석할 수 있나요?',
  'kasl.shell.styleguide.components.a2': '네, 미리 신청하지 않아도 참석할 수 있습니다.',
  'kasl.shell.styleguide.components.tabs': '안내',
  'kasl.shell.styleguide.components.tab1': '소개',
  'kasl.shell.styleguide.components.panel1': '지역 주민이 함께 꾸리는 모임입니다.',
  'kasl.shell.styleguide.components.tab2': '오시는 길',
  'kasl.shell.styleguide.components.panel2': '시청역 4번 출구에서 5분 걸으면 됩니다.',
  'kasl.shell.styleguide.components.confirm.open': '확인 대화상자 열기',
  'kasl.shell.styleguide.components.confirm.title': '글을 삭제할까요?',
  'kasl.shell.styleguide.components.confirm.body':
    '삭제한 글은 되돌릴 수 없습니다. 샘플이라 실제로 삭제하지는 않습니다.',
  'kasl.shell.styleguide.components.confirm.action': '삭제',
  // 글을 쓰는 폼의 개인정보 노출 경고 (보호법 제34조의2 ①). 찾은 값 자체는 보이지 않는다
  'kasl.shell.exposure.title': '개인정보가 들어 있는 것 같습니다',
  'kasl.shell.exposure.body':
    '아래 값은 주민등록번호, 계좌번호처럼 다른 사람에게 표시되면 안 되는 개인정보일 수 있습니다. 등록하면 이 글을 보는 사람 모두에게 공개됩니다. 삭제하거나 일부를 *로 변경한 뒤 등록해 주세요.',
  'kasl.shell.exposure.finding': '{field}: {kind} {count}건',
  'kasl.shell.exposure.finding.list': '{field}: {kind} {count}건(명단으로 보임)',
  'kasl.shell.exposure.field.title': '제목',
  'kasl.shell.exposure.field.body': '본문',
  'kasl.shell.exposure.kind.RESIDENT_NUMBER': '주민등록번호',
  'kasl.shell.exposure.kind.FOREIGNER_NUMBER': '외국인등록번호',
  'kasl.shell.exposure.kind.PASSPORT_NUMBER': '여권번호',
  'kasl.shell.exposure.kind.DRIVER_LICENSE': '운전면허번호',
  'kasl.shell.exposure.kind.CARD_NUMBER': '카드번호',
  'kasl.shell.exposure.kind.ACCOUNT_NUMBER': '계좌번호',
  'kasl.shell.exposure.kind.PHONE': '전화번호',
  'kasl.shell.exposure.kind.EMAIL': '이메일 주소',
  'kasl.shell.exposure.fix': '수정',
  'kasl.shell.exposure.proceed': '그대로 등록',
  // 개인정보 노출로 가린 글: 작성자에게만 보이는 안내
  'kasl.shell.exposureHidden.title': '개인정보 노출 우려로 숨김 처리된 글입니다',
  'kasl.shell.exposureHidden.body':
    '아래 내용이 다른 사람에게 표시되면 안 되는 개인정보로 보여 관리자가 이 글을 숨김 처리했습니다. 지금은 작성자만 볼 수 있습니다.',
  'kasl.shell.exposureHidden.fix':
    '해당 내용을 삭제하거나 일부를 *로 가려 수정해 주세요. 수정한 글은 관리자가 확인한 뒤 다시 표시됩니다.',
  'kasl.shell.exposureHidden.edited':
    '수정한 글을 관리자가 확인하고 있습니다. 수정한 글은 관리자가 확인한 뒤 다시 표시됩니다.',
} as const;
