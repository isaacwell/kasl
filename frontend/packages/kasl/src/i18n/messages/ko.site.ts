/** 방문자 화면의 처리방침과 개인정보 열람 등 요구 화면의 문구 */
export const koSite = {
  // 처리방침 공개 화면 (headless `createPrivacyPolicyRoutes`). 제목은 서버의 `kasl.policy.public.*`와 같은 글자다
  'kasl.privacy.title': '개인정보 처리방침',
  'kasl.privacy.titleOf': '{name} 개인정보 처리방침',
  'kasl.privacy.versionTitle': '개인정보 처리방침 (제{version}판)',
  'kasl.privacy.upcomingTitle': '개인정보 처리방침 (제{version}판, 시행 예정)',
  'kasl.privacy.versionName': '제{version}판',
  'kasl.privacy.comparisonTitle': '개인정보 처리방침 제{version}판과 제{previous}판의 비교',
  'kasl.privacy.effective': '제{version}판 · 시행일',
  'kasl.privacy.upcoming.notice': '이 처리방침은 곧 변경됩니다.',
  'kasl.privacy.upcoming.major': '중요한 내용이 변경됩니다.',
  'kasl.privacy.upcoming.reconsent': '이미 동의한 분에게는 변경되는 내용에 다시 동의를 받습니다.',
  'kasl.privacy.upcoming.link': '시행 예정인 제{version}판 ({date} 시행)',
  'kasl.privacy.history': '이전 개인정보 처리방침',
  'kasl.privacy.previous.link': '이전 제{version}판 ({from} ~ {to})',
  'kasl.privacy.version.scheduledOn': '시행 예정일',
  'kasl.privacy.version.period': '적용 기간',
  'kasl.privacy.version.scheduledNotice':
    '아직 시행하지 않은 버전입니다. 시행일까지는 현재 처리방침이 적용됩니다.',
  'kasl.privacy.version.archivedNotice': '현재는 적용하지 않는 이전 버전입니다.',
  'kasl.privacy.version.currentNotice': '현재 시행 중인 버전입니다.',
  'kasl.privacy.version.toCurrent': '현재 시행 중인 개인정보 처리방침 보기',
  // 아동용 개인정보 안내 (`/privacy/children`). 제목은 서버의 `kasl.policy.public.child-title`과 같은 글자다
  'kasl.privacy.children.title': '아동용 개인정보 안내',
  'kasl.privacy.children.effective': '제{version}판 · 시행일',
  'kasl.privacy.preparing':
    '개인정보 처리방침을 준비하고 있습니다. 개인정보 처리에 관해 궁금한 점은 이 사이트에 문의해 주세요.',
  'kasl.privacy.children.preparing':
    '아동용 개인정보 안내를 준비하고 있습니다. 그동안은 개인정보 처리방침을 확인해 주세요.',
  'kasl.privacy.children.toPolicy': '개인정보 처리방침 보기',
  // 개인정보 열람·정정·삭제·처리정지 요구 화면 (`/privacy-request`)
  'kasl.privacyRequest.title': '개인정보 열람·정정·삭제·처리정지 요구',
  'kasl.privacyRequest.leave':
    '아직 요구를 보내지 않았습니다. 이 화면에서 나가면 이 양식에 입력한 내용이 삭제됩니다.',
  'kasl.privacyRequest.description':
    '이 사이트가 처리하는 내 개인정보를 보여 달라고, 고치거나 지워 달라고, 처리를 멈춰 달라고 요구합니다.',
  'kasl.privacyRequest.intro.what':
    '이 사이트가 가진 내 개인정보를 보여 달라고(열람), 틀린 것을 고쳐 달라고(정정), 지워 달라고(삭제), 처리를 멈춰 달라고(처리정지) 요구하실 수 있습니다.',
  'kasl.privacyRequest.intro.deadline': '요구를 받은 날부터 {days}일 안에 결과를 알려 드립니다.',
  'kasl.privacyRequest.intro.identity':
    '요구하신 분이 본인인지(대리인이면 정당한 대리인인지) 확인하려고 담당자가 입력해 주신 연락처로 연락드립니다. 확인한 뒤에 처리합니다.',
  'kasl.privacyRequest.intro.other': '전화나 서면 등 다른 방법으로도 요구하실 수 있습니다.',
  'kasl.privacyRequest.intro.noId':
    '신분증 사본이나 주민등록번호는 입력하거나 보내지 마세요. 확인에 필요한 것은 담당자가 연락드려 안내합니다.',
  'kasl.privacyRequest.policyLink': '개인정보 처리방침 보기',
  'kasl.privacyRequest.field.kinds': '요구하실 내용',
  'kasl.privacyRequest.field.kinds.help': '여러 가지를 함께 선택할 수 있습니다.',
  'kasl.privacyRequest.kind.ACCESS': '내 개인정보 보기(열람)',
  'kasl.privacyRequest.kind.CORRECTION': '틀린 개인정보 고치기(정정)',
  'kasl.privacyRequest.kind.DELETION': '내 개인정보 지우기(삭제)',
  'kasl.privacyRequest.kind.SUSPENSION': '개인정보 처리 멈추기(처리정지)',
  'kasl.privacyRequest.kind.CONSENT_WITHDRAWAL': '동의 철회',
  'kasl.privacyRequest.kind.OTHER': '그 밖의 요구',
  'kasl.privacyRequest.field.relation': '요구하시는 분',
  'kasl.privacyRequest.relation.SELF': '본인',
  'kasl.privacyRequest.relation.LEGAL_REPRESENTATIVE': '만 14세 미만 아동의 보호자(법정대리인)',
  'kasl.privacyRequest.relation.OTHER_LEGAL_REPRESENTATIVE': '그 밖의 법정대리인(성년후견인 등)',
  'kasl.privacyRequest.relation.DELEGATE': '위임을 받은 대리인',
  'kasl.privacyRequest.field.relation.representative':
    '대리인이시면 위임장 등 대리 자격을 확인할 서류는 담당자가 연락드려 받습니다. 지금 보내지 않으셔도 됩니다.',
  'kasl.privacyRequest.field.requestDetail': '요구 내용',
  'kasl.privacyRequest.field.requestDetail.help':
    '어떤 정보를 어떻게 해 달라는지 입력해 주세요. 이 사이트를 어떻게 이용하셨는지(회원 가입, 문의, 댓글 등)도 입력해 주시면 빨리 찾을 수 있습니다. 주민등록번호 등 신분증의 번호는 입력하지 마세요.',
  'kasl.privacyRequest.field.requesterName': '이름',
  'kasl.privacyRequest.field.requesterName.help': '담당자가 본인인지 확인할 때 사용합니다.',
  'kasl.privacyRequest.field.requesterContact': '결과를 받으실 연락처',
  'kasl.privacyRequest.field.requesterContact.help':
    '이메일 주소나 전화번호를 입력해 주세요. 본인 확인 연락과 결과 안내에 사용합니다.',
  'kasl.privacyRequest.privacy.title': '입력해 주신 개인정보의 처리',
  'kasl.privacyRequest.privacy.items': '받는 항목',
  'kasl.privacyRequest.privacy.itemsValue': '이름, 연락처(이메일 주소나 전화번호), 요구 내용',
  'kasl.privacyRequest.privacy.purpose': '이용 목적',
  'kasl.privacyRequest.privacy.purposeValue': '본인 확인, 요구의 처리, 결과 안내',
  'kasl.privacyRequest.privacy.basis': '근거',
  'kasl.privacyRequest.privacy.basisValue':
    '요구를 처리하는 것은 법이 정한 의무라 따로 동의를 받지 않습니다(「개인정보 보호법」 제15조제1항제2호, 제35조~제38조).',
  'kasl.privacyRequest.privacy.retention': '보관',
  'kasl.privacyRequest.privacy.retentionValue':
    '결과를 알려 드린 뒤 이름과 연락처는 삭제합니다. 요구와 처리 결과의 기록은 {years}년 동안 보관한 뒤 파기합니다.',
  'kasl.privacyRequest.error.kinds': '요구하실 내용을 한 가지 이상 선택해 주세요.',
  'kasl.privacyRequest.error.relation': '요구하시는 분이 본인인지 대리인인지 선택해 주세요.',
  'kasl.privacyRequest.error.requestDetail':
    '요구 내용을 입력해 주세요. 어떤 정보를 어떻게 해 달라는지 입력하시면 됩니다.',
  'kasl.privacyRequest.error.requesterName':
    '이름을 입력해 주세요. 담당자가 본인인지 확인할 때 사용합니다.',
  'kasl.privacyRequest.error.requesterContact':
    '결과를 받으실 이메일 주소나 전화번호를 입력해 주세요. 예: name@example.com, 010-1234-5678',
  'kasl.privacyRequest.error.tooLong': '{max}자 안으로 입력해 주세요. 지금 {length}자입니다.',
  'kasl.privacyRequest.failed.rateLimited':
    '짧은 시간에 너무 여러 번 보냈습니다. 잠시 뒤 다시 보내 주세요.',
  'kasl.privacyRequest.failed.rateLimitedFor':
    '짧은 시간에 너무 여러 번 보냈습니다. {minutes}분 뒤에 다시 보내 주세요.',
  'kasl.privacyRequest.failed.generic':
    '보내지 못했습니다. 잠시 뒤 다시 보내 주세요. 계속 안 되면 개인정보 처리방침에 있는 전화나 서면으로 요구해 주세요.',
  'kasl.privacyRequest.submit': '요구 보내기',
  'kasl.privacyRequest.submitting': '보내는 중…',
  'kasl.privacyRequest.done.title': '요구를 접수했습니다',
  'kasl.privacyRequest.done.number': '접수 번호',
  'kasl.privacyRequest.done.receivedOn': '받은 날',
  'kasl.privacyRequest.done.dueOn': '결과를 알려 드리는 기한',
  'kasl.privacyRequest.done.dueOnValue': '{date}까지',
  'kasl.privacyRequest.done.contact': '입력해 주신 연락처',
  'kasl.privacyRequest.done.next':
    '본인 확인을 위해 담당자가 이 연락처로 연락드립니다. 연락처가 틀렸다면 요구를 다시 보내 주세요.',
  'kasl.privacy.requestLink': '개인정보 열람·정정·삭제·처리정지 요구하기',
  // 비회원 쓰기 API(`usePublicWrite`)의 실패. 응답을 받지 못했으면 서버가 처리했을 수도 있다
  'kasl.publicWrite.failed.rateLimited':
    '요청이 많아 처리하지 못했습니다. 잠시 뒤에 다시 시도해 주세요. 같은 인터넷을 함께 사용하는 사람의 요청도 함께 셉니다.',
  'kasl.publicWrite.failed.rateLimitedFor':
    '요청이 많아 처리하지 못했습니다. {minutes}분쯤 뒤에 다시 시도해 주세요. 같은 인터넷을 함께 사용하는 사람의 요청도 함께 셉니다.',
  'kasl.publicWrite.failed.rateLimitedForHours':
    '하루에 처리할 수 있는 횟수를 넘었습니다. {hours}시간쯤 뒤에 다시 시도해 주세요. 같은 인터넷을 함께 사용하는 사람의 요청도 함께 셉니다.',
  'kasl.publicWrite.failed.tooLarge': '입력한 내용이 너무 깁니다. 내용을 줄여 다시 시도해 주세요.',
  'kasl.publicWrite.failed.generic':
    '처리됐는지 확인하지 못했습니다. 인터넷 연결을 확인하고 잠시 뒤에 다시 시도해 주세요.',
  // 본문의 표 상자: 제목(caption)이 없는 표가 좁은 화면에서 넘칠 때의 이름
  'kasl.body.table': '표',
} as const;
