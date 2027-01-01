/** 이용약관의 관리자 화면. 화면 이름(`kasl.terms.title`)은 공개 사전의 것을 함께 쓴다 */
export const koTermsAdmin = {
  'kasl.admin.menuHint.terms':
    '회원 가입과 사이트 이용의 조건을 정한 이용약관을 작성하고 시행합니다.',
  'kasl.admin.menuHint.terms.guest':
    '방문자가 등록하는 게시물의 기준과 신고·조치 절차를 정한 이용약관을 작성하고 시행합니다.',
  'kasl.admin.menuHint.terms.buyers':
    '사이트에서 상품을 구매하는 조건과 청약철회·환급을 정한 이용약관을 작성하고 시행합니다.',
  'kasl.law.termsAct': '약관의 규제에 관한 법률',
  'kasl.terms.description':
    '회원으로 가입하는 사람에게 동의를 받는 이용약관을 버전 단위로 관리합니다. 시행한 버전은 수정할 수 없고, 변경하려면 새 버전을 만들어 시행합니다. 이용약관을 시행해야 회원 가입을 받습니다.',
  // 회원 없이 방문자의 게시물(비회원 댓글)만 받는 사이트의 문구는 뒤에 `.guest`, 회원과 비회원 댓글이 함께 있는 사이트의 문구는 `.both`다
  'kasl.terms.description.guest':
    '방문자가 등록하는 게시물의 이용약관을 버전 단위로 관리합니다. 시행한 버전은 수정할 수 없고, 변경하려면 새 버전을 만들어 시행합니다. 게시물을 조치하는 내용과 절차는 미리 약관에 밝혀야 하므로 이용약관을 시행해야 비회원 댓글을 받습니다.',
  'kasl.terms.description.both':
    '회원으로 가입하는 사람에게 동의를 받고 비회원이 작성한 댓글에도 적용하는 이용약관을 버전 단위로 관리합니다. 시행한 버전은 수정할 수 없고, 변경하려면 새 버전을 만들어 시행합니다. 이용약관을 시행해야 회원 가입과 비회원 댓글을 받습니다.',
  'kasl.terms.guestCommentsBlocked':
    '비회원 댓글을 활성화했지만, 비회원이 작성한 댓글을 다루는 이용약관이 시행 중이 아니라 지금은 비회원 댓글을 받지 않습니다. 비회원이 작성한 댓글의 조항을 추가한 버전을 시행하면 받습니다.',
  'kasl.terms.guestCommentsBlocked.guestsOnly':
    '비회원 댓글을 활성화했지만, 이용약관이 시행 중이 아니라 지금은 비회원 댓글을 받지 않습니다. 이용약관을 시행하면 받습니다.',
  'kasl.terms.versions': '버전 관리',
  'kasl.policy.kind.terms': '이용약관',
  'kasl.policy.kind.terms.help':
    '방문자에게 공개하고, 회원으로 가입하는 사람에게 동의를 받는 문서입니다. 변경할 때는 시행일까지 이용약관 화면에서 방문자와 회원에게 예고합니다. 7일 전부터 예고하기를 권장합니다. 회원에게 불리한 변경은 30일 전부터 예고해야 하고, 시행일 뒤 로그인한 회원에게 다시 동의를 받습니다.',
  'kasl.policy.kind.terms.help.guest':
    '방문자에게 공개하는 문서입니다. 이용약관을 변경할 때는 시행일을 며칠 뒤로 정합니다. 그날까지 이용약관 화면에서 방문자에게 변경을 예고합니다. 7일 전부터 예고하기를 권장합니다. 게시물을 등록하는 사람(작성자)에게 불리한 변경은 30일 전부터 예고해야 하고 그보다 이른 시행일은 정할 수 없습니다.',
  'kasl.terms.backToList': '이용약관 목록으로',
  'kasl.terms.enforce.firstDone':
    '이용약관 버전 {version}을(를) 시행하고 홈페이지에 공개했습니다. 가입을 열어 둔 사이트는 개인정보 처리방침도 시행 중이면 회원 가입을 받습니다.',
  'kasl.terms.enforce.firstDone.guest':
    '이용약관 버전 {version}을(를) 시행하고 홈페이지에 공개했습니다. 비회원 댓글을 사용하는 사이트는 개인정보 처리방침도 시행 중이면 비회원 댓글을 받습니다.',
  'kasl.terms.enforce.firstDone.both':
    '이용약관 버전 {version}을(를) 시행하고 홈페이지에 공개했습니다. 개인정보 처리방침도 시행 중이면 비회원 댓글을 받고, 가입을 열어 둔 사이트는 회원 가입도 받습니다.',
  'kasl.terms.flags.adverse.short': '불리한 변경',
  'kasl.terms.flags.adverse': '회원에게 불리한 변경이 있습니까?',
  'kasl.terms.flags.adverse.help':
    '회원의 권리를 줄이거나 의무·책임을 늘리는 변경입니다. "예"를 선택하면 시행일을 30일 뒤부터 정할 수 있고, 시행일 뒤 로그인한 회원에게 다시 동의를 받습니다. 판단하기 어려우면 "예"를 선택해 주세요.',
  'kasl.terms.flags.adverse.help.more':
    '예: 이용 제한 사유 추가, 게시물 이용 범위 확대, 사용하던 기능의 제한. 동의하지 않은 회원은 탈퇴하거나, 동의할 때까지 회원 기능을 사용할 수 없습니다. 법령이 변경되어 급한 경우에도 30일은 줄일 수 없습니다. 법령이 정한 것은 약관을 변경하기 전에도 법령대로 적용되므로, 급한 내용은 사이트의 공지로 회원에게 먼저 알리고 약관은 30일 뒤에 시행합니다.',
  'kasl.terms.flags.adverse.help.basis.article': '제12조 제1호',
  'kasl.terms.flags.adverse.help.basis.summary':
    '변경을 회원에게 알리기만 하고, 회원이 거부하지 않으면 동의한 것으로 보는 조항은 무효가 될 수 있습니다. 그래서 회원에게 불리한 변경은 다시 동의를 받습니다.',
  'kasl.terms.flags.adverse.yes': '예, 불리한 변경이 있습니다',
  'kasl.terms.flags.adverse.no': '아니요(오탈자, 연락처, 회원에게 유리한 변경, 법령 문구 반영)',
  'kasl.terms.flags.adverse.required': '회원에게 불리한 변경이 있는지 선택해 주세요.',
  'kasl.terms.flags.adverse.guest': '작성자에게 불리한 변경이 있습니까?',
  'kasl.terms.flags.adverse.help.guest':
    '게시물을 등록하는 사람(작성자)의 권리를 줄이거나 의무·책임을 늘리는 변경입니다. "예"를 선택하면 시행일을 30일 뒤부터 정할 수 있습니다. 판단하기 어려우면 "예"를 선택해 주세요.',
  'kasl.terms.flags.adverse.help.more.guest':
    '예: 하지 않아야 할 일의 추가, 게시물 이용 범위 확대, 게시물 작성 제한의 강화. 초안의 약관 변경 조항이 작성자에게 불리한 변경을 30일 전부터 알린다고 정하고 있어, 법령이 변경되어 급한 경우에도 30일은 줄일 수 없습니다. 법령이 정한 것은 약관을 변경하기 전에도 법령대로 적용되므로, 급한 내용은 사이트의 공지로 방문자에게 먼저 알리고 약관은 30일 뒤에 시행합니다.',
  'kasl.terms.flags.adverse.no.guest':
    '아니요(오탈자, 연락처, 작성자에게 유리한 변경, 법령 문구 반영)',
  'kasl.terms.flags.adverse.required.guest': '작성자에게 불리한 변경이 있는지 선택해 주세요.',
  'kasl.terms.enforce.date.help.guest':
    '작성자에게 불리한 변경이 있는지 먼저 선택하면 권장하는 시행일이 채워집니다.',
  'kasl.terms.enforce.date.helpAdverse.guest':
    '작성자에게 불리한 변경은 30일 전부터 이용약관 화면에 예고해야 합니다. {date}부터 정할 수 있습니다.',
  'kasl.terms.enforce.adverseNotice.guest':
    '작성자에게 불리한 변경은 시행일 30일 전부터 이용약관 화면에 예고해야 합니다. 시행일을 {date} 이후로 정해 주세요.',
  'kasl.terms.badge.adverse.guest': '작성자에게 불리한 변경',
  'kasl.policy.kind.terms.help.both':
    '방문자에게 공개하고, 회원으로 가입하는 사람에게 동의를 받는 문서입니다. 비회원이 작성한 댓글에도 적용합니다. 변경할 때는 시행일까지 이용약관 화면에서 방문자와 회원에게 예고합니다. 7일 전부터 예고하기를 권장합니다. 회원이나 비회원에게 불리한 변경은 30일 전부터 예고해야 하고, 시행일 뒤 로그인한 회원에게 다시 동의를 받습니다.',
  'kasl.terms.flags.adverse.both': '회원이나 비회원에게 불리한 변경이 있습니까?',
  'kasl.terms.flags.adverse.help.both':
    '회원이나 댓글을 작성하는 비회원의 권리를 줄이거나 의무·책임을 늘리는 변경입니다. 어느 한쪽에만 불리해도 "예"를 선택합니다. "예"를 선택하면 시행일을 30일 뒤부터 정할 수 있고, 시행일 뒤 로그인한 회원에게 다시 동의를 받습니다. 판단하기 어려우면 "예"를 선택해 주세요.',
  'kasl.terms.flags.adverse.help.more.both':
    '예: 이용 제한 사유 추가, 게시물 이용 범위 확대, 비회원의 댓글 작성 제한 강화, 사용하던 기능의 제한. 동의하지 않은 회원은 탈퇴하거나, 동의할 때까지 회원 기능을 사용할 수 없습니다. 비회원에게는 동의를 받지 않고 시행일부터 적용합니다. 법령이 변경되어 급한 경우에도 30일은 줄일 수 없습니다. 법령이 정한 것은 약관을 변경하기 전에도 법령대로 적용되므로, 급한 내용은 사이트의 공지로 회원과 방문자에게 먼저 알리고 약관은 30일 뒤에 시행합니다.',
  'kasl.terms.flags.adverse.no.both':
    '아니요(오탈자, 연락처, 회원과 비회원에게 유리한 변경, 법령 문구 반영)',
  'kasl.terms.flags.adverse.required.both':
    '회원이나 비회원에게 불리한 변경이 있는지 선택해 주세요.',
  'kasl.terms.enforce.date.help.both':
    '회원이나 비회원에게 불리한 변경이 있는지 먼저 선택하면 권장하는 시행일이 채워집니다.',
  'kasl.terms.enforce.date.helpAdverse.both':
    '회원이나 비회원에게 불리한 변경은 30일 전부터 이용약관 화면에 예고해야 합니다. {date}부터 정할 수 있습니다.',
  'kasl.terms.enforce.adverseNotice.both':
    '회원이나 비회원에게 불리한 변경은 시행일 30일 전부터 이용약관 화면에 예고해야 합니다. 시행일을 {date} 이후로 정해 주세요.',
  'kasl.terms.badge.adverse.both': '회원이나 비회원에게 불리한 변경',
  // 회원도 게시물도 없이 물건이나 유료 서비스를 파는 사이트의 문구는 뒤에 `.buyers`다
  'kasl.terms.description.buyers':
    '사이트에서 상품을 구매하는 조건을 정한 이용약관을 버전 단위로 관리합니다. 시행한 버전은 수정할 수 없고, 변경하려면 새 버전을 만들어 시행합니다. 물건이나 유료 서비스를 판매하는 사이트는 구매자가 이용약관을 처음 화면에서 볼 수 있게 해야 합니다.',
  'kasl.policy.kind.terms.help.buyers':
    '방문자에게 공개하는 문서입니다. 변경할 때는 시행일을 며칠 뒤로 정합니다. 그날까지 이용약관 화면에서 방문자에게 변경을 예고합니다. 7일 전부터 예고하기를 권장합니다. 구매자에게 불리한 변경은 30일 전부터 예고해야 하고 그보다 이른 시행일은 정할 수 없습니다.',
  'kasl.terms.enforce.firstDone.buyers':
    '이용약관 버전 {version}을(를) 시행하고 홈페이지에 공개했습니다.',
  'kasl.terms.flags.adverse.buyers': '구매자에게 불리한 변경이 있습니까?',
  'kasl.terms.flags.adverse.help.buyers':
    '구매자의 권리를 줄이거나 의무·책임을 늘리는 변경입니다. "예"를 선택하면 시행일을 30일 뒤부터 정할 수 있습니다. 판단하기 어려우면 "예"를 선택해 주세요.',
  'kasl.terms.flags.adverse.help.more.buyers':
    '예: 7일보다 길게 약속한 청약철회 기간의 단축, 구매자가 부담하는 비용의 추가. 초안의 약관 변경 조항이 구매자에게 불리한 변경을 30일 전부터 알린다고 정하고 있어, 법령이 변경되어 급한 경우에도 30일은 줄일 수 없습니다. 이미 주문한 구매자에게는 주문할 때의 약관을 적용합니다. 법령이 정한 것은 약관을 변경하기 전에도 법령대로 적용되므로, 급한 내용은 사이트에 먼저 알리고 약관은 30일 뒤에 시행합니다.',
  'kasl.terms.flags.adverse.no.buyers':
    '아니요(오탈자, 연락처, 구매자에게 유리한 변경, 법령 문구 반영)',
  'kasl.terms.flags.adverse.required.buyers': '구매자에게 불리한 변경이 있는지 선택해 주세요.',
  'kasl.terms.enforce.date.help.buyers':
    '구매자에게 불리한 변경이 있는지 먼저 선택하면 권장하는 시행일이 채워집니다.',
  'kasl.terms.enforce.date.helpAdverse.buyers':
    '구매자에게 불리한 변경은 30일 전부터 이용약관 화면에 예고해야 합니다. {date}부터 정할 수 있습니다.',
  'kasl.terms.enforce.adverseNotice.buyers':
    '구매자에게 불리한 변경은 시행일 30일 전부터 이용약관 화면에 예고해야 합니다. 시행일을 {date} 이후로 정해 주세요.',
  'kasl.terms.badge.adverse.buyers': '구매자에게 불리한 변경',
  'kasl.terms.enforce.date.help':
    '회원에게 불리한 변경이 있는지 먼저 선택하면 권장하는 시행일이 채워집니다.',
  'kasl.terms.enforce.early':
    '이용약관을 변경할 때는 {recommended}일 전에 이용약관 화면에 예고하기를 권장합니다. 현재 시행일은 {days}일 뒤입니다. 그대로 시행하려면 사유를 입력해 주세요.',
  'kasl.terms.enforce.date.helpAdverse':
    '회원에게 불리한 변경은 30일 전부터 이용약관 화면에 예고해야 합니다. {date}부터 정할 수 있습니다.',
  'kasl.terms.enforce.adverseNotice':
    '회원에게 불리한 변경은 시행일 30일 전부터 이용약관 화면에 예고해야 합니다. 시행일을 {date} 이후로 정해 주세요.',
  'kasl.terms.enforce.scheduled':
    '버전 {version}을(를) {date}에 시행하도록 예약했습니다. 그날까지 이용약관 화면에 변경 예고가 표시됩니다. 사이트에 공지를 등록하는 곳이 있으면 그곳에도 변경을 알려 주세요.',
  'kasl.terms.enforce.read.help':
    '신고 처리, 이용 제한, 탈퇴 등 약관에 기재한 절차를 사이트 운영자가 실제로 하는 일과 비교해 확인합니다. 임시조치한 게시물과 가린 게시물은 운영자가 30일 안에 삭제하거나 다시 표시하도록 정해야 합니다. 기한이 지나도 자동으로 풀리지 않습니다. 점검과 서비스 종료를 회원에게 미리 알릴 자리(공지 등)가 사이트에 있는지도 확인합니다.',
  'kasl.terms.enforce.read.help.guest':
    '신고 처리, 게시물 조치, 문의와 이의를 받는 연락처 등 약관에 기재한 절차를 사이트 운영자가 실제로 하는 일과 비교해 확인합니다. 임시조치한 게시물과 가린 게시물은 운영자가 30일 안에 삭제하거나 다시 표시하도록 정해야 합니다. 기한이 지나도 자동으로 풀리지 않습니다.',
  'kasl.terms.enforce.result.first':
    '[시행]을 누르면 이 약관이 바로 방문자에게 공개되고, 그때부터 회원으로 가입하는 사람에게 이 약관의 동의를 받습니다. 시행한 버전은 수정하거나 삭제할 수 없습니다.',
  'kasl.terms.enforce.result.first.guest':
    '[시행]을 누르면 이 약관이 바로 방문자에게 공개되고, 그때부터 게시물을 등록하는 방문자에게 적용합니다. 시행한 버전은 수정하거나 삭제할 수 없습니다.',
  'kasl.terms.enforce.result.first.both':
    '[시행]을 누르면 이 약관이 바로 방문자에게 공개되고, 그때부터 회원으로 가입하는 사람에게 이 약관의 동의를 받고 댓글을 작성하는 비회원에게도 적용합니다. 시행한 버전은 수정하거나 삭제할 수 없습니다.',
  'kasl.terms.enforce.result.now':
    '[시행]을 누르면 이 약관이 바로 방문자에게 공개되고 회원과 새로 가입하는 사람에게 적용됩니다. 시행 중이던 버전은 이전 버전이 됩니다. 시행한 버전은 수정하거나 삭제할 수 없습니다.',
  'kasl.terms.enforce.result.now.guest':
    '[시행]을 누르면 이 약관이 바로 방문자에게 공개되고 게시물을 등록하는 방문자에게 적용됩니다. 시행 중이던 버전은 이전 버전이 됩니다. 시행한 버전은 수정하거나 삭제할 수 없습니다.',
  'kasl.terms.enforce.result.now.both':
    '[시행]을 누르면 이 약관이 바로 방문자에게 공개되고 회원, 새로 가입하는 사람, 댓글을 작성하는 비회원에게 적용됩니다. 시행 중이던 버전은 이전 버전이 됩니다. 시행한 버전은 수정하거나 삭제할 수 없습니다.',
  'kasl.terms.enforce.result.later':
    '[시행 예약]을 누르면 방문자에게 {date}에 시행한다고 미리 알리고, 그날 0시부터 회원과 새로 가입하는 사람에게 적용합니다. 그날 전에는 관리자가 예약을 취소해 초안으로 되돌릴 수 있습니다.',
  'kasl.terms.enforce.result.later.guest':
    '[시행 예약]을 누르면 방문자에게 {date}에 시행한다고 미리 알리고, 그날 0시부터 게시물을 등록하는 방문자에게 적용합니다. 그날 전에는 관리자가 예약을 취소해 초안으로 되돌릴 수 있습니다.',
  'kasl.terms.enforce.result.later.both':
    '[시행 예약]을 누르면 방문자에게 {date}에 시행한다고 미리 알리고, 그날 0시부터 회원, 새로 가입하는 사람, 댓글을 작성하는 비회원에게 적용합니다. 그날 전에는 관리자가 예약을 취소해 초안으로 되돌릴 수 있습니다.',
  'kasl.terms.enforce.read.help.buyers':
    '주문을 받아들인다고 알리는 방법, 상품의 공급, 청약철회와 환급, 문의를 받는 연락처 등 약관에 기재한 절차를 사이트 운영자가 실제로 하는 일과 비교해 확인합니다. 청약철회와 환급은 법이 정한 것보다 구매자에게 불리하게 수정할 수 없습니다. 불리하게 수정한 조항은 효력이 없습니다.',
  'kasl.terms.enforce.result.first.buyers':
    '[시행]을 누르면 이 약관이 바로 방문자에게 공개되고, 그때부터 상품을 주문하는 구매자에게 적용합니다. 시행한 버전은 수정하거나 삭제할 수 없습니다.',
  'kasl.terms.enforce.result.now.buyers':
    '[시행]을 누르면 이 약관이 바로 방문자에게 공개되고 그때부터 상품을 주문하는 구매자에게 적용됩니다. 시행 중이던 버전은 이전 버전이 됩니다. 시행한 버전은 수정하거나 삭제할 수 없습니다.',
  'kasl.terms.enforce.result.later.buyers':
    '[시행 예약]을 누르면 방문자에게 {date}에 시행한다고 미리 알리고, 그날 0시부터 상품을 주문하는 구매자에게 적용합니다. 그날 전에는 관리자가 예약을 취소해 초안으로 되돌릴 수 있습니다.',
  'kasl.terms.contactsFirst':
    '초안을 만들기 전에 사이트 설정에서 {items}을(를) 먼저 입력해 주세요. 초안 작성 도우미로 이용약관의 초안을 만들려면 꼭 필요한 값입니다.',
  'kasl.terms.badge.adverse': '회원에게 불리한 변경',
  'kasl.policy.checklist.item.terms-measures': '게시물 조치의 내용과 절차',
  'kasl.policy.checklist.item.terms-measures.article': '제44조의2 제5항, 제44조의3 제2항',
  'kasl.policy.checklist.item.terms-measures.summary':
    '사생활 침해나 명예훼손 등 권리를 침해하는 글의 삭제·임시조치에 관한 내용과 절차를 미리 약관에 구체적으로 밝혀야 합니다.',
  'kasl.policy.checklist.item.terms-restriction': '이용 제한의 사유와 절차',
  'kasl.policy.checklist.item.terms-restriction.article': '제9조',
  'kasl.policy.checklist.item.terms-restriction.summary':
    '법률에 없는 해지 권한을 운영자에게 주거나 해지하는 요건을 가볍게 하여 회원에게 부당하게 불이익을 줄 수 있는 조항은 무효입니다. 그래서 사유와 절차를 구체적으로 입력합니다.',
  'kasl.policy.checklist.item.terms-important': '회원에게 중요한 내용의 표시',
  'kasl.policy.checklist.item.terms-important.article': '제3조 제1항·제3항',
  'kasl.policy.checklist.item.terms-important.summary':
    '약관의 중요한 내용은 부호, 색, 굵고 큰 글자 등으로 알아보기 쉽게 표시하고, 회원이 이해할 수 있게 설명해야 합니다.',
  'kasl.policy.checklist.item.terms-guest-important': '작성자에게 중요한 내용의 표시',
  'kasl.policy.checklist.item.terms-guest-important.article': '제3조 제1항·제3항',
  'kasl.policy.checklist.item.terms-guest-important.summary':
    '약관의 중요한 내용은 부호, 색, 굵고 큰 글자 등으로 알아보기 쉽게 표시하고, 작성자가 이해할 수 있게 설명해야 합니다.',
  'kasl.policy.checklist.item.terms-buyer-important': '구매자에게 중요한 내용의 표시',
  'kasl.policy.checklist.item.terms-buyer-important.article': '제3조 제1항·제3항',
  'kasl.policy.checklist.item.terms-buyer-important.summary':
    '약관의 중요한 내용은 부호, 색, 굵고 큰 글자 등으로 알아보기 쉽게 표시하고, 구매자가 이해할 수 있게 설명해야 합니다.',
  'kasl.policy.checklist.item.terms-no-deemed-consent':
    '회원이 거부하지 않으면 동의한 것으로 보는 조항',
  'kasl.policy.checklist.item.terms-no-deemed-consent.article': '제12조 제1호',
  'kasl.policy.checklist.item.terms-no-deemed-consent.summary':
    '회원이 어떤 행동을 하거나 하지 않으면 뜻을 밝힌 것으로 보는 조항은 무효입니다. 충분한 기간 안에 뜻을 밝히지 않으면 그렇게 본다고 따로 분명하게 알린 경우 등은 예외입니다. 초안은 이 예외를 적용하지 않고 회원에게 동의를 받습니다.',
} as const;
