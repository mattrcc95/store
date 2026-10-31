import { act } from 'preact/test-utils';
import { describe, expect, it } from 'vitest';

import {
	click, fakeBackend, fakeIntersectionObserver, fill, goTo, loginRoutes, mount, problem, sentBodies, settle,
	submit, texts, type, unmountAll,
} from '../../test/helpers.js';
import { App, SEARCH_DELAY_MS } from './App.jsx';
import { addToLines, setLineQuantity } from './sales.jsx';

const ORG = { id: 'o1', name: 'organization_1' };
const JAMES = { id: 'u2', name: 'James', surname: 'Carter', username: 'james.carter', role: 'REGULAR', organization: ORG };
const DRAFT_KEY = 'store.saleDraft.u2';

const PEN = { id: 'a1', code: 'PEN-1', description: 'Ballpoint pen', price: 2.5 };
const GEL = { id: 'a2', code: 'PEN-2', description: 'Gel pen', price: 4 };

async function logIn(root, routes = {}) {
	const fetchMock = fakeBackend({
		...loginRoutes(JAMES),
		...routes,
	});
	await fill(root.querySelector('form'), { username: JAMES.username, password: 'store-dev-password' });
	await submit(root.querySelector('form'));
	await settle();
	return fetchMock;
}

const button = (root, text) => [...root.querySelectorAll('button')].find((b) => b.textContent.trim() === text);
const rows = (root) => [...root.querySelectorAll('table.draft tbody tr')]
	.map((tr) => [...tr.querySelectorAll('td')].slice(0, 5).map((td) => td.textContent.trim()));
const modal = (root) => root.querySelector('[role="dialog"]');

describe('splitting quantities over lines of at most 20', () => {
	const line = (article, quantity) => expect.objectContaining({ article, quantity });

	it('fills a line of the same article first, then adds lines of at most 20', () => {
		let lines = addToLines([], PEN, 3);
		lines = addToLines(lines, GEL, 1);
		lines = addToLines(lines, PEN, 45);

		expect(lines).toEqual([line(PEN, 20), line(GEL, 1), line(PEN, 20), line(PEN, 8)]);
		// a full line is never topped up: a new one is added
		expect(addToLines(lines.slice(0, 1), PEN, 2)).toEqual([line(PEN, 20), line(PEN, 2)]);
	});

	it('keeps at most 20 on an edited line and adds the rest', () => {
		const lines = addToLines(addToLines([], PEN, 5), GEL, 1);

		expect(setLineQuantity(lines, 0, 7)).toEqual([line(PEN, 7), line(GEL, 1)]);
		expect(setLineQuantity(lines, 0, 33)).toEqual([line(PEN, 20), line(GEL, 1), line(PEN, 13)]);
	});
});

