import {
  type ComponentType,
  type Ref,
  useCallback,
  useEffect,
  useId,
  useImperativeHandle,
  useMemo,
  useRef,
  useState,
} from 'react';
import type { components } from '../api/generated/schema.ts';
import type { ImageDescriptionView } from '../editor/body.ts';
import { announce } from '../headless/a11y/live-region.tsx';
import { loadEditorStyles } from '../site/editor-styles.ts';
import { Notice } from '../ui/Alert.tsx';
import { Button } from '../ui/Button.tsx';
import type { MemberImageDescriptionEditorProps } from './MemberImageDescriptionEditor.tsx';
import { useMemberT } from './messages/index.ts';

/** 저장 요청에 넣을 이미지 하나와 설명. 백엔드는 `List<ImageDescriptionRequest>`로 받아 `MemberImages.save`에 넘긴다 */
export type MemberImageDescriptionRequest = components['schemas']['ImageDescriptionRequest'];

/** 폼이 이미지 설명 칸을 부르는 창구 */
export interface MemberImageDescriptionHandle {
  /** 저장할 설명. 대체 텍스트도 장식용 선택도 없으면 칸이 이유를 표시하고 초점을 옮긴 뒤 null을 준다 */
  read: () => MemberImageDescriptionRequest | null;
}

export interface MemberImageDescriptionFieldProps {
  /** 설명할 이미지의 파일 id. 이미지를 바꾸면 `key`도 바꿔 이전 이미지의 설명이 남지 않게 한다 */
  fileId: string;
  /** 어느 이미지의 설명인지(예: "대표 이미지 설명", "사진 2 설명"). 입력란 묶음의 이름이다 */
  label: string;
  /** 저장된 설명(서버의 `MemberImages.forEdit`). 새로 올린 이미지이면 주지 않는다 */
  initialValue?: ImageDescriptionView | null | undefined;
  /** 설명이 바뀔 때. 폼이 작성하던 내용이 있음을 아는 데 사용한다 */
  onChange?: () => void;
  handleRef?: Ref<MemberImageDescriptionHandle>;
}

/**
 * 회원이 본문 밖에 붙이는 이미지(대표 이미지, 사진첩의 사진)의 설명 입력. 본문 편집기의 이미지 설명과 같다: 대체 텍스트를 입력하거나 장식용
 * 이미지를 선택해야 저장할 수 있다. 입력란의 코드와 문구는 이 부품이 화면에 놓일 때 받는다.
 *
 * ```tsx
 * const description = useRef<MemberImageDescriptionHandle>(null);
 * <MemberImageDescriptionField key={fileId} fileId={fileId} label="대표 이미지 설명" handleRef={description} />
 * // 저장할 때
 * const image = description.current?.read();
 * if (image === null || image === undefined) return; // 칸이 이유를 표시하고 초점을 옮겼다
 * ```
 */
export function MemberImageDescriptionField({
  fileId,
  label,
  initialValue,
  onChange,
  handleRef,
}: MemberImageDescriptionFieldProps) {
  const t = useMemberT();
  const name = useId();
  const [Editor, setEditor] = useState<ComponentType<MemberImageDescriptionEditorProps> | null>(
    null,
  );
  const [attempt, setAttempt] = useState(0);
  const [failed, setFailed] = useState(false);
  useEffect(() => {
    let alive = true;
    Promise.all([import('./MemberImageDescriptionEditor.tsx'), loadEditorStyles()]).then(
      ([module]) => {
        if (alive) setEditor(() => module.MemberImageDescriptionEditor);
      },
      () => {
        if (alive) setFailed(true);
      },
    );
    return () => {
      alive = false;
    };
  }, [attempt]);
  const editor = useRef<MemberImageDescriptionHandle | null>(null);
  const attach = useCallback((handle: MemberImageDescriptionHandle | null) => {
    editor.current = handle;
  }, []);
  const handle = useMemo<MemberImageDescriptionHandle>(
    () => ({
      read: () => {
        if (editor.current !== null) return editor.current.read();
        announce(t('kasl.member.imageDescription.notReady'), 'assertive');
        return null;
      },
    }),
    [t],
  );
  useImperativeHandle(handleRef, () => handle, [handle]);
  return (
    <div role="group" aria-label={label}>
      {Editor !== null ? (
        <Editor
          name={name}
          fileId={fileId}
          initialValue={initialValue}
          onChange={onChange}
          handleRef={attach}
        />
      ) : failed ? (
        <Notice
          tone="danger"
          title={t('kasl.member.imageDescription.loadFailed')}
          actions={
            <Button
              onClick={() => {
                setFailed(false);
                setAttempt((count) => count + 1);
              }}
            >
              {t('kasl.member.imageDescription.reload')}
            </Button>
          }
        >
          {t('kasl.member.imageDescription.loadFailed.help')}
        </Notice>
      ) : (
        <p role="status">{t('kasl.member.imageDescription.loading')}</p>
      )}
    </div>
  );
}
