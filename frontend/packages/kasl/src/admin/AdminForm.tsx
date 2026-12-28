// 폼과 입력 칸은 공용 기본 UI(`@isaacwell/kasl/ui`)의 것이다. 관리자 화면은 모두 이 파일에서 가져온다
import {
  type RefObject,
  useCallback,
  useId,
  useLayoutEffect,
  useMemo,
  useRef,
  useState,
} from 'react';
import { Form, type FormProps } from '../ui/form.tsx';
import { useLeaveGuard } from './content/edit.tsx';
import { useKaslAdminT } from './messages/index.ts';
import {
  SEARCH_FORM_CLASS,
  SEARCH_FORM_TITLE_CLASS,
  useInsideSearchPanel,
} from './SearchPanel.tsx';

export {
  type CheckboxChoiceFieldProps,
  type CheckboxFieldProps,
  type FieldRowProps,
  type FieldWidth,
  type FormSectionProps,
  type RadioGroupFieldProps,
  type RadioOption,
  type SelectFieldProps,
  type SelectOption,
  type SwitchFieldProps,
  type TextAreaFieldProps,
  type TextFieldProps,
  CheckboxChoiceField,
  CheckboxField,
  FieldRow,
  FormSection,
  RadioGroupField,
  SelectField,
  SwitchField,
  TextAreaField,
  TextField,
} from '../ui/form.tsx';
export { type NumberFieldProps, NumberField } from '../ui/NumberField.tsx';

/** 폼의 나가기 확인을 끄는 손잡이(`useFormGuard`) */
export interface FormGuard {
  /** 저장했다. 나가기 확인을 끈다. 다른 화면으로 옮기거나 칸을 비우거나 다시 불러오기 **전에** 부른다 */
  saved: () => void;
  /** `AdminForm`이 저장했을 때 할 일을 건다(null이면 뗀다). 화면은 쓰지 않는다 */
  attach: (onSaved: (() => void) | null) => void;
}

/**
 * `AdminForm`의 나가기 확인(`guardLeave`)에 줄 값. 폼은 제출한 결과를 모르므로 화면이 저장했다고 알려야만 확인을 끈다: 입력 오류,
 * 서버의 거절, 확인 대화상자의 [취소] 뒤에는 저장된 것이 없으니 계속 묻는다. `saved()`를 빠뜨리면 저장한 뒤에도 물어서 드러난다.
 *
 * ```tsx
 * const guard = useFormGuard();
 * run(async () => {
 *   await api.save(…);
 *   guard.saved();
 *   await navigate(LIST_PATH);
 * });
 * return <AdminForm guardLeave={guard} onSubmit={submit}>…</AdminForm>;
 * ```
 */
export function useFormGuard(): FormGuard {
  const onSavedRef = useRef<(() => void) | null>(null);
  const saved = useCallback(() => {
    onSavedRef.current?.();
  }, []);
  const attach = useCallback((onSaved: (() => void) | null) => {
    onSavedRef.current = onSaved;
  }, []);
  return useMemo(() => ({ saved, attach }), [saved, attach]);
}

export interface AdminFormProps extends FormProps {
  /**
   * 입력한 뒤 저장하지 않고 다른 화면으로 가거나 창을 닫으려 하면 확인한다(`useLeaveGuard`). `useFormGuard()`의 값을 준다.
   * 답변·처리 사유처럼 긴 글을 쓰는 처리 폼에 준다. 칸에 입력하면 켜지고 `guard.saved()`를 부르면 꺼진다. 검색·필터 폼에는 주지
   * 않는다. 저장 상태를 화면이 직접 쥐는 편집 화면은 `useLeaveGuard`를 쓴다
   */
  guardLeave?: FormGuard;
  /** 칸에 입력했다. 고치는 동안 폼의 바탕을 붙들어 두는 데 쓴다(`useHeldForms`의 `edit`) */
  onEdit?: () => void;
}

/**
 * 관리자 화면의 폼. 공용 `Form`에 나가기 확인(`guardLeave`)을 더했다.
 *
 * `role="search"`이면 제목과 테두리가 있는 검색 조건 영역으로 그린다(`SearchPanel`과 같은 모양). 제목은 `aria-label`의 글이고,
 * 없으면 "검색 조건"이다. 보이는 제목이 곧 영역의 이름이다. `SearchPanel` 안에서는 상자와 제목을 그리지 않는다.
 */
export function AdminForm(props: AdminFormProps) {
  const insidePanel = useInsideSearchPanel();
  return props.role === 'search' && !insidePanel ? (
    <SearchForm {...props} />
  ) : (
    <PlainForm {...props} />
  );
}

function SearchForm({ 'aria-label': title, className = '', children, ...rest }: AdminFormProps) {
  const t = useKaslAdminT();
  const titleId = useId();
  return (
    <PlainForm
      {...rest}
      aria-labelledby={titleId}
      className={`${SEARCH_FORM_CLASS} ${className}`.trim()}
    >
      <p id={titleId} className={SEARCH_FORM_TITLE_CLASS}>
        {title ?? t('kasl.filter.title')}
      </p>
      {children}
    </PlainForm>
  );
}

function PlainForm({
  guardLeave,
  onEdit,
  onInput: input,
  onChange: change,
  onSubmit,
  children,
  ...rest
}: AdminFormProps) {
  const [dirty, setDirty] = useState(false);
  // 저장한 처리 안에서 바로 옮기는 이동도 묻지 않게 한다(입력 상태를 끄는 렌더보다 이동이 먼저 올 수 있다)
  const allowNextRef = useRef<(() => void) | null>(null);
  const attach = guardLeave?.attach;
  useLayoutEffect(() => {
    if (attach === undefined) return undefined;
    attach(() => {
      allowNextRef.current?.();
      setDirty(false);
    });
    return () => {
      attach(null);
    };
  }, [attach]);
  const onInput: AdminFormProps['onInput'] =
    onEdit === undefined
      ? input
      : (event) => {
          onEdit();
          input?.(event);
        };
  const onChange: AdminFormProps['onChange'] =
    onEdit === undefined
      ? change
      : (event) => {
          onEdit();
          change?.(event);
        };
  if (guardLeave === undefined) {
    return (
      <Form onInput={onInput} onChange={onChange} onSubmit={onSubmit} {...rest}>
        {children}
      </Form>
    );
  }
  return (
    <Form
      onInput={(event) => {
        if (!dirty) setDirty(true);
        onInput?.(event);
      }}
      onChange={(event) => {
        if (!dirty) setDirty(true);
        onChange?.(event);
      }}
      onSubmit={onSubmit}
      {...rest}
    >
      {children}
      {dirty && <LeaveGuardWhileDirty allowNextRef={allowNextRef} />}
    </Form>
  );
}

/** 입력한 내용이 있는 동안만 그린다: 라우터의 이동 막기는 한 번에 하나만 걸리므로 입력이 있는 폼만 건다 */
function LeaveGuardWhileDirty({ allowNextRef }: { allowNextRef: RefObject<(() => void) | null> }) {
  const leave = useLeaveGuard(true);
  const allow = leave.allowNext;
  useLayoutEffect(() => {
    allowNextRef.current = allow;
    return () => {
      allowNextRef.current = null;
    };
  }, [allowNextRef, allow]);
  return leave.dialog;
}
