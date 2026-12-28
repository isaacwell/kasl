import { useQuery } from '@tanstack/react-query';
import { type KeyboardEvent, useDeferredValue, useId, useState } from 'react';
import type { ApiClient, RequestOptions } from '../../api/client.ts';
import { apiKey } from '../../api/query.ts';
import { isComposingKey } from '../../headless/a11y/keys.ts';
import { announce } from '../../headless/a11y/live-region.tsx';
import { Button } from '../../ui/Button.tsx';
import { CloseIcon } from '../../ui/icons.tsx';
import { Combobox } from '../../ui/Combobox.tsx';
import { useAuth } from '../auth/AuthProvider.tsx';
import { useKaslAdminT } from '../messages/index.ts';

/** 태그 하나의 최대 길이(코드 포인트). 서버 `TagNames.MAX_LENGTH`와 같다 */
export const TAG_MAX_LENGTH = 30;
/** 글 하나의 태그 수. 서버 `TagNames.MAX_TAGS`와 같다 */
export const TAG_MAX_COUNT = 10;
/** 태그에 쓸 수 없는 글자. 서버 `TagNames.FORBIDDEN`과 같다 */
const FORBIDDEN = /[/\\?#%,]/u;

/** 태그 입력 제안 API의 주소 (`TagAdminController`) */
export const tagSuggestionsUrl = (type: string, locale: string, q: string) => {
  const params = new URLSearchParams({ locale });
  if (q.trim() !== '') params.set('q', q.trim());
  return `/api/admin/tags/${encodeURIComponent(type)}?${params.toString()}`;
};

/** 태그 입력 제안을 부른다. 그 종류의 메뉴 조회 권한이 없으면 403이다 */
export function fetchTagSuggestions(
  client: ApiClient,
  type: string,
  locale: string,
  q: string,
  options?: RequestOptions,
): Promise<string[]> {
  return client.get<string[]>(tagSuggestionsUrl(type, locale, q), options);
}

/**
 * 입력한 글자를 태그 이름으로 다듬는다(서버 `TagNames`와 같은 규칙): 앞뒤·이어진 공백, 앞의 `#`.
 * 저장할 때 서버가 다시 정규화하므로 이것은 화면에서 미리 알리기 위한 것이다.
 */
export function cleanTag(raw: string): string {
  return raw
    .normalize('NFC')
    .replace(/\s+/gu, ' ')
    .trim()
    .replace(/^[#\s]+/u, '');
}

/** 글자 수(코드 포인트). 서버가 세는 방식과 같다 */
function codePoints(text: string): number {
  return (text.match(/./gsu) ?? []).length;
}

export interface TagsFieldProps {
  /** 칸의 이름 (예: "태그") */
  label: string;
  /** 콘텐츠 종류 (`ContentType`의 이름, 예: `notice`). 입력 제안을 그 종류의 태그에서 찾는다 */
  type: string;
  /** 글의 언어. 태그는 언어마다 따로다 */
  locale: string;
  value: readonly string[];
  onChange: (value: string[]) => void;
  /** 서버가 이 칸을 거부한 이유 */
  error?: string | undefined;
}

/**
 * 관리자 글 편집 화면의 태그 칸. 글자를 치면 이 종류·언어에 이미 쓰인 태그가 자동 완성 목록(KASL `Combobox`, APG)으로 뜬다.
 *
 * - 붙이기: 목록에서 고르거나, 글자를 친 뒤 Enter 또는 [태그 추가]. 쉼표로 여러 개를 한 번에 붙일 수 있다.
 * - 붙인 태그는 칸 아래의 목록(`<ul>`)에 있고, 태그마다 [제거] 버튼이 있다("행사 태그 제거"). 붙이고 뺀 결과는 알림 영역으로 읽힌다.
 *   빼면 초점은 입력란으로 돌아온다(누른 버튼이 사라진다).
 * - 대소문자만 다른 태그는 같은 태그다. 서버가 저장할 때 다시 정규화하고, 같은 종류·언어에 이미 쓰인 모양으로 맞춘다.
 *
 * 사람 확인(국내 화면 낭독기): 콤보 상자의 확인 항목(`Combobox`)과 함께, 태그 목록의 이름과 개수, [제거] 버튼의 이름이 읽히는지.
 */
export function TagsField({ label, type, locale, value, onChange, error }: TagsFieldProps) {
  const t = useKaslAdminT();
  const { client } = useAuth();
  const inputId = useId();
  const listId = useId();
  const [text, setText] = useState('');
  const [problem, setProblem] = useState<string | null>(null);
  /** 친 태그가 모두 이미 붙어 있었다(오류가 아니라 안내다) */
  const [already, setAlready] = useState(false);
  const query = useDeferredValue(cleanTag(text));
  const suggestions = useQuery({
    queryKey: apiKey(tagSuggestionsUrl(type, locale, query)),
    queryFn: ({ signal }) => fetchTagSuggestions(client, type, locale, query, { signal }),
    staleTime: 30_000,
    retry: false,
  });
  const taken = new Set(value.map((tag) => tag.toLowerCase()));
  const options = (suggestions.data ?? [])
    .filter((tag) => !taken.has(tag.toLowerCase()))
    .map((tag) => ({ value: tag, label: tag }));

  /** 글자(쉼표로 여럿)를 태그로 붙인다. 하나라도 규칙에 어긋나면 아무것도 붙이지 않고 이유를 보인다 */
  const add = (raw: string) => {
    const names = raw
      .split(',')
      .map(cleanTag)
      .filter((name) => name !== '');
    if (names.length === 0) return;
    const invalid = names.find((name) => FORBIDDEN.test(name));
    if (invalid !== undefined) {
      setProblem(t('kasl.content.tags.invalidChar'));
      return;
    }
    if (names.some((name) => codePoints(name) > TAG_MAX_LENGTH)) {
      setProblem(t('kasl.content.tags.tooLong', { max: TAG_MAX_LENGTH }));
      return;
    }
    const next = [...value];
    const seen = new Set(taken);
    for (const name of names) {
      if (!seen.has(name.toLowerCase())) {
        seen.add(name.toLowerCase());
        next.push(name);
      }
    }
    if (next.length > TAG_MAX_COUNT) {
      setProblem(t('kasl.content.tags.tooMany', { max: TAG_MAX_COUNT }));
      return;
    }
    setProblem(null);
    setAlready(false);
    setText('');
    if (next.length === value.length) {
      // 입력란만 비고 칩은 그대로라 눈으로는 알 수 없다: 칸 아래에도 남긴다(다시 입력하면 지운다)
      setAlready(true);
      announce(t('kasl.content.tags.already'));
      return;
    }
    onChange(next);
    announce(t('kasl.content.tags.added', { tags: next.slice(value.length).join(', ') }));
  };

  const remove = (tag: string) => {
    onChange(value.filter((item) => item !== tag));
    announce(t('kasl.content.tags.removed', { tag }));
    document.getElementById(inputId)?.focus();
  };

  const onKeyDown = (event: KeyboardEvent<HTMLDivElement>) => {
    // 목록의 선택지를 고르는 Enter는 콤보 상자가 먼저 받는다(defaultPrevented). 남은 Enter는 친 글자를 붙인다(폼 제출이 아니다)
    if (event.key !== 'Enter' || event.defaultPrevented || isComposingKey(event)) return;
    if (!(event.target instanceof HTMLInputElement)) return;
    event.preventDefault();
    add(text);
  };

  const shownError = problem ?? error;
  return (
    <div className="flex flex-col gap-3" data-kasl-tags-field="">
      {/* Enter를 가로채려고 감싼 상자다. 키 입력은 안의 입력란이 받는다 */}
      {/* eslint-disable-next-line jsx-a11y/no-static-element-interactions */}
      <div onKeyDown={onKeyDown}>
        <Combobox
          id={inputId}
          label={label}
          help={t('kasl.content.tags.help', { max: TAG_MAX_COUNT, length: TAG_MAX_LENGTH })}
          error={shownError ?? undefined}
          options={options}
          filter={false}
          value={null}
          inputValue={text}
          onInputChange={(next) => {
            setText(next);
            if (problem !== null) setProblem(null);
            if (already) setAlready(false);
          }}
          onChange={(picked) => {
            if (picked !== null) add(picked);
          }}
          inputProps={{ maxLength: 200 }}
          // [태그 추가]는 입력란 옆의 같은 줄·같은 높이에 붙어 도움말·오류가 늘어도 움직이지 않는다
          aside={
            <Button
              onClick={() => {
                add(text);
              }}
            >
              {t('kasl.content.tags.add')}
            </Button>
          }
        />
      </div>
      {already && (
        <p className="text-text-muted" data-kasl-tags-already="">
          {t('kasl.content.tags.already')}
        </p>
      )}
      {value.length === 0 ? (
        <p className="text-text-muted">{t('kasl.content.tags.none')}</p>
      ) : (
        <ul
          id={listId}
          aria-label={t('kasl.content.tags.listLabel', { label, count: value.length })}
          className="flex flex-wrap gap-2"
        >
          {value.map((tag) => (
            // 칩 [글자 | ×]: × 칸이 칩 끝을 채우고, 초점은 칩 전체의 선과 × 칸 바탕으로 보인다
            <li
              key={tag}
              className="border-line rounded-control has-focus-visible:outline-focus-ring flex items-stretch border has-focus-visible:outline-2 has-focus-visible:outline-offset-2 has-focus-visible:outline-solid"
            >
              <span className="self-center py-1 ps-3 pe-2.5">{tag}</span>
              <button
                type="button"
                aria-label={t('kasl.content.tags.remove', { tag })}
                className="text-text hover:bg-text/8 focus-visible:bg-text/8 rounded-e-control before:border-line relative inline-flex min-h-8 w-8 shrink-0 cursor-pointer items-center justify-center before:absolute before:inset-y-1.5 before:start-0 before:border-s focus-visible:outline-transparent"
                onClick={() => {
                  remove(tag);
                }}
              >
                <CloseIcon className="size-4" />
              </button>
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}
