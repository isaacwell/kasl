import { useLayoutEffect, useRef, useState } from 'react';
import type { RequestOptions } from '../api/client.ts';
import {
  type ExposureWarningFinding,
  exposureFindings,
  withExposureConfirmed,
} from '../api/exposure.ts';
import { focusByCode } from '../headless/a11y/focus.tsx';
import { useSiteUiT } from './messages/index.ts';
import { primaryButtonClass, subtleButtonClass } from './parts.tsx';

/** 개인정보 노출 경고의 상태. `useExposureWarning()`이 만들고 `ExposureWarning`이 그린다 */
export interface ExposureWarningState {
  /** 경고할 것(경고가 없으면 `null`) */
  findings: readonly ExposureWarningFinding[] | null;
  /**
   * 이번에 보낼 요청의 옵션. 경고의 [그대로 등록]을 눌렀으면 확인 헤더를 붙인다.
   * 한 번 읽으면 다시 확인해야 한다(고친 뒤 다시 걸리면 또 묻는다)
   */
  options: (base?: RequestOptions) => RequestOptions;
  /** [그대로 등록]을 눌렀다 */
  confirm: () => void;
  /** 보내기의 오류가 노출 경고면 경고를 보이고 `true` */
  warned: (error: unknown) => boolean;
  /** 경고를 닫는다(저장했거나 [수정]) */
  clear: () => void;
}

/**
 * 공개 화면에서 글을 쓰는 폼(회원 글 등)의 개인정보 노출 경고 (보호법 제34조의2 ①).
 * 서버가 판정한다: 확인 없이 보낸 글에 주민등록번호 등으로 보이는 값이 있으면 422 `exposure-warning`으로 되돌리고,
 * 폼은 `warned(error)`로 경고를 보인다. [그대로 등록]은 폼을 다시 제출하고, 그때 `options()`가 확인 헤더를 붙인다.
 * 경고를 보였으면 `onSubmit`은 `{}`를 돌려준다: 아직 저장되지 않았으니 저장한 뒤의 일(화면 이동, `allowNext()`)을 하지 않는다.
 *
 * ```tsx
 * const exposure = useExposureWarning();
 * onSubmit: async (values) => {
 *   try {
 *     await api.post(url, values, exposure.options());
 *     exposure.clear();
 *   } catch (error) {
 *     if (exposure.warned(error)) return {};
 *     throw error;
 *   }
 * }
 * …
 * <ExposureWarning state={exposure} onFix={() => focus(body)} />
 * ```
 */
export function useExposureWarning(): ExposureWarningState {
  const [findings, setFindings] = useState<readonly ExposureWarningFinding[] | null>(null);
  const confirmed = useRef(false);
  return {
    findings,
    options: (base = {}) => {
      const value = confirmed.current;
      confirmed.current = false;
      return value ? withExposureConfirmed(base) : base;
    },
    confirm: () => {
      confirmed.current = true;
    },
    warned: (error) => {
      const found = exposureFindings(error);
      if (found === null) return false;
      setFindings(found);
      return true;
    },
    clear: () => {
      setFindings(null);
      confirmed.current = false;
    },
  };
}

export interface ExposureWarningProps {
  state: ExposureWarningState;
  /** [수정]: 경고를 닫은 뒤 부른다. 고칠 칸으로 초점을 옮긴다 */
  onFix?: () => void;
  /** 바깥 상자의 클래스 */
  className?: string;
}

/** 찾은 것의 모양: 노출 경고(422)와 가린 글의 이유가 같다 */
type FindingLike = Pick<ExposureWarningFinding, 'field' | 'kind' | 'count' | 'list'>;

