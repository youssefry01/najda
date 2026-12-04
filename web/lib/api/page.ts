/** A page of results as the screens use it: flat, whichever way the server nested it. */
export interface Page<T> {
  content: T[];
  totalElements: number;
  totalPages: number;
  number: number;
  size: number;
}

/** Newer Spring Data nests the paging details under `page`; older versions put them at the top. */
export interface RawPage<T> {
  content: T[];
  totalElements?: number;
  totalPages?: number;
  number?: number;
  size?: number;
  page?: { totalElements?: number; totalPages?: number; number?: number; size?: number };
}

export function flattenPage<T>(raw: RawPage<T>): Page<T> {
  const content = raw.content ?? [];
  const meta = raw.page ?? raw;
  return {
    content,
    totalElements: meta.totalElements ?? content.length,
    totalPages: meta.totalPages ?? (content.length > 0 ? 1 : 0),
    number: meta.number ?? 0,
    size: meta.size ?? content.length,
  };
}