import { expect, it } from 'vitest';

// Every source file, as text. The browser's own confirm() and alert() pop up outside the app, can't be styled or
// read out well, and block the page; ask with confirmToast and tell with notify from components/ui instead.
const sources = import.meta.glob(['./**/*.{ts,tsx}', '!./**/*.test.{ts,tsx}', '!./test/**'], { query: '?raw', import: 'default', eager: true }) as Record<string, string>;
const HELPER = './components/ui/toast.tsx';

/** A call of the global confirm or alert, alone or on window, but not a method or a longer name such as confirmToast. */
const NATIVE_CALL = /(?<![\w.$])(?:window\.|globalThis\.)?(?:confirm|alert|prompt)\s*\(/;

it('finds the calls it is looking for', () => {
  expect(['confirm("x")', 'window.confirm(`x`)', 'alert(1)', ' if (confirm (x))'].every((s) => NATIVE_CALL.test(s))).toBe(true);
  expect(['confirmToast({})', 'onConfirm()', 'x.confirm()', 'const confirm = () => 1', 'role="alert"'].some((s) => NATIVE_CALL.test(s))).toBe(false);
});

it('uses no native confirm, alert or prompt outside the toast helper', () => {
  expect(Object.keys(sources).length).toBeGreaterThan(50);
  const found = Object.entries(sources).filter(([path, text]) => path !== HELPER && NATIVE_CALL.test(text)).map(([path]) => path);
  expect(found).toEqual([]);
});