describe('new sale', () => {
	const wait = (ms) => act(() => new Promise((resolve) => setTimeout(resolve, ms)));

	// Types in the article search box, lets the typing pause pass and the dropdown load its first chunk.
	async function search(root, scrollToEnd, text) {
		await fill(root, { article: text });
		await wait(SEARCH_DELAY_MS + 50);
		await settle();
		await scrollToEnd();
	}

	// Picks the article from the dropdown and confirms the line modal with the quantity.
	async function add(root, scrollToEnd, article, quantity) {
		await search(root, scrollToEnd, article.code);
		await click([...root.querySelectorAll('.dropdown .option')].find((o) => o.textContent.includes(article.code)));
		await type(modal(root).querySelector('input[name="quantity"]'), String(quantity));
		await submit(modal(root).querySelector('form'));
	}

	const routes = {
		'GET /articles?q=pen&inStock=true': { body: { items: [PEN], nextCursor: 'PEN-1', total: 2 } },
		'GET /articles?q=pen&inStock=true&after=PEN-1': { body: { items: [GEL], nextCursor: null } },
		'GET /articles?q=PEN-1&inStock=true': { body: { items: [PEN], nextCursor: null, total: 1 } },
		'GET /articles?q=PEN-2&inStock=true': { body: { items: [GEL], nextCursor: null, total: 1 } },
	};

	it('builds a sale from searched articles, edits it, keeps it over a reload and closes it', async () => {
		const scrollToEnd = fakeIntersectionObserver();
		const root = mount(<App />);
		const fetchMock = await logIn(root, {
			...routes,
			'POST /sales': { status: 201, body: { id: 's1', lineCount: 2, total: 54 } },
		});
		await goTo('/sale');
		expect(root.textContent).toContain('No sale in progress.');
		await click(button(root, 'Start new sale'));

		// the dropdown lists the matches and loads more while scrolled inside it
		await search(root, scrollToEnd, 'pen');
		expect(root.querySelector('.dropdown').textContent).toContain('2 found for "pen"');
		expect(texts(root, '.dropdown .option .code')).toEqual(['PEN-1']);
		await scrollToEnd();
		expect(texts(root, '.dropdown .option .code')).toEqual(['PEN-1', 'PEN-2']);

		// picking opens the line modal; its total follows the quantity
		await click(root.querySelectorAll('.dropdown .option')[0]);
		expect(root.querySelector('.dropdown')).toBeNull();
		expect(modal(root).getAttribute('aria-label')).toBe('Add line');
		const quantity = modal(root).querySelector('input[name="quantity"]');
		expect(quantity.value).toBe('1');
		expect(modal(root).querySelector('.line-total').textContent).toBe('€2.50');
		await type(quantity, '3');
		expect(modal(root).querySelector('.line-total').textContent).toBe('€7.50');
		await type(quantity, '');
		expect(modal(root).querySelector('.line-total').textContent).toBe('—');
		expect(button(modal(root), 'Add to sale').disabled).toBe(true);
		await type(quantity, '3');
		await submit(modal(root).querySelector('form'));
		expect(modal(root)).toBeNull();
		expect(rows(root)).toEqual([['PEN-1', 'Ballpoint pen', '€2.50', '3', '€7.50']]);

		// the same article again: its line is filled up to 20, the rest goes to a new line
		await add(root, scrollToEnd, PEN, 25);
		expect(rows(root).map((r) => r[3])).toEqual(['20', '8']);
		expect(root.querySelector('.sale-total').textContent).toBe('€70.00');

		// edit and remove lines
		await click(root.querySelectorAll('table.draft tbody tr')[1].querySelector('button'));
		expect(modal(root).getAttribute('aria-label')).toBe('Edit line');
		expect(modal(root).querySelector('input[name="quantity"]').value).toBe('8');
		await type(modal(root).querySelector('input[name="quantity"]'), '5');
		await submit(modal(root).querySelector('form'));
		await add(root, scrollToEnd, GEL, 1);
		expect(rows(root).map((r) => [r[0], r[3]])).toEqual([['PEN-1', '20'], ['PEN-1', '5'], ['PEN-2', '1']]);
		await click(button(root.querySelectorAll('table.draft tbody tr')[1], 'Remove'));
		expect(rows(root).map((r) => [r[0], r[3]])).toEqual([['PEN-1', '20'], ['PEN-2', '1']]);
		expect(root.querySelector('.sale-total').textContent).toBe('€54.00');

		// a reload keeps the sale in progress
		unmountAll();
		const reloaded = mount(<App />);
		await settle();
		expect(rows(reloaded).map((r) => [r[0], r[3]])).toEqual([['PEN-1', '20'], ['PEN-2', '1']]);

		// closing asks for confirmation, then sends articles and quantities only
		await click(button(reloaded, 'Close sale'));
		expect(modal(reloaded).getAttribute('aria-label')).toBe('Confirm closing sale?');
		expect(modal(reloaded).textContent).toContain('2 lines, total €54.00.');
		expect(sentBodies(fetchMock, 'POST', '/sales')).toEqual([]);
		await click(button(reloaded, 'Confirm'));

		expect(sentBodies(fetchMock, 'POST', '/sales')).toEqual([
			{ lines: [{ articleId: 'a1', quantity: 20 }, { articleId: 'a2', quantity: 1 }] },
		]);
		expect(texts(reloaded, '.banner.success')).toEqual(['Sale closed: 2 lines, total €54.00.']);
		// a new, empty sale starts
		expect(reloaded.querySelector('table.draft')).toBeNull();
		expect(reloaded.textContent).toContain('No articles yet');
		expect(JSON.parse(sessionStorage.getItem(DRAFT_KEY))).toEqual({ lines: [] });
	});

	it('keeps the sale and shows the backend errors when closing fails', async () => {
		sessionStorage.setItem(DRAFT_KEY, JSON.stringify({ lines: [{ key: 'k1', article: PEN, quantity: 2 }] }));
		const root = mount(<App />);
		await logIn(root, {
			'POST /sales': problem(400, 'Validation failed', { 'lines[0].articleId': 'no article has this id' }),
		});
		await goTo('/sale');

		await click(button(root, 'Close sale'));
		await click(button(root, 'Confirm'));

		expect(texts(root, '.banner.error')).toEqual(['Validation failed']);
		expect(root.querySelector('table.draft tbody tr').textContent).toContain('no article has this id');
		expect(rows(root).map((r) => r[3])).toEqual(['2']);
	});

	it('offers only articles in stock and never more pieces than are left', async () => {
		const INK = { id: 'a3', organizationId: 'o1', code: 'A-000001', description: 'Ink', price: 3, stock: 5 };
		sessionStorage.setItem(DRAFT_KEY, JSON.stringify({ lines: [{ key: 'k1', article: INK, quantity: 3 }] }));
		const scrollToEnd = fakeIntersectionObserver();
		const root = mount(<App />);
		await logIn(root, { 'GET /articles?q=A-000001&inStock=true': { body: { items: [INK], nextCursor: null, total: 1 } } });
		await goTo('/sale');

		// the dropdown asks for sellable articles only and shows what is left
		await search(root, scrollToEnd, 'A-000001');
		expect(texts(root, '.dropdown .option .stock')).toEqual(['5 in stock']);

		// 3 of 5 are already on the draft: 2 more at most
		await click(root.querySelector('.dropdown .option'));
		const quantity = modal(root).querySelector('input[name="quantity"]');
		expect(modal(root).textContent).toContain('2 available for this line.');
		await type(quantity, '3');
		expect(texts(modal(root), '.field-error')).toEqual(['Only 2 left in stock for this line']);
		expect(button(modal(root), 'Add to sale').disabled).toBe(true);
		await type(quantity, '2');
		await submit(modal(root).querySelector('form'));
		expect(rows(root).map((r) => r[3])).toEqual(['5']);

		// editing a line counts the other lines only
		await click(button(root.querySelector('table.draft tbody tr'), 'Edit'));
		expect(modal(root).textContent).toContain('5 available for this line.');
	});

	it('discards the sale after confirmation', async () => {
		sessionStorage.setItem(DRAFT_KEY, JSON.stringify({ lines: [{ key: 'k1', article: PEN, quantity: 2 }] }));
		const root = mount(<App />);
		await logIn(root);
		await goTo('/sale');

		await click(button(root, 'Discard sale'));
		await click(button(modal(root), 'Back'));
		expect(rows(root)).toHaveLength(1);
		await click(button(root, 'Discard sale'));
		await click(button(modal(root), 'Discard'));

		expect(root.textContent).toContain('No sale in progress.');
		expect(sessionStorage.getItem(DRAFT_KEY)).toBeNull();
	});
});

