/**
 * AI 모듈(선택 모듈 `kasl-ai`)의 관리자 화면 문구. 번역 묶음과 AI 도움 표시는 코어 사전에 있다.
 * 한도·글자 수 같은 수치와 방문자 AI의 안내 문구("AI가 답변합니다", "개인정보를 입력하지 마세요")는
 * 서버가 준 값을 쓴다. 여기에는 적지 않는다.
 */
export const koAiAdmin = {
  // AI 공통
  'kasl.ai.generated': 'AI가 만든 내용',
  'kasl.ai.limit.today': '오늘 사용한 AI 요청: {used}회 / {limit}회.',
  'kasl.ai.masked': '{kinds}은(는) 가리고 보냈습니다.',
  'kasl.ai.confirmed': '{kinds}은(는) 확인을 거쳐 보냈습니다.',
  'kasl.ai.personalData.title': '개인정보로 보이는 내용이 있습니다',
  'kasl.ai.personalData.body':
    '보내려는 글에 {kinds}(으)로 보이는 내용이 있어 아직 보내지 않았습니다. 이 내용이 AI 서비스로 전송되어도 되는지 확인해 주세요. 공개해도 되는 연락처라면 보낼 수 있습니다.',
  'kasl.ai.personalData.confirm': '확인하고 보내기',
  'kasl.ai.personalData.cancel': '보내지 않기',
  'kasl.ai.personalData.notSent': '보내지 않았습니다.',

  // 작성 보조
  'kasl.ai.writing.title': 'AI 작성 보조',
  // 버튼 이름은 실제 버튼의 문구를 넣는다
  'kasl.ai.writing.description':
    '본문을 AI 서비스로 보내 제안을 받습니다. 제안은 자동으로 글에 들어가지 않습니다. 제안 아래의 [{replace}], [{prepend}], [{title}] 가운데 하나를 누르면 글에 들어가고, 글을 저장해야 반영됩니다. 전화번호·이메일·주민등록번호 같은 번호만 자동으로 찾아 알립니다. 이름과 주소는 찾지 못하니 보내기 전에 직접 확인해 주세요.',
  'kasl.ai.writing.outline': '초안의 개요',
  'kasl.ai.writing.outline.help': '초안 작성에 보냅니다. 작성할 내용을 항목으로 입력합니다.',
  'kasl.ai.writing.instruction': '요청 사항',
  'kasl.ai.writing.instruction.help':
    '다듬기와 초안 작성에 함께 보냅니다. 예: 문장을 짧게, 높임말로',
  'kasl.ai.writing.running': '{task}: AI가 작성하는 중입니다.',
  'kasl.ai.writing.ready': '{task} 제안이 준비되었습니다.',
  'kasl.ai.writing.suggestion': '{task} 제안',
  'kasl.ai.writing.suggestion.help':
    'AI가 만든 제안입니다. 사실과 표현을 확인한 뒤 사용합니다. 적용하지 않으면 글은 그대로입니다.',
  'kasl.ai.writing.imagesKept':
    '이미지는 미리 보기에 표시되지 않습니다. 적용하면 그대로 들어갑니다.',
  'kasl.ai.writing.seo.title': '검색용 제목',
  'kasl.ai.writing.seo.description': '검색 설명',
  'kasl.ai.writing.issue.personalData': '개인정보 노출',
  'kasl.ai.writing.issue.vagueLink': '모호한 링크 문구',
  'kasl.ai.writing.issue.other': '그 밖의 문제',
  'kasl.ai.writing.issues.none':
    '찾은 문제가 없습니다. AI가 놓쳤을 수 있으니 직접 한 번 더 확인해 주세요.',
  'kasl.ai.writing.apply.replace': '본문을 이 내용으로 변경',
  'kasl.ai.writing.apply.prepend': '본문 맨 앞에 추가',
  'kasl.ai.writing.apply.title': '제목에 적용',
  'kasl.ai.writing.applied.body': '제안을 본문에 적용했습니다. 저장해야 반영됩니다.',
  'kasl.ai.writing.applied.title': '제안을 제목에 적용했습니다. 저장해야 반영됩니다.',
  'kasl.ai.writing.discard': '적용하지 않음',
  'kasl.ai.writing.discarded': '제안을 적용하지 않았습니다.',
  'kasl.ai.writing.error.outline': '초안의 개요를 입력해 주세요.',
  'kasl.ai.writing.error.notReady':
    '본문 편집기를 아직 불러오는 중입니다. 잠시 뒤 다시 시도해 주세요.',
  'kasl.ai.writing.error.emptyBody': '본문이 비어 있습니다. 본문을 작성한 뒤 다시 시도해 주세요.',
  'kasl.ai.writing.error.tooLong':
    '보낼 글이 너무 깁니다. 한 번에 {max}자까지 보낼 수 있습니다. 글을 나눠서 시도해 주세요.',

  // 대체 텍스트 제안
  'kasl.ai.alt.description':
    '이미지를 AI 서비스로 보내 설명 후보를 받을 수 있습니다. 사진 속 얼굴과 문서의 내용도 함께 전송됩니다.',
  'kasl.ai.alt.action': 'AI로 설명 제안받기',
  'kasl.ai.alt.running': 'AI가 이미지를 살펴보는 중입니다.',
  'kasl.ai.alt.ready': '이미지 설명 제안이 준비되었습니다.',
  'kasl.ai.alt.readyUncertain':
    '이미지 설명 제안이 준비되었습니다. AI가 확신하지 못해 설명 요청을 권합니다.',
  'kasl.ai.alt.readyUncertain.check':
    '이미지 설명 제안이 준비되었습니다. AI가 확신하지 못하므로 내용을 확인해 주세요.',
  'kasl.ai.alt.suggestion': '이미지 설명 제안',
  'kasl.ai.alt.imageContent': '이미지 내용(글자와 도표)',
  'kasl.ai.alt.uncertain':
    'AI가 이 이미지를 확신하지 못합니다. "설명 요청"으로 두고 이미지를 아는 사람에게 확인을 부탁하는 것이 좋습니다.',
  'kasl.ai.alt.uncertain.check':
    'AI가 이 이미지를 확신하지 못합니다. 이미지를 아는 사람에게 확인한 뒤 설명을 입력하는 것이 좋습니다.',
  'kasl.ai.alt.use': '설명 입력란에 입력',
  'kasl.ai.alt.used': '제안을 설명 입력란에 입력했습니다. 내용을 확인하고 수정해 주세요.',
  'kasl.ai.alt.request': '설명 요청으로 두기',
  'kasl.ai.alt.requested': '"설명 요청"으로 두었습니다.',

  // AI 번역 초안
  'kasl.ai.translate.title': 'AI 번역 초안',
  'kasl.ai.translate.description':
    '원문을 AI 서비스로 보내 {language} 번역 초안을 받습니다. 초안은 [{use}] 버튼을 눌러야 들어가고, 사람이 확인하고 저장해야 글이 됩니다. 전화번호·이메일·주민등록번호 같은 번호만 자동으로 찾아 알립니다. 이름과 주소는 찾지 못하니 보내기 전에 직접 확인해 주세요.',
  'kasl.ai.translate.action': '{language} 번역 초안 만들기',
  'kasl.ai.translate.running': 'AI가 번역하는 중입니다.',
  'kasl.ai.translate.ready': '{language} 번역 초안이 준비되었습니다.',
  'kasl.ai.translate.suggestion': '{language} 번역 초안',
  'kasl.ai.translate.glossary': '용어집을 적용한 말: {terms}',
  'kasl.ai.translate.kept': '번역하지 않은 말: {terms}',
  'kasl.ai.translate.untranslated':
    '이미지 설명 {count}개는 번역되지 않아 원문 그대로입니다. 본문의 이미지에서 직접 수정해 주세요.',
  'kasl.ai.translate.use': '폼에 입력',
  'kasl.ai.translate.used':
    '번역 초안을 폼에 입력했습니다. 내용을 확인하고 수정한 뒤 저장해 주세요.',

  // 관리자 챗봇
  'kasl.ai.assistant.title': 'AI 도우미',
  'kasl.ai.assistant.name': 'AI 도우미',
  'kasl.ai.assistant.description':
    '관리자 화면 사용법과 사이트의 현재 상태를 질문할 수 있습니다. 내 권한 안에서만 동작합니다.',
  'kasl.ai.assistant.notice':
    'AI가 답변합니다. 답변이 틀릴 수 있으니 중요한 내용은 직접 확인해 주세요. 질문은 AI 서비스로 전송되고, 대화는 저장되지 않습니다. 전화번호·이메일·주민등록번호 같은 번호만 자동으로 찾아 알립니다. 이름과 주소는 찾지 못하니 보내기 전에 직접 확인해 주세요.',
  'kasl.ai.assistant.tools': '사용할 수 있는 도구',
  'kasl.ai.assistant.risk.READ': '조회',
  'kasl.ai.assistant.risk.WRITE': '변경, 확인한 뒤에만 실행',
  'kasl.ai.assistant.tool': '도구: {label} ({status})',
  'kasl.ai.assistant.tool.DONE': '실행함',
  'kasl.ai.assistant.tool.FAILED': '실패',
  'kasl.ai.assistant.tool.PENDING_CONFIRMATION': '확인 대기',
  'kasl.ai.assistant.tool.SKIPPED': '건너뜀',
  'kasl.ai.assistant.actions.title': '확인이 필요한 작업',
  'kasl.ai.assistant.actions.help':
    'AI가 제안한 변경입니다. 내용을 확인하고 [{confirm}] 버튼을 눌러야 실행됩니다. 실행한 작업은 내 이름으로 감사 로그에 남습니다.',
  'kasl.ai.assistant.actions.waiting': '확인이 필요한 작업이 {count}건 있습니다.',
  'kasl.ai.assistant.action.confirm': '실행',
  'kasl.ai.assistant.action.reject': '하지 않기',
  'kasl.ai.assistant.action.EXECUTED': '실행했습니다: {label}.',
  'kasl.ai.assistant.action.REJECTED': '실행하지 않았습니다: {label}.',
  'kasl.ai.assistant.action.FAILED': '실행하지 못했습니다: {label}.',
  'kasl.ai.assistant.action.conflict': '이미 결정했거나 실행할 수 있는 시간이 지난 작업입니다.',

  // 사용량
  'kasl.ai.usage.title': 'AI 사용량',
  'kasl.ai.usage.description':
    '달마다의 AI 요청 수와 토큰 수입니다. 토큰은 AI가 글을 나누어 계산하는 단위로, AI 서비스 요금의 기준이 됩니다.',
  'kasl.ai.usage.off.title': 'AI 기능이 비활성화되어 있습니다',
  'kasl.ai.usage.off.body': '이 사이트는 AI 기능을 활성화하지 않아 사용량이 없습니다.',
  'kasl.ai.visitorBlocked.title': '방문자 AI가 방문자의 질문을 받지 않고 있습니다',
  'kasl.ai.visitorBlocked.body':
    '이 사이트가 방문자의 질문을 지금 설정한 AI 서비스 업체와 국가로 보내는 것을 다루는 개인정보 처리방침이 시행 중이 아닙니다. 개인정보 처리방침 화면에서 지금 설정을 반영한 새 버전을 만들어 시행하면 받습니다. 관리자가 사용하는 AI 기능은 계속 사용할 수 있습니다.',
  'kasl.ai.visitorBlocked.link': '개인정보 처리방침으로 가기',
  'kasl.ai.usage.paused.title': 'AI 기능이 중지되어 있습니다',
  'kasl.ai.usage.paused.body':
    '모든 AI 요청이 중지되어 있고 관리자 화면의 AI 버튼이 표시되지 않습니다. 사이트 설정의 "AI 기능"에서 다시 "사용"으로 변경할 수 있습니다.',
  'kasl.ai.usage.paused.action': '사이트 설정으로',
  'kasl.ai.usage.year': '조회할 연도',
  'kasl.ai.usage.month': '조회할 달',
  'kasl.ai.usage.month.help': '처음에는 이번 달이 선택되어 있습니다.',
  'kasl.ai.usage.summary': '{month} 사용량',
  'kasl.ai.usage.requests': '요청 수',
  'kasl.ai.usage.tasks.caption': '작업별 사용량',
  'kasl.ai.usage.tasks.summary': '작업마다 요청 수, 실패 수, 토큰 수를 표시합니다.',
  'kasl.ai.usage.tasks.task': '작업',
  'kasl.ai.usage.tasks.failures': '실패',
  'kasl.ai.usage.tasks.inputTokens': '입력 토큰',
  'kasl.ai.usage.tasks.outputTokens': '출력 토큰',
  'kasl.ai.usage.tasks.empty': '이 달에는 AI를 사용하지 않았습니다.',
  'kasl.ai.usage.events.caption': '대화 통계',
  'kasl.ai.usage.events.summary':
    'AI 도우미와 방문자 AI를 이용한 횟수를 이용 구분별로 표시합니다. 대화 내용은 저장하지 않습니다.',
  'kasl.ai.usage.events.event': '이용 구분',
  'kasl.ai.usage.events.hits': '횟수',
  'kasl.ai.usage.events.name': '{profile}: {event}',
  'kasl.ai.usage.profile.ADMIN_ASSISTANT': 'AI 도우미',
  'kasl.ai.usage.profile.VISITOR_ASSISTANT': '방문자 AI',
  'kasl.ai.usage.event.QUESTION': '질문',
  'kasl.ai.usage.event.LIMIT_VISITOR': '방문자 한도 초과',
  'kasl.ai.usage.event.LIMIT_CONVERSATION': '대화 한도 초과',
  'kasl.ai.usage.event.LIMIT_SITE': '사이트 전체 하루 한도 초과',
  'kasl.ai.usage.event.PERSONAL_DATA': '개인정보 차단',
  'kasl.ai.usage.event.REFUSED': 'AI의 거절',
  'kasl.ai.usage.event.OFF': '사용하지 않도록 설정한 동안의 요청',
  'kasl.ai.usage.noCost':
    '이 화면에서는 요금을 계산하지 않습니다. 실제 요금 확인과 사용 한도·알림 설정은 AI 서비스 업체(Anthropic, OpenAI)의 관리 화면에서 키(관리자용·방문자용)별로 합니다.',
  'kasl.ai.usage.event.QUOTA': 'AI 서비스 업체의 사용 한도',
  'kasl.ai.usage.quota.title': 'AI 사용 한도에 도달한 키가 있습니다',
  'kasl.ai.usage.quota.ADMIN':
    '관리자 기능의 키: 작성 보조, 대체 텍스트, 번역 초안, AI 도우미가 중지되었습니다. AI 서비스 업체의 관리 화면에서 한도를 확인해 주세요.',
  'kasl.ai.usage.quota.VISITOR':
    '방문자 AI의 키: 방문자 AI가 중지되었습니다. AI 서비스 업체의 관리 화면에서 한도를 확인해 주세요.',
  'kasl.ai.alt.send.title': '이미지 보내기',
  'kasl.ai.alt.send.body':
    '이 이미지가 AI 서비스 업체로 전송됩니다. 사진 속 얼굴이나 문서의 내용도 함께 전송됩니다.',
  'kasl.ai.alt.send.confirm': '보내기',
  'kasl.ai.alt.send.cancel': '보내지 않기',
  'kasl.ai.alt.send.cancelled': '이미지를 보내지 않았습니다.',
  'kasl.ai.glossary.title': 'AI 번역 용어집',
  'kasl.ai.glossary.description':
    'AI 번역 초안에 사용하는 단어의 번역과, 번역하지 않고 그대로 유지할 말입니다. 원문에 나오는 말만 AI에 보냅니다.',
  'kasl.ai.glossary.readOnly': '이 용어집을 수정할 권한이 없어 보기만 할 수 있습니다.',
  'kasl.ai.glossary.terms': '용어',
  'kasl.ai.glossary.terms.help':
    '원문 용어와 언어별 번역입니다. 번역이 빈 언어에는 보내지 않습니다.',
  'kasl.ai.glossary.terms.empty': '등록한 단어가 없습니다.',
  'kasl.ai.glossary.term': '{number}번 원문 용어',
  'kasl.ai.glossary.translation': '{number}번 번역({language})',
  'kasl.ai.glossary.add': '행 추가',
  'kasl.ai.glossary.remove': '{number}번 행 삭제',
  'kasl.ai.glossary.removed': '{number}번 행을 삭제했습니다. 저장해야 반영됩니다.',
  'kasl.ai.glossary.keep': '번역하지 않을 용어',
  'kasl.ai.glossary.keep.help':
    '한 줄에 하나씩 입력합니다. 회사·단체 이름, 사람 이름처럼 그대로 두어야 하는 말입니다.',
  'kasl.ai.glossary.save': '저장',
  'kasl.ai.glossary.saved': '{time}에 용어집을 저장했습니다.',
  'kasl.ai.glossary.column.number': '번호',
  'kasl.ai.glossary.column.term': '원문 용어',
  'kasl.ai.glossary.column.translation': '번역({language})',
  'kasl.ai.glossary.column.remove': '삭제',
  'kasl.ai.glossary.caption': '용어 표',
  'kasl.ai.glossary.sort': '원문 용어 가나다순으로 정렬',
  'kasl.ai.glossary.sorted': '원문 용어를 가나다순으로 정렬했습니다. 저장해야 반영됩니다.',
  'kasl.ai.glossary.error.termRequired': '원문 용어를 입력해 주세요.',
  'kasl.ai.glossary.error.duplicate': '같은 원문 용어가 앞의 행에 있습니다. 한 행으로 합쳐 주세요.',
  'kasl.ai.glossary.error.noTranslation': '번역을 하나 이상 입력해 주세요.',
  'kasl.ai.glossary.menuHint': 'AI 번역 초안에 사용할 단어의 번역과 번역하지 않을 용어를 정합니다.',
  'kasl.ai.usage.menuHint': '달마다 AI를 얼마나 사용했는지 봅니다.',
} as const;
