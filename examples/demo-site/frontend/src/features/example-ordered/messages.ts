import { type Dictionary, defineMessages } from '@isaacwell/kasl/headless';

/*
 * 견본 정렬 목록(정렬 목록형) 기능의 문구. 키는 `site.example-ordered.`로 시작한다. `src/i18n.ts`가 사이트 공통 사전과 합친다.
 * 메뉴 이름(`site.example-ordered.menu`)은 백엔드의 기능 문구 파일(`messages/site/example-ordered.properties`)과 같은 글로 둔다
 * (메뉴는 서버가 준 이름으로 보인다).
 */
export const koExampleOrdered = defineMessages({
  'site.example-ordered.public.empty': '아직 항목이 없습니다.',

  // 견본 정렬 목록 (정렬 목록형)
  'site.example-ordered.menu': '사업 분야',
  'site.example-ordered.title': '사업 분야',
  'site.example-ordered.description':
    '공개 화면에 이 순서대로 보입니다. 순서를 변경하면 바로 저장됩니다.',
  'site.example-ordered.new': '새 항목',
  'site.example-ordered.edit': '사업 편집',
  'site.example-ordered.edit.description': '공개 상태가 따로 없습니다. 저장하면 바로 공개됩니다.',
  'site.example-ordered.list.label': '사업 순서',
  'site.example-ordered.empty': '아직 항목이 없습니다.',
  'site.example-ordered.empty.body': '항목을 만들면 여기에서 순서를 정할 수 있습니다.',
  'site.example-ordered.field.name': '이름',
  'site.example-ordered.field.name.required': '이름을 입력해 주세요.',
  'site.example-ordered.field.description': '설명',
  'site.example-ordered.field.image': '이미지',
  'site.example-ordered.action.edit': '편집',
  'site.example-ordered.action.editOf': '{name} 편집',
  'site.example-ordered.action.trash': '휴지통으로',
  'site.example-ordered.action.trashOf': '{name} 휴지통으로',
  'site.example-ordered.saved': '"{name}" 항목을 저장했습니다.',
  'site.example-ordered.trashed': '"{name}" 항목을 휴지통으로 옮겼습니다.',
  'site.example-ordered.savingOrder': '순서 저장 중',
});

export const enExampleOrdered: Dictionary<typeof koExampleOrdered> = {
  'site.example-ordered.public.empty': 'There are no items yet.',

  'site.example-ordered.menu': 'Business areas',
  'site.example-ordered.title': 'Business areas',
  'site.example-ordered.description':
    'Items appear on the public site in this order. Changes to the order are saved right away.',
  'site.example-ordered.new': 'New item',
  'site.example-ordered.edit': 'Edit business area',
  'site.example-ordered.edit.description':
    'This feature has no publish status. Saving publishes the item right away.',
  'site.example-ordered.list.label': 'Order of business areas',
  'site.example-ordered.empty': 'There are no items yet.',
  'site.example-ordered.empty.body': 'Once you add items you can set their order here.',
  'site.example-ordered.field.name': 'Name',
  'site.example-ordered.field.name.required': 'Enter a name.',
  'site.example-ordered.field.description': 'Description',
  'site.example-ordered.field.image': 'Image',
  'site.example-ordered.action.edit': 'Edit',
  'site.example-ordered.action.editOf': 'Edit {name}',
  'site.example-ordered.action.trash': 'Move to trash',
  'site.example-ordered.action.trashOf': 'Move to trash: {name}',
  'site.example-ordered.saved': 'The item "{name}" was saved.',
  'site.example-ordered.trashed': 'The item "{name}" was moved to the trash.',
  'site.example-ordered.savingOrder': 'Saving the order',
};
