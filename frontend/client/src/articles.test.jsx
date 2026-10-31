import { describe, expect, it } from 'vitest';

import {
	click, fakeBackend, fakeIntersectionObserver, fill, goTo, loginRoutes, mount, problem, sentBodies, settle, submit,
	texts, type,
} from '../../test/helpers.js';
import { App } from './App.jsx';
import { checkArticle } from './articles.jsx';

const ORG = { id: 'o1', name: 'organization_1' };
const OLIVIA = { id: 'u1', name: 'Olivia', surname: 'Bennett', username: 'olivia.bennett', role: 'ADMIN', organization: ORG };
const JAMES = { id: 'u2', name: 'James', surname: 'Carter', username: 'james.carter', role: 'REGULAR', organization: ORG };

const COMMON = { id: 'c1', organizationId: null, code: 'ART-0001', description: 'Ballpoint pen', price: 1.2, stock: null };
const OWN = { id: 'a1', organizationId: 'o1', code: 'A-000001', description: 'Fountain pen', price: 14.9, stock: 12 };

async function logIn(root, user, routes = {}) {
	const fetchMock = fakeBackend({
		...loginRoutes(user),
		...routes,
	});
	await fill(root.querySelector('form'), { username: user.username, password: 'store-dev-password' });
	await submit(root.querySelector('form'));
	await settle();
	return fetchMock;
}

// Logs in and opens the Articles tab (catalog = the answers of GET /articles, one after the other on reloads).
async function openArticles(user, routes, ...catalogs) {
	const scrollToEnd = fakeIntersectionObserver();
	const root = mount(<App />);
	let loads = 0;
	const fetchMock = await logIn(root, user, {
		'GET /articles': () => {
			const items = catalogs[Math.min(loads++, catalogs.length - 1)];
			return { body: { items, nextCursor: null, total: items.length } };
		},
		...routes,
	});
	await goTo('/articles');
	await scrollToEnd();
	return { root, fetchMock, scrollToEnd, catalogLoads: () => loads };
}

const button = (root, text) => [...root.querySelectorAll('button')].find((b) => b.textContent.trim() === text);
const modal = (root) => root.querySelector('[role="dialog"]');
const input = (root, name) => modal(root).querySelector(`input[name="${name}"]`);
const invalidFields = (root) => [...modal(root).querySelectorAll('input[aria-invalid="true"]')].map((i) => i.name);
const row = (root, code) => [...root.querySelectorAll('tbody tr')].find((tr) => tr.textContent.includes(code));

describe('article form checks', () => {
	const values = (description, price, stock) => ({ description, price, stock });

	it('flags empty fields and values the backend would refuse', () => {
		expect(checkArticle(values('Pen', '4.90', '0'))).toEqual({});
		expect(checkArticle(values('Pen', '0', '12'))).toEqual({});
		expect(checkArticle(values(' ', '', ''))).toEqual({ description: 'Required', price: 'Required', stock: 'Required' });
		for (const price of ['-1', '1.234', '1,50', 'abc', '12345678901']) {
			expect(checkArticle(values('Pen', price, '0')).price).toContain('at most 2 decimals');
		}
		for (const stock of ['-1', '1.5', 'x', '2147483648']) {
			expect(checkArticle(values('Pen', '1', stock)).stock).toBe('A whole number from 0');
		}
	});
});

