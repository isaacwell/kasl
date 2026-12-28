/**
 * 도구 모음의 묶음과 도구 차례. 에디터(`EditorImpl`)와 불러오는 동안의 자리(`RichTextEditor`)가 `toolbarLayout`으로 함께 써서
 * 두 모양이 어긋나지 않게 한다(어긋나면 불러온 뒤 도구 모음의 줄 수가 달라져 화면이 밀린다).
 *
 * - 서식: 문단 모양(콤보박스)과 글자·문단 서식
 * - 삽입: 링크, 이미지, 표 넣기, 동영상, 가로줄
 * - 표: 표 편집(표 안에서만 쓴다)
 * - 이동: 이동 대상(콤보박스), 이전·다음 대상으로, 찾기
 * - 편집: 되돌리기·다시 실행, 현재 서식 읽기, 단축키 도움말
 */
export const TOOLBAR_LAYOUT = [
  {
    group: 'format',
    tools: ['blockType', 'bold', 'italic', 'color', 'lang', 'bulletList', 'orderedList', 'quote'],
  },
  { group: 'insert', tools: ['link', 'image', 'table', 'video', 'rule'] },
  {
    group: 'table',
    tools: [
      'tableTitle',
      'rowAdd',
      'rowDelete',
      'columnAdd',
      'columnDelete',
      'mergeRight',
      'mergeDown',
      'mergeSelected',
      'split',
      'headerRow',
      'headerColumn',
      'tableDelete',
    ],
  },
  { group: 'move', tools: ['moveTarget', 'movePrev', 'moveNext', 'find'] },
  { group: 'edit', tools: ['undo', 'redo', 'readFormat', 'help'] },
] as const;

/** 이미지나 동영상을 받지 않는 본문(`images={false}`, `videos={false}`)의 도구 모음에는 그 버튼이 없다 */
export function toolbarLayout(
  images: boolean,
  videos: boolean,
): readonly { group: ToolGroupId; tools: readonly ToolId[] }[] {
  if (images && videos) return TOOLBAR_LAYOUT;
  return TOOLBAR_LAYOUT.map(({ group, tools }) => ({
    group,
    tools: (tools as readonly ToolId[]).filter(
      (id) => (images || id !== 'image') && (videos || id !== 'video'),
    ),
  }));
}

export type ToolGroupId = (typeof TOOLBAR_LAYOUT)[number]['group'];
export type ToolId = (typeof TOOLBAR_LAYOUT)[number]['tools'][number];

/** 버튼이 아니라 콤보박스로 보이는 도구 */
export const SELECT_TOOLS: ReadonlySet<ToolId> = new Set<ToolId>(['blockType', 'moveTarget']);
