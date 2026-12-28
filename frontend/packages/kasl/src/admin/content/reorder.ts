import { useKaslAdminT } from '../messages/index.ts';
import { useCallback, useEffect, useRef, useState } from 'react';
import { isApiError } from '../../api/errors.ts';
import { describeManageError } from '../manage/actions.ts';
import { useShowFailure } from '../Failure.tsx';

export interface ReorderSaveOptions<Item, Id extends string | number> {
  /** 서버가 준 순서의 목록 */
  items: readonly Item[];
  getId: (item: Item) => Id;
  /** 새 순서를 서버에 저장한다 (`PUT /api/admin/<기능>-items/order { ids }`). 항목 전부를 한 번씩 담는다 */
  save: (ids: Id[]) => Promise<unknown>;
  /** 저장한 뒤(성공이든 실패든) 목록을 맞춘다. 보통 목록 쿼리를 다시 불러온다. 끝날 때까지 기다린다 */
  onSettled?: () => unknown;
}

export interface ReorderSave<Item> {
  /** 화면에 보일 순서. 저장을 기다리는 동안에는 사용자가 바꾼 순서다 */
  items: readonly Item[];
  /** `<ReorderList onReorder>`에 넘긴다 */
  reorder: (next: Item[]) => void;
  /** 저장 중인지 */
  saving: boolean;
}

/**
 * `ReorderList`의 새 순서를 서버에 저장한다.
 *
 * - 낙관적으로 바꾼다: 누르는 즉시 화면의 순서가 바뀌고(초점이 옮긴 항목의 버튼에 남는다) 저장은 뒤에서 한다.
 * - 겹쳐 보내지 않는다: 저장 중에 또 옮기면 기다렸다가 **마지막 순서만** 한 번 더 보낸다.
 * - 실패하면 서버의 순서로 되돌리고 오류 대화상자로 알린다. 목록이 그사이 달라졌으면(400) 서버가 말한 이유에 다시 불러왔다는 안내를
 *   붙인다.
 */
export function useReorderSave<Item, Id extends string | number>(
  options: ReorderSaveOptions<Item, Id>,
): ReorderSave<Item> {
  const t = useKaslAdminT();
  const showFailure = useShowFailure();
  /** 사용자가 바꾼 순서. 서버의 순서와 같아지면(저장이 끝나면) null */
  const [optimistic, setOptimistic] = useState<readonly Item[] | null>(null);
  const [saving, setSaving] = useState(false);
  const running = useRef(false);
  const queued = useRef<readonly Item[] | null>(null);
  const latest = useRef(options);
  useEffect(() => {
    latest.current = options;
  });

  const send = useCallback(
    async (first: readonly Item[]): Promise<void> => {
      running.current = true;
      setSaving(true);
      let order = first;
      for (;;) {
        let failed = false;
        try {
          const { getId, save } = latest.current;
          await save(order.map(getId));
        } catch (error) {
          failed = true;
          const reloaded = latest.current.onSettled !== undefined;
          const described = isApiError(error, 'validation')
            ? {
                message: `${error.fieldErrors[0]?.message ?? t('kasl.content.reorder.stale')} ${t(
                  reloaded ? 'kasl.content.reorder.reloaded' : 'kasl.manage.conflict.refresh',
                )}`,
                tone: 'danger' as const,
              }
            : describeManageError(error, t, { reloaded });
          if (described !== null) {
            showFailure(described.message, { title: t('kasl.content.reorder.failed') });
          }
        }
        // 저장하는 동안 또 옮겼으면 마지막 순서만 이어서 보낸다. 실패했으면 그 순서도 버리고 서버의 순서로 돌아간다
        let pending = failed ? null : queued.current;
        queued.current = null;
        if (pending === null) {
          try {
            await latest.current.onSettled?.();
          } catch {
            // 다시 불러오기가 실패하면 목록 쿼리가 자기 오류 상태를 보인다
          }
          // 목록을 맞추는 동안 옮긴 것
          pending = queued.current;
          queued.current = null;
        }
        if (pending === null) break;
        order = pending;
      }
      running.current = false;
      setSaving(false);
      setOptimistic(null);
    },
    [showFailure, t],
  );

  const reorder = useCallback(
    (next: Item[]) => {
      setOptimistic(next);
      if (running.current) queued.current = next;
      else void send(next);
    },
    [send],
  );

  return { items: optimistic ?? options.items, reorder, saving };
}
