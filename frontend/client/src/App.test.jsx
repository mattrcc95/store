import { describe, expect, it } from 'vitest';

import {
	click, fakeBackend, fakeIntersectionObserver, fill, formWithTitle, goTo, loginResponse, mount, problem, sentBodies, settle,
	submit, texts,
} from '../../test/helpers.js';
import { App } from './App.jsx';

const ORG = { id: 'o1', name: 'organization_1' };
const OLIVIA = { id: 'u1', name: 'Olivia', surname: 'Bennett', username: 'olivia.bennett', role: 'ADMIN', organization: ORG };
const JAMES = { id: 'u2', name: 'James', surname: 'Carter', username: 'james.carter', role: 'REGULAR', organization: ORG };

async function logIn(root, user, routes = {}) {
	const fetchMock = fakeBackend({
		'POST /auth/login': loginResponse({ sub: user.id, username: user.username, role: user.role }),
		'GET /users/me': { body: user },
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

		expect(texts(root, '.topbar nav a')).toEqual(['Articles', 'My profile']);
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

		expect(texts(root, '.topbar nav a')).toEqual(['Users', 'Articles', 'My profile']);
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
		fakeBackend({ 'POST /auth/login': loginResponse({ role: 'SUPER_ADMIN' }) });

		await fill(root.querySelector('form'), { username: 'm.ricci', password: 'super-secret-1' });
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

	it('loads the articles chunk by chunk while scrolling, with the total and euro prices', async () => {
		const article = (i) => ({ id: `a${i}`, code: `ART-${String(i).padStart(3, '0')}`, description: `Article ${i}`, price: i + 0.5 });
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
		expect(texts(root, 'tbody tr:first-child td')).toEqual(['ART-001', 'Article 1', '€1.50']);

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
});
