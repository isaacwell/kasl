import { defineMessages } from '../../i18n/dictionary.ts';

/** 콘텐츠 관리 부품(본문 칸, 공개 상태, 미리보기, 목록·편집 레이아웃)과 휴지통 화면의 문구(한국어). `ko.ts`가 합친다. */
export const koContent = defineMessages({
  // 날짜와 시각을 함께 받는 칸(DateTimeField)
  'kasl.dateTime.date': '날짜',
  'kasl.dateTime.time': '시각',
  'kasl.dateTime.date.required': '날짜를 입력해 주세요.',
  'kasl.dateTime.time.required': '시각을 입력해 주세요.',
  'kasl.dateTime.date.partial': '날짜를 연·월·일까지 모두 입력해 주세요.',
  'kasl.dateTime.time.partial':
    '시각을 끝까지 입력해 주세요. 입력란에 오전·오후가 있으면 그것도 입력해야 합니다.',
  'kasl.dateTime.now': '지금',
  'kasl.dateTime.nowOf': '{label}에 지금 일시 입력',
  'kasl.dateTime.nowFilled': '{label}: {at}. 입력했습니다.',
  // 수 입력 칸 옆의 단위
  'kasl.unit.people': '명',
  'kasl.unit.days': '일',
  'kasl.content.working': '처리하는 중입니다.',

  // 목록의 언어 열과 언어 필터 (사이트 언어가 둘 이상이거나 꺼진 언어의 글이 있을 때만)
  'kasl.content.locale.column': '언어',
  'kasl.content.locale.filter': '언어',
  'kasl.content.locale.all': '모든 언어',
  'kasl.content.locale.disabled': '{language}(사용하지 않는 언어)',
  'kasl.content.locale.disabledHelp':
    '사용하지 않는 언어는 사이트 언어 목록에서 제외된 언어입니다. 그 언어의 글은 방문자에게 표시되지 않지만 삭제되지 않고 남아 있습니다. 다시 표시하려면 운영 담당자에게 사이트 언어 목록에 그 언어를 추가해 달라고 요청합니다.',

  // 본문 칸
  'kasl.content.body.noImageToDescribe':
    '본문에는 설명이 필요한 이미지가 없습니다. 대표 이미지 같은 다른 이미지 항목을 확인해 주세요.',

  // 공개 상태
  'kasl.content.publish.heading': '공개 상태',
  'kasl.content.publish.draftNote': '아직 방문자에게 표시되지 않습니다.',
  'kasl.content.publish.hiddenNote':
    '공개를 내린 글입니다. 방문자에게 표시되지 않습니다. 이미 본 사람의 브라우저에는 이미지가 최대 1일, 이미 공유된 링크의 미리보기와 검색 결과에는 한동안 더 남을 수 있습니다. 급히 없애야 하면 카카오톡이나 검색엔진 등 그 서비스에 삭제를 요청해 주세요.',
  'kasl.content.publish.publishedAt': '게시 시각 {at}',
  'kasl.content.publish.scheduledAt': '예약 시각 {at}',
  'kasl.content.publish.noPermission': '공개 상태를 변경할 권한이 없습니다.',
  'kasl.content.publish.saveFirst':
    '저장하지 않은 변경이 있습니다. 먼저 저장한 뒤 공개 상태를 변경해 주세요.',
  'kasl.content.publish.action.publish': '공개',
  'kasl.content.publish.action.publishNow': '지금 공개',
  'kasl.content.publish.action.republish': '다시 공개',
  'kasl.content.publish.action.schedule': '예약 공개',
  'kasl.content.publish.action.reschedule': '예약 시각 변경',
  'kasl.content.publish.action.unschedule': '예약 취소',
  'kasl.content.publish.action.hide': '숨김으로 변경',
  'kasl.content.publish.action.toDraft': '임시 저장 상태로 되돌리기',
  'kasl.content.publish.done.published': '공개했습니다. 방문자에게 표시됩니다.',
  'kasl.content.publish.viewPublic': '공개 화면에서 보기',
  'kasl.content.publish.viewPublic.newWindow': '공개 화면에서 보기 (새 창)',
  'kasl.content.publish.done.scheduled': '{at}에 공개하도록 예약했습니다.',
  'kasl.content.publish.done.hidden': '숨김으로 변경했습니다. 방문자에게 표시되지 않습니다.',
  'kasl.content.publish.done.unscheduled': '예약을 취소했습니다. 임시 저장 상태입니다.',
  'kasl.content.publish.done.draft': '임시 저장 상태로 되돌렸습니다. 방문자에게 표시되지 않습니다.',
  'kasl.content.publish.missingDescriptions':
    '설명이 필요한 이미지 {count}개가 있습니다. 설명을 채워야 공개할 수 있습니다.',
  'kasl.content.publish.descriptionRequired':
    '설명이 필요한 이미지 {count}개가 있어 공개하지 못했습니다. 이미지 설명을 채우고 저장한 뒤 다시 공개해 주세요.',
  'kasl.content.publish.descriptionRequired.unknown':
    '설명이 필요한 이미지가 있어 공개할 수 없습니다. 이미지 설명을 채우고 저장한 뒤 다시 시도해 주세요.',
  'kasl.content.publish.goToImages': '해당 이미지로 이동',
  'kasl.content.publish.schedule.legend': '예약 공개 시각',
  'kasl.content.publish.schedule.help':
    '그 시각에 자동으로 공개됩니다. 그때 설명이 필요한 이미지가 남아 있으면 공개되지 않습니다.',
  'kasl.content.publish.schedule.submit': '예약하기',
  'kasl.content.publish.schedule.dateRequired': '공개할 날짜를 입력해 주세요.',
  'kasl.content.publish.schedule.timeRequired': '공개할 시각을 입력해 주세요.',
  'kasl.content.publish.schedule.invalid':
    '없는 날짜입니다. 날짜를 다시 확인해 주세요. (예: 2026-12-01)',
  'kasl.content.publish.schedule.past': '이미 지난 시각입니다. 지금보다 뒤의 시각을 입력해 주세요.',

  // 다른 관리자가 먼저 고쳤을 때
  'kasl.content.conflict.title': '다른 관리자가 먼저 수정했습니다.',
  'kasl.content.conflict.body':
    '현재 내용으로는 저장하거나 상태를 변경할 수 없습니다. 최신 내용을 다시 불러오면 이 화면에 입력한 내용은 사라지니, 필요한 내용은 먼저 복사해 주세요.',
  // 저장 버튼 아래 상태 줄에서 이유 뒤에 붙는다
  'kasl.content.conflict.status':
    '화면 위쪽의 [최신 내용 다시 불러오기]를 누르면 다시 저장할 수 있습니다. 이 화면에 입력한 내용은 사라지니, 필요한 내용은 먼저 복사해 주세요.',
  'kasl.content.conflict.reload': '최신 내용 다시 불러오기',

  // 나가기 경고
  'kasl.content.leave.title': '저장하지 않은 변경이 있습니다',
  'kasl.content.leave.body': '이 화면에서 나가면 입력한 내용이 사라집니다.',
  'kasl.content.leave.confirm': '저장하지 않고 나가기',
  'kasl.content.leave.cancel': '계속 편집',

  // 편집 화면 배치·요약 줄·저장하고 공개, 저장 줄
  'kasl.content.layout.aside': '게시 설정',
  'kasl.content.summary.status': '상태',
  'kasl.content.summary.new': '새 글(아직 저장하지 않음)',
  'kasl.content.summary.language': '언어',
  'kasl.content.summary.savedAt': '마지막 저장',
  'kasl.content.save.andPublish': '저장하고 공개',
  'kasl.content.save.savedAndPublished': '{time}에 저장하고 공개했습니다.',
  'kasl.content.save.savedNotPublished': '저장했지만 공개하지 못했습니다. {reason}',
  'kasl.content.save.backToList': '목록으로',
  'kasl.content.save.backToDetail': '상세 화면으로',
  'kasl.content.save.backToOriginal': '원문으로',
  'kasl.content.save.action': '저장',
  'kasl.content.save.saving': '저장하는 중입니다.',
  'kasl.content.save.noPermission': '수정 권한이 없어 저장할 수 없습니다.',
  'kasl.content.save.publishedNeedsDescription':
    '공개 중인 글에는 설명이 끝나지 않은 이미지를 추가할 수 없습니다. 설명을 입력하거나, 글을 임시 저장 상태로 되돌린 뒤 설명을 요청해 주세요.',
  'kasl.content.save.publishedNeedsDescription.count':
    '공개 중인 글에는 설명을 요청한 이미지({count}개)를 추가할 수 없어 저장하지 못했습니다. 설명을 입력하거나, 글을 임시 저장 상태로 되돌린 뒤 설명을 요청해 주세요.',

  // 휴지통으로 옮기기
  'kasl.content.trash.title': '휴지통으로 이동',
  'kasl.content.trash.body':
    '"{name}"을(를) 휴지통으로 이동합니다. 공개 중이면 공개가 내려갑니다. 휴지통에서 복구할 수 있고, 보관 기간이 지나면 영구 삭제됩니다.',
  'kasl.content.trash.confirm': '휴지통으로 이동',

  // 순서 저장
  'kasl.content.reorder.failed': '순서를 저장하지 못해 원래 순서로 되돌렸습니다.',
  // 서버의 이유가 없을 때의 이유, 화면이 한 일
  'kasl.content.reorder.stale': '다른 곳에서 항목을 추가하거나 삭제했습니다.',
  'kasl.content.reorder.reloaded': '목록을 다시 불러왔으니 확인한 뒤 다시 이동해 주세요.',

  // 목록
  'kasl.content.list.search': '검색',

  // 첨부 파일, 이미지 자리
  'kasl.content.attachments.listLabel': '{label} 순서',
  'kasl.content.attachments.loadingRule': '{label} 항목을 불러오는 중',
  'kasl.content.attachments.ruleError': '{label} 항목을 불러오지 못했습니다',
  'kasl.content.attachments.unknownRule':
    '{label}: 문서 규칙 "{place}"의 정의가 없어 파일을 업로드할 수 없습니다. 운영 담당자에게 알려 주세요.',
  'kasl.content.image.loadingSlot': '{label} 항목을 불러오는 중',
  'kasl.content.image.slotError': '{label} 항목을 불러오지 못했습니다',
  'kasl.content.image.unknownSlot':
    '{label}: 이미지 슬롯 "{slot}"의 정의가 없어 이미지를 업로드할 수 없습니다. 운영 담당자에게 알려 주세요.',
  'kasl.content.image.unavailable':
    '지금은 이미지 처리 기능을 사용할 수 없어 새 이미지를 업로드하지 못할 수 있습니다. 계속되면 운영 담당자에게 알려 주세요.',

  // 미리보기
  'kasl.content.preview.label': '미리 보기',
  'kasl.content.preview.body': '방문자에게 표시될 모습입니다. 이 화면은 관리자에게만 표시됩니다.',
  'kasl.content.preview.note.draft': '지금은 임시 저장 상태라 방문자에게 표시되지 않습니다.',
  'kasl.content.preview.note.scheduled':
    '지금은 예약 상태라 예약 시각 전에는 방문자에게 표시되지 않습니다.',
  'kasl.content.preview.note.published': '지금 공개 중입니다. 저장한 내용이 방문자에게 표시됩니다.',
  'kasl.content.preview.note.hidden': '지금은 숨김 상태라 방문자에게 표시되지 않습니다.',
  'kasl.content.preview.expiry':
    '이미지와 첨부 파일의 주소는 잠시만 사용할 수 있는 임시 주소입니다(약 10분). 이미지가 표시되지 않거나 파일이 열리지 않으면 새로 고침해 주세요.',
  'kasl.content.preview.back': '편집 화면으로 돌아가기',
  'kasl.content.preview.refresh': '미리 보기 새로 고침',
  'kasl.content.preview.attachments': '첨부 파일',

  // 휴지통 화면
  'kasl.trash.title': '휴지통',
  'kasl.trash.description':
    '삭제한 글이 모이는 곳입니다. 삭제 권한이 있는 종류의 글만 표시됩니다. 영구 삭제 예정일이 지나면 자동으로 영구 삭제됩니다.',
  'kasl.trash.caption': '휴지통의 글',
  'kasl.trash.summary': '모두 {total}건. 최근에 삭제한 글부터 표시됩니다.',
  'kasl.trash.column.title': '제목',
  'kasl.trash.column.type': '종류',
  'kasl.trash.column.deletedBy': '삭제한 사람',
  'kasl.trash.column.deletedAt': '삭제 시각',
  'kasl.trash.column.purgeAt': '영구 삭제 예정일',
  'kasl.trash.deletedBy.unknown': '알 수 없음',
  'kasl.trash.deletedBy.me': '{name} (나)',
  'kasl.trash.deletedBy.admin': '관리자 #{id}',
  'kasl.trash.filter.label': '종류',
  'kasl.trash.filter.all': '전체',
  'kasl.trash.filter.option': '{label} ({count}건)',
  'kasl.trash.filter.showAll': '전체 종류 보기',
  'kasl.trash.filter.showAllLocales': '모든 언어 보기',
  'kasl.trash.empty': '휴지통이 비어 있습니다',
  'kasl.trash.emptyBody': '글을 삭제하면 여기로 이동되고, 보관 기간 동안 복구할 수 있습니다.',
  'kasl.trash.emptyType': '휴지통에 "{typeName}" 종류의 글이 없습니다',
  'kasl.trash.emptyLocale': '휴지통에 {language} 글이 없습니다',
  'kasl.trash.restore.action': '복구',
  'kasl.trash.restore.done': '"{title}"을(를) 복구했습니다. 아직 공개되지 않은 상태입니다.',
  // 공개 상태가 없는 종류(팝업존, 배너, 댓글 등): 복구하면 바로 다시 보일 수 있다
  'kasl.trash.restore.body.live':
    '"{title}"을(를) 복구합니다. 이 종류는 공개·비공개 상태가 없어, 복구하면 삭제하기 전처럼 방문자에게 다시 표시됩니다. 게시 기간이 있는 글은 그 기간 안일 때 표시됩니다.',
  'kasl.trash.restore.done.live':
    '"{title}"을(를) 복구했습니다. 방문자에게 다시 표시될 수 있습니다.',
  'kasl.trash.restore.conflict':
    '글 주소처럼 겹치면 안 되는 값을 다른 글이 이미 사용하고 있어 복구할 수 없습니다.',
  'kasl.trash.restore.doneWithSlug':
    '"{title}"을(를) 글 주소 {slug}(으)로 복구했습니다. 아직 공개되지 않은 상태입니다.',
  'kasl.trash.restore.doneWithSlug.live':
    '"{title}"을(를) 글 주소 {slug}(으)로 복구했습니다. 방문자에게 다시 표시될 수 있습니다.',
  'kasl.trash.slug.title': '글 주소를 변경해 복구',
  'kasl.trash.slug.body':
    '"{title}"이(가) 사용하던 글 주소({slug})를 다른 글이 사용하고 있어 그대로는 복구할 수 없습니다. 다른 글 주소를 입력하면 그 주소로 복구합니다.',
  'kasl.trash.slug.bodyUnknown':
    '"{title}"이(가) 사용하던 글 주소를 다른 글이 사용하고 있어 그대로는 복구할 수 없습니다. 다른 글 주소를 입력하면 그 주소로 복구합니다.',
  'kasl.trash.slug.label': '복구할 글 주소(영문)',
  'kasl.trash.slug.help':
    '영문 소문자와 숫자, 그 사이의 하이픈(-)으로 100자까지 입력합니다. 예: notice-2',
  'kasl.trash.slug.confirm': '이 주소로 복구',
  'kasl.trash.slug.required': '복구할 글 주소를 입력해 주세요.',
  'kasl.trash.slug.invalid':
    '글 주소는 영문 소문자와 숫자, 그 사이의 하이픈(-)으로 100자까지 입력해 주세요.',
  'kasl.trash.slug.taken': '{slug}도 다른 글이 사용하고 있습니다. 다른 글 주소를 입력해 주세요.',
  'kasl.trash.purge.action': '영구 삭제',
  'kasl.trash.purge.body':
    '"{title}"을(를) 영구 삭제합니다. 연결된 파일도 함께 삭제되며 되돌릴 수 없습니다. 이미 본 사람의 브라우저에는 이미지가 최대 1일 더 남을 수 있습니다.',
  'kasl.trash.purge.done': '"{title}"을(를) 영구 삭제했습니다.',
  'kasl.trash.purge.held':
    '"{title}" 또는 그 글에 달린 댓글에 처리 중인 신고가 있어 내용을 남겨 뒀습니다. 신고 처리가 끝나면 자동으로 영구 삭제됩니다.',
  'kasl.trash.retention.REASON_REQUIRED': '보류 중(근거: 기타)',
  'kasl.trash.retention.link': '법적 보류 보기',
  'kasl.trash.retention.reasonBody':
    '"{title}"에 근거가 "기타"인 보류가 걸려 있습니다. 진행 중인 분쟁이나 조사에 필요한 자료일 수 있습니다. 그래도 삭제하려면 사유를 입력해 주세요. 감사 로그에 남고 되돌릴 수 없습니다.',
  'kasl.trash.purgeHeld': '삭제 보류 중 보존',
  'kasl.trash.gone':
    '"{title}"은(는) 이미 복구되었거나 삭제되어 휴지통에 없습니다. 목록을 다시 불러왔습니다.',

  // 태그 칸
  'kasl.content.tags.help':
    '태그를 입력한 뒤 Enter나 [태그 추가]를 누르거나 목록에서 선택합니다. 쉼표로 나누면 여러 개를 한 번에 추가합니다. 최대 {max}개, 태그마다 {length}자까지입니다.',
  'kasl.content.tags.add': '태그 추가',
  'kasl.content.tags.none': '붙인 태그가 없습니다.',
  'kasl.content.tags.listLabel': '붙인 {label} {count}개',
  'kasl.content.tags.remove': '{tag} 제거',
  'kasl.content.tags.added': '태그를 붙였습니다: {tags}',
  'kasl.content.tags.removed': '{tag} 태그를 제거했습니다.',
  'kasl.content.tags.already': '이미 붙인 태그입니다.',
  'kasl.content.tags.tooLong': '태그는 {max}자까지 사용할 수 있습니다. 줄여서 다시 붙여 주세요.',
  'kasl.content.tags.tooMany':
    '태그는 {max}개까지 붙일 수 있습니다. 다른 태그를 제거한 뒤 붙여 주세요.',
  'kasl.content.tags.invalidChar':
    '태그에는 / \\ ? # % 를 사용할 수 없습니다. 해당 글자를 삭제하고 다시 붙여 주세요.',
});
