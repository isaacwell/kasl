import { defineMessages } from '../../i18n/dictionary.ts';
import { koAuthAdmin } from './ko.auth.ts';
import { koAccount } from './ko.account.ts';
import { koManage } from './ko.manage.ts';
import { koUpload } from './ko.upload.ts';
import { koEditorAll } from '../../editor/messages/ko.ts';
import { koContent } from './ko.content.ts';
import { koFormsAdmin } from './ko.forms.ts';
import { koReview } from './ko.review.ts';
import { koAuditChecks } from './ko.audit-checks.ts';
import { koTermsAdmin } from './ko.terms.ts';
import { koWorkHours } from './ko.work-hours.ts';
import { koLaunch } from './ko.launch.ts';
import { koTranslationAdmin } from './ko.translation.ts';
import { koSiteAdmin } from './ko.site.ts';
import { koSales } from './ko.sales.ts';
import { koPolicyHelper } from './ko.policy-helper.ts';
import { koPrivacyRequests } from './ko.privacy-requests.ts';
import { koIncidentNotice } from './ko.incident-notice.ts';
import { koMailCheck } from './ko.mail-check.ts';
import { koIntrusionIncidents } from './ko.intrusion-incidents.ts';
import { koPrivacyIncidents } from './ko.privacy-incidents.ts';
import { koPrivacyProvisions } from './ko.privacy-provisions.ts';
import { koExposure } from './ko.exposure.ts';
import { koDataSubjects } from './ko.data-subjects.ts';
import { koTargetPicker } from './ko.target-picker.ts';

/**
 * 관리자 화면(에디터 포함)만 쓰는 코어 문구의 기준 사전(한국어). 관리자 묶음에만 들어간다.
 * 선택 모듈(게시판·회원·AI)의 관리자 화면 문구는 그 모듈의 `admin/messages`에 있다.
 * 공개 화면도 쓰는 문구는 `i18n/messages/ko.ts`에 둔다. 키는 `kasl.<영역>.<이름>`. 문구를 더할 때는 여기에 먼저 적고 다른 언어 사전에 같은 키를 채운다.
 */