describe('sale journal', () => {
	const summary = (id, createdAt, createdBy, lineCount, total) => ({
		id, organizationId: 'o1', createdAt, createdBy, lineCount, total,
	});
	const SALE = {
		id: 'sale-1', organizationId: 'o1', createdAt: '2026-10-21T09:30:00', createdBy: 'James Carter',
		lineCount: 2, total: 9,
		lines: [
			{ id: 'l1', position: 1, articleId: 'a1', articleCode: 'PEN-1', articleDescription: 'Ballpoint pen',
				articleCurrentPrice: 2.75, quantity: 2, priceAtSaleTime: 2.5, total: 5 },
			{ id: 'l2', position: 2, articleId: 'a2', articleCode: 'PEN-2', articleDescription: 'Gel pen',
				articleCurrentPrice: 4, quantity: 1, priceAtSaleTime: 4, total: 4 },
		],
	};

	it('scrolls the sales and opens one with its lines and their articles', async () => {
		const scrollToEnd = fakeIntersectionObserver();
		const root = mount(<App />);
		await logIn(root, {
			'GET /sales': { body: { items: [
				summary('sale-1', '2026-10-21T09:30:00', 'James Carter', 2, 9),
				summary('sale-2', '2026-10-20T17:00:00', 'Olivia Bennett', 1, 20),
			], nextCursor: 'c1' } },
			'GET /sales?after=c1': { body: { items: [summary('sale-3', '2026-10-19T08:00:00', 'James Carter', 3, 1.5)],
				nextCursor: null } },
			'GET /sales/sale-1': { body: SALE },
		});
		await goTo('/journal');
		await scrollToEnd();
		await scrollToEnd();

		expect(root.querySelector('h1').textContent).toBe('Sale journal');
		expect(texts(root, 'table.journal th')).toEqual(['Date', 'Sold by', 'Lines', 'Total']);
		expect(texts(root, 'table.journal tbody td:nth-child(2)')).toEqual(['James Carter', 'Olivia Bennett', 'James Carter']);
		expect(texts(root, 'table.journal tbody td:nth-child(4)')).toEqual(['€9.00', '€20.00', '€1.50']);
		expect(root.textContent).not.toContain('sale-1'); // no ids in the client

		await click(root.querySelector('table.journal tbody tr'));
		const dialog = modal(root);
		expect(texts(dialog, '.details dt')).toEqual(['Date', 'Sold by', 'Lines', 'Total']);
		expect(texts(dialog, '.details dd').slice(1)).toEqual(['James Carter', '2', '€9.00']);
		expect(texts(dialog, 'thead th')).toContain('Price at sale time');
		expect(texts(dialog, 'tbody tr:first-child td')).toEqual(['1', 'PEN-1', 'Ballpoint pen', '2', '€2.50', '€5.00']);
		expect(dialog.querySelector('.article-details')).toBeNull();

		// a line shows its article with today's price, next to the price it was sold at
		await click(dialog.querySelector('tbody tr'));
		const article = modal(root).querySelector('.article-details');
		expect(texts(article, 'dt')).toEqual(['Code', 'Description', 'Current sale price']);
		expect(texts(article, 'dd')).toEqual(['PEN-1', 'Ballpoint pen', '€2.75']);

		await click(modal(root).querySelector('button.close'));
		expect(modal(root)).toBeNull();
	});

	it('says when there are no sales', async () => {
		const scrollToEnd = fakeIntersectionObserver();
		const root = mount(<App />);
		await logIn(root, { 'GET /sales': { body: { items: [], nextCursor: null } } });
		await goTo('/journal');
		await scrollToEnd();

		expect(root.textContent).toContain('No sales yet.');
	});
});
