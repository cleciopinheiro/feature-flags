/**
 * Parses "key=value" lines (one per line) into an attributes object.
 * Blank lines and lines without "=" are ignored; whitespace around keys and values is trimmed.
 */
export function parseAttributes(text: string): Record<string, string> {
  const attributes: Record<string, string> = {};
  for (const line of text.split(/\r?\n/)) {
    const index = line.indexOf('=');
    if (index <= 0) {
      continue;
    }
    const key = line.slice(0, index).trim();
    const value = line.slice(index + 1).trim();
    if (key) {
      attributes[key] = value;
    }
  }
  return attributes;
}

/** Splits a comma-separated list, dropping empty items and duplicates. */
export function parseValues(text: string): string[] {
  const values = text
    .split(',')
    .map((value) => value.trim())
    .filter((value) => value.length > 0);
  return [...new Set(values)];
}
