import { useQuery } from '@tanstack/react-query';
import {
  type ComponentType,
  type ReactNode,
  type Ref,
  useCallback,
  useEffect,
  useImperativeHandle,
  useMemo,
  useRef,
  useState,
} from 'react';
import type { ApiClient } from '../api/client.ts';
import { apiKey } from '../api/query.ts';
import { announce } from '../headless/a11y/live-region.tsx';
import { loadEditorStyles } from '../site/editor-styles.ts';
import { Notice } from '../ui/Alert.tsx';
import { Button } from '../ui/Button.tsx';
import { FieldError, labelClass } from '../ui/form.tsx';
import { MEMBER_UPLOAD_IMAGES_URL, createMemberApi, memberUploadUsageUrl } from './api.ts';
import type { MemberImageEditorProps } from './MemberImageEditor.tsx';
import { useMemberT } from './messages/index.ts';

/** 저장 요청의 이미지. 서버의 `ImageDescriptionRequest`로 그대로 받는다 */
export interface MemberImageRequest {
  fileId: string;
  altState: 'DESCRIBED' | 'DECORATIVE';
  alt: string;
  /** 이미지의 글자나 도표를 옮긴 글. 없으면 빈 글 */
  longDescription: string;
}

/** 이미 저장한 이미지. 서버가 `MemberImages.forEdit`로 준 값(`ImageDescriptionView`)을 그대로 준다 */
export interface MemberImageValue {
  fileId: string;
  altState: 'DESCRIBED' | 'DECORATIVE' | 'REQUESTED';
  alt?: string | null;
  longDescription?: string | null;
}

/** 폼이 이미지 칸을 부르는 창구 */
export interface MemberImageFieldHandle {
  /**
   * 저장 요청에 넣을 값. 이미지가 없으면 `{ image: null }`이다. 수정할 것이 있으면(필수인데 이미지가 없음, 설명을 정하지 않음, 업로드하는 중)
   * 칸이 이유를 보이고 초점을 옮긴 뒤 null을 준다
   */
  read: () => { image: MemberImageRequest | null } | null;
  /** 저장할 수 있는지 확인한다. 저장할 수 없으면 칸이 이유를 보인다. 초점은 옮기지 않는다: 다른 입력란의 오류와 함께 볼 때 쓴다 */
  check: () => boolean;
  focus: () => void;
}

export interface MemberImageFieldProps {
  /** 칸의 이름 (예: "대표 사진") */
  label: string;
  /** 이미지 슬롯의 이름. 회원에게 허용한 슬롯(`kasl.member.upload.slots`)이어야 한다 */
  slot: string;
  /** 수정할 글에 이미 붙어 있는 이미지. 없으면 주지 않는다. 바뀌어도 다시 읽지 않는다 */
  initialValue?: MemberImageValue | null | undefined;
  /** 용량을 집계할 단체(예: `club:12`). 주지 않으면 회원 본인의 용량이다. 백엔드의 `MemberUploadQuotas`가 허용해야 한다 */
  scope?: string | undefined;
  required?: boolean;
  help?: ReactNode;
  /** 서버가 이 칸을 거부한 이유 */
  error?: string | undefined;
  /** 이미지나 설명이 바뀔 때. 폼이 "작성하던 내용이 있음"을 아는 데 쓴다 */
  onChange?: () => void;
  handleRef?: Ref<MemberImageFieldHandle>;
  client?: ApiClient;
}

/**
 * 회원이 이미지 한 장을 업로드하는 칸: 파일 선택과 끌어 놓기, 형식·크기 검사, 미리보기, 이미지 설명(대체 텍스트나 장식용)을 함께 받는다.
 * 관리자 화면의 이미지 칸과 같은 부품이고, 구현(`MemberImageEditor`)과 그 문구·스타일은 이 칸을 놓을 때 불러온다.
 *
 * ```tsx
 * const cover = useRef<MemberImageFieldHandle>(null);
 * <MemberImageField label="대표 사진" slot="card" handleRef={cover} onChange={markDirty} />
 * // 저장할 때
 * const read = cover.current?.read();
 * if (read === null || read === undefined) return; // 칸이 이유를 보이고 초점을 옮겼다
 * await api.save({ ...values, cover: read.image });
 * ```
 *
 * - 서버는 글을 저장하는 트랜잭션에서 `MemberImages.save`로 저장한다. 업로드만 하고 저장하지 않은 이미지는 24시간 뒤 삭제된다.
 * - 회원 업로드를 비활성화한 사이트에서는 업로드할 수 없다고 안내하고, 이미 붙어 있는 이미지는 그대로 둔다.
 */
