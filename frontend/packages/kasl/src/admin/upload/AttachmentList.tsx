import { useKaslAdminT } from '../messages/index.ts';
import { useLayoutEffect, useRef } from 'react';
import { focusByCode } from '../../headless/a11y/focus.tsx';
import { announce } from '../../headless/a11y/live-region.tsx';
import { IconButton } from '../Button.tsx';
import { TrashIcon } from '../icons.tsx';
import { ReorderList } from '../../ui/ReorderList.tsx';
import { FileStatusBadges, useFormatBytes } from './parts.tsx';
import type { ImageFileStatus } from '../../editor/upload/types.ts';

export interface Attachment {
  fileId: string;
  name: string;
  sizeBytes: number;
  /** 파일의 상태(비공개, 격리, 다른 글에서도 사용 중). 글자로 보인다 */
  statuses?: readonly ImageFileStatus[];
}

export interface AttachmentListProps {
  /** 목록의 이름 (예: "첨부 파일 순서") */
  label: string;
  items: readonly Attachment[];
  /** 새 순서를 받는다 */
  onReorder: (items: Attachment[]) => void;
  /**
   * 목록에서 뺀다. 확인을 묻지 않는다: 실제 삭제는 글을 저장할 때 연결이 풀리면서 일어나고,
   * 저장 전에는 다시 올리거나 저장하지 않고 나가면 되돌아간다.
   */
  onRemove: (item: Attachment) => void;
}

/**
 * 첨부 파일 목록: 이름·크기·상태를 글자로 보이고, 순서 바꾸기(`ReorderList`)와 빼기를 한다.
 * 뺀 뒤 초점은 다음 항목의 [제거] 버튼으로, 마지막 항목이었으면 앞 항목으로, 목록이 비면 "없음" 안내로 간다.
 */
export function AttachmentList({ label, items, onReorder, onRemove }: AttachmentListProps) {
  const t = useKaslAdminT();
  const formatBytes = useFormatBytes();
  const rootRef = useRef<HTMLDivElement>(null);
  const emptyRef = useRef<HTMLParagraphElement>(null);
  /** 방금 뺀 항목의 자리. 그 자리에 온 항목으로 초점을 옮긴다 */
  const removedAt = useRef<number | null>(null);

  useLayoutEffect(() => {
    const index = removedAt.current;
    if (index === null) return;
    removedAt.current = null;
    const buttons = rootRef.current?.querySelectorAll<HTMLElement>('[data-attachment-remove]');
    const target = buttons?.[Math.min(index, (buttons.length || 1) - 1)];
    if (target !== undefined) focusByCode(target);
    else if (emptyRef.current !== null) focusByCode(emptyRef.current);
  }, [items]);

  return (
    <div ref={rootRef}>
      {items.length === 0 ? (
        <p ref={emptyRef} tabIndex={-1} className="text-text-muted">
          {t('kasl.attachment.empty')}
        </p>
      ) : (
        <ReorderList
          label={label}
          items={items}
          getId={(item) => item.fileId}
          getName={(item) => item.name}
          renderItem={(item) => (
            <span className="flex flex-wrap items-center gap-2">
              <span className="min-w-0 break-all">{item.name}</span>
              <span className="text-text-muted">{formatBytes(item.sizeBytes)}</span>
              <FileStatusBadges statuses={item.statuses ?? []} />
              <IconButton
                size="sm"
                className="text-text"
                data-attachment-remove=""
                label={t('kasl.attachment.remove', { name: item.name })}
                onClick={() => {
                  removedAt.current = items.indexOf(item);
                  onRemove(item);
                  announce(t('kasl.attachment.removed', { name: item.name }));
                }}
              >
                <TrashIcon />
              </IconButton>
            </span>
          )}
          onReorder={(next) => {
            onReorder(next);
          }}
        />
      )}
    </div>
  );
}
