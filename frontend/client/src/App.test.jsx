import { act } from 'preact/test-utils';
import { describe, expect, it } from 'vitest';

import {
	click, fakeBackend, fakeIntersectionObserver, fill, formWithTitle, goTo, loginRoutes, mount, problem, sentBodies,
	settle, submit, texts,
} from '../../test/helpers.js';
import { App, SEARCH_DELAY_MS } from './App.jsx';

const ORG = { id: 'o1', name: 'organization_1' };
const OLIVIA = { id: 'u1', name: 'Olivia', surname: 'Bennett', username: 'olivia.bennett', role: 'ADMIN', organization: ORG };
const JAMES = { id: 'u2', name: 'James', surname: 'Carter', username: 'james.carter', role: 'REGULAR', organization: ORG };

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

describe('Store client', () => {
	it('starts at the login page', () => {
		const root = mount(<App />);

		expect(root.querySelector('.login h1').textContent).toBe('Store');
	});

	it('shows a REGULAR only their profile', async () => {
		const root = mount(<App />);
		await logIn(root, JAMES);

		expect(texts(root, '.topbar nav a')).toEqual(['New sale', 'Sale journal', 'Articles', 'My profile']);
		expect(root.querySelector('h1').textContent).toBe('My profile');
		// no technical id in the client, not even your own
		expect(texts(root, '.details dt')).toEqual(['Username', 'Name', 'Role', 'Organization']);

		await goTo('/users');
		expect(root.querySelector('h1').textContent).toBe('Page not found');
	});

	it('shows an ADMIN the REGULARs of their organization and lets them add one', async () => {
		const root = mount(<App />);
		const fetchMock = await logIn(root, OLIVIA, {
			'GET /users': { body: [JAMES] },
			'POST /users': { status: 201, body: { ...JAMES, id: 'u3', username: 'new.user' } },
		});

		expect(texts(root, '.topbar nav a')).toEqual(['Users', 'New sale', 'Sale journal', 'Articles', 'My profile']);
		expect(root.querySelector('h1').textContent).toBe('Users of organization_1');
		expect(texts(root, 'tbody td:first-child')).toEqual(['james.carter']);

		const form = formWithTitle(root, 'Add a REGULAR user');
		await fill(form, { name: 'New', surname: 'User', username: 'new.user', password: 'long-enough-1' });
		await submit(form);

		// no organizationId: the backend puts the new REGULAR in the ADMIN's organization
		expect(sentBodies(fetchMock, 'POST', '/users')).toEqual([
			{ name: 'New', surname: 'User', username: 'new.user', password: 'long-enough-1' },
		]);
	});

	it('shows an ADMIN a REGULAR without the technical id, and still deletes by id', async () => {
		window.confirm = () => true;
		const root = mount(<App />);
		const fetchMock = await logIn(root, OLIVIA, {
			'GET /users': { body: [JAMES] },
			'GET /users/u2': { body: JAMES },
			'DELETE /users/u2': { status: 204 },
		});

		await click(root.querySelector('tbody a'));

		expect(location.hash).toBe('#/users/u2');
		expect(texts(root, '.details dt')).toEqual(['Username', 'Name', 'Role', 'Organization']);
		expect(root.querySelector('.details').textContent).not.toContain('u2');

		await click(root.querySelector('button.danger'));

		expect(sentBodies(fetchMock, 'DELETE', '/users/u2')).toEqual([null]);
		expect(location.hash).toBe('#/users');
	});

	it('refuses the SUPER_ADMIN', async () => {
		const root = mount(<App />);
		fakeBackend(loginRoutes({ id: 'sa', role: 'SUPER_ADMIN' }));

		await fill(root.querySelector('form'), { username: 'super.admin', password: 'super-secret-1' });
		await submit(root.querySelector('form'));

		expect(texts(root, '.banner.error')).toEqual(['The SUPER_ADMIN logs in to the master console, not here.']);
	});

	it('goes back to the login page, with the reason, when the session is revoked', async () => {
		const root = mount(<App />);
		await logIn(root, OLIVIA, { 'GET /users': { status: 401, body: { status: 401, detail: 'Invalid or expired access token' } } });
		await settle();

		expect(root.querySelector('.login')).not.toBeNull();
		expect(texts(root, '.banner.warning')[0]).toContain('no longer valid');
	});

	it('loads the articles chunk by chunk while scrolling, with the total, euro prices and stock', async () => {
		const article = (i) => ({
			id: `a${i}`, organizationId: null, code: `ART-${String(i).padStart(3, '0')}`, description: `Article ${i}`,
			price: i + 0.5, stock: null,
		});
		const range = (from, to) => Array.from({ length: to - from + 1 }, (_, i) => article(from + i));
		const scrollToEnd = fakeIntersectionObserver();
		const root = mount(<App />);
		const fetchMock = await logIn(root, JAMES, {
			'GET /articles': { body: { items: range(1, 20), nextCursor: 'ART-020', total: 45 } },
			'GET /articles?after=ART-020': { body: { items: range(21, 40), nextCursor: 'ART-040' } },
			'GET /articles?after=ART-040': { body: { items: range(41, 45), nextCursor: null } },
		});
		const articleRequests = () => fetchMock.mock.calls.filter(([url]) => new URL(url).pathname === '/articles').length;

		await click(root.querySelector('.topbar nav a[href="#/articles"]'));
		await scrollToEnd();

		expect(root.querySelector('h1').textContent).toBe('Articles');
		expect(root.textContent).toContain('45 articles in the catalog.');
		expect(texts(root, 'tbody tr')).toHaveLength(20);
		expect(texts(root, 'tbody tr:first-child td')).toEqual(['ART-001', 'Article 1', '€1.50', 'Unlimited']);

		await scrollToEnd();
		expect(texts(root, 'tbody tr')).toHaveLength(40);
		await scrollToEnd();
		expect(texts(root, 'tbody td:first-child').at(-1)).toBe('ART-045');
		// the total from the first chunk stays
		expect(root.textContent).toContain('45 articles in the catalog.');

		// nextCursor null: nothing more to load
		await scrollToEnd();
		expect(articleRequests()).toBe(3);
		expect(texts(root, 'tbody tr')).toHaveLength(45);
	});

	it('stops scrolling the articles on an error', async () => {
		const scrollToEnd = fakeIntersectionObserver();
		const root = mount(<App />);
		const fetchMock = await logIn(root, OLIVIA, { 'GET /articles': problem(500, 'Something went wrong') });

		await goTo('/articles');
		await scrollToEnd();
		await scrollToEnd();

		expect(texts(root, '.banner.error')).toEqual(['Something went wrong']);
		expect(fetchMock.mock.calls.filter(([url]) => new URL(url).pathname === '/articles')).toHaveLength(1);
	});

	describe('article search', () => {
		const article = (code, description) => ({ id: code, code, description, price: 1 });
		const PENS = [article('PEN-1', 'Ballpoint pen'), article('PEN-2', 'Gel pen')];
		const STAPLER = article('STP-1', 'Stapler');

		const wait = (ms) => act(() => new Promise((resolve) => setTimeout(resolve, ms)));

		// Types into the search box like a person: a short gap after each keystroke (shorter than the search delay).
		async function type(root, text) {
			await fill(root, { q: text });
			await wait(SEARCH_DELAY_MS / 5);
		}

		// Types into the search box and lets the typing pause pass.
		async function search(root, text) {
			await fill(root, { q: text });
			await wait(SEARCH_DELAY_MS + 50);
			await settle();
		}

		const articleUrls = (fetchMock) => fetchMock.mock.calls
			.map(([url]) => new URL(url))
			.filter((url) => url.pathname === '/articles')
			.map((url) => url.pathname + url.search);

		it('filters the list by the typed text, once typing pauses, and scrolls the matches', async () => {
			const scrollToEnd = fakeIntersectionObserver();
			const root = mount(<App />);
			const fetchMock = await logIn(root, JAMES, {
				'GET /articles': { body: { items: [...PENS, STAPLER], nextCursor: null, total: 3 } },
				'GET /articles?q=pen': { body: { items: [PENS[0]], nextCursor: 'PEN-1', total: 2 } },
				'GET /articles?q=pen&after=PEN-1': { body: { items: [PENS[1]], nextCursor: null } },
			});
			await goTo('/articles');
			await scrollToEnd();

			await type(root, 'p');
			await type(root, 'pe');
			// still typing: the current list stays
			expect(texts(root, 'tbody tr')).toHaveLength(3);
			await search(root, ' pen ');
			await scrollToEnd();

			expect(root.textContent).toContain('2 found for "pen".');
			expect(texts(root, 'tbody td:first-child')).toEqual(['PEN-1']);
			await scrollToEnd();
			expect(texts(root, 'tbody td:first-child')).toEqual(['PEN-1', 'PEN-2']);
			// one request per pause, not per letter; the term is trimmed
			expect(articleUrls(fetchMock)).toEqual(['/articles', '/articles?q=pen', '/articles?q=pen&after=PEN-1']);

			await search(root, '');
			await scrollToEnd();
			expect(root.textContent).toContain('3 articles in the catalog.');
			expect(texts(root, 'tbody tr')).toHaveLength(3);
		});

		it('drops the answer of an older search that arrives late', async () => {
			let answerSt;
			const scrollToEnd = fakeIntersectionObserver();
			const root = mount(<App />);
			await logIn(root, JAMES, {
				'GET /articles': { body: { items: [], nextCursor: null, total: 0 } },
				'GET /articles?q=st': () => new Promise((resolve) => {
					answerSt = () => resolve({ body: { items: [STAPLER], nextCursor: null, total: 1 } });
				}),
				'GET /articles?q=pen': { body: { items: PENS, nextCursor: null, total: 2 } },
			});
			await goTo('/articles');
			await scrollToEnd();

			await search(root, 'st');
			await scrollToEnd();
			await search(root, 'pen');
			await scrollToEnd();
			answerSt();
			await settle();

			expect(texts(root, 'tbody td:first-child')).toEqual(['PEN-1', 'PEN-2']);
			expect(root.textContent).toContain('2 found for "pen".');
		});
	});
});

