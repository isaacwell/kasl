import { type ReactNode, type Ref, useEffect, useRef, useState } from 'react';
import type { PageResponse } from '../api/types.ts';
import { formatNumber } from '../i18n/format.ts';
import { useLocale } from '../i18n/react.tsx';
import { useKaslAdminT } from './messages/index.ts';
import { type PickerItem, SearchPicker } from './SearchPicker.tsx';

/** 찾은 대상 하나. 서버의 대상 찾기(`RetentionHoldTargetFinder`) 결과와 같은 모양이다. 종류가 주지 못하는 값은 null이다 */
export interface TargetCandidate {
  id: number;
  /** 제목이나 이름. 없으면 빈 글이고 번호로 보인다 */
  label: string;
  author: string | null;
  /** 한국 날짜 `YYYY-MM-DD` */
  date: string | null;
  /** 상태의 이름("공개") */
  status: string | null;
  detail: string | null;
  /** 새 창으로 열어 볼 공개 화면의 주소. 주는 종류에만 [열기]가 보인다 */
  publicPath?: string | null;
}

/** 닉네임과 이메일로 찾는 종류 */
const MEMBER_TYPE = 'member';
/** 제목 없이 본문의 앞부분으로 보이는 종류 */
const COMMENT_TYPE = 'comment';

export interface TargetPickerProps {
  label: string;
  /** 늘 보이는 도움말 */
  help?: ReactNode;
  /** (?)로 펼치는 보조 도움말 */
  moreHelp?: ReactNode;
  required?: boolean;
  error?: string | undefined;
  /** 대상의 종류 키(`board-post`). 종류를 바꾸는 화면은 고른 것도 함께 비운다 */
  type: string;
  /** 종류의 이름. 찾기 버튼과 표 제목에 쓴다("게시물 찾기") */
  typeName: string;
  /** 사람이 쓴 글이라 날짜가 작성일인지 */
  written?: boolean;
  /** 고른 대상의 id(글자). 고르지 않았으면 빈 목록 */
  value: readonly string[];
  onChange: (ids: string[]) => void;
  /** 대상을 찾는다. 최근 것부터 한 페이지씩 준다 */
  search: (
    query: string,
    page: number,
    size: number,
    signal: AbortSignal,
  ) => Promise<PageResponse<TargetCandidate>>;
  /** 주소 등으로 번호만 들어온 대상의 이름을 묻는다. 없는 대상이면 null. 주지 않으면 "12번"으로 보인다 */
  describe?: (id: string) => Promise<TargetCandidate | null>;
  /** 한 번에 고를 수 있는 수. 기본 1(하나만 고르는 표가 된다) */
  max?: number;
  /** 오류가 났을 때 초점을 옮길 자리: 찾기 버튼 */
  inputRef?: Ref<HTMLButtonElement>;
}

/**
 * 글·기록을 번호 대신 대화상자의 표에서 찾아 고르는 칸. 자동 삭제 보류의 대상, 기관·개인 요청과 법적 요청의 대상 글, 감사 로그의
 * 대상 필터가 함께 쓰고, 사이트의 관리자 화면도 쓸 수 있다.
 *
 * - 폼에는 고른 것의 목록과 [게시물 찾기] 같은 버튼만 있다. 대화상자에서 고르고 [선택]을 눌러야 값이 바뀐다.
 * - `max`가 1이면 하나만 고른다. 그보다 크면 검색어나 페이지를 바꿔도 고른 것이 남는다.
 * - 결과를 보는 것은 서버가 페이지마다 개인정보 열람으로 기록한다. 검색어는 기록하지 않는다.
 */
export function TargetPicker({
  label,
  help,
  moreHelp,
  required,
  error,
  type,
  typeName,
  written = type === COMMENT_TYPE,
  value,
  onChange,
  search,
  describe,
  max = 1,
  inputRef,
}: TargetPickerProps) {
  const t = useKaslAdminT();
  const locale = useLocale();
  const [known, setKnown] = useState<ReadonlyMap<string, TargetCandidate | 'missing'>>(new Map());
  const asked = useRef(new Set<string>());

  // 이름을 모르는 고른 것(주소로 들어온 번호)은 한 번만 묻는다
  const valueKey = value.join(' ');
  useEffect(() => {
    if (describe === undefined) return;
    for (const id of value) {
      if (known.has(id) || asked.current.has(id)) continue;
      asked.current.add(id);
      describe(id).then(
        (found) => {
          setKnown((current) => new Map(current).set(id, found ?? 'missing'));
        },
        () => {
          asked.current.delete(id);
        },
      );
    }
    // 고른 것이 바뀔 때만 묻는다
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [valueKey]);

  const toItem = (found: TargetCandidate): PickerItem => ({
    id: String(found.id),
    name:
      found.label === ''
        ? t('kasl.targetPicker.option.noLabel', { id: found.id })
        : t('kasl.targetPicker.option', { label: found.label, id: found.id }),
    author: found.author,
    date: found.date,
    status: found.status,
    detail: found.detail,
    href: found.publicPath ?? null,
  });

  const member = type === MEMBER_TYPE;
  return (
    <SearchPicker
      label={label}
      help={help}
      moreHelp={moreHelp}
      required={required}
      error={error}
      value={value}
      onChange={onChange}
      max={max}
      limitMessage={(next) =>
        next.length > max ? t('kasl.targetPicker.limit', { max: formatNumber(max, locale) }) : null
      }
      kinds={[
        {
          type,
          label: typeName,
          nameHeader: member
            ? t('kasl.targetPicker.column.memberName')
            : type === COMMENT_TYPE
              ? t('kasl.targetPicker.column.content')
              : t('kasl.picker.column.name'),
          dateHeader: member
            ? t('kasl.targetPicker.column.joined')
            : written
              ? t('kasl.targetPicker.column.written')
              : t('kasl.picker.column.date'),
          empty: t('kasl.targetPicker.empty'),
        },
      ]}
      minLength={1}
      texts={{
        open: t('kasl.targetPicker.open', { typeName }),
        queryHelp: member
          ? t('kasl.targetPicker.query.help.member')
          : type === COMMENT_TYPE
            ? t('kasl.targetPicker.query.help.comment')
            : t('kasl.targetPicker.query.help', { typeName }),
        queryMoreHelp: t('kasl.targetPicker.query.help.more'),
        queryShort: t('kasl.targetPicker.query.required'),
        picked: t('kasl.targetPicker.picked', { typeName }),
        pickedCount: (count) => t('kasl.targetPicker.picked.count', { typeName, count }),
        missing: t('kasl.targetPicker.missing'),
      }}
      search={async (_type, query, page, size, signal) => {
        const found = await search(query, page, size, signal);
        setKnown((current) => {
          const next = new Map(current);
          for (const item of found.items) next.set(String(item.id), item);
          return next;
        });
        return { ...found, items: found.items.map(toItem) };
      }}
      itemOf={(id) => {
        const found = known.get(id);
        return found === undefined || found === 'missing'
          ? {
              id,
              name: t('kasl.targetPicker.option.noLabel', { id }),
              author: null,
              date: null,
              status: null,
              detail: null,
              href: null,
            }
          : toItem(found);
      }}
      isMissing={(id) => known.get(id) === 'missing'}
      inputRef={inputRef}
    />
  );
}
