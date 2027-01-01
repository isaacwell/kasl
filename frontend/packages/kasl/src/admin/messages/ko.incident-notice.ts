/** 유출 통지문 작성 도우미와 통지문을 쓰는 화면(사고 상세, 메일 경로, 직접 알림·게시 기록)의 문구 */
export const koIncidentNotice = {
  'kasl.privacyIncidents.draft.section.title': '1. 통지문',
  'kasl.privacyIncidents.draft.section.none':
    '정보주체에게 알릴 통지문을 먼저 작성합니다. 사고 기록과 처리방침에 있는 내용은 가져오고, 모자란 것만 질문합니다. 통지문 하나를 이메일 통지와 홈페이지 게시에 함께 사용합니다.',
  'kasl.privacyIncidents.draft.start': '통지문 작성',
  'kasl.privacyIncidents.draft.edit': '통지문 수정',
  'kasl.privacyIncidents.draft.next': '다음 통지문 작성',
  'kasl.privacyIncidents.draft.next.help':
    '앞선 통지를 받은 정보주체에게 추가로 확인된 내용, 앞선 통지의 정정, 유출되지 않았다는 확인 결과를 알릴 때는 다음 통지문을 작성합니다. 질문에 한 답변은 가져오지만, 지금 통지문에서 직접 수정한 문장은 새 초안으로 변경됩니다. 이미 보낸 통지의 기록은 변경되지 않습니다.',
  'kasl.privacyIncidents.draft.next.leftBehind':
    '아직 이메일로 통지한 기록이 없는 유출 대상이 있습니다: {groups}. 새 통지문을 시작하면 지금 통지문은 없어지고, 이 대상에게 지금 통지문으로 이메일을 보낼 수 없습니다. 지금 통지문으로 알려야 하면 먼저 이메일을 보내 주세요.',
  'kasl.privacyIncidents.draft.next.replace': '새 통지문 시작',
  'kasl.privacyIncidents.draft.status': '{kind} · {name}이(가) {at}에 수정',
  'kasl.privacyIncidents.draft.status.complete': '법정 항목이 모두 있습니다.',
  'kasl.privacyIncidents.draft.status.missing': '누락된 법정 항목 {count}개: {items}',
  'kasl.privacyIncidents.draft.missing.where': '{item}({where})',
  'kasl.privacyIncidents.draft.missing.language': '{language} 통지문',
  'kasl.privacyIncidents.draft.send.title': '2. 이메일로 보내기',
  'kasl.privacyIncidents.draft.send.blocked.none': '통지문을 작성한 뒤에 보낼 수 있습니다.',
  'kasl.privacyIncidents.draft.send.blocked.missing':
    '통지문에 누락된 법정 항목이 있어 보낼 수 없습니다.',
  'kasl.privacyIncidents.draft.outside.title': '3. 이메일로 알릴 수 없는 사람',
  'kasl.privacyIncidents.draft.outside.help':
    '이메일 주소가 없는 사람에게는 문자·전화·서면으로 직접 알리고 기록합니다. 이메일을 자주 확인하지 않는 정보주체가 많으면 문자로도 함께 알리기를 권합니다(개인정보보호위원회 안내서). 연락처를 전혀 알 수 없는 사람이 있으면 홈페이지에 {days}일 이상 게시하고 기록합니다. 연락처를 아는 사람에게는 게시만으로 통지를 대신할 수 없습니다.',
  'kasl.privacyIncidents.draft.outside.help.basis.article': '제39조 ③, 제39조의3 ④',
  'kasl.privacyIncidents.draft.outside.help.basis.summary':
    '정보주체의 연락처를 알 수 없는 경우 등 정당한 사유가 있으면 통지할 사항을 홈페이지에 30일 이상 게시하여 통지를 갈음할 수 있습니다.',
  'kasl.privacyIncidents.draft.page.title': '통지문 작성',
  'kasl.privacyIncidents.draft.page.description':
    '정보주체에게 알릴 글을 만듭니다. 이 화면에서는 이메일이 전송되지 않습니다. 작성한 통지문은 사고 화면의 "이메일로 보내기"에서 받는 사람을 선택하고 확인한 뒤에 전송합니다.',
  'kasl.privacyIncidents.draft.step.questions': '1단계: 확인과 질문',
  'kasl.privacyIncidents.draft.step.text': '2단계: 통지문 확인·수정',
  'kasl.privacyIncidents.draft.known.title': '이미 알고 있는 내용',
  'kasl.privacyIncidents.draft.known.help':
    '사고 기록, 운영 주체 정보, 처리방침의 연락처에서 가져왔습니다. 다시 입력하지 않아도 됩니다. 사실과 다르면 내용 아래의 링크에서 수정합니다.',
  'kasl.privacyIncidents.draft.known.kind': '통지의 종류',
  'kasl.privacyIncidents.draft.known.kind.from':
    '사고의 종류가 "{kind}"이므로 "{notice}"를 작성합니다.',
  'kasl.privacyIncidents.draft.known.contact': '피해 신고를 받는 부서와 연락처',
  'kasl.privacyIncidents.draft.known.contact.from': '처리방침의 개인정보 보호책임자 연락처',
  'kasl.privacyIncidents.draft.known.report': '개인정보보호위원회 신고',
  'kasl.privacyIncidents.draft.known.report.note':
    '"신고함"으로 기록되어 있을 때만 통지문의 대응조치에 신고 사실이 들어갑니다. 다음 단계에서 실제로 신고한 기관의 이름에 맞게 문장을 수정해 주세요.',
  'kasl.privacyIncidents.draft.unknown.option': '아직 확인하지 못함',
  'kasl.privacyIncidents.draft.unknown.clearedOthers': '다른 선택을 모두 해제했습니다.',
  'kasl.privacyIncidents.draft.unknown.cleared': '"{option}"의 선택을 해제했습니다.',
  'kasl.privacyIncidents.draft.unknown.help':
    '확인하지 못한 항목은 통지문에 "아직 확인하지 못했습니다. 확인되는 즉시 다시 알려 드리겠습니다"라는 문장으로 들어갑니다. 정보주체에게 확인한 내용부터 먼저 알리고, 더 확인되면 추가 통지를 보냅니다.',
  'kasl.privacyIncidents.draft.unknown.help.basis.article': '제39조 ②',
  'kasl.privacyIncidents.draft.unknown.help.basis.summary':
    '유출된 항목이나 시점·경위를 확인하지 못했으면 유출 사실과 그때까지 확인된 내용, 피해 최소화 방법, 대응조치와 구제절차, 담당부서와 연락처, 법적 권리를 먼저 알리고, 추가로 확인되는 내용은 확인되는 즉시 알려야 합니다.',
  'kasl.privacyIncidents.draft.q1.help':
    '해당하는 항목을 모두 선택합니다. 통지문에는 선택한 항목이 하나도 누락되지 않고 나열됩니다.',
  'kasl.privacyIncidents.draft.q1.help.more':
    '개인정보보호위원회의 「개인정보 유출등 대응 안내서」는 항목을 "등"으로 줄이거나 집 전화번호와 회사 전화번호를 "전화번호"로 합쳐 입력하는 것을 잘못된 사례로 듭니다.',
  'kasl.privacyIncidents.draft.q1.perGroup': '{group}의 개인정보 항목',
  'kasl.privacyIncidents.draft.q1.sameAsFirst': '첫 번째 유출 대상과 같음',
  'kasl.privacyIncidents.draft.q1.other': '그 밖의 항목',
  'kasl.privacyIncidents.draft.q1.other.help':
    '한 줄에 하나씩, 통지문에 입력할 이름 그대로 입력합니다. "○○ 등"처럼 줄이지 않고 항목마다 한 줄씩 입력합니다. 개인의 값(실제 번호나 주소)은 입력하지 않습니다.',
  'kasl.privacyIncidents.draft.q1.sensitiveMismatch':
    '주민등록번호 등 고유식별정보를 선택했지만 사고 기록에는 민감정보·고유식별정보가 "아니요"로 되어 있습니다. 사고 기록을 수정해야 통지를 보낼 수 있습니다. 고유식별정보가 유출되면 1명이라도 개인정보보호위원회에 신고합니다.',
  'kasl.privacyIncidents.draft.q1-1.hashed': '일방향으로 암호화된 값이 유출됨',
  'kasl.privacyIncidents.draft.q1-1.hashed.help':
    '이 사이트가 저장한 회원·관리자·비회원 댓글의 비밀번호는 모두 일방향으로 암호화되어 있습니다. 저장된 값이 유출된 경우에 선택합니다.',
  'kasl.privacyIncidents.draft.q1-1.plain': '암호화되지 않은 비밀번호가 유출됨',
  'kasl.privacyIncidents.draft.q1-1.plain.help':
    '피싱 화면에 입력했거나 다른 문서에 기록해 둔 비밀번호가 유출된 경우입니다.',
  'kasl.privacyIncidents.draft.q2.help':
    '언제, 어떻게 유출됐는지 정보주체가 읽을 글로 입력합니다. 확인한 사실만 입력합니다.',
  'kasl.privacyIncidents.draft.q2.record': '사고 기록에 있는 "유출 시점과 경위"',
  'kasl.privacyIncidents.draft.q2.record.help':
    '이 글은 통지문에 자동으로 들어가지 않습니다. 내부에서만 볼 메모나 담당자의 이름이 들어 있을 수 있습니다. 가져온 뒤에 직접 읽어 보고, 정보주체에게 알릴 내용만 남도록 수정해 주세요.',
  'kasl.privacyIncidents.draft.q2.record.take': '사고 기록에서 가져오기',
  'kasl.privacyIncidents.draft.q2.record.taken':
    '사고 기록의 글을 답변에 포함했습니다. 읽어 보고 수정해 주세요.',
  'kasl.privacyIncidents.draft.q2.record.already': '사고 기록의 글이 이미 답변에 들어 있습니다.',
  'kasl.privacyIncidents.draft.q3.help':
    '실제로 한 조치만 선택합니다. 선택하지 않은 조치는 통지문에 들어가지 않습니다.',
  'kasl.privacyIncidents.draft.q3.other': '그 밖의 조치',
  'kasl.privacyIncidents.draft.q3.other.help':
    '위의 선택지에 없는 조치를 실제로 했으면 정보주체가 읽을 문장으로 입력합니다. 통지문에 그대로 들어갑니다.',
  'kasl.privacyIncidents.draft.q3.remedy': '피해 구제를 위해 따로 마련한 절차(있으면)',
  'kasl.privacyIncidents.draft.q3.remedy.help':
    '전담 상담 창구, 보상 절차 등이 있으면 입력합니다. 없으면 비워 둡니다. 비워 두면 담당 부서로 알려 달라는 문장만 들어갑니다.',
  'kasl.privacyIncidents.draft.answers.skipped':
    '답하지 않은 질문이 {count}개 있습니다. 유출 항목과 시점·경위는 "아직 확인하지 못했습니다"로 들어가고, 대응조치와 연락처는 직접 입력해야 이메일을 보낼 수 있습니다.',
  'kasl.privacyIncidents.draft.toText': '다음: 통지문 확인',
  'kasl.privacyIncidents.draft.toQuestions': '이전: 확인과 질문',
  'kasl.privacyIncidents.draft.variant.mail': '이메일 통지문',
  'kasl.privacyIncidents.draft.variant.group': '{group}에게 보내는 통지문',
  'kasl.privacyIncidents.draft.variant.posting': '홈페이지 게시문',
  'kasl.privacyIncidents.draft.variant.help':
    '유출된 항목이 유출 대상마다 달라 통지문을 대상마다 따로 만들었습니다. 받는 사람이 자기 정보 가운데 무엇이 유출됐는지 알 수 있어야 합니다.',
  'kasl.privacyIncidents.draft.text.subject': '이메일 제목',
  'kasl.privacyIncidents.draft.text.subject.help':
    '받는 사람의 메일함에는 "[{site}] " 뒤에 이 제목이 표시됩니다. 무엇에 관한 이메일인지 제목만으로 알 수 있어야 합니다.',
  'kasl.privacyIncidents.draft.text.intro': '머리말',
  'kasl.privacyIncidents.draft.text.closing': '맺음말',
  'kasl.privacyIncidents.draft.text.block.help':
    '초안은 답변에서 만들었습니다. 그대로 사용하거나 수정할 수 있습니다. 사실과 다른 내용이 없는지 확인해 주세요.',
  'kasl.privacyIncidents.draft.text.response.help':
    '임시 비밀번호나 인증 코드를 입력하지 않습니다. 여러 사람이 같은 글을 봅니다.',
  'kasl.privacyIncidents.draft.text.edited':
    '직접 수정한 항목입니다. 답변을 변경해도 이 항목은 변경되지 않습니다.',
  'kasl.privacyIncidents.draft.text.regenerate': '답변에 맞춰 다시 작성',
  'kasl.privacyIncidents.draft.text.regenerate.confirm':
    '이 항목에서 직접 수정한 내용이 없어지고 답변에 맞춘 초안으로 변경됩니다.',
  'kasl.privacyIncidents.draft.text.missing.title': '누락된 법정 항목이 있습니다',
  'kasl.privacyIncidents.draft.text.missing.body':
    '"{kind}"에는 아래 항목이 꼭 있어야 합니다. 누락된 채로는 이메일을 보낼 수 없습니다. 항목 이름을 누르면 그 입력란으로 이동합니다.',
  'kasl.privacyIncidents.draft.text.missing.filled': '{item} (입력했습니다. 저장하면 반영됩니다)',
  'kasl.privacyIncidents.draft.text.missing.basis.article':
    '제34조 ①, 같은 법 시행령 제39조 ②, 제39조의2 ②',
  'kasl.privacyIncidents.draft.text.missing.basis.summary':
    '유출 통지에는 유출 항목, 시점과 경위, 피해 최소화 방법, 대응조치와 구제절차, 담당부서와 연락처, 법적 권리가 들어가야 합니다. 항목이나 시점·경위를 확인하지 못했으면 확인하지 못했다는 것과 나머지 항목을 먼저 알립니다. 유출 가능성 통지에는 가능성이 있는 항목, 의심되는 시점과 경위, 피해 최소화 방법, 대응조치, 연락처, 확정되면 다시 알리겠다는 사실이 들어가야 합니다.',
  'kasl.privacyIncidents.draft.text.personal.warning':
    '연락처 항목이 아닌 곳에 이메일 주소나 전화번호가 있습니다. 받는 사람 개인의 정보나 비밀번호가 아닌지 확인해 주세요. 통지문은 모든 받는 사람에게 같은 글로 전송됩니다.',
  'kasl.privacyIncidents.draft.lang.choice': '{language}을(를) 사용하는 사람에게 보낼 통지문',
  'kasl.privacyIncidents.draft.lang.choice.help':
    '가입하거나 제출할 때 {language}을(를) 사용한 사람에게 전송할 통지문을 정합니다. 통지문 한 통에 두 언어를 섞지 않습니다.',
  'kasl.privacyIncidents.draft.lang.write': '{language} 통지문을 작성함',
  'kasl.privacyIncidents.draft.lang.write.help':
    '정해진 문장은 {language}(으)로 채워집니다. 직접 작성한 글(시점과 경위, 그 밖의 조치)은 번역되지 않으므로 {language}(으)로 다시 입력합니다.',
  'kasl.privacyIncidents.draft.lang.default': '작성하지 않음: {default} 통지문을 전송함',
  'kasl.privacyIncidents.draft.lang.untranslated':
    '{default}(으)로 작성한 글이 그대로 있습니다. {language}(으)로 다시 입력해 주세요.',
  'kasl.privacyIncidents.draft.save': '저장',
  'kasl.privacyIncidents.draft.saved': '통지문을 저장했습니다.',
  'kasl.privacyIncidents.draft.saveAndBack': '저장하고 사고로 돌아가기',
  'kasl.privacyIncidents.draft.conflict':
    '다른 창이나 다른 관리자가 통지문을 수정했습니다. 입력한 내용은 화면에 그대로 있습니다.',
  'kasl.privacyIncidents.draft.channel.text': '이 화면에서 전송되는 통지문',
  'kasl.privacyIncidents.draft.channel.none':
    '작성한 통지문이 없습니다. 통지문을 먼저 작성해 주세요.',
  'kasl.privacyIncidents.draft.channel.count.byLanguage': '{language} 통지문: {people}',
  'kasl.privacyIncidents.draft.channel.previewStale':
    '통지문이나 사고 기록이 확인한 뒤에 변경되어 이메일이 전송되지 않았습니다. 미리보기를 새로 만들었습니다. 내용을 다시 확인한 뒤 전송해 주세요.',
  'kasl.privacyIncidents.draft.channel.recipientsChanged':
    '확인하는 동안 받는 사람의 수가 변경되어 이메일이 전송되지 않았습니다. 받는 사람 수를 새로 계산했습니다. 다시 확인한 뒤 전송해 주세요.',
  'kasl.privacyIncidents.draft.channel.previousOnly':
    '앞선 이메일 통지의 대상이었던 사람에게만 보내기',
  'kasl.privacyIncidents.draft.channel.previousOnly.help':
    '앞선 통지에 이어지는 내용입니다. 앞선 이메일 통지의 대상에는 전송에 실패한 사람도 들어 있습니다(한 통도 전송되지 않은 통지는 제외). 제외된 사람이 있으면 그 수와 할 일을 알려 드립니다. 문자·전화·서면이나 홈페이지 게시로 알린 사람은 이 사이트에 기록이 없어 포함되지 않습니다.',
  'kasl.privacyIncidents.draft.channel.excluded':
    '이미 보낸 유출 통지의 대상이었던 {people}은 받는 사람에서 제외했습니다. 개인정보가 유출됐다고 알린 사람에게 유출되지 않았다고 알리지 않기 위해서입니다.',
  'kasl.privacyIncidents.draft.channel.excluded.BREACH_NOT_NOTICED':
    '유출 통지의 이메일이 전송된 적이 없는 {people}은 받는 사람에서 제외했습니다. 유출 가능성만 알렸거나 유출되지 않았다고 알린 사람에게 개인정보가 유출된 것으로 기재한 글을 보내지 않기 위해서입니다. 이 가운데 유출이 확인된 사람이 있으면 유출 통지를 먼저 보내 주세요.',
  'kasl.privacyIncidents.draft.channel.excluded.RESULT_NOTICED':
    '확인한 결과를 알린 통지(유출 통지나 유출되지 않음 통지)의 대상이었던 {people}은 받는 사람에서 제외했습니다. 결과를 알린 사람에게 아직 확인되지 않았다고 알리지 않기 위해서입니다.',
  'kasl.privacyIncidents.draft.channel.alreadyNoticed':
    '유출되지 않음 통지의 이메일을 이미 전송했거나 전송 중인 {people}은 받는 사람에서 제외했습니다. 같은 결과를 두 번 알리지 않기 위해서입니다. 이 사람들에게 앞서 알린 내용이 사실과 다르면 이 통지 대신 "{breach}"나 "{correction}"를 보내 바로잡아 주세요.',
  'kasl.privacyIncidents.draft.channel.alreadyNoticed.forgotten':
    '유출되지 않음 통지를 이메일로 이미 보낸 {people}은 받는 사람에서 제외했습니다. 앞서 보낸 이메일 가운데 {failed}통은 전송하지 못했지만, 30일이 지나 누가 받지 못했는지 알 수 없습니다. 이 사람들에게는 이메일이 다시 가지 않으니, 문자·전화·서면으로 직접 알리고 기록해 주세요. 앞서 알린 내용이 사실과 다르면 이 통지 대신 "{breach}"나 "{correction}"를 보내 바로잡아 주세요.',
  'kasl.privacyIncidents.draft.channel.withoutPrevious.BREACH':
    '유출 가능성 통지의 이메일이 전송되지 않은 {people}은 받는 사람에서 제외했습니다. "{option}"를 선택했기 때문입니다. 이 가운데 개인정보가 유출된 사람이 있으면 선택을 해제하고 그 사람에게도 유출 통지를 보내 주세요.',
  'kasl.privacyIncidents.draft.channel.withoutPrevious.FOLLOW_UP':
    '앞선 통지의 이메일이 전송되지 않은 {people}은 받는 사람에서 제외했습니다. "{option}"를 선택했기 때문입니다. 추가 통지에는 새로 확인하거나 바로잡은 내용만 있습니다. 이 가운데 개인정보가 유출된 사람이 있으면 그 사람에게 유출 통지를, 유출되었을 가능성이 있는 사람이 있으면 유출 가능성 통지를 먼저 보내 주세요.',
  'kasl.privacyIncidents.draft.channel.withoutPrevious.NOT_LEAKED':
    '유출 가능성 통지의 이메일이 전송되지 않은 {people}은 받는 사람에서 제외했습니다. "{option}"를 선택했기 때문입니다. 이 가운데 유출 가능성을 전화 등 다른 방법으로 알린 사람이 있으면 유출되지 않은 결과도 그 사람에게 알려 주세요. 개인정보가 유출된 사람이 있으면 이 통지가 아니라 유출 통지를 보내 주세요.',
  'kasl.privacyIncidents.draft.channel.outdated':
    '답변이나 사고 기록, 처리방침이 변경되어 새 초안과 내용이 다른 항목이 있습니다: {items}. 지금 통지문에 있는 글이 그대로 전송됩니다. 사실과 다르면 보내기 전에 통지문을 수정해 주세요.',
  'kasl.privacyIncidents.draft.channel.refreshed':
    '통지문이 수정되어 미리보기를 새로 만들었습니다. 내용을 다시 확인해 주세요.',
  'kasl.privacyIncidents.draft.posting.copy': '게시문 복사',
  'kasl.privacyIncidents.draft.posting.copied': '게시문의 제목과 본문을 복사했습니다.',
  'kasl.privacyIncidents.draft.posting.where':
    '복사한 글을 팝업존이나 공지 게시판에 붙여 넣어 {days}일 이상 게시합니다. 방문자가 쉽게 찾을 수 있게 첫 화면에서 보이는 자리를 권합니다. 게시한 뒤 사고 화면의 [홈페이지 게시 기록]에 기록합니다.',
  'kasl.privacyIncidents.draft.posting.popupZone': '팝업존에서 게시',
  'kasl.privacyIncidents.draft.posting.stale':
    '이메일 통지문이 이 게시문을 만든 뒤에 수정되었습니다.',
  'kasl.privacyIncidents.draft.posting.rebuild': '이메일 통지문의 내용으로 게시문 다시 만들기',
  'kasl.privacyIncidents.draft.posting.record.text':
    '기록에는 현재의 홈페이지 게시문이 저장됩니다.',
  'kasl.privacyIncidents.draft.manual.source': '알린 글',
  'kasl.privacyIncidents.draft.manual.source.draft': '이 화면의 통지문으로 알림',
  'kasl.privacyIncidents.draft.manual.source.other': '다른 글로 알림',
  'kasl.privacyIncidents.draft.manual.source.other.text': '알린 글 전체',
  'kasl.privacyIncidents.draft.manual.source.other.help':
    '실제로 알린 글을 제목부터 끝까지 붙여 넣습니다. 받는 사람의 이름이나 연락처는 삭제합니다.',
  'kasl.privacyIncidents.draft.q0': '이번에 보낼 통지',
  'kasl.privacyIncidents.draft.q0.reason':
    '묻는 이유: 통지마다 법이 정한 항목이 다릅니다. 이 통지문으로 통지하기 전에는 다시 선택할 수 있습니다.',
  'kasl.privacyIncidents.draft.q0.changing':
    '통지의 종류를 변경하면 통지문을 새로 만듭니다. 질문에 한 답변은 그대로 가져오지만, 통지문에서 직접 수정한 문장과 만들어 둔 홈페이지 게시문은 없어집니다.',
  'kasl.privacyIncidents.draft.type': '개인정보가 어떻게 되었나요?',
  'kasl.privacyIncidents.draft.type.reason':
    '묻는 이유: 답변에 맞게 통지문의 제목과 문장이 달라집니다. 네 가지 모두 정보주체에게 알려야 하고, 신고 대상인지를 정하는 기준과 기한도 같습니다. 이 화면의 질문에 있는 "유출"은 여기서 선택한 사고를 뜻합니다.',
  'kasl.privacyIncidents.draft.type.basis.article': '제23조 ②, 제34조 ①·④',
  'kasl.privacyIncidents.draft.type.basis.summary':
    '법은 개인정보의 분실·도난·유출·위조·변조·훼손을 모두 "유출등"이라고 하고, 유출등을 알게 되면 정보주체에게 알리고 기준에 해당하면 신고하도록 정합니다.',
  'kasl.privacyIncidents.draft.type.required': '개인정보가 어떻게 되었는지 선택해 주세요.',
  'kasl.privacyIncidents.draft.type.LEAK': '유출',
  'kasl.privacyIncidents.draft.type.LEAK.help':
    '개인정보가 외부로 나갔거나, 권한 없는 사람이 볼 수 있게 되었습니다.',
  'kasl.privacyIncidents.draft.type.LOSS': '분실',
  'kasl.privacyIncidents.draft.type.LOSS.help':
    '개인정보가 들어 있는 노트북, 저장 매체, 서류 등을 분실했습니다.',
  'kasl.privacyIncidents.draft.type.THEFT': '도난',
  'kasl.privacyIncidents.draft.type.THEFT.help':
    '개인정보나 개인정보가 들어 있는 물건을 다른 사람이 훔쳐 갔습니다.',
  'kasl.privacyIncidents.draft.type.DAMAGE': '위조·변조·훼손',
  'kasl.privacyIncidents.draft.type.DAMAGE.help':
    '권한 없는 사람이 개인정보를 거짓으로 만들거나 바꾸었거나, 랜섬웨어 등으로 사용할 수 없게 되었습니다. 백업으로 곧 복구한 경우 훼손으로 보지 않은 사례가 있습니다(개인정보보호위원회 안내서). 상황에 따라 다르므로 안내서를 확인해 주세요.',
  'kasl.privacyIncidents.draft.kind.BREACH': '유출 통지',
  'kasl.privacyIncidents.draft.kind.BREACH.help':
    '개인정보가 유출된 것을 확인하여 정보주체에게 알립니다.',
  'kasl.privacyIncidents.draft.kind.POSSIBILITY': '유출 가능성 통지',
  'kasl.privacyIncidents.draft.kind.POSSIBILITY.help':
    '유출되었을 가능성이 있는 것을 정보주체에게 먼저 알립니다.',
  'kasl.privacyIncidents.draft.kind.UPDATE': '추가 통지(더 확인된 내용)',
  'kasl.privacyIncidents.draft.kind.UPDATE.help':
    '앞서 알린 뒤에 더 확인된 내용을 정보주체에게 알립니다.',
  'kasl.privacyIncidents.draft.kind.CORRECTION': '추가 통지(앞선 통지의 정정)',
  'kasl.privacyIncidents.draft.kind.CORRECTION.help':
    '앞서 알린 내용 가운데 사실과 다른 부분을 바로잡아 정보주체에게 알립니다.',
  'kasl.privacyIncidents.draft.kind.NOT_LEAKED': '유출되지 않음 통지',
  'kasl.privacyIncidents.draft.kind.NOT_LEAKED.help':
    '유출 가능성을 알린 정보주체에게 유출되지 않은 것으로 확인됐다고 알립니다. 확인하면 바로 알려야 합니다.',
  'kasl.privacyIncidents.draft.q1': '유출된 개인정보 항목',
  'kasl.privacyIncidents.draft.q1.possible': '유출 가능성이 있는 개인정보 항목',
  'kasl.privacyIncidents.draft.q1.LOSS': '분실한 개인정보 항목',
  'kasl.privacyIncidents.draft.q1.THEFT': '도난당한 개인정보 항목',
  'kasl.privacyIncidents.draft.q1.DAMAGE': '위조·변조·훼손된 개인정보 항목',
  'kasl.privacyIncidents.draft.q1.possible.LOSS': '분실 가능성이 있는 개인정보 항목',
  'kasl.privacyIncidents.draft.q1.possible.THEFT': '도난 가능성이 있는 개인정보 항목',
  'kasl.privacyIncidents.draft.q1.possible.DAMAGE': '위조·변조·훼손 가능성이 있는 개인정보 항목',
  'kasl.privacyIncidents.draft.q1.reason':
    '묻는 이유: 유출된 항목을 빠짐없이 알려야 하고, 항목에 따라 정보주체가 피해를 줄이려고 할 일이 달라집니다.',
  'kasl.privacyIncidents.draft.q1-1': '비밀번호는 어떤 상태로 유출됐나요?',
  'kasl.privacyIncidents.draft.q1-1.short': '유출된 비밀번호의 상태',
  'kasl.privacyIncidents.draft.q1-1.reason':
    '묻는 이유: 암호화되지 않은 비밀번호가 유출됐으면 정보주체에게 즉시 변경하라고 안내해야 합니다.',
  'kasl.privacyIncidents.draft.q1-1.unknown': '아직 확인하지 못함',
  'kasl.privacyIncidents.draft.q2': '유출된 시점과 경위',
  'kasl.privacyIncidents.draft.q2.possible': '유출이 의심되는 시점과 경위',
  'kasl.privacyIncidents.draft.q2.reason': '묻는 이유: 통지에 꼭 들어가야 하는 법정 항목입니다.',
  'kasl.privacyIncidents.draft.q3': '지금까지 한 대응조치',
  'kasl.privacyIncidents.draft.q3.reason':
    '묻는 이유: 개인정보처리자의 대응조치는 통지에 꼭 들어가야 하는 법정 항목이고, 실제로 한 조치만 기재해야 합니다.',
  'kasl.privacyIncidents.draft.q4': '피해 신고를 받는 부서와 연락처',
  'kasl.privacyIncidents.draft.q4.reason':
    '묻는 이유: 피해 신고를 받는 담당부서와 연락처는 통지에 꼭 들어가야 하는 법정 항목입니다. 처리방침의 연락처에 저장되어 있지 않은 것만 질문합니다.',
  'kasl.privacyIncidents.draft.q4.help': '전화번호와 이메일 가운데 하나 이상을 입력합니다.',
  'kasl.privacyIncidents.draft.q4.department': '담당부서',
  'kasl.privacyIncidents.draft.q4.department.help':
    '담당부서를 따로 두지 않았으면 피해 신고를 받을 사람의 직책이나 이름을 입력합니다(예: 대표, 사무국장). 처리방침의 연락처에서 "담당부서가 따로 없습니다"를 선택하고 개인정보 보호책임자의 성명을 저장하면 다음부터 질문하지 않습니다.',
  'kasl.privacyIncidents.draft.q4.phone': '전화번호',
  'kasl.privacyIncidents.draft.q4.email': '이메일',
  'kasl.privacyIncidents.draft.q5.update': '추가로 확인된 내용',
  'kasl.privacyIncidents.draft.q5.update.reason':
    '묻는 이유: 무엇이 새로 확인됐는지는 사고마다 다릅니다. 추가로 확인된 내용은 확인되는 즉시 정보주체에게 알려야 합니다.',
  'kasl.privacyIncidents.draft.q5.correction': '바로잡을 내용',
  'kasl.privacyIncidents.draft.q5.correction.reason':
    '묻는 이유: 앞선 통지의 무엇이 사실과 어떻게 달랐는지는 사고마다 다릅니다.',
  'kasl.privacyIncidents.draft.q6': '유출되지 않았다고 확인한 방법',
  'kasl.privacyIncidents.draft.q6.reason':
    '묻는 이유: 받는 사람이 확인 결과를 믿을 수 있게 확인한 방법을 함께 알립니다. 입력하지 않으면 확인 결과만 알립니다.',
  'kasl.privacyIncidents.draft.known.processor': '개인정보처리자 이름',
  'kasl.privacyIncidents.draft.known.site': '사이트 이름',
  'kasl.privacyIncidents.draft.known.none': '입력하지 않음',
  'kasl.privacyIncidents.draft.known.contact.none':
    '처리방침의 연락처에 저장된 것이 없습니다. 아래 질문에서 입력합니다.',
  'kasl.privacyIncidents.draft.known.contact.missing':
    '저장되어 있지 않은 것: {items}. 통지문에 필요한 것은 아래 질문에서 입력합니다.',
  'kasl.privacyIncidents.draft.known.reported': '신고함',
  'kasl.privacyIncidents.draft.known.notReported': '신고함으로 기록하지 않음',
  'kasl.privacyIncidents.draft.known.previous': '앞선 통지',
  'kasl.privacyIncidents.draft.known.previous.value': '{kind}, {at}',
  'kasl.privacyIncidents.draft.known.link.incident': '사고 기록 수정',
  'kasl.privacyIncidents.draft.known.link.organization': '운영 주체 정보 수정',
  'kasl.privacyIncidents.draft.known.link.contact': '개인정보 처리방침에 기재하는 정보 수정',
  'kasl.privacyIncidents.draft.questions.title': '질문',
  'kasl.privacyIncidents.draft.questions.count.help':
    '확인하지 못한 질문은 답하지 않아도 다음 단계로 갈 수 있습니다.',
  'kasl.privacyIncidents.draft.deadline': '정보주체 통지 기한: {deadline}까지',
  'kasl.privacyIncidents.draft.text.mail.title': '이메일 통지문',
  'kasl.privacyIncidents.draft.text.posting.title': '홈페이지 게시문',
  'kasl.privacyIncidents.draft.text.variants': '통지문의 종류',
  'kasl.privacyIncidents.draft.text.language': '통지문의 언어',
  'kasl.privacyIncidents.draft.text.fixed':
    '항목 제목은 변경할 수 없습니다. 받는 사람과 감독 기관이 법정 항목을 찾는 표지입니다.',
  'kasl.privacyIncidents.draft.text.alsoOtherGroups':
    '수정한 내용을 다른 유출 대상에게 보내는 통지문에도 저장',
  'kasl.privacyIncidents.draft.text.alsoOtherGroups.help':
    '유출된 항목과 피해를 줄이는 방법은 유출 대상마다 다르므로 이 통지문에만 저장됩니다.',
  'kasl.privacyIncidents.draft.text.outdated':
    '답변이나 사고 기록이 변경되어 새 초안과 이 항목의 내용이 다릅니다. 내용을 확인해 주세요.',
  'kasl.privacyIncidents.draft.text.posting.subject': '게시문 제목',
  'kasl.privacyIncidents.draft.text.posting.subject.help':
    '방문자가 무엇에 관한 안내인지 제목만으로 알 수 있어야 합니다.',
  'kasl.privacyIncidents.draft.text.sent':
    '이 통지문으로 이미 보낸 통지가 {count}건 있습니다. 수정한 내용은 앞으로 보내는 통지에만 적용되고, 이미 보낸 통지의 기록은 변경되지 않습니다.',
  'kasl.privacyIncidents.draft.text.mail.help':
    '사고 화면의 "이메일로 보내기"에서 받는 사람을 선택하고 전송합니다. 이 화면에서는 정보주체에게 전송되지 않습니다.',
  'kasl.privacyIncidents.draft.text.preview.unsaved':
    '아직 저장하지 않은 수정이 들어 있는 미리보기입니다. 저장해야 이 내용으로 전송됩니다.',
  'kasl.privacyIncidents.draft.problem.language':
    '{language}을(를) 사용하는 사람에게 어떤 통지문을 보낼지 선택하고 저장해야 이메일을 보낼 수 있습니다.',
  'kasl.privacyIncidents.draft.problem.groups':
    '통지문을 작성한 뒤에 사고 기록의 유출 대상이 변경되었습니다. "1단계: 확인과 질문"에서 유출된 항목을 다시 확인하고 저장해야 이메일을 보낼 수 있습니다.',
  'kasl.privacyIncidents.draft.problem.group':
    '이 화면에서 보낼 대상은 사고 기록의 유출 대상에 없습니다. 사고 기록의 유출 대상을 확인해 주세요.',
  'kasl.privacyIncidents.draft.problem.kind':
    '사고의 종류가 통지문을 작성한 뒤에 변경되었습니다. 지금 사고에 맞는 통지문을 새로 작성해 주세요. 질문에 한 답변은 가져오지만, 직접 수정한 문장은 새 초안으로 변경됩니다.',
  'kasl.privacyIncidents.draft.problem.type':
    '개인정보가 어떻게 되었는지(유출, 분실, 도난 등) 선택하지 않았습니다. "1단계: 확인과 질문"의 첫 질문에 답하고 저장해야 이메일을 보낼 수 있습니다.',
  'kasl.privacyIncidents.draft.problem.kind.action': '지금 사고에 맞는 통지문 작성',
  'kasl.privacyIncidents.draft.posting.none':
    '홈페이지 게시문이 아직 없습니다. 이메일 통지문의 내용으로 만듭니다. 만든 뒤에 수정할 수 있습니다.',
  'kasl.privacyIncidents.draft.posting.build': '홈페이지 게시문 만들기',
  'kasl.privacyIncidents.draft.posting.notLeaked':
    '홈페이지 게시문을 만들 수 없습니다. 이 사고에는 개인정보가 유출된 사람이 있는데, 지금 통지문은 유출되지 않았다는 내용입니다. 홈페이지에서는 누가 읽는지 구분할 수 없어 유출된 사람도 유출되지 않은 것으로 알게 됩니다. 유출되지 않은 사람에게는 이메일이나 직접 알림으로 알려 주세요.',
  'kasl.privacyIncidents.draft.posting.build.unsaved':
    '수정한 내용을 저장한 뒤에 홈페이지 게시문을 만들 수 있습니다.',
  'kasl.privacyIncidents.draft.posting.rebuild.confirm':
    '홈페이지 게시문에서 직접 수정한 내용이 없어지고 이메일 통지문의 내용으로 변경됩니다.',
  'kasl.privacyIncidents.draft.posting.copyFailed':
    '복사하지 못했습니다. 위의 제목과 본문을 직접 선택해 복사해 주세요.',
  'kasl.privacyIncidents.draft.posting.unsaved': '수정한 내용을 저장한 뒤에 복사할 수 있습니다.',
  'kasl.privacyIncidents.draft.posting.open': '홈페이지 게시문 보기',
  'kasl.privacyIncidents.draft.manual.source.posting': '이 화면의 홈페이지 게시문을 게시함',
  'kasl.privacyIncidents.draft.manual.source.posting.other': '다른 글을 게시함',
  'kasl.privacyIncidents.draft.manual.source.posting.other.text': '게시한 글 전체',
  'kasl.privacyIncidents.draft.manual.source.posting.other.help':
    '실제로 게시한 글을 제목부터 끝까지 붙여 넣습니다. 개인의 이름이나 연락처는 삭제합니다.',
  'kasl.privacyIncidents.draft.manual.open': '통지문 보기',
  'kasl.privacyIncidents.draft.manual.leave':
    '입력한 내용이 있습니다. 저장하지 않고 창을 닫으면 입력한 내용이 사라집니다.',
  'kasl.privacyIncidents.draft.manual.leave.keep': '계속 입력',
  'kasl.privacyIncidents.draft.manual.leave.close': '저장하지 않고 닫기',
  'kasl.privacyIncidents.draft.manual.source.required': '알린 글을 선택해 주세요.',
  'kasl.privacyIncidents.draft.manual.source.none':
    '작성한 통지문이 없거나 누락된 법정 항목이 있어 선택할 수 없습니다.',
  'kasl.privacyIncidents.draft.manual.source.none.posting':
    '홈페이지 게시문이 없거나 누락된 법정 항목이 있어 선택할 수 없습니다.',
  'kasl.privacyIncidents.draft.manual.text.required': '알린 글 전체를 붙여 넣어 주세요.',
  'kasl.privacyIncidents.draft.manual.variant': '어느 통지문으로 알렸나요?',
  'kasl.privacyIncidents.draft.manual.variant.required': '알린 통지문을 선택해 주세요.',
  'kasl.privacyIncidents.draft.conflict.reload': '최신 통지문 불러오기',
  'kasl.privacyIncidents.draft.conflict.next':
    '최신 통지문을 불러와도 직접 수정한 글은 남습니다. 확인한 뒤 다시 저장해 주세요.',
  'kasl.privacyIncidents.draft.closed':
    '종결한 사고의 통지문은 수정할 수 없습니다. 추가로 알릴 내용이 있으면 사고 화면에서 종결을 취소해 주세요.',
  'kasl.privacyIncidents.draft.record.missingSubjects':
    '정보주체 수를 입력하지 않았습니다. 1,000명 이상이면 개인정보보호위원회에 신고해야 합니다. 확인되면 사고 정보에서 입력해 주세요.',
  'kasl.privacyIncidents.draft.item.NAME': '이름',
  'kasl.privacyIncidents.draft.item.LOGIN_ID': '아이디',
  'kasl.privacyIncidents.draft.item.NICKNAME': '닉네임',
  'kasl.privacyIncidents.draft.item.EMAIL': '이메일 주소',
  'kasl.privacyIncidents.draft.item.PASSWORD': '비밀번호',
  'kasl.privacyIncidents.draft.item.MOBILE': '휴대전화번호',
  'kasl.privacyIncidents.draft.item.HOME_PHONE': '집 전화번호',
  'kasl.privacyIncidents.draft.item.WORK_PHONE': '회사 전화번호',
  'kasl.privacyIncidents.draft.item.BIRTH_DATE': '생년월일',
  'kasl.privacyIncidents.draft.item.ADDRESS': '주소',
  'kasl.privacyIncidents.draft.item.INQUIRY': '문의·신청에 적은 내용',
  'kasl.privacyIncidents.draft.item.ATTACHMENT': '문의·신청에 첨부한 파일',
  'kasl.privacyIncidents.draft.item.COMMENT': '비공개로 쓴 글이나 댓글',
  'kasl.privacyIncidents.draft.item.IP': '접속 IP 주소',
  'kasl.privacyIncidents.draft.item.RRN': '주민등록번호',
  'kasl.privacyIncidents.draft.item.PASSPORT': '여권번호',
  'kasl.privacyIncidents.draft.item.DRIVER_LICENSE': '운전면허번호',
  'kasl.privacyIncidents.draft.item.ALIEN_REGISTRATION': '외국인등록번호',
  'kasl.privacyIncidents.draft.item.BANK_ACCOUNT': '계좌번호',
  'kasl.privacyIncidents.draft.item.CARD': '신용카드번호',
  'kasl.privacyIncidents.draft.item.MORE_UNKNOWN': '다른 항목이 더 있는지 아직 확인 중',
  'kasl.privacyIncidents.draft.item.UNKNOWN': '아직 확인하지 못함',
  'kasl.privacyIncidents.draft.measure.BLOCKED': '유출 경로(접속 경로, 계정)를 차단함',
  'kasl.privacyIncidents.draft.measure.PATCHED': '원인이 된 취약점이나 설정을 수정함',
  'kasl.privacyIncidents.draft.measure.RETRIEVED': '유출된 정보를 회수하거나 삭제를 요청함',
  'kasl.privacyIncidents.draft.measure.DELETED_CONFIRMED': '유출된 정보가 삭제된 것을 확인함',
  'kasl.privacyIncidents.draft.measure.PASSWORD_RESET': '대상 계정의 비밀번호를 초기화함',
  'kasl.privacyIncidents.draft.measure.PASSWORD_RESET.help':
    '모든 대상 계정을 실제로 초기화한 경우에만 선택합니다.',
  'kasl.privacyIncidents.draft.measure.SESSIONS_ENDED': '대상 계정의 로그인을 모두 종료함',
  'kasl.privacyIncidents.draft.measure.POLICE': '수사기관에 신고함',
  'kasl.privacyIncidents.draft.measure.NONE_YET':
    '아직 조치를 시작하지 못했고 원인과 범위를 확인하는 중',
} as const;
