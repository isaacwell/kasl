import { useCallback, useLayoutEffect, useRef, useState } from 'react';

/** 폼 하나의 바탕 */
export interface HeldForm<Data> {
  /** 폼의 `key`. 바뀌면 폼을 새로 만들어 최신 값으로 채운다. 고치는 동안에는 바뀌지 않는다 */
  key: string;
  /** 폼을 채운 내용. 저장할 때 보낼 버전도 여기서 읽는다 */
  data: Data;
  /** 고치는 중인지 */
  edited: boolean;
  /** 칸을 고칠 때마다 부른다. 처음 값으로 되돌렸으면 `false`를 준다 */
  edit: (edited?: boolean) => void;
}

export interface HeldForms<Data> {
  /** 이름으로 폼을 하나 얻는다. 한 화면에서 따로 저장하는 폼마다 이름을 준다 */
  form: (name: string) => HeldForm<Data>;
  /** 고치는 폼이 있는데 그 사이 다른 곳에서 바뀌었는지. 참이면 `ConflictNotice`를 보인다 */
  stale: boolean;
  /**
   * 이 화면에서 한 일이 성공했다. 새 내용을 쿼리에 넣기 **전에** 부른다. `from`에서 시작해 고치던 다른 폼은 `next`를 바탕으로 삼아
   * 새 버전으로 저장한다. `saved`는 이 일로 저장한 폼의 이름이다: 새 내용이 오면 그 값으로 다시 채운다
   */
  done: (from: Data, next: Data, saved?: string) => void;
  /** 고치던 것을 모두 버리고 최신 내용으로 다시 채운다([최신 내용 다시 불러오기]) */
  discard: () => void;
  /**
   * 409를 받았을 때 최신 내용을 불러온다. 고치던 폼의 바탕이 최신이 아니면 `'kept'`(폼과 입력한 내용을 그대로 두었다)로 끝난다.
   * `useManageAction`의 `onConflict`가 그대로 돌려준다
   */
  conflict: (load: () => Promise<{ data?: Data | undefined }>) => Promise<'kept' | 'reloaded'>;
}

type Version = string | number | null | undefined;

interface Held<Data> {
  key: string;
  data: Data;
  edited: boolean;
  /** 이 화면의 처리로 바탕을 옮겼지만 새 내용이 아직 화면에 오지 않은 동안의 앞 내용 */
  before?: Data;
}

/**
 * 고치는 동안 폼의 바탕(내용과 버전)을 붙들어 둔다. 버전을 폼의 `key`로만 쓰면 같은 화면의 다른 처리, 409 뒤의 다시 불러오기, 창으로
 * 돌아올 때의 다시 받기가 모두 폼을 새로 만들어 쓰던 글을 말없이 지운다.
 *
 * - 고치지 않은 폼은 새 내용이 오면 그 값으로 다시 채운다.
 * - 고치는 폼은 그대로 두고, 저장할 때 고치기 시작한 때의 버전을 보낸다. 뒤에서 받은 새 버전으로 보내지 않는다: 다른 관리자가 바꾼
 *   것을 모르고 덮어쓰게 된다. 서버가 409로 막고, 화면은 [최신 내용 다시 불러오기]를 누를 때만 다시 채운다.
 * - 이 화면에서 한 처리로 버전이 올랐으면(`done`) 그 버전을 이어받는다.
 *
 * 기록마다 따로 붙들게 상세 컴포넌트에 기록의 번호를 `key`로 준다.
 *
 * ```tsx
 * const forms = useHeldForms(row, (each) => each.version);
 * const form = forms.form('edit');
 * return (
 *   <>
 *     {forms.stale && <ConflictNotice onReload={() => { reloadLatest(query, forms.discard); }} />}
 *     <EditForm key={form.key} row={form.data} onEdit={form.edit} />
 *   </>
 * );
 * ```
 */
export function useHeldForms<Data>(
  latest: Data,
  versionOf: (data: Data) => Version,
): HeldForms<Data> {
  const [round, setRound] = useState(0);
  const [held, setHeld] = useState<Readonly<Record<string, Held<Data>>>>({});
  const version = versionOf(latest);
  // 이름과 함께 폼의 `key`가 된다. 한 부모 안의 폼끼리 겹치지 않는다
  const latestKey = `${String(round)}:${String(version)}`;
  // 저장한 폼은 새 내용이 올 때까지만 붙든다: 그 사이 옛 값으로 한 번 다시 채워지지 않게
  const valid = (entry: Held<Data> | undefined): entry is Held<Data> =>
    entry !== undefined && (entry.edited || versionOf(entry.data) === version);

  const state = useRef({ held, versionOf });
  useLayoutEffect(() => {
    state.current = { held, versionOf };
  });

  const form = (name: string): HeldForm<Data> => {
    const entry = held[name];
    const base = valid(entry)
      ? entry
      : { key: `${name}:${latestKey}`, data: latest, edited: false };
    return {
      ...base,
      edit: (edited = true) => {
        if (base.edited !== edited) {
          setHeld((current) => ({ ...current, [name]: { ...base, edited } }));
        }
      },
    };
  };

  const done = useCallback((from: Data, next: Data, saved?: string) => {
    const version = state.current.versionOf;
    setHeld((current) =>
      Object.fromEntries(
        Object.entries(current).map(([name, entry]) => {
          if (name === saved) return [name, { ...entry, edited: false }];
          return entry.edited && version(entry.data) === version(from)
            ? [name, { ...entry, data: next, before: from }]
            : [name, entry];
        }),
      ),
    );
  }, []);

  const discard = useCallback(() => {
    setHeld({});
    setRound((count) => count + 1);
  }, []);

  const conflict = useCallback(async (load: () => Promise<{ data?: Data | undefined }>) => {
    const { data } = await load();
    const { held: now, versionOf: version } = state.current;
    if (data === undefined) return 'reloaded';
    const kept = Object.values(now).some(
      (entry) => entry.edited && version(entry.data) !== version(data),
    );
    return kept ? 'kept' : 'reloaded';
  }, []);

  return {
    form,
    stale: Object.values(held).some(
      (entry) =>
        entry.edited &&
        versionOf(entry.data) !== version &&
        (entry.before === undefined || versionOf(entry.before) !== version),
    ),
    done,
    discard,
    conflict,
  };
}

/** 고치는 칸들의 값 */
export interface HeldDraft<Values extends object> {
  /** 고친 칸은 고친 값, 고치지 않은 칸은 최신 값 */
  values: Values;
  change: (patch: Partial<Values>) => void;
}

/**
 * 칸의 값을 화면 하나가 쥐는 폼(`HeldForm`의 `key`를 줄 컴포넌트가 따로 없는 화면)의 값. 고친 칸만 기억하므로 고치지 않은 칸에는
 * 늘 최신 값이 보인다. 저장했거나 [최신 내용 다시 불러오기]를 눌러 폼의 `key`가 바뀌면 고친 값을 버린다.
 */
export function useHeldDraft<Data, Values extends object>(
  form: HeldForm<Data>,
  latest: Values,
): HeldDraft<Values> {
  const [draft, setDraft] = useState<{ key: string; edits: Partial<Values> }>({
    key: form.key,
    edits: {},
  });
  const { key, edit } = form;
  return {
    values: draft.key === key ? { ...latest, ...draft.edits } : latest,
    change: (patch) => {
      setDraft((current) => ({
        key,
        edits: { ...(current.key === key ? current.edits : {}), ...patch },
      }));
      edit();
    },
  };
}
