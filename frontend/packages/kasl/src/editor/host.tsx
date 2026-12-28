import { type ComponentType, type ReactNode, createContext, useContext } from 'react';
import { Dialog, type DialogProps } from '../ui/Dialog.tsx';

/** 이미지 설명 칸의 대체 텍스트 제안 자리가 받는 것 */
export interface AltTextSuggestSlotProps {
  fileId: string;
  /** 사람이 제안을 설명 칸에 넣기로 했을 때 */
  onUse: (suggestion: { alt: string; longDescription: string }) => void;
  /** 제안을 쓰지 않고 "설명 요청"으로 두기로 했을 때. "설명 요청"으로 저장할 수 없는 자리면 없다 */
  onRequest: (() => void) | undefined;
}

/**
 * 편집기를 놓은 화면이 편집기에 넣는 것. 편집기는 하나이고, 화면마다 다른 것은 이것과 `RichTextEditorProps`로만 정한다.
 * 관리자에게만 있는 것(실패 알림을 받는 대화상자, AI의 대체 텍스트 제안)은 관리자 화면이 넣는다(`admin/editor/RichTextEditor.tsx`).
 */
export interface EditorHost {
  /** 편집기의 대화상자 */
  Dialog: ComponentType<DialogProps>;
  /** 대체 텍스트 제안. 없으면 그리지 않는다 */
  AltTextSuggest: ComponentType<AltTextSuggestSlotProps> | null;
  /**
   * 웹 접근성 문제(제목 없는 표, 자막을 확인하지 않은 동영상 등)를 어떻게 다루는지.
   *
   * - `required`: 고쳐야 저장된다. 사이트를 운영하는 사람이 쓰는 글이다.
   * - `advice`: 안내만 하고 저장을 막지 않는다. 회원이 쓰는 글이다. 이미지마다 대체 텍스트를 입력하거나 장식용을 고르는 것만 꼭 있어야 한다.
   *   서버의 `HtmlBodies.saveByMember`와 같은 기준이다.
   */
  accessibility: 'required' | 'advice';
}

const DEFAULT_HOST: EditorHost = {
  Dialog,
  AltTextSuggest: null,
  accessibility: 'required',
};

const HostContext = createContext<EditorHost>(DEFAULT_HOST);

export function EditorHostProvider({ host, children }: { host: EditorHost; children: ReactNode }) {
  return <HostContext.Provider value={host}>{children}</HostContext.Provider>;
}

export function useEditorHost(): EditorHost {
  return useContext(HostContext);
}

/** 웹 접근성 문제를 안내만 하는 화면인지 */
export function useAccessibilityAdvice(): boolean {
  return useContext(HostContext).accessibility === 'advice';
}