export const koAdmin = defineMessages({
  'kasl.session.warningBody':
    '입력이 없어 {minutes}분 뒤 자동으로 로그아웃됩니다. 계속하려면 [계속 작업]을 눌러 주세요.',
  'kasl.session.continue': '계속 작업',
  'kasl.session.expiredBody': '오랫동안 입력이 없어 로그아웃되었습니다. 다시 로그인해 주세요.',

  // 관리자 화면
  'kasl.admin.name': '관리자',
  'kasl.admin.nav.label': '관리자 메뉴',
  'kasl.admin.nav.toggle': '메뉴',
  'kasl.admin.nav.site': '사이트 기능',
  // 메뉴 묶음. 묶음 이름은 접고 펴는 버튼의 이름이기도 하다
  'kasl.admin.nav.group.content': '콘텐츠',
  'kasl.admin.nav.group.engagement': '소통·접수',
  'kasl.admin.nav.group.privacy': '개인정보',
  'kasl.admin.nav.group.security': '보안·점검',
  'kasl.admin.nav.group.settings': '설정',
  // 메뉴가 창 높이를 넘을 때 아래에 더 있음을 알리는 버튼
  'kasl.admin.nav.more': '메뉴 더 보기',
  // 본문 오른쪽의 곁 패널
  'kasl.admin.sidePanel.close': '{title} 닫기',
  'kasl.admin.sidePanel.resize': '{title} 너비 조절',
  'kasl.admin.sidePanel.width': '너비 {width}픽셀',
  'kasl.admin.sidePanel.body': '{title} 내용',
  'kasl.admin.sidePanel.keys':
    '{keys}로 이 패널과 본문 사이를 오가고, 패널 안에서 Esc로 닫습니다. 메뉴를 옮겨도 패널은 그대로입니다.',
  'kasl.admin.sidePanel.keys.narrow':
    '{keys}나 Esc로 닫고 본문으로 돌아갑니다. 닫아도 내용은 남아 있습니다.',
  // 보기 설정의 "선명하게". 색 테마(밝게·어둡게)와 따로 고른다
  'kasl.admin.contrast.label': '선명하게 (대비 높이기)',
  'kasl.admin.contrast.help': '보조 글자와 테두리를 진하게 합니다.',
  'kasl.admin.contrast.help.more':
    '비활성화하면 기기의 대비 설정을 따릅니다. 이 브라우저에만 저장됩니다.',
  'kasl.law.pipa': '개인정보 보호법',
  'kasl.law.pipa.article': '「개인정보 보호법」 {article}',
  'kasl.law.pipaDecree': '개인정보 보호법 시행령',
  'kasl.law.networkAct': '정보통신망 이용촉진 및 정보보호 등에 관한 법률',
  'kasl.law.networkActDecree': '정보통신망 이용촉진 및 정보보호 등에 관한 법률 시행령',
  'kasl.law.copyrightAct': '저작권법',
  'kasl.law.copyrightDecree': '저작권법 시행령',
  'kasl.law.copyrightRule': '저작권법 시행규칙',
  'kasl.law.digitalInclusionDecree': '디지털포용법 시행령',
  'kasl.law.telecomBusinessDecree': '전기통신사업법 시행령',
  'kasl.law.telecomBusinessAct': '전기통신사업법',
  'kasl.law.ecommerceAct': '전자상거래 등에서의 소비자보호에 관한 법률',
  'kasl.law.digitalInclusionAct': '디지털포용법',
  'kasl.law.electronicFinanceAct': '전자금융거래법',
  'kasl.law.electionAct': '공직선거법',
  'kasl.law.civilAct': '민법',
  'kasl.law.criminalProcedureAct': '형사소송법',
  'kasl.law.youthSexProtectionAct': '아동·청소년의 성보호에 관한 법률',
  'kasl.law.sexualCrimesAct': '성폭력범죄의 처벌 등에 관한 특례법',
  'kasl.law.broadcastCommissionDecree': '방송미디어통신위원회의 설치 및 운영에 관한 법률 시행령',
  'kasl.law.publicHolidays': '관공서의 공휴일에 관한 규정',
  'kasl.law.safetyStandard': '개인정보의 안전성 확보조치 기준',
  'kasl.download.personalData.subject': '받은 파일의 관리',
  'kasl.download.personalData.care':
    '받은 파일에는 개인정보가 들어 있습니다. 안전한 곳에 보관하고 사용한 뒤에는 삭제합니다.',
  'kasl.download.personalData.care.basis.article': '제12조 ②',
  'kasl.download.personalData.care.basis.summary':
    '개인정보처리자는 개인정보가 담긴 종이 인쇄물, 개인정보를 복사한 외부 저장매체 등 개인정보의 출력·복사물을 안전하게 관리하기 위해 필요한 안전조치를 해야 합니다.',
  'kasl.law.privacyGuideline': '표준 개인정보 보호지침',
  'kasl.law.communicationsReviewRule': '정보통신에 관한 심의규정',
  'kasl.law.illegalFilmStandard': '불법촬영물등 유통방지를 위한 기술적·관리적 조치 기준',
  'kasl.admin.contrast.on': '선명하게 보기를 활성화했습니다.',
  'kasl.admin.contrast.off': '선명하게 보기를 비활성화했습니다.',
  'kasl.admin.dashboard.title': '대시보드',
  'kasl.admin.dashboard.description':
    '처리할 일과 사이트 현황을 모아 표시하는 첫 화면입니다. [지금 처리]를 누르면 그 일을 하는 화면으로 갑니다. [나중에]를 눌러도 다음에 로그인하면 다시 표시됩니다.',
  // 전체 메뉴 (WCAG 2.4.5 여러 방법): 메뉴 말고 화면을 찾는 둘째 길
  'kasl.admin.allMenus.title': '전체 메뉴',
  // 머리글의 공개 홈페이지 링크(새 창). 관리자 화면과 홈페이지를 오가며 확인한다
  'kasl.admin.homepage': '홈페이지 보기',
  'kasl.admin.allMenus.description':
    '내가 사용할 수 있는 모든 화면을 묶음별로 펼쳐 표시합니다. 메뉴에서 접어 둔 묶음도 여기에는 모두 표시됩니다.',
  'kasl.admin.menuHint.popupZone':
    '방문자 화면의 정해진 자리에 게시 기간을 정해 공지를 표시합니다.',
  'kasl.admin.menuHint.redirects':
    '옛 주소로 들어온 방문자를 새 주소로 이어 줍니다. 주소를 변경하는 기능이 대부분 자동으로 추가합니다.',
  'kasl.admin.menuHint.privacyRequests':
    '회원·방문자 본인이 전화·이메일 등으로 자기 개인정보의 열람·정정·삭제를 요구했을 때 기록합니다. 요구가 있을 때만 사용합니다.',
  'kasl.admin.menuHint.exposure':
    '등록된 글과 댓글에서 주민등록번호처럼 공개되면 안 되는 값을 밤마다 찾아 표시합니다.',
  'kasl.admin.menuHint.forms':
    '방문자가 문의 등 공개 폼으로 보낸 내용을 확인하고 처리 상태를 기록합니다.',
  'kasl.admin.menuHint.accounts': '관리자를 초대하고 계정마다 역할과 사용 기한을 정합니다.',
  'kasl.admin.menuHint.roles': '메뉴마다 조회·수정 등 무엇을 할 수 있는지 묶은 역할을 관리합니다.',
  'kasl.admin.menuHint.audit':
    '관리자가 한 작업과 접속의 기록입니다. 수정하거나 삭제할 수 없습니다.',
  'kasl.admin.menuHint.review':
    '접속기록 점검, 권한 점검처럼 정기적으로 하는 점검입니다. 점검할 시기가 되면 대시보드가 알립니다.',
  'kasl.admin.menuHint.access':
    '관리자 화면에 들어올 수 있는 곳(IP 주소)을 제한하거나 문제를 일으키는 접속을 차단합니다. 필요할 때만 사용합니다.',
  'kasl.admin.menuHint.privacyIncidents':
    '개인정보가 유출되었거나 그럴 가능성을 알았을 때 통지·신고 기한을 확인하고 기록합니다. 사고가 났을 때만 사용합니다.',
  'kasl.admin.menuHint.intrusionIncidents':
    '해킹, 화면 변조 같은 공격을 받았을 때 신고 기한과 이용자 통지, 피해구제 사항 제출을 확인하고 기록합니다. 사고가 났을 때만 사용합니다.',
  'kasl.admin.menuHint.privacyProvisions':
    '수사기관의 요청 등으로 개인정보를 다른 곳에 제공했을 때 기록합니다. 대장은 그 기록을 법이 정한 항목대로 모은 목록입니다. 제공했을 때만 사용합니다.',
  'kasl.admin.menuHint.usageNotices':
    '아주 많은 사람의 개인정보를 다루는 곳이 그 개인정보를 어디에 이용했고 누구에게 제공했는지 정보주체에게 해마다 알리는 일입니다. 규모가 작으면 대부분 해당하지 않습니다.',
  'kasl.admin.menuHint.policy':
    '방문자에게 공개하는 개인정보 처리방침을 작성하고 시행합니다. 아동용 개인정보 안내가 필요한 사이트는 그 안내도 여기서 작성합니다.',
  'kasl.admin.menuHint.internalPlanDocuments':
    '개인정보를 안전하게 관리하려고 관리자가 지킬 내부 규칙인 내부 관리계획을 작성하고 시행합니다.',
  'kasl.admin.menuHint.retention':
    '수사기관의 보전 요청이나 분쟁처럼 자료를 삭제하면 안 될 때 자동 삭제 대상에서 일시적으로 제외합니다. 그런 일이 있을 때만 사용합니다.',
  'kasl.admin.menuHint.settings':
    '사이트 전체에 적용되는 설정입니다. 변경한 값은 감사 로그에 남습니다.',
  'kasl.admin.menuHint.maintenanceSchedule':
    '서버 작업으로 사이트를 잠시 중지할 예정이면 공개 화면과 관리자 화면의 위쪽에 미리 알립니다. 점검이 잡혔을 때만 사용합니다.',
  'kasl.admin.menuHint.legal':
    '운영 주체의 종류 등 질문의 답변을 봅니다. 이 답변에 따라 화면의 안내와 기본값이 정해집니다. 보기만 합니다.',
  'kasl.admin.menuHint.tradeRecords':
    '탈퇴한 구매자와 가입하지 않은 구매자의 끝난 거래의 기록을 검색합니다. 구매자 본인이 요청하거나 분쟁을 처리하는 경우에만 열람합니다.',
  'kasl.admin.menuHint.businessInfo':
    '방문자에게 표시할 판매자의 정보(대표자, 주소, 연락처, 사업자등록번호, 통신판매업 신고)를 입력합니다.',
  'kasl.admin.menuHint.accessibilityMark':
    '웹 접근성 품질인증을 받았을 때만 마크와 인증 정보를 입력합니다.',
  'kasl.admin.menuHint.systemInfo':
    '사이트의 버전을 봅니다. 운영 담당자나 사이트 개발자에게 문제를 문의할 때 이 값을 함께 알려 주세요.',
  'kasl.admin.menuHint.trash':
    '삭제한 글이 보관 기간 동안 모이는 곳입니다. 여기서 복구할 수 있습니다.',
  'kasl.admin.menuHint.internalPlan':
    '개인정보를 다루는 모든 관리자가 지켜야 하는, 시행 중인 내부 관리계획을 읽습니다. 작성과 시행은 최고관리자가 합니다.',

  'kasl.table.sort': '{column} 정렬',
  'kasl.table.sortedAscending': '{column} 오름차순으로 정렬했습니다.',
  'kasl.table.sortedDescending': '{column} 내림차순으로 정렬했습니다.',
  'kasl.table.ascending': '오름차순',
  'kasl.table.descending': '내림차순',
  'kasl.table.selectColumn': '선택',
  'kasl.table.scrollArea': '가로 스크롤 영역',
  'kasl.table.selectAll': '이 페이지의 모든 행 선택',
  'kasl.table.selectRow': '{name} 선택',
  'kasl.table.selectedCount': '{count}개 선택됨',
  'kasl.table.bulk.label': '선택한 항목 처리',
  'kasl.table.bulk.hint': '처리할 항목을 표에서 선택해 주세요.',
  'kasl.table.bulk.selected': '{count}개 선택함',
  'kasl.table.bulk.jump': '선택한 항목의 처리 버튼으로 이동',
  'kasl.filter.title': '검색 조건',
  'kasl.periodDownload.required': '다운로드할 기간의 시작 날짜와 끝 날짜를 입력해 주세요.',
  'kasl.periodDownload.tooLong':
    '한 번에 1년까지 다운로드할 수 있습니다. 개인정보가 한 파일에 너무 많이 담기지 않게 기간을 나눠 받아 주세요.',
  'kasl.periodDownload.done': '{name} 파일을 다운로드했습니다.',
  'kasl.filter.apply': '적용',
  'kasl.table.actionsColumn': '관리',
  'kasl.table.rowActions': '{name} 관리',
  // 종류·폼의 이름 목록을 받지 못했을 때 이름 자리에 쓴다. 키는 서로 구분하는 데만 쓰인다
  'kasl.state.nameUnavailable': '이름을 불러오지 못한 항목({key})',
  // 이름 목록은 받았지만 그 종류가 없을 때(없앤 기능의 옛 기록)
  'kasl.state.nameNotFound': '이름을 찾을 수 없는 항목({key})',
  'kasl.table.empty': '표시할 항목이 없습니다.',
  'kasl.table.pageChanged': '{page}페이지로 이동했습니다.',
  'kasl.table.pageSize': '표시 개수',
  'kasl.admin.breadcrumb': '현재 위치',
  'kasl.admin.backTo': '{parent}(으)로 돌아가기',
  'kasl.table.range': '모두 {total}건 · {from} ~ {to}번째',
  'kasl.table.pageSizeOption': '{size}개',
  'kasl.table.pageSizeChanged': '{size}개씩 표시합니다.',

  'kasl.status.draft': '임시 저장',
  'kasl.status.scheduled': '예약',
  'kasl.status.published': '공개',
  'kasl.status.hidden': '숨김',
  'kasl.status.trashed': '휴지통',
  'kasl.status.altRequested': '설명 요청',
  'kasl.status.quarantined': '격리',
  'kasl.status.locked': '잠금',

  // 색조 이름(kasl.tone.*)과 알림 닫기는 기본 UI의 `Notice`가 쓰므로 공개 사전에 있다
  'kasl.notice.region': '알림',

  // 상태 줄이 없는 동작(목록 행의 버튼 등)이 실패했을 때의 대화상자
  'kasl.failure.title': '처리하지 못했습니다',

  // 버튼 옆 상태 줄
  'kasl.action.status.dirty': '저장하지 않은 변경이 있습니다.',
  'kasl.action.status.saved': '{time}에 저장했습니다.',
  'kasl.action.status.done': '{time}에 처리했습니다.',
  'kasl.action.status.failed': '저장하지 못했습니다.',
  'kasl.action.status.failedReason': '저장하지 못했습니다: {reason}',
  'kasl.action.status.actionFailed': '처리하지 못했습니다.',
  'kasl.action.status.actionFailedReason': '처리하지 못했습니다: {reason}',

  'kasl.dialog.discard.body': '저장하지 않은 내용이 있습니다. 닫으면 입력한 내용이 사라집니다.',
  'kasl.dialog.discard.form': '닫으면 이 폼에 입력한 내용이 사라집니다.',
  'kasl.dialog.discard.keep': '계속 입력',
  'kasl.dialog.discard.confirm': '저장하지 않고 닫기',
  // 실행 버튼이 "… 취소"인 대화상자에서 그만두는 버튼. 둘 다 "취소"이면 무엇이 취소되는지 알 수 없다
  'kasl.confirm.close': '닫기',
  'kasl.confirm.ok': '확인',
  'kasl.personalData.notice':
    '개인정보가 표시되는 화면입니다. 업무에 필요할 때만 열어 주세요. 누가 언제 열람했는지 감사 로그에 남습니다.',
  'kasl.reason.label': '사유',
  'kasl.reason.help':
    '왜 하는지와 근거를 입력합니다. 감사 로그에 남습니다. 주민등록번호 등 신분증의 번호와 필요하지 않은 개인정보는 입력하지 않습니다.',
  'kasl.reason.help.recipient':
    '왜 하는지와 근거를 입력합니다. 입력한 사유는 이 처리의 상대방에게 그대로 표시되고 처리 기록에도 남습니다. 상대방이 이해할 수 있게 작성하고, 다른 사람의 개인정보와 내부에서만 확인할 내용은 입력하지 않습니다. 주민등록번호 등 신분증의 번호도 입력하지 않습니다.',
  'kasl.reason.help.internal':
    '왜 하는지와 근거를 입력합니다. 입력한 사유는 감사 로그 등 내부 기록에만 남고 이 처리의 상대방에게는 표시되지 않습니다. 주민등록번호 등 신분증의 번호와 필요하지 않은 개인정보는 입력하지 않습니다.',
  'kasl.reason.example.accountUpdate': '예: 업무를 담당하는 기간이 늘어 사용 기한을 변경함',
  'kasl.reason.example.accountRole': '예: 부서를 옮겨 회원 관리 업무를 담당하지 않음',
  'kasl.reason.example.accountSuspend': '예: 퇴사해 더는 업무를 담당하지 않음',
  'kasl.reason.example.accountResume': '예: 휴직을 마치고 돌아와 같은 업무를 담당함',
  'kasl.reason.example.accountKeep': '예: 휴직 중이며 ○월에 돌아올 예정임',
  'kasl.reason.example.linkResend': '예: 초대 링크를 사용할 수 있는 시간이 지나 다시 요청함',
  'kasl.reason.example.linkReset':
    '예: 휴대전화를 잃어버려 패스키를 사용할 수 없음을 전화로 확인함',
  'kasl.reason.example.linkRevoke': '예: 이메일 주소를 잘못 입력해 다른 사람에게 보냄',
  'kasl.reason.example.sessions': '예: 함께 사용하는 PC에서 로그아웃하지 않고 자리를 떠남',
  'kasl.reason.example.roleSave': '예: 문의 답변 업무를 나누려고 권한을 정함',
  'kasl.reason.example.roleClean': '예: 사용하지 않는 메뉴의 권한을 정리함',
  'kasl.reason.example.roleDelete': '예: 업무가 없어져 이 역할을 사용하는 사람이 없음',
  'kasl.reason.example.superAdminOnly': '예: 개인정보가 많아 최고관리자만 보기로 함',
  'kasl.reason.example.superAdminShared': '예: 담당자가 늘어 다른 역할에도 권한을 주려고 함',
  'kasl.reason.example.ipBlock': '예: 로그인 실패가 되풀이된 주소',
  'kasl.reason.example.ipAllow': '예: ○월 ○일까지 다른 사무실에서 접속함',
  'kasl.reason.example.ipRemove': '예: 출장이 끝나 더 필요하지 않음',
  'kasl.reason.example.domesticOn': '예: 해외에서 접속하는 사람이 없음',
  'kasl.reason.example.domesticOff': '예: 해외 출장 중에 접속해야 하는 사람이 있음',
  'kasl.reason.example.reviewDates': '예: 바쁜 시기와 겹치지 않게 점검 날짜를 변경함',
  'kasl.reason.example.setting': '예: 담당 부서 회의에서 변경하기로 정함',
  'kasl.reason.example.download': '예: 정기 점검 자료로 제출',
  'kasl.reason.example.holdRelease': '예: 수사기관에서 사건이 끝났다고 알려 옴',
  'kasl.reason.example.holdExtend': '예: 수사가 끝나지 않아 기관이 보관 연장을 요청함',
  'kasl.reason.example.snapshotOpen': '예: 수사기관이 요청한 자료인지 확인함',
  'kasl.reason.example.snapshotExport': '예: 요청서 ○○호에 따른 제출',
  'kasl.reason.example.purgeHeld': '예: 분쟁이 끝나 더 보관하지 않아도 됨을 확인함',
  'kasl.reason.required': '사유를 입력해 주세요. 이 작업을 하는 이유를 한 문장으로 입력합니다.',
  'kasl.reauth.title': '본인 확인이 필요합니다',
  'kasl.reauth.body': '계속하려면 패스키로 다시 인증해 주세요.',
  'kasl.reauth.bodyMinutes':
    '계속하려면 패스키로 다시 인증해 주세요. 한 번 인증하면 {minutes}분 동안은 다시 묻지 않습니다.',
  'kasl.reauth.action': '패스키로 인증',
  'kasl.reauth.pending': '패스키 인증을 기다리는 중입니다.',
  'kasl.reauth.failed':
    '인증하지 못했습니다. 패스키로 인증을 다시 눌러 주세요. 계속 안 되면 다른 기기의 패스키나 복구 코드를 사용할 수 있습니다.',

  'kasl.localeTabs.label': '입력할 언어',
  'kasl.localeTabs.default': '{language} (기본)',
  'kasl.localeTabs.invalid': '확인 필요',

  'kasl.reorder.moveUp': '{name} 위로',
  'kasl.reorder.moveDown': '{name} 아래로',
  'kasl.reorder.position': '{position} / {total}',
  'kasl.reorder.moved': '{name}: {total}개 중 {position}번째로 이동했습니다.',
  'kasl.reorder.atTop': '{name}: 이미 맨 위입니다.',
  'kasl.reorder.atBottom': '{name}: 이미 맨 아래입니다.',
  'kasl.reorder.help':
    '위로, 아래로 버튼으로 순서를 변경합니다. 마우스로 끌어서 이동할 수도 있습니다.',

  // 영역별 파일
  ...koAuthAdmin,
  ...koAccount,
  ...koManage,
  ...koUpload,
  ...koEditorAll,
  ...koContent,
  ...koFormsAdmin,
  ...koReview,
  ...koAuditChecks,
  ...koTermsAdmin,
  ...koWorkHours,
  ...koLaunch,
  ...koTranslationAdmin,
  ...koSiteAdmin,
  ...koSales,
  ...koPolicyHelper,
  ...koPrivacyRequests,
  ...koPrivacyIncidents,
  ...koIntrusionIncidents,
  ...koIncidentNotice,
  ...koMailCheck,
  ...koPrivacyProvisions,
  ...koExposure,
  ...koDataSubjects,
  ...koTargetPicker,
});