export function MemberImageField({
  label,
  slot,
  scope,
  initialValue,
  required = false,
  handleRef,
  client,
  ...props
}: MemberImageFieldProps) {
  const t = useMemberT();
  const [api] = useState(() => createMemberApi(client));
  const [initial] = useState(initialValue ?? null);
  const usage = useQuery({
    queryKey: apiKey(memberUploadUsageUrl(scope)),
    queryFn: () => api.uploadUsage(scope),
    staleTime: Infinity,
    retry: false,
  });
  // 미리보기를 받지 못해도(격리된 파일 등) 칸은 보인다: 설명을 고치거나 이미지를 바꿀 수 있어야 한다
  const source = useQuery({
    queryKey: apiKey(`${MEMBER_UPLOAD_IMAGES_URL}/${initial?.fileId ?? ''}/source`),
    queryFn: ({ signal }) => api.imageSource(initial?.fileId ?? '', signal),
    enabled: initial !== null,
    // 서명된 임시 주소라 다른 화면에서 다시 쓰지 않는다
    gcTime: 0,
    staleTime: Infinity,
    retry: false,
  });
  const [Editor, setEditor] = useState<ComponentType<MemberImageEditorProps> | null>(null);
  const [attempt, setAttempt] = useState(0);
  const [codeFailed, setCodeFailed] = useState(false);
  useEffect(() => {
    let active = true;
    Promise.all([import('./MemberImageEditor.tsx'), loadEditorStyles()]).then(
      ([module]) => {
        if (active) setEditor(() => module.MemberImageEditor);
      },
      () => {
        if (active) setCodeFailed(true);
      },
    );
    return () => {
      active = false;
    };
  }, [attempt]);

  const editor = useRef<MemberImageFieldHandle | null>(null);
  const waiting = useRef<HTMLDivElement>(null);
  /** 칸이 놓이기 전에 저장하려 했을 때 칸 아래에 보일 글 */
  const [notReady, setNotReady] = useState(false);
  const attach = useCallback((handle: MemberImageFieldHandle | null) => {
    editor.current = handle;
    if (handle !== null) setNotReady(false);
  }, []);

  const found = usage.data?.imageSlots.find((each) => each.name === slot);
  const available = usage.data?.enabled === true && found !== undefined;
  const misconfigured = usage.data?.enabled === true && found === undefined;
  useEffect(() => {
    if (misconfigured) {
      console.error(
        `이미지 슬롯 "${slot}"은 회원에게 허용하지 않았습니다. kasl.member.upload.slots에 추가하세요`,
      );
    }
  }, [misconfigured, slot]);

  /** 업로드할 수 없는 사이트: 붙어 있던 이미지를 그대로 보낸다 */
  const kept = useMemo<{ image: MemberImageRequest | null } | null>(() => {
    if (usage.data === undefined || available) return null;
    if (initial === null) return { image: null };
    if (initial.altState === 'REQUESTED') return null;
    return {
      image: {
        fileId: initial.fileId,
        altState: initial.altState,
        alt: initial.alt ?? '',
        longDescription: initial.longDescription ?? '',
      },
    };
  }, [usage.data, available, initial]);

  const handle = useMemo<MemberImageFieldHandle>(() => {
    const usable = kept !== null && !(required && kept.image === null);
    return {
      read: () => {
        if (editor.current !== null) return editor.current.read();
        if (usable) return kept;
        setNotReady(true);
        announce(t('kasl.member.image.notReady'), 'assertive');
        waiting.current?.focus();
        return null;
      },
      check: () => {
        if (editor.current !== null) return editor.current.check();
        if (!usable) setNotReady(true);
        return usable;
      },
      focus: () => {
        if (editor.current !== null) editor.current.focus();
        else waiting.current?.focus();
      },
    };
  }, [t, kept, required]);
  useImperativeHandle(handleRef, () => handle, [handle]);

  if (
    Editor !== null &&
    usage.data !== undefined &&
    available &&
    (initial === null || !source.isPending)
  ) {
    return (
      <Editor
        {...props}
        label={label}
        required={required}
        api={api}
        scope={scope}
        slot={{
          name: found.name,
          displayWidth: found.displayWidth,
          storeWidth: found.storeWidth,
          ...(found.maxHeight === null ? {} : { maxHeight: found.maxHeight }),
          ...(found.aspect === null ? {} : { aspect: found.aspect }),
        }}
        maxBytes={usage.data.maxFileBytes}
        initialValue={initial}
        source={source.data}
        handleRef={attach}
      />
    );
  }
  const unavailable = usage.data !== undefined && !available;
  const failed = !unavailable && (codeFailed || usage.isError);
  return (
    <div className="flex flex-col gap-1.5" data-kasl-member-image="">
      <p className={labelClass}>
        {label}
        {required && (
          <span className="text-danger font-normal">{` (${t('kasl.a11y.required')})`}</span>
        )}
      </p>
      <div
        ref={waiting}
        role="group"
        aria-label={label}
        tabIndex={-1}
        className="border-line-input rounded-card min-h-32 border p-4"
      >
        {unavailable ? (
          <p>{t('kasl.member.image.unavailable')}</p>
        ) : failed ? (
          <Notice
            tone="danger"
            title={t('kasl.member.image.loadFailed')}
            actions={
              <Button
                onClick={() => {
                  setCodeFailed(false);
                  if (Editor === null) setAttempt((count) => count + 1);
                  if (usage.isError) void usage.refetch();
                }}
              >
                {t('kasl.member.image.reload')}
              </Button>
            }
          >
            {t('kasl.member.image.loadFailed.help')}
          </Notice>
        ) : (
          <p role="status">{t('kasl.member.image.loading')}</p>
        )}
      </div>
      {notReady && !unavailable && <FieldError>{t('kasl.member.image.notReady')}</FieldError>}
    </div>
  );
}
