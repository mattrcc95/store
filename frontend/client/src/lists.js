import { useEffect, useRef, useState } from 'preact/hooks';

import { api } from '../../shared/api.js';

// Building blocks of the client's chunked lists (articles, article picker, sale journal).

export const EUROS = new Intl.NumberFormat('en-IE', { style: 'currency', currency: 'EUR' });

export const DATE_TIME = new Intl.DateTimeFormat('en-IE', { dateStyle: 'medium', timeStyle: 'short' });

// An article's stock: null = unlimited (common articles; undefined in a sale draft saved before stock existed).
export const stockText = (stock) => (stock == null ? 'Unlimited' : String(stock));

// Typing pauses this long before the search runs, so a word typed quickly costs one request, not one per letter.
export const SEARCH_DELAY_MS = 250;

// The trimmed text, updated once typing pauses for SEARCH_DELAY_MS.
export function useSearchTerm(text) {
	const [term, setTerm] = useState(() => text.trim());
	useEffect(() => {
		const next = text.trim();
		if (next === term) return undefined;
		const timer = setTimeout(() => setTerm(next), SEARCH_DELAY_MS);
		return () => clearTimeout(timer);
	}, [text]);
	return term;
}

// GET /articles, one chunk: the whole catalog or the matches of the term, after the cursor if any. inStock: only
// articles that can be sold (stock above 0 or unlimited).
export function articlesPath(term, cursor, { inStock = false } = {}) {
	const params = new URLSearchParams();
	if (term) params.set('q', term);
	if (inStock) params.set('inStock', 'true');
	if (cursor) params.set('after', cursor);
	const query = String(params);
	return query ? `/articles?${query}` : '/articles';
}

let lists = 0;

// Infinite scroll over an endpoint answering chunks ({ items, nextCursor, total? }): the first chunk, then the
// next one each time the element given `ref={list.marker}` scrolls into view, until nextCursor is null.
// pathOf(key, cursor) builds each request (null = load nothing). A new key restarts the list with its own id:
// answers that arrive for an older list (e.g. the user kept typing) are dropped, even if the key is the same again.
// reload() restarts it the same way with the same key (e.g. after the data changed).
export function useChunks(key, pathOf) {
	const fresh = () => ({
		id: ++lists, key, items: [], total: null, cursor: null, done: false, loading: false, error: null,
	});
	const [list, setList] = useState(fresh);
	const marker = useRef(null);

	useEffect(() => {
		if (list.key !== key) setList(fresh());
	}, [key]);

	// A new observer after every chunk: observing reports the marker's current state at once, so chunks keep
	// coming while the marker is still on screen (e.g. a tall window that 20 rows don't fill, or a new search).
	useEffect(() => {
		const path = pathOf(list.key, list.cursor);
		if (path === null || !marker.current || list.done || list.loading || list.error) return undefined;
		const { id } = list;
		const update = (change) => setList((current) => (
			current.id === id ? { ...current, ...change(current) } : current));
		const observer = new IntersectionObserver((entries) => {
			if (!entries.some((entry) => entry.isIntersecting)) return;
			observer.disconnect();
			update(() => ({ loading: true }));
			api(path).then(
				(chunk) => update((current) => ({
					items: [...current.items, ...chunk.items],
					total: chunk.total ?? current.total,
					cursor: chunk.nextCursor,
					done: chunk.nextCursor === null,
					loading: false,
				})),
				(error) => update(() => ({ error, loading: false })),
			);
		});
		observer.observe(marker.current);
		return () => observer.disconnect();
	}, [list]);

	return { ...list, marker, reload: () => setList(fresh()) };
}