/** 찾은 것의 목록(종류·건수, 값은 보이지 않는다) */
function FindingList({ findings }: { findings: readonly FindingLike[] }) {
  const t = useSiteUiT();
  // 공개 화면은 등급을 보이지 않으므로 같은 자리·종류를 한 줄로 합친다(건수는 더하고, 목록 형태가 하나라도 있으면 목록으로)
  const merged = new Map<string, FindingLike>();
  for (const finding of findings) {
    const key = `${finding.field}-${finding.kind}`;
    const seen = merged.get(key);
    merged.set(
      key,
      seen === undefined
        ? finding
        : { ...seen, count: seen.count + finding.count, list: seen.list || finding.list },
    );
  }
  const field = (name: string) =>
    name === 'title'
      ? t('kasl.shell.exposure.field.title')
      : name === 'body'
        ? t('kasl.shell.exposure.field.body')
        : name;
  return (
    <ul className="mt-2 list-disc ps-5">
      {[...merged.entries()].map(([key, finding]) => (
        <li key={key}>
          {t(finding.list ? 'kasl.shell.exposure.finding.list' : 'kasl.shell.exposure.finding', {
            field: field(finding.field),
            kind: t(`kasl.shell.exposure.kind.${finding.kind}`),
            count: finding.count,
          })}
        </li>
      ))}
    </ul>
  );
}

/**
 * 개인정보 노출 경고. 무엇이(종류·건수, 값은 보이지 않는다) 어디에 있는지와, 그대로 등록하면 다른 사람이 볼 수 있다는 것을 알린다.
 * 경고가 뜨면 초점을 경고 글로 옮긴다(보내는 동안 제출 버튼이 잠겨 초점이 문서 처음으로 떨어지기 때문이다). 다음 Tab은 [수정]이고,
 * [그대로 등록]은 그 뒤에 둔다: Enter를 한 번 더 눌러 확인 없이 올리지 않게 한다. [그대로 등록]은 폼의 제출 버튼이다.
 */
export function ExposureWarning({
  state,
  onFix,
  className = 'border-danger rounded-card mb-4 border-2 p-4',
}: ExposureWarningProps) {
  const t = useSiteUiT();
  const message = useRef<HTMLParagraphElement | null>(null);
  const { findings } = state;
  // 경고를 받을 때마다(같은 내용이어도 새 배열이다) 경고 글로 초점을 옮긴다
  useLayoutEffect(() => {
    if (findings !== null && message.current !== null) focusByCode(message.current);
  }, [findings]);
  if (findings === null) return null;
  return (
    <div className={className} data-kasl-exposure-warning="">
      <p ref={message} tabIndex={-1} className="font-bold">
        {t('kasl.shell.exposure.title')}
      </p>
      <p className="mt-2">{t('kasl.shell.exposure.body')}</p>
      <FindingList findings={findings} />
      <div className="mt-3 flex flex-wrap gap-3">
        <button
          type="button"
          className={subtleButtonClass}
          onClick={() => {
            state.clear();
            onFix?.();
          }}
        >
          {t('kasl.shell.exposure.fix')}
        </button>
        <button type="submit" className={primaryButtonClass} onClick={state.confirm}>
          {t('kasl.shell.exposure.proceed')}
        </button>
      </div>
    </div>
  );
}

export interface ExposureHiddenNoticeProps {
  /** 가릴 때 찾은 것(종류·건수). 가린 기록이 정리돼 모르면 빈 목록 */
  found: readonly FindingLike[];
  /** 작성자가 고친 뒤 관리자의 확인을 기다리는지 */
  authorEdited: boolean;
  /** 바깥 상자의 클래스 */
  className?: string;
}

/**
 * 개인정보 노출로 가린 글의 작성자에게 보이는 안내: 왜 가렸는지(종류·건수, 값은 보이지 않는다), 지금은 작성자만 본다는 것,
 * 고치면 관리자가 확인한 뒤 다시 보인다는 것. 고친 뒤에는 확인을 기다린다고 알린다. 다른 사람에게는 이 글이 오지 않는다.
 */
export function ExposureHiddenNotice({
  found,
  authorEdited,
  className = 'border-warning rounded-card mb-4 border-2 p-4',
}: ExposureHiddenNoticeProps) {
  const t = useSiteUiT();
  return (
    <div className={className} data-kasl-exposure-hidden="">
      <p className="font-bold">{t('kasl.shell.exposureHidden.title')}</p>
      <p className="mt-2">{t('kasl.shell.exposureHidden.body')}</p>
      {found.length > 0 && <FindingList findings={found} />}
      <p className="mt-2">
        {t(authorEdited ? 'kasl.shell.exposureHidden.edited' : 'kasl.shell.exposureHidden.fix')}
      </p>
    </div>
  );
}
