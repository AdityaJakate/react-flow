import { render, screen } from '@testing-library/react';
import { expect, it } from 'vitest';
import { SelectField, TextAreaField, TextField } from '../Field';

it('ties the help and the error to the input and marks it invalid', () => {
  render(<TextField label="Email address" help="We send a link." error="Enter an email address." value="" onChange={() => {}} />);
  const input = screen.getByLabelText('Email address');
  expect(input).toHaveAttribute('aria-invalid', 'true');
  expect(input).toHaveAccessibleDescription('We send a link. Enter an email address.');
});

it('leaves a valid text area unmarked, with its count read as part of it', () => {
  render(<TextAreaField label="What's wrong" after="12 of 2,000" value="" onChange={() => {}} />);
  const area = screen.getByLabelText("What's wrong");
  expect(area).not.toHaveAttribute('aria-invalid');
  expect(area).toHaveAccessibleDescription('12 of 2,000');
});

it('labels a select and ties its error to it', () => {
  render(<SelectField label="Document" error="Choose the document it comes from." value="" onChange={() => {}}><option value="">Choose</option></SelectField>);
  const select = screen.getByLabelText('Document');
  expect(select.tagName).toBe('SELECT');
  expect(select).toHaveAttribute('aria-invalid', 'true');
  expect(select).toHaveAccessibleDescription('Choose the document it comes from.');
});