// Opened from a reset link, without being logged in.
describe('Password reset page', () => {
	const form = (root) => root.querySelector('form');

	it('sets the new password with the link token', async () => {
		const fetchMock = fakeBackend({ 'POST /auth/password-reset': { status: 204 } });
		await goTo('#/reset-password/the-secret');
		const root = mount(<App />);

		await fill(form(root), { password: 'new-password-1', confirm: 'new-password-1' });
		await submit(form(root));

		expect(sentBodies(fetchMock, 'POST', '/auth/password-reset'))
			.toEqual([{ token: 'the-secret', password: 'new-password-1' }]);
		expect(texts(root, '.banner.success')).toEqual(['Password changed. Your previous sessions were closed.']);
		expect(root.querySelector('a[href="#/"]')).not.toBeNull();
	});

	it('asks for the same password twice, without calling the backend', async () => {
		const fetchMock = fakeBackend({});
		await goTo('#/reset-password/the-secret');
		const root = mount(<App />);

		await fill(form(root), { password: 'new-password-1', confirm: 'new-password-2' });
		await submit(form(root));

		expect(texts(root, '.field-error')).toEqual(['the passwords do not match']);
		expect(fetchMock).not.toHaveBeenCalled();
	});

	it('explains an invalid, expired or used link', async () => {
		fakeBackend({
			'POST /auth/password-reset': problem(400, 'Validation failed',
				{ token: 'the link is invalid, expired or already used: ask for a new one' }),
		});
		await goTo('#/reset-password/old-secret');
		const root = mount(<App />);

		await fill(form(root), { password: 'new-password-1', confirm: 'new-password-1' });
		await submit(form(root));

		expect(texts(root, '.banner.error'))
			.toEqual(['The link is invalid, expired or already used: ask for a new one.']);
	});
});
