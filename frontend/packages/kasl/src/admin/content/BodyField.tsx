import { useSignedInAdminId } from '../auth/AuthProvider.tsx';
import {
  BodyField as SharedBodyField,
  type BodyFieldProps as SharedBodyFieldProps,
} from '../../editor/BodyField.tsx';
import type { EditorServices } from '../../editor/types.ts';
import { EditorHostProvider } from '../../editor/host.tsx';
import { ADMIN_EDITOR_HOST } from '../editor/host.ts';
import { useEditorServices } from './hooks.ts';

export type { BodyFieldHandle } from '../../editor/BodyField.tsx';

export interface BodyFieldProps extends Omit<
  SharedBodyFieldProps,
  'services' | 'draftOwner' | 'sessionEnded'
> {
  /** 본문 이미지를 올릴 슬롯. 기본 `content` */
  slot?: string;
  /** 에디터가 서버와 주고받는 것. 기본은 이 화면의 API 클라이언트에 이은 것(`useEditorServices`) */
  services?: EditorServices;
}

/** 관리자 화면의 본문 폼 칸. 이 화면의 API 클라이언트와 로그인한 관리자를 잇는다. 쓰는 방법은 `editor/BodyField.tsx`에 있다 */
export function BodyField({ slot = 'content', services, ...props }: BodyFieldProps) {
  const adminId = useSignedInAdminId();
  const connected = useEditorServices({ slot });
  return (
    <EditorHostProvider host={ADMIN_EDITOR_HOST}>
      <SharedBodyField
        {...props}
        services={services ?? connected}
        draftOwner={adminId === null ? null : { id: adminId }}
      />
    </EditorHostProvider>
  );
}
