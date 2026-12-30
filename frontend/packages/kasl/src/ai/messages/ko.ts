/**
 * AI 모듈(선택 모듈 `kasl-ai`)의 공개 화면 문구: 방문자 AI, 관리자 화면과 함께 쓰는 대화·오류 문구.
 * 한도·글자 수 같은 수치와 방문자 AI의 안내 문구("AI가 답변합니다", "개인정보를 입력하지 마세요")는
 * 서버가 준 값을 쓴다. 여기에는 적지 않는다.
 */
export const koAi = {
  'kasl.ai.personalData.RESIDENT_NUMBER': '주민등록번호',
  'kasl.ai.personalData.FOREIGNER_NUMBER': '외국인등록번호',
  'kasl.ai.personalData.PASSPORT_NUMBER': '여권번호',
  'kasl.ai.personalData.DRIVER_LICENSE': '운전면허번호',
  'kasl.ai.personalData.CARD_NUMBER': '카드번호',
  'kasl.ai.personalData.PHONE': '전화번호',
  'kasl.ai.personalData.EMAIL': '이메일 주소',
  'kasl.ai.error.personalData.confirmable':
    '글에 {kinds}(으)로 보이는 내용이 있어 보내지 않았습니다. 확인한 뒤 다시 보낼 수 있습니다.',
  'kasl.ai.error.personalData.blocked':
    '글에 {kinds}(으)로 보이는 내용이 있어 보낼 수 없습니다. 이 정보는 확인해도 AI 서비스로 보내지 않습니다. 해당 부분을 삭제한 뒤 다시 시도해 주세요.',
  'kasl.ai.error.personalData.visitor':
    '개인정보로 보이는 내용이 있어 보내지 않았습니다. 해당 부분을 삭제하고 다시 입력해 주세요.',
  'kasl.ai.error.limit.adminDaily':
    '오늘 사용할 수 있는 AI 요청을 모두 사용했습니다. 내일 다시 사용할 수 있습니다.',
  'kasl.ai.error.limit.conversation':
    '이 대화에서 할 수 있는 질문을 모두 사용했습니다. 새 대화를 시작해 주세요.',
  'kasl.ai.error.limit.visitorMinute': '질문이 잦습니다. 잠시 후 다시 시도해 주세요.',
  'kasl.ai.error.limit.visitorDay':
    '오늘 할 수 있는 질문을 모두 사용했습니다. 내일 다시 이용해 주세요.',
  'kasl.ai.error.limit.siteDay': '오늘은 질문을 더 받을 수 없습니다. 내일 다시 이용해 주세요.',
  'kasl.ai.error.limit.other':
    '사용 한도를 넘어 지금은 사용할 수 없습니다. 나중에 다시 시도해 주세요.',
  'kasl.ai.error.visitorClosed': '지금은 이용할 수 없습니다.',
  'kasl.ai.error.unavailable.disabled': '이 사이트는 AI 기능을 활성화하지 않았습니다.',
  'kasl.ai.error.unavailable.paused':
    'AI 기능이 중지되어 있습니다. 최고관리자가 사이트 설정의 "AI 기능"에서 다시 사용으로 변경할 수 있습니다.',
  'kasl.ai.error.unavailable.taskOff': '이 사이트는 이 작업을 활성화하지 않았습니다.',
  'kasl.ai.error.unavailable.providerFailed':
    'AI 서비스가 응답하지 않습니다. 잠시 후 다시 시도해 주세요.',
  'kasl.ai.error.unavailable.timeout':
    'AI 서비스의 응답이 늦어 중단했습니다. 잠시 후 다시 시도해 주세요.',
  'kasl.ai.error.unavailable.other':
    '지금은 AI 기능을 사용할 수 없습니다. 잠시 후 다시 시도해 주세요.',
  'kasl.ai.error.refused':
    'AI가 이 요청에는 답하지 않았습니다. 내용을 변경해 다시 시도하거나 직접 작성해 주세요.',
  'kasl.ai.error.invalidOutput':
    'AI가 사용할 수 없는 답변을 생성했습니다(중간에 잘렸거나 형식이 맞지 않습니다). 다시 시도해 주세요.',
  'kasl.ai.error.conversationExpired': '대화가 만료되었습니다. 새 대화로 다시 질문해 주세요.',
  'kasl.ai.error.forbidden': '이 AI 작업을 실행할 권한이 없습니다.',
  'kasl.ai.error.network': '서버에 연결하지 못했습니다. 연결을 확인한 뒤 다시 시도해 주세요.',
  'kasl.ai.error.other': '요청을 처리하지 못했습니다. 잠시 후 다시 시도해 주세요.',

  // 대화 (관리자 챗봇과 방문자 AI가 함께 쓴다)
  'kasl.ai.chat.log': '대화',
  'kasl.ai.chat.empty': '아직 대화가 없습니다. 아래에 질문을 입력해 주세요.',
  'kasl.ai.chat.you': '나',
  'kasl.ai.chat.input': '질문',
  'kasl.ai.chat.input.help': '{max}자까지 입력할 수 있습니다. 이 대화의 남은 질문: {left}개.',
  'kasl.ai.chat.send': '보내기',
  'kasl.ai.chat.writing': 'AI가 답변을 작성하고 있습니다.',
  'kasl.ai.chat.replyAnnounce': 'AI 답변: {reply}',
  'kasl.ai.chat.new': '새 대화',
  'kasl.ai.chat.started': '새 대화를 시작합니다.',
  'kasl.ai.chat.expired':
    '앞의 대화가 만료되어 새 대화로 이어 갑니다. AI는 앞의 내용을 기억하지 못합니다.',
  'kasl.ai.chat.error.empty': '질문을 입력해 주세요.',
  'kasl.ai.chat.error.tooLong':
    '질문이 너무 깁니다. {max}자까지 입력할 수 있으니 {over}자를 줄여 주세요.',
  'kasl.ai.chat.notice.REFUSED': 'AI가 이 질문에는 답하지 않았습니다.',
  'kasl.ai.chat.notice.TRUNCATED': '답변이 길어 중간에서 끊겼습니다.',
  'kasl.ai.chat.notice.TOOL_LIMIT':
    '한 번에 사용할 수 있는 도구 횟수를 넘어 여기까지만 답했습니다.',
  'kasl.ai.chat.notice.FAILED': '답변을 생성하지 못했습니다. 다시 질문해 주세요.',

  // 방문자 AI
  'kasl.ai.visitor.toggle': '{name}에게 물어보기',
  // 버튼 이름은 [보내기]의 실제 문구를 넣는다
  'kasl.ai.visitor.enterHelp': 'Enter를 누르면 줄이 바뀝니다. 보내려면 [{send}] 버튼을 누르세요.',
  'kasl.ai.visitor.contact': '문의하기',
  // {contact} 자리에 위의 링크가 들어간다
  'kasl.ai.visitor.contactHelp': '사이트 담당자에게 직접 물어보려면 {contact}를 이용해 주세요.',
  'kasl.ai.visitor.privacyPending':
    '방문자의 질문에 적용할 개인정보 처리방침을 준비하고 있어 지금은 이 사이트가 방문자의 질문을 받지 않습니다.',
  'kasl.ai.visitor.storage':
    '대화는 이 브라우저 탭에만 남고 탭을 닫으면 사라집니다. 사이트는 질문과 답변의 내용을 저장하지 않습니다.',

  // AI 서비스 업체의 사용 한도, 이미지 전송 확인, 용어집
  'kasl.ai.error.quota': 'AI 사용 한도에 도달했습니다. 최고관리자에게 알려 주세요.',
} as const;
