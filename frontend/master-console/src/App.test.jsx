import { describe, expect, it } from 'vitest';

import {
	click, fakeBackend, fill, formWithTitle, goTo, loginResponse, mount, sentBodies, settle, submit, texts, type,
} from '../../test/helpers.js';
import { App } from './App.jsx';

const ORG1 = { id: 'o1', name: 'organization_1' };
const ORG2 = { id: 'o2', name: 'organization_2' };
const ME = { id: 'sa', name: 'M', surname: 'Ricci', username: 'm.ricci', role: 'SUPER_ADMIN', organization: null };
const ADA = { id: 'u1', name: 'Ada', surname: 'One', username: 'ada.one', role: 'ADMIN', organization: ORG1 };
const BEN = { id: 'u2', name: 'Ben', surname: 'Two', username: 'ben.two', role: 'REGULAR', organization: ORG1 };
const CLEO = { id: 'u3', name: 'Cleo', surname: 'Three', username: 'cleo.three', role: 'ADMIN', organization: ORG2 };

async function logInAsSuperAdmin(root, routes = {}) {
	const fetchMock = fakeBackend({
		'POST /auth/login': loginResponse({ sub: ME.id, username: ME.username, role: 'SUPER_ADMIN' }),
		'GET /users/me': { body: ME },
		'GET /organizations': { body: [ORG1, ORG2] },
		'GET /users': { body: [ME, ADA, BEN, CLEO] },
		...routes,
	});
	await fill(root.querySelector('form'), { username: 'm.ricci', password: 'super-secret-1' });
	await submit(root.querySelector('form'));
	await settle();
	return fetchMock;
}

describe('Master console', () => {
	it('refuses ADMIN and REGULAR users', async () => {
		const root = mount(<App />);
		fakeBackend({ 'POST /auth/login': loginResponse({ role: 'ADMIN' }) });

		await fill(root.querySelector('form'), { username: 'ada.one', password: 'store-dev-password' });
		await submit(root.querySelector('form'));

		expect(texts(root, '.banner.error')[0]).toContain('Only the SUPER_ADMIN can use the master console');
	});

	it('lists the organizations with their ADMIN and REGULAR counts', async () => {
		const root = mount(<App />);
		await logInAsSuperAdmin(root);

		expect(texts(root, '.topbar nav a')).toEqual(['Organizations', 'All users', 'My profile']);
		expect([...root.querySelectorAll('tbody tr')].map((row) => texts(row, 'td'))).toEqual([
			['organization_1', '1', '1'],
			['organization_2', '1', '0'],
		]);
	});

	it('creates an organization and opens it', async () => {
		const root = mount(<App />);
		const fetchMock = await logInAsSuperAdmin(root, {
			'POST /organizations': { status: 201, body: { id: 'o3', name: 'organization_3' } },
			'GET /organizations/o3': { body: { id: 'o3', name: 'organization_3' } },
			'GET /users?organizationId=o3': { body: [] },
		});

		const form = formWithTitle(root, 'New organization');
		await fill(form, { name: 'organization_3' });
		await submit(form);
		await settle();

		expect(sentBodies(fetchMock, 'POST', '/organizations')).toEqual([{ name: 'organization_3' }]);
		expect(location.hash).toBe('#/organizations/o3');
		expect(root.querySelector('h1').textContent).toBe('organization_3');
		expect(texts(root, '.banner.warning')).toEqual(['This organization has no ADMIN yet: create one below.']);
	});

	it('creates ADMINs in the organization being viewed', async () => {
		const root = mount(<App />);
		const fetchMock = await logInAsSuperAdmin(root, {
			'GET /organizations/o1': { body: ORG1 },
			'GET /users?organizationId=o1': { body: [ADA, BEN] },
			'POST /users': { status: 201, body: { ...ADA, id: 'u9', username: 'new.admin' } },
		});
		await goTo('/organizations/o1');

		const form = formWithTitle(root, 'Add an ADMIN to organization_1');
		await fill(form, { name: 'New', surname: 'Admin', username: 'new.admin', password: 'long-enough-1' });
		await submit(form);

		expect(sentBodies(fetchMock, 'POST', '/users')[0].organizationId).toBe('o1');
		expect(root.querySelector('tbody a').getAttribute('href')).toBe('#/organizations/o1/users/u1');
	});

	it('deletes an organization only after its name is typed', async () => {
		const root = mount(<App />);
		const fetchMock = await logInAsSuperAdmin(root, {
			'GET /organizations/o1': { body: ORG1 },
			'GET /users?organizationId=o1': { body: [ADA, BEN] },
			'DELETE /organizations/o1': { status: 204 },
		});
		await goTo('/organizations/o1');
		const form = formWithTitle(root, 'Delete organization');
		const button = form.querySelector('button.danger');

		expect(form.querySelector('p').textContent).toContain('all its 2 user(s)');
		expect(button.disabled).toBe(true);
		await type(form.querySelector('input'), 'organization');
		expect(button.disabled).toBe(true);
		await type(form.querySelector('input'), 'organization_1');
		expect(button.disabled).toBe(false);

		await submit(form);

		expect(sentBodies(fetchMock, 'DELETE', '/organizations/o1')).toEqual([null]);
		expect(location.hash).toBe('#/organizations');
	});

	it('filters all users by organization', async () => {
		const root = mount(<App />);
		await logInAsSuperAdmin(root, { 'GET /users?organizationId=o2': { body: [CLEO] } });
		await goTo('/users');
		expect(texts(root, 'tbody td:first-child')).toEqual(['m.ricci', 'ada.one', 'ben.two', 'cleo.three']);

		const select = root.querySelector('select');
		select.value = 'o2';
		select.dispatchEvent(new Event('change', { bubbles: true }));
		await settle();

		expect(texts(root, 'tbody td:first-child')).toEqual(['cleo.three']);
	});

	it('never offers to delete himself', async () => {
		const root = mount(<App />);
		await logInAsSuperAdmin(root, { 'GET /users/sa': { body: ME }, 'GET /users/u1': { body: ADA } });

		await goTo('/users/sa');
		expect(root.querySelector('.details')).not.toBeNull();
		expect(root.querySelector('button.danger')).toBeNull();

		await goTo('/users/u1');
		expect(root.querySelector('button.danger')).not.toBeNull();
	});

	it('logs out with the button', async () => {
		const root = mount(<App />);
		await logInAsSuperAdmin(root);

		await click(root.querySelector('.who button.link'));

		expect(root.querySelector('.login')).not.toBeNull();
	});
});