describe('articles tab', () => {
	it('shows the stock (unlimited for common articles) and the create button to an ADMIN', async () => {
		const { root } = await openArticles(OLIVIA, {}, [OWN, COMMON]);

		expect(texts(root, 'tbody tr:first-child td')).toEqual(['A-000001', 'Fountain pen', '€14.90', '12']);
		expect(texts(root, 'tbody tr:last-child td')).toEqual(['ART-0001', 'Ballpoint pen', '€1.20', 'Unlimited']);
		expect(button(root, 'Create article')).toBeTruthy();
	});

	it('has no create button for a REGULAR', async () => {
		const { root } = await openArticles(JAMES, {}, [OWN, COMMON]);

		expect(texts(root, 'tbody tr')).toHaveLength(2);
		expect(button(root, 'Create article')).toBeUndefined();
	});

	it('creates an article: stock starts at 0, nothing is sent while fields are empty or invalid', async () => {
		const created = { ...OWN, id: 'a2', code: 'A-000002', description: 'Gel pen', price: 2.5, stock: 0 };
		const { root, fetchMock, scrollToEnd, catalogLoads } = await openArticles(OLIVIA, {
			'POST /articles': (body) => (body.description === 'Taken'
				? problem(400, 'Validation failed', { description: 'it must be at most 255 characters' })
				: { status: 201, body: created }),
		}, [OWN], [OWN, created]);

		await click(button(root, 'Create article'));
		expect(modal(root).getAttribute('aria-label')).toBe('Create article');
		expect(input(root, 'description').value).toBe('');
		expect(input(root, 'stock').value).toBe('0');
		// nothing red before submitting
		expect(invalidFields(root)).toEqual([]);

		await type(input(root, 'stock'), '');
		await submit(modal(root).querySelector('form'));
		expect(invalidFields(root)).toEqual(['description', 'price', 'stock']);
		expect(texts(modal(root), '.field-error')).toEqual(['Required', 'Required', 'Required']);
		// typing in a field clears its mark only
		await type(input(root, 'description'), 'Gel pen');
		expect(invalidFields(root)).toEqual(['price', 'stock']);
		await fill(modal(root), { price: '2.505', stock: '0' });
		await submit(modal(root).querySelector('form'));
		expect(invalidFields(root)).toEqual(['price']);
		expect(sentBodies(fetchMock, 'POST', '/articles')).toEqual([]);

		// the backend's own messages land on their field
		await fill(modal(root), { description: 'Taken', price: '2.5' });
		await submit(modal(root).querySelector('form'));
		expect(invalidFields(root)).toEqual(['description']);
		expect(texts(modal(root), '.field-error')).toEqual(['it must be at most 255 characters']);

		await fill(modal(root), { description: '  Gel pen ' });
		await submit(modal(root).querySelector('form'));
		expect(sentBodies(fetchMock, 'POST', '/articles').at(-1)).toEqual({ description: 'Gel pen', price: 2.5, stock: 0 });
		expect(modal(root)).toBeNull();
		expect(root.querySelector('.banner.success').textContent).toBe('Article A-000002 created.');
		await scrollToEnd(); // the reloaded list's marker is in view again
		expect(catalogLoads()).toBe(2);
		expect(texts(root, 'tbody tr td:first-child')).toEqual(['A-000001', 'A-000002']);
	});

	const ARTICLE_ROUTES = { 'GET /articles/a1': { body: OWN }, 'GET /articles/c1': { body: COMMON } };

	it('opens an article on click, read-only for a REGULAR', async () => {
		const { root } = await openArticles(JAMES, ARTICLE_ROUTES, [OWN, COMMON]);

		await click(row(root, 'A-000001'));
		expect(modal(root).getAttribute('aria-label')).toBe('Article');
		expect(texts(modal(root), '.details dd')).toEqual(['A-000001', 'Fountain pen', '€14.90', '12', 'Your organization']);
		expect(button(modal(root), 'Edit')).toBeUndefined();
		expect(modal(root).querySelector('button.trash')).toBeNull();
	});

	it('shows common articles read-only to an ADMIN too', async () => {
		const { root } = await openArticles(OLIVIA, ARTICLE_ROUTES, [OWN, COMMON]);

		await click(row(root, 'ART-0001'));
		expect(texts(modal(root), '.details dd')).toEqual(['ART-0001', 'Ballpoint pen', '€1.20', 'Unlimited', 'Common (read-only)']);
		expect(button(modal(root), 'Edit')).toBeUndefined();
		expect(modal(root).querySelector('button.trash')).toBeNull();

		await click(modal(root).querySelector('button.close'));
		await click(row(root, 'A-000001'));
		expect(button(modal(root), 'Edit')).toBeTruthy();
		expect(modal(root).querySelector('button.trash')).not.toBeNull();
	});

	it('edits description, price and stock of an own article', async () => {
		let current = OWN;
		const { root, fetchMock } = await openArticles(OLIVIA, {
			'GET /articles/a1': () => ({ body: current }),
			'PATCH /articles/a1': (body) => {
				current = { ...current, ...body };
				return { body: current };
			},
		}, [OWN]);

		await click(row(root, 'A-000001'));
		await click(button(modal(root), 'Edit'));
		expect(modal(root).getAttribute('aria-label')).toBe('Edit article');
		expect(texts(modal(root), '.details dd')).toEqual(['A-000001']); // the code can't be changed
		expect([input(root, 'description'), input(root, 'price'), input(root, 'stock')].map((i) => i.value))
			.toEqual(['Fountain pen', '14.9', '12']);

		await type(input(root, 'price'), '');
		await submit(modal(root).querySelector('form'));
		expect(invalidFields(root)).toEqual(['price']);
		expect(sentBodies(fetchMock, 'PATCH', '/articles/a1')).toEqual([]);

		await fill(modal(root), { price: '15.50', stock: '30' });
		await submit(modal(root).querySelector('form'));
		expect(sentBodies(fetchMock, 'PATCH', '/articles/a1')).toEqual([{ description: 'Fountain pen', price: 15.5, stock: 30 }]);
		expect(modal(root).getAttribute('aria-label')).toBe('Article');
		expect(texts(modal(root), '.details dd')).toEqual(['A-000001', 'Fountain pen', '€15.50', '30', 'Your organization']);
		expect(root.querySelector('.banner.success').textContent).toBe('Article A-000001 saved.');
	});

	it('deletes an own article only after confirming in the bottom bar', async () => {
		const { root, fetchMock, scrollToEnd, catalogLoads } = await openArticles(OLIVIA, {
			'GET /articles/a1': { body: OWN },
			'DELETE /articles/a1': { status: 204 },
		}, [OWN], []);
		const deletes = () => fetchMock.mock.calls.filter(([, init]) => init?.method === 'DELETE').length;

		await click(row(root, 'A-000001'));
		const trash = modal(root).querySelector('button.trash');
		expect(trash.getAttribute('aria-label')).toBe('Delete article');

		await click(trash);
		const bar = () => root.querySelector('.snackbar');
		expect(bar().textContent).toContain('Are you sure you want to delete the article Fountain pen?');
		await click(button(bar(), 'No'));
		expect(bar()).toBeNull();
		expect(modal(root)).not.toBeNull();
		expect(deletes()).toBe(0);

		await click(modal(root).querySelector('button.trash'));
		await click(button(bar(), 'Yes'));
		expect(deletes()).toBe(1);
		expect(modal(root)).toBeNull();
		expect(root.querySelector('.banner.success').textContent).toBe('Article A-000001 deleted.');
		await scrollToEnd(); // the reloaded list's marker is in view again
		expect(catalogLoads()).toBe(2);
		expect(root.querySelectorAll('tbody tr')).toHaveLength(0);
	});

	it('keeps the article when the backend refuses the delete (sold)', async () => {
		const sold = "This article has been sold: it can't be deleted, past sales keep referring to it";
		const { root } = await openArticles(OLIVIA, {
			'GET /articles/a1': { body: OWN },
			'DELETE /articles/a1': problem(409, sold),
		}, [OWN]);

		await click(row(root, 'A-000001'));
		await click(modal(root).querySelector('button.trash'));
		await click(button(root.querySelector('.snackbar'), 'Yes'));

		expect(root.querySelector('.snackbar')).toBeNull();
		expect(modal(root).querySelector('.banner.error').textContent).toBe(sold);
	});
});
