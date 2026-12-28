import { useMemo } from 'react';
import { useAuth } from '../auth/AuthProvider.tsx';
import type { EditorServices } from '../../editor/types.ts';
import { type FileApi, createFileApi } from '../upload/file-api.ts';
import { type EditorServicesOptions, createEditorServices } from './body.ts';

/** 이 화면의 API 클라이언트(재인증·세션 종료 처리를 함께 받는다)로 만든 파일 API. */
export function useFileApi(): FileApi {
  const { client } = useAuth();
  return useMemo(() => createFileApi(client), [client]);
}

/** 이 화면의 API 클라이언트에 이은 에디터 서비스. `<RichTextEditor services={…}>`에 넘긴다. */
export function useEditorServices({
  slot = 'content',
}: EditorServicesOptions = {}): EditorServices {
  const { client } = useAuth();
  return useMemo(() => createEditorServices(client, { slot }), [client, slot]);
}
