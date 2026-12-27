import { expect, it } from 'vitest';
import { actSourceLink, entityGroupOf, groupNoun, mappingText, powerLine, sampleLine, uncheckedPowerLine } from './penalties';

it('reads only the groups the server knows from the address', () => {
  expect(entityGroupOf('NBFC')).toBe('NBFC');
  expect(entityGroupOf('nbfc')).toBeUndefined();
  expect(entityGroupOf(undefined)).toBeUndefined();
});

it("ends the server's sample note as a sentence", () => {
  expect(sampleLine({ sampleNote: '8 penalties loaded for NBFCs; too few to read a trend' })).toBe('8 penalties loaded for NBFCs; too few to read a trend.');
  expect(sampleLine({ sampleNote: '312 penalties loaded.' })).toBe('312 penalties loaded.');
});

it('names a group inside a sentence, keeping acronyms', () => {
  expect(groupNoun({ code: 'BANK', label: 'Banks' })).toBe('banks');
  expect(groupNoun({ code: 'COOP_BANK', label: 'Co-operative banks' })).toBe('co-operative banks');
  expect(groupNoun({ code: 'NBFC', label: 'NBFCs' })).toBe('NBFCs');
  expect(groupNoun({ code: 'OTHER', label: 'Not sure from the name' })).toBe("entities we can't place from the name");
});

it('words the checked section, and says when none is checked', () => {
  expect(powerLine({ code: 'NBFC', label: 'NBFCs' }, { act: 'Reserve Bank of India Act, 1934', section: 'Section 58G(1)(b) read with Section 58B(5)(aa)' }))
    .toBe("RBI's power to penalise NBFCs: Reserve Bank of India Act, 1934, Section 58G(1)(b) read with Section 58B(5)(aa).");
  expect(uncheckedPowerLine({ code: 'RRB', label: 'Regional rural banks' }))
    .toBe("We haven't checked which section lets RBI penalise regional rural banks yet.");
});

it('says where the Act was read', () => {
  expect(actSourceLink('https://rbi.org.in/Scripts/PublicationsView.aspx?id=6449')).toEqual({ text: "Read the Act on RBI's website", opens: "opens RBI's website" });
  expect(actSourceLink('https://www.indiacode.nic.in/x')).toEqual({ text: 'Read it on India Code', opens: 'opens a government website' });
  expect(actSourceLink('https://nhb.gov.in/act.pdf').opens).toBe('opens a government website');
  expect(actSourceLink('not a url').text).toBe("Read the Act's text");
});

it('shows our paragraph mapping, or that there is none', () => {
  expect(mappingText({ documentTitle: 'KYC Directions', para: '12' })).toBe('KYC Directions · para 12');
  expect(mappingText({ documentTitle: 'KYC Directions' })).toBe('KYC Directions');
  expect(mappingText({})).toBe('Not mapped');
});
