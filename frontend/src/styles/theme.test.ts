import app from './app.css?raw';
import theme from './theme.css?raw';

/** The names and values of one theme block. */
function block(css: string, selector: string): Record<string, string> {
  const start = css.indexOf(`${selector} {`);
  if (start < 0) throw new Error(`${selector} not found`);
  const body = css.slice(start, css.indexOf('}', start));
  return Object.fromEntries([...body.matchAll(/(--[\w-]+):\s*([^;]+);/g)].map((m) => [m[1], m[2]]));
}

function luminance(hex: string): number {
  const [r, g, b] = [1, 3, 5].map((i) => parseInt(hex.slice(i, i + 2), 16) / 255)
    .map((c) => (c <= 0.04045 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4));
  return 0.2126 * r + 0.7152 * g + 0.0722 * b;
}

/** WCAG 2 contrast ratio of two #rrggbb colours. */
function contrast(a: string, b: string): number {
  const [hi, lo] = [luminance(a), luminance(b)].sort((x, y) => y - x);
  return (hi + 0.05) / (lo + 0.05);
}

const light = block(theme, ':root');
const dark = { ...light, ...block(theme, "[data-theme='dark']") };

it('keeps colours out of app.css', () => {
  expect(app).not.toMatch(/#[0-9a-f]{3,8}\b|rgba?\(/i);
});

const PAIRS = [
  ['--text', '--bg'], ['--text-2', '--neutral-soft'], ['--muted', '--bg'], ['--muted', '--surface-2'], ['--muted', '--neutral-soft'],
  ['--brand', '--bg'], ['--brand', '--brand-soft'], ['--on-brand', '--brand'], ['--on-brand', '--brand-2'],
  ['--green', '--green-soft'], ['--amber', '--amber-soft'], ['--red', '--red-soft'], ['--purple', '--purple-soft'],
  ['--ai', '--ai-soft'], ['--ai', '--surface'],
];
it.each(PAIRS)('%s on %s is readable in light and dark', (fg, bg) => {
  expect(contrast(light[fg], light[bg])).toBeGreaterThanOrEqual(4.5);
  expect(contrast(dark[fg], dark[bg])).toBeGreaterThanOrEqual(4.5);
});
