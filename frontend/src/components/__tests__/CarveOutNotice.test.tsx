import { render, screen } from '@testing-library/react';
import { expect, it } from 'vitest';
import { CarveOutNotice, carveOutConfirmedLine, carveOutLine } from '../CarveOutNotice';
import { whoItCoversLine } from '../WhoItCovers';

it('says who it covers may be narrower until an editor confirms it', () => {
  expect(carveOutLine({ address: 'IV/2(1)(b)', entityTypes: ['NBFC-UL'], confirmed: false })).toBe('Who it covers may be narrower: see Ch IV, 2(1)(b)');
  expect(carveOutLine({ confirmed: false })).toBe("Who it covers may be narrower: see RBI's text");
  expect(carveOutLine({ address: '5', confirmed: true })).toBeUndefined();
  expect(carveOutLine(null)).toBeUndefined();
});

it('says whom a confirmed carve-out covers', () => {
  expect(carveOutConfirmedLine({ address: '5.1 proviso', entityTypes: ['NBFC-UL', 'NBFC-ML'], confirmed: true })).toBe('Covers only NBFC-UL, NBFC-ML, as para 5.1 proviso says');
  expect(carveOutConfirmedLine({ confirmed: true })).toBe('Covers only the entities RBI names');
  expect(carveOutConfirmedLine({ confirmed: false })).toBeUndefined();
});

it('shows the waiting notice as a note, the confirmed one plainly, and nothing on an older server', () => {
  const { rerender, container } = render(<CarveOutNotice carveOut={{ address: '7', confirmed: false }} />);
  expect(screen.getByRole('note')).toHaveTextContent('Who it covers may be narrower: see para 7');
  rerender(<CarveOutNotice carveOut={{ address: '7', confirmed: true, entityTypes: ['Banks'] }} />);
  expect(screen.queryByRole('note')).not.toBeInTheDocument();
  expect(screen.getByText('Covers only Banks, as para 7 says')).toBeInTheDocument();
  rerender(<CarveOutNotice />);
  expect(container).toBeEmptyDOMElement();
});

it('names a confirmed carve-out as where the rule comes from', () => {
  expect(whoItCoversLine('carve_out')).toBe("Who it covers: narrowed by RBI's own text, confirmed by an editor");
});
