/** 기본 UI 부품의 문구: 순서 변경, 찾아 선택하는 칸, 파일 미리보기 */
export const koParts = {
  'kasl.reorder.moveUp': '{name} 위로',
  'kasl.reorder.moveDown': '{name} 아래로',
  'kasl.reorder.position': '{position} / {total}',
  'kasl.reorder.moved': '{name}: {total}개 중 {position}번째로 이동했습니다.',
  'kasl.reorder.atTop': '{name}: 이미 맨 위입니다.',
  'kasl.reorder.atBottom': '{name}: 이미 맨 아래입니다.',
  'kasl.reorder.help':
    '위로, 아래로 버튼으로 순서를 변경합니다. 마우스로 끌어서 이동할 수도 있습니다.',

  'kasl.searchPicker.guide.single': '검색해 하나를 선택하고 [선택]을 눌러 주세요.',
  'kasl.searchPicker.guide':
    '검색해 {max}개까지 선택하고 [선택]을 눌러 주세요. 다른 검색어로 다시 검색해도 선택한 것은 유지됩니다.',
  'kasl.searchPicker.query': '검색어',
  'kasl.searchPicker.queryShort': '검색어를 {min}자 이상 입력해 주세요.',
  'kasl.searchPicker.search': '검색',
  'kasl.searchPicker.status.idle': '검색어를 입력하고 [검색]을 누르면 결과가 표로 표시됩니다.',
  'kasl.searchPicker.status.searching': '검색하는 중입니다.',
  'kasl.searchPicker.status.count': '{count}건을 찾았습니다.',
  'kasl.searchPicker.status.empty': '검색 결과가 없습니다. 다른 검색어로 다시 검색해 주세요.',
  'kasl.searchPicker.failed': '검색하지 못했습니다. 잠시 뒤 다시 검색해 주세요.',
  'kasl.searchPicker.results': '검색 결과',
  'kasl.searchPicker.count': '{count}개 선택함 (최대 {max}개)',
  'kasl.searchPicker.limit':
    '{max}개까지 선택할 수 있습니다. 다른 것을 선택하려면 선택한 것을 먼저 해제해 주세요.',
  'kasl.searchPicker.choose': '검색 결과의 표에서 먼저 선택해 주세요.',
  'kasl.searchPicker.confirm': '선택',
  'kasl.searchPicker.cancel': '취소',
  'kasl.searchPicker.picked': '{label}: 선택한 항목',
  'kasl.searchPicker.applied': '"{name}"을(를) 선택했습니다.',
  'kasl.searchPicker.applied.count': '모두 {count}개를 선택했습니다.',
  'kasl.searchPicker.remove': '제거',
  'kasl.searchPicker.remove.named': '{name} 제거',
  'kasl.searchPicker.removed': '선택한 것에서 "{name}"을(를) 제외했습니다.',
  'kasl.searchPicker.close.body':
    '이 창을 닫으면 지금 선택한 것이 반영되지 않습니다. 닫으시겠습니까?',
  'kasl.searchPicker.close.keep': '계속 선택',
  'kasl.searchPicker.close.discard': '반영하지 않고 닫기',

  'kasl.imagePreview.loading': '미리보기를 준비하는 중입니다.',
  'kasl.imagePreview.failed': '이 파일은 미리보기를 표시할 수 없습니다.',
} as const;
