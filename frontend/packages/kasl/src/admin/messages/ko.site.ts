/** 처리방침의 공개 화면, 개인정보 처리방침, 내부 관리계획, 사이트 설정, AI 크롤러, 옛 주소 리다이렉트 화면의 문구 */
export const koSiteAdmin = {
  // 개인정보 처리방침, 내부 관리계획, 사이트 설정, 옛 주소 리다이렉트 (관리자 화면)
  'kasl.policy.title': '개인정보 처리방침',
  'kasl.policy.description':
    '방문자에게 공개하는 개인정보 처리방침을 버전 단위로 관리합니다. 만 14세 미만 가입을 허용한 사이트는 아동용 개인정보 안내도 함께 관리합니다. 시행한 버전은 수정할 수 없고, 변경하려면 새 버전을 만들어 시행합니다.',
  'kasl.policy.versions': '버전 관리',
  // 작성하고 시행하는 화면. 시행 중인 버전을 읽는 화면(아래 `kasl.internalPlan.*`)도 이름이 같다: 메뉴는 권한에 따라 둘 중 하나만 보인다
  'kasl.internalPlanDocuments.title': '내부 관리계획',
  'kasl.internalPlanDocuments.description':
    '개인정보를 안전하게 관리하려고 관리자가 지킬 규칙을 정한 내부 문서를 버전 단위로 관리합니다. 시행한 버전은 수정할 수 없고, 변경하려면 새 버전을 만들어 시행합니다.',
  'kasl.internalPlanDocuments.readCurrent': '시행 중인 버전 읽기',
  'kasl.internalPlanDocuments.backToList': '내부 관리계획 목록으로',
  'kasl.policy.kind.privacy': '개인정보 처리방침',
  'kasl.policy.kind.plan': '내부 관리계획',
  'kasl.policy.kind.child': '아동용 개인정보 안내',
  'kasl.policy.kind.privacy.help':
    '방문자에게 공개하는 문서입니다. 이 처리방침을 변경할 때는 공개 화면에 미리 예고하고(일반 변경 7일, 중대한 변경 30일 전을 권장합니다) 변경 전후 비교표를 함께 공개합니다. 권장보다 이르게 시행하려면 사유를 입력합니다.',
  'kasl.policy.kind.child.help':
    '만 14세 미만 어린이가 읽기 쉬운 말로 작성한 안내로, /privacy/children에 공개합니다. 처리방침과 별도로 버전을 관리하므로, 이 안내를 수정해도 처리방침의 새 버전이 만들어지지 않습니다. 처리방침이 변경되면 이 안내도 맞는지 확인합니다.',
  'kasl.policy.kind.plan.help':
    '공개하지 않는 내부 문서입니다. 시행하려면 승인 기록이 필요합니다. 최고관리자가 아닌 관리자는 "내부 관리계획" 메뉴에서 시행 중인 버전을 읽을 수 있습니다.',
  // 모든 관리자가 읽는 시행 중인 내부 관리계획
  'kasl.internalPlan.title': '내부 관리계획',
  'kasl.internalPlan.description':
    '개인정보를 다루는 모든 관리자가 지켜야 하는 계획입니다. 읽기만 할 수 있고, 작성과 시행은 최고관리자가 합니다.',
  'kasl.internalPlan.meta': '버전 {version}, {date} 시행',
  'kasl.internalPlan.none': '아직 시행 중인 내부 관리계획이 없습니다',
  'kasl.internalPlan.noneBody': '최고관리자가 내부 관리계획을 시행하면 여기에서 읽을 수 있습니다.',
  'kasl.internalPlan.omitted': '이 사이트는 내부 관리계획을 생략했습니다',
  'kasl.internalPlan.omittedBody':
    '최고관리자가 {date}에 내부 관리계획을 생략한다고 기록했습니다. 정보주체가 1만 명 미만인 소상공인·개인·단체는 생략할 수 있습니다. 생략해도 개인정보를 다루는 관리자는 개인정보를 안전하게 관리해야 합니다.',
  'kasl.internalPlan.reviewLink': '연간 이행 점검 기록 보기',
  'kasl.policy.status.draft': '초안',
  'kasl.policy.status.scheduled': '시행 예정',
  'kasl.policy.status.current': '시행 중',
  'kasl.policy.status.archived': '이전 버전',
  'kasl.policy.badge.major': '중대한 변경',
  'kasl.policy.badge.reconsent': '다시 동의 필요',
  'kasl.policy.none': '없음',
  'kasl.policy.noCurrent': '시행 중인 {kind}이(가) 없습니다. 초안을 작성해 시행해 주세요.',
  'kasl.policy.noCurrent.scheduled':
    '아직 시행 중인 {kind}이(가) 없습니다. {date}부터 버전 {version}을(를) 시행할 예정입니다.',
  'kasl.policy.create.assistant': '초안 작성 도우미로 시작',
  'kasl.policy.create.assistantOf': '{kind}: 초안 작성 도우미로 시작',
  'kasl.policy.create.copy': '새 버전 만들기',
  'kasl.policy.create.copyOf': '{kind}: 새 버전 만들기(지금 버전을 바탕으로)',
  'kasl.policy.create.blank': '빈 화면으로 시작',
  'kasl.policy.create.blankOf': '{kind}: 빈 화면으로 시작',
  'kasl.policy.guide.show': '작성 순서와 버튼 설명 보기',
  'kasl.policy.guide.order':
    '개인정보 처리방침을 먼저 작성해 시행하고, 그다음 "내부 관리계획" 메뉴에서 내부 관리계획을 작성합니다.',
  'kasl.policy.gap.title': '시행 중인 개인정보 처리방침이 다루지 않아 받지 않는 기능이 있습니다',
  'kasl.policy.gap.GUEST_COMMENTS':
    '비회원 댓글: 이 사이트가 댓글을 작성하는 비회원에게서 받는 개인정보(닉네임, 접속 정보 등)를 다루지 않아 지금은 비회원 댓글을 받지 않습니다.',
  'kasl.policy.gap.VISITOR_AI':
    '방문자 AI: 이 사이트가 방문자의 질문을 지금 설정한 AI 서비스 업체와 국가로 보내는 것을 다루지 않아 지금은 방문자 AI가 방문자의 질문을 받지 않습니다.',
  'kasl.policy.gap.action':
    '아래 개인정보 처리방침에서 달라진 설정을 반영한 새 버전을 만들어 시행하면 받습니다. 본문에 이미 기재했다면 새 버전을 만들어 그대로 시행하면 됩니다. 새 버전이 시행 예정이면 시행일부터 받습니다.',
  'kasl.policy.contactsFirst':
    '초안을 만들기 전에 사이트 설정에서 {items}을(를) 먼저 입력해 주세요. 초안 작성 도우미로 초안을 만들려면 꼭 필요한 값입니다.',
  'kasl.policy.guide.order.child':
    '개인정보 처리방침을 먼저 작성해 시행하고, 그다음 아동용 개인정보 안내(처리방침의 답변을 쉬운 말로 작성합니다)를 작성합니다. 내부 관리계획은 "내부 관리계획" 메뉴에서 작성합니다.',
  'kasl.policy.create.help':
    '시행 중인 버전이 있으면 [새 버전 만들기]가 그 본문을 복사해 편집기에서 엽니다. 변경된 사실은 편집기의 [초안 작성 도우미]로 반영합니다.',
  'kasl.policy.create.help.first':
    '[초안 작성 도우미로 시작]을 누르면 질문에 답하는 화면이 열립니다. 초안은 질문에 모두 답한 뒤 그 화면의 마지막에서 [저장하고 초안 만들기]를 누를 때 답한 내용으로 만들어집니다. 그 전에는 [임시 저장]으로 답변을 저장해 두고 나중에 이어서 답할 수 있습니다. 빈 화면으로 시작해도 편집기의 [초안 작성 도우미]를 나중에 열 수 있습니다.',
  // 초안 작성 도우미: 편집기에서 열고, 답은 사이트에 한 벌만 저장해 모든 문서가 함께 쓴다
  'kasl.policy.questions.title': '{kind} 초안 작성 도우미',
  'kasl.policy.questions.intro':
    '질문에 답하면 그 답변으로 만든 초안을 편집기에 반영합니다. 답변은 사이트에 한 벌만 저장되어 다른 문서와 다음 버전에도 사용됩니다. 질문에 모두 답해야 초안을 만들 수 있습니다.',
  'kasl.policy.questions.backToEditor': '편집기로 돌아가기',
  // 하위 화면 머리의 상위 이름: "{상위}(으)로 돌아가기"에 들어간다
  'kasl.policy.questions.editorParent': '편집기',
  'kasl.policy.questions.noDraft':
    '편집 중인 초안이 없어 답변만 저장합니다. 초안에 반영하려면 문서 목록에서 새 버전을 만들고 편집기의 [초안 작성 도우미]를 엽니다.',
  'kasl.policy.questions.scheduled':
    '시행 예정인 버전(버전 {version})이 있어 여기서는 답변만 저장합니다. 답변을 그 버전에 반영하려면 그 버전의 화면에서 시행 예약을 취소하고, 초안에서 [초안 작성 도우미]를 엽니다.',
  'kasl.policy.questions.draftExists':
    '편집 중인 초안(버전 {version})이 있습니다. 여기서는 답변만 저장합니다. 답변을 초안에 반영하려면 그 초안에서 [초안 작성 도우미]를 엽니다.',
  'kasl.policy.questions.draftExists.link': '그 초안의 초안 작성 도우미 열기',
  'kasl.policy.questions.known.show': '이미 정한 항목 보기',
  'kasl.policy.questions.known.allSet': '모두 입력했습니다.',
  'kasl.policy.questions.known.missingSettings':
    '입력하지 않은 값이 {count}개 있습니다: {names}. 입력해야 초안을 만들 수 있습니다.',
  'kasl.policy.questions.known.missingFile':
    '시스템 설정에서 정하지 않은 값이 {count}개 있습니다: {names}. 초안에 "[작성 필요]"로 표시됩니다. 값을 정하려면 사이트 개발자에게 요청해 주세요.',
  'kasl.policy.questions.known.listedAbove':
    '꼭 필요한 값이 비어 있습니다. 위의 "먼저 입력할 설정이 있습니다."에서 입력할 수 있습니다.',
  'kasl.policy.questions.known.optional':
    '초안에 꼭 필요한 값은 모두 입력했습니다. 입력하지 않은 선택 항목: {names}.',
  'kasl.policy.questions.sharedMarkOf': '{mark}: {kinds}',
  'kasl.policy.questions.known.title': '이미 정한 항목',
  'kasl.policy.questions.known.help':
    '다른 메뉴와 시스템 설정에서 정한 항목입니다. 초안에 자동으로 들어갑니다.',
  'kasl.policy.questions.known.processorName': '개인정보처리자의 이름',
  'kasl.policy.questions.known.officer': '개인정보 보호책임자',
  'kasl.policy.questions.known.accessRequest': '열람 청구 접수 부서',
  'kasl.policy.questions.known.accessContact': '열람 청구 접수 부서의 연락처',
  'kasl.policy.questions.known.backupDays': '백업 보관 날수',
  'kasl.policy.questions.known.privacyRecords': '정보주체 요구·유출 통지·제공 기록의 보관 기간',
  'kasl.policy.questions.known.reportRecords': '신고 기록의 보관 기간',
  'kasl.policy.questions.known.accessLogDays': '방문자 접속 로그의 보관 날수',
  'kasl.policy.questions.known.aiProvider': 'AI 서비스 제공 업체',
  'kasl.policy.questions.known.aiTraining': 'AI 서비스 제공 업체가 입력을 학습에 사용하는지',
  'kasl.policy.questions.known.aiTraining.used': '학습에 사용합니다',
  'kasl.policy.questions.known.aiTraining.not-used': '학습에 사용하지 않습니다',
  'kasl.policy.questions.known.aiRetention': 'AI 서비스 제공 업체의 입력 보존 기간',
  'kasl.policy.questions.known.missingSetting': '입력하지 않음',
  'kasl.policy.questions.known.officerTitle': '개인정보 보호책임자의 직위',
  'kasl.policy.questions.known.officerTitleMissing': '{officer} (직위를 입력하지 않았습니다.)',
  'kasl.policy.questions.known.accessContactMissing':
    '{department} (연락처를 입력하지 않았습니다.)',
  'kasl.policy.questions.known.accessOfficer':
    '따로 두지 않음 (개인정보 보호책임자의 연락처로 안내합니다)',
  'kasl.policy.questions.known.missing': '입력하지 않음 (초안에 "[작성 필요]"로 표시됩니다)',
  'kasl.policy.questions.known.days': '{days}일',
  'kasl.policy.questions.known.noBackup': '백업하지 않음',
  'kasl.policy.questions.known.configFile':
    '시스템 설정에서 정한 항목입니다. 변경하려면 사이트 개발자에게 요청합니다.',
  'kasl.policy.questions.known.commentSettings':
    '[댓글 설정]에서 정한 항목입니다. 변경하려면 댓글 설정 권한이 있는 관리자에게 요청합니다.',
  'kasl.policy.questions.known.group.officer': '운영 주체와 책임자',
  'kasl.policy.questions.known.group.admin': '관리자 계정과 접속',
  'kasl.policy.questions.known.group.training': '개인정보취급자 교육 일정',
  'kasl.policy.questions.known.group.retention': '보관 기간',
  'kasl.policy.questions.known.group.legal': '운영 주체의 법적 성격',
  'kasl.policy.questions.known.group.members': '회원과 게시물',
  'kasl.policy.questions.known.group.comments': '댓글',
  'kasl.policy.questions.known.group.business': '사업자 정보',
  'kasl.policy.questions.known.group.sales': '판매',
  'kasl.policy.questions.known.group.ai': 'AI',
  'kasl.policy.questions.known.change.contacts': '개인정보 처리방침에 기재하는 정보에서 변경',
  'kasl.policy.questions.known.change.siteName': '사이트 이름 변경',
  'kasl.policy.questions.known.change.businessInfo': '사업자 정보에서 변경',
  'kasl.policy.questions.known.change.comments': '댓글 설정에서 변경',
  'kasl.policy.questions.known.change.accessRules': 'IP 접근 제어에서 변경',
  'kasl.policy.questions.known.change.workHours': '근무 시간 기준에서 변경',
  'kasl.policy.questions.known.change.training': '개인정보취급자 교육에서 변경',
  'kasl.policy.questions.known.change.legal': '운영 주체의 법적 성격 보기',
  'kasl.policy.questions.known.adminFile':
    '자동 로그아웃 시간은 시스템 설정에서 정합니다. 변경하려면 사이트 개발자에게 요청합니다.',
  'kasl.policy.questions.known.adminAccounts': '사용 중인 관리자 계정',
  'kasl.policy.questions.known.adminAccounts.count': '{count}개',
  'kasl.policy.questions.known.sessionIdle': '업무 처리가 없으면 자동으로 로그아웃되는 시간',
  'kasl.policy.questions.known.domesticOnly': '관리자 접속은 국내 IP만',
  'kasl.policy.questions.known.allowOnly': '관리자 화면의 전용 허용 IP 목록',
  'kasl.policy.questions.known.workHours': '근무 시간',
  'kasl.policy.questions.known.workHours.unset': '정하지 않음',
  'kasl.policy.questions.known.incident': '침해사고(해킹 등) 신고 대상인지',
  'kasl.policy.questions.known.incident.more':
    '정보통신서비스 제공자는 전기통신사업자와, 영리를 목적으로 전기통신사업자의 전기통신역무를 이용하여 정보를 제공하거나 정보의 제공을 매개하는 자입니다(정보통신망법 제2조 ① 제3호). 침해사고를 알게 된 때부터 24시간 안에 신고하고(제48조의3 ①), 해당하지 않으면 계획에 그 사유를 기재합니다. 이용자에게 알리는 침해사고는 서비스 장애나 기능 중단이 2시간 이상 이어진 경우, 이용자 정보가 분실·도난·유출·변조·훼손·유용되거나 그 가능성이 있는 경우, 이에 준해 이용자 정보보호에 중대한 영향을 미칠 우려가 있는 경우입니다(같은 법 제48조의3 ④, 같은 법 시행령 제58조의9). 알릴 내용과 방법도 계획에 들어갑니다.',
  'kasl.policy.questions.known.incident.yes': '신고 대상입니다',
  'kasl.policy.questions.known.incident.no': '신고 대상이 아닙니다',
  'kasl.policy.questions.known.incident.reason': '신고 대상이 아닌 사유',
  'kasl.policy.questions.list.title': '질문',
  'kasl.policy.questions.none':
    '이 문서에는 따로 묻는 질문이 없습니다. 편집기에서 "[작성 필요]"를 채웁니다.',
  'kasl.policy.questions.lawGap':
    '법령에 정해진 기준이 없어 직접 정해야 하는 항목입니다. 나중을 위해 사유를 함께 입력해 두시기 바랍니다.',
  'kasl.policy.questions.lawGap.later': '선택하면 사유를 입력하는 입력란이 나타납니다.',
  'kasl.policy.questions.reason': '이렇게 정한 사유',
  'kasl.policy.questions.reason.help':
    '선택에 맞는 문장이 있으면 채워 둡니다. 사이트의 사정과 다르면 수정해 주세요. 답변과 함께 저장되고 변경 기록에도 남습니다.',
  'kasl.policy.questions.clear': '답변 삭제',
  'kasl.policy.questions.clearOf': '{label}: 답변 삭제',
  'kasl.policy.questions.cleared':
    '답변을 삭제했습니다. 저장해야 반영되며, 초안을 만들려면 다시 답해야 합니다.',
  'kasl.policy.questions.save': '임시 저장',
  'kasl.policy.questions.save.help': '[임시 저장]은 답변만 저장하고 초안은 변경하지 않습니다.',
  'kasl.policy.questions.saveAndCreate': '저장하고 초안 만들기',
  'kasl.policy.questions.saveAndApply': '저장하고 초안에 반영',
  'kasl.policy.questions.step': '{current}/{total}단계: {title}',
  'kasl.policy.questions.step.help':
    '질문을 {total}단계로 나누어 표시합니다. 답하지 않은 항목이 있어도 다음 단계로 넘어갈 수 있습니다. [임시 저장]은 모든 단계의 답변을 함께 저장하고 초안은 변경하지 않습니다.',
  'kasl.policy.questions.step.skipped':
    '앞에서 선택한 답변에 따라 물을 것이 없는 단계는 제외했습니다: {titles}.',
  'kasl.policy.questions.step.help.draft':
    '초안은 질문에 모두 답한 뒤 마지막 단계의 버튼으로 만들거나 변경합니다.',
  'kasl.policy.questions.missingFirst.title': '먼저 입력할 설정이 있습니다.',
  'kasl.policy.questions.missingFirst.help':
    '초안에 꼭 들어가는 값이라 입력하기 전에는 초안을 만들 수 없습니다. 질문에 답하기 전에 입력해 두면 다시 돌아오지 않아도 됩니다.',
  'kasl.policy.questions.missing.title': '초안을 만들려면 다음 항목을 채워 주세요.',
  'kasl.policy.questions.missing.questions': '답하지 않은 질문 {count}개',
  'kasl.policy.questions.missing.settings': '{screen}에서 입력할 항목 {count}개',
  'kasl.policy.questions.missing.step': '{step}단계: {title}',
  'kasl.policy.questions.missing.answer': '답하러 가기',
  'kasl.policy.questions.missing.other': '{document}에서 답하기',
  'kasl.policy.questions.missing.otherOf': '{label}: {document}에서 답하기',
  'kasl.policy.questions.missing.answerOf': '{label}: 답하러 가기',
  'kasl.policy.questions.missing.field': '초안을 만들려면 답해 주세요.',
  'kasl.policy.questions.missing.confirmField':
    '답변을 확인하거나 수정해 주세요. 그래야 초안을 만들 수 있습니다.',
  'kasl.policy.questions.missing.setting': '설정으로 가기',
  'kasl.policy.questions.missing.settingOf': '{label}: 설정으로 가기',
  'kasl.policy.questions.missing.setting.PROCESSOR_NAME': '개인정보처리자의 이름',
  'kasl.policy.questions.missing.setting.OFFICER':
    '개인정보 보호책임자의 성명이나 담당부서의 이름, 그리고 연락처',
  'kasl.policy.questions.missing.setting.OFFICER_CONTACT':
    '개인정보 보호책임자나 담당부서의 전화번호 또는 이메일',
  'kasl.policy.questions.missing.setting.OFFICER_NAME': '개인정보 보호책임자의 성명',
  'kasl.policy.questions.missing.setting.ACCESS_NOTICE':
    '개인정보 열람 요구에 답변할 때 추가하는 안내 문구를 표시하는 방법',
  'kasl.policy.questions.missing.setting.RECIPIENT_RETENTION': '제공받는 자의 개인정보 보유 기간',
  'kasl.policy.questions.missing.setting.PAYMENT_RECIPIENT':
    '구매자의 정보를 제공받는 결제대행 업체(질문에 입력한 이름과 같은 이름으로 등록)',
  'kasl.policy.questions.missing.setting.RECIPIENT_FACTORS':
    '계속해서 제공하는 근거의 고려 사항마다의 판단 기준',
  'kasl.policy.placeholdersLeft': '[작성 필요] {count}곳이 남아 있습니다. 편집기에서 채워 주세요.',
  'kasl.policy.questions.step.otherErrors': '{steps}단계에 오류가 있는 입력란이 있습니다.',
  'kasl.policy.questions.step.prev': '이전 단계',
  'kasl.policy.questions.step.next': '다음 단계',
  'kasl.policy.questions.step.privacy-1': '처리 근거: 회원',
  'kasl.policy.questions.step.privacy-2': '처리하는 개인정보',
  'kasl.policy.questions.step.privacy-3': '처리 위탁',
  'kasl.policy.questions.step.privacy-4': '해외로 보내는 개인정보: 백업, 서버',
  'kasl.policy.questions.step.privacy-5': '해외로 보내는 개인정보: 접속 중계, 이메일, 그 밖',
  'kasl.policy.questions.step.privacy-6': '재위탁, AI 학습',
  'kasl.policy.questions.step.privacy-6.subcontract': '재위탁',
  'kasl.policy.questions.step.privacy-6.ai': 'AI 학습',
  'kasl.policy.questions.saved': '{time}에 답변을 저장했습니다',
  'kasl.policy.questions.updatedAt': '답변을 마지막으로 저장한 일시: {time}',
  'kasl.policy.questions.sharedMark': '함께 사용됨',
  'kasl.policy.questions.sharedOnce':
    '"{mark}" 표시가 있는 질문의 답변은 {kinds}에 함께 사용됩니다.',
  'kasl.policy.questions.shared': '이 답변은 {kinds}에 함께 사용됩니다.',
  'kasl.policy.questions.added': '새 질문',
  'kasl.policy.questions.confirm.title': '질문이 변경되어 확인이 필요합니다',
  'kasl.policy.questions.confirm.body':
    '저장한 답변은 확인하기 전에는 초안에 사용하지 않습니다. 답변이 변경된 질문에도 맞으면 확인을 표시하고, 아니면 수정해 저장합니다.',
  'kasl.policy.questions.confirm.check': '이 답변이 변경된 질문에도 맞습니다',
  'kasl.policy.questions.derived':
    '개인정보 처리방침의 답변으로 미리 채웠습니다. 어린이가 읽기 쉬운 말로 수정해 주세요.',
  'kasl.policy.questions.urgentBasis':
    '급박하거나 긴급한 경우에만 인정되는 근거입니다. 이 근거를 선택한 사유를 구체적으로 입력해 주세요.',
  'kasl.policy.questions.option.none': '없습니다',
  'kasl.policy.questions.option.text': '있습니다',
  'kasl.policy.questions.option.rows': '수탁자가 있습니다',
  'kasl.policy.questions.option.trustees.none': '수탁자 없음 (위탁하지 않습니다)',
  'kasl.policy.questions.option.trustee': '기재합니다 (권장)',
  'kasl.policy.questions.option.not-trustee': '기재하지 않습니다',
  'kasl.policy.questions.option.entrustment':
    'AI 업체가 우리 사이트의 일을 처리하는 데만 사용합니다 (위탁)',
  'kasl.policy.questions.option.third-party':
    'AI 업체가 자기 제품을 개선하는 데도 사용합니다 (제3자 제공)',
  'kasl.policy.questions.option.payment-agent-trustee.trustee': '기재합니다',
  'kasl.policy.questions.option.payment-agent-trustee.not-used':
    '결제대행 업체를 사용하지 않습니다',
  'kasl.policy.questions.text.law': '근거 법령과 조문',
  'kasl.policy.questions.basis15.article': '제15조 제1항',
  'kasl.policy.questions.basis15.options':
    '선택지는 「개인정보 보호법」 제15조 제1항의 호를 따릅니다. 동의는 제1호, 법령상 의무는 제2호, 계약은 제4호, 급박한 이익은 제5호, 정당한 이익은 제6호, 공공의 안전은 제7호입니다. 제3호(공공기관의 소관 업무)는 공공기관만의 근거라 선택지에 없습니다.',
  'kasl.policy.questions.basis15.summary':
    '개인정보는 정보주체의 동의, 법령상 의무, 공공기관의 소관 업무, 계약, 급박한 이익, 정당한 이익, 공공의 안전 가운데 하나에 해당할 때만 수집·이용할 수 있습니다.',
  'kasl.policy.questions.basis17.article': '제17조 제1항, 제26조 제1항',
  'kasl.policy.questions.basis17.summary':
    '개인정보를 제3자에게 제공하려면 동의 등 제17조 제1항의 근거가 있어야 합니다. 위탁은 위탁하는 업무의 목적 범위 안에서 수탁자가 처리하게 하는 것입니다.',
  'kasl.policy.questions.basis26.article': '제26조 제2항',
  'kasl.policy.questions.basis26.summary':
    '개인정보 처리업무를 위탁하면 위탁하는 업무의 내용과 수탁자(재수탁자를 포함)를 정보주체가 언제든지 쉽게 확인할 수 있게 공개해야 합니다.',
  'kasl.policy.questions.basis23.article': '제23조 제1항',
  'kasl.policy.questions.basis23.summary':
    '사상·신념, 노동조합·정당의 가입·탈퇴, 정치적 견해, 건강, 성생활 등에 관한 정보는 민감정보로, 다른 개인정보의 처리와 별도로 동의를 받았거나 법령이 처리를 요구·허용하는 경우에만 처리할 수 있습니다.',
  'kasl.policy.questions.basis288.article': '제28조의8 제1항, 제2항',
  'kasl.policy.questions.basis288.summary':
    '개인정보는 별도 동의, 법률·조약 등의 특별한 규정, 계약의 체결·이행을 위한 처리위탁·보관, 이전받는 자의 인증, 동등한 보호 수준의 인정 가운데 하나에 해당할 때만 국외로 이전할 수 있습니다. 이전되는 항목, 국가, 시기, 방법, 이전받는 자의 이름과 연락처, 이용 목적과 보유·이용 기간, 거부하는 방법과 절차, 거부의 효과를 정보주체에게 모두 알려야 합니다.',
  'kasl.policy.questions.basis30.article': '제30조 제1항',
  'kasl.policy.questions.basis30.summary':
    '처리방침에는 개인정보의 처리 목적, 처리 및 보유 기간, 제3자 제공, 위탁 등 이 조항이 정한 사항을 포함해야 합니다.',
  'kasl.policy.questions.basisPlan.article': '제4조 제1항',
  'kasl.policy.questions.basisPlan.summary':
    '내부 관리계획에는 보호 조직, 보호책임자, 교육, 접근 권한, 접근통제, 암호화, 접속기록, 악성프로그램 방지, 취약점 점검, 물리적 안전조치, 파기, 유출사고 대응, 위험 분석, 수탁자 관리·감독 등 18가지 사항을 포함해야 합니다. 다만 1만 명 미만의 정보주체에 관하여 개인정보를 처리하는 소상공인·개인·단체는 내부 관리계획을 생략할 수 있습니다.',
  'kasl.policy.questions.basisChild.article': '제22조의2 제3항',
  'kasl.policy.questions.basisChild.summary':
    '만 14세 미만 아동에게 개인정보 처리에 관한 사항을 알릴 때는 이해하기 쉬운 양식과 명확하고 알기 쉬운 언어를 사용해야 합니다.',
  // 질문마다의 문구. 처리방침
  'kasl.policy.questions.q.identity-basis':
    '회원이 본인확인을 한 결과를 어떤 법적 근거로 보관하나요?',
  'kasl.policy.questions.q.identity-basis.short': '본인확인 결과를 처리하는 근거',
  'kasl.policy.questions.q.identity-basis.help':
    '회원이 "내 정보"에서 휴대전화 인증 등으로 본인확인을 하면 그 결과를 보관합니다. 처리방침에는 그 근거를 기재해야 합니다. 선택지의 호는 「개인정보 보호법」 제15조 제1항의 호입니다.',
  'kasl.policy.questions.q.identity-basis.more':
    '어느 쪽인지는 사이트가 본인확인을 사용하는 이유에 달려 있습니다. 보호자의 동의를 받을 때 하는 보호자의 본인확인은 이 질문과 관계없습니다.',
  'kasl.policy.questions.q.invite-basis':
    '회원 가입 초대를 받을 사람의 이메일을 어떤 법적 근거로 사용하나요?',
  'kasl.policy.questions.q.invite-basis.short': '초대받는 사람의 이메일을 처리하는 근거',
  'kasl.policy.questions.q.invite-basis.help':
    '회원 가입 초대를 보내려면 아직 회원이 아닌 사람의 이메일을 저장해야 합니다. 처리방침에는 그 근거를 기재해야 합니다. 선택지의 호는 「개인정보 보호법」 제15조 제1항의 호입니다.',
  'kasl.policy.questions.q.invite-basis.more':
    '근거는 초대하는 이유(내부 구성원의 가입, 가입 권유 등)에 달려 있습니다.',
  'kasl.policy.questions.q.sensitive-items':
    '이 사이트의 회원이라는 사실만으로 그 사람의 민감정보가 드러난다면 다음 중 어떤 것일까요?',
  'kasl.policy.questions.q.sensitive-items.short': '회원이라는 사실로 드러나는 민감정보의 종류',
  'kasl.policy.questions.q.sensitive-items.help':
    '예를 들어 종교 단체의 회원이라는 사실은 그 사람의 종교를 드러냅니다. 해당하는 것을 모두 선택하면 처리방침의 처리 목적·항목 표와 "민감정보의 공개 가능성 및 비공개를 선택하는 방법"에 그대로 들어갑니다.',
  'kasl.policy.questions.q.other-processing':
    '종이 신청서나 전화 접수처럼 이 사이트 밖에서 받는 개인정보가 있나요?',
  'kasl.policy.questions.q.other-processing.short': '사이트 밖에서 받는 개인정보',
  'kasl.policy.questions.q.other-processing.help':
    '이 사이트에서 받는 개인정보는 처리방침에 자동으로 들어갑니다. 종이 신청서, 전화 접수, 방문 접수처럼 사이트 밖에서 받아 보관하는 개인정보는 직접 입력해야 합니다.',
  'kasl.policy.questions.q.identity-trustee': '본인확인 업체를 처리방침의 위탁 목록에 기재할까요?',
  'kasl.policy.questions.q.identity-trustee.short': '위탁 목록에 본인확인 업체를 기재할지',
  'kasl.policy.questions.q.identity-trustee.help':
    '회원의 본인확인은 외부 업체가 처리합니다. 이 일을 맡긴 것으로 보면 위탁 목록에 기재합니다. 계약서에 업체가 본인확인기관으로서 직접 처리한다고 되어 있으면 기재하지 않습니다.',
  'kasl.policy.questions.q.identity-trustee.text': '본인확인 업체의 법인 이름',
  'kasl.policy.questions.q.payment-agent-trustee':
    '결제대행 업체를 처리방침의 위탁 목록에 기재할까요?',
  'kasl.policy.questions.q.payment-agent-trustee.short': '위탁 목록에 결제대행 업체를 기재할지',
  'kasl.policy.questions.q.payment-agent-trustee.help':
    '결제대행 업체(PG사)와 맺은 계약서나 업체의 안내에 결제 처리를 "위탁"한다고 되어 있으면 위탁 목록에 기재합니다.',
  'kasl.policy.questions.q.payment-agent-trustee.more':
    '결제대행 업체가 이 사이트의 일을 대신하는 수탁자인지, 자기 책임으로 결제 정보를 처리하는 별도의 사업자인지는 법령과 개인정보보호위원회의 안내서가 정하지 않았습니다. 그래서 운영 주체가 계약서와 업체의 안내를 확인해 정합니다.\n위탁 목록에 기재하지 않으면, 구매자가 결제 화면에 직접 입력하는 정보는 그 업체의 처리방침에 따른다고 이 사이트의 처리방침에 기재합니다. 이때 이 사이트가 구매자의 이름이나 연락처를 그 업체에 넘기면 개인정보의 제3자 제공이므로, 처리방침의 제3자 제공 항목에도 기재합니다(개인정보 보호법 제30조 제1항 제3호).',
  'kasl.policy.questions.q.payment-agent-trustee.text': '결제대행 업체의 법인 이름',
  'kasl.policy.questions.q.trustees.sellingNote':
    '상품의 배송을 맡긴 택배 업체도 입력해 주세요. 구매자나 받는 사람의 이름, 주소, 연락처를 넘기기 때문입니다.',
  'kasl.policy.questions.q.trustees':
    '서버 운영이나 이메일 발송같이 개인정보를 다루는 일을 다른 외부 업체에 맡겼나요?',
  'kasl.policy.questions.q.trustees.short': '개인정보 처리업무의 수탁자',
  'kasl.policy.questions.q.trustees.help':
    '개인정보를 다루는 일을 외부 업체(수탁자)에 맡겼으면 업체 이름과 맡긴 일을 처리방침에 공개해야 합니다. 이름을 "등"으로 줄이지 않습니다. 개인정보를 저장하는 클라우드 서버는 해당하는 경우가 많습니다. 저장 내용을 암호화해도 업체가 실제로 접근할 수 있으면 해당합니다.',
  'kasl.policy.questions.q.trustees.more':
    '아래를 하나씩 확인해 주세요. 외부 업체가 개인정보를 저장하거나 볼 수 있는 곳이 하나라도 있으면 "수탁자가 있습니다"를 선택합니다.\n- 사이트가 실행되는 서버와 데이터베이스. 예: AWS 같은 클라우드\n- 백업과 접속 기록을 보관하는 저장소\n- 방문자의 접속을 중계하는 서비스(CDN, 보안 서비스). 예: Cloudflare\n- 이메일이나 문자의 발송\n- 서버나 사이트의 유지보수\n업체 이름은 예시입니다. 이 사이트가 실제로 이용하는 업체를 입력해 주세요. 한 업체가 여러 일을 하면 한 행에 모아 입력해도 되지만, 맡긴 일은 빠짐없이 입력합니다.\n수탁자와 재수탁자를 모두 처리방침에 공개해야 합니다(개인정보 보호법 제26조 제2항). 일을 맡긴 호스팅 회사가 자기 이름으로 계약해 AWS를 사용하면 AWS는 재수탁자이므로 재수탁자 질문에 입력합니다.\n잘 모르면 사이트를 만들었거나 서버를 관리하는 담당자에게 이렇게 물어봐 주세요. "우리 사이트의 서버, 데이터베이스, 백업, 접속 중계, 이메일·문자 발송, 유지보수에 외부 업체를 이용하나요? 업체마다 계약서에 기재된 정식 이름, 맡긴 일, 개인정보를 저장하는 나라를 알려 주세요."\n클라우드 업체가 수탁자인지는 업체가 하는 일과 접근권한을 보고 판단합니다(개인정보보호위원회의 통합 안내서, 2025년 7월). 수탁자가 없으면 "수탁자 없음"을 선택합니다. AI·본인확인 수탁자도 없으면 처리방침에 "개인정보 처리업무를 위탁하지 않습니다."라고 기재합니다. 처리방침의 위탁 항목과 내부 관리계획의 수탁자 관리·감독에 함께 사용됩니다.',
  'kasl.policy.questions.q.trustees.name': '수탁자 이름',
  'kasl.policy.questions.q.trustees.task': '위탁 업무',
  'kasl.policy.questions.q.trustees.row': '{number}번째 수탁자',
  'kasl.policy.questions.q.trustees.add': '수탁자 추가',
  'kasl.policy.questions.q.subcontract':
    '일을 맡은 외부 업체가 개인정보를 다루는 일을 또 다른 업체에 맡겼나요?',
  'kasl.policy.questions.q.subcontract.short': '재수탁자',
  'kasl.policy.questions.q.subcontract.help':
    '다시 맡은 업체(재수탁자)도 처리방침에 공개해야 합니다. 업체가 재수탁자를 공개한 페이지가 있으면 그 주소를 입력하는 방법을 권장합니다. 다시 맡긴 업체가 없으면 "재위탁이 없습니다"를 선택합니다.',
  'kasl.policy.questions.q.subcontract.more':
    '재수탁자도 처리방침에 공개해야 합니다(개인정보 보호법 제26조 제2항). 일을 맡긴 호스팅 회사가 자기 이름으로 계약해 AWS를 사용하면 AWS가 재수탁자입니다.\n큰 클라우드 업체는 대개 재수탁자 목록을 페이지로 공개합니다. 그 주소를 입력하면 업체가 목록을 변경해도 처리방침을 수정하지 않아도 됩니다. 예(2026년 12월에 확인한 주소):\n- AWS: https://aws.amazon.com/compliance/sub-processors/\n- Cloudflare: https://www.cloudflare.com/gdpr/subprocessors/\n업체 이름은 예시입니다. 이 사이트가 실제로 이용하는 업체의 페이지를 입력해 주세요.\n개인정보 처리방침 작성지침은 수탁자의 개인정보 처리방침을 링크해 재수탁자와 그 업무를 알릴 수 있다고 안내합니다. 처리방침이 아닌 목록 페이지에 관한 설명은 없으므로, 업체의 처리방침에 재수탁자가 기재되어 있으면 그 주소를 먼저 입력해 주세요.\n공개한 페이지가 없는 업체에는 이렇게 물어봐 주세요. "우리 사이트의 개인정보를 다루는 일을 다른 업체에 다시 맡겼나요? 맡겼으면 그 업체의 정식 이름과 맡긴 일을 알려 주세요. 재수탁자를 공개한 페이지가 있으면 주소도 알려 주세요."\n수탁자가 일을 다시 맡기려면 이 사이트 운영 주체의 동의를 받아야 합니다(개인정보 보호법 제26조 제6항). 계약서에 재위탁의 범위와 조건, 통지와 승인 절차를 미리 정해 두고, 재위탁한 뒤에 통지받는 방식으로 동의해도 됩니다(개인정보보호위원회의 통합 안내서, 2025년 7월).',
  'kasl.policy.questions.overseas.intro':
    '사이트의 서버, 백업 저장소, 접속 중계 서비스, 이메일 발송 서비스가 해외에 있으면 방문자와 회원의 개인정보가 해외로 갑니다. 여기에 답하면 방문자와 회원이 보는 처리방침의 표와, 방문자가 개인정보를 입력하는 양식의 안내가 함께 만들어집니다.',
  'kasl.policy.questions.overseas.intro.timing':
    '답변은 처리방침을 시행한 때부터 양식에 적용되므로, 개인정보를 해외로 보내기 시작하기 전에 처리방침을 먼저 시행해 주세요. 잘 모르는 질문은 사이트 개발자나 서버를 관리하는 담당자에게 물어봐 주세요.',
  'kasl.policy.questions.overseas.intro.ai':
    'AI 기능에 입력한 내용을 AI 업체로 보내는 일은 시스템 설정에서 가져와 처리방침에 따로 기재합니다. 여기에서는 묻지 않습니다.',
  'kasl.policy.questions.q.overseas-backup': '백업을 해외에 보관하나요?',
  'kasl.policy.questions.q.overseas-backup.short': '백업과 접속기록의 해외 보관',
  'kasl.policy.questions.q.overseas-backup.help':
    '사이트의 자료를 복사해 다른 곳에 보관하는 것이 백업입니다. 백업에는 사이트가 저장하는 모든 개인정보가 들어 있습니다.',
  'kasl.policy.questions.q.overseas-hosting': '서버나 데이터베이스가 해외에 있나요?',
  'kasl.policy.questions.q.overseas-hosting.short': '해외에 있는 서버와 데이터베이스',
  'kasl.policy.questions.q.overseas-hosting.help':
    '사이트가 돌아가는 서버와 자료를 저장하는 데이터베이스가 있는 곳을 묻습니다. 업체가 어느 나라 회사인지가 아니라 서버가 있는 곳으로 답합니다. 선택한 나라는 개인정보가 수집·처리되는 국가로도 처리방침에 기재합니다.',
  'kasl.policy.questions.q.overseas-relay':
    '방문자의 접속을 중계하는 서비스가 해외 업체의 것인가요?',
  'kasl.policy.questions.q.overseas-relay.short': '해외 업체의 접속 중계',
  'kasl.policy.questions.q.overseas-relay.help':
    '방문자와 사이트 사이에서 접속을 받아 넘겨주고 공격을 차단하는 서비스입니다(흔히 CDN, 웹 방화벽이라고 부릅니다). 방문자가 사이트에 입력해 보내는 내용이 모두 이 서비스를 지나갑니다.',
  'kasl.policy.questions.q.overseas-mail': '사이트의 이메일을 해외에서 처리하는 서비스로 보내나요?',
  'kasl.policy.questions.q.overseas-mail.short': '해외 서비스를 통한 이메일 발송',
  'kasl.policy.questions.q.overseas-mail.help':
    '가입 확인, 비밀번호 재설정, 문의에 대한 답변 알림 같은 이메일을 회원이나 방문자에게 보내는 서비스를 묻습니다. 받는 사람의 이메일 주소와 이메일 내용이 그 서비스로 갑니다.',
  'kasl.policy.questions.q.overseas-other': '그 밖에 해외 업체로 보내는 개인정보가 있나요?',
  'kasl.policy.questions.q.overseas-other.short': '그 밖의 국외 이전',
  'kasl.policy.questions.q.overseas-other.help':
    '백업과 접속기록, 서버, 접속 중계, 이메일 외에 방문자나 회원의 개인정보를 해외로 보내는 일이 있는지 묻습니다. 예: 해외 업체의 채팅, 설문, 통계 도구',
  'kasl.policy.questions.q.overseas-hosting.trustee':
    '서버를 맡긴 업체의 이름은 한국에 있는 서버만 사용하더라도 수탁자 질문에 입력합니다.',
  'kasl.policy.questions.q.ai-training-role':
    'AI 업체가 이 사이트의 AI 기능에 입력한 내용을 학습에 사용하는 것을 처리방침에 어떻게 기재할까요?',
  'kasl.policy.questions.q.ai-training-role.optionsNote':
    '위탁과 제3자 제공을 나눈 대법원 판례의 기준이며, AI 학습에 관한 판단은 아닙니다.',
  'kasl.policy.questions.q.ai-training-role.short': 'AI 업체의 학습 활용을 기재하는 방법',
  'kasl.policy.questions.q.ai-training-role.help':
    'AI 업체가 입력한 내용을 자기 모델의 학습에 사용할 수 있습니다. 이것이 업무를 맡긴 것(위탁)인지 제3자에게 제공한 것인지에 따라 처리방침에 기재하는 자리가 달라집니다. 법령에 정해진 기준이 없어 업체의 약관을 보고 직접 정해야 합니다.',
  'kasl.policy.questions.q.ai-training-role.more':
    '처리방침, 내부 관리계획, 아동용 개인정보 안내가 이 답변 하나를 함께 사용합니다.',
  // 질문마다의 문구. 아동용 개인정보 안내(처리방침의 답으로 미리 채우는 파생 질문)
  'kasl.policy.questions.q.child-other-processing':
    '사이트 밖에서 받는 개인정보를 이용하는 일 (쉬운 말)',
  'kasl.policy.questions.q.child-other-processing.help':
    '처리방침의 "종이 신청서나 전화 접수처럼 이 사이트 밖에서 받는 개인정보가 있나요?" 질문에 답한 것을 쉬운 말로 입력합니다.',
  'kasl.policy.questions.q.child-trustees': '일을 맡긴 곳 (쉬운 말)',
  'kasl.policy.questions.q.child-trustees.help':
    '수탁자와 맡긴 일을 쉬운 말로 입력합니다. 이름 없이 맡긴 일만 입력해도 됩니다.',
  'kasl.policy.questions.q.child-overseas-other':
    '그 밖에 다른 나라로 가는 어린이의 정보 (쉬운 말)',
  'kasl.policy.questions.q.child-overseas-other.help':
    '처리방침의 "그 밖에 해외 업체로 보내는 개인정보가 있나요?" 질문에 답한 것을 어린이가 읽기 쉬운 말로 입력합니다. 백업, 서버, 접속 중계, 이메일, AI 기능으로 가는 정보는 안내에 쉬운 말로 자동으로 기재합니다.',
  'kasl.policy.questions.q.child-admin-ai': '관리자가 AI에 어린이의 정보를 입력하는지',
  'kasl.policy.questions.q.child-admin-ai.help':
    '관리자만 AI 기능을 사용하는 사이트에서, 관리자가 AI에 어린이의 정보를 입력하는 일이 있는지 입력합니다. 예: 글쓰기를 돕는 AI 기능에 어린이 회원의 이름이나 어린이가 작성한 글을 붙여 넣는 일',
  // 이용약관의 도우미
  'kasl.policy.questions.basisTermsClause.article': '제3조, 제6조 제2항, 제9조',
  'kasl.policy.questions.basisTermsClause.summary':
    '약관의 중요한 내용은 가입하는 사람이 알 수 있게 밝혀야 하고, 예상하기 어려운 조항이나 계약을 부당하게 해지할 수 있게 하는 조항은 효력이 없을 수 있습니다. 그래서 가입할 수 있는 사람의 기준을 약관에 기재해 둡니다.',
  'kasl.policy.questions.basisTermsMeasures.article': '제44조의2 제5항',
  'kasl.policy.questions.basisTermsMeasures.summary':
    '정보통신서비스 제공자는 권리침해 정보에 필요한 조치의 내용과 절차를 미리 약관에 구체적으로 밝혀야 합니다. 조치에 관한 문의와 이의를 받는 곳도 그 절차에 들어갑니다.',
  'kasl.policy.questions.basisShipping.article':
    '제18조 제9항·제10항, 전자상거래 등에서의 소비자보호 지침 Ⅲ.1',
  'kasl.policy.questions.basisShipping.summary':
    '청약철회를 하면 상품을 돌려보내는 비용은 구매자가, 상품이 표시·광고나 계약 내용과 다를 때의 비용은 판매자가 부담합니다. 처음 상품을 보낼 때의 배송비는 지침이 판매자와 구매자의 약정에 맡겼습니다.',
  'kasl.policy.questions.basisWithdrawal.article': '제17조 제1항, 제35조',
  'kasl.policy.questions.basisWithdrawal.summary':
    '구매자는 계약 내용을 적은 문서를 받은 날(상품을 더 늦게 받았으면 상품을 받은 날)부터 7일 안에 청약철회를 할 수 있습니다. 이보다 구매자에게 불리하게 정한 약정은 효력이 없습니다.',
  'kasl.policy.questions.terms.intro':
    '질문에 답하면 그 답변으로 만든 초안을 편집기에 반영합니다. 답변은 저장되어 다음 버전에도 사용됩니다. 질문에 모두 답해야 초안을 만들 수 있습니다.',
  'kasl.policy.questions.terms.notice.title': '이 초안을 사용하기 전에',
  'kasl.policy.questions.terms.notice.scope':
    '이 초안의 회원에 관한 조항은 무료 회원 서비스를 기준으로 만듭니다.',
  'kasl.policy.questions.terms.notice.scope.guest':
    '이 초안의 게시물에 관한 조항은 가입하지 않은 방문자가 댓글 같은 게시물을 등록하는 무료 서비스를 기준으로 만듭니다. 방문자에게 동의를 받지 않으므로 운영자가 하는 일과 게시 기준만 기재합니다.',
  'kasl.policy.questions.terms.notice.notSelling':
    '사이트에서 물건이나 유료 서비스를 판매하게 되면 사이트 개발자에게 알려 주세요. 사이트 개발자가 판매 설정을 활성화해야 주문, 결제, 청약철회의 조항과 사업자 정보의 표시가 들어갑니다.',
  'kasl.policy.questions.terms.notice.selling':
    '이 초안에는 사이트에서 판매하는 것({kinds})의 주문, 결제, 공급, 청약철회와 환급의 조항이 들어 있습니다. 조항은 사이트가 주문받는 실제 절차와 맞아야 합니다. 계약이 성립하는 시점과 "주문 내역" 화면의 이름이 실제와 다르면 수정해 주세요.',
  'kasl.policy.questions.terms.notice.selling.recurring':
    '이 초안에는 사이트에서 판매하는 것({kinds})의 주문, 결제, 공급, 청약철회와 환급, 정기 결제의 조항이 들어 있습니다. 조항은 사이트가 주문받는 실제 절차와 맞아야 합니다. 계약이 성립하는 시점과 "주문 내역" 화면의 이름이 실제와 다르면 수정해 주세요.',
  'kasl.policy.questions.terms.notice.selling.excluded':
    '다음은 이 초안이 다루지 않습니다: 다른 판매자의 상품을 대신 판매하는 장터(통신판매중개), 방문판매·전화권유판매·다단계판매, 위약금이 있거나 약정 기간을 채워야 하는 계약, 해지해도 환급하지 않는 방법만 있는 정기 결제, 판매자가 대금을 직접 나누어 받는 할부와 선불식 할부(구매자가 결제 화면에서 선택하는 신용카드 할부는 다룹니다), 상품권과 돈을 받고 충전하는 포인트, 식품·의약품·주류처럼 따로 허가나 신고가 필요한 품목, 해외 사업자의 판매. 구매자에게 무료로 주는 적립금을 운영하면 적립 기준, 유효기간, 환급할 때의 처리를 초안에 직접 기재해 주세요.',
  'kasl.policy.questions.terms.notice.start':
    '초안은 시작점입니다. 시행하기 전에 사이트의 실제 운영과 맞는지 확인해 주세요.',
  'kasl.policy.questions.terms.notice.standard':
    '이 초안은 공정거래위원회의 표준약관이 아닙니다. 표준약관의 구성과 기준을 참고해 새로 작성한 것이므로 표준약관 표지를 붙일 수 없습니다.',
  'kasl.policy.questions.terms.notice.selling.standard':
    '이 초안은 공정거래위원회의 표준약관이 아닙니다. 법령을 근거로 새로 작성한 것이므로 표준약관 표지를 붙일 수 없습니다.',
  'kasl.policy.questions.terms.notice.standard.basis.article':
    '제19조의3 제8항, 제34조 제1항 제1호',
  'kasl.policy.questions.terms.notice.standard.basis.summary':
    '표준약관과 다르게 정한 내용이 있는 약관에는 표준약관 표지를 사용할 수 없습니다. 어기면 5천만원 이하의 과태료를 받을 수 있습니다.',
  'kasl.policy.questions.known.siteName': '사이트 이름',
  'kasl.policy.questions.known.signupMode': '가입 방식',
  'kasl.policy.questions.known.signupMode.open': '누구나 가입',
  'kasl.policy.questions.known.signupMode.approval': '승인제 (관리자가 승인한 뒤 가입)',
  'kasl.policy.questions.known.signupMode.invite': '초대제 (초대받은 사람만 가입)',
  'kasl.policy.questions.known.signupMode.closed': '가입을 받지 않음',
  'kasl.policy.questions.known.under14': '만 14세 미만의 가입',
  'kasl.policy.questions.known.under14.block': '받지 않음',
  'kasl.policy.questions.known.under14.guardian-consent': '법정대리인의 동의를 받아 가입',
  'kasl.policy.questions.known.approvalRetention': '승인을 기다리는 가입 신청의 보관 기간',
  'kasl.policy.questions.known.dormantPurge': '오래 이용하지 않은 계정을 삭제하기까지의 기간',
  'kasl.policy.questions.known.dormantPurge.off': '삭제하지 않음',
  'kasl.policy.questions.known.comments': '회원의 댓글 작성',
  'kasl.policy.questions.known.guestComments': '비회원의 댓글 작성',
  'kasl.policy.questions.known.uploads': '회원의 이미지 업로드',
  'kasl.policy.questions.known.used': '사용함',
  'kasl.policy.questions.known.notUsed': '사용하지 않음',
  'kasl.policy.questions.known.salesKinds': '판매하는 것',
  'kasl.policy.questions.known.salesKinds.goods': '배송하는 물건',
  'kasl.policy.questions.known.salesKinds.digital': '디지털 콘텐츠',
  'kasl.policy.questions.known.salesKinds.service': '용역·이용권',
  'kasl.policy.questions.known.salesBuyers': '주문할 수 있는 사람',
  'kasl.policy.questions.known.salesBuyers.members': '회원만',
  'kasl.policy.questions.known.salesBuyers.anyone': '가입하지 않은 방문자도',
  'kasl.policy.questions.known.salesRecurring': '정기 결제',
  'kasl.policy.questions.known.salesRecurring.none': '사용하지 않음',
  'kasl.policy.questions.known.salesRecurring.prorated-refund':
    '사용함(해지하면 바로 끝나고 이용하지 않은 만큼 환급)',
  'kasl.policy.questions.known.salesRecurring.period-end-or-refund':
    '사용함(해지하면 결제한 기간까지 이용하거나, 구매자가 원하면 바로 끝나고 이용하지 않은 만큼 환급)',
  'kasl.policy.questions.known.salesEscrow': '구매안전서비스',
  'kasl.policy.questions.known.salesEscrow.deposit': '결제대금 예치(에스크로)',
  'kasl.policy.questions.known.salesEscrow.insurance': '소비자피해보상보험',
  'kasl.policy.questions.known.salesEscrow.not-applicable': '적용 대상 아님',
  'kasl.policy.questions.known.salesEscrow.unset': '아직 입력하지 않음(사업자 정보에서 입력)',
  'kasl.policy.questions.known.salesContact': '구매자의 문의를 받는 연락처',
  'kasl.policy.questions.missing.setting.BUSINESS_INFO': '구매자의 문의를 받는 연락처',
  'kasl.policy.questions.missing.setting.SITE_NAME': '사이트 이름',
  'kasl.policy.questions.option.disallow': '허용하지 않음',
  'kasl.policy.questions.option.allow': '허용함',
  'kasl.policy.questions.q.terms-automated-signup': 'AI·자동 프로그램에 의한 가입과 이용',
  'kasl.policy.questions.q.terms-automated-signup.help':
    'AI 에이전트나 매크로 같은 자동 프로그램이 스스로 가입하고 회원으로 활동하는 것을 받을지 정합니다. 선택한 대로 약관에 조항이 들어갑니다. 법에 정해진 답변이 없어 사이트가 직접 선택합니다.',
  'kasl.policy.questions.q.terms-automated-signup.note.clauseOnly':
    '이 조항은 가입을 기술적으로 차단하는 장치가 아닙니다. "허용하지 않음"을 선택해도 자동 프로그램이 가입을 시도할 수 있고, 약관은 그런 계정을 발견했을 때 이용을 정지하거나 이용계약을 해지하는 근거가 됩니다.',
  'kasl.policy.questions.q.terms-automated-signup.note.mode':
    '실제로 줄이려면 가입 방식을 함께 봅니다. 지금 가입 방식: {mode}.',
  'kasl.policy.questions.q.terms-automated-signup.note.modes.approval':
    '승인제: 관리자가 신청을 보고 승인합니다.',
  'kasl.policy.questions.q.terms-automated-signup.note.modes.invite':
    '초대제: 관리자가 초대한 사람만 가입합니다.',
  'kasl.policy.questions.q.terms-automated-signup.note.approval':
    '지금 가입 방식은 승인제라, 관리자가 가입할 사람을 정할 때 제외할 수 있습니다.',
  'kasl.policy.questions.q.terms-automated-signup.note.invite':
    '지금 가입 방식은 초대제라, 관리자가 가입할 사람을 정할 때 제외할 수 있습니다.',
  'kasl.policy.questions.q.terms-automated-signup.note.modeChange':
    '가입 방식은 시스템 설정에서 정한 항목입니다. 변경하려면 사이트 개발자에게 요청합니다.',
  'kasl.policy.questions.q.terms-automated-signup.note.crawlers':
    '로그인하지 않은 방문자나 검색·AI 수집 로봇이 공개 화면을 읽어 가는 것은 이 항목과 상관없습니다. 그것은 사이트 설정의 "검색·AI 수집"에서 정합니다.',
  'kasl.policy.questions.q.terms-eligibility': '가입할 수 있는 사람',
  'kasl.policy.questions.q.terms-eligibility.help':
    '승인하거나 초대하는 기준을 약관에 기재합니다. 기준이 약관에 없으면 가입을 거절하거나 자격 없는 회원의 이용을 중지한 이유를 설명하기 어렵습니다.',
  'kasl.policy.questions.q.terms-post-kind': '방문자가 등록하는 게시물의 종류',
  'kasl.policy.questions.q.terms-post-kind.help':
    '약관에서 말하는 "게시물"이 무엇인지 입력합니다. 신고를 받고 조치하는 대상이 됩니다.',
  'kasl.policy.questions.q.terms-sales-withdrawal': '구매자가 구매를 취소(청약철회)할 수 있는 기간',
  'kasl.policy.questions.q.terms-sales-withdrawal.help':
    '구매자는 계약 내용을 적은 문서를 받은 날과 상품을 받은 날 가운데 늦은 날부터 7일 안에 이유 없이 구매를 취소할 수 있습니다. 판매자가 더 긴 기간을 약속할 수는 있지만 줄일 수는 없습니다. 구매자에게 더 긴 기간을 약속하고 있으면 그 일수를 입력합니다.',
  'kasl.policy.questions.q.terms-sales-shipping':
    '구매자가 마음을 바꾸어 상품을 반품하면, 주문할 때 낸 배송비를 구매자에게 돌려주나요?',
  'kasl.policy.questions.q.terms-sales-shipping.help':
    '구매자가 주문할 때 낸 배송비를 누가 부담하는지 약관에 기재하지 않으면, 판매자가 구매자에게 돌려주는 것으로 해석될 수 있습니다. 답변은 약관의 환급 조항에 들어갑니다.',
  'kasl.policy.questions.q.terms-sales-shipping.more':
    '전자상거래법은 반품하는 상품을 돌려보내는 비용을 구매자가 부담한다고만 정했습니다. 주문할 때 낸 배송비를 누가 부담하는지는 판매자와 구매자가 정할 수 있습니다.\n상품이 표시·광고나 계약 내용과 다르면 이 답변과 관계없이 판매자가 배송비를 모두 부담합니다.\n구매자가 신용카드로 2개월 이상에 걸쳐 3회 이상 나누어 내는 20만 원 이상의 주문은 「할부거래에 관한 법률」에 따라서도 청약철회할 수 있습니다. 이때는 상품을 돌려보내는 비용을 판매자가 부담하며, 초안에 이 조항이 들어 있습니다.',
  // 초안에 넣기: 빈 본문이면 바로, 내용이 있으면 전체 바꾸기와 항목만 골라 넣기 가운데 고른다
  'kasl.policy.apply.title': '초안에 반영',
  'kasl.policy.apply.help':
    '답변을 저장했습니다. 편집기에 이미 내용이 있어 반영하는 방법을 선택해야 합니다.',
  'kasl.policy.apply.mode': '반영하는 방법',
  'kasl.policy.apply.whole': '전체 변경',
  'kasl.policy.apply.whole.help':
    '본문 전체를 답변으로 만든 초안으로 변경합니다. 편집기에서 직접 수정한 내용은 사라집니다.',
  'kasl.policy.apply.sections': '변경되는 항목만 선택해 반영',
  'kasl.policy.apply.sections.help':
    '항목마다 변경되는 내용을 보고 반영할지 선택합니다. 선택하지 않은 항목은 그대로 둡니다.',
  'kasl.policy.apply.mode.required': '반영하는 방법을 선택해 주세요.',
  'kasl.policy.apply.next': '다음',
  'kasl.policy.apply.back': '이전',
  'kasl.policy.apply.confirm.title': '본문 전체 변경',
  'kasl.policy.apply.confirm.body': '편집기의 본문이 아래 표처럼 변경됩니다.',
  'kasl.policy.apply.confirm.action': '전체 변경',
  'kasl.policy.apply.diff.caption': '현재 본문과 답변으로 만든 본문의 차이',
  'kasl.policy.apply.noChange': '답변으로 만든 본문이 현재 본문과 같습니다.',
  'kasl.policy.apply.done': '답변으로 만든 초안을 본문에 반영했습니다.',
  // 편집기의 도구: 초안 작성 도우미, 미리 보기, 이름만 변경 도우미
  'kasl.policy.helper.open': '초안 작성 도우미',
  'kasl.policy.edit.empty':
    '본문이 비어 있습니다. [초안 작성 도우미]로 질문에 답해 초안을 반영하거나, 편집기에 직접 작성합니다.',
  'kasl.policy.preview.show': '미리 보기',
  'kasl.policy.preview.hide': '미리 보기 닫기',
  'kasl.policy.preview.title': '미리 보기',
  'kasl.policy.preview.help':
    '마지막으로 저장한 본문을 공개 화면과 같은 모양으로 표시합니다. 목차는 여기에 표시되지 않고, 공개 화면에 자동으로 붙습니다(제목이 둘 이상일 때). 본문에 직접 기재하지 않아도 됩니다.',
  'kasl.policy.preview.unsaved':
    '저장하지 않은 변경은 미리 보기에 표시되지 않습니다. 먼저 초안을 저장해 주세요.',
  'kasl.policy.preview.empty': '저장한 본문이 비어 있습니다.',
  'kasl.policy.rename.notice':
    '본문에 직전 버전의 개인정보처리자 이름 "{from}"이(가) 있습니다. 지금 이름은 "{to}"입니다.',
  'kasl.policy.rename.action': '이름만 변경 도우미',
  'kasl.policy.rename.confirm.title': '개인정보처리자 이름 변경',
  'kasl.policy.rename.confirm.body':
    '본문의 "{from}" {count}곳을 "{to}"(으)로 변경합니다. 바로 뒤의 조사도 새 이름에 맞춥니다. 변경한 본문은 편집기에 들어가고, 저장해야 반영됩니다.',
  'kasl.policy.rename.confirm.action': '편집기에 반영',
  'kasl.policy.rename.diff.caption': '이름을 변경하면 달라지는 내용',
  'kasl.policy.rename.done':
    '{time}에 편집기의 본문에서 이름을 변경했습니다. 확인한 뒤 저장해 주세요.',
  // 항목 다시 만들기. 도우미의 "바뀌는 항목만 골라 넣기"가 쓴다
  'kasl.policy.sections.title': '변경되는 항목만 선택해 반영',
  'kasl.policy.sections.help':
    '현재 답변과 설정으로 항목 하나만 새로 만듭니다. 다른 항목은 그대로 둡니다.',
  'kasl.policy.sections.preamble': '머리말',
  'kasl.policy.sections.regenerate': '이 항목 다시 만들기',
  'kasl.policy.sections.regenerateOf': '{heading}: 이 항목 다시 만들기',
  'kasl.policy.sections.fillIns': '[작성 필요] {count}곳',
  'kasl.policy.sections.edited': '직접 수정한 항목',
  'kasl.policy.sections.differs': '다시 만들면 내용이 변경됩니다',
  'kasl.policy.sections.same': '변경 없음',
  'kasl.policy.sections.unavailable':
    '현재 설정으로 만든 초안에는 이 제목의 항목이 없어 다시 만들 수 없습니다',
  'kasl.policy.rename.dirty':
    '저장하지 않은 변경이 있어 이름을 변경할 수 없습니다. 먼저 초안을 저장해 주세요.',
  'kasl.policy.sections.done': '{time}에 "{heading}" 항목을 다시 만들었습니다',
  'kasl.policy.sections.missing': '초안에 없는 항목',
  'kasl.policy.sections.missing.help':
    '현재 설정으로 만든 초안에는 있는 항목입니다. 추가하면 이 자리에 들어갑니다',
  'kasl.policy.sections.missing.summary': '초안에 없는 항목이 {count}개 있습니다: {names}.',
  'kasl.policy.sections.numbers':
    '항목 번호가 현재 설정으로 만든 초안과 다릅니다. 항목을 추가하거나 다시 만들어도 다른 항목의 번호는 변경되지 않습니다. 삭제할 항목이 있으면 먼저 삭제하고, 편집기에서 번호가 겹치지 않는지, 본문에 "제17조"처럼 기재한 번호가 맞는지 확인해 주세요.',
  'kasl.policy.sections.retired':
    '현재 설정으로 만든 초안에는 없는 항목입니다. 필요하지 않으면 삭제해 주세요',
  'kasl.policy.sections.remove': '이 항목 삭제',
  'kasl.policy.sections.removeOf': '{heading}: 이 항목 삭제',
  'kasl.policy.sections.remove.body':
    '"{heading}" 항목을 초안에서 삭제합니다. 나머지 항목이 자동으로 작성된 그대로이면 뒤에 오는 항목의 번호와 본문의 "제○조"도 함께 맞춥니다. 직접 수정하거나 추가한 항목, 아직 추가하지 않은 항목이 있으면 번호는 그대로 두며, 삭제한 뒤 확인할 내용을 알립니다.',
  'kasl.policy.sections.remove.edited.body':
    '"{heading}" 항목은 직접 수정한 내용이 있습니다. 삭제하면 그 내용도 함께 사라집니다. 나머지 항목이 자동으로 작성된 그대로이면 뒤에 오는 항목의 번호와 본문의 "제○조"도 함께 맞춥니다. 직접 수정하거나 추가한 항목, 아직 추가하지 않은 항목이 있으면 번호는 그대로 두며, 삭제한 뒤 확인할 내용을 알립니다.',
  'kasl.policy.sections.remove.action': '삭제',
  'kasl.policy.sections.remove.caption': '"{heading}" 항목에서 삭제할 내용',
  'kasl.policy.sections.remove.after': '삭제한 뒤',
  'kasl.policy.sections.removed': '{time}에 "{heading}" 항목을 삭제했습니다',
  'kasl.policy.sections.insert': '이 항목 추가',
  'kasl.policy.sections.insertOf': '{heading}: 이 항목 추가',
  'kasl.policy.sections.insert.body':
    '"{heading}" 항목을 초안에 추가합니다. 같은 내용을 다른 제목으로 이미 작성했으면 겹치지 않는지 확인해 주세요.',
  'kasl.policy.sections.insert.action': '추가',
  'kasl.policy.sections.inserted': '{time}에 "{heading}" 항목을 추가했습니다',
  'kasl.policy.sections.confirm.title': '직접 수정한 항목 다시 만들기',
  'kasl.policy.sections.confirm.body':
    '"{heading}" 항목은 직접 수정한 내용이 있습니다. 다시 만들면 아래 표의 현재 내용이 새 내용으로 변경됩니다.',
  'kasl.policy.sections.confirm.plain.title': '이 항목 다시 만들기',
  'kasl.policy.sections.confirm.plain.body': '"{heading}" 항목이 아래 표처럼 변경됩니다.',
  'kasl.policy.sections.confirm.action': '다시 만들기',
  'kasl.policy.sections.diff.caption': '"{heading}" 항목의 현재 내용과 다시 만든 내용',
  'kasl.policy.sections.diff.before': '현재 내용',
  'kasl.policy.sections.diff.after': '다시 만든 내용',
  'kasl.policy.created.copy': '시행 중인 내용을 복사해 버전 {version}의 초안을 만들었습니다.',
  'kasl.policy.created.blank': '버전 {version}의 빈 초안을 만들었습니다.',
  'kasl.policy.created.answers': '답한 내용으로 버전 {version}의 초안을 만들었습니다.',
  'kasl.policy.pendingExists':
    '시행 예정인 버전(버전 {version})이 있습니다. 시행하기 전에 변경할 내용이 있으면 그 버전의 화면에서 시행 예약을 취소하고 초안을 수정해 주세요. 새 버전은 그 버전을 시행한 뒤에 만들 수 있습니다.',
  'kasl.policy.draft.exists': '버전 {version}의 초안이 있습니다.',
  'kasl.policy.draft.state.fillIns': '작성할 곳 {count}개 남음',
  'kasl.policy.draft.state.empty': '본문이 비어 있음',
  'kasl.policy.draft.state.overseas': '국외 이전 질문에 답해야 함',
  'kasl.policy.draft.state.ready': '시행할 수 있음',
  'kasl.policy.draft.edit': '수정',
  'kasl.policy.draft.editOf': '{kind} 버전 {version} 초안 수정',
  'kasl.policy.draft.enforce': '시행',
  'kasl.policy.draft.enforceOf': '{kind} 버전 {version} 시행',
  'kasl.policy.versionOf': '{kind} 버전 {version}',
  'kasl.policy.list.caption': '{kind}의 버전 목록',
  'kasl.policy.list.summary': '모두 {total}건. 최근 버전부터 표시됩니다.',
  'kasl.policy.column.version': '버전',
  'kasl.policy.column.status': '상태',
  'kasl.policy.column.effectiveFrom': '시행일',
  'kasl.policy.column.effectiveTo': '적용 종료일',
  'kasl.policy.column.approval': '승인 기록',
  'kasl.policy.approval.summary': '{name} ({date})',
  'kasl.policy.approval.detail': '{name} ({title}), 승인일 {date}, 결재 문서 번호 {reference}',
  'kasl.policy.backToList': '개인정보 처리방침 목록으로',
  'kasl.policy.summary.scheduledOn': '시행 예정일',
  'kasl.policy.summary.updatedAt': '마지막 수정 일시',
  'kasl.policy.list.outdated.badge': '갱신 필요',
  'kasl.policy.list.outdated.title': '{kind}: 갱신이 필요합니다',
  'kasl.policy.list.outdated.names': '버전 {version}의 본문을 만든 뒤 달라진 사이트 설정입니다.',
  'kasl.policy.list.outdated.rest': '그 밖의 설정 {count}개',
  'kasl.policy.list.outdated.current':
    '[새 버전 만들기]를 눌러 달라진 내용을 반영하고 시행해 주세요.',
  'kasl.policy.list.outdated.draft':
    '작성 중인 초안(버전 {version})에 달라진 내용을 반영하고 시행해 주세요.',
  'kasl.policy.list.outdated.scheduled':
    '시행을 예약한 버전입니다. 그 버전의 화면에서 시행 예약을 취소하고, 초안에 달라진 내용을 반영해 다시 시행 예약해 주세요.',
  'kasl.policy.list.outdated.link': '버전 {version}에서 달라진 내용 보기',
  'kasl.policy.outdated.title': '갱신이 필요합니다',
  'kasl.policy.outdated.current':
    '본문을 만든 뒤 사이트 설정이 {count}곳 달라졌습니다. 새 버전을 만들어 달라진 내용을 반영해 주세요.',
  'kasl.policy.outdated.draft':
    '본문을 만든 뒤 사이트 설정이 {count}곳 달라졌습니다. 작성 중인 초안(버전 {version})에 달라진 내용을 반영해 시행해 주세요.',
  'kasl.policy.outdated.coveredTitle': '달라진 설정을 반영한 버전이 시행 예정입니다',
  'kasl.policy.outdated.covered':
    '이 버전의 본문을 만든 뒤 사이트 설정이 {count}곳 달라졌습니다. {date}부터 버전 {version}을(를) 시행할 예정이며, 달라진 설정은 그 버전에 반영되어 있습니다.',
  'kasl.policy.outdated.pendingStale':
    '이 버전의 본문을 만든 뒤 사이트 설정이 {count}곳 달라졌습니다. {date}부터 시행할 버전 {version}도 지금의 설정과 {pendingCount}곳 다릅니다. 그 버전의 화면에서 시행 예약을 취소하고, 초안에 달라진 내용을 반영해 다시 시행 예약해 주세요.',
  'kasl.policy.outdated.scheduled':
    '시행을 예약한 뒤 사이트 설정이 {count}곳 달라졌습니다. 시행 예약을 취소하고, 초안에 달라진 내용을 반영해 다시 시행 예약해 주세요.',
  'kasl.policy.outdated.toPending': '버전 {version} 보기',
  'kasl.policy.outdated.other':
    '본문을 만들 때의 사이트 설정과 현재 설정이 {count}곳 다릅니다. 본문이 현재 설정과 맞는지 확인해 주세요.',
  'kasl.policy.outdated.wording':
    '법령·고시 개정에 맞춰 초안의 법 문구가 변경되었습니다. 초안에서 초안 작성 도우미의 [저장하고 초안에 반영]으로 다시 만들거나, 변경된 항목을 [이 항목 다시 만들기]로 변경해 주세요.',
  'kasl.policy.facts.caption': '달라진 사이트 설정',
  'kasl.policy.facts.key': '항목',
  'kasl.policy.facts.value': '본문을 만들 때',
  'kasl.policy.facts.currentValue': '현재',
  'kasl.policy.edit.title': '초안 편집',
  'kasl.policy.field.body': '본문',
  'kasl.policy.field.body.help':
    '이미지는 추가할 수 없습니다. "[작성 필요]"를 모두 채워야 시행할 수 있습니다.',
  'kasl.policy.field.body.help.more':
    '본문은 글만 저장하고 파일을 연결하지 않습니다. 편집기는 "[작성 필요]"를 색과 점선으로 눈에 띄게 합니다.',
  'kasl.policy.save': '저장',
  'kasl.policy.saved.notPublic':
    '저장한 초안입니다. 아직 방문자에게 공개되지 않았습니다. 공개하려면 문서 목록에서 [시행]을 눌러 주세요.',
  'kasl.policy.saved.notPublic.fillIns':
    '저장한 초안입니다. 아직 방문자에게 공개되지 않았습니다. "[작성 필요]" {count}곳을 채운 뒤 문서 목록에서 [시행]을 눌러 주세요.',
  'kasl.policy.saved.plan':
    '저장한 초안입니다. 아직 시행되지 않아 다른 관리자가 읽는 내부 관리계획에는 표시되지 않습니다. 시행하려면 문서 목록에서 [시행]을 눌러 주세요.',
  'kasl.policy.saved.plan.fillIns':
    '저장한 초안입니다. 아직 시행되지 않아 다른 관리자가 읽는 내부 관리계획에는 표시되지 않습니다. "[작성 필요]" {count}곳을 채운 뒤 문서 목록에서 [시행]을 눌러 주세요.',
  'kasl.policy.saved.toList': '문서 목록으로',
  'kasl.policy.processorNameMissing':
    '본문에 지금의 개인정보처리자 이름 "{name}"이(가) 없습니다. 직전 버전을 복사했다면 본문의 이름을 수정해 주세요.',
  'kasl.policy.missingContacts':
    '사이트 설정에 아직 입력하지 않은 값이 있습니다: {items}. 이 초안의 본문에는 직접 기재해도 됩니다. 사이트 설정에 입력해 두면 초안 작성 도우미가 다음 초안부터 그 값을 반영합니다.',
  'kasl.policy.missingContacts.processorName': '개인정보처리자 이름',
  'kasl.policy.missingContacts.officerIdentity': '보호책임자의 성명이나 담당부서 이름',
  'kasl.policy.missingContacts.officerContact': '보호책임자의 전화번호나 이메일',
  'kasl.policy.missingContacts.link': '사이트 설정에서 입력',
  'kasl.policy.enforce.pageTitle': '{kind} 버전 {version} 시행',
  'kasl.policy.enforce.editDraft': '초안 수정',
  'kasl.policy.enforce.blocked.title': '먼저 채울 것',
  'kasl.policy.enforce.blocked.lead': '아래를 채워 저장한 뒤에 시행할 수 있습니다.',
  'kasl.policy.enforce.blocked.place': '{heading}: 작성할 곳 {count}개',
  'kasl.policy.enforce.blocked.go': '초안의 이 자리로 이동',
  'kasl.policy.enforce.blocked.goOf': '{heading}: 초안의 이 자리로 이동',
  'kasl.policy.enforce.blocked.empty': '본문이 비어 있습니다. 초안을 작성해 주세요.',
  'kasl.policy.enforce.blocked.overseas':
    '개인정보를 국외로 이전하는지 묻는 질문에 아직 모두 답하지 않았습니다. 이 답변으로 양식이 방문자에게 표시될 국외 이전 안내와 동의가 정해집니다.',
  'kasl.policy.enforce.blocked.overseas.go': '국외 이전 질문으로 이동',
  'kasl.policy.enforce.body': '본문',
  'kasl.policy.enforce.body.help':
    '마지막으로 저장한 초안입니다. 시행하면 이 내용이 그대로 방문자에게 공개됩니다.',
  'kasl.policy.enforce.body.help.terms':
    '마지막으로 저장한 초안입니다. 시행하면 이 내용이 그대로 방문자에게 공개되고 사이트를 이용하는 사람에게 적용됩니다.',
  'kasl.policy.enforce.body.help.plan':
    '마지막으로 저장한 초안입니다. 시행하면 모든 관리자가 이 내용을 읽을 수 있습니다.',
  'kasl.policy.enforce.system.title': '시스템이 확인한 것',
  'kasl.policy.enforce.system.all':
    '시스템이 필수 항목 {count}개가 본문에 있는지 모두 확인했습니다.',
  'kasl.policy.enforce.system.some':
    '시스템이 필수 항목 {count}개 가운데 {done}개가 본문에 있는지 확인했습니다. 나머지 {rest}개는 아래에서 직접 확인해 주세요.',
  'kasl.policy.enforce.system.scope':
    '법이 이 문서에 꼭 기재하게 한 항목이 본문에 있는지만 확인한 결과입니다. 본문의 내용이 실제와 같은지는 시스템이 알 수 없으므로 아래에서 직접 확인해 주세요.',
  'kasl.policy.enforce.system.toggle': '항목별 결과 보기',
  'kasl.policy.enforce.system.caption': '필수 항목별 확인 결과',
  'kasl.policy.enforce.system.column.item': '필수 항목',
  'kasl.policy.enforce.system.column.result': '결과',
  'kasl.policy.enforce.system.same': '있음: 지금 설정과 답변으로 만든 내용 그대로',
  'kasl.policy.enforce.system.same.absent':
    '없음: 모든 조항이 지금 설정과 답변으로 만든 내용 그대로',
  'kasl.policy.enforce.system.kept': '있음: 제목과 내용이 있음(직접 수정한 항목)',
  'kasl.policy.enforce.system.notApplicable': '해당 없음: {basis}',
  'kasl.policy.enforce.system.ask': '아래에서 확인',
  'kasl.policy.enforce.system.name': '본문에 개인정보처리자 이름 "{name}"이(가) 있습니다.',
  'kasl.policy.enforce.na.privacy-third-party': '제공받는 자 목록이 비어 있습니다',
  'kasl.policy.enforce.na.privacy-sensitive': '회원이라는 사실이 민감정보인 사이트가 아닙니다',
  'kasl.policy.enforce.na.privacy-entrustment': '외부 업체에 맡긴 일이 없다고 답했습니다',
  'kasl.policy.enforce.na.privacy-overseas': '해외로 보내는 개인정보가 없다고 답했습니다',
  'kasl.policy.enforce.na.privacy-overseas-direct':
    '서버와 데이터베이스가 국내에 있다고 답했습니다',
  'kasl.policy.enforce.questions.title': '확인할 것 {count}개',
  'kasl.policy.enforce.questions.lead':
    '시스템이 본문만으로는 알 수 없어 관리자의 확인이 필요한 것입니다. 관리자가 확인한 결과는 이 버전의 시행 기록에 남습니다.',
  'kasl.policy.enforce.q.item.missing': '시스템이 이 제목의 항목을 본문에서 찾지 못했습니다.',
  'kasl.policy.enforce.q.item.emptied':
    '본문에 이 항목의 제목은 있는데 제목 아래에 내용이 없습니다.',
  'kasl.policy.enforce.q.item.column': '이 항목의 표에 "{column}" 열이 없습니다.',
  'kasl.policy.enforce.q.item.country':
    '서버가 해외({country})에 있다고 답했는데, 본문의 국외 수집·이전 항목에 그 나라가 없습니다.',
  'kasl.policy.enforce.q.elsewhere': '이 항목을 본문의 다른 곳에 기재했습니다',
  'kasl.policy.enforce.q.notApplicable': '이 사이트는 이 항목에 해당하지 않습니다',
  'kasl.policy.enforce.q.choice': '어떻게 확인했는지 선택해 주세요',
  'kasl.policy.enforce.q.important': '아래 조항에 굵게 표시한 곳이 없습니다.',
  'kasl.policy.enforce.q.important.check':
    '회원에게 중요한 내용을 회원이 알아보기 쉽게 표시했습니다',
  'kasl.policy.enforce.q.important.check.guest':
    '글을 작성하는 사람에게 중요한 내용을 그 사람이 알아보기 쉽게 표시했습니다',
  'kasl.policy.enforce.q.important.check.buyers':
    '구매자에게 중요한 내용을 구매자가 알아보기 쉽게 표시했습니다',
  'kasl.policy.enforce.q.deemed': '관리자가 직접 수정하거나 추가한 조항이 있습니다.',
  'kasl.policy.enforce.q.deemed.check':
    '이 조항들에 "회원이 기간 안에 거부하지 않으면 회원이 동의한 것으로 본다"는 문장이 없습니다',
  'kasl.policy.enforce.q.name.title': '개인정보처리자 이름',
  'kasl.policy.enforce.q.name': '본문의 개인정보처리자 이름이 지금 이름({name})과 같습니다',
  'kasl.policy.enforce.q.name.help': '이름은 같은데 "(주)"를 붙이는 등 글자만 다르면 표시합니다.',
  'kasl.policy.enforce.q.name.missing':
    '시스템이 본문에서 지금의 개인정보처리자 이름 "{name}"을(를) 찾지 못했습니다.',
  'kasl.policy.enforce.q.name.old':
    '본문에 개인정보처리자의 이전 이름 "{old}"이(가) 남아 있습니다.',
  'kasl.policy.enforce.q.facts.title': '달라진 사이트 설정',
  'kasl.policy.enforce.q.facts.lead': '이 초안을 만든 뒤 사이트 설정이 달라졌습니다.',
  'kasl.policy.enforce.q.facts.item': '{label}: 초안을 만들 때 {value}, 지금 {current}',
  'kasl.policy.enforce.q.facts': '달라진 사이트 설정 {count}건을 본문에 반영했습니다',
  'kasl.policy.enforce.q.stale.title': '다시 만들면 변경되는 항목',
  'kasl.policy.enforce.q.stale.lead':
    '이 초안을 만든 뒤 달라진 것이 있어, 초안 작성 도우미의 지금 답변과 사이트 설정으로 다시 만들면 아래 항목의 내용이 변경됩니다.',
  'kasl.policy.enforce.q.stale': '이 항목들을 다시 만들지 않고 지금 본문대로 시행합니다',
  'kasl.policy.enforce.q.section.new':
    '사이트 설정이 달라져 이 문서에 새로 필요해진 항목인데 본문에 없습니다.',
  'kasl.policy.enforce.q.section.removed': '직전 버전에 있던 항목인데 이 초안에는 없습니다.',
  'kasl.policy.enforce.q.section.removedFirst':
    '초안 작성 도우미가 만들었던 항목인데 지금 본문에는 없습니다.',
  'kasl.policy.enforce.q.section':
    '이 항목을 다른 제목으로 기재했거나, 이 사이트의 문서에는 기재하지 않아도 됩니다',
  'kasl.policy.enforce.q.guest.lead':
    '비회원이 작성한 댓글에 적용하는 조항이 본문에 없습니다. 이 약관을 시행하면 사이트가 비회원의 댓글을 받기 시작합니다(이미 받고 있으면 계속 받습니다).',
  'kasl.policy.enforce.q.guest': '비회원이 작성한 댓글에 적용하는 내용을 본문에 기재했습니다',
  'kasl.policy.enforce.q.agency.title': '외부 업체에 맡긴 일',
  'kasl.policy.enforce.q.agency':
    '본문의 위탁에 관한 내용이 이 사이트가 실제로 외부 업체에 맡긴 것과 같습니다',
  'kasl.policy.enforce.q.agency.help':
    '도우미의 답변을 수정한 뒤에는 초안에 다시 반영해야 본문이 변경됩니다.',
  'kasl.policy.enforce.q.overseas.title': '국외 이전',
  'kasl.policy.enforce.q.overseas.lead':
    '본문의 국외 이전 항목을 직접 수정했거나 직접 작성했습니다. 양식은 초안 작성 도우미의 답변으로 방문자에게 국외 이전을 안내합니다.',
  'kasl.policy.enforce.q.overseas':
    '본문의 국외 이전 항목이, 양식이 방문자에게 안내할 내용과 같습니다',
  'kasl.policy.enforce.q.overseas.table': '본문의 국외 이전 항목이 위 표의 내용과 같습니다',
  'kasl.policy.enforce.q.overseas.answer': '본문의 국외 이전 항목이 위에 기재된 답변과 같습니다',
  'kasl.policy.enforce.q.fix.draft': '초안 수정',
  'kasl.policy.enforce.q.fix.draftOf': '{subject}: 초안 수정',
  'kasl.policy.enforce.q.fix.sections': '변경되는 항목만 선택해 반영',
  'kasl.policy.enforce.q.fix.sectionsOf': '{subject}: 변경되는 항목만 선택해 반영',
  'kasl.policy.enforce.form.title': '본문 확인과 시행일',
  'kasl.policy.enforce.read.privacy':
    '본문을 읽었고, 이 사이트가 실제로 개인정보를 처리하는 내용과 같습니다',
  'kasl.policy.enforce.read.child':
    '본문을 읽었고, 이 사이트가 실제로 만 14세 미만 아동의 개인정보를 처리하는 내용과 같습니다',
  'kasl.policy.enforce.read.plan':
    '본문을 읽었고, 실제로 하고 있거나 하기로 정한 개인정보 보호 조치와 같습니다',
  'kasl.policy.enforce.read.terms':
    '본문을 읽었고, 약관에 기재한 절차가 이 사이트의 실제 운영과 같습니다',
  'kasl.policy.enforce.read.subject': '본문 확인',
  'kasl.policy.enforce.read.help':
    '본문에 기재한 내용이 실제와 다르면 사이트 운영자가 기재한 대로 지켜야 하거나 법을 어긴 것이 될 수 있어, 시행하는 관리자에게 확인을 받습니다. 확인한 관리자와 시각은 이 버전의 시행 기록에 남습니다.',
  'kasl.policy.enforce.read.required': '본문을 읽고 확인해 주세요.',
  'kasl.policy.enforce.answerRequired': '확인하고 표시해 주세요.',
  'kasl.policy.enforce.major': '이 버전에는 중대한 변경이 있습니다',
  'kasl.policy.enforce.major.help':
    '처리하는 개인정보의 항목이나 처리 목적이 변경되었거나, 개인정보를 제3자에게 제공하거나 국외로 이전하는 일이 새로 생겼으면 중대한 변경입니다. 표시하면 방문자에게 미리 알리는 기간이 길어져 권장 시행일이 {date}(으)로 변경됩니다. 오탈자나 표현만 수정했으면 표시하지 않습니다.',
  'kasl.policy.enforce.reconsent': '정보주체에게 동의를 다시 받아야 하는 변경입니다',
  'kasl.policy.enforce.reconsent.help':
    '표시하면 공개 화면의 예고가 방문자에게 "다시 동의가 필요하다"고 알립니다.',
  'kasl.policy.enforce.result.now':
    '[시행]을 누르면 이 버전이 바로 방문자에게 공개되고, 시행 중이던 버전은 이전 버전이 됩니다. 시행한 버전은 수정하거나 삭제할 수 없습니다.',
  'kasl.policy.enforce.result.first':
    '[시행]을 누르면 이 버전이 바로 방문자에게 공개됩니다. 시행한 버전은 수정하거나 삭제할 수 없습니다.',
  'kasl.policy.enforce.result.later':
    '[시행 예약]을 누르면 방문자에게 {date}에 시행한다고 미리 알리고, 그날 0시에 시행합니다. 그날 전에는 관리자가 예약을 취소해 초안으로 되돌릴 수 있습니다.',
  'kasl.policy.enforce.result.laterQuiet':
    '[시행 예약]을 누르면 {date} 0시에 시행하고 그때부터 방문자에게 공개합니다. 그날 전에는 관리자가 예약을 취소해 초안으로 되돌릴 수 있습니다.',
  'kasl.policy.enforce.result.plan.now':
    '[시행]을 누르면 모든 관리자가 바로 이 버전을 읽을 수 있고, 시행 중이던 버전은 이전 버전이 됩니다. 방문자에게는 공개하지 않습니다. 시행한 버전은 수정하거나 삭제할 수 없습니다.',
  'kasl.policy.enforce.result.plan.first':
    '[시행]을 누르면 모든 관리자가 바로 이 버전을 읽을 수 있습니다. 방문자에게는 공개하지 않습니다. 시행한 버전은 수정하거나 삭제할 수 없습니다.',
  'kasl.policy.enforce.result.plan.later':
    '[시행 예약]을 누르면 {date} 0시에 시행하고 그때부터 모든 관리자가 읽을 수 있습니다. 방문자에게는 공개하지 않습니다. 그날 전에는 관리자가 예약을 취소해 초안으로 되돌릴 수 있습니다.',
  'kasl.policy.enforce.result.noDate':
    '시행일을 선택하면 언제부터 시행하는지 여기에서 알려 드립니다.',
  'kasl.policy.enforce.changed':
    '확인하는 사이에 다른 관리자가 본문을 수정했거나 사이트 설정이 달라졌습니다. 달라진 내용을 다시 읽고 확인해 주세요. 입력한 시행일과 승인 기록은 그대로 두었습니다.',
  'kasl.policy.enforce.changed.blocked':
    '확인하는 사이에 다른 관리자가 본문을 수정했거나 사이트 설정이 달라져, 먼저 채울 것이 생겼습니다.',
  'kasl.policy.enforce.notDraft': '다른 관리자가 이 버전을 먼저 시행했거나 시행을 예약했습니다.',
  'kasl.policy.record.title': '시행할 때 확인한 것',
  'kasl.policy.record.system': '시스템이 확인한 것 {count}개',
  'kasl.policy.record.human': '시행한 관리자가 확인한 것',
  'kasl.policy.record.answer': '{subject}: {answer}',
  'kasl.policy.enforce.date': '시행일',
  'kasl.policy.enforce.date.help':
    '오늘을 선택하면 바로 시행합니다. 이후 날짜를 선택하면 그날 0시에 시행합니다.',
  'kasl.policy.enforce.date.helpNotice':
    '{date} 이후를 권장합니다(변경을 공개 화면에 미리 예고하는 기간). 뒤의 날짜는 그날 0시에 시행하고, 그때까지 공개 화면에 예고가 표시됩니다.',
  'kasl.policy.enforce.dateRequired': '시행일을 선택해 주세요.',
  'kasl.policy.enforce.datePast': '시행일은 오늘이거나 오늘보다 뒤여야 합니다.',
  'kasl.policy.enforce.early':
    '처리방침을 변경할 때는 {recommended}일 전에 공개 화면에 예고하기를 권장합니다. 현재 시행일은 {days}일 뒤입니다. 그대로 시행하려면 사유를 입력해 주세요.',
  'kasl.policy.enforce.earlyMajor':
    '중대한 변경은 {recommended}일 전에 공개 화면에 예고하기를 권장합니다. 현재 시행일은 {days}일 뒤입니다. 그대로 시행하려면 사유를 입력해 주세요.',
  'kasl.policy.enforce.earlyReason': '권장보다 이르게 시행하는 사유',
  'kasl.policy.enforce.earlyReason.help':
    '예: 오탈자 정정, 연락처 변경. 감사 로그에 남습니다. 변경 전후 비교표는 그대로 공개됩니다.',
  'kasl.policy.enforce.earlyReasonRequired': '권장보다 이르게 시행하는 사유를 입력해 주세요.',
  'kasl.policy.enforce.notice.date.help':
    '약관의 변경은 시행일 7일 전부터 구매자에게 알려야 합니다. {date}부터 선택할 수 있으며, 그때까지 이용약관 화면에 예고가 표시됩니다.',
  'kasl.policy.enforce.notice.date.error':
    '약관의 변경은 시행일 7일 전부터 구매자에게 알려야 합니다. 시행일을 {date} 이후로 정해 주세요.',
  'kasl.policy.enforce.changeReason': '약관을 변경하는 이유',
  'kasl.policy.enforce.changeReason.help':
    '이용약관 화면의 예고에 그대로 표시되어 구매자를 비롯한 방문자가 읽습니다. 판매하는 사이트의 약관은 변경하는 이유를 미리 알린다고 약속하므로 꼭 입력합니다. 예: 청약철회 기간을 7일에서 14일로 늘립니다.',
  'kasl.policy.enforce.changeReasonRequired': '약관을 변경하는 이유를 입력해 주세요.',
  'kasl.policy.enforce.overseas.link': '국외 이전 질문의 답변 보기와 변경',
  'kasl.policy.enforce.overseas.title': '양식이 방문자에게 안내할 국외 이전',
  'kasl.policy.enforce.overseas.caption':
    '이 처리방침을 시행하면 양식이 방문자에게 안내할 국외 이전',
  'kasl.policy.enforce.overseas.none':
    '해외로 보내는 개인정보가 없다고 답했습니다. 이 처리방침을 시행하면 방문자가 개인정보를 입력하는 양식에 국외 이전 안내와 동의가 표시되지 않습니다.',
  'kasl.policy.enforce.overseas.noForms':
    '답한 내용은 아래와 같습니다. 이 이전은 방문자가 양식에 입력한 정보와 관계가 없어 양식에는 안내가 표시되지 않습니다.',
  'kasl.policy.enforce.overseas.transfers':
    '이 처리방침을 시행하면 표 아래의 양식이 방문자에게 이 내용으로 국외 이전을 안내합니다.',
  'kasl.policy.enforce.overseas.column.use': '용도',
  'kasl.policy.enforce.overseas.column.recipient': '받는 업체 (연락처)',
  'kasl.policy.enforce.overseas.column.country': '받는 나라',
  'kasl.policy.enforce.overseas.column.whenHow': '보내는 시기와 방법',
  'kasl.policy.enforce.overseas.column.purpose': '받는 업체의 이용 목적',
  'kasl.policy.enforce.overseas.column.retention': '받는 업체가 보관하는 기간',
  'kasl.policy.enforce.overseas.use.backup': '백업',
  'kasl.policy.enforce.overseas.use.records': '접속기록 보관',
  'kasl.policy.enforce.overseas.use.hosting': '서버와 데이터베이스',
  'kasl.policy.enforce.overseas.use.relay': '접속 중계',
  'kasl.policy.enforce.overseas.use.mail': '이메일 발송',
  'kasl.policy.enforce.overseas.use.other': '그 밖',
  'kasl.policy.enforce.overseas.form.consent':
    '{name}: 방문자에게 안내하고 국외 이전 동의를 받습니다.',
  'kasl.policy.enforce.overseas.form.notice':
    '{name}: 방문자에게 안내만 하고 동의는 받지 않습니다(방문자와의 계약에 필요한 처리).',
  'kasl.policy.checklist.child':
    '아동용 개인정보 안내에는 법령이 정한 필수 항목이 없어 점검표가 없습니다. 처리방침의 항목을 모두 포함하지 않아도 되고, 쉬운 말로 작성하는 것이 중요합니다.',
  'kasl.policy.checklist.item.privacy-purpose': '개인정보의 처리 목적',
  'kasl.policy.checklist.item.privacy-purpose.article': '제30조 제1항 제1호',
  'kasl.policy.checklist.item.privacy-purpose.summary':
    '개인정보를 어떤 목적으로 처리하는지 처리방침에 기재하고 공개해야 합니다.',
  'kasl.policy.checklist.item.privacy-retention': '개인정보의 처리 및 보유 기간',
  'kasl.policy.checklist.item.privacy-retention.article': '제30조 제1항 제2호',
  'kasl.policy.checklist.item.privacy-retention.summary':
    '얼마 동안 처리하고 보관하는지 기재해야 합니다. 그 기간이 지나거나 목적을 이루면 지체 없이 파기해야 합니다(제21조 제1항).',
  'kasl.policy.checklist.item.privacy-third-party': '개인정보의 제3자 제공에 관한 사항',
  'kasl.policy.checklist.item.privacy-third-party.article': '제30조 제1항 제3호',
  'kasl.policy.checklist.item.privacy-third-party.summary':
    '개인정보를 다른 곳에 제공하면 그에 관한 사항을 기재해야 합니다. 제공하는 곳이 없으면 기재하지 않아도 됩니다.',
  'kasl.policy.checklist.item.privacy-destruction': '개인정보의 파기절차 및 파기방법',
  'kasl.policy.checklist.item.privacy-destruction.article': '제30조 제1항 제3호의2',
  'kasl.policy.checklist.item.privacy-destruction.summary':
    '어떤 절차와 방법으로 파기하는지 기재해야 합니다. 다른 법령에 따라 보존하는 개인정보가 있으면 보존하는 근거와 항목도 기재합니다.',
  'kasl.policy.checklist.item.privacy-sensitive':
    '민감정보의 공개 가능성 및 비공개를 선택하는 방법',
  'kasl.policy.checklist.item.privacy-sensitive.article': '제30조 제1항 제3호의3',
  'kasl.policy.checklist.item.privacy-sensitive.summary':
    '서비스에서 공개되는 정보에 건강, 사상·신념 등의 민감정보가 들어 있어 사생활을 침해할 위험이 있으면, 공개될 수 있다는 것과 비공개를 선택하는 방법을 기재해야 합니다.',
  'kasl.policy.checklist.item.privacy-entrustment': '개인정보처리의 위탁에 관한 사항',
  'kasl.policy.checklist.item.privacy-entrustment.article': '제30조 제1항 제4호',
  'kasl.policy.checklist.item.privacy-entrustment.summary':
    '개인정보를 처리하는 업무를 맡기면 그에 관한 사항을 기재해야 합니다. 맡기는 업무의 내용과 담당하는 곳은 언제든지 쉽게 확인할 수 있게 공개합니다(제26조 제2항).',
  'kasl.policy.checklist.item.privacy-pseudonymized': '가명정보의 처리 등에 관한 사항',
  'kasl.policy.checklist.item.privacy-pseudonymized.article': '제30조 제1항 제4호의2',
  'kasl.policy.checklist.item.privacy-pseudonymized.summary':
    '통계 작성, 과학적 연구, 공익적 기록 보존 등을 위해 가명정보를 처리하거나 결합하면 그에 관한 사항을 기재해야 합니다.',
  'kasl.policy.checklist.item.privacy-rights': '정보주체와 법정대리인의 권리·의무 및 그 행사방법',
  'kasl.policy.checklist.item.privacy-rights.article': '제30조 제1항 제5호',
  'kasl.policy.checklist.item.privacy-rights.summary':
    '정보주체와 법정대리인에게 어떤 권리와 의무가 있고, 권리를 어떻게 행사하는지 기재해야 합니다.',
  'kasl.policy.checklist.item.privacy-officer':
    '개인정보 보호책임자의 성명 또는 담당 부서의 명칭과 연락처',
  'kasl.policy.checklist.item.privacy-officer.article': '제30조 제1항 제6호',
  'kasl.policy.checklist.item.privacy-officer.summary':
    '정보주체가 문의하고 고충을 말할 곳을 알 수 있게, 보호책임자의 성명이나 담당 부서의 이름과 전화번호 등 연락처를 기재해야 합니다.',
  'kasl.policy.checklist.item.privacy-auto-collection':
    '개인정보를 자동으로 수집하는 장치의 설치·운영 및 그 거부에 관한 사항',
  'kasl.policy.checklist.item.privacy-auto-collection.article': '제30조 제1항 제7호',
  'kasl.policy.checklist.item.privacy-auto-collection.summary':
    '인터넷 접속정보파일(쿠키)처럼 개인정보를 자동으로 수집하는 장치를 사용하면, 그 장치를 어떻게 운영하고 어떻게 거부하는지 기재해야 합니다.',
  'kasl.policy.checklist.item.privacy-items': '처리하는 개인정보의 항목',
  'kasl.policy.checklist.item.privacy-items.article': '제31조 제1항 제1호',
  'kasl.policy.checklist.item.privacy-items.summary':
    '어떤 개인정보를 처리하는지 항목을 기재해야 합니다. 「개인정보 보호법」 제30조 제1항 제8호에 따라 같은 법 시행령이 추가한 사항입니다.',
  'kasl.policy.checklist.item.privacy-overseas': '국외 이전의 근거와 이전에 관한 사항',
  'kasl.policy.checklist.item.privacy-overseas.article': '제31조 제1항 제2호',
  'kasl.policy.checklist.item.privacy-overseas.summary':
    '개인정보를 국외로 이전하면 이전하는 근거와 함께 이전하는 항목, 국가, 시기, 방법, 받는 자, 받는 자의 이용 목적과 보유 기간, 거부하는 방법을 모두 기재해야 합니다.',
  'kasl.policy.checklist.item.privacy-safety': '개인정보의 안전성 확보 조치에 관한 사항',
  'kasl.policy.checklist.item.privacy-safety.article': '제31조 제1항 제3호',
  'kasl.policy.checklist.item.privacy-safety.summary':
    '내부 관리계획, 접근 권한의 제한, 암호화 등 개인정보를 안전하게 지키려고 하는 조치(같은 시행령 제30조)를 기재해야 합니다.',
  'kasl.policy.checklist.item.privacy-overseas-direct':
    '국외에서 직접 수집해 처리하는 경우 처리하는 국가명',
  'kasl.policy.checklist.item.privacy-overseas-direct.article': '제31조 제1항 제4호',
  'kasl.policy.checklist.item.privacy-overseas-direct.summary':
    '국외에서 국내 정보주체의 개인정보를 직접 수집해 처리하면 어느 나라에서 처리하는지 기재해야 합니다.',
  'kasl.policy.checklist.item.plan-1': '개인정보 보호 조직의 구성 및 운영',
  'kasl.policy.checklist.item.plan-1.article': '제4조 제1항 제1호',
  'kasl.policy.checklist.item.plan-1.summary':
    '개인정보를 보호하는 일을 누가 어떤 조직으로 담당하는지 계획에 정해야 합니다.',
  'kasl.policy.checklist.item.plan-2': '개인정보 보호책임자의 자격요건 및 지정',
  'kasl.policy.checklist.item.plan-2.article': '제4조 제1항 제2호',
  'kasl.policy.checklist.item.plan-2.summary':
    '보호책임자가 갖출 요건과 지정하는 방법을 정해야 합니다. 보호책임자는 개인정보의 처리와 보호에 관한 업무를 총괄합니다(「개인정보 보호법」 제31조 제1항).',
  'kasl.policy.checklist.item.plan-3': '개인정보 보호책임자와 개인정보취급자의 역할 및 책임',
  'kasl.policy.checklist.item.plan-3.article': '제4조 제1항 제3호',
  'kasl.policy.checklist.item.plan-3.summary':
    '보호책임자와 개인정보취급자가 각각 무슨 일을 하고 무엇을 책임지는지 정해야 합니다.',
  'kasl.policy.checklist.item.plan-4': '개인정보취급자에 대한 관리·감독 및 교육',
  'kasl.policy.checklist.item.plan-4.article': '제4조 제1항 제4호',
  'kasl.policy.checklist.item.plan-4.summary':
    '개인정보취급자를 어떻게 관리·감독하고 교육하는지 정해야 합니다. 교육은 목적과 대상, 내용, 일정과 방법을 정해 정기적으로 합니다(제4조 제2항).',
  'kasl.policy.checklist.item.plan-5': '접근 권한의 관리',
  'kasl.policy.checklist.item.plan-5.article': '제4조 제1항 제5호',
  'kasl.policy.checklist.item.plan-5.summary':
    '접근 권한을 업무에 필요한 최소한으로 나누어 주고, 업무가 변경되면 지체 없이 변경하거나 말소하며, 그 내역을 3년 이상 보관해야 합니다(제5조).',
  'kasl.policy.checklist.item.plan-6': '접근통제',
  'kasl.policy.checklist.item.plan-6.article': '제4조 제1항 제6호',
  'kasl.policy.checklist.item.plan-6.summary':
    '접속 권한을 IP 주소 등으로 제한하고, 외부에서 접속할 때 안전한 인증수단을 사용하며, 일정 시간 일하지 않으면 접속을 차단하는 등의 조치를 해야 합니다(제6조).',
  'kasl.policy.checklist.item.plan-7': '개인정보의 암호화 조치',
  'kasl.policy.checklist.item.plan-7.article': '제4조 제1항 제7호',
  'kasl.policy.checklist.item.plan-7.summary':
    '비밀번호는 복호화할 수 없게 저장하고, 고시가 정한 개인정보와 인터넷으로 주고받는 개인정보는 안전한 알고리즘으로 암호화해야 합니다(제7조).',
  'kasl.policy.checklist.item.plan-8': '접속기록 보관 및 점검',
  'kasl.policy.checklist.item.plan-8.article': '제4조 제1항 제8호',
  'kasl.policy.checklist.item.plan-8.summary':
    '접속기록을 1년 이상(정보주체가 5만 명 이상이거나 민감정보 등을 처리하면 2년 이상) 보관하고, 점검하는 주기와 방법, 사후조치 절차를 이 계획에 정해야 합니다(제8조).',
  'kasl.policy.checklist.item.plan-9': '악성프로그램 등 방지',
  'kasl.policy.checklist.item.plan-9.article': '제4조 제1항 제9호',
  'kasl.policy.checklist.item.plan-9.summary':
    '악성프로그램을 차단하고 치료하는 보안 프로그램을 최신으로 유지하고, 보안 업데이트 공지가 있으면 즉시 업데이트해야 합니다(제9조).',
  'kasl.policy.checklist.item.plan-10': '개인정보의 유출, 도난 방지 등을 위한 취약점 점검',
  'kasl.policy.checklist.item.plan-10.article': '제4조 제1항 제10호',
  'kasl.policy.checklist.item.plan-10.summary':
    '개인정보가 유출되거나 도난되지 않게 시스템의 취약점을 어떻게 점검하고 보완하는지 정해야 합니다.',
  'kasl.policy.checklist.item.plan-11': '물리적 안전조치',
  'kasl.policy.checklist.item.plan-11.article': '제4조 제1항 제11호',
  'kasl.policy.checklist.item.plan-11.summary':
    '개인정보를 보관하는 장소의 출입을 통제하고, 서류와 보조저장매체를 잠금장치가 있는 곳에 보관해야 합니다(제10조).',
  'kasl.policy.checklist.item.plan-12': '출력·복사시 안전조치',
  'kasl.policy.checklist.item.plan-12.article': '제4조 제1항 제12호',
  'kasl.policy.checklist.item.plan-12.summary':
    '개인정보를 출력할 때 용도를 정해 항목을 최소화하고, 인쇄물과 복사한 저장매체를 안전하게 관리해야 합니다(제12조).',
  'kasl.policy.checklist.item.plan-13': '개인정보의 파기',
  'kasl.policy.checklist.item.plan-13.article': '제4조 제1항 제13호',
  'kasl.policy.checklist.item.plan-13.summary':
    '소각·파쇄, 전용 장비로 삭제, 복원되지 않게 초기화하거나 덮어쓰기 가운데 어떤 방법으로 파기하는지 정해야 합니다(제13조).',
  'kasl.policy.checklist.item.plan-14': '개인정보 유출사고 대응 계획 수립·시행',
  'kasl.policy.checklist.item.plan-14.article': '제4조 제1항 제14호',
  'kasl.policy.checklist.item.plan-14.summary':
    '개인정보가 유출되었을 때 누가 무엇을 하는지 대응하는 계획을 미리 세워야 합니다.',
  'kasl.policy.checklist.item.plan-15': '위험 분석 및 관리',
  'kasl.policy.checklist.item.plan-15.article': '제4조 제1항 제15호',
  'kasl.policy.checklist.item.plan-15.summary':
    '개인정보가 유출되거나 훼손될 위험을 어떻게 분석하고 줄이는지 정해야 합니다.',
  'kasl.policy.checklist.item.plan-16':
    '개인정보 처리업무를 위탁하는 경우 수탁자에 대한 관리 및 감독',
  'kasl.policy.checklist.item.plan-16.article': '제4조 제1항 제16호',
  'kasl.policy.checklist.item.plan-16.summary':
    '개인정보를 처리하는 업무를 맡기면 담당하는 곳을 어떻게 관리하고 감독하는지 정해야 합니다. 맡기는 곳에는 감독할 의무가 있습니다(「개인정보 보호법」 제26조 제4항).',
  'kasl.policy.checklist.item.plan-17': '개인정보 내부 관리계획의 수립, 변경 및 승인',
  'kasl.policy.checklist.item.plan-17.article': '제4조 제1항 제17호',
  'kasl.policy.checklist.item.plan-17.summary':
    '계획을 세우고 변경하고 승인하는 절차를 정해야 합니다. 중요한 변경이 있으면 즉시 반영해 수정하고 수정 이력을 관리합니다(제4조 제3항).',
  'kasl.policy.checklist.item.plan-18': '그 밖에 개인정보 보호를 위하여 필요한 사항',
  'kasl.policy.checklist.item.plan-18.article': '제4조 제1항 제18호',
  'kasl.policy.checklist.item.plan-18.summary':
    '앞의 항목 밖에도 이 사이트가 개인정보를 보호하는 데 필요한 사항이 있으면 함께 정해야 합니다.',
  'kasl.policy.enforce.action': '시행',
  'kasl.policy.enforce.schedule': '시행 예약',
  'kasl.policy.enforce.done':
    '{kind} 버전 {version}을(를) 시행했습니다. 지금부터 이 버전이 방문자에게 공개됩니다.',
  'kasl.policy.enforce.done.plan':
    '{kind} 버전 {version}을(를) 시행했습니다. 지금부터 모든 관리자가 이 버전을 읽을 수 있습니다.',
  'kasl.policy.enforce.scheduled': '{kind} 버전 {version}을(를) {date}에 시행하도록 예약했습니다.',
  'kasl.policy.approval.toggle': '승인 기록 남기기',
  'kasl.policy.approval.toggle.help': '이 문서에는 선택입니다. 내부 결재를 받았으면 기록해 주세요.',
  'kasl.policy.approval.legend': '승인 기록',
  'kasl.policy.approval.legendRequired': '승인 기록 (내부 관리계획은 꼭 있어야 합니다)',
  'kasl.policy.approval.name': '승인자 이름',
  'kasl.policy.approval.jobTitle': '승인자 직위',
  'kasl.policy.approval.jobTitle.help': '예: 대표, 개인정보 보호책임자',
  'kasl.policy.approval.approvedOn': '승인일',
  'kasl.policy.approval.reference': '결재 문서 번호',
  'kasl.policy.approval.reference.help': '있으면 입력합니다.',
  'kasl.policy.approval.nameRequired': '승인자 이름을 입력해 주세요.',
  'kasl.policy.approval.titleRequired': '승인자 직위를 입력해 주세요.',
  'kasl.policy.approval.dateRequired': '승인일을 선택해 주세요.',
  'kasl.policy.approval.dateFuture': '승인일은 오늘보다 뒤일 수 없습니다.',
  'kasl.policy.delete.action': '초안 삭제',
  'kasl.policy.delete.body': '버전 {version}의 초안을 삭제합니다. 되돌릴 수 없습니다.',
  'kasl.policy.delete.done': '버전 {version}의 초안을 삭제했습니다.',
  'kasl.policy.scheduled.notice':
    '시행을 기다리는 버전입니다. 시행일 전에는 예약을 취소해 초안으로 되돌리고 수정할 수 있습니다.',
  'kasl.policy.cancel.action': '시행 예약 취소',
  'kasl.policy.cancel.body':
    '시행 예약을 취소하고 초안으로 되돌립니다. 시행일과 승인 기록이 삭제되고 공개 화면의 예고도 사라집니다.',
  'kasl.policy.cancel.done':
    '시행 예약을 취소했습니다. 초안으로 돌아갔습니다. 다시 시행하려면 문서 목록에서 [시행]을 눌러 주세요.',
  'kasl.policy.toNewVersion': '새 버전을 만들려면 목록으로',
  'kasl.policy.viewPublic': '홈페이지에 공개된 문서 보기',
  'kasl.policy.childCheck.scheduled':
    '처리방침의 새 버전(버전 {version})이 {date}에 시행됩니다. 아동용 개인정보 안내도 맞는지 확인하고, 수정할 것이 있으면 수정한 안내를 같은 날이나 그 전에 시행하도록 예약해 주세요.',
  'kasl.policy.childCheck.changed':
    '처리방침의 새 버전(버전 {version})이 {date}에 시행되었습니다. 아동용 개인정보 안내도 맞는지 확인해 주세요.',
  'kasl.policy.childCheck.confirm': '확인함 (수정할 것 없음)',
  'kasl.policy.childCheck.done': '아동용 개인정보 안내를 확인했습니다.',
  'kasl.policy.compare.pageTitle': '변경 전후 비교',
  'kasl.policy.compare.link': '버전 {version}과(와) 비교',
  'kasl.policy.compare.title': '{document} 버전 {version}과(와) 버전 {previous}의 비교',
  'kasl.policy.compare.titleFirst': '{document} 버전 {version}의 비교',
  'kasl.policy.compare.back': '버전 {version}(으)로 돌아가기',
  'kasl.policy.compare.none': '비교할 이전 버전이 없습니다',
  'kasl.policy.compare.noneBody': '이 버전보다 먼저 시행된 버전이 없어 비교표를 만들 수 없습니다.',
  'kasl.settings.title': '사이트 설정',
  'kasl.settings.description':
    '관리자가 변경할 수 있는 사이트 설정입니다. 변경한 값은 감사 로그에 남습니다.',
  'kasl.adminTheme.title': '관리자 화면 모양',
  'kasl.adminTheme.description':
    '버튼·메뉴의 현재 위치·링크·초점 표시에 사용하는 대표 색을 정합니다. 화면 배치와 버튼 등의 모양은 변경할 수 없습니다. 변경한 내용은 감사 로그에 남습니다.',
  'kasl.adminTheme.readOnly': '최고관리자만 변경할 수 있습니다',
  'kasl.adminTheme.readOnly.body': '현재 값을 표시합니다. 변경하려면 최고관리자에게 요청해 주세요.',
  'kasl.adminTheme.color.title': '대표 색',
  'kasl.adminTheme.color.help':
    // eslint-disable-next-line kasl/no-raw-color -- 부품의 색이 아니라 적는 형식의 예다
    '색은 #과 16진수 여섯 자리(예: #177245)로 입력하거나 팔레트에서 선택합니다.',
  'kasl.adminTheme.color.why':
    '밝은 화면의 배경과 대비가 3:1 이상이어야 버튼의 경계와 메뉴의 현재 위치가 보입니다.',
  'kasl.adminTheme.color.why.more': '회사나 단체를 알아보게 하는 색입니다.',
  'kasl.adminTheme.dark.field': '어두운 화면의 대표 색',
  'kasl.adminTheme.dark.picker': '어두운 화면의 대표 색 팔레트',
  'kasl.adminTheme.dark.why': '계산한 색이 원래 사용하던 색과 다르게 보일 때만 입력합니다.',
  'kasl.adminTheme.dark.why.more':
    '어두운 화면에서는 대표 색을 그대로 사용하면 배경과 대비가 모자라 밝기를 높여 계산합니다. 입력한 색도 같은 방법으로 버튼과 표시에 맞춰 사용합니다.',
  'kasl.adminTheme.dark.clear': '비우고 대표 색에서 계산',
  'kasl.adminTheme.focus.field': '초점 색',
  'kasl.adminTheme.focus.picker': '초점 색 팔레트',
  'kasl.adminTheme.focus.why': '배경과 대비가 3:1 이상이어야 합니다.',
  'kasl.adminTheme.focus.why.more':
    '키보드로 이동한 곳을 둘러싸는 선의 색입니다. 기본은 대표 색입니다. 대표 색으로는 초점이 눈에 잘 띄지 않을 때만 따로 선택합니다.',
  'kasl.adminTheme.focus.forcedColors':
    'Windows 고대비 테마를 활성화한 사람에게는 이 색 대신 기기 색이 사용됩니다.',
  'kasl.adminTheme.focus.clear': '비우고 대표 색 사용',
  'kasl.adminTheme.focus.problem.background':
    '초점 색과 밝은 화면의 배경의 대비가 {ratio}:1입니다. 키보드로 이동한 곳을 알아보려면 {required}:1 이상이어야 합니다.',
  'kasl.adminTheme.focus.suggestion': '초점 색으로 같은 색상의 더 진한 색을 제안합니다: {color}',
  'kasl.adminTheme.focus.useSuggestion': '제안한 초점 색 사용',
  'kasl.adminTheme.focus.likePrimary.title': '초점 색이 대표 색과 거의 같습니다',
  'kasl.adminTheme.focus.likePrimary':
    '이대로 저장할 수 있습니다. 비워 두면 대표 색을 변경할 때 초점 색도 함께 변경됩니다.',
  'kasl.adminTheme.color.field': '대표 색',
  'kasl.adminTheme.color.picker': '대표 색 팔레트',
  'kasl.adminTheme.computed': '대표 색에서 계산: {color}',
  // eslint-disable-next-line kasl/no-raw-color -- 부품의 색이 아니라 적는 모양의 예다
  'kasl.adminTheme.color.invalid': '#과 16진수 여섯 자리로 입력해 주세요(예: #177245).',
  'kasl.adminTheme.color.checking': '대비를 계산하는 중입니다',
  'kasl.adminTheme.color.problem.title': '이 색으로는 저장할 수 없습니다',
  'kasl.adminTheme.color.problem.lightBackground':
    '밝은 화면의 배경과 대비가 {ratio}:1입니다. 버튼의 경계와 메뉴의 현재 위치를 알아보려면 {required}:1 이상이어야 합니다.',
  'kasl.adminTheme.color.suggestion': '같은 색상의 더 진한 색을 제안합니다: {color}',
  'kasl.adminTheme.color.useSuggestion': '제안 색 사용',
  'kasl.adminTheme.preview.title': '미리 보기',
  'kasl.adminTheme.preview.light': '밝은 화면',
  'kasl.adminTheme.preview.dark': '어두운 화면',
  'kasl.adminTheme.preview.button': '저장',
  'kasl.adminTheme.preview.selected': '선택한 행',
  'kasl.adminTheme.preview.link': '링크',
  'kasl.adminTheme.preview.focus': '초점',
  'kasl.adminTheme.preview.values': '버튼 {fill}, 표시 {primary}, 링크 {link}, 초점 {focus}',
  'kasl.adminTheme.edit.summary': '대표 색 보기·변경 (현재 대표 색 {color})',
  'kasl.adminTheme.ratio.allPass': '대비: 모두 기준 통과',
  'kasl.adminTheme.ratio.someFail': '대비: 기준 미달 {count}개',
  'kasl.adminTheme.ratio.details': '대비 수치 보기',
  'kasl.adminTheme.ratio.item': '{name} {ratio}:1 (기준 {required}:1, {result})',
  'kasl.adminTheme.ratio.button': '버튼 글자',
  'kasl.adminTheme.ratio.background': '배경과 대표 색',
  'kasl.adminTheme.ratio.link': '링크',
  'kasl.adminTheme.ratio.focus': '초점',
  'kasl.adminTheme.ratio.pass': '통과',
  'kasl.adminTheme.ratio.fail': '미달',
  'kasl.adminTheme.color.save': '대표 색 저장',
  'kasl.adminTheme.color.reset': '기본값으로 되돌리기',
  'kasl.adminTheme.color.saved': '{time}에 대표 색을 저장했습니다. 관리자 화면에 바로 적용됩니다.',
  'kasl.adminTheme.color.resetDone': '대표 색을 기본 녹색으로 되돌렸습니다.',
  'kasl.adminTheme.logo.title': '사이트 로고',
  'kasl.adminTheme.logo.help':
    '관리자 화면의 머리글과 로그인 화면에 사이트 이름과 함께 표시됩니다. 다른 이미지와 같은 업로드 검사를 거칩니다. 로그인하지 않은 사람도 보는 이미지라 공개 파일로 둡니다.',
  'kasl.adminTheme.logo.field': '로고 이미지',
  'kasl.adminTheme.logo.none': '로고가 없습니다. 사이트 이름만 표시됩니다.',
  'kasl.adminTheme.logo.required': '업로드할 로고 이미지를 선택해 주세요.',
  'kasl.adminTheme.logo.altRequired':
    '로고의 대체 텍스트를 입력해 주세요(예: "데모문화재단 로고"). 사이트를 알아보는 정보라 장식으로 처리할 수 없습니다.',
  'kasl.adminTheme.logo.save': '로고 저장',
  'kasl.adminTheme.logo.remove': '로고 삭제',
  'kasl.adminTheme.logo.saved': '{time}에 로고를 저장했습니다.',
  'kasl.adminTheme.logo.removed': '로고를 삭제했습니다. 사이트 이름만 표시됩니다.',
  'kasl.settings.tabs': '설정 묶음',
  'kasl.settings.empty': '변경할 수 있는 설정이 없습니다',
  'kasl.settings.emptyBody':
    '이 계정의 권한으로 변경할 수 있는 설정이 없습니다. 필요하면 최고관리자에게 요청해 주세요.',
  'kasl.settings.on': '사용',
  'kasl.settings.off': '사용하지 않음',
  'kasl.settings.emptyValue': '(빈 값)',
  // 범용 카드의 값 칸: 칸 이름은 설정 이름, 칸 아래 값의 상태는 셋 중 하나
  'kasl.settings.labelOf': '{label} ({language})',
  'kasl.settings.current': '현재 값',
  'kasl.settings.state.stored': '변경한 값',
  'kasl.settings.state.storedAt': '변경한 값 · {at}',
  'kasl.settings.state.empty': '비어 있음(선택)',
  'kasl.settings.state.emptyRequired': '입력하지 않음 (필수)',
  'kasl.settings.state.defaultValue': '기본값: {value}',
  'kasl.settings.period.amount': '숫자',
  'kasl.settings.period.unit': '단위',
  'kasl.settings.period.unit.Y': '년',
  'kasl.settings.period.unit.M': '개월',
  'kasl.settings.period.unit.D': '일',
  'kasl.settings.period.value.Y': '{count}년',
  'kasl.settings.period.value.M': '{count}개월',
  'kasl.settings.period.value.D': '{count}일',
  'kasl.settings.period.unset': '아직 선택하지 않음',
  'kasl.settings.duration.unit.M': '분',
  'kasl.settings.duration.unit.H': '시간',
  'kasl.settings.duration.unit.D': '일',
  'kasl.settings.duration.value.M': '{count}분',
  'kasl.settings.duration.value.H': '{count}시간',
  'kasl.settings.duration.value.D': '{count}일',
  'kasl.settings.yearMonth.yearOption': '{year}년',
  'kasl.settings.dates.item': '날짜 {number}',
  'kasl.settings.dates.month': '월',
  'kasl.settings.dates.day': '일',
  'kasl.settings.dates.monthOption': '{month}월',
  'kasl.settings.dates.dayOption': '{day}일',
  'kasl.settings.dates.value': '{month}월 {day}일',
  'kasl.settings.dates.empty': '정한 날짜가 없습니다.',
  'kasl.settings.dates.add': '날짜 추가',
  'kasl.settings.dates.removeShort': '삭제',
  'kasl.settings.dates.remove': '날짜 {number} 삭제',
  'kasl.settings.dates.max': '날짜는 {max}개까지 추가할 수 있습니다.',
  'kasl.settings.json.dedicated':
    '이 설정은 값의 구조가 복잡해 여기서 수정하지 않습니다. 전용 화면에서 수정합니다.',
  'kasl.settings.badge.readOnly': '여기서는 볼 수만 있음',
  'kasl.settings.badge.reauth': '저장할 때 본인 확인',
  'kasl.settings.toDedicated': '"{label}"을(를) 변경하는 화면으로',
  'kasl.settings.readOnly':
    '이 설정은 여기서 변경할 수 없습니다. 안내에 기재된 전용 화면에서 변경해 주세요.',
  'kasl.settings.reasonRequired':
    '이 설정을 변경하려면 사유를 입력해야 합니다. 변경 사유를 한 문장으로 입력해 주세요.',
  'kasl.settings.error.integer': '숫자를 입력해 주세요. 예: 20',
  'kasl.settings.error.duration': '시간을 0 이상의 숫자로 입력하고 단위를 선택해 주세요.',
  'kasl.settings.error.period': '기간을 예처럼 입력해 주세요. 예: P1M(1개월), P1Y(1년)',
  'kasl.settings.error.periodAmount': '기간을 1 이상의 숫자로 입력하고 단위를 선택해 주세요.',
  'kasl.settings.error.json': 'JSON 형식이 맞지 않습니다. 괄호와 따옴표를 확인해 주세요.',
  'kasl.settings.help.list': '한 줄에 하나씩 입력합니다.',
  'kasl.settings.saveOf': '{label} 저장',
  'kasl.settings.saveOfLanguage': '{label} ({language}) 저장',
  'kasl.settings.saved': '{time}에 "{label}"을(를) 저장했습니다.',
  'kasl.settings.savedOf': '{time}에 "{label}"의 {language} 값을 저장했습니다.',
  'kasl.settings.reset': '기본값으로 되돌리기',
  'kasl.settings.resetOf': '{label} 기본값으로 되돌리기',
  'kasl.settings.resetOfLanguage': '{label} ({language}) 기본값으로 되돌리기',
  'kasl.settings.reset.body': '"{label}"을(를) 기본값({value})으로 되돌립니다.',
  'kasl.settings.reset.body.empty': '"{label}"의 값을 삭제합니다. 기본값이 없는 설정입니다.',
  'kasl.settings.reset.body.language':
    '"{label}"의 {language} 값을 삭제합니다. {language} 화면에는 {mainLanguage} 값이 표시됩니다.',
  'kasl.settings.reset.done': '{time}에 "{label}"을(를) 기본값으로 되돌렸습니다.',
  'kasl.settings.reset.done.empty': '{time}에 "{label}"의 값을 삭제했습니다.',
  'kasl.settings.form.basis': '관련 법령 보기',
  'kasl.settings.form.range': '{min}~{max} 사이로 입력합니다.',
  'kasl.settings.form.rangeUnit': '{min}~{max}{unit} 사이로 입력합니다.',
  'kasl.settings.form.period.unset': '아직 선택하지 않음',
  'kasl.settings.form.period.set': '기간 정함',
  'kasl.settings.form.period.amount': '{label}: 숫자',
  'kasl.settings.form.period.unit': '{label}: 단위',
  'kasl.settings.form.period.years': '년',
  'kasl.settings.form.period.months': '개월',
  'kasl.settings.form.period.days': '일',
  'kasl.settings.form.period.amountError': '1 이상의 숫자를 입력해 주세요. 예: 3',
  'kasl.policyContacts.title': '개인정보 처리방침에 기재하는 정보',
  'kasl.policyContacts.description':
    '개인정보 처리방침, 아동용 개인정보 안내, 내부 관리계획의 초안에 함께 사용됩니다. 변경하면 시행 중인 문서에 "갱신이 필요합니다"라는 안내가 표시됩니다. 필수 항목이 비어 있으면 초안 작성 도우미로 초안을 만들 수 없고, 선택 항목은 비워 두면 초안에서 제외됩니다.',
  'kasl.policyContacts.description.more':
    '법이 처리방침에 기재하게 한 값이라 묻습니다. 꼭 입력해야 하는 것은 성명이나 담당부서 이름 가운데 하나와 연락처입니다(개인정보 보호법 제30조 ① 제6호). 열람 청구 접수 부서는 표준 개인정보 보호지침 제19조 제16호의 기재 사항이고, 이 지침은 개인정보 보호법 제12조 ①에 따라 준수를 권장하는 지침입니다.',
  'kasl.policyContacts.description.basis.article': '제30조 ① 제6호',
  'kasl.policyContacts.description.basis.summary':
    '처리방침에 개인정보 보호책임자의 성명 또는 보호 업무 담당부서의 이름과 연락처를 기재해야 합니다.',
  'kasl.policyContacts.status.required': '필수 항목이 남았습니다: {items}.',
  'kasl.policyContacts.status.recommended':
    '필수 항목은 모두 입력했습니다. {items}까지 입력하면 더 좋습니다(선택).',
  'kasl.policyContacts.status.done': '필수 항목과 권장 항목을 모두 입력했습니다.',
  'kasl.policyContacts.missing.processorName': '개인정보처리자 이름',
  'kasl.policyContacts.missing.officerIdentity': '성명이나 담당부서 이름',
  'kasl.policyContacts.missing.officerContact': '전화번호나 이메일',
  'kasl.policyContacts.missing.officerName': '성명',
  'kasl.policyContacts.missing.officerDepartment': '담당부서 이름',
  'kasl.policyContacts.missing.officerPhone': '전화번호',
  'kasl.policyContacts.missing.officerEmail': '이메일',
  'kasl.policyContacts.processorName.commercial': '상호',
  'kasl.policyContacts.processorName.nonprofit': '법인·단체 이름',
  'kasl.policyContacts.processorName.help':
    '개인정보 처리방침에 개인정보처리자로 기재되는 이름입니다(법인이면 등기된 이름). 처리방침의 제목에도 사용됩니다.',
  'kasl.policyContacts.processorName.helpConfigured':
    '개인정보 처리방침에 개인정보처리자로 기재되는 이름입니다(법인이면 등기된 이름). 비워 두면 사이트를 만들 때 정한 "{name}"을(를) 사용합니다.',
  'kasl.policyContacts.officer.legend': '개인정보 보호책임자와 담당부서',
  'kasl.policyContacts.officer.group':
    '성명과 담당부서 이름 가운데 하나, 전화번호와 이메일 가운데 하나는 꼭 입력해야 합니다(개인정보 보호법 제30조 ① 제6호). 모두 입력하는 것을 개인정보 처리방침 작성지침(72페이지)이 권장합니다.',
  'kasl.policyContacts.officer.hint.identity':
    '성명이나 담당부서 이름 가운데 하나를 입력해 주세요.',
  'kasl.policyContacts.officer.hint.contact': '전화번호나 이메일 가운데 하나를 입력해 주세요.',
  'kasl.policyContacts.officer.help':
    '처리방침에 보호책임자의 성명이나 담당부서의 이름, 그리고 연락처를 기재해야 합니다. 정보주체가 문의와 고충을 바로 전할 수 있게 하기 위해서입니다. 소상공인이 보호책임자를 따로 지정하지 않으면 사업주나 대표자가 보호책임자가 되므로, 대표의 성명과 직위 "대표"를 입력합니다.',
  'kasl.policyContacts.officer.help.more':
    '개인정보 보호법 제31조 ① 단서와 ②, 시행령 제32조 ①에 따라 소상공인(상시 근로자 5명 미만, 광업·제조업·건설업·운수업은 10명 미만)은 보호책임자를 지정하지 않을 수 있고, 그러면 사업주나 대표자가 보호책임자가 됩니다. 지정할 때도 사업주나 대표자를 지정할 수 있습니다(같은 법 시행령 제32조 ② 제2호 가목). 사업자 정보의 연락처가 없으면, 사이트의 문의 양식에서 이 전화번호와 이메일을 다른 연락 방법으로 안내할 수도 있습니다.',
  'kasl.policyContacts.officer.help.basis.article': '제30조 ① 제6호',
  'kasl.policyContacts.officer.help.basis.summary':
    '처리방침에 개인정보 보호책임자의 성명 또는 보호 업무 담당부서의 이름과 연락처를 기재해야 합니다.',
  'kasl.policyContacts.officer.name': '성명',
  'kasl.policyContacts.officer.title': '직위',
  'kasl.policyContacts.officer.phone': '전화번호',
  'kasl.policyContacts.officer.email': '이메일',
  'kasl.policyContacts.officer.department': '개인정보 보호 담당부서',
  'kasl.policyContacts.officer.department.help':
    '고충 처리를 담당하는 부서의 이름입니다. 전화번호와 이메일은 보호책임자의 값을 함께 표시합니다.',
  'kasl.policyContacts.noDepartment': '담당부서가 따로 없습니다',
  'kasl.policyContacts.noDepartment.help':
    '부서가 나뉘어 있지 않으면 선택합니다. 선택하면 담당부서 입력란을 비우고, 처리방침의 보호책임자 항목에 보호책임자만 기재합니다. 열람 청구 접수 부서는 이 선택과 상관없이 아래에서 정합니다. 선택한 사람과 일시는 변경 기록에 남습니다.',
  'kasl.policyContacts.noDepartment.more':
    '법은 처리방침에 보호책임자의 성명 또는 고충 처리 부서의 이름과 연락처를 기재하게 하고(개인정보 보호법 제30조 ① 제6호), 부서가 없을 때 무엇을 기재하는지는 정하지 않았습니다. 그래서 직접 선택하고 그 선택을 기록해 둡니다.',
  'kasl.policyContacts.access.legend': '열람 청구 접수 부서',
  'kasl.policyContacts.access.help':
    '열람, 정정·삭제, 처리정지 요구를 받는 곳입니다. 개인정보 처리방침에 표시합니다.',
  'kasl.policyContacts.access.byOfficer': '개인정보 보호책임자(담당부서)의 연락처로 함께 받습니다',
  'kasl.policyContacts.access.byOfficer.help':
    '선택하면 아래 두 입력란을 비우고, 처리방침에 위에서 입력한 개인정보 보호책임자(담당부서)의 연락처로 안내합니다. 따로 받는 부서가 있으면 선택을 해제하고 부서 이름을 입력해 주세요.',
  'kasl.policyContacts.access.help.basis.article': '제19조 제16호',
  'kasl.policyContacts.access.help.basis.summary':
    '처리방침에 개인정보의 열람청구를 접수·처리하는 부서를 기재하도록 정합니다. 따로 두지 않으면 보호책임자의 연락처로 안내합니다(개인정보 처리방침 작성지침 65페이지).',
  'kasl.policyContacts.access.department': '부서 이름',
  'kasl.policyContacts.access.contact': '연락처',
  'kasl.policyContacts.access.contact.help':
    '전화번호나 이메일을 입력합니다. 비워 두면 처리방침에 부서 이름만 표시합니다.',
  'kasl.policyContacts.nameChange.legend': '이름이 변경된 사유',
  'kasl.policyContacts.nameChange.help':
    '시행하거나 예약한 문서가 있는 상태에서 지금 이름 "{from}"이(가) 변경되므로 묻습니다. 이미 시행한 버전에는 그때의 이름이 그대로 남습니다. 선택한 사유는 변경 기록에 남습니다.',
  'kasl.policyContacts.changedMeanwhile': '다른 관리자가 이 정보를 먼저 변경했습니다.',
  'kasl.policyContacts.nameChange.required': '이름이 변경된 사유를 선택해 주세요.',
  'kasl.policyContacts.nameChange.rename': '상호(명칭)만 변경되었습니다',
  'kasl.policyContacts.nameChange.transfer': '영업양도·합병 등으로 개인정보처리자가 변경되었습니다',
  'kasl.policyContacts.transfer.title': '정보주체에게 미리 알려야 합니다',
  'kasl.policyContacts.transfer.body':
    '영업양도·합병 등으로 개인정보를 다른 사람에게 이전하면 미리 정보주체에게 알려야 합니다. 알릴 사항은 개인정보를 이전하려는 사실, 영업양수자등의 성명(법인은 법인의 명칭), 주소, 전화번호 등 연락처, 이전을 원하지 않을 때 조치할 수 있는 방법과 절차입니다.',
  'kasl.policyContacts.transfer.how':
    '서면, 전자우편(이메일), 팩스, 전화, 문자전송 등으로 알립니다. 과실 없이 이 방법으로 알릴 수 없으면 홈페이지에 30일 이상 게재합니다. 이전하는 쪽이 이미 알렸으면 영업양수자등은 다시 알리지 않아도 됩니다.',
  'kasl.policyContacts.transfer.article': '제27조 ①·②',
  'kasl.policyContacts.transfer.summary':
    '영업양도·합병 등으로 개인정보를 이전할 때 이전하는 쪽은 미리, 이전받는 쪽은 지체 없이 정보주체에게 알려야 합니다. 알리는 방법은 같은 법 시행령 제29조가 정합니다.',
  'kasl.policyContacts.save': '개인정보 처리방침에 기재하는 정보 저장',
  'kasl.settings.ai.title': 'AI 크롤러 설정의 반영 상태',
  'kasl.settings.ai.current':
    '현재 설정은 "{policy}"입니다(관리자가 정한 값). robots.txt에는 바로 반영됩니다.',
  'kasl.settings.ai.currentDefault':
    '현재 설정은 "{policy}"입니다(사이트의 기본값). robots.txt에는 바로 반영됩니다.',
  'kasl.settings.ai.pending.title': 'CDN·웹 방화벽 설정 반영을 기다리는 중입니다',
  'kasl.settings.ai.pending.body':
    '운영 담당자가 CDN·웹 방화벽의 AI 봇 설정을 "{policy}"(으)로 맞춘 뒤 [반영 완료]를 눌러 주세요.',
  'kasl.settings.ai.changedAt': '설정 변경 일시: {at}',
  'kasl.settings.ai.confirm': '반영 완료',
  'kasl.settings.ai.confirmed': 'CDN·웹 방화벽 설정 반영을 확인했습니다.',
  'kasl.settings.ai.noRecipients':
    '운영 알림 이메일을 받는 사람이 없습니다. 이 설정을 변경해도 운영 담당자에게 알림이 전송되지 않으니 직접 알려 주세요.',
  'kasl.settings.ai.where': '값은 아래 목록의 "AI 크롤러"에서 변경합니다.',
  'kasl.settings.ai.edgeSync.on':
    'robots.txt를 지키지 않는 봇은 CDN·웹 방화벽(사이트 앞에서 들어오는 접속을 걸러 주는 서비스)에서 차단하며, 이 설정은 운영 담당자가 따로 변경합니다. "AI 크롤러" 값을 변경하면 운영 담당자에게 이메일로 자동으로 알립니다.',
  'kasl.settings.ai.edgeSync.off':
    '이 사이트는 CDN·웹 방화벽(사이트 앞에서 들어오는 접속을 걸러 주는 서비스)의 AI 봇 설정을 함께 맞추지 않습니다. 변경해도 robots.txt만 변경되고 운영 담당자에게 알리지 않습니다.',
  'kasl.redirects.title': '옛 주소 연결',
  'kasl.redirects.description':
    '없어진 옛 주소로 들어온 방문자와 검색엔진을 새 주소로 보냅니다. 주소를 변경하는 기능이 자동으로 추가한 규칙도 여기에 표시됩니다.',
  'kasl.redirects.add.title': '규칙 추가',
  'kasl.redirects.add.action': '규칙 추가',
  'kasl.redirects.field.oldPath': '옛 주소',
  'kasl.redirects.field.oldPath.help':
    '/로 시작하는 사이트 안의 주소를 /en 같은 언어 표시 없이 입력합니다. 예: /intro',
  'kasl.redirects.field.newPath': '새 주소',
  'kasl.redirects.field.newPath.help': '/로 시작하는 사이트 안의 주소를 입력합니다. 예: /about',
  'kasl.redirects.field.prefix': '아래 주소도 함께 변경',
  'kasl.redirects.field.prefix.help':
    '옛 주소 아래의 주소(/intro/history 등)도 새 주소 아래의 같은 자리로 보냅니다.',
  'kasl.redirects.field.note': '메모',
  'kasl.redirects.field.note.help': '규칙을 추가한 이유를 입력합니다(선택, 200자까지).',
  'kasl.redirects.error.oldRequired': '옛 주소를 입력해 주세요.',
  'kasl.redirects.error.newRequired': '새 주소를 입력해 주세요.',
  'kasl.redirects.error.notPath':
    '/로 시작하는 사이트 안의 주소를 입력해 주세요. 방문자를 다른 사이트로 보내는 규칙은 피싱에 악용될 수 있어 다른 사이트의 주소는 입력할 수 없습니다.',
  'kasl.redirects.error.same': '옛 주소와 새 주소가 같습니다.',
  'kasl.redirects.error.exists':
    '같은 옛 주소의 규칙이 이미 있습니다. 먼저 삭제한 뒤 다시 추가해 주세요.',
  'kasl.redirects.added': '{time}에 규칙을 추가했습니다: {from} → {to}',
  'kasl.redirects.added.oldPathLive':
    '옛 주소 {from}은(는) 지금 사용하고 있는 주소라, 그 페이지가 없어진 뒤부터 이 규칙이 적용됩니다.',
  'kasl.redirects.added.oldPathLivePrefix':
    '옛 주소 {from}은(는) 지금 사용하고 있는 주소라, 이 규칙은 그 아래의 없는 주소에만 적용됩니다.',
  'kasl.redirects.added.newPathUnknown':
    '새 주소 {to}은(는) 지금 사이트에 없는 주소입니다. 맞는지 확인해 주세요.',
  'kasl.redirects.state.notApplied': '지금은 적용되지 않음',
  'kasl.redirects.state.belowOnly': '아래의 없는 주소에만 적용',
  'kasl.redirects.state.newPathUnknown': '지금 사이트에 없는 주소',
  'kasl.redirects.search': '주소·메모 검색',
  'kasl.redirects.empty': '연결 규칙이 없습니다',
  'kasl.redirects.emptyBody': '주소를 변경한 페이지가 있으면 옛 주소와 새 주소를 입력해 주세요.',
  'kasl.redirects.emptySearch': '"{q}"에 맞는 규칙이 없습니다. 다른 검색어로 검색해 주세요.',
  'kasl.redirects.caption': '연결 규칙',
  'kasl.redirects.summary': '모두 {total}건. 최근에 추가한 규칙부터 표시됩니다.',
  'kasl.redirects.column.scope': '범위',
  'kasl.redirects.scope.exact': '이 주소만',
  'kasl.redirects.scope.prefix': '아래 주소까지',
  'kasl.redirects.column.source': '추가한 사람',
  'kasl.redirects.source.admin': '관리자',
  'kasl.redirects.source.board': '시스템(게시판)',
  // 사이트가 만든 기능이 추가한 규칙. 기능의 내부 이름은 보이지 않는다
  'kasl.redirects.source.auto': '시스템(자동 추가)',
  'kasl.redirects.note.none': '없음',
  'kasl.redirects.column.createdAt': '추가한 일시',
  'kasl.redirects.remove': '규칙 삭제',
  'kasl.redirects.remove.body':
    '{from} → {to} 규칙을 삭제합니다. 옛 주소로 들어오면 다시 "페이지를 찾을 수 없습니다"가 표시됩니다.',
  'kasl.redirects.removed': '{from}의 규칙을 삭제했습니다.',
  'kasl.redirects.gone': '{from}의 규칙은 이미 삭제되어 없습니다.',
  // 버전 정보와 오픈소스 고지
  'kasl.systemInfo.title': '버전 정보',
  'kasl.systemInfo.description':
    '이 사이트의 버전과 사이트가 사용하는 기반 소프트웨어의 버전입니다. 문제를 문의할 때 이 화면의 값을 함께 알려 주세요.',
  'kasl.systemInfo.kasl': '기반 소프트웨어 버전',
  'kasl.systemInfo.site': '사이트 버전',
  'kasl.systemInfo.release': '릴리스',
  'kasl.systemInfo.commit': '커밋',
  'kasl.systemInfo.none': '알 수 없음',
  'kasl.systemInfo.devBuild': '개발 빌드',
  'kasl.systemInfo.notices': '오픈소스 고지',
  'kasl.systemInfo.noticesDescription':
    '이 사이트의 서버 프로그램과 방문자의 브라우저에서 실행되는 프로그램에 사용한 오픈소스의 이름, 버전, 라이선스와 라이선스 원문입니다.',
  'kasl.notices.files':
    '오픈소스 라이선스가 요구하는 고지 내용은 다운로드하는 고지 파일에 모두 들어 있습니다. 이 화면은 같은 내용을 찾기 쉽게 탭으로 나누어 표시합니다.',
  'kasl.notices.downloadServer': '서버 오픈소스 고지 파일 다운로드',
  'kasl.notices.downloadBrowser': '브라우저 오픈소스 고지 파일 다운로드',
  'kasl.notices.downloaded': '{name} 파일을 다운로드했습니다.',
  'kasl.notices.tabs': '오픈소스 고지 내용',
  'kasl.notices.search': '오픈소스 이름 검색',
  'kasl.notices.found': '이름에 "{q}"이(가) 들어 있는 오픈소스 {count}개입니다.',
  'kasl.notices.emptySearch': '이름에 "{q}"이(가) 들어 있는 오픈소스가 없습니다.',
  'kasl.notices.server': '서버에서 사용하는 오픈소스',
  'kasl.notices.serverSummary': '서버 프로그램에 사용한 오픈소스 {count}개입니다.',
  'kasl.notices.browser': '브라우저에서 사용하는 오픈소스',
  'kasl.notices.browserSummary':
    '방문자와 관리자의 브라우저에서 실행되는 프로그램에 사용한 오픈소스 {count}개입니다.',
  'kasl.notices.missingServer':
    '서버에서 사용하는 오픈소스의 고지 파일이 없습니다. 개발 중인 사이트에서는 파일이 만들어지지 않았을 수 있습니다.',
  'kasl.notices.missingBrowser':
    '브라우저에서 사용하는 오픈소스의 고지 파일이 없습니다. 개발 중인 사이트에서는 파일이 만들어지지 않았을 수 있습니다.',
  'kasl.notices.dataSources': '데이터 출처',
  'kasl.notices.dataSourcesSummary':
    '서버와 브라우저에서 사용하는 오픈소스 목록에 표시되지 않는 데이터(목록 파일 등)의 출처와 라이선스입니다.',
  'kasl.notices.provider': '데이터가 들어 있는 오픈소스',
  'kasl.notices.details': '설명',
  'kasl.notices.texts': '라이선스 원문',
  'kasl.notices.textsSummary':
    '라이선스 원문이 같은 오픈소스는 한데 묶어 원문을 한 번만 표시합니다. 저작권 표시가 다르면 따로 표시합니다.',
  'kasl.notices.textsFound': '라이선스 원문 {count}개',
  'kasl.notices.emptyTexts':
    '선택한 라이선스 종류와 오픈소스 이름에 맞는 라이선스 원문이 없습니다.',
  'kasl.notices.expandAll': '표시된 원문 모두 펼치기',
  'kasl.notices.collapseAll': '표시된 원문 모두 접기',
  'kasl.notices.column.name': '이름',
  'kasl.notices.column.version': '버전',
  'kasl.notices.column.license': '라이선스',
  'kasl.notices.column.text': '원문',
  'kasl.notices.noText': '원문 파일 없음',
  'kasl.notices.textLink': '{kind} 원문',
  'kasl.notices.kind.label': '라이선스 종류',
  'kasl.notices.kind.all': '모든 종류',
  'kasl.notices.kind.notice': 'NOTICE 파일',
  'kasl.notices.kind.other': '그 밖의 라이선스',
  'kasl.notices.kindCount': '{kind} ({count}개)',
  'kasl.notices.ownerMore': '{owner} 외 {count}개',
  'kasl.notices.owners': '이 라이선스 원문이 적용되는 오픈소스 ({count}개)',

  // 시스템 점검 예정 안내
  'kasl.maintenanceSchedule.title': '시스템 점검 예정 안내',
  'kasl.maintenanceSchedule.description':
    '다가오는 시스템 점검의 시작·끝 예정 시각과 내용을 입력하면 공개 화면과 관리자 화면의 위쪽에 미리 알립니다. 서버의 점검 모드(점검 안내 화면)는 운영 담당자가 서버에서 따로 활성화합니다.',
  'kasl.maintenanceSchedule.lead':
    '시작 {hours}시간 전부터 끝 예정 시각까지 표시됩니다. 끝 예정 시각이 지나면 자동으로 사라집니다.',
  'kasl.maintenanceSchedule.current.title': '등록한 일정',
  'kasl.maintenanceSchedule.current.none': '등록한 시스템 점검 일정이 없습니다.',
  'kasl.maintenanceSchedule.current.period': '{from} ~ {to}',
  'kasl.maintenanceSchedule.current.reasonNone': '입력하지 않음',
  'kasl.maintenanceSchedule.current.updated': '{name}, {at}',
  'kasl.maintenanceSchedule.status.label': '상태',
  'kasl.maintenanceSchedule.status.waiting': '안내 전',
  'kasl.maintenanceSchedule.status.shown': '안내 중',
  'kasl.maintenanceSchedule.status.ended': '끝남',
  'kasl.maintenanceSchedule.column.period': '기간',
  'kasl.maintenanceSchedule.column.reason': '내용',
  'kasl.maintenanceSchedule.column.updated': '마지막으로 수정한 사람',
  'kasl.maintenanceSchedule.form.create': '일정 등록',
  'kasl.maintenanceSchedule.form.edit': '일정 수정',
  'kasl.maintenanceSchedule.field.period': '점검 기간',
  'kasl.maintenanceSchedule.field.startsAt': '시작 날짜',
  'kasl.maintenanceSchedule.field.startsAtTime': '시작 시각',
  'kasl.maintenanceSchedule.field.endsAt': '끝 예정 날짜',
  'kasl.maintenanceSchedule.field.endsAtTime': '끝 예정 시각',
  'kasl.maintenanceSchedule.field.reason': '내용',
  'kasl.maintenanceSchedule.field.reasonOf': '내용({language})',
  'kasl.maintenanceSchedule.field.reason.empty': '비우면 그 언어 화면에는 일시만 표시됩니다.',
  'kasl.maintenanceSchedule.field.reason.help':
    '방문자에게 그대로 표시되는 짧은 설명이므로 개인정보는 입력하지 않습니다. 한 줄, 100자 이하로 입력합니다. 예: 서버 이전',
  'kasl.maintenanceSchedule.error.dateRequired': '날짜를 입력해 주세요.',
  'kasl.maintenanceSchedule.error.timeRequired': '시각을 입력해 주세요.',
  'kasl.maintenanceSchedule.error.invalid': '없는 날짜나 시각입니다.',
  'kasl.maintenanceSchedule.error.order': '끝 예정 시각은 시작 시각보다 뒤여야 합니다.',
  'kasl.maintenanceSchedule.error.reasonLength': '내용은 100자 이하로 입력해 주세요.',
  'kasl.maintenanceSchedule.saveNotice.strong': '저장해도 사이트가 점검 모드로 변경되지 않습니다.',
  'kasl.maintenanceSchedule.saveNotice.body':
    '점검 시각이 되면 운영 담당자가 서버에서 점검 모드를 활성화해야 합니다.',
  'kasl.maintenanceSchedule.save': '저장',
  'kasl.maintenanceSchedule.saved':
    '{time}에 시스템 점검 일정을 저장했습니다. 운영 담당자에게 점검 일정을 알려 주세요.',
  'kasl.maintenanceSchedule.delete': '일정 삭제',
  'kasl.maintenanceSchedule.delete.body':
    '시스템 점검 일정을 삭제하면 공개 화면과 관리자 화면의 시스템 점검 예정 안내가 바로 사라집니다.',
  'kasl.maintenanceSchedule.deleted': '시스템 점검 일정을 삭제했습니다.',
  'kasl.maintenanceSchedule.preview': '방문자에게 표시되는 모양',
  // 운영 주체의 법적 성격. 질문의 글은 새 사이트 생성기(LegalQuestionTexts)와 같게 둔다
  'kasl.legal.title': '운영 주체의 법적 성격',
  'kasl.legal.description':
    '운영 주체의 종류 등 일곱 질문의 답변에 따라 이 사이트가 기능의 기본값, 화면의 안내, 처리방침 초안의 항목을 맞춥니다. 이 화면은 보기만 합니다.',
  'kasl.legal.lead':
    '답변은 사이트를 만들 때 사이트 개발자가 시스템 설정에 기록해 두는 값이라 이 화면이나 "사이트 설정" 메뉴에서는 변경할 수 없습니다. 변경하려면 사이트 개발자에게 요청합니다. 사이트 개발자가 시스템 설정을 변경해 다시 배포하면 변경됩니다.',
  'kasl.legal.lead.more':
    '어떤 답변이든 보안·접근성·개인정보 보호의 수준은 낮아지지 않습니다. 법적 의무가 없어도 피해를 방지하는 절차는 똑같이 따릅니다. 처리방침 초안에 들어가는 답변이 변경되면 처리방침에 "갱신 필요"가 표시되어 처리방침을 새 답변에 맞게 수정해야 한다는 것을 알려 줍니다.',
  'kasl.legal.changed':
    '운영 주체의 성격이 변경되었으면 사이트 개발자에게 알려 주세요. 이미 쌓인 데이터와 보류를 검토해야 합니다.',
  'kasl.legal.summary.caption': '질문과 현재 답변',
  'kasl.legal.summary.question': '질문',
  'kasl.legal.explain.summary': '설명 보기: 묻는 이유와 이 답변으로 변경되는 것',
  'kasl.legal.current': '현재 답변',
  'kasl.legal.why': '왜 묻나요?',
  'kasl.legal.changes': '이 답변으로 변경되는 것',
  'kasl.legal.q1.title': '1. 운영 주체의 종류',
  'kasl.legal.q1.why':
    '이 사이트는 민간 회사·단체(비영리·영리)를 위해 만들어져 공공기관과 학교는 지원 대상이 아닙니다. 공공기관의 범위는 아래 「공공기록물 관리에 관한 법률」과 그 시행령의 원문을 따릅니다. 특별법으로 세운 법인, 지방자치단체의 출자·출연기관, 사립 유치원·사립 학교, 대안학교처럼 경계에 있는 곳은 이 사이트가 판정하지 않으니 원문을 보고 직접 판단해 주세요. 영리 목적의 운영 주체는 침해사고 신고(정보통신망법 제48조의3)와 임시조치(제44조의2)가 법적 의무입니다.',
  'kasl.legal.q1.changes': '이 답변에 따라 다음이 달라집니다.',
  'kasl.legal.q1.changes.duty':
    '침해사고 신고와 임시조치: 영리면 법적 의무로 표시하고, 그 밖에는 법적 의무가 아닐 수 있다고 표시합니다. 어느 쪽이든 피해를 방지하기 위해 같은 절차를 따릅니다.',
  'kasl.legal.q1.changes.public':
    '공공기관·학교: 지원 대상이 아니어서 이 답변으로는 사이트가 시작하지 않습니다.',
  'kasl.legal.law.original.summary': '법령 원문 보기',
  'kasl.legal.q1.law.title': '공공기관의 범위(원문)',
  'kasl.legal.q1.law.act': '「공공기록물 관리에 관한 법률」 제3조(정의) 1호',
  'kasl.legal.q1.law.act.text':
    '“공공기관”이란 국가기관, 지방자치단체, 그 밖에 대통령령으로 정하는 기관을 말한다.',
  'kasl.legal.q1.law.decree': '「공공기록물 관리에 관한 법률 시행령」 제3조(공공기관의 범위)',
  'kasl.legal.q1.law.decree.text':
    '「공공기록물 관리에 관한 법률」(이하 “법”이라 한다) 제3조제1호에서 “대통령령으로 정하는 기관”이란 다음 각 호의 기관을 말한다.',
  'kasl.legal.q1.law.item1': '1. 「공공기관의 운영에 관한 법률」 제4조에 따른 기관',
  'kasl.legal.q1.law.item2': '2. 「지방공기업법」에 따른 지방공사 및 지방공단',
  'kasl.legal.q1.law.item3':
    '3. 「지방자치단체 출자ㆍ출연 기관의 운영에 관한 법률」 제2조제1항에 따른 출자ㆍ출연기관 중 해당 지방자치단체의 조례로 정하는 기관',
  'kasl.legal.q1.law.item4':
    '4. 특별법에 의하여 설립한 법인(다만, 「지방문화원진흥법」에 의한 문화원 및 특별법에 의하여 설립된 조합ㆍ협회를 제외한다)',
  'kasl.legal.q1.law.item5':
    '5. 「유아교육법」, 「초ㆍ중등교육법」 및 「고등교육법」, 그 밖에 다른 법률에 따라 설립된 각급 학교',
  'kasl.legal.q1.law.amended':
    '2027년 2월 26일부터 3호는 다음 3호와 3호의2로 바뀝니다(2026. 8. 25. 개정).',
  'kasl.legal.q1.law.amended.item3':
    '3. 「지방자치단체 출자ㆍ출연 기관의 운영에 관한 법률」 제5조에 따라 지정ㆍ고시된 출자기관 중 다음 각 목의 기관 — 가. 지방자치단체의 지분이 100분의 50 이상인 출자기관, 나. 지방자치단체의 지분이 100분의 50 미만인 출자기관 중 해당 지방자치단체의 조례로 정하는 기관',
  'kasl.legal.q1.law.amended.item3-2':
    '3의2. 「지방자치단체 출자ㆍ출연 기관의 운영에 관한 법률」 제5조에 따라 지정ㆍ고시된 출연기관',
  'kasl.legal.type.nonprofit': '민간 비영리',
  'kasl.legal.type.commercial': '영리',
  'kasl.legal.q2.title': '2. 「아동·청소년의 성보호에 관한 법률」 제34조 ②의 기관·시설',
  'kasl.legal.q2.why':
    '이 기관·시설의 장과 종사자는 아동·청소년대상 성범죄를 알게 되면 수사기관에 신고할 의무가 있습니다(어기면 300만원 이하의 과태료, 「아동·청소년의 성보호에 관한 법률」 제67조 ④).',
  'kasl.legal.q2.changes':
    '해당하는 기관·시설이 있으면 관리자가 신고 처리 화면에서 아동·청소년 성착취물 신고를 열 때 "이 사이트의 운영 주체는 직무상 알게 된 아동·청소년대상 성범죄를 수사기관에 신고해야 하는 기관·시설·단체입니다. 삭제와 별도로 수사기관(112 등)에 신고해야 합니다."라는 안내가 표시됩니다. 게시물을 삭제하는 것으로 끝내지 않고 수사기관에도 신고해야 한다는 것을 그 자리에서 알려 줍니다.',
  'kasl.legal.facility.none': '해당 없음',
  'kasl.legal.facility.kindergarten': '유치원',
  'kasl.legal.facility.childcare': '어린이집·육아종합지원센터',
  'kasl.legal.facility.school': '초·중등·고등교육법의 학교, 위탁 교육기관, 국제학교',
  'kasl.legal.facility.education-office-facility':
    '교육청·교육지원청의 학생상담지원시설·위탁 교육시설',
  'kasl.legal.facility.academy': '학원·교습소',
  'kasl.legal.facility.sports-organization': '체육단체',
  'kasl.legal.facility.medical': '의료기관',
  'kasl.legal.facility.child-welfare': '아동복지시설·통합서비스 수행기관',
  'kasl.legal.facility.disability-welfare': '장애인복지시설',
  'kasl.legal.facility.single-parent-welfare': '한부모가족복지시설',
  'kasl.legal.facility.youth-activity': '청소년활동시설',
  'kasl.legal.facility.youth-counseling': '청소년상담복지센터·청소년쉼터',
  'kasl.legal.facility.out-of-school-youth': '학교 밖 청소년 지원센터',
  'kasl.legal.facility.youth-rehabilitation': '청소년 보호·재활센터',
  'kasl.legal.facility.prostitution-victim-support': '성매매피해자 지원시설·상담소',
  'kasl.legal.facility.domestic-violence-support': '가정폭력 상담소·보호시설',
  'kasl.legal.facility.sexual-violence-support': '성폭력피해상담소·보호시설',
  'kasl.legal.facility.entertainment-agency': '대중문화예술기획업소',
  'kasl.legal.q3.title': '3. 회원이라는 사실만으로 민감정보가 드러나나요?',
  'kasl.legal.q3.why':
    '개인정보 보호법 제23조의 민감정보(사상·신념, 노동조합·정당 가입, 정치적 견해, 건강 등)는 다른 처리와 따로 본인에게 동의를 받아야 하고, 유출되면 1명이라도 개인정보보호위원회나 한국인터넷진흥원에 신고해야 합니다.',
  'kasl.legal.q3.changes': '"예"이면 다음이 달라집니다.',
  'kasl.legal.q3.changes.consent':
    '회원 가입: 가입 화면에 민감정보 처리에 대한 별도 동의가 추가됩니다. 이 동의를 해야 가입할 수 있으므로, 회원이 동의를 철회하려면 탈퇴해야 합니다.',
  'kasl.legal.q3.changes.policy': '처리방침 초안: 민감정보를 처리한다는 항목이 들어갑니다.',
  'kasl.legal.q3.changes.breach':
    '개인정보 유출 신고: 유출된 사람이 1명이어도 개인정보보호위원회나 한국인터넷진흥원에 신고해야 합니다.',
  'kasl.legal.q3.examples.caption': '판단 예시',
  'kasl.legal.q3.examples.group': '홈페이지의 회원',
  'kasl.legal.q3.examples.answer': '답변',
  'kasl.legal.q3.examples.patients': '환자·장애인 단체',
  'kasl.legal.q3.examples.patients.answer': '예(건강)',
  'kasl.legal.q3.examples.religion': '종교 단체',
  'kasl.legal.q3.examples.religion.answer': '예(신념)',
  'kasl.legal.q3.examples.union': '노동조합',
  'kasl.legal.q3.examples.union.answer': '예(노동조합 가입)',
  'kasl.legal.q3.examples.party': '정당·정치 단체',
  'kasl.legal.q3.examples.party.answer': '예(정당 가입, 정치적 견해)',
  'kasl.legal.q3.examples.community': '지역 모임, 동호회',
  'kasl.legal.q3.examples.community.answer': '아니요',
  'kasl.legal.q3.examples.business': '회사·상점 홈페이지',
  'kasl.legal.q3.examples.business.answer': '아니요',
  'kasl.legal.q4.title': '4. 부가통신사업자인가요?',
  'kasl.legal.q4.why':
    '전기통신사업자는 통신비밀보호법에 따라 인터넷 로그기록자료를 3개월 보관해야 합니다. 신고된 글이 불법촬영물인지 판단하기 어려울 때 방송미디어통신심의위원회에 심의를 요청하는 전기통신사업법의 절차도 부가통신사업자 등에게만 있습니다(같은 법 시행령 제30조의5 ③).',
  'kasl.legal.q4.changes':
    '처리방침 초안에 방문자 접속 기록(접속 로그)의 보관 기간과 그 근거가 다르게 기재되고, 불법촬영물 신고를 처리하는 방법이 달라집니다.',
  'kasl.legal.q4.changes.yes':
    '"예"이면 통신비밀보호법의 3개월 보관 의무에 따라 93일로 고정되고, "「통신비밀보호법」에 따라 보관한 뒤 파기합니다"라고 기재합니다.',
  'kasl.legal.q4.changes.no':
    '"아니요"이면 이 보관 의무가 없어 사이트를 만들 때 정한 날수(권장 93일)를 사용하고, "보안 사고의 원인 확인과 부정 이용 대응에 필요한 기간 동안 보관한 뒤 파기합니다"라고 기재합니다.',
  'kasl.legal.q4.changes.reviewYes':
    '"예"이면 판단하기 어려운 불법촬영물 신고를 방송미디어통신심의위원회에 심의 요청할 수 있고, 신고서와 처리방침 초안에 신고인의 정보가 위원회에 전달될 수 있다고 기재합니다.',
  'kasl.legal.q4.changes.reviewNo':
    '"아니요"이면 관리자가 글을 직접 확인해 삭제하거나 다시 공개합니다. 신고서의 정보를 위원회에 보내지 않습니다.',
  'kasl.legal.q4.criteria.title': '판단 기준(전기통신사업법 제2조·제22조, 시행령 제30조)',
  'kasl.legal.q4.criteria.what':
    '부가통신사업은 인터넷에서 다른 사람들의 통신을 이어 주는 서비스를 사업으로 하는 것입니다. 이용자끼리 글이나 메시지를 주고받는 온라인 커뮤니티, SNS, 대화방이 그런 서비스입니다. 위에서부터 차례로 봅니다.',
  'kasl.legal.q4.criteria.registered': '과학기술정보통신부에 부가통신사업을 신고했으면 "예"입니다.',
  'kasl.legal.q4.criteria.special':
    '웹하드·P2P처럼 이용자끼리 파일을 주고받게 하는 것이 주된 목적인 서비스(「저작권법」 제104조)와 문자메시지 발송 서비스를 사업으로 하면 신고가 아니라 등록을 해야 합니다(「전기통신사업법」 제2조 14호, 제22조 ②). 자본금이 1억원 이하여도 등록해야 하고, 답변은 "예"입니다.',
  'kasl.legal.q4.criteria.deemed':
    '신고하지 않았어도 그런 서비스를 사업으로 하고 자본금이 1억원 이하면 신고한 것으로 봅니다(「전기통신사업법」 제22조 ⑤ 1호, 같은 법 시행령 제30조 ①). "예"입니다.',
  'kasl.legal.q4.criteria.required':
    '그런 서비스를 사업으로 하고 자본금이 1억원을 넘으면 신고해야 합니다(「전기통신사업법」 제22조 ①). 신고하면 "예"입니다.',
  'kasl.legal.q4.criteria.none': '그런 서비스를 사업으로 하지 않으면 "아니요"입니다.',
  'kasl.legal.q4.criteria.gap':
    '비영리 단체가 운영하는 게시판이나 댓글, 회사 소개 사이트의 문의·댓글이 부가통신사업에 해당하는지는 법령에 분명한 기준이 없습니다. 이 사이트가 대신 정하지 않으니, 위 기준을 보고 선택해 사이트 개발자에게 알리고 선택한 이유를 내부 기록으로 남겨 주세요.',
  'kasl.legal.q7.title': '7. 사전조치의무사업자인가요?',
  'kasl.legal.q7.why':
    '부가통신사업자 가운데 규모가 큰 곳과 웹하드·P2P 서비스를 하는 곳은 「전기통신사업법」 제22조의5 ②에 따라 불법촬영물이 퍼지지 않게 미리 조치할 의무가 있습니다. 이런 사업자를 "사전조치의무사업자"라고 합니다(같은 법 시행령 제30조의6 ①). 부가통신사업자(신고하거나 등록한 자, 신고한 것으로 보는 자) 가운데 정해지므로 4번이 "아니요"면 "아니요"입니다.',
  'kasl.legal.q7.changes':
    '"예"이면 「불법촬영물등 유통방지를 위한 기술적·관리적 조치 기준」의 의무 가운데 이 사이트가 갖춘 것을 앱이 시작할 때 확인하거나 처리 화면에서 지키게 합니다. "아니요"이면 확인하지 않습니다.',
  'kasl.legal.q7.changes.reports':
    '불법촬영물등 신고의 신고서와 처리 결과를 3년 동안 보관합니다(「불법촬영물등 유통방지를 위한 기술적·관리적 조치 기준」 제5조 ④). 시스템 설정에서 정한 처리 기록 보관 기간이 3년보다 짧아도 불법촬영물등 신고는 3년 동안 보관하고, 그 밖의 신고는 정한 기간에 삭제합니다.',
  'kasl.legal.q7.changes.comments':
    '댓글 작성 화면의 불법촬영물 사전 안내를 비활성화할 수 없습니다(「불법촬영물등 유통방지를 위한 기술적·관리적 조치 기준」 제8조).',
  'kasl.legal.q7.changes.notice':
    '불법촬영물 정식 신고의 처리 기간은 한 차례만 연장할 수 있습니다(「불법촬영물등 유통방지를 위한 기술적·관리적 조치 기준」 제5조 ③). 한 번 연장한 신고는 다시 연장할 수 없습니다.',
  'kasl.legal.q7.changes.policy':
    '처리방침 초안의 신고 행에 불법촬영물등 신고의 신고서와 처리결과를 이 기준에 따라 3년간 보관한다고 기재합니다.',
  'kasl.legal.q7.changes.other':
    '신고된 불법촬영물의 검색 제한과 이용자가 업로드하는 영상을 정부가 정한 기술로 걸러내는 조치(「불법촬영물등 유통방지를 위한 기술적·관리적 조치 기준」 제6조·제7조), 유통방지 계획(같은 기준 제3조)은 이 사이트에 없습니다. 답변이 "예"이면 따로 갖춥니다.',
  'kasl.legal.q7.criteria.title': '판단 기준(「전기통신사업법 시행령」 제30조의6 ①, 별표 3의2)',
  'kasl.legal.q7.criteria.special':
    '웹하드·P2P처럼 이용자끼리 파일을 주고받게 하는 것이 주된 목적인 서비스(「저작권법」 제104조)를 하면 매출과 이용자 수에 관계없이 "예"입니다(「전기통신사업법 시행령」 제30조의6 ① 1호). 파일을 업로드한 사람에게 포인트나 저장 공간 같은 혜택을 주는 서비스, 다운로드하는 사람에게 비용을 받는 서비스, P2P 기술로 공유하게 하고 수익을 얻는 서비스가 해당합니다(문화체육관광부 고시 「특수한 유형의 온라인서비스제공자의 범위」).',
  'kasl.legal.q7.criteria.general':
    '그 밖의 부가통신사업자는 아래 서비스를 제공하고 규모도 기준 이상이면 "예"입니다(「전기통신사업법 시행령」 제30조의6 ① 2호).',
  'kasl.legal.q7.criteria.service':
    '이용자가 글·사진·영상을 올려 여러 사람과 나누는 서비스(SNS, 온라인 커뮤니티, 대화방), 개인방송, 검색 서비스 가운데 하나를 제공합니다.',
  'kasl.legal.q7.criteria.excluded':
    '상품 판매, 금융, 의료, 교육, 신문·잡지, 뉴스, 음악, 방송, 게임, 만화가 주된 목적인 서비스와 국가·지방자치단체·공공기관의 서비스는 빠집니다.',
  'kasl.legal.q7.criteria.scale':
    '전년도 부가통신서비스 매출이 10억 원 이상이거나, 전년도 말 기준 직전 3개월 동안 하루 평균 이용자가 10만 명 이상입니다.',
  'kasl.legal.q7.criteria.yearly': '규모는 전년도 기준이라 해가 바뀌면 다시 확인해 주세요.',
  'kasl.legal.q5.title': '5. 손해배상책임 보장(보험·공제 가입이나 준비금 적립)의 대상인가요?',
  'kasl.legal.q5.why':
    '개인정보 보호법 제39조의7에 따라 아래 두 요건을 모두 갖춘 개인정보처리자는 개인정보 유출 등에 대한 손해배상책임을 이행하기 위해 보험·공제에 가입하거나 준비금을 적립해야 합니다. 이 사이트는 매출액과 정보주체 수를 알 수 없어 판정하지 않으니 아래 기준을 보고 직접 판단해 주세요.',
  'kasl.legal.q5.changes':
    '"대상"이면 다음이 달라집니다. "면제 대상"이나 "기준 미만"이면 변경되는 것이 없습니다.',
  'kasl.legal.q5.changes.notice':
    '이 화면의 "현재 답변으로 적용되는 것"에 보험·공제 가입이나 준비금 적립을 안내합니다.',
  'kasl.legal.q5.changes.review':
    '이 화면 아래의 "의무를 이행한 기록": 손해배상책임 보장을 했는지("조치했음"/"아직 하지 않음") 묻고 기록합니다.',
  'kasl.legal.q5.changes.alert':
    '점검 알림: 조치 여부를 기록하지 않았거나 "아직 하지 않음"이면, 또 "조치했음"을 기록한 지 1년이 지나면 대시보드에 알림이 표시됩니다(보험 갱신과 매출액·정보주체 수의 변화를 해마다 확인하도록).',
  'kasl.legal.q5.criteria.title':
    '대상의 기준(개인정보 보호법 시행령 제48조의7 ①, 두 요건을 모두 갖춘 자)',
  'kasl.legal.q5.criteria.revenue':
    '전년도(법인은 직전 사업연도)의 매출액이 10억원 이상. 매출액을 산정하지 않으면 「법인세법」 제4조 ③ 1호의 수익사업에서 생기는 소득으로 봅니다(「개인정보 보호법 시행령」 제31조의2 ① 1호).',
  'kasl.legal.q5.criteria.subjects':
    '전년도 말 기준 직전 3개월간 개인정보가 저장·관리되고 있는 정보주체(소속 임직원 제외)가 하루 평균 1만 명 이상. 회원만이 아니라 폼 제출자 등 개인정보를 저장·관리하는 모든 사람을 셉니다.',
  'kasl.legal.q5.exempt.title':
    '면제(「개인정보 보호법」 제39조의7 ②, 같은 법 시행령 제48조의7 ②·③)',
  'kasl.legal.q5.exempt.public-interest':
    '「공익법인의 설립ㆍ운영에 관한 법률」 제2조에 따른 공익법인',
  'kasl.legal.q5.exempt.nonprofit': '「비영리민간단체 지원법」 제4조에 따라 등록한 단체',
  'kasl.legal.q5.exempt.small-business':
    '소상공인으로서 개인정보의 저장·관리를 맡긴 수탁자가 그 업무에 대해 보험·공제 가입이나 준비금 적립을 한 자(소상공인은 「소상공인기본법」 제2조 ①에 따릅니다)',
  'kasl.legal.q5.exempt.other-law':
    '다른 법률에 따라 이미 보험·공제에 가입하거나 준비금을 적립한 자',
  'kasl.legal.q5.criteria.scale':
    '질문 5는 중소기업기본법의 소기업·중기업이나 업종과 관계없이 위 두 요건으로만 판단합니다.',
  'kasl.legal.q5.criteria.how':
    '아래의 면제에 해당하면 "면제 대상", 면제가 아니고 두 요건을 모두 갖추면 "대상", 면제가 아니고 하나라도 갖추지 않으면 "기준 미만"입니다.',
  'kasl.legal.q5.exempt.only':
    '면제는 위 네 가지뿐입니다. 「개인정보 보호법」 제39조의7 ② 1호는 "비영리법인 및 단체"를 들지만, 같은 법 시행령 제48조의7 ②는 그 가운데 공익법인(2호)과 등록한 비영리민간단체(3호)만 정합니다. 그 밖의 비영리 법인·단체(공익법인이 아닌 사단법인·재단법인, 등록하지 않은 단체 등)는 위 두 요건으로 판단하고, 매출액을 산정하지 않으면 수익사업에서 생기는 소득으로 셉니다.',
  'kasl.legal.q5.amounts.caption':
    '최저가입금액(「개인정보 보호법 시행령」 별표 1의4, 준비금은 같은 금액 이상)',
  'kasl.legal.q5.amounts.subjects': '정보주체 수(하루 평균)',
  'kasl.legal.q5.amounts.revenue-low': '매출액 10억원 이상 50억원 이하',
  'kasl.legal.q5.amounts.revenue-mid': '50억원 초과 800억원 이하',
  'kasl.legal.q5.amounts.revenue-high': '800억원 초과',
  'kasl.legal.q5.amounts.small': '1만 명 이상 10만 명 미만',
  'kasl.legal.q5.amounts.small.low': '5천만원',
  'kasl.legal.q5.amounts.small.mid': '1억원',
  'kasl.legal.q5.amounts.small.high': '2억원',
  'kasl.legal.q5.amounts.medium': '10만 명 이상 100만 명 미만',
  'kasl.legal.q5.amounts.medium.low': '1억원',
  'kasl.legal.q5.amounts.medium.mid': '2억원',
  'kasl.legal.q5.amounts.medium.high': '5억원',
  'kasl.legal.q5.amounts.large': '100만 명 이상',
  'kasl.legal.q5.amounts.large.low': '2억원',
  'kasl.legal.q5.amounts.large.mid': '5억원',
  'kasl.legal.q5.amounts.large.high': '10억원',
  'kasl.legal.damage.required': '대상',
  'kasl.legal.damage.exempt': '면제 대상',
  'kasl.legal.damage.below': '기준 미만',
  'kasl.legal.q6.title': '6. 정보보호 최고책임자를 지정·신고해야 하나요?',
  'kasl.legal.q6.why':
    '정보통신서비스 제공자는 정보보호 최고책임자를 지정하고 과학기술정보통신부장관에게 신고해야 합니다(「정보통신망 이용촉진 및 정보보호 등에 관한 법률」(이하 "정보통신망법") 제45조의3 ①). 정보통신서비스 제공자는 전기통신사업자와, 영리를 목적으로 전기통신사업자의 전기통신역무를 이용해 정보를 제공하거나 정보의 제공을 매개하는 자입니다(정보통신망법 제2조 ① 3호). 부가통신사업 신고(질문 4)를 했으면 영리 목적이 아니어도 해당할 수 있습니다. 이 사이트는 자본금과 기업 규모를 알 수 없어 판정하지 않으니 아래 기준을 보고 직접 판단해 주세요.',
  'kasl.legal.q6.changes': '"지정·신고"이면 다음이 달라집니다.',
  'kasl.legal.q6.changes.notice':
    '이 화면의 "현재 답변으로 적용되는 것"에 신고 기한, 최고책임자의 업무, 정보보호위원회를 안내합니다. "지정만"이면 신고하지 않으면 사업주나 대표자가 정보보호 최고책임자가 된다는 것만 안내합니다.',
  'kasl.legal.q6.changes.review':
    '이 화면 아래의 "의무를 이행한 기록": 정보보호 최고책임자를 지정·신고했는지("지정·신고했음"/"아직 하지 않음") 묻고 기록합니다.',
  'kasl.legal.q6.changes.alert':
    '점검 알림: 지정·신고 여부를 기록하지 않았거나 "아직 하지 않음"이면 대시보드에 알림이 표시됩니다.',
  'kasl.legal.q6.criteria.title': '신고 면제와 누가 담당하는지(정보통신망법 시행령 제36조의7)',
  'kasl.legal.q6.criteria.how.none':
    '질문 4가 "아니요"이고, 영리를 목적으로 인터넷에서 정보를 제공하지도 않으면 "정보통신서비스 제공자 아님"입니다.',
  'kasl.legal.q6.criteria.how.designate':
    '정보통신서비스 제공자이고 자본금이 1억원 이하이거나 소기업이면 "지정만(신고 면제)"입니다.',
  'kasl.legal.q6.criteria.how.report':
    '그 밖에는 "지정·신고"입니다. 중기업도 개인정보를 처리하면 "지정·신고"입니다.',
  'kasl.legal.q6.criteria.exempt':
    '신고 면제: 자본금(법인이 아니면 영업용 자산의 평가액)이 1억원 이하인 자, 「중소기업기본법」의 소기업, 그리고 전기통신사업자·정보보호 관리체계 인증 의무 대상·개인정보 처리방침을 공개해야 하는 개인정보처리자(개인정보 보호법 제30조 ②)·통신판매업 신고 대상 가운데 어느 것에도 해당하지 않는 중기업. 개인정보 처리방침을 공개해야 하는 중기업은 신고 면제가 아닙니다(아래 "중기업과 개인정보 처리방침"의 원문). 소기업·중기업인지는 아래 "소기업·중기업인지 판단하는 방법"을 펼쳐 봅니다.',
  'kasl.legal.q6.criteria.deemed':
    '신고 면제 대상이 신고하지 않으면 사업주나 대표자를 정보보호 최고책임자로 지정한 것으로 봅니다.',
  'kasl.legal.q6.criteria.who':
    '누가 맡나요: 신고 면제 대상은 사업주나 대표자, 그 밖에는 사업주·대표자, 이사, 업무집행자·업무집행사원, 집행임원 같은 임원이 담당합니다. 신고 면제가 아닌 중기업은 정보보호 업무를 총괄하는 부서의 장도 담당할 수 있습니다.',
  'kasl.legal.q6.criteria.large':
    '직전 사업연도 말 자산총액이 5조원 이상인 자 등 큰 사업자의 정보보호 최고책임자는 상근하고 다른 업무를 겸할 수 없으며 추가 자격을 갖춰야 합니다(정보통신망법 제45조의3 ③, 같은 법 시행령 제36조의7 ⑤·⑥).',
  'kasl.legal.q6.criteria.deadline':
    '신고 기한: 신고 의무가 생긴 날부터 6개월 안에 지정신고서를 제출합니다(정보통신망법 시행령 제36조의8).',
  'kasl.legal.q6.criteria.qualification':
    '자격: 지정·신고하는 정보보호 최고책임자는 정보보호·정보기술 분야의 학위와 경력, 정보보호 관리체계 인증심사원 자격 등 정보통신망법 시행령 제36조의7 ④의 자격 가운데 하나를 갖춰야 합니다.',
  'kasl.legal.q6.duties.title': '정보보호 최고책임자의 업무(정보통신망법 제45조의3 ④)',
  'kasl.legal.q6.duties.plan': '정보보호 계획의 수립·시행과 개선',
  'kasl.legal.q6.duties.audit': '정보보호 실태와 관행의 정기적인 감사와 개선',
  'kasl.legal.q6.duties.risk': '정보보호 위험의 식별·평가와 대책 마련',
  'kasl.legal.q6.duties.training': '정보보호 교육과 모의 훈련 계획의 수립·시행',
  'kasl.legal.q6.duties.resources': '정보보호에 필요한 인력 관리와 예산 편성',
  'kasl.legal.q6.duties.board': '정보보호 현황과 주요 사항의 이사회 보고',
  'kasl.legal.q6.duties.review':
    '정보통신시스템·서비스를 도입·개시·변경할 때의 보안성 검토(정보통신망법 시행령 제36조의7 ⑦)',
  'kasl.legal.q6.duties.vendors':
    '정보통신시스템의 구축·운영을 맡은 업체와 클라우드 서비스 제공자의 정기적인 보안수준 점검과 감독(정보통신망법 시행령 제36조의7 ⑦)',
  'kasl.legal.q6.duties.optional':
    '개인정보 보호책임자의 업무 등은 겸할 수 있습니다(정보통신망법 제45조의3 ④ 2호). 다만 큰 사업자의 최고책임자는 위 업무 밖의 다른 업무를 겸할 수 없습니다.',
  'kasl.legal.q6.committee.title': '정보보호위원회(정보통신망법 제45조의4)',
  'kasl.legal.q6.committee.body':
    '신고 면제가 아닌 정보통신서비스 제공자(정보통신망법 시행령 제36조의7 ① 2호~4호)는 정보보호에 관한 사항을 심의하는 정보보호위원회를 설치·운영해야 합니다(같은 시행령 제36조의10). 위원장은 정보보호 최고책임자이고, 위원은 정보보호·개인정보 처리·전산·준법·재무·인사 업무 부서의 장(부서가 없으면 담당자)과 최고책임자가 지정하는 사람입니다. 매년 1회 이상 회의를 열어 정보보호 인력·예산과 최고책임자의 업무(계획, 감사, 위험, 교육)를 심의하고, 결과를 최고경영자에게 보고합니다(중대한 사항은 이사회에도, 같은 시행령 제36조의11). 이 의무를 어겼을 때의 과태료 조항은 없습니다.',
  'kasl.legal.q6.policy.title': '중기업과 개인정보 처리방침(원문)',
  'kasl.legal.q6.policy.lead':
    '신고 면제인 중기업의 조건 가운데 하나는 "개인정보 처리방침을 공개해야 하는 개인정보처리자"가 아닐 것입니다. 이 조건이 누구를 가리키는지 원문을 함께 봅니다.',
  'kasl.legal.q6.policy.decree': '정보통신망법 시행령 제36조의7 ① 1호 다목',
  'kasl.legal.q6.policy.decree.text':
    '「중소기업기본법」 제2조제2항에 따른 중기업으로서 다음의 어느 하나에 해당하지 않는 자',
  'kasl.legal.q6.policy.decree.item1': '1) 「전기통신사업법」에 따른 전기통신사업자',
  'kasl.legal.q6.policy.decree.item2':
    '2) 법 제47조제2항에 따라 정보보호 관리체계 인증을 받아야 하는 자',
  'kasl.legal.q6.policy.decree.item3':
    '3) 「개인정보 보호법」 제30조제2항에 따라 개인정보 처리방침을 공개해야 하는 개인정보처리자',
  'kasl.legal.q6.policy.decree.item4':
    '4) 「전자상거래 등에서의 소비자보호에 관한 법률」 제12조에 따라 신고를 해야 하는 통신판매업자',
  'kasl.legal.q6.policy.act30': '개인정보 보호법 제30조(개인정보 처리방침의 수립 및 공개)',
  'kasl.legal.q6.policy.act30.para1':
    '① 개인정보처리자는 다음 각 호의 사항이 포함된 개인정보의 처리 방침(이하 "개인정보 처리방침"이라 한다)을 정하여야 한다. 이 경우 공공기관은 제32조에 따라 등록대상이 되는 개인정보파일에 대하여 개인정보 처리방침을 정한다. (각 호 생략)',
  'kasl.legal.q6.policy.act30.para2':
    '② 개인정보처리자가 개인정보 처리방침을 수립하거나 변경하는 경우에는 정보주체가 쉽게 확인할 수 있도록 대통령령으로 정하는 방법에 따라 공개하여야 한다.',
  'kasl.legal.q6.policy.act2': '개인정보 보호법 제2조 5호',
  'kasl.legal.q6.policy.act2.text':
    '"개인정보처리자"란 업무를 목적으로 개인정보파일을 운용하기 위하여 스스로 또는 다른 사람을 통하여 개인정보를 처리하는 공공기관, 법인, 단체 및 개인 등을 말한다.',
  'kasl.legal.q6.policy.reading':
    '「개인정보 보호법」 제30조 ①·②는 처리방침을 정하고 공개할 의무를 개인정보처리자에게 두고, 민간에는 규모나 업종에 따른 예외를 두지 않습니다. 그래서 개인정보처리자(같은 법 제2조 5호)인 중기업은 정보통신망법 시행령 제36조의7 ① 1호 다목 3)에 해당해 신고 면제가 아닙니다. 이 사이트의 회원 가입이나 문의 폼 등으로 받은 개인정보를 업무에 이용하는지 직접 확인해 판단해 주세요.',
  'kasl.legal.q6.sme.summary':
    '소기업·중기업인지 판단하는 방법(중소기업기본법 제2조, 같은 법 시행령)',
  'kasl.legal.q6.sme.lead':
    '정보통신망법 시행령 제36조의7 ①의 소기업·중기업은 「중소기업기본법」 제2조 ②에 따른 것입니다. 먼저 같은 조 ①의 중소기업이어야 하고, 중소기업을 주된 업종의 평균매출액등으로 소기업과 중기업으로 나눕니다. 이 사이트는 매출액과 자산총액을 알 수 없어 판정하지 않으니 아래 원문의 기준으로 직접 판단해 주세요.',
  'kasl.legal.q6.sme.range.title': '중소기업인지(「중소기업기본법」 제2조 ①, 같은 법 시행령 제3조)',
  'kasl.legal.q6.sme.range.profit':
    '영리를 목적으로 사업을 하는 기업으로서 규모와 독립성의 요건을 모두 갖춰야 합니다(「중소기업기본법」 제2조 ① 1호).',
  'kasl.legal.q6.sme.range.size':
    '규모: 주된 업종의 평균매출액등이 아래 표의 "중소기업" 기준 이하이고, 자산총액이 5천억원 미만이어야 합니다(「중소기업기본법 시행령」 제3조 ① 1호, 별표 1).',
  'kasl.legal.q6.sme.range.independence':
    '독립성: 자산총액이 5천억원 이상인 법인(비영리법인 등은 제외하고 셉니다)이 주식등의 100분의 30 이상을 직접·간접으로 소유한 최다출자자인 기업은 중소기업이 아닙니다. 관계기업(외부감사 대상 기업이 다른 국내기업을 지배해 지배·종속 관계에 있는 기업의 집단)에 속하면 지배기업과 종속기업의 평균매출액등을 별표 2대로 합산해도 기준에 맞아야 합니다(「중소기업기본법 시행령」 제2조 3호, 제3조 ① 2호, 제3조의2, 제7조의4).',
  'kasl.legal.q6.sme.range.group':
    '「독점규제 및 공정거래에 관한 법률」의 공시대상기업집단에 속하는 회사는 중소기업이 아닙니다(「중소기업기본법」 제2조 ① 단서).',
  'kasl.legal.q6.sme.range.grace':
    '규모가 커져 중소기업이 아니게 되어도 그 다음 연도부터 5년간은 중소기업으로 봅니다. 중소기업이 아닌 기업과 합병한 경우 등은 그렇지 않습니다(「중소기업기본법」 제2조 ③, 같은 법 시행령 제9조).',
  'kasl.legal.q6.sme.range.period':
    '중소기업인지의 판단은 직전 사업연도 말일에서 3개월이 지난 날부터 1년간 적용합니다(「중소기업기본법 시행령」 제3조의3 ①). 해마다 결산 뒤에 다시 확인해 주세요.',
  'kasl.legal.q6.sme.split.title':
    '소기업과 중기업(「중소기업기본법」 제2조 ②, 같은 법 시행령 제8조)',
  'kasl.legal.q6.sme.split.small':
    '소기업: 중소기업 가운데 주된 업종의 평균매출액등이 아래 표의 "소기업" 기준 이하인 기업(「중소기업기본법 시행령」 제8조 ①, 별표 3).',
  'kasl.legal.q6.sme.split.medium':
    '중기업: 중소기업 가운데 소기업이 아닌 기업(「중소기업기본법 시행령」 제8조 ②).',
  'kasl.legal.q6.sme.split.neither':
    '중소기업이 아니면 소기업도 중기업도 아닙니다. 그때 신고 면제는 자본금 1억원 이하(정보통신망법 시행령 제36조의7 ① 1호 가목)인 경우뿐입니다.',
  'kasl.legal.q6.sme.calc.title':
    '평균매출액등과 자산총액을 셈하는 법(「중소기업기본법 시행령」 제4조, 제7조, 제7조의2)',
  'kasl.legal.q6.sme.calc.revenue':
    '매출액: 회계관행에 따라 작성한 손익계산서의 매출액입니다. 업종의 특성상 매출액에 준하는 영업수익 등을 사용하면 그것입니다(「중소기업기본법 시행령」 제7조 ①).',
  'kasl.legal.q6.sme.calc.average':
    '평균매출액등: 직전 3개 사업연도의 총 사업기간이 36개월이면 3년간의 총 매출액을 3으로 나눕니다. 사업기간이 12개월 이상 36개월 미만이면 사업기간이 12개월인 사업연도들의 평균이고, 직전 또는 해당 사업연도에 창업·합병·분할했으면 연간매출액으로 환산합니다(「중소기업기본법 시행령」 제7조 ②).',
  'kasl.legal.q6.sme.calc.industry':
    '주된 업종: 둘 이상의 업종을 하면 평균매출액등의 비중이 가장 큰 업종입니다(「중소기업기본법 시행령」 제4조 ①). 업종의 분류는 「통계법」 제22조에 따라 고시된 한국표준산업분류를 따릅니다(같은 시행령 별표 1·3 비고 1).',
  'kasl.legal.q6.sme.calc.assets':
    '자산총액: 직전 사업연도 말일 현재 재무상태표의 자산총계입니다. 해당 사업연도에 창업·합병·분할했으면 그날 현재의 자산총액입니다(「중소기업기본법 시행령」 제7조의2).',
  'kasl.legal.q6.sme.table.caption':
    '주된 업종별 평균매출액등 기준(「중소기업기본법 시행령」 별표 1·별표 3)',
  'kasl.legal.q6.sme.table.industry': '주된 업종(분류기호)',
  'kasl.legal.q6.sme.table.sme': '중소기업(별표 1, 이하)',
  'kasl.legal.q6.sme.table.small': '소기업(별표 3, 이하)',
  'kasl.legal.q6.sme.table.except': '{code}({except} 제외)',
  'kasl.legal.q6.sme.table.note':
    '별표 1 비고 2: 자동차용 신품 의자 제조업(C30393), 철도 차량용 의자 제조업(C31202 중), 항공기용 의자 제조업(C31322 중)의 중소기업 기준은 1,500억원 이하입니다. 별표 3 비고 2: 철도 차량용 의자 제조업과 항공기용 의자 제조업의 소기업 기준은 120억원 이하입니다.',
  'kasl.legal.q6.sme.check.title': '어디서 확인하나요',
  'kasl.legal.q6.sme.check.body':
    '중소기업 해당 여부를 확인하는 방법과 판단의 세부 사항은 중소벤처기업부장관이 고시로 정할 수 있습니다(「중소기업기본법 시행령」 제3조의3 ④, 제10조 ①). 결산서(손익계산서, 재무상태표)의 숫자로 판단이 서지 않으면 소관 부처인 중소벤처기업부에 문의해 주세요.',
  'kasl.legal.q6.sme.nonprofit.title': '비영리 법인·단체는?',
  'kasl.legal.q6.sme.nonprofit.scope':
    '「중소기업기본법」 제2조 ① 1호는 "영리를 목적으로 사업을 하는 기업"을 정합니다. 그 밖에 중소기업이 될 수 있는 것은 영리를 주된 목적으로 하지 않는 사회적기업, 「협동조합 기본법」의 협동조합·사회적협동조합 등, 소비자생활협동조합, 중소기업협동조합 가운데 규모 기준(같은 법 시행령 제3조 ① 1호)을 갖추고 자산총액 5천억원 이상 법인이 100분의 30 이상을 소유한 최다출자자가 아닌 것입니다(「중소기업기본법」 제2조 ① 2호~5호, 같은 법 시행령 제3조 ②~⑤).',
  'kasl.legal.q6.sme.nonprofit.amended':
    '2027년 3월 30일부터는 마을기업, 자활기업, 「의료법」에 따른 의료법인 가운데 대통령령으로 정하는 자도 더해집니다(「중소기업기본법」 제2조 ① 6호~8호, 2026. 9. 29. 개정). 이 안내를 작성할 때 확인한 「중소기업기본법 시행령」(2026. 1. 2. 시행)에는 그 기준이 아직 없습니다.',
  'kasl.legal.q6.sme.nonprofit.gap':
    '그 밖의 비영리 법인·단체(사단법인, 재단법인, 비영리민간단체 등)에 정보통신망법 시행령 제36조의7 ① 1호의 자본금, 소기업, 중기업 기준을 어떻게 적용하는지는 법령에 정함이 없습니다. 「중소기업기본법 시행령」 별표 1과 별표 3의 업종에도 "협회 및 단체"는 들어 있지 않습니다(수리 및 기타 개인 서비스업에서도 빠져 있습니다). 이 빈틈은 사이트가 대신 정하지 않습니다. 정보통신서비스 제공자에 해당하면(위 "왜 묻나요?") 원문을 보고 "지정·신고"와 "지정만" 가운데 선택해 사이트 개발자에게 알리고, 선택한 이유를 내부 기록으로 남겨 주세요.',
  'kasl.legal.q6.sme.industry.pulp': '펄프, 종이 및 종이제품 제조업',
  'kasl.legal.q6.sme.industry.primary-metal': '1차 금속 제조업',
  'kasl.legal.q6.sme.industry.electrical': '전기장비 제조업',
  'kasl.legal.q6.sme.industry.apparel': '의복, 의복 액세서리 및 모피제품 제조업',
  'kasl.legal.q6.sme.industry.leather': '가죽, 가방 및 신발 제조업',
  'kasl.legal.q6.sme.industry.furniture': '가구 제조업',
  'kasl.legal.q6.sme.industry.food': '식료품 제조업',
  'kasl.legal.q6.sme.industry.chemical': '화학물질 및 화학제품 제조업(의약품 제조업은 제외한다)',
  'kasl.legal.q6.sme.industry.rubber': '고무 및 플라스틱제품 제조업',
  'kasl.legal.q6.sme.industry.fabricated-metal':
    '금속가공제품 제조업(기계 및 가구 제조업은 제외한다)',
  'kasl.legal.q6.sme.industry.machinery': '기타 기계 및 장비 제조업',
  'kasl.legal.q6.sme.industry.motor-vehicle': '자동차 및 트레일러 제조업',
  'kasl.legal.q6.sme.industry.other-transport': '기타 운송장비 제조업',
  'kasl.legal.q6.sme.industry.construction': '건설업',
  'kasl.legal.q6.sme.industry.wholesale-retail': '도매 및 소매업',
  'kasl.legal.q6.sme.industry.agriculture': '농업, 임업 및 어업',
  'kasl.legal.q6.sme.industry.mining': '광업',
  'kasl.legal.q6.sme.industry.tobacco': '담배 제조업',
  'kasl.legal.q6.sme.industry.textile': '섬유제품 제조업(의복 제조업은 제외한다)',
  'kasl.legal.q6.sme.industry.wood': '목재 및 나무제품 제조업(가구 제조업은 제외한다)',
  'kasl.legal.q6.sme.industry.coke': '코크스, 연탄 및 석유정제품 제조업',
  'kasl.legal.q6.sme.industry.electronics': '전자부품, 컴퓨터, 영상, 음향 및 통신장비 제조업',
  'kasl.legal.q6.sme.industry.other-manufacturing': '기타 제품 제조업',
  'kasl.legal.q6.sme.industry.utilities': '전기, 가스, 증기 및 공기조절 공급업',
  'kasl.legal.q6.sme.industry.water-supply': '수도업',
  'kasl.legal.q6.sme.industry.transport': '운수 및 창고업',
  'kasl.legal.q6.sme.industry.information': '정보통신업',
  'kasl.legal.q6.sme.industry.beverage': '음료 제조업',
  'kasl.legal.q6.sme.industry.printing': '인쇄 및 기록매체 복제업',
  'kasl.legal.q6.sme.industry.pharmaceutical': '의료용 물질 및 의약품 제조업',
  'kasl.legal.q6.sme.industry.non-metallic': '비금속 광물제품 제조업',
  'kasl.legal.q6.sme.industry.precision': '의료, 정밀, 광학기기 및 시계 제조업',
  'kasl.legal.q6.sme.industry.sewage': '수도, 하수 및 폐기물 처리, 원료 재생업(수도업은 제외한다)',
  'kasl.legal.q6.sme.industry.business-support':
    '사업시설 관리, 사업 지원 및 임대 서비스업(임대업은 제외한다)',
  'kasl.legal.q6.sme.industry.repair-machinery': '산업용 기계 및 장비 수리업',
  'kasl.legal.q6.sme.industry.professional': '전문, 과학 및 기술 서비스업',
  'kasl.legal.q6.sme.industry.health-welfare': '보건업 및 사회복지 서비스업',
  'kasl.legal.q6.sme.industry.arts': '예술, 스포츠 및 여가관련 서비스업',
  'kasl.legal.q6.sme.industry.personal-service':
    '수리 및 기타 개인 서비스업(협회 및 단체는 제외한다)',
  'kasl.legal.q6.sme.industry.accommodation': '숙박 및 음식점업',
  'kasl.legal.q6.sme.industry.finance': '금융 및 보험업',
  'kasl.legal.q6.sme.industry.real-estate': '부동산업',
  'kasl.legal.q6.sme.industry.rental': '임대업(부동산 임대업은 제외한다)',
  'kasl.legal.q6.sme.industry.education': '교육 서비스업',
  'kasl.legal.q6.sme.amount.15': '15억원',
  'kasl.legal.q6.sme.amount.30': '30억원',
  'kasl.legal.q6.sme.amount.40': '40억원',
  'kasl.legal.q6.sme.amount.50': '50억원',
  'kasl.legal.q6.sme.amount.60': '60억원',
  'kasl.legal.q6.sme.amount.80': '80억원',
  'kasl.legal.q6.sme.amount.100': '100억원',
  'kasl.legal.q6.sme.amount.120': '120억원',
  'kasl.legal.q6.sme.amount.140': '140억원',
  'kasl.legal.q6.sme.amount.400': '400억원',
  'kasl.legal.q6.sme.amount.600': '600억원',
  'kasl.legal.q6.sme.amount.800': '800억원',
  'kasl.legal.q6.sme.amount.1000': '1,000억원',
  'kasl.legal.q6.sme.amount.1200': '1,200억원',
  'kasl.legal.q6.sme.amount.1500': '1,500억원',
  'kasl.legal.q6.sme.amount.1800': '1,800억원',
  'kasl.legal.ciso.report': '지정·신고',
  'kasl.legal.ciso.designate': '지정만(신고 면제)',
  'kasl.legal.ciso.not-provider': '정보통신서비스 제공자 아님',
  'kasl.legal.answer.yes': '예',
  'kasl.legal.answer.no': '아니요',
  'kasl.legal.applied.title': '현재 답변으로 적용되는 것',
  'kasl.legal.applied.commercial':
    '침해사고 신고(정보통신망법 제48조의3, 24시간 안에)와 임시조치(제44조의2)를 이 사이트 운영 주체의 법적 의무로 표시합니다.',
  'kasl.legal.applied.noncommercial':
    '침해사고 신고와 임시조치는 이 사이트의 운영 주체에게 법적 의무가 아닐 수 있지만, 피해를 방지하기 위해 같은 절차를 따릅니다.',
  'kasl.legal.applied.childProtection':
    '신고 처리 화면에서 아동·청소년 성착취물 신고를 열면, 「아동·청소년의 성보호에 관한 법률」 제34조 ②에 따라 수사기관에도 신고해야 한다는 안내가 표시됩니다.',
  'kasl.legal.applied.sensitive':
    '회원으로 가입하는 사람에게 민감정보 처리에 대한 별도 동의를 받습니다. 회원이 이 동의를 철회하려면 탈퇴해야 합니다. 개인정보가 유출되면 1명이어도 개인정보보호위원회나 한국인터넷진흥원에 신고해야 합니다.',
  'kasl.legal.applied.notSensitive':
    '개인정보 유출은 1천명 이상이 유출되었거나 외부의 불법 접근으로 유출되었을 때 개인정보보호위원회나 한국인터넷진흥원에 신고해야 합니다. 민감정보나 고유식별정보가 유출되었으면 1명이어도 신고해야 합니다.',
  // 신고할 곳: 주소는 official-sites.ts에 있다
  'kasl.legal.place.link': '과학기술정보통신부 전자민원센터(emsit.go.kr)',
  'kasl.legal.place.ciso':
    '신고는 과학기술정보통신부 전자민원센터에 로그인해 "정보보호 최고책임자 지정 신고"에서 합니다. 관할 지역 전파관리소에 우편·팩스·방문으로 신고할 수도 있습니다.',
  'kasl.legal.place.telecom':
    '신고는 과학기술정보통신부 전자민원센터의 "부가통신사업 신고"에서 합니다. 관할 지역 전파관리소에 우편이나 방문으로 신고할 수도 있습니다.',
  'kasl.legal.applied.telecomReport':
    '자본금이 1억원을 넘는데 아직 부가통신사업을 신고하지 않았으면 신고해야 합니다(전기통신사업법 제22조 ①).',
  'kasl.legal.applied.telecom':
    '처리방침 초안에 방문자 접속 기록을 통신비밀보호법에 따라 3개월(93일) 보관한다고 기재합니다. 판단하기 어려운 불법촬영물 신고는 방송미디어통신심의위원회에 심의를 요청할 수 있습니다.',
  'kasl.legal.applied.noTelecom':
    '처리방침 초안에 방문자 접속 기록을 보안 사고의 원인 확인과 부정 이용 대응에 필요한 기간 동안 보관한다고, 사이트를 만들 때 정한 날수와 함께 기재합니다. 불법촬영물 신고는 심의를 요청하지 않고 관리자가 직접 확인해 처리합니다.',
  'kasl.legal.applied.damageGuarantee':
    '개인정보 유출 등에 대한 손해배상책임을 이행하기 위해 보험·공제에 가입하거나 준비금을 적립해야 합니다(개인정보 보호법 제39조의7). 이 화면의 "의무를 이행한 기록"에 조치 여부를 기록하고, 해마다 다시 확인합니다.',
  'kasl.legal.applied.noDamageGuarantee':
    '손해배상책임 보장(보험·공제 가입이나 준비금 적립)의 대상이 아니라고 답했습니다. 매출액이나 정보주체 수가 늘면 다시 확인해 주세요.',
  'kasl.legal.applied.ciso':
    '정보보호 최고책임자를 지정하고, 신고 의무가 생긴 날부터 6개월 안에 과학기술정보통신부장관에게 신고해야 합니다(정보통신망법 제45조의3, 시행령 제36조의8). 최고책임자는 위 질문 6의 업무(이사회 보고 포함)를 총괄하고, 정보보호위원회를 설치해 매년 1회 이상 엽니다(정보통신망법 제45조의4, 같은 법 시행령 제36조의10·제36조의11). 이 화면의 "의무를 이행한 기록"에 지정·신고 여부를 기록합니다.',
  'kasl.legal.applied.cisoDesignate':
    '정보보호 최고책임자를 지정해야 하지만 신고는 하지 않아도 됩니다. 신고하지 않으면 사업주나 대표자를 정보보호 최고책임자로 지정한 것으로 봅니다(정보통신망법 시행령 제36조의7 ③).',
  'kasl.legal.applied.preventive':
    '사전조치의무사업자라 불법촬영물등 신고의 기록을 적어도 3년 동안 보관하고(그 밖의 신고 기록은 정한 기간대로 보관합니다), 댓글 작성 화면의 불법촬영물 사전 안내를 활성화해 두며, 정식 신고의 처리 기간은 한 차례만 연장합니다. 신고된 글의 검색 제한과 영상 걸러내기, 유통방지 계획은 운영 주체가 따로 갖춥니다(「불법촬영물등 유통방지를 위한 기술적·관리적 조치 기준」 제3조·제6조·제7조).',
  'kasl.legal.applied.noPreventive':
    '사전조치의무사업자의 의무(불법촬영물등 신고 기록의 3년 보관 등)를 앱이 확인하지 않습니다. 매출이나 이용자가 늘면 다시 확인해 주세요.',
  'kasl.legal.applied.noCiso':
    '정보통신서비스 제공자가 아니라고 답해 정보보호 최고책임자의 지정·신고를 안내하지 않습니다.',
  'kasl.legal.duty.damageGuarantee': '손해배상책임 보장(보험·공제 가입이나 준비금 적립)을 했나요?',
  'kasl.legal.duty.damageGuarantee.help':
    '전년도 매출액이 10억원 이상이고 직전 3개월간 하루 평균 1만 명 이상의 개인정보를 저장·관리하면 보험·공제에 가입하거나 준비금을 적립합니다.',
  'kasl.legal.duty.damageGuarantee.help.more':
    '운영 주체의 법적 성격에서 손해배상책임 보장의 대상인 경우에 답변이 필요합니다. 최저가입금액은 「개인정보 보호법 시행령」 별표 1의4가 정합니다. 보험이 끝나거나 규모가 변경될 수 있으므로 "조치했음"을 기록한 지 1년이 지나면 점검 알림이 표시되고, 그때 다시 확인해 기록합니다.',
  'kasl.legal.duty.damageGuarantee.help.basis.article': '제39조의7 ①',
  'kasl.legal.duty.damageGuarantee.help.basis.summary':
    '매출액·개인정보 보유 규모 등이 대통령령으로 정하는 기준(같은 법 시행령 제48조의7: 전년도 매출액등 10억원 이상, 직전 3개월간 일일평균 1만명 이상)에 해당하면 손해배상책임 이행을 위해 보험·공제에 가입하거나 준비금을 적립하는 등 필요한 조치를 해야 합니다.',
  'kasl.legal.duty.damageGuarantee.DONE': '조치했음',
  'kasl.legal.duty.damageGuarantee.DONE.help':
    '보험·공제에 가입했거나 준비금을 적립했고 최저가입금액 이상입니다.',
  'kasl.legal.duty.damageGuarantee.NOT_YET': '아직 하지 않음',
  'kasl.legal.duty.damageGuarantee.NOT_YET.help':
    '조치할 때까지 점검 알림이 표시됩니다. 대상이 아니라고 판단했으면 이것을 선택하고 아래 안내를 따릅니다.',
  'kasl.legal.duty.damageGuarantee.required': '손해배상책임 보장을 했는지 선택해 주세요.',
  'kasl.legal.duty.ciso': '정보보호 최고책임자를 지정하고 신고했나요?',
  'kasl.legal.duty.ciso.help':
    '정보통신서비스 제공자는 정보보호 최고책임자를 지정하고, 신고 의무가 생긴 날부터 6개월 안에 과학기술정보통신부장관에게 신고합니다.',
  'kasl.legal.duty.ciso.help.more':
    '운영 주체의 법적 성격에서 지정·신고 대상인 경우에 답변이 필요합니다. 신고 기한은 「정보통신망 이용촉진 및 정보보호 등에 관한 법률 시행령」 제36조의8이 정합니다. 기록하지 않았거나 "아직 하지 않음"이면 점검 알림이 표시됩니다. 지정·신고하지 않으면 3천만원 이하의 과태료 대상입니다(같은 법 제76조 ② 제6호의2).',
  'kasl.legal.duty.ciso.help.basis.article': '제45조의3 ①',
  'kasl.legal.duty.ciso.help.basis.summary':
    '정보통신서비스 제공자는 대통령령으로 정하는 기준에 해당하는 임원을 정보보호 최고책임자로 지정하고 과학기술정보통신부장관에게 신고해야 합니다. 자산총액·매출액 등이 기준에 해당하면 신고하지 않을 수 있습니다.',
  'kasl.legal.duty.ciso.DONE': '지정·신고했음',
  'kasl.legal.duty.ciso.DONE.help': '정보보호 최고책임자를 지정하고 신고를 마쳤습니다.',
  'kasl.legal.duty.ciso.NOT_YET': '아직 하지 않음',
  'kasl.legal.duty.ciso.NOT_YET.help':
    '지정·신고할 때까지 점검 알림이 표시됩니다. 대상이 아니라고 판단했으면 이것을 선택하고 아래 안내를 따릅니다.',
  'kasl.legal.duty.ciso.required': '정보보호 최고책임자를 지정·신고했는지 선택해 주세요.',
  'kasl.legal.duty.notTarget.title': '대상이 아니라고 판단했다면',
  'kasl.legal.duty.notTarget.after':
    '다시 배포되면 이 질문은 더 묻지 않고 점검 알림도 사라집니다. 그때까지는 "아직 하지 않음"으로 기록합니다.',
  'kasl.legal.duty.damageGuarantee.notTarget.check':
    '이 화면의 질문 5에서 두 요건(전년도 매출액 10억원 이상, 직전 3개월 하루 평균 1만 명 이상)을 다시 확인합니다.',
  'kasl.legal.duty.damageGuarantee.notTarget.record':
    '대상이 아니라고 본 근거(전년도 매출액, 하루 평균 정보주체 수)를 내부 문서로 남겨 둡니다.',
  'kasl.legal.duty.damageGuarantee.notTarget.request':
    '질문의 답변은 시스템 설정에서 정하므로 관리자 화면에서 변경할 수 없습니다. 사이트 개발자에게 질문 5의 답변을 "면제 대상"이나 "기준 미만"으로 변경해 다시 배포해 달라고 요청합니다.',
  'kasl.legal.duty.ciso.notTarget.check':
    '이 화면의 질문 6에서 정보통신서비스 제공자인지와 신고 면제 기준을 다시 확인합니다.',
  'kasl.legal.duty.ciso.notTarget.record':
    '대상이 아니라고 본 근거(영리 목적인지, 자본금, 기업 규모)를 내부 문서로 남겨 둡니다.',
  'kasl.legal.duty.ciso.notTarget.request':
    '질문의 답변은 시스템 설정에서 정하므로 관리자 화면에서 변경할 수 없습니다. 사이트 개발자에게 질문 6의 답변을 "지정만(신고 면제)"이나 "정보통신서비스 제공자 아님"으로 변경해 다시 배포해 달라고 요청합니다.',
  'kasl.legal.scale.title': '규모가 커지면 더 생기는 의무',
  'kasl.legal.scale.lead':
    '아래 기준에 해당하면 직접 해야 하는 일입니다. 개인정보 이용·제공 내역 통지를 제외한 나머지는 이 사이트에 기록하는 화면이 없으니, 해당하게 된 날과 한 일을 내부 문서로 남깁니다. 한 해에 한 번은 여기서 다시 확인해 주세요.',
  'kasl.legal.scale.dpo.title': '개인정보 보호책임자의 지정 절차와 신고',
  'kasl.legal.scale.dpo.body':
    '연간 매출액등이 1,800억 원을 넘으면서 민감정보·고유식별정보 5만 명 이상이나 개인정보 100만 명 이상을 처리하는 곳, 재학생 2만 명 이상의 대학, 상급종합병원이 대상입니다. 보호책임자를 지정·변경·해제하면 6개월 안에 개인정보보호위원회에 신고합니다. 신고는 개인정보 포털의 "CPO 신고"(CPO는 개인정보 보호책임자입니다)에서 합니다.',
  'kasl.legal.scale.dpo.place.link': '개인정보 포털(privacy.go.kr)',
  'kasl.legal.scale.dpo.body.more':
    '각급 학교와 의료기관은 매출액 기준의 대상에서 제외되고, 대학의 재학생 수는 대학원생을 포함한 전년도 말 기준입니다. 법인이면 보호책임자를 지정·변경·해제할 때 이사회의 의결을 거칩니다. 보호책임자는 개인정보보호·정보보호·정보기술 경력을 합해 4년 이상이고 그중 개인정보보호 경력이 2년 이상인 사람으로 지정합니다. 신고 기한은 사유가 생긴 날부터 6개월이며, 이사회를 소집하기 어려운 등 부득이한 사유가 있으면 요청해 1년 범위에서 연장받을 수 있습니다. 대상·자격·기한은 개인정보 보호법 시행령 제32조 ③·④와 별표 1이 정합니다.',
  'kasl.legal.scale.dpo.body.basis.article': '제31조 ③',
  'kasl.legal.scale.dpo.body.basis.summary':
    '매출액, 개인정보의 보유 규모 등이 대통령령으로 정하는 기준에 해당하는 개인정보처리자는 보호책임자를 지정·변경·해제할 때 이사회(법인인 경우)의 의결을 거치고, 그 사항을 개인정보보호위원회에 신고해야 합니다.',
  'kasl.legal.scale.transfer.title': '개인정보 전송 요구',
  'kasl.legal.scale.transfer.body':
    '평균매출액등이 1,800억 원을 넘으면서 민감정보·고유식별정보 5만 명 이상이나 개인정보 100만 명 이상을 처리하는 곳(2027년 2월 20일부터)과 보건의료·통신·에너지 분야의 정해진 곳은 정보주체의 전송 요구에 따라야 합니다. 2027년 12월 30일부터는 재학생 2만 명 이상의 대학과, 구인·구직 정보를 인터넷으로 제공하는 곳 가운데 개인정보보호위원회가 고시하는 곳도 대상입니다.',
  'kasl.legal.scale.transfer.body.more':
    '처리하는 정보주체의 수는 전년도 말 기준 직전 3개월간의 하루 평균으로 셉니다. 각급 학교와 의료기관은 매출액 기준의 대상에서 제외됩니다. 대학의 재학생 수는 대학원생을 포함한 전년도 4월 1일 기준입니다. 정보주체는 자기 개인정보를 본인에게 보내 달라고 하거나 다른 곳으로 보내 달라고 요구할 수 있습니다. 이 사이트에는 이 기능이 없으므로, 대상이 되면 사이트 개발자에게 알려 기능을 따로 만들어야 합니다. 대상은 개인정보 보호법 시행령 제42조의2가 정합니다.',
  'kasl.legal.scale.transfer.body.basis.article': '제35조의2 ①',
  'kasl.legal.scale.transfer.body.basis.summary':
    '정보주체는 개인정보 처리 능력 등이 대통령령으로 정하는 기준에 해당하는 개인정보처리자에게 동의나 계약 등에 따라 처리되는 자기 개인정보를 자신에게 전송하도록 요구할 수 있습니다.',
  'kasl.legal.scale.youth.title': '청소년 보호 책임자 지정',
  'kasl.legal.scale.youth.body':
    '전년도 말 기준 직전 3개월간 하루 평균 이용자가 10만 명 이상이거나 정보통신서비스 부문의 전년도 매출액이 10억 원 이상이면서, 청소년유해매체물을 제공하거나 매개하는 곳이 대상입니다. 매년 4월 말까지 청소년 보호 책임자를 지정합니다.',
  'kasl.legal.scale.youth.body.more':
    '청소년 보호 책임자는 임원이나 청소년 보호 업무를 담당하는 부서의 장 가운데에서 지정하고, 청소년유해정보의 차단·관리와 청소년 보호계획 수립 등을 담당합니다. 대상과 기한은 정보통신망법 시행령 제25조와 제27조가 정합니다.',
  'kasl.legal.scale.youth.body.basis.article': '제42조의3 ①',
  'kasl.legal.scale.youth.body.basis.summary':
    '정보통신서비스 제공자 중 일일 평균 이용자의 수, 매출액 등이 대통령령으로 정하는 기준에 해당하는 자는 정보통신망의 청소년유해정보로부터 청소년을 보호하기 위해 청소년 보호 책임자를 지정해야 합니다.',
  'kasl.legal.scale.isms.title': '정보보호 관리체계(ISMS) 인증',
  'kasl.legal.scale.isms.body':
    '정보통신서비스 부문의 전년도 매출액이 100억 원 이상이거나, 전년도 하루 평균 이용자가 100만 명 이상이거나, 전년도 매출액·세입이 1,500억 원 이상인 상급종합병원 또는 재학생 1만 명 이상의 대학은 정보보호 관리체계 인증을 받아야 합니다.',
  'kasl.legal.scale.isms.body.more':
    '대학의 재학생 수는 직전 연도 12월 31일 기준입니다. 금융회사는 매출액·이용자 수 기준의 대상에서 제외됩니다. 대상은 정보통신망법 시행령 제49조 ②가 정합니다.',
  'kasl.legal.scale.isms.body.basis.article': '제47조 ②',
  'kasl.legal.scale.isms.body.basis.summary':
    '전년도 매출액·세입 등이 1,500억 원 이상이거나 정보통신서비스 부문 전년도 매출액이 100억 원 이상 또는 전년도 일일평균 이용자 수 100만 명 이상으로서 대통령령으로 정하는 기준에 해당하는 자는 정보보호 관리체계 인증을 받아야 합니다.',
  'kasl.legal.scale.networkBlock.title': '개인정보를 다루는 컴퓨터의 인터넷망 차단',
  'kasl.legal.scale.networkBlock.body':
    '전년도 말 기준 직전 3개월간 개인정보를 저장·관리하는 이용자가 하루 평균 100만 명 이상인 곳이 대상입니다. 관리자의 접근 권한을 설정하거나 개인정보를 다운로드·파기할 수 있는 사람의 컴퓨터에서 인터넷망을 차단합니다. 클라우드에서 사이트를 운영하면 그 서비스에 접속하는 것 외의 인터넷을 차단합니다.',
  'kasl.legal.scale.networkBlock.body.more':
    '이 사이트는 관리자가 접속할 수 있는 IP를 제한할 수 있지만 관리자가 사용하는 컴퓨터의 인터넷은 차단하지 못하므로, 운영 주체가 그 컴퓨터나 사내 네트워크에서 직접 차단합니다. 다운로드·파기만 할 수 있는 사람의 컴퓨터는 내부 관리계획에서 정한 위험 분석 결과 위험이 현저히 낮거나 위험을 줄이는 보호조치를 적용했으면 차단하지 않을 수 있습니다. 민감정보나 비밀번호, 주민등록번호, 계좌번호처럼 암호화해야 하는 개인정보(「개인정보의 안전성 확보조치 기준」 제7조 ①·②)를 다운로드·파기할 수 있는 사람의 컴퓨터에는 이 예외가 없습니다.',
  'kasl.legal.scale.networkBlock.body.basis.article': '제6조의2',
  'kasl.legal.scale.networkBlock.body.basis.summary':
    '전년도 말 기준 직전 3개월간 개인정보가 저장·관리되고 있는 이용자 수가 일일평균 100만명 이상인 개인정보처리자는 접근 권한을 설정하거나 개인정보를 다운로드·파기할 수 있는 개인정보취급자의 컴퓨터 등에 대해 인터넷망 차단 조치를 해야 합니다.',
  'kasl.legal.scale.termsNotice.title': '약관을 변경할 때 이용자에게 직접 알려야 하는 업종',
  'kasl.legal.scale.termsNotice.body':
    '규모와 관계없이 금융회사와 전자금융업자(다른 사업자에게서도 사용하는 선불 충전, 간편결제 등)가 대상입니다. 전자금융거래의 약관을 변경하면 시행일 1개월 전에 게시하고 이용자에게 알립니다. 이용자에게 불리한 변경이 아니어도 같습니다.',
  'kasl.legal.scale.termsNotice.body.more':
    '이 사이트는 이용약관의 변경을 이용약관 화면에 예고할 뿐 회원에게 이메일로 알리지는 않습니다. 대상이면 시행일을 1개월 이상 뒤로 정하고, 이용자에게 알리는 기능과 알린 기록은 사이트 개발자에게 요청해 따로 만듭니다. 시행일 전의 영업일까지 이용자가 계약을 해지할 수 있다는 것도 이용자에게 함께 알립니다. 그 밖의 업종도 소관 법령, 인허가 조건, 업종별 표준약관이 직접 알리도록 정할 수 있으니 확인합니다.',
  'kasl.legal.scale.termsNotice.body.basis.article': '제24조 ③·④',
  'kasl.legal.scale.termsNotice.body.basis.summary':
    '금융회사 또는 전자금융업자는 약관을 변경하는 때에는 변경되는 약관의 시행일 1월 전에 이를 게시하고 이용자에게 알려야 하며, 이용자는 시행일 전의 영업일까지 계약을 해지할 수 있습니다.',
  'kasl.legal.duty.title': '의무를 이행한 기록',
  'kasl.legal.duty.lead':
    '위 질문에서 대상이라고 답한 의무를 했는지 여기에 기록합니다. 저장할 때마다 기록이 하나씩 추가되고, 기록은 수정하거나 삭제할 수 없습니다.',
  'kasl.legal.duty.save.damageGuarantee': '손해배상책임 보장 기록 저장',
  'kasl.legal.duty.save.ciso': '정보보호 최고책임자 기록 저장',
  'kasl.legal.duty.saved': '{time}에 "{answer}"(으)로 기록했습니다.',
  'kasl.legal.duty.last': '마지막 기록: {date} "{status}" ({name})',
  'kasl.legal.duty.last.none': '보관 중인 기록이 없습니다.',
  'kasl.legal.duty.failed': '의무를 이행한 기록을 불러오지 못했습니다.',
  'kasl.legal.scale.usageNotice.title':
    '개인정보를 이용하거나 제공한 내역을 정보주체에게 알릴 의무',
  'kasl.legal.scale.usageNotice.body':
    '지난해 10월부터 12월까지 하루 평균으로 민감정보·고유식별정보를 다룬 사람이 5만 명 이상이거나 개인정보를 다룬 사람이 100만 명 이상인 곳이 대상입니다. 개인정보를 어디에 이용했고 누구에게 제공했는지를 한 해에 한 번 이상 정보주체에게 알립니다.',
  'kasl.legal.scale.usageNotice.body.more':
    '해당하는지는 해마다 개인정보 이용·제공 내역 통지 화면에서 선택하고, 알린 기록도 그 화면에 남깁니다.',
  'kasl.legal.scale.usageNotice.body.basis.article': '제15조의3 ①',
  'kasl.legal.scale.usageNotice.body.basis.summary':
    '이용·제공 내역 통지 대상은 전년도 말 기준 직전 3개월간 일일평균으로 5만명 이상의 민감정보·고유식별정보를 처리하거나 100만명 이상의 개인정보를 처리하는 개인정보처리자입니다.',
  'kasl.legal.scale.usageNotice.link': '개인정보 이용·제공 내역 통지 화면으로',
  // 물건이나 유료 서비스를 파는 사이트에만 보인다
  'kasl.legal.sales.title': '물건이나 유료 서비스의 판매',
  'kasl.legal.sales.lead':
    '이 사이트에서 판매하는 것을 사이트 개발자가 시스템 설정에 기록해 둔 내용입니다. 실제로 판매하는 것과 다르면 사이트 개발자에게 알려 주세요.',
  'kasl.legal.sales.kinds': '판매하는 것',
  'kasl.legal.sales.buyers': '주문할 수 있는 사람',
  'kasl.legal.sales.recurring': '정기 결제',
  'kasl.legal.sales.kind.goods': '배송하는 물건',
  'kasl.legal.sales.kind.digital': '디지털 콘텐츠',
  'kasl.legal.sales.kind.service': '용역·이용권',
  'kasl.legal.sales.kind.none': '없음',
  'kasl.legal.sales.members': '회원만 주문할 수 있습니다',
  'kasl.legal.sales.anyone': '가입하지 않은 사람도 주문할 수 있습니다',
  'kasl.legal.sales.recurring.none': '없음',
  'kasl.legal.sales.recurring.prorated-refund':
    '있음: 구매자가 해지하면 이용이 바로 끝나고 이용하지 않은 만큼 환급합니다',
  'kasl.legal.sales.recurring.period-end-or-refund':
    '있음: 구매자가 해지하면 결제한 기간이 끝날 때까지 이용하고 환급받지 않거나, 구매자가 원하면 이용이 바로 끝나고 이용하지 않은 만큼 환급받습니다',
  'kasl.legal.sales.nonprofit':
    '비영리 단체도 판매를 업으로 하면 「전자상거래 등에서의 소비자보호에 관한 법률」이 적용됩니다(제2조 3호). 판매로 수익을 얻는다면 정보통신서비스 제공자에 해당할 수 있으니(정보통신망법 제2조 ① 3호) 아래 질문 4와 질문 6의 답변이 맞는지 다시 확인하고, 다르면 사이트 개발자에게 알려 주세요.',
  // 웹 접근성 인증마크. 칸마다 왜 묻는지와 무엇이 바뀌는지를 칸 옆에 적는다
  'kasl.accessibilityMark.title': '웹 접근성 인증마크',
  'kasl.accessibilityMark.description':
    '웹 접근성 품질인증을 받았으면 인증기관에서 받은 마크와 인증 정보를 입력합니다. 마크는 사이트 기본 언어로 된 모든 공개 페이지의 아래쪽(푸터) 같은 자리에 표시되고, 만료일이 지나면 자동으로 사라집니다. 다른 언어의 화면은 별도의 사이트로 보고 따로 인증받아야 하므로 이 마크가 표시되지 않습니다.',
  'kasl.accessibilityMark.law.title.short': '인증마크 사용',
  'kasl.accessibilityMark.law.title': '인증을 받은 사이트만 마크를 붙일 수 있습니다',
  'kasl.accessibilityMark.law.body':
    '인증을 받지 않았는데 인증마크나 비슷한 표시를 하면 과태료 대상이고, 표시 방법을 지키지 않으면 인증이 취소될 수 있습니다. 그래서 이 사이트는 마크 이미지를 미리 추가해 두지 않습니다. 인증서를 받은 뒤 인증기관이 발급한 마크 파일을 여기에 업로드합니다.',
  'kasl.accessibilityMark.law.body.basis.article': '제22조 ③',
  'kasl.accessibilityMark.law.body.basis.summary':
    '접근성 품질인증을 받지 않은 자는 인증의 표시나 이와 유사한 표시를 하거나 인증을 받은 것으로 홍보해서는 안 됩니다.',
  'kasl.accessibilityMark.law.body.more':
    '위반하면 500만원 이하의 과태료 대상입니다(디지털포용법 제37조 ② 제3호). 인증을 받은 자가 표시·홍보 방법을 지키지 않으면 인증기관의 장이 인증을 취소할 수 있습니다(같은 법 제22조 ④ 제2호).',
  'kasl.accessibilityMark.current.title': '현재 등록된 인증',
  'kasl.accessibilityMark.current.none':
    '등록된 인증이 없습니다. 공개 화면에 인증마크가 표시되지 않습니다.',
  'kasl.accessibilityMark.current.alt': '공개 화면의 대체 텍스트',
  'kasl.accessibilityMark.current.updated': '마지막으로 수정한 사람',
  'kasl.accessibilityMark.current.updatedValue': '{name}, {at}',
  'kasl.accessibilityMark.status.label': '상태',
  'kasl.accessibilityMark.status.notStarted': '인증일 전',
  'kasl.accessibilityMark.status.shown': '공개 중',
  'kasl.accessibilityMark.status.expiring': '만료 임박',
  'kasl.accessibilityMark.status.expired': '만료됨',
  'kasl.accessibilityMark.status.notStarted.text':
    '인증일({date})부터 공개 화면에 마크가 표시됩니다.',
  'kasl.accessibilityMark.status.shown.text':
    '공개 화면에 마크가 표시됩니다. {date}에 만료됩니다({days}일 남음). 만료 {alert}일 전부터 관리자 화면의 대시보드와 운영 알림 이메일로 갱신을 알립니다.',
  'kasl.accessibilityMark.status.expiring.text':
    '{date}에 만료됩니다({days}일 남음). 인증을 갱신해 주세요: 갱신 심사는 만료일 전에 인증기관에 신청해야 합니다. 갱신한 뒤 새 인증서의 날짜와 마크로 수정해 주세요.',
  'kasl.accessibilityMark.status.expired.text':
    '{date}에 만료되어 공개 화면에서 마크를 내렸고, 마크 파일도 공개 주소에서 내렸습니다(이 화면에서는 계속 표시됩니다). 인증을 갱신했으면 인증기관에서 받은 새 마크와 새 인증서의 날짜로 수정하고, 갱신하지 않으면 삭제해 주세요.',
  'kasl.accessibilityMark.form.create': '인증 정보 입력',
  'kasl.accessibilityMark.form.edit': '인증 정보 수정',
  'kasl.accessibilityMark.form.guide':
    '마크 이미지 아래쪽에는 인증기관과 유효기간이 적혀 있습니다(예: 한국정보접근성인증평가원 2026.12.04~2027.12.03). 아래 입력란에 마크에 적힌 것과 똑같이 입력해 주세요. 마크에 유효기간이 들어 있어 지난 마크는 다시 사용할 수 없으므로, 인증을 갱신하면 인증기관에서 새 마크를 받아 업로드해야 합니다.',
  'kasl.accessibilityMark.field.image': '인증마크 파일',
  'kasl.accessibilityMark.field.image.help':
    '인증기관이 발급한 마크 파일(PNG 또는 JPEG)을 받은 그대로 업로드합니다. 마크는 법령이 정한 도안이라 색이나 글자를 수정하거나 다시 그리지 않습니다. 대체 텍스트는 아래의 인증기관과 만료일로 자동으로 만들어지므로 따로 입력하지 않습니다. 새 마크로 변경하거나 정보를 삭제하면 이전 마크 파일은 삭제됩니다.',
  'kasl.accessibilityMark.field.image.help.basis.article': '제23조 ①',
  'kasl.accessibilityMark.field.image.help.basis.summary':
    '접근성 품질인증 내용의 표시는 별표 3에 따라 작성된 도안을 이용해야 합니다.',
  'kasl.accessibilityMark.field.certifier': '인증기관',
  'kasl.accessibilityMark.field.certifier.help':
    '마크에 적힌 이름 그대로 입력합니다(예: 한국정보접근성인증평가원).',
  'kasl.accessibilityMark.field.certifier.help.more':
    '인증마크에는 인증기관을 밝혀야 해서 마크 옆의 글과 대체 텍스트에 그대로 표시됩니다.',
  'kasl.accessibilityMark.field.certifier.basis.article': '제23조 ①, 별표 3 제3호',
  'kasl.accessibilityMark.field.certifier.basis.summary':
    '접근성 품질인증 표시는 별표 3의 도안으로 해야 하고, 도안에는 인증을 한 인증기관과 유효기간을 명확히 표시해야 합니다.',
  'kasl.accessibilityMark.field.certifiedOn': '인증일',
  'kasl.accessibilityMark.field.certifiedOn.help':
    '인증서에 기재된 인증일(유효기간의 시작일)입니다. 입력하면 만료일 입력란을 1년 뒤의 전날로 채웁니다.',
  'kasl.accessibilityMark.field.certifiedOn.help.more':
    '이날부터 공개 화면에 마크가 표시되고, 마크 옆에 유효기간으로 표시됩니다.',
  'kasl.accessibilityMark.field.expiresOn': '만료일',
  'kasl.accessibilityMark.field.expiresOn.help':
    '인증서에 기재된 만료일입니다. 인증일부터 1년을 넘을 수 없고, 채워진 날이 인증서와 다르면 인증서대로 수정합니다.',
  'kasl.accessibilityMark.field.expiresOn.help.more':
    '이날이 지나면 공개 화면에서 마크가 자동으로 사라지고 마크 파일도 공개 주소에서 내립니다. 만료 {days}일 전부터 대시보드와 운영 알림 이메일로 갱신을 알립니다.',
  'kasl.accessibilityMark.field.expiresOn.help.basis.article': '제21조',
  'kasl.accessibilityMark.field.expiresOn.help.basis.summary':
    '접근성 품질인증의 유효기간은 인증을 받은 날부터 1년입니다.',
  'kasl.accessibilityMark.field.scope': '인증 범위',
  'kasl.accessibilityMark.field.scope.help':
    '인증받은 범위입니다(예: https://www.example.or.kr 국문 사이트 전체).',
  'kasl.accessibilityMark.field.scope.help.more':
    '인증은 사이트 단위이고 외국어 사이트는 따로 인증받습니다. 인증을 알릴 때는 범위와 유효기간을 함께 밝혀야 해서 마크 옆에 그대로 표시됩니다.',
  'kasl.accessibilityMark.field.scope.help.basis.article': '제23조 ②',
  'kasl.accessibilityMark.field.scope.help.basis.summary':
    '접근성 품질인증을 받은 사실을 홍보하려면 인증의 범위와 유효기간을 함께 밝혀야 합니다.',
  'kasl.accessibilityMark.error.image': '인증기관이 발급한 마크 파일을 업로드해 주세요.',
  'kasl.accessibilityMark.error.certifier': '인증기관을 입력해 주세요.',
  'kasl.accessibilityMark.error.scope': '인증 범위를 입력해 주세요.',
  'kasl.accessibilityMark.error.dateRequired': '날짜를 입력해 주세요.',
  'kasl.accessibilityMark.error.order': '만료일은 인증일보다 뒤여야 합니다.',
  'kasl.accessibilityMark.error.tooLong':
    '인증의 유효기간은 1년입니다. 만료일은 인증일부터 1년을 넘을 수 없습니다. 인증서의 날짜를 확인해 주세요.',
  'kasl.accessibilityMark.save': '저장',
  'kasl.accessibilityMark.delete': '인증 정보 삭제',
  'kasl.accessibilityMark.delete.body':
    '인증 정보와 마크 파일을 삭제하면 공개 화면에서 인증마크가 바로 사라집니다. 인증이 취소됐거나 갱신하지 않을 때 삭제합니다.',
  'kasl.accessibilityMark.deleted': '인증 정보를 삭제했습니다.',
} as const;
