/** 공개 폼(방문자 화면)과 폼 접수·팝업존 관리 화면의 문구 */
export const koFormsAdmin = {
  // 팝업존 관리 (`/popup-zone`)
  'kasl.popupZone.title': '팝업존',
  'kasl.popupZone.description':
    '공지 팝업 대신 화면 배치 안에 표시하는 공지입니다. 게시 기간 안의 공지만 이 순서대로 방문자에게 표시됩니다. 순서를 변경하면 바로 저장됩니다.',
  'kasl.popupZone.new': '새 공지',
  'kasl.popupZone.edit': '팝업존 공지 편집',
  'kasl.popupZone.edit.description':
    '공개 상태가 따로 없습니다. 게시 기간 안이면 저장하자마자 방문자에게 표시되고, 기간이 끝나면 자동으로 내려갑니다. 언어마다 항목을 따로 만듭니다.',
  'kasl.popupZone.list.label': '팝업존 공지 순서',
  'kasl.popupZone.empty': '아직 공지가 없습니다.',
  'kasl.popupZone.empty.body':
    '공지가 없으면 방문자 화면에 팝업존 영역이 표시되지 않습니다. 공지를 만들면 여기에서 순서를 정할 수 있습니다.',
  'kasl.popupZone.state.scheduled': '게시 예정',
  'kasl.popupZone.state.active': '게시 중',
  'kasl.popupZone.state.ended': '게시 종료',
  'kasl.popupZone.state.notPlaced': '이 위치는 사이트 화면에 없습니다',
  'kasl.popupZone.placement.top': '상단',
  'kasl.popupZone.placement.left': '좌측',
  'kasl.popupZone.placement.right': '우측',
  'kasl.popupZone.placement.content': '본문 안',
  'kasl.popupZone.period.open': '{from}부터 (내릴 때까지)',
  'kasl.popupZone.period.closed': '{from}부터 {to}까지',
  'kasl.popupZone.item.meta': '위치: {placement} · 언어: {language}',
  'kasl.popupZone.item.placement': '위치: {placement}',
  'kasl.popupZone.filter.form': '팝업존 공지 검색 조건',
  'kasl.popupZone.filter.orderNote':
    '언어 필터를 적용한 목록에서는 순서를 변경할 수 없습니다. 순서는 모든 언어의 공지가 함께 정하므로 "모든 언어"를 선택한 뒤 변경합니다.',
  'kasl.popupZone.emptyLocale': '{language} 공지가 없습니다.',
  'kasl.popupZone.action.edit': '편집',
  'kasl.popupZone.action.editOf': '{title} 편집',
  'kasl.popupZone.action.trash': '휴지통으로',
  'kasl.popupZone.action.trashOf': '{title} 휴지통으로',
  'kasl.popupZone.saved': '"{title}" 공지를 저장했습니다.',
  'kasl.popupZone.trashed': '"{title}" 공지를 휴지통으로 이동했습니다.',
  'kasl.popupZone.savingOrder': '순서 저장 중',
  'kasl.popupZone.field.title': '제목',
  'kasl.popupZone.field.title.help':
    '카드에 늘 표시되는 이름이고 "전체 보기" 목록에도 표시됩니다. 이미지와 같은 말을 되풀이하지 않게 짧게 작성합니다.',
  'kasl.popupZone.field.title.required': '제목을 입력해 주세요.',
  'kasl.popupZone.field.text': '내용',
  'kasl.popupZone.field.text.help': '카드에 표시되는 짧은 내용입니다. 이미지 카드면 비워도 됩니다.',
  'kasl.popupZone.field.image': '이미지',
  'kasl.popupZone.field.href': '링크 주소',
  'kasl.popupZone.field.href.help':
    '사이트 안의 주소(/로 시작, 예: /boards/notice/12)나 https:// 주소를 입력합니다.',
  'kasl.popupZone.field.href.help.more':
    '카드를 누르면 갈 주소입니다. 번역본의 주소는 주소창에 표시되는 그대로 /en 같은 언어 표시까지 입력합니다(예: /en/boards/notice/12).',
  'kasl.popupZone.field.linkMode': '카드 링크',
  'kasl.popupZone.field.linkMode.none': '링크 없음(누를 수 없는 카드)',
  'kasl.popupZone.field.linkMode.link': '링크 있음',
  'kasl.popupZone.field.href.invalid':
    '사이트 안의 주소(/로 시작)나 https:// 주소를 입력해 주세요. 주소에는 공백을 입력할 수 없습니다.',
  'kasl.popupZone.field.newWindow': '새 창으로 열기',
  'kasl.popupZone.field.newWindow.help':
    '새 창으로 여는 링크에는 "새 창" 알림이 자동으로 붙습니다.',
  'kasl.popupZone.section.display': '게시 위치와 기간',
  'kasl.popupZone.section.localePeriod': '언어와 게시 기간',
  'kasl.popupZone.field.placement': '위치',
  'kasl.popupZone.field.placement.help': '어디에 표시될지 선택합니다.',
  'kasl.popupZone.field.placement.required': '어디에 표시될지 선택해 주세요.',
  'kasl.popupZone.field.locale': '언어',
  'kasl.popupZone.field.locale.help':
    '선택한 언어의 화면에만 표시됩니다. 제목·내용·대체 텍스트를 해당 언어로 쓰므로 만든 뒤에는 언어를 변경할 수 없습니다. 다른 언어로 표시하려면 그 언어로 새 공지를 만듭니다.',
  'kasl.popupZone.field.locale.fixed': '언어: {language}',
  'kasl.popupZone.field.period': '게시 기간',
  'kasl.popupZone.field.period.help':
    '새 공지는 오늘 0시부터 게시하도록 채워 둡니다. 종료 일시를 지정하면 끝나는 날짜는 직접 수정하기 전까지 시작 날짜와 같은 날(이미 지났으면 오늘)로 맞춥니다.',
  'kasl.popupZone.field.endsMode': '게시 끝',
  'kasl.popupZone.field.endsMode.none': '내릴 때까지 게시',
  'kasl.popupZone.field.endsMode.date': '종료 일시 지정',
  'kasl.popupZone.field.startsAt': '시작 날짜',
  'kasl.popupZone.field.startsAtTime': '시작 시각',
  'kasl.popupZone.field.endsAt': '끝나는 날짜',
  'kasl.popupZone.field.endsAtTime': '끝나는 시각',
  'kasl.popupZone.field.startsAt.required': '게시를 시작할 날짜를 입력해 주세요.',
  'kasl.popupZone.field.startsAtTime.required': '게시를 시작할 시각을 입력해 주세요.',
  'kasl.popupZone.field.endsAt.dateRequired':
    '끝나는 날짜를 입력해 주세요. 끝을 정하지 않으려면 "내릴 때까지 게시"를 선택해 주세요.',
  'kasl.popupZone.field.endsAt.timeRequired':
    '끝나는 시각을 입력해 주세요. 끝을 정하지 않으려면 "내릴 때까지 게시"를 선택해 주세요.',
  'kasl.popupZone.field.endsAt.order':
    '종료 일시는 시작 일시보다 뒤여야 합니다. 날짜와 시각을 확인해 주세요.',
  'kasl.popupZone.field.date.invalid': '없는 날짜입니다. 날짜를 확인해 주세요.',
} as const;
