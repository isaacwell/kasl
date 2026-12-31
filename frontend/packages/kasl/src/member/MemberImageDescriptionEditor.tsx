import { type Ref, useImperativeHandle, useMemo, useRef, useState } from 'react';
import type { ImageDescriptionView } from '../editor/body.ts';
import { type EditorHost, EditorHostProvider } from '../editor/host.tsx';
import { useKaslEditorT } from '../editor/messages/index.ts';
import { ImageDescriptionFields } from '../editor/upload/ImageDescriptionFields.tsx';
import {
  ALT_ALWAYS_REQUIRED,
  ALT_PROBLEM_MESSAGE,
  EMPTY_DESCRIPTION,
  type ImageDescription,
  altProblem,
  savedDescription,
} from '../editor/upload/alt.ts';
import { focusByCode } from '../headless/a11y/focus.tsx';
import { announce } from '../headless/a11y/live-region.tsx';
import { Dialog } from '../ui/Dialog.tsx';
import type { MemberImageDescriptionHandle } from './MemberImageDescriptionField.tsx';

/*
 * 본문 밖 이미지의 설명 입력의 구현. 편집기의 이미지 설명과 같은 부품·문구를 쓰므로 `MemberImageDescriptionField`가 화면에 놓일 때
 * 동적으로만 가져온다(정적으로 가져오면 공개 첫 묶음에 편집기의 문구가 들어가고 빌드가 막는다).
 */

const HOST: EditorHost = { Dialog, AltTextSuggest: null, accessibility: 'advice' };

/** "설명 요청"은 관리자끼리의 절차라 없다 */
const STATES = ['DESCRIBED', 'DECORATIVE'] as const;

export interface MemberImageDescriptionEditorProps {
  name: string;
  fileId: string;
  initialValue?: ImageDescriptionView | null | undefined;
  onChange?: (() => void) | undefined;
  handleRef: Ref<MemberImageDescriptionHandle>;
}

export function MemberImageDescriptionEditor(props: MemberImageDescriptionEditorProps) {
  return (
    <EditorHostProvider host={HOST}>
      <Fields {...props} />
    </EditorHostProvider>
  );
}

function Fields({
  name,
  fileId,
  initialValue,
  onChange,
  handleRef,
}: MemberImageDescriptionEditorProps) {
  const t = useKaslEditorT();
  const root = useRef<HTMLDivElement>(null);
  const [value, setValue] = useState<ImageDescription>(() =>
    initialValue === null || initialValue === undefined
      ? EMPTY_DESCRIPTION
      : {
          altState: initialValue.altState,
          alt: initialValue.alt,
          longDescription: initialValue.longDescription,
        },
  );
  const [error, setError] = useState<string>();
  const handle = useMemo<MemberImageDescriptionHandle>(
    () => ({
      read: () => {
        const problem = altProblem(value);
        if (problem !== null && ALT_ALWAYS_REQUIRED.has(problem)) {
          const message = t(ALT_PROBLEM_MESSAGE[problem]);
          setError(message);
          announce(message, 'assertive');
          const inputs = root.current;
          const target =
            problem === 'empty'
              ? inputs?.querySelector<HTMLElement>('input[type="text"], input:not([type])')
              : inputs?.querySelector<HTMLElement>('input[type="radio"]');
          if (target instanceof HTMLElement) focusByCode(target);
          return null;
        }
        setError(undefined);
        const saved = savedDescription(value);
        return {
          fileId,
          altState: saved.altState === 'DECORATIVE' ? 'DECORATIVE' : 'DESCRIBED',
          alt: saved.alt,
          longDescription: saved.longDescription,
        };
      },
    }),
    [fileId, t, value],
  );
  useImperativeHandle(handleRef, () => handle, [handle]);
  return (
    <div ref={root} className="kasl-editor-scope" data-kasl-member-image-description="">
      <ImageDescriptionFields
        name={name}
        value={value}
        error={error}
        states={STATES}
        onChange={(next) => {
          setValue(next);
          setError(undefined);
          onChange?.();
        }}
      />
    </div>
  );
}
