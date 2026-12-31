// @vitest-environment jsdom
import { act, cleanup, fireEvent, render, screen } from '@testing-library/react';
import { createRef } from 'react';
import { afterEach, describe, expect, it } from 'vitest';
import {
  MemberImageDescriptionField,
  type MemberImageDescriptionFieldProps,
  type MemberImageDescriptionHandle,
} from '../src/member/MemberImageDescriptionField.tsx';

/*
 * 회원이 본문 밖에 붙이는 이미지의 설명 입력: 대체 텍스트나 장식용 선택이 있어야 저장할 값을 준다.
 */

afterEach(cleanup);

async function renderField(props: Partial<MemberImageDescriptionFieldProps> = {}) {
  const handleRef = createRef<MemberImageDescriptionHandle>();
  render(
    <MemberImageDescriptionField
      fileId="file-1"
      label="대표 이미지 설명"
      handleRef={handleRef}
      {...props}
    />,
  );
  await screen.findByRole('group', { name: '대표 이미지 설명' });
  await screen.findByRole('radio', { name: /대체 텍스트/ }, { timeout: 20_000 });
  const read = () => {
    let value: ReturnType<MemberImageDescriptionHandle['read']> = null;
    act(() => {
      value = handleRef.current?.read() ?? null;
    });
    return value;
  };
  return { read };
}

describe('회원의 본문 밖 이미지 설명', () => {
  it('선택하지 않고 저장하면 이유를 표시하고 첫 선택지로 초점을 옮긴다. 설명 요청은 없다', async () => {
    const { read } = await renderField();

    expect(read()).toBeNull();

    expect(screen.getAllByRole('radio')).toHaveLength(2);
    expect(document.activeElement).toBe(screen.getAllByRole('radio')[0]);
  });

  it('대체 텍스트를 입력하면 요청에 넣을 값을 준다', async () => {
    const { read } = await renderField();
    fireEvent.click(screen.getByRole('radio', { name: /대체 텍스트/ }));

    expect(read()).toBeNull();
    fireEvent.change(screen.getByRole('textbox', { name: /^대체 텍스트/ }), {
      target: { value: ' 행사장에 모인 회원들 ' },
    });

    expect(read()).toEqual({
      fileId: 'file-1',
      altState: 'DESCRIBED',
      alt: '행사장에 모인 회원들',
      longDescription: '',
    });
  });

  it('저장된 설명을 채우고 장식용으로 바꾸면 대체 텍스트를 보내지 않는다', async () => {
    const { read } = await renderField({
      initialValue: {
        fileId: 'file-1',
        altState: 'DESCRIBED',
        alt: '행사장',
        longDescription: '',
        focalPoint: null,
      },
    });
    expect(screen.getByRole('textbox', { name: /^대체 텍스트/ })).toHaveProperty('value', '행사장');

    fireEvent.click(screen.getByRole('radio', { name: /장식/ }));

    expect(read()).toEqual({
      fileId: 'file-1',
      altState: 'DECORATIVE',
      alt: '',
      longDescription: '',
    });
  });
});
