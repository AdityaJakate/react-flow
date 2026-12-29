import { render, screen } from '@testing-library/react';
import { expect, it } from 'vitest';
import { CarveOutNotice, carveOutConfirmedLine, carveOutEffect, carveOutLine } from '../CarveOutNotice';
import { whoItCoversLine } from '../WhoItCovers';

it("shows the server's own line while no editor has confirmed it", () => {
  expect(carveOutLine({ address: 'Para 5', entityTypes: ['Base Layer NBFCs'], kind: 'excludes', confirmed: false,
    line: 'Who it covers may be narrower: see para 5' })).toBe('Who it covers may be narrower: see para 5');
  expect(carveOutLine({ address: 'Ch IV, 2(1)(b)', confirmed: false })).toBe('Who it covers may be narrower: see Ch IV, 2(1)(b)');
  expect(carveOutLine({ confirmed: false })).toBe("Who it covers may be narrower: see RBI's text");
  expect(carveOutLine({ address: 'Para 5', confirmed: true })).toBeUndefined();
  expect(carveOutLine(null)).toBeUndefined();
});

it('words a confirmed exclusion as one, never as "covers only"', () => {
  expect(carveOutConfirmedLine({ address: 'Para 5', entityTypes: ['Base Layer NBFCs'], kind: 'excludes', confirmed: true,
    line: "Doesn't cover Base Layer NBFCs, as para 5 says" })).toBe("Doesn't cover Base Layer NBFCs, as para 5 says");
  // Without the server's line, the words come from its kind.
  expect(carveOutConfirmedLine({ address: 'Para 5', entityTypes: ['Base Layer NBFCs'], kind: 'excludes', confirmed: true }))
    .toBe("Doesn't cover Base Layer NBFCs, as para 5 says");
  expect(carveOutConfirmedLine({ address: 'Para 5.1 proviso', entityTypes: ['NBFC-UL', 'NBFC-ML'], kind: 'only', confirmed: true }))
    .toBe('Covers only NBFC-UL, NBFC-ML, as para 5.1 proviso says');
  expect(carveOutConfirmedLine({ confirmed: true })).toBe('Covers only the entities RBI names');
  expect(carveOutConfirmedLine({ confirmed: false })).toBeUndefined();
});

it("words what confirming does for the editor's button", () => {
  expect(carveOutEffect({ entityTypes: ['HFCs'], kind: 'excludes' })).toBe("it doesn't cover HFCs");
  expect(carveOutEffect({ entityTypes: ['Upper Layer NBFCs'], kind: 'only' })).toBe('it covers only Upper Layer NBFCs');
});

it('shows the waiting notice as a note, the confirmed one plainly, and nothing on an older server', () => {
  const { rerender, container } = render(<CarveOutNotice carveOut={{ address: 'Para 7', confirmed: false, line: 'Who it covers may be narrower: see para 7' }} />);
  expect(screen.getByRole('note')).toHaveTextContent('Who it covers may be narrower: see para 7');
  rerender(<CarveOutNotice carveOut={{ address: 'Para 7', confirmed: true, kind: 'excludes', entityTypes: ['Banks'], line: "Doesn't cover Banks, as para 7 says" }} />);
  expect(screen.queryByRole('note')).not.toBeInTheDocument();
  expect(screen.getByText("Doesn't cover Banks, as para 7 says")).toBeInTheDocument();
  rerender(<CarveOutNotice />);
  expect(container).toBeEmptyDOMElement();
});

it('names a confirmed carve-out as where the rule comes from', () => {
  expect(whoItCoversLine('carve_out')).toBe("Who it covers: narrowed by RBI's own text, confirmed by an editor");
});
