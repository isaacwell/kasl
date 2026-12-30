/** 방문자 화면의 공개 폼과 답변 확인 화면의 문구 */
export const koForms = {
  // 공개 폼 (headless `PublicForm`)
  'kasl.publicForm.choose': '선택',
  // 필수가 아닌 선택 칸에서 고른 것을 비우는 선택지
  'kasl.publicForm.chooseNone': '선택 안 함',
  'kasl.publicForm.error.required': '{label}: 내용을 입력해 주세요.',
  'kasl.publicForm.error.choose': '{label}: 하나를 선택해 주세요.',
  'kasl.publicForm.error.check': '{label}: 체크해야 제출할 수 있습니다.',
  'kasl.publicForm.error.tooLong':
    '{label}: {max}자까지 입력할 수 있습니다. 현재 {length}자입니다. 내용을 줄여 주세요.',
  'kasl.publicForm.error.email': '이메일 주소를 확인해 주세요. 예: name@example.org',
  'kasl.publicForm.error.fourteenOrOlder':
    '만 14세 이상이면 체크해 주세요. 만 14세가 되지 않았으면 이 양식을 보내지 말고 보호자와 함께 다음 방법으로 연락해 주세요. {contact}',
  'kasl.publicForm.error.collection':
    '개인정보 수집·이용에 동의해야 보낼 수 있습니다. 동의하지 않으시면 다음 방법으로 연락해 주세요. {contact}',
  'kasl.publicForm.error.transfer':
    '개인정보의 국외 이전에 동의해야 보낼 수 있습니다. 동의하지 않으시면 다음 방법으로 연락해 주세요. {contact}',
  'kasl.publicForm.privacy.title': '개인정보 수집·이용 안내',
  'kasl.publicForm.privacy.items': '수집 항목',
  'kasl.publicForm.privacy.purpose': '수집·이용 목적',
  'kasl.publicForm.privacy.retention': '보유 기간',
  'kasl.publicForm.privacy.refusal':
    '동의하지 않을 수 있습니다. 동의하지 않으면 이 양식으로는 접수할 수 없으니 다음 방법으로 연락해 주세요. {contact}',
  'kasl.publicForm.privacy.policy': '개인정보 처리방침 보기',
  // 처리방침은 한국어로만 공개한다. 한국어가 아닌 화면에서만 보인다
  'kasl.publicForm.privacy.policyLanguage': '처리방침의 전문은 한국어로 볼 수 있습니다.',
  // 국외 이전 안내 (개인정보 보호법 제28조의8 ②). 시행 중인 처리방침에 이 양식의 정보가 해외로 간다고 적혀 있을 때만 보인다
  'kasl.publicForm.transfer.title': '개인정보의 국외 이전 안내',
  'kasl.publicForm.transfer.lead': '이 양식에 입력하신 정보는 아래와 같이 해외로 보내집니다.',
  'kasl.publicForm.transfer.recipient': '받는 곳(연락처)',
  'kasl.publicForm.transfer.country': '받는 나라',
  'kasl.publicForm.transfer.sentItems': '보내는 정보',
  'kasl.publicForm.transfer.whenHow': '보내는 시기와 방법',
  'kasl.publicForm.transfer.purpose': '받는 곳의 이용 목적',
  'kasl.publicForm.transfer.retention': '받는 곳의 보유·이용 기간',
  'kasl.publicForm.policyChanged':
    '이 양식을 여신 뒤에 개인정보 처리방침이 변경되었습니다. 입력하신 내용은 그대로 있습니다. 아래 안내를 다시 읽고 동의해 주세요.',
  // 동의를 받는 양식에만 나온다 (개인정보 보호법 제22조의2 ①). 만 14세 미만도 읽는 글이라 쉬운 말로 적는다 (같은 조 ③)
  'kasl.publicForm.consent.fourteenOrOlder': '만 14세 이상입니다',
  'kasl.publicForm.consent.fourteenOrOlder.help':
    '만 14세 미만의 개인정보를 받으려면 보호자(법정대리인)의 동의가 있어야 합니다. 이 양식으로는 보호자의 동의를 받을 수 없어서 만 14세 이상인지 여쭙니다. 만 14세가 되지 않았으면 이 양식을 보내지 말고 보호자와 함께 다음 방법으로 연락해 주세요. {contact}',
  'kasl.publicForm.consent.collection': '개인정보 수집·이용에 동의합니다',
  'kasl.publicForm.consent.transfer': '개인정보의 국외 이전에 동의합니다',
  'kasl.publicForm.honeypot': '이 입력란은 비워 두세요',
  'kasl.publicForm.requiredNote': '필수 항목은 이름 옆에 "필수"라고 표시되어 있습니다.',
  'kasl.publicForm.submit': '보내기',
  'kasl.publicForm.submitting': '보내는 중',
  'kasl.publicForm.leave':
    '아직 보내지 않았습니다. 이 화면에서 나가면 이 양식에 입력한 내용이 삭제됩니다.',
  'kasl.publicForm.failed.rateLimited':
    '요청이 많아 접수하지 못했습니다. 잠시 뒤에 다시 보내 주세요. 입력한 내용은 그대로 있습니다.',
  'kasl.publicForm.failed.rateLimitedFor':
    '요청이 많아 접수하지 못했습니다. {minutes}분쯤 뒤에 다시 보내 주세요. 입력한 내용은 그대로 있습니다.',
  'kasl.publicForm.failed.policyChanged':
    '개인정보 처리방침이 변경되어 다시 동의하셔야 하는데, 변경된 안내를 불러오지 못했습니다. 잠시 뒤에 다시 보내 주세요. 입력한 내용은 그대로 있습니다.',
  'kasl.publicForm.failed.stale': '입력한 내용을 복사해 둔 뒤 화면을 새로 고쳐 다시 보내 주세요.',
  // 응답을 받지 못했을 수 있다: 같은 중복 제출 막기 값으로 다시 보내므로 두 번 접수되지 않는다
  'kasl.publicForm.failed.generic':
    '접수됐는지 확인하지 못했습니다. 잠시 뒤에 다시 보내 주세요. 이미 접수됐더라도 두 번 접수되지 않습니다. 입력한 내용은 그대로 있습니다.',
  // 처리방침을 시행하기 전에는 개인정보를 받는 양식을 받지 않는다 (개인정보 보호법 제30조 ①·②)
  'kasl.publicForm.privacyPending':
    '개인정보 처리방침을 준비하고 있어 지금은 이 양식을 받지 않습니다. 처리방침을 공개한 뒤에 다시 이용해 주세요.',
  'kasl.publicForm.done.title': '접수했습니다',
  'kasl.publicForm.done.body': '{at}에 접수했습니다.',
  'kasl.publicForm.done.again': '새로 작성하기',
  'kasl.publicForm.replyLink.lead': '이미 문의하셨나요?',
  'kasl.publicForm.replyLink': '답변 보는 링크 다시 받기',
  'kasl.publicForm.done.replyTo': '답변이 등록되면 이 주소로 알려 드립니다:',
  'kasl.publicForm.done.reply':
    '주소가 틀렸다면 답변을 받을 수 없으니 [새로 작성하기]로 다시 보내 주세요. 로그인해서 보냈다면 내 정보의 「내 문의」에서도 볼 수 있습니다.',
  'kasl.publicForm.done.replyLinkLead': '답변 알림 이메일을 분실했다면',
  // 1:1 문의의 답변 보기 (`/form-reply`)
  'kasl.formReply.title': '문의 답변 보기',
  'kasl.formReply.description': '답변 알림 이메일의 링크로 문의와 답변을 봅니다.',
  'kasl.formReply.question': '문의 내용',
  'kasl.formReply.answer': '답변',
  'kasl.formReply.form': '문의 양식',
  'kasl.formReply.receivedAt': '문의한 시각',
  'kasl.formReply.waiting': '아직 답변이 없습니다. 답변이 등록되면 이메일로 알려 드립니다.',
  'kasl.formReply.repliedAt': '{at}에 답변했습니다.',
  'kasl.formReply.purgeAt': '문의와 답변은 {date}에 파기됩니다.',
  'kasl.formReply.linkExpires':
    '이 링크는 {at}까지 열 수 있습니다. 보안을 위해 주소창에서 인증 정보를 삭제했으므로, 다시 보려면 이메일의 링크를 다시 눌러 주세요.',
  'kasl.formReply.unusable':
    '사용할 수 없는 링크입니다. 기한이 지났거나 새 링크를 받아 변경되었을 수 있습니다. 아래에서 링크를 다시 받아 주세요.',
  'kasl.formReply.failed': '문의를 불러오지 못했습니다. 잠시 뒤에 다시 시도해 주세요.',
  // 답변을 읽고 더 물을 것이 있으면 같은 양식으로 간다. 사이트가 양식의 화면 경로를 알려 준 문의에만 보인다
  'kasl.formReply.askAgain.lead': '더 궁금한 것이 있으신가요?',
  'kasl.formReply.askAgain': '다시 문의하기',
  'kasl.formReply.retry': '다시 시도',
  'kasl.formReply.required': '(필수)',
  'kasl.formReply.resend.lead':
    '답변 알림 이메일의 링크를 분실했거나 기한이 지났다면, 문의할 때 입력한 이메일 주소를 입력해 주세요. 답변이 있는 문의가 있으면 해당 주소로 새 링크를 보내 드립니다.',
  'kasl.formReply.resend.email': '이메일 주소',
  'kasl.formReply.resend.help': '예: name@example.org',
  'kasl.formReply.resend.invalid': '이메일 주소를 확인해 주세요. 예: name@example.org',
  'kasl.formReply.resend.submit': '링크 다시 받기',
  'kasl.formReply.resend.sending': '요청하는 중',
  'kasl.formReply.resend.done':
    '요청을 받았습니다. 해당 주소로 보낸 문의 가운데 답변이 있는 것이 있으면 새 링크를 이메일로 보냈습니다. 이메일이 오지 않으면 주소를 확인하거나 다른 연락 방법을 이용해 주세요.',
  'kasl.formReply.resend.rateLimited': '요청이 많습니다. 한 시간쯤 뒤에 다시 시도해 주세요.',
  'kasl.formReply.resend.failed': '요청하지 못했습니다. 잠시 뒤에 다시 시도해 주세요.',
} as const;
