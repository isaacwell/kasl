import { RichTextEditor as SharedRichTextEditor } from '../../editor/RichTextEditor.tsx';
import { EditorHostProvider } from '../../editor/host.tsx';
import type { RichTextEditorProps } from '../../editor/types.ts';
import { ADMIN_EDITOR_HOST } from './host.ts';

/**
 * 관리자 화면의 본문 에디터. 구현은 회원 글쓰기와 함께 쓰는 것(`src/editor`) 하나이고, 여기서는 관리자에게만 있는 것을 넣는다.
 */
export function RichTextEditor(props: RichTextEditorProps) {
  return (
    <EditorHostProvider host={ADMIN_EDITOR_HOST}>
      <SharedRichTextEditor {...props} />
    </EditorHostProvider>
  );
}
