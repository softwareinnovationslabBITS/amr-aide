import { test, expect } from '@jest/globals';
import React from 'react';
import { renderToStaticMarkup } from 'react-dom/server';
import { isOrganismField, ScientificName } from './ScientificName';

test('formats scientific names while leaving qualifiers and unknown values in Roman text', () => {
  expect(renderToStaticMarkup(<ScientificName value="Escherichia coli" />)).toBe('<em>Escherichia coli</em>');
  expect(renderToStaticMarkup(<ScientificName value="Klebsiella spp." />)).toBe('<em>Klebsiella</em> spp.');
  expect(renderToStaticMarkup(<ScientificName value="Unknown" />)).toBe('Unknown');
  expect(renderToStaticMarkup(<ScientificName value="escherichia coli" />)).toBe('<em>escherichia coli</em>');
  expect(renderToStaticMarkup(<ScientificName value="Enterobacteriaceae" />)).toBe('Enterobacteriaceae');
  expect(renderToStaticMarkup(<ScientificName value="Staphylococcus aureus complex" />))
    .toBe('<em>Staphylococcus aureus</em> complex');
});

test('recognizes scientific result columns without treating drugs or families as organisms', () => {
  for (const field of ['organism', 'pathogen_genus', 'organismName', 'canonical_species', 'genus']) {
    expect(isOrganismField(field)).toBe(true);
  }
  for (const field of ['antibiotic', 'drugClass', 'family', 'organism_family']) {
    expect(isOrganismField(field)).toBe(false);
  }
});
