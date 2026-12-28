/** 댓글 모듈(선택 모듈 `kasl-comment`)의 공개 화면 문구 */
export const koComment = {
  'kasl.comment.title': '댓글',
  'kasl.comment.count': '{count}개',
  'kasl.comment.count.withOwnPending': '공개 {count}개 · 확인 중인 내 댓글 {pending}개',
  'kasl.comment.empty': '아직 댓글이 없습니다.',
  'kasl.comment.loading': '댓글을 불러오는 중입니다.',
  'kasl.comment.loadFailed': '댓글을 불러오지 못했습니다. 잠시 뒤에 다시 시도해 주세요.',
  'kasl.comment.retry': '다시 시도',
  'kasl.comment.policy.guestApproval': '비회원 댓글은 관리자가 확인한 뒤 공개됩니다.',
  'kasl.comment.policy.memberApproval': '회원 댓글은 관리자가 확인한 뒤 공개됩니다.',
  'kasl.comment.policy.allApproval': '댓글은 관리자가 확인한 뒤 공개됩니다.',
  'kasl.comment.policy.membersOnly': '회원만 댓글을 쓸 수 있습니다.',
  'kasl.comment.policy.closed':
    '관리자가 이 글에 댓글을 쓸 수 없도록 설정했습니다. 이미 달린 댓글은 그대로 볼 수 있습니다.',
  // 처리방침을 시행하기 전에는 비회원 댓글을 받지 않는다 (개인정보 보호법 제30조 ①·②)
  'kasl.comment.privacyPending':
    '비회원 댓글에 적용할 개인정보 처리방침을 준비하고 있어 지금은 비회원 댓글을 받지 않습니다.',
  // 비회원 댓글을 다루는 이용약관을 시행하기 전에는 비회원 댓글을 받지 않는다 (정보통신망법 제44조의2 ⑤).
  // 회원에게만 적용하는 이용약관은 이미 공개되어 있을 수 있어 "이용약관을 준비하고 있다"고 적지 않는다
  'kasl.comment.termsPending':
    '비회원 댓글에 적용할 이용약관이 아직 없어 지금은 비회원 댓글을 받지 않습니다.',
  'kasl.comment.policy.hidden': '관리자가 이 글의 댓글을 숨기고, 댓글을 쓸 수 없도록 설정했습니다.',
  'kasl.comment.policy.hiddenDelete':
    '이 글에 비회원으로 등록한 댓글을 삭제하려면 개인정보 열람·삭제 요구 화면에서 요청해 주세요.',
  'kasl.comment.policy.guestsOnly': '이 글에는 로그인하지 않은 비회원만 댓글을 쓸 수 있습니다.',
  'kasl.comment.policy.unavailable': '이 글은 지금 볼 수 없거나 댓글을 받지 않습니다.',
  'kasl.comment.kind.GUEST': '비회원',
  'kasl.comment.kind.MEMBER': '회원',
  'kasl.comment.kind.ADMIN': '관리자',
  'kasl.comment.withdrawn': '탈퇴한 회원',
  'kasl.comment.placeholder.DELETED': '삭제된 댓글입니다.',
  'kasl.comment.placeholder.HIDDEN': '관리자가 숨긴 댓글입니다.',
  // 신고가 있었다고 하지 않는다: 작성자에게 보내는 메일도 알리지 않고, 신고 없이 관리자가 가린 댓글에도 같은 문구가 나온다
  'kasl.comment.placeholder.BLOCKED': '사이트 운영자가 확인하는 동안 숨김 처리된 댓글입니다.',
  'kasl.comment.placeholder.REMOVED': '신고로 삭제된 댓글입니다.',
  'kasl.comment.placeholder.PENDING': '확인 중인 댓글입니다.',
  'kasl.comment.pending': '승인 대기',
  'kasl.comment.edited': '수정됨',
  'kasl.comment.replies': '{name}의 댓글에 달린 답글 {count}개',
  'kasl.comment.action.reply': '{name}의 댓글에 답글',
  'kasl.comment.action.edit': '{name}의 댓글 수정',
  'kasl.comment.action.delete': '{name}의 댓글 삭제',
  'kasl.comment.action.report': '{name}의 댓글 신고',
  'kasl.comment.action.noticeOff': '{name}의 댓글 답글 알림 끄기',
  'kasl.comment.action.noticeOn': '{name}의 댓글 답글 알림 켜기',
  'kasl.comment.action.cancel': '취소',
  'kasl.comment.form.title': '댓글 쓰기',
  'kasl.comment.form.editTitle': '댓글 수정',
  'kasl.comment.field.nickname': '닉네임',
  'kasl.comment.field.nickname.help': '2~20자. 다른 방문자에게 보입니다.',
  'kasl.comment.field.password': '비밀번호',
  'kasl.comment.field.password.help':
    '{min}~{max}자. 띄어쓰기를 넣은 짧은 문장이나 여러 단어를 이어 써도 됩니다. 이 댓글을 수정하거나 삭제할 때 사용합니다.',
  'kasl.comment.field.passwordConfirm': '비밀번호 확인',
  'kasl.comment.field.passwordConfirm.help':
    '잘못 입력하지 않았는지 확인하기 위해 한 번 더 입력받습니다.',
  'kasl.comment.field.currentPassword': '댓글을 작성할 때 정한 비밀번호',
  'kasl.comment.field.body': '댓글',
  'kasl.comment.email.open': '이메일로 연락받기',
  'kasl.comment.field.email': '이메일',
  'kasl.comment.field.email.help':
    '비밀번호를 잊었을 때 삭제 확인 링크를 받거나, 이 댓글에 대한 조치 등을 연락받을 때 사용합니다. 이메일을 입력하면 [등록]을 누른 뒤 해당 주소로 받은 인증 코드를 입력해야 댓글이 등록됩니다. 입력하지 않으면 인증 없이 등록되고, 비밀번호로만 삭제할 수 있습니다.',
  'kasl.comment.field.emailConsent': '이메일 수집·이용에 동의합니다 (이메일을 입력하실 때만)',
  'kasl.comment.field.emailConsent.help':
    '항목: 이메일. 목적: 주소 확인(인증 코드 발송), 조치 사실 통지, 개인정보 유출 통지, 본인 삭제 확인. 보유: 댓글을 삭제할 때까지(신고가 접수되어 처리 중인 댓글은 그 처리가 끝날 때까지. 인증하지 않은 주소는 저장하지 않습니다). 동의하지 않으셔도 댓글을 쓸 수 있습니다.',
  'kasl.comment.field.replyNotice': '답글이 달리면 이 이메일로 알림을 받겠습니다',
  'kasl.comment.field.replyNotice.help':
    '이메일을 답글 알림에 이용하는 데 동의합니다. 항목: 이메일. 목적: 이 댓글에 달린 답글 알림. 보유: 알림을 끄거나 댓글을 삭제할 때까지. 동의하지 않으셔도 댓글을 쓸 수 있습니다. 알림 이메일마다 끄기 링크가 있습니다.',
  'kasl.comment.counter': '{max}자 중 {count}자',
  'kasl.comment.counter.near': '{remaining}자 남았습니다.',
  'kasl.comment.counter.full': '더 쓸 수 없습니다. {max}자까지 쓸 수 있습니다.',
  'kasl.comment.error.replyNoticeEmail': '답글 알림을 받으려면 이메일을 입력해 주세요.',
  'kasl.comment.submit': '댓글 등록',
  // 비회원이 [댓글 등록]을 누르면 열리는 대화상자
  'kasl.comment.guest.title': '비회원으로 댓글 등록',
  'kasl.comment.guest.titleReply': '비회원으로 답글 등록',
  'kasl.comment.guest.lead':
    '댓글을 등록하려면 닉네임과 비밀번호를 입력해 주세요. [취소]를 눌러도 작성한 댓글은 입력란에 그대로 남습니다.',
  'kasl.comment.guest.leadReply':
    '답글을 등록하려면 닉네임과 비밀번호를 입력해 주세요. [취소]를 눌러도 작성한 답글은 입력란에 그대로 남습니다.',
  'kasl.comment.guest.submit': '등록',
  'kasl.comment.submitReply': '답글 등록',
  'kasl.comment.save': '수정 내용 저장',
  'kasl.comment.confirmDelete': '삭제',
  'kasl.comment.result.published': '댓글을 등록했습니다.',
  'kasl.comment.result.emailSaved':
    '남기신 이메일 주소로 안내 이메일을 보냅니다. 주소를 삭제하는 링크가 들어 있습니다.',
  'kasl.comment.result.emailReused':
    '이 브라우저에서 조금 전에 인증한 주소라 인증 코드를 다시 묻지 않았습니다.',
  'kasl.comment.result.pending':
    '댓글을 등록했습니다. 관리자가 확인한 뒤 다른 사람에게 공개됩니다.',
  // 승인 대기 비회원 댓글을 쓴 탭에서 보이고 고치게 한다
  'kasl.comment.result.guestPending':
    "댓글을 등록했습니다. 관리자가 확인한 뒤 다른 사람에게 공개됩니다. 그동안 댓글 목록에 '확인 중인 내 댓글'로 표시되며, 등록할 때 입력한 비밀번호로 수정하거나 삭제할 수 있습니다.",
  'kasl.comment.guestPending.tag': '확인 중인 내 댓글',
  'kasl.comment.guestPending.note':
    '이 댓글은 지금 브라우저 탭에서만 보입니다. 탭을 닫으면 공개될 때까지 볼 수 없으며, 공개되어도 따로 알려 드리지 않습니다. 공개된 뒤에는 등록할 때 입력한 비밀번호로 삭제할 수 있습니다. 탭을 닫은 뒤 공개되기 전에 삭제하려면 개인정보 열람·삭제 요구 화면에서 요청해 주세요. 담당자가 작성자 본인인지 확인하지 못하면 삭제해 드릴 수 없습니다.',
  // 이메일을 남긴 댓글
  'kasl.comment.guestPending.noteEmail':
    '이 댓글은 지금 브라우저 탭에서만 보입니다. 탭을 닫으면 공개될 때까지 볼 수 없으며, 공개되어도 따로 알려 드리지 않습니다. 공개된 뒤에는 등록할 때 입력한 비밀번호나 이메일로 삭제할 수 있습니다. 탭을 닫은 뒤 공개되기 전에 삭제하려면 개인정보 열람·삭제 요구 화면에서 요청해 주세요. 담당자가 작성자 본인인지 확인하지 못하면 삭제해 드릴 수 없습니다.',
  'kasl.comment.guestPending.requestLink': '개인정보 열람·삭제 요구하기',
  // 관리자가 숨긴 댓글. 숨긴 까닭은 적지 않는다
  'kasl.comment.guestPending.hiddenTag': '관리자가 숨긴 내 댓글',
  'kasl.comment.guestPending.hiddenNote':
    '관리자가 이 댓글을 확인하고 숨겼습니다. 다른 사람에게는 보이지 않으며 수정할 수 없습니다. 등록할 때 입력한 비밀번호로 삭제할 수는 있습니다. 이 댓글은 지금 브라우저 탭에서만 보입니다. 탭을 닫은 뒤에 삭제하려면 개인정보 열람·삭제 요구 화면에서 요청해 주세요. 담당자가 작성자 본인인지 확인하지 못하면 삭제해 드릴 수 없습니다.',
  'kasl.comment.guestPending.hiddenNoteEmail':
    '관리자가 이 댓글을 확인하고 숨겼습니다. 다른 사람에게는 보이지 않으며 수정할 수 없습니다. 등록할 때 입력한 비밀번호나 이메일로 삭제할 수는 있습니다. 이 댓글은 지금 브라우저 탭에서만 보입니다. 탭을 닫은 뒤에 삭제하려면 개인정보 열람·삭제 요구 화면에서 요청해 주세요. 담당자가 작성자 본인인지 확인하지 못하면 삭제해 드릴 수 없습니다.',
  // 공개 목록에 있지만 지금 받은 페이지에는 없는 댓글
  'kasl.comment.guestPending.published': '확인 중이던 내 댓글이 공개되었습니다.',
  'kasl.comment.guestPending.listed':
    '확인 중이던 내 댓글은 내용이 공개되지 않고, 댓글 목록에 안내 문구로 표시됩니다.',
  'kasl.comment.guestPending.goTo': '{time}에 등록한 내 댓글로 이동',
  'kasl.comment.guestPending.gone':
    '다른 탭이나 기기에서 먼저 수정했거나 관리자가 이미 확인을 마친 댓글이라 이 탭에서는 수정하거나 삭제할 수 없습니다.',
  'kasl.comment.guestPending.stale':
    '이 댓글은 다른 탭이나 기기에서 먼저 수정되어 관리자 확인을 기다리고 있거나, 관리자가 이미 처리했습니다. 그래서 지금은 목록에 보이지 않고 이 탭에서는 저장할 수 없습니다. 입력한 내용은 입력란에 그대로 있으니 필요한 내용을 복사해 주세요.',
  'kasl.comment.result.editPending': '수정한 댓글은 다시 확인한 뒤 공개됩니다.',
  'kasl.comment.result.edited': '댓글을 수정했습니다.',
  'kasl.comment.result.editHidden':
    '댓글을 수정했습니다. 고친 댓글은 관리자가 확인한 뒤 다시 보입니다.',
  // 개인정보 노출로 가린 댓글: 작성자에게만 보이는 안내와 고치기
  'kasl.comment.exposureHidden.body':
    '다른 사람에게 보이면 안 되는 개인정보로 보이는 내용이 있어 관리자가 이 댓글을 숨김 처리했습니다. 지금은 작성자만 볼 수 있습니다.',
  'kasl.comment.exposureHidden.finding': '{kind} {count}건',
  'kasl.comment.exposureHidden.fix':
    '해당 내용을 지우거나 일부를 *로 가려 고쳐 주세요. 고친 댓글은 관리자가 확인한 뒤 다시 보입니다.',
  'kasl.comment.exposureHidden.edited':
    '고친 댓글을 관리자가 확인하고 있습니다. 고친 댓글은 관리자가 확인한 뒤 다시 보입니다.',
  'kasl.comment.exposureHidden.open': '내가 쓴 댓글이면 비밀번호로 열기',
  'kasl.comment.exposureHidden.openHelp':
    '개인정보 노출 우려로 숨김 처리된 비회원 댓글은 작성할 때 정한 비밀번호를 넣으면 작성자가 내용을 보고 고칠 수 있습니다.',
  'kasl.comment.exposureHidden.openSubmit': '열기',
  'kasl.comment.mine.edit': '{when}에 쓴 댓글 수정',
  // 보류 중의 본인 삭제도 같은 문구다: 누구에게나 같은 글이라 보류가 드러나지 않는다
  'kasl.comment.result.deleted':
    '삭제했습니다. 법령에 따라 보존해야 하는 정보는 따로 보관하고, 보존 기간이 끝나면 파기합니다.',
  'kasl.comment.privacy':
    '닉네임·비밀번호(암호화)와 접속 정보({days}일 보관)를 댓글 관리와 도배 방지에 사용합니다.',
  'kasl.comment.privacyLink': '개인정보 처리방침',
  'kasl.comment.guestDelete':
    '비회원으로 등록한 댓글은 이 페이지에 내용이 보이는 동안 등록할 때 입력한 비밀번호로 삭제할 수 있습니다. 관리자가 글이나 댓글을 숨겨 댓글 내용이 보이지 않으면 개인정보 열람·삭제 요구 화면에서 삭제를 요청해 주세요.',
  'kasl.comment.guestTerms': '비회원이 쓴 댓글에도 이용약관의 신고·조치 절차가 적용됩니다.',
  'kasl.comment.guestTermsLink': '이용약관 보기',
  'kasl.comment.login': '로그인하면 댓글을 쓸 수 있습니다.',
  'kasl.comment.loginLink': '로그인',
  'kasl.comment.terms': '바뀐 이용약관에 동의하면 회원으로 댓글을 쓸 수 있습니다.',
  'kasl.comment.linked.missing':
    '링크가 가리키는 댓글을 찾을 수 없습니다. 삭제되었거나 지금은 볼 수 없는 댓글입니다.',
  'kasl.comment.termsLink': '바뀐 약관 확인하고 동의하기',
  'kasl.comment.membersOnlyTerms':
    '회원만 볼 수 있는 댓글입니다. 바뀐 이용약관에 동의하면 댓글을 보고 쓸 수 있습니다.',
  'kasl.comment.mine.termsUnagreed':
    '바뀐 약관에 동의하기 전에도 내가 쓴 글과 댓글을 확인하고 삭제할 수 있습니다.',
  'kasl.comment.membersOnlyLogin':
    '회원만 볼 수 있는 댓글입니다. 로그인하면 댓글을 보고 쓸 수 있습니다.',
  'kasl.comment.personal.warning':
    '개인정보로 보이는 글이 있습니다({kinds}). 해당 내용을 삭제하고 다시 보내거나, 그대로 보내면 관리자가 확인한 뒤 공개합니다.',
  'kasl.comment.personal.send': '그대로 보내기',
  'kasl.comment.personal.editWarning':
    '개인정보로 보이는 글이 있습니다({kinds}). 해당 내용을 삭제하고 다시 저장하거나, 그대로 저장하면 이 댓글은 승인 대기가 되어 관리자가 확인할 때까지 다른 사람에게 보이지 않습니다.',
  'kasl.comment.personal.save': '그대로 저장',
  'kasl.comment.personal.RESIDENT_NUMBER': '주민등록번호',
  'kasl.comment.personal.FOREIGNER_NUMBER': '외국인등록번호',
  'kasl.comment.personal.PASSPORT_NUMBER': '여권번호',
  'kasl.comment.personal.DRIVER_LICENSE': '운전면허번호',
  'kasl.comment.personal.CARD_NUMBER': '카드번호',
  'kasl.comment.personal.ACCOUNT_NUMBER': '계좌번호',
  'kasl.comment.personal.PHONE': '전화번호',
  'kasl.comment.personal.EMAIL': '이메일 주소',
  'kasl.comment.error.bodyLength': '댓글은 1자부터 {max}자까지 입력해 주세요.',
  'kasl.comment.error.nicknameRequired': '닉네임을 입력해 주세요.',
  'kasl.comment.error.nicknameLength':
    '닉네임은 2자부터 20자까지 입력해 주세요. 현재 {length}자입니다.',
  'kasl.comment.error.passwordLength':
    '비밀번호는 {min}자부터 {max}자까지 입력해 주세요. 현재 {length}자입니다.',
  'kasl.comment.error.passwordRequired': '댓글을 작성할 때 정한 비밀번호를 입력해 주세요.',
  'kasl.comment.error.passwordConfirm.required': '확인을 위해 비밀번호를 한 번 더 입력해 주세요.',
  'kasl.comment.error.passwordConfirm.mismatch':
    '위에 입력한 비밀번호와 다릅니다. 같은 비밀번호를 입력해 주세요.',
  'kasl.comment.error.rateLimited': '너무 자주 썼습니다. {seconds}초 뒤에 다시 써 주세요.',
  'kasl.comment.error.locked':
    '비밀번호를 여러 번 틀려 {time}까지 이 댓글을 수정하거나 삭제할 수 없습니다.',
  'kasl.comment.error.network': '서버에 연결하지 못했습니다. 연결을 확인하고 다시 시도해 주세요.',
  // 다른 탭이나 기기에서 먼저 고친 댓글: 서버의 까닭 뒤에 붙는다
  'kasl.comment.conflict.body':
    '수정한 내용은 저장되지 않았고 입력란에 그대로 있습니다. 최신 내용을 다시 불러오면 입력란의 내용이 바뀌니, 필요한 내용은 먼저 복사해 주세요.',
  'kasl.comment.conflict.reload': '최신 내용 다시 불러오기',
  'kasl.comment.conflict.reloaded': '최신 내용을 불러왔습니다. 확인한 뒤 다시 수정해 주세요.',
  'kasl.comment.conflict.reloadFailed':
    '최신 내용을 불러오지 못했습니다. 필요한 내용을 복사해 둔 뒤 화면을 새로 고쳐 주세요.',
  'kasl.comment.error.unknown': '처리하지 못했습니다. 잠시 뒤에 다시 시도해 주세요.',
  'kasl.comment.error.unknownTrace':
    '처리하지 못했습니다. 잠시 뒤에 다시 시도해 주세요. 계속되면 사이트에 문의하면서 이 번호를 알려 주세요: {traceId}',
  'kasl.comment.forgot':
    '비밀번호를 잊으셨나요? 댓글을 쓸 때 이메일을 남겼다면 삭제 확인 링크를 받을 수 있습니다',
  'kasl.comment.forgot.help':
    '댓글을 작성할 때 이메일을 남겼다면 해당 주소로 삭제 확인 링크를 받아 삭제할 수 있습니다. 비밀번호도 이메일도 없으면 여기서는 삭제할 수 없습니다. 개인정보 요구 화면에서 삭제를 요구할 수 있고, 담당자가 작성자 본인인지 확인한 뒤 처리합니다. 확인되지 않으면 삭제해 드리지 못합니다. 권리침해나 운영 규칙 위반은 [신고]로 알려 주세요.',
  'kasl.comment.forgot.email': '댓글을 작성할 때 남긴 이메일',
  'kasl.comment.forgot.send': '삭제 확인 링크 받기',
  'kasl.comment.forgot.title': '이메일로 삭제 확인 링크 받기',
  'kasl.comment.forgot.back': '비밀번호로 삭제',
  'kasl.comment.forgot.sent':
    '입력하신 주소가 이 댓글에 남긴 주소와 같으면 삭제 확인 링크를 보냈습니다. 링크는 24시간 동안 사용할 수 있습니다. 몇 분이 지나도 이메일이 오지 않으면 스팸함을 확인하고, 댓글을 작성할 때 남긴 주소와 똑같이 입력했는지 확인한 뒤 다시 요청해 주세요. 이메일을 남기지 않은 댓글이면 이메일이 전송되지 않으니 비밀번호로 삭제해 주세요.',
  'kasl.comment.dialog.deleteTitle': '댓글을 삭제할까요?',
  'kasl.comment.dialog.deleteBody':
    '삭제한 댓글은 되돌릴 수 없습니다. 답글이 있으면 자리만 남습니다.',
  'kasl.comment.pageLabel': '댓글 페이지',
  'kasl.comment.pageAnnounce': '댓글 {page}페이지',
  'kasl.comment.illegalFilmingMore': '자세히',
  'kasl.comment.deletePage.title': '댓글 삭제',
  'kasl.comment.deletePage.lead': '이메일로 받은 삭제 확인 링크로 비회원 댓글을 삭제합니다.',
  'kasl.comment.deletePage.confirm': '이 댓글 삭제',
  'kasl.comment.deletePage.done':
    '삭제했습니다. 법령에 따라 보존해야 하는 정보는 따로 보관하고, 보존 기간이 끝나면 파기합니다.',
  'kasl.comment.deletePage.invalid':
    '링크가 맞지 않거나 기한(24시간)이 지났습니다. 댓글 아래의 [삭제]에서 [비밀번호를 잊으셨나요?]를 눌러 다시 받아 주세요.',
  'kasl.comment.emailCode.title': '이메일 인증',
  'kasl.comment.emailCode.submit': '인증하고 등록',
  'kasl.comment.emailCode.back': '이전 단계로 돌아가기',
  'kasl.comment.emailCode.note':
    '이메일 주소의 주인만 연락을 받도록 주소를 확인합니다. 인증하면 댓글이 바로 등록됩니다. 작성한 내용은 그대로 있습니다. 이메일은 다른 탭이나 기기에서 확인해 주세요. 이메일을 변경하거나 이메일 없이 등록하려면 [이전 단계로 돌아가기]를 눌러 주세요.',
  'kasl.comment.emailCode.reused':
    '조금 전에 보낸 인증 코드를 그대로 입력하시면 됩니다. 새 코드는 보내지 않았습니다.',
  'kasl.comment.emailCode.afterFailure':
    '이메일 인증은 마쳤습니다. 아래 안내를 확인한 뒤 다시 등록해 주세요. 인증 코드는 다시 묻지 않습니다.',
  'kasl.comment.emailCode.withoutEmail': '이메일 없이 등록하려면 이메일 입력란을 비워 주세요.',
  'kasl.comment.leave.write':
    '아직 등록하지 않은 댓글이 있습니다. 이 화면에서 나가면 댓글 입력란에 작성한 내용이 지워집니다.',
  'kasl.comment.leave.edit':
    '아직 저장하지 않은 댓글 수정이 있습니다. 이 화면에서 나가면 수정한 내용이 지워지고, 댓글은 수정하기 전 그대로 남습니다.',
  // 새 댓글을 쓰는 사이 등록할 수 없게 되었을 때: 까닭 뒤에 이어 적는다
  'kasl.comment.write.blocked': '지금은 댓글을 등록할 수 없습니다.',
  'kasl.comment.write.kept':
    '작성한 내용은 댓글 입력란에 그대로 있으니 필요한 내용을 복사해 주세요.',
  'kasl.comment.write.needsList': '댓글 목록을 불러와야 댓글을 쓸 수 있습니다.',
  'kasl.comment.write.needsList.edit': '댓글 목록을 불러와야 수정한 내용을 저장할 수 있습니다.',
  'kasl.comment.write.kept.edit':
    '지금은 수정한 내용을 저장할 수 없습니다. 수정한 내용은 댓글 입력란에 그대로 있으니 필요한 내용을 복사해 주세요.',
  // 목록을 그리지 않는 자리에 남긴 답글·수정 폼이 어느 댓글의 것인지
  'kasl.comment.unlisted.reply':
    '{name}의 댓글({time} 등록)에 작성하던 답글입니다. 그 댓글은 지금 보이지 않습니다.',
  'kasl.comment.unlisted.edit':
    '{time}에 등록한 댓글을 수정하던 내용입니다. 그 댓글은 지금 보이지 않습니다.',
  'kasl.comment.unlisted.editSavable':
    '수정한 내용은 댓글 입력란에 그대로 있으며, 지금도 저장할 수 있습니다.',
  'kasl.comment.write.blocked.reply': '지금은 답글을 등록할 수 없습니다.',
  'kasl.comment.write.kept.reply':
    '작성한 내용은 답글 입력란에 그대로 있으니 필요한 내용을 복사해 주세요.',
  // 로그인이 끝나 등록할 수 없을 때: 까닭과 로그인 링크 뒤에 이어 적는다
  'kasl.comment.write.keptUntilLogin':
    '작성한 댓글은 댓글 입력란에 그대로 있습니다. 새 창에서 로그인한 뒤 이 화면으로 돌아와 [댓글 등록]을 눌러 주세요.',
  'kasl.comment.write.keptUntilLogin.reply':
    '작성한 답글은 답글 입력란에 그대로 있습니다. 새 창에서 로그인한 뒤 이 화면으로 돌아와 [답글 등록]을 눌러 주세요.',
  // 비회원이 쓰는 사이 회원만 쓸 수 있게 되었을 때: 까닭과 로그인 링크 뒤에 이어 적는다. 계정이 없는 사람도 있다
  'kasl.comment.write.membersOnly':
    '이 글에는 회원만 댓글을 쓸 수 있습니다. 회원으로 로그인하면 댓글을 쓸 수 있습니다.',
  'kasl.comment.write.keptForGuest':
    '작성한 댓글은 댓글 입력란에 그대로 있습니다. 회원이면 새 창에서 로그인한 뒤 이 화면으로 돌아와 [댓글 등록]을 눌러 주세요. 회원으로 로그인할 수 없으면 필요한 내용을 복사해 주세요.',
  'kasl.comment.write.keptForGuest.reply':
    '작성한 답글은 답글 입력란에 그대로 있습니다. 회원이면 새 창에서 로그인한 뒤 이 화면으로 돌아와 [답글 등록]을 눌러 주세요. 회원으로 로그인할 수 없으면 필요한 내용을 복사해 주세요.',
  // 회원이 바뀐 이용약관에 동의해야 등록할 수 있을 때: 까닭과 동의하는 화면의 링크 뒤에 이어 적는다
  'kasl.comment.terms.refused':
    '로그인한 회원이 바뀐 이용약관에 아직 동의하지 않아 댓글을 등록하지 못했습니다.',
  'kasl.comment.terms.refused.reply':
    '로그인한 회원이 바뀐 이용약관에 아직 동의하지 않아 답글을 등록하지 못했습니다.',
  'kasl.comment.write.keptUntilTerms':
    '작성한 댓글은 댓글 입력란에 그대로 있습니다. 새 창에서 바뀐 이용약관에 동의한 뒤 이 화면으로 돌아와 [댓글 등록]을 눌러 주세요.',
  'kasl.comment.write.keptUntilTerms.reply':
    '작성한 답글은 답글 입력란에 그대로 있습니다. 새 창에서 바뀐 이용약관에 동의한 뒤 이 화면으로 돌아와 [답글 등록]을 눌러 주세요.',
  // 댓글 수정이 같은 까닭으로 저장되지 않을 때
  'kasl.comment.terms.refused.edit':
    '로그인한 회원이 바뀐 이용약관에 아직 동의하지 않아 수정한 내용을 저장할 수 없습니다.',
  'kasl.comment.write.keptUntilTerms.edit':
    '수정한 내용은 댓글 입력란에 그대로 있습니다. 새 창에서 바뀐 이용약관에 동의한 뒤 이 화면으로 돌아와 [수정 내용 저장]을 눌러 주세요.',
  // 다시 로그인한 회원이 쓰던 회원과 같은지 아직 모를 때: 쓴 글 대신 보인다. 뒤에 동의하는 화면의 링크나 [다시 확인하기]가 붙는다
  'kasl.comment.write.concealed':
    '이 화면에서 작성하던 내용은 작성한 회원에게만 보입니다. 지금 로그인한 회원이 작성한 회원인지 아직 확인하지 못했습니다. 작성한 회원이면 새 창에서 바뀐 이용약관에 동의한 뒤 이 화면으로 돌아와 주세요. 작성하던 내용이 다시 보입니다.',
  'kasl.comment.write.concealed.checking':
    '이 화면에서 작성하던 내용은 작성한 회원에게만 보입니다. 지금 로그인한 회원이 작성한 회원인지 확인하는 중입니다. 작성한 회원이면 작성하던 내용이 다시 보입니다.',
  'kasl.comment.write.concealed.failed':
    '이 화면에서 작성하던 내용은 작성한 회원에게만 보입니다. 지금 로그인한 회원이 작성한 회원인지 확인하지 못했습니다. 작성한 회원이면 [다시 확인하기]를 눌러 주세요. 확인되면 작성하던 내용이 다시 보입니다.',
  'kasl.comment.write.concealed.retry': '다시 확인하기',
  // 가린 신고 대화상자의 제목: 누구의 댓글을 신고하던 중인지도 적지 않는다
  'kasl.comment.report.concealedTitle': '댓글 신고',
  // 회원으로 쓰는 사이 로그인이 끝났을 때. 뒤에 새 창으로 여는 "로그인" 링크가 붙는다
  'kasl.comment.signedOut.login': '로그인이 끝났습니다. 다시 로그인하면 댓글을 쓸 수 있습니다.',
  'kasl.comment.signedOut.choice':
    '로그인이 끝났습니다. 작성한 댓글은 댓글 입력란에 그대로 있습니다. 비회원으로 등록하려면 아래 [댓글 등록]을 눌러 닉네임과 비밀번호를 입력해 주세요. 회원으로 등록하려면 새 창에서 로그인한 뒤 이 화면으로 돌아와 [댓글 등록]을 눌러 주세요.',
  'kasl.comment.signedOut.choiceReply':
    '로그인이 끝났습니다. 작성한 답글은 답글 입력란에 그대로 있습니다. 비회원으로 등록하려면 아래 [답글 등록]을 눌러 닉네임과 비밀번호를 입력해 주세요. 회원으로 등록하려면 새 창에서 로그인한 뒤 이 화면으로 돌아와 [답글 등록]을 눌러 주세요.',
  'kasl.comment.signedOut.edit':
    '로그인이 끝나 수정한 내용을 저장할 수 없습니다. 수정한 내용은 댓글 입력란에 그대로 있습니다. 새 창에서 로그인한 뒤 이 화면으로 돌아와 [수정 내용 저장]을 눌러 주세요.',
  'kasl.comment.memberChanged':
    '다른 회원이 로그인하여, 앞서 로그인한 회원이 이 화면에서 작성하던 내용을 지웠습니다.',
  'kasl.comment.reply.parentGone':
    '답글을 작성하던 댓글이 지금은 목록에 보이지 않습니다. 작성한 답글은 답글 입력란에 그대로 있습니다. 답글이 등록되지 않으면 필요한 내용을 복사해 주세요.',
  'kasl.comment.discard.reply':
    '아직 등록하지 않은 답글이 있습니다. 답글 쓰기를 닫으면 답글 입력란에 작성한 내용이 지워집니다.',
  'kasl.comment.discard.edit':
    '아직 저장하지 않은 댓글 수정이 있습니다. 댓글 수정을 닫으면 수정한 내용이 지워지고, 댓글은 수정하기 전 그대로 남습니다.',
  'kasl.comment.discard.confirm': '지우고 닫기',
  'kasl.comment.emailRemove.title': '이메일 주소 삭제',
  'kasl.comment.emailRemove.lead':
    '댓글에 남긴 이메일 주소를 삭제합니다. 삭제하면 답글 알림과 이 댓글에 대한 조치 통지를 이메일로 받을 수 없고, 비밀번호를 잊었을 때 삭제 확인 링크도 받을 수 없습니다. 댓글은 그대로 남습니다.',
  'kasl.comment.emailRemove.confirm': '이 주소 삭제',
  'kasl.comment.emailRemove.done':
    '이메일 주소를 삭제했습니다. 이 댓글에 관한 이메일을 더 보내지 않습니다.',
  'kasl.comment.emailRemove.invalid':
    '링크가 맞지 않거나 더 이상 사용할 수 없습니다. 이메일의 링크를 다시 열어도 이 안내가 나오면 개인정보 열람·삭제 요구 화면에서 이메일 주소를 삭제해 달라고 요구해 주세요. 댓글까지 삭제하려면 댓글을 작성할 때 정한 비밀번호로 삭제할 수 있습니다.',
  'kasl.comment.noticeOff.title': '답글 알림 끄기',
  'kasl.comment.noticeOff.lead':
    '이메일의 링크로 연 댓글 하나의 답글 알림을 끕니다. 다른 댓글의 알림은 그대로 받습니다.',
  'kasl.comment.noticeOff.confirm': '이 댓글의 답글 알림 끄기',
  'kasl.comment.noticeOff.done':
    '이 댓글의 답글 알림을 껐습니다. 회원은 그 댓글에서 다시 켤 수 있고, 모든 댓글 알림은 로그인한 뒤 내 정보에서 끌 수 있습니다.',
  'kasl.comment.noticeOff.invalid':
    '링크가 맞지 않습니다. 가장 최근에 받은 알림 이메일의 링크를 열어 주세요. 회원은 로그인한 뒤 내 정보에서 끌 수 있습니다.',
  'kasl.comment.postNoticeOff.title': '댓글 알림 끄기',
  'kasl.comment.postNoticeOff.lead':
    '이메일의 링크로 연 글 하나의 댓글 알림을 끕니다. 다른 글의 알림은 그대로 받습니다.',
  'kasl.comment.postNoticeOff.confirm': '이 글의 댓글 알림 끄기',
  'kasl.comment.postNoticeOff.done':
    '이 글의 댓글 알림을 껐습니다. 그 글의 댓글 영역에서 다시 켤 수 있고, 모든 댓글 알림은 로그인한 뒤 내 정보에서 끌 수 있습니다.',
  'kasl.comment.postNoticeOff.invalid':
    '링크가 맞지 않습니다. 가장 최근에 받은 알림 이메일의 링크를 열어 주세요. 로그인한 뒤 내 정보에서 끌 수도 있습니다.',
  'kasl.comment.notice.commentOff': '이 댓글의 답글 알림을 껐습니다.',
  'kasl.comment.notice.commentOn': '이 댓글에 답글이 달리면 이메일로 알려 드립니다.',
  'kasl.comment.notice.post.on': '내가 쓴 글입니다. 새 댓글이 등록되면 이메일로 알려 드립니다.',
  'kasl.comment.notice.post.off': '내가 쓴 글입니다. 이 글의 댓글 알림을 꺼 두었습니다.',
  'kasl.comment.notice.post.turnOff': '이 글의 댓글 알림 끄기',
  'kasl.comment.notice.post.turnOn': '이 글의 댓글 알림 켜기',
  'kasl.comment.notice.postOff': '이 글의 댓글 알림을 껐습니다.',
  'kasl.comment.notice.postOn': '이 글에 새 댓글이 등록되면 이메일로 알려 드립니다.',
  'kasl.comment.notice.allOff':
    '내 정보에서 댓글 알림을 꺼 두어 이 글과 내 댓글의 알림을 보내지 않습니다.',
  'kasl.comment.mine.title': '내가 쓴 댓글',
  'kasl.comment.mine.empty': '쓴 댓글이 없습니다.',
  'kasl.comment.mine.unavailable': '볼 수 없는 글에 쓴 댓글',
  'kasl.comment.mine.reply': '답글',
  'kasl.comment.mine.state.PUBLISHED': '공개',
  'kasl.comment.mine.state.PENDING': '승인 대기',
  'kasl.comment.mine.state.HIDDEN': '관리자가 숨김',
  'kasl.comment.mine.state.BLOCKED': '사이트 운영자가 확인하는 동안 숨김 처리',
  'kasl.comment.mine.delete': '{when}에 쓴 댓글 삭제',
  'kasl.comment.mine.pageLabel': '내가 쓴 댓글 페이지',
  'kasl.comment.mine.pageAnnounce': '내가 쓴 댓글 {page}페이지',
  'kasl.comment.settings.title': '댓글 알림',
  'kasl.comment.settings.notice':
    '내 글에 댓글이 달리거나 내 댓글에 답글이 달리면 이메일로 알려 주기',
  'kasl.comment.settings.notice.help':
    '끄면 내 글과 댓글의 알림을 모두 보내지 않습니다. 글이나 댓글 하나의 알림만 끄려면 그 글·댓글의 화면이나 알림 이메일의 링크에서 끕니다. 한 시간 안의 댓글은 한 통으로 묶어 보내고 하루 10통을 넘기지 않습니다. 이메일에는 댓글의 내용을 넣지 않습니다.',
  'kasl.comment.settings.saved': '댓글 알림 설정을 저장했습니다.',
  'kasl.comment.placeholder.legal.ELECTION':
    '선거관리위원회의 요청으로 숨김 처리된 댓글입니다(공직선거법 제82조의4 제4항). 댓글을 쓴 분은 숨김 처리된 날부터 3일 안에 요청한 선거관리위원회에 이의신청할 수 있습니다(같은 조 제6항).',
  'kasl.comment.placeholder.legal.CANDIDATE':
    '후보자의 요청으로 숨김 처리된 댓글입니다(공직선거법 제82조의4 제4항).',
  'kasl.comment.placeholder.legal.KCC_ORDER':
    '방송미디어통신위원회의 명령으로 숨김 처리된 댓글입니다(정보통신망법 제44조의7).',
  'kasl.comment.placeholder.legal.KCSC_CORRECTION':
    '방송미디어통신심의위원회의 시정요구로 숨김 처리된 댓글입니다. 댓글을 쓴 분은 위원회에 이의신청할 수 있습니다(정보통신에 관한 심의규정 제17조).',
  'kasl.comment.placeholder.legal.EXPOSED_DATA':
    '개인정보가 드러나 있어 개인정보보호위원회 등의 요청으로 숨김 처리된 댓글입니다(개인정보 보호법 제34조의2).',
  'kasl.comment.placeholder.legal.COPYRIGHT_ORDER':
    '문화체육관광부장관의 명령으로 숨김 처리된 댓글입니다(저작권법 제133조의2).',
  'kasl.comment.placeholder.legal.COPYRIGHT_RECOMMENDATION':
    '한국저작권보호원의 시정권고에 따라 숨김 처리된 댓글입니다(저작권법 제133조의3).',
  'kasl.comment.placeholder.legal.COPYRIGHT_EMERGENCY':
    '문화체육관광부장관의 긴급차단 명령으로 숨김 처리된 댓글입니다(저작권법 제133조의4). 댓글을 쓴 분은 차단된 날부터 5일 안에 문화체육관광부장관에게 이의를 신청할 수 있습니다(같은 조 제3항).',
  'kasl.comment.placeholder.legal.COPYRIGHT_TAKEDOWN':
    '권리주장자의 요청으로 복제·전송을 중단한 댓글입니다(저작권법 제103조). 댓글을 쓴 분은 "저작권 보호 안내"에 적힌 방법으로 재개를 요청할 수 있습니다.',
  'kasl.comment.mine.state.LEGAL': '기관 요청 등으로 숨김 처리',
} as const;
