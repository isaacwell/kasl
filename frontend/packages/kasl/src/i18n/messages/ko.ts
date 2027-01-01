import { defineMessages } from '../dictionary.ts';
import { koAuth } from './ko.auth.ts';
import { koForms } from './ko.forms.ts';
import { koParts } from './ko.parts.ts';
import { koSite } from './ko.site.ts';
import { koTerms } from './ko.terms.ts';

/**
 * 코어 화면 문구의 기준 사전(한국어).
 * 키는 `kasl.<영역>.<이름>`. 문구를 더할 때는 여기에 먼저 적고 다른 언어 사전에 같은 키를 채운다.
 */
export const ko = defineMessages({
  'kasl.title.format': '{page} - {site}',

  'kasl.route.loading': '불러오는 중',
  'kasl.route.error': '오류',
  'kasl.route.notFound': '페이지를 찾을 수 없습니다',
  'kasl.route.failed.title': '화면을 표시하지 못했습니다',
  'kasl.route.failed.body':
    '새로 고침해 보세요. 계속되면 사이트 운영 담당자에게 언제, 어느 화면에서 그랬는지 알려 주세요.',
  'kasl.route.failed.reload': '새로 고침',
  'kasl.route.failed.home': '첫 화면으로 가기',
  'kasl.route.failed.dashboard': '대시보드로 가기',
  'kasl.route.titlePage': '{title} {page}페이지',
  // 검색 결과 목록의 제목. 서버의 `kasl.web.title.search`·`search-page`와 같다
  'kasl.route.titleSearch': "'{query}' 검색 결과 - {title}",
  'kasl.route.titleSearchPage': "'{query}' 검색 결과 {page}페이지 - {title}",

  // 제공하지 않는 언어로 왔다가 옮겨 온 화면의 안내. {languages}는 그 언어로 적은 언어 이름 목록
  'kasl.locale.onlyIn': '이 페이지는 {languages}로만 제공됩니다',

  // 이메일의 링크로 여는 화면을 새로 고쳤을 때(토큰은 메모리에만 있다). 링크는 아직 쓸 수 있으므로 "쓸 수 없는 링크"라고 하지 않는다
  'kasl.link.reopen':
    '이메일의 링크로 여는 화면입니다. 화면을 새로 고쳤거나 주소만 복사해 열면 링크의 정보가 없어 이어서 할 수 없습니다. 받은 이메일의 링크를 다시 눌러 주세요. 기한이 지나지 않았고 아직 사용하지 않은 링크는 다시 열 수 있습니다.',

  // 시스템 점검 예정 안내. 시각(<time>) 앞뒤의 글을 나눠 적는다: {시작}·{끝} 자리에 시각이 들어간다
  'kasl.maintenanceNotice.label': '시스템 점검 안내',
  'kasl.maintenanceNotice.upcoming': '시스템 점검 예정:',
  'kasl.maintenanceNotice.period.before': '',
  'kasl.maintenanceNotice.period.middle': '부터 ',
  'kasl.maintenanceNotice.period.after': '까지 사이트를 이용할 수 없습니다.',
  'kasl.maintenanceNotice.ongoing': '시스템 점검 중:',
  'kasl.maintenanceNotice.until.before': '',
  'kasl.maintenanceNotice.until.after':
    '까지 점검할 예정입니다. 그동안 사이트를 이용하기 어려울 수 있습니다.',
  'kasl.maintenanceNotice.reason': '점검 내용:',

  // 웹 접근성 품질인증 마크. 인증기관과 유효기간은 그림 안에만 두지 않고 대체 텍스트와 글로도 알린다(시행령 별표 3)
  'kasl.accessibilityMark.alt':
    '웹 접근성 품질인증 마크 (인증기관 {certifier}, 유효기간 {expiresOn}까지)',
  'kasl.accessibilityMark.certifier': '인증기관',
  'kasl.accessibilityMark.period': '유효기간',
  'kasl.accessibilityMark.periodValue': '{from} ~ {to}',
  'kasl.accessibilityMark.scope': '인증 범위',

  // 파는 사이트의 푸터에 표시하는 사업자 정보와 구매안전서비스(전자상거래법 제10조 ①, 제13조 ①)
  'kasl.businessInfo.label': '사업자 정보',
  'kasl.businessInfo.tradeName': '상호',
  'kasl.businessInfo.representative': '대표자',
  'kasl.businessInfo.address': '주소',
  'kasl.businessInfo.complaintAddress': '불만을 처리하는 곳',
  'kasl.businessInfo.phone': '전화',
  'kasl.businessInfo.email': '전자우편',
  'kasl.businessInfo.registrationNumber': '사업자등록번호',
  'kasl.businessInfo.check': '사업자정보 확인',
  'kasl.businessInfo.mailOrder': '통신판매업 신고',
  'kasl.businessInfo.mailOrder.exempt': '신고 면제 대상',
  'kasl.businessInfo.hostingProvider': '호스팅서비스 제공자',
  'kasl.businessInfo.safety': '구매안전서비스',
  'kasl.businessInfo.safety.body':
    '무통장 입금이나 계좌이체처럼 신용카드가 아닌 방법으로 결제할 때 구매안전서비스의 이용을 선택할 수 있습니다.',
  'kasl.businessInfo.safety.provider': '제공 사업자',
  'kasl.businessInfo.safety.registration': '전자금융업 등록번호',
  'kasl.businessInfo.safety.check': '가입 사실 확인',
  'kasl.businessInfo.safety.fss':
    '제공 사업자가 전자금융업에 등록했는지 금융감독원 웹사이트에서 확인할 수 있습니다.',

  'kasl.theme.label': '화면 모드',
  'kasl.theme.light': '밝게',
  'kasl.theme.dark': '어둡게',
  'kasl.theme.system': '기기 설정',
  'kasl.theme.changed': '화면 모드를 변경했습니다: {theme}',

  // 접근성 공통
  'kasl.a11y.skipToMain': '본문 바로가기',
  'kasl.a11y.newWindow': '새 창',
  'kasl.a11y.required': '필수',
  'kasl.a11y.optional': '선택',
  'kasl.switch.on': '사용',
  'kasl.switch.off': '사용 안 함',

  // headless 부품
  'kasl.leave.title': '아직 마치지 않은 내용이 있습니다',
  'kasl.leave.stay': '계속 작성',
  'kasl.leave.leave': '나가기',
  'kasl.dialog.close': '닫기',
  'kasl.dialog.cancel': '취소',
  'kasl.pagination.label': '페이지 이동',
  'kasl.pagination.previous': '이전 페이지',
  'kasl.pagination.next': '다음 페이지',
  'kasl.pagination.page': '{page}페이지',
  'kasl.pagination.current': '현재 페이지, {page}페이지',
  'kasl.carousel.roledescription': '슬라이드 쇼',
  'kasl.carousel.slide': '슬라이드',
  'kasl.carousel.stop': '자동 넘김 정지',
  'kasl.carousel.start': '자동 넘김 시작',
  'kasl.carousel.previous': '이전',
  'kasl.carousel.next': '다음',
  'kasl.carousel.position': '{current} / {total}',
  // 기본 UI (`@isaacwell/kasl/ui`)
  'kasl.tone.info': '안내',
  'kasl.tone.success': '완료',
  'kasl.tone.warning': '주의',
  'kasl.tone.error': '오류',
  'kasl.notice.dismiss': '알림 닫기',
  'kasl.breadcrumb.label': '현재 위치',
  // 날짜 입력란과 수 입력란의 범위. min·max는 그 언어의 표기로 바꾼 날짜나 수
  'kasl.date.invalid': '연도, 월, 일을 모두 입력해 주세요. 달력에 있는 날짜여야 합니다.',
  'kasl.date.range': '{min}부터 {max}까지 입력할 수 있습니다.',
  'kasl.date.range.min': '{min}부터 입력할 수 있습니다.',
  'kasl.date.range.max': '{max}까지 입력할 수 있습니다.',
  'kasl.date.outOfRange': '{min}부터 {max}까지의 날짜를 입력해 주세요.',
  'kasl.date.outOfRange.min': '{min}이나 그 뒤의 날짜를 입력해 주세요.',
  'kasl.date.outOfRange.max': '{max}이나 그 앞의 날짜를 입력해 주세요.',
  'kasl.number.range': '{min}부터 {max}까지 입력할 수 있습니다.',
  'kasl.number.range.min': '{min} 이상의 수를 입력할 수 있습니다.',
  'kasl.number.range.max': '{max} 이하의 수를 입력할 수 있습니다.',
  'kasl.number.outOfRange': '{min}부터 {max}까지의 수를 입력해 주세요.',
  'kasl.number.outOfRange.min': '{min} 이상의 수를 입력해 주세요.',
  'kasl.number.outOfRange.max': '{max} 이하의 수를 입력해 주세요.',
  // 수 입력 칸(NumberField)에 받지 않는 글자를 넣었을 때
  'kasl.number.only': '숫자만 입력할 수 있습니다.',
  'kasl.number.only.negative': '숫자와 맨 앞의 빼기 기호(-)만 입력할 수 있습니다.',
  'kasl.number.only.decimal': '숫자와 소수점(.)만 입력할 수 있습니다.',
  'kasl.number.only.negativeDecimal': '숫자, 소수점(.), 맨 앞의 빼기 기호(-)만 입력할 수 있습니다.',
  'kasl.number.invalid': '소수점(.)이나 빼기 기호(-)가 없는 숫자로 입력해 주세요.',
  'kasl.number.invalid.negative':
    '소수점(.)이 없는 숫자로 입력해 주세요. 빼기 기호(-)는 맨 앞에 한 번만 입력할 수 있습니다.',
  'kasl.number.invalid.decimal':
    '빼기 기호(-)가 없는 숫자로 입력해 주세요. 소수점(.)은 한 번만 입력할 수 있습니다.',
  'kasl.number.invalid.negativeDecimal':
    '소수점(.)은 한 번만, 빼기 기호(-)는 맨 앞에 한 번만 입력할 수 있습니다.',
  'kasl.number.maxDigits': '숫자는 {max}자리까지 입력할 수 있습니다.',
  'kasl.spinbutton.increase': '{label} 늘리기',
  'kasl.spinbutton.decrease': '{label} 줄이기',
  'kasl.feed.more': '더 보기',
  'kasl.popupZone.showAll': '{title} 전체 보기',
  'kasl.image.longDescription': '이미지 내용 글로 보기',
  'kasl.image.asText': '글로 보기',
  'kasl.image.textTitle': '이미지 내용',
  'kasl.gallery.open': '{name} 크게 보기',
  'kasl.gallery.photo': '사진 {index}',
  'kasl.gallery.dialogTitle': '사진 크게 보기',
  'kasl.gallery.previous': '이전 사진',
  'kasl.gallery.next': '다음 사진',
  'kasl.media.pause': '동영상 정지',
  'kasl.media.play': '동영상 재생',
  'kasl.form.errorSummary':
    '입력한 내용에 오류가 {count}개 있습니다. 첫 번째 오류 항목으로 이동했습니다.',
  // 글자 수 (TextField·TextAreaField의 maxLength). value는 보이는 수(화면 낭독기에 숨김), limit는 칸의 설명,
  // near·over·within은 입력 중 단계를 넘을 때만 알린다(headless useCharacterCount)
  'kasl.form.count.value': '{length}/{max}',
  'kasl.form.count.limit': '최대 {max}자까지 입력할 수 있습니다.',
  'kasl.form.count.near': '{remaining}자 남았습니다.',
  'kasl.form.count.over': '{max}자를 {over}자 넘었습니다. {over}자를 줄여 주세요.',
  'kasl.form.count.within': '이제 {max}자 안입니다.',
  // 칸의 보조 도움말을 여는 (?) 버튼의 이름과 법 근거 안내
  'kasl.form.moreHelp': '{label} 도움말',
  'kasl.form.basis': '관련 법령',
  'kasl.form.basis.of': '{subject}의 관련 법령',
  'kasl.form.basis.law': '「{law}」 {article}',
  'kasl.form.basis.source': '국가법령정보센터에서 「{law}」 원문 보기',
  // 선택과 떠 있는 요소
  'kasl.combobox.showOptions': '선택지 보기',
  'kasl.combobox.results': '검색 결과 {count}개',
  'kasl.combobox.noResults': '검색 결과가 없습니다',

  // 세션
  'kasl.session.notice': '입력이 없어 {minutes}분 뒤 자동으로 로그아웃됩니다.',
  'kasl.session.warningTitle': '곧 로그아웃됩니다',
  'kasl.session.extended': '로그인 시간을 연장했습니다.',
  'kasl.session.extendFailed': '연장하지 못했습니다. 인터넷 연결을 확인하고 다시 눌러 주세요.',
  // 로그인 뒤 머리글의 남은 시간과 [연장]
  'kasl.session.countdown': '자동 로그아웃까지 {minutes}분',
  'kasl.session.countdownExtend': '연장',
  'kasl.session.expiredTitle': '로그아웃되었습니다',
  'kasl.session.login': '로그인 화면으로',

  'kasl.state.loading': '불러오는 중',
  'kasl.state.errorTitle': '내용을 불러오지 못했습니다',
  'kasl.state.errorBody': '잠시 뒤 다시 시도해 주세요. 계속되면 운영 담당자에게 알려 주세요.',
  'kasl.state.retry': '다시 시도',
  'kasl.state.backToList': '목록으로 돌아가기',
  'kasl.state.notFoundTitle': '찾을 수 없습니다',
  'kasl.state.notFoundBody':
    '삭제되었거나 휴지통으로 이동되었을 수 있습니다. 목록에서 다시 찾아 주세요.',
  'kasl.state.forbiddenTitle': '열람 권한이 없습니다',
  'kasl.state.forbiddenBody':
    '이 내용에 대한 열람 권한이 없습니다. 필요하면 최고관리자에게 권한을 요청해 주세요.',
  'kasl.state.networkBody': '인터넷 연결을 확인한 뒤 다시 시도해 주세요.',
  'kasl.state.errorBodyTrace':
    '잠시 뒤 다시 시도해 주세요. 계속되면 운영 담당자에게 이 번호를 알려 주세요: {traceId}',

  // 이메일로 받은 6자리 인증 코드를 넣는 단계(`site/code-step.tsx`). 회원 가입·이메일 변경과 비회원 댓글이 함께 쓴다
  'kasl.code.label': '인증 코드 (숫자 6자리)',
  'kasl.code.help':
    '이메일로 받은 숫자 6자리를 입력하거나 붙여 넣어 주세요. 이 브라우저에서만 사용할 수 있습니다.',
  'kasl.code.sent':
    '{email} 주소로 인증 코드를 보냈습니다. 이메일이 오지 않으면 스팸함을 확인하거나 코드를 다시 받아 주세요.',
  'kasl.code.timeLeft': '코드는 {time}까지 사용할 수 있습니다(약 {minutes}분 남음).',
  'kasl.code.expiredTime':
    '인증 코드의 기한이 지났습니다. [코드 다시 받기]를 눌러 새 코드를 받아 주세요.',
  'kasl.code.submit': '확인',
  'kasl.code.resend': '코드 다시 받기',
  'kasl.code.resent': '{email} 주소로 새 코드를 보냈습니다. 앞서 받은 코드는 사용할 수 없습니다.',
  'kasl.code.changeEmail': '이메일 주소 변경',
  'kasl.code.extend': '시간 연장',
  'kasl.code.extendHelp':
    '시간이 모자라면 [시간 연장]을 눌러 같은 코드를 지금부터 10분 동안 사용할 수 있습니다(남은 연장 {count}번).',
  'kasl.code.extendNone':
    '이 코드는 더 연장할 수 없습니다. 시간이 모자라면 [코드 다시 받기]를 눌러 새 코드를 받아 주세요.',
  'kasl.code.extended': '시간을 연장했습니다. 코드는 {time}까지 사용할 수 있습니다.',
  'kasl.code.notice':
    '인증 코드를 입력할 수 있는 시간이 {minutes}분 남았습니다. [시간 연장]으로 늘릴 수 있습니다.',
  'kasl.code.noticeNoExtend':
    '인증 코드를 입력할 수 있는 시간이 {minutes}분 남았습니다. 더 연장할 수 없으니 시간이 모자라면 [코드 다시 받기]를 눌러 주세요.',
  'kasl.code.warningTitle': '인증 코드 입력 시간이 곧 끝납니다',
  'kasl.code.warningBody':
    '코드는 {time}까지 사용할 수 있습니다. [시간 연장]을 누르면 같은 코드를 지금부터 10분 동안 사용할 수 있습니다(남은 연장 {count}번).',
  'kasl.code.warningBodyNoExtend':
    '코드는 {time}까지 사용할 수 있습니다. 이 코드는 더 연장할 수 없으니 시간이 모자라면 [코드 다시 받기]를 눌러 새 코드를 받아 주세요.',
  'kasl.code.close': '닫기',
  'kasl.code.error.digits': '인증 코드는 숫자 6자리입니다. 이메일의 코드를 다시 확인해 주세요.',
  'kasl.code.error.wrong': '인증 코드가 맞지 않습니다. 이메일의 코드를 다시 확인해 주세요.',
  'kasl.code.error.extensionLimit':
    '이 인증 코드는 더 연장할 수 없습니다. [코드 다시 받기]를 눌러 새 코드를 받아 주세요.',
  'kasl.code.error.expired':
    '사용할 수 있는 인증 코드가 없습니다. [코드 다시 받기]를 눌러 새 코드를 받아 주세요.',

  // AI 도움 표시. 코어의 콘텐츠 속성이라 게시판과 사이트 기능의 공개 상세가 함께 쓴다
  'kasl.aiAssist.public.WRITING': 'AI 작성 보조: AI의 도움을 받아 작성한 글입니다.',
  'kasl.aiAssist.public.TRANSLATION':
    'AI 번역: AI가 번역한 글입니다. 원문과 뜻이 다를 수 있습니다.',

  // 영역별 파일. 관리자 화면만 쓰는 문구는 `admin/messages`에, 선택 모듈(게시판·회원·AI)의 문구는
  // 그 모듈의 `messages`에 있다
  ...koAuth,
  ...koForms,
  ...koParts,
  ...koSite,
  ...koTerms,
});
