import React from 'react';

export function isOrganismField(field: string): boolean {
  const name = field.toLowerCase().replace(/[^a-z]/g, '');
  return /(?:organism|pathogen|species|genus|bacteria)(?:name)?$/.test(name);
}

export function ScientificName({ value }: { value: unknown }) {
  const text = String(value ?? '');
  const match = /^([A-Za-z][A-Za-z]+|[A-Za-z]\.)(?:\s+([A-Za-z][A-Za-z-]*))?/.exec(text);
  if (!match || /(?:aceae|ales)$/i.test(match[1]) || /^(unknown|other|others|unclassified|unspecified|mixed|none|no|negative|positive|not|gram|non|culture)\b/i.test(text)) {
    return <>{text}</>;
  }
  const qualifier = match[2] && /^(sp|spp|species|complex|group|isolates)$/i.test(match[2]);
  const length = qualifier ? match[1].length : match[0].length;
  return <><em>{text.slice(0, length)}</em>{text.slice(length)}</>;
}

export function ScientificNameList({ values }: { values: string[] }) {
  return <>{values.map((value, index) => <React.Fragment key={`${value}-${index}`}>
    {index > 0 && ', '}<ScientificName value={value} />
  </React.Fragment>)}</>;
}
