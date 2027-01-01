import {
  type ReactNode,
  createContext,
  useCallback,
  useContext,
  useId,
  useLayoutEffect,
  useMemo,
  useState,
} from 'react';

type Report = (id: string, unsaved: boolean) => void;

const UnsavedContext = createContext<Report | null>(null);

/** 한 화면에 흩어진 폼들의 "저장하지 않은 입력"을 모은 것 */
export interface UnsavedInputs {
  /** 저장하지 않은 입력이 하나라도 있는지 */
  any: boolean;
  /** 폼들이 알리는 자리. `UnsavedInputsProvider`에 준다 */
  report: Report;
}

/**
 * 저장을 따로 하는 폼이 여럿인 화면(탭으로 나눈 화면)에서 저장하지 않은 입력을 모은다. 라우터는 화면을 떠나기 전의 확인을 하나만 받으므로
 * 폼마다 걸지 않고, 폼은 `useReportUnsaved`로 알리고 화면이 `any`로 하나만 건다.
 */
export function useUnsavedInputs(): UnsavedInputs {
  const [ids, setIds] = useState<readonly string[]>([]);
  const report = useCallback<Report>((id, unsaved) => {
    setIds((current) => {
      if (current.includes(id) === unsaved) return current;
      return unsaved ? [...current, id] : current.filter((each) => each !== id);
    });
  }, []);
  const any = ids.length > 0;
  return useMemo(() => ({ any, report }), [any, report]);
}

export function UnsavedInputsProvider({
  inputs,
  children,
}: {
  inputs: UnsavedInputs;
  children: ReactNode;
}) {
  return <UnsavedContext value={inputs.report}>{children}</UnsavedContext>;
}

/**
 * 이 폼에 저장하지 않은 입력이 있는지를 폼을 담은 화면에 알린다. 회원의 내 정보처럼 따로 저장하는 폼이 여럿인 화면은 이 값을 모아, 회원이
 * 저장하지 않고 떠나려 할 때 한 번만 확인한다. 사이트가 내 정보에 더하는 구역(`memberSections`)에 저장 버튼이 있으면 부른다. 폼이
 * 사라지면(저장한 뒤 닫힘 등) 알린 것도 저절로 거둔다.
 *
 * ```tsx
 * useReportUnsaved(term !== saved.term);
 * ```
 *
 * 확인 창은 이 함수가 띄우지 않는다. 값을 모으지 않는 화면(사이트가 만든 화면)에서는 아무 일도 하지 않고 거짓을 돌려주므로, 그런 화면은
 * `useLeaveConfirm`(`@isaacwell/kasl/site`)으로 확인한다. 값을 모으는 화면 안에서는 `useLeaveConfirm`을 함께 쓰지 않는다.
 *
 * @param unsaved 지금 값이 저장된 값(처음 값)과 다른지. 회원이 값을 되돌리면 거짓이 되도록 "입력한 적이 있는지"가 아니라 값으로 비교한다
 * @returns 값을 모으는 화면 안인지
 */
export function useReportUnsaved(unsaved: boolean): boolean {
  const id = useId();
  const report = useContext(UnsavedContext);
  useLayoutEffect(() => {
    if (report === null || !unsaved) return undefined;
    report(id, true);
    return () => {
      report(id, false);
    };
  }, [report, id, unsaved]);
  return report !== null;
}

/** 두 값의 내용이 같은지. 글의 앞뒤 공백은 보지 않는다: 저장할 때 서버가 떼어 내므로 저장한 뒤에도 다른 것으로 남는다 */
export function sameValues(a: unknown, b: unknown): boolean {
  return contentOf(a) === contentOf(b);
}

function contentOf(value: unknown): string {
  return JSON.stringify(value, (_key, each: unknown) =>
    typeof each === 'string' ? each.trim() : each,
  );
}
