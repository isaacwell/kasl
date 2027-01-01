/** 기본 게시판(선택 모듈 `kasl-board`)의 관리자 화면 문구 */
export const koBoardAdmin = {
  'kasl.board.settings.title': '게시판 설정',
  'kasl.board.settings.description':
    '게시판마다 설명과 분류를 정합니다. 게시판을 추가하거나 삭제하고 이름, 주소, 순서를 변경하려면 사이트 개발자에게 요청해 주세요.',
  'kasl.board.settings.edit': '게시판 편집',
  'kasl.board.settings.empty': '게시판이 없습니다',
  'kasl.board.settings.emptyBody':
    '이 사이트에는 게시판이 없습니다. 게시판을 추가하려면 사이트 개발자에게 요청해 주세요.',
  'kasl.board.settings.list.label': '게시판 목록',
  'kasl.board.settings.item.address': '공개 주소: {path}',
  'kasl.board.settings.item.meta': '분류 {categories}개 · 글 {posts}건',
  'kasl.board.settings.closed': '사이트에서 사용하지 않음',
  'kasl.board.settings.closed.body':
    '사이트에서 제외한 게시판이라 남아 있는 글이 방문자에게 표시되지 않습니다. 글을 다시 공개하려면 [게시판] 메뉴에서 글을 다른 게시판으로 이동하고, 필요 없는 글은 휴지통으로 이동해 주세요.',
  'kasl.board.settings.action.edit': '편집',
  'kasl.board.settings.action.editOf': '{name} 편집',
  'kasl.board.settings.saved': '{time}에 "{name}" 게시판을 저장했습니다.',
  'kasl.board.settings.field.name': '게시판 이름',
  'kasl.board.settings.field.address': '공개 주소',
  'kasl.board.settings.fixed':
    '이름과 공개 주소는 사이트를 만들 때 메뉴와 함께 정한 값입니다. 변경하려면 사이트 개발자에게 요청해 주세요.',
  'kasl.board.settings.field.description': '설명',
  'kasl.board.settings.field.description.help':
    '게시판 목록 화면의 제목 아래와 검색 결과의 설명에 표시됩니다(선택, 500자까지).',
  'kasl.board.settings.error.categoryRequired': '분류 이름을 입력하거나 이 분류를 삭제해 주세요.',
  'kasl.board.settings.error.categoryDuplicate':
    '같은 이름의 분류가 이미 있습니다. 다른 이름을 입력해 주세요.',
  'kasl.board.settings.categories': '분류',
  'kasl.board.settings.categories.help':
    '글을 나눠 볼 분류입니다(선택, 50개까지). 순서대로 공개 화면에 표시됩니다. 글이 있는 분류를 삭제할 때는 그 글을 이동할 곳을 선택합니다.',
  'kasl.board.settings.categories.empty':
    '분류가 없습니다. 분류 없이도 게시판을 사용할 수 있습니다.',
  'kasl.board.settings.category.numbered': '분류 {number}',
  'kasl.board.settings.category.unnamed': '이름 없는 분류',
  'kasl.board.settings.category.remove': '삭제',
  'kasl.board.settings.category.removeOf': '{name} 삭제',
  'kasl.board.settings.category.add': '분류 추가',
  'kasl.board.settings.categories.otherHelp':
    '비워 둔 분류는 기본 언어 이름이 표시됩니다. 분류의 추가, 삭제, 순서는 {language} 탭에서 변경합니다.',
  'kasl.board.settings.fallback': '비워 두면 기본 언어의 값이 표시됩니다.',
  'kasl.board.settings.fallbackValue': '비워 두면 기본 언어의 값이 표시됩니다: {value}',
  'kasl.board.settings.category.list': '분류 순서',
  'kasl.board.settings.category.nameLabel': '분류 이름',
  'kasl.board.settings.category.nameOf': '"{name}" 분류의 이름',
  'kasl.board.settings.category.position': '{total}개 가운데 {position}번째',
  'kasl.board.settings.category.posts': '글 {count}건 · ',
  'kasl.board.settings.category.removedMoving':
    '{name}을(를) 목록에서 삭제했습니다. 저장하면 글 {count}건이 {target}(으)로 이동됩니다.',
  'kasl.board.settings.removal.title': '저장하면 삭제할 분류',
  'kasl.board.settings.removal.item': '{name}: 글 {count}건을 {target}(으)로 이동함',
  'kasl.board.settings.removal.undo': '되돌리기',
  'kasl.board.settings.removal.undoOf': '{name} 삭제 되돌리기',
  'kasl.board.settings.removal.undone': '{name}을(를) 목록의 끝에 되돌렸습니다.',
  'kasl.board.settings.removal.none': '분류 없음',
  'kasl.board.settings.removal.dialogTitle': '"{name}" 분류 삭제',
  'kasl.board.settings.removal.dialogBody':
    '이 분류에 글이 {count}건 있습니다(휴지통의 글 제외). 글을 이동할 곳을 선택해 주세요. 저장해야 반영됩니다.',
  'kasl.board.settings.removal.unsaved':
    '방금 추가한 분류로 이동하려면 이 창을 닫고 게시판을 먼저 저장한 뒤 다시 삭제해 주세요.',
  'kasl.board.settings.removal.moveTo': '글을 이동할 곳',
  'kasl.board.settings.removal.required': '글을 이동할 곳을 선택해 주세요.',
  'kasl.board.settings.removal.cancel': '취소',
  'kasl.board.settings.category.removed':
    '{name}을(를) 목록에서 삭제했습니다. 저장해야 반영됩니다.',
  'kasl.board.post.kind': '게시글',
  'kasl.board.post.title': '게시판',
  'kasl.board.post.description':
    '게시판의 글을 작성하고 수정합니다. 최근에 만든 글부터 표시됩니다.',
  'kasl.board.post.new': '새 글',
  'kasl.board.post.new.description':
    '[저장]을 누르면 임시 저장 상태로 저장됩니다. 공개는 저장한 뒤 게시 설정에서 하거나 [저장하고 공개]로 한 번에 합니다.',
  'kasl.board.post.edit': '게시글 편집',
  'kasl.board.post.preview': '게시글 미리 보기',
  'kasl.board.post.previewOf': '미리 보기: {title}',
  'kasl.board.post.filter.form': '게시글 검색 조건',
  'kasl.board.post.filter.label': '게시판',
  'kasl.board.post.filter.all': '전체',
  'kasl.board.post.filter.unknown': '(없는 게시판)',
  'kasl.board.post.search': '제목 검색',
  'kasl.board.post.list.caption': '게시글 목록',
  'kasl.board.post.list.summary': '모두 {total}건. 최근에 만든 글부터 표시됩니다.',
  'kasl.board.post.column.status': '공개 상태',
  'kasl.board.post.column.updatedAt': '수정 일시',
  'kasl.board.post.pinned': '고정',
  'kasl.board.post.boardAndCategory': '{board} · {category}',
  'kasl.board.post.board.closed': '{board} (사용하지 않음)',
  'kasl.board.post.empty': '아직 글이 없습니다. [새 글]로 첫 글을 작성할 수 있습니다.',
  'kasl.board.post.empty.noBoards':
    '아직 글이 없습니다. 이 사이트에는 글을 등록할 게시판이 없습니다.',
  'kasl.board.post.emptySearch': '"{q}"에 맞는 글이 없습니다. 검색어를 변경해 주세요.',
  'kasl.board.post.action.edit': '편집',
  'kasl.board.post.action.preview': '미리 보기',
  'kasl.board.post.action.trash': '휴지통으로',
  'kasl.board.post.trashed': '"{title}"을(를) 휴지통으로 이동했습니다.',
  'kasl.board.post.createdPublished': '글을 만들고 공개했습니다. 방문자에게 표시됩니다.',
  'kasl.board.post.created':
    '글을 임시 저장 상태로 저장했습니다. 방문자에게 표시하려면 게시 설정의 공개 상태에서 공개해 주세요.',
  'kasl.board.post.moved':
    '글을 다른 게시판으로 이동하면 공개 주소가 변경됩니다. 옛 주소로 들어온 방문자는 새 주소로 자동으로 이어집니다.',
  'kasl.board.post.closed.title': '방문자에게 표시되지 않는 글입니다',
  'kasl.board.post.closed.body':
    '이 글의 게시판은 사이트에서 사용하지 않습니다. 글을 방문자에게 공개하려면 다른 게시판을 선택해 저장해 주세요.',
  'kasl.board.post.field.board': '게시판',
  'kasl.board.post.field.category': '분류',
  'kasl.board.post.category.none': '분류 없음',
  'kasl.board.post.field.title': '제목',
  'kasl.board.post.field.pinned': '목록 맨 위에 고정',
  'kasl.board.post.field.pinned.help':
    '고정한 글은 공개 목록의 맨 위에 "[공지]"와 함께 표시됩니다.',
  'kasl.board.post.field.locale': '언어',
  'kasl.board.post.field.locale.help': '글을 만든 뒤에는 언어를 변경할 수 없습니다.',
  'kasl.board.post.field.body': '본문',
  'kasl.board.post.field.attachments': '첨부 파일',
  'kasl.board.post.error.boardRequired': '게시판을 선택해 주세요.',
  'kasl.board.post.error.titleRequired': '제목을 입력해 주세요.',
  'kasl.board.post.boards.forbidden.title': '게시판 목록을 볼 수 없습니다',
  'kasl.board.post.boards.forbidden.body':
    '글을 작성하려면 게시판과 분류의 목록이 필요한데, 이 계정으로는 받을 수 없습니다. 최고관리자에게 게시판의 권한을 확인해 달라고 요청해 주세요.',
  'kasl.board.post.boards.none.title': '게시판이 없습니다',
  'kasl.board.post.boards.none.body':
    '이 사이트에는 글을 등록할 게시판이 없습니다. 게시판을 추가하려면 사이트 개발자에게 요청해 주세요.',
  'kasl.board.post.menuHint': '게시판의 글을 작성하고 수정합니다.',
  'kasl.board.settings.menuHint': '게시판마다 설명과 분류를 정합니다.',
} as const;
