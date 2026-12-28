import { type ReactNode, createContext, useContext } from 'react';
import { UnsavedInputsProvider, useReportUnsaved, useUnsavedInputs } from '../headless/unsaved.tsx';
import { useLeaveGuard } from './content/edit.tsx';

const AllowNextContext = createContext<() => void>(() => undefined);

/**
 * 따로 저장하는 폼과 입력 대화상자가 여럿인 화면(탭으로 나눈 화면)의 나가기 확인. 화면에 하나만 두고, 안의 폼은 `useUnsavedInput`으로
 * 저장하지 않은 입력이 있는지만 알린다. 라우터의 이동 막기는 한 번에 하나만 걸리므로 안에서 `useLeaveGuard`나 `AdminForm`의
 * `guardLeave`를 함께 쓰지 않는다. 탭을 옮기는 것(쿼리만 바뀌는 이동)은 입력이 남으므로 묻지 않는다.
 *
 * ```tsx
 * <LeaveGuardScope>
 *   <AdminTabs … />
 * </LeaveGuardScope>
 *
 * // 안의 폼
 * useUnsavedInput(name !== saved.name);
 * ```
 */
export function LeaveGuardScope({ children }: { children: ReactNode }) {
  const inputs = useUnsavedInputs();
  const leave = useLeaveGuard(inputs.any);
  return (
    <AllowNextContext value={leave.allowNext}>
      <UnsavedInputsProvider inputs={inputs}>{children}</UnsavedInputsProvider>
      {leave.dialog}
    </AllowNextContext>
  );
}

/**
 * 이 폼이나 대화상자에 저장하지 않은 입력이 있는지를 `LeaveGuardScope`에 알린다. 밖에서는 아무 일도 하지 않는다.
 *
 * @param unsaved 지금 값이 저장된 값과 다른지. 저장했거나 원래 값으로 되돌리면 거짓이 되도록 값으로 비교한다
 */
export function useUnsavedInput(unsaved: boolean): void {
  useReportUnsaved(unsaved);
}

/**
 * 다음 이동 한 번은 묻지 않게 하는 함수를 준다. 처리에 성공해 다른 화면으로 옮기기 직전에 부른다: 그 순간의 화면은 아직 저장하지 않은
 * 입력이 있는 것으로 그려져 있다.
 */
export function useAllowLeave(): () => void {
  return useContext(AllowNextContext);
}
