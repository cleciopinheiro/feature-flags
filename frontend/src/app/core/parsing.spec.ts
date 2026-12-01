import { parseAttributes, parseValues } from './parsing';
import { slugify } from '../pages/flag-list/create-flag-dialog';

describe('parseAttributes', () => {
  it('parses key=value lines and trims whitespace', () => {
    expect(parseAttributes(' country = BR \nplan=premium')).toEqual({
      country: 'BR',
      plan: 'premium',
    });
  });

  it('ignores blank and malformed lines and keeps "=" inside values', () => {
    expect(parseAttributes('\nno-equals\n=orphan\nquery=a=b\r\n')).toEqual({ query: 'a=b' });
  });
});

describe('parseValues', () => {
  it('splits by comma, trims, drops empties and duplicates', () => {
    expect(parseValues(' BR, PT ,, BR ')).toEqual(['BR', 'PT']);
  });
});

describe('slugify', () => {
  it('builds a valid flag key from a name', () => {
    expect(slugify('Novo Checkout (Pix) — fase 2')).toBe('novo-checkout-pix-fase-2');
  });
});
