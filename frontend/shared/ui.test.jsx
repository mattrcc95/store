import { describe, expect, it } from 'vitest';

import {
	click, fakeBackend, fill, formWithTitle, loginResponse, mount, problem, sentBodies, settle, submit, texts,
} from '../test/helpers.js';
import { isLoggedIn, login, takeLogoutNotice } from './api.js';
import { CreateUserForm, LoginPage, ProfilePage, UserPage } from './ui.jsx';

const ME = {
	id: 'u1', name: 'James', surname: 'Carter', username: 'james.carter', role: 'REGULAR',
	organization: { id: 'o1', name: 'organization_1' },
};

async function loggedInAs(role) {
	fakeBackend({ 'POST /auth/login': loginResponse({ role }) });
	await login('someone', 'secret-password', { allowedRoles: [role] });
}

describe('LoginPage', () => {
	const page = () => mount(<LoginPage appName="Store" allowedRoles={['ADMIN']} wrongRoleMessage="Wrong app." />);

	it('shows the backend error and stays on the login page', async () => {
		fakeBackend({ 'POST /auth/login': problem(401, 'Invalid username or password') });
		const root = page();

		await fill(root.querySelector('form'), { username: 'olivia', password: 'wrong' });
		await submit(root.querySelector('form'));

		expect(texts(root, '.banner.error')).toEqual(['Invalid username or password']);
		expect(isLoggedIn()).toBe(false);
	});

	it('refuses a role the app is not for', async () => {
		fakeBackend({ 'POST /auth/login': loginResponse({ role: 'REGULAR' }) });
		const root = page();

		await fill(root.querySelector('form'), { username: 'james', password: 'secret-password' });
		await submit(root.querySelector('form'));

		expect(texts(root, '.banner.error')).toEqual(['Wrong app.']);
		expect(isLoggedIn()).toBe(false);
	});
});

describe('ProfilePage', () => {
	const page = (me = ME, props = {}) => mount(<ProfilePage me={me} onSaved={() => {}} {...props} />);
	const form = (root) => formWithTitle(root, 'Edit profile');

	it('sends only the changed fields', async () => {
		await loggedInAs('REGULAR');
		const fetchMock = fakeBackend({ 'PATCH /users/me': { body: { ...ME, surname: 'Carter-Smith' } } });
		const root = page();

		await fill(form(root), { surname: 'Carter-Smith' });
		await submit(form(root));

		expect(sentBodies(fetchMock, 'PATCH', '/users/me')).toEqual([{ surname: 'Carter-Smith' }]);
		expect(texts(root, '.banner.success')).toEqual(['Profile saved.']);
	});

	it('catches different passwords without calling the backend', async () => {
		const fetchMock = fakeBackend({});
		const root = page();

		await fill(form(root), { password: 'new-password-1', confirm: 'new-password-2' });
		await submit(form(root));

		expect(texts(root, '.field-error')).toEqual(['the passwords do not match']);
		expect(fetchMock).not.toHaveBeenCalled();
	});

	it('shows the backend validation messages next to the fields', async () => {
		await loggedInAs('REGULAR');
		fakeBackend({ 'PATCH /users/me': problem(400, 'Validation failed', { password: 'it must be at least 8 characters' }) });
		const root = page();

		await fill(form(root), { password: 'short', confirm: 'short' });
		await submit(form(root));

		expect(texts(root, '.banner.error')).toEqual(['Validation failed']);
		expect(texts(root, '.field-error')).toEqual(['it must be at least 8 characters']);
		expect(isLoggedIn()).toBe(true);
	});

	it('logs out after a password change', async () => {
		await loggedInAs('REGULAR');
		fakeBackend({ 'PATCH /users/me': { body: ME } });
		const root = page();

		await fill(form(root), { password: 'new-password-1', confirm: 'new-password-1' });
		await submit(form(root));

		expect(isLoggedIn()).toBe(false);
		expect(takeLogoutNotice()).toContain('Password changed');
	});

	it('locks the SUPER_ADMIN username', () => {
		const root = page({ ...ME, username: 'm.ricci', role: 'SUPER_ADMIN', organization: null }, { usernameLocked: true });

		expect(form(root).querySelector('input[name="username"]').disabled).toBe(true);
		expect(form(root).querySelector('input[name="name"]').disabled).toBe(false);
	});
});

describe('CreateUserForm', () => {
	it('sends the organization only when given, and clears itself after creating', async () => {
		const fetchMock = fakeBackend({ 'POST /users': { status: 201, body: { id: 'u9' } } });
		let created = null;
		const root = mount(<CreateUserForm title="Add an ADMIN" organizationId="o1" onCreated={(user) => { created = user; }} />);

		await fill(root.querySelector('form'), { name: 'Ada', surname: 'One', username: 'ada.one', password: 'long-enough-1' });
		await submit(root.querySelector('form'));

		expect(sentBodies(fetchMock, 'POST', '/users')).toEqual([
			{ name: 'Ada', surname: 'One', username: 'ada.one', password: 'long-enough-1', organizationId: 'o1' },
		]);
		expect(created).toEqual({ id: 'u9' });
		expect(root.querySelector('input[name="username"]').value).toBe('');
	});

	it('shows field errors from the backend', async () => {
		fakeBackend({ 'POST /users': problem(409, "Username 'ada.one' is already taken") });
		const root = mount(<CreateUserForm title="Add a REGULAR user" onCreated={() => {}} />);

		await fill(root.querySelector('form'), { name: 'Ada', surname: 'One', username: 'ada.one', password: 'long-enough-1' });
		await submit(root.querySelector('form'));

		expect(texts(root, '.banner.error')).toEqual(["Username 'ada.one' is already taken"]);
	});
});

describe('UserPage', () => {
	const ADMIN = { ...ME, id: 'u2', username: 'ada.one', role: 'ADMIN' };

	it('explains why the last ADMIN of an organization cannot be deleted', async () => {
		fakeBackend({
			'GET /users/u2': { body: ADMIN },
			'DELETE /users/u2': problem(409, 'User is the last ADMIN of organization o1: ...'),
		});
		window.confirm = () => true;
		const root = mount(<UserPage id="u2" back={{ href: '#/users', label: 'Users' }} canDelete={() => true} />);
		await settle();

		await click(root.querySelector('button.danger'));

		const banner = root.querySelector('.banner.error');
		expect(banner.textContent).toContain('ada.one is the last ADMIN of organization_1');
		expect(banner.querySelector('a').getAttribute('href')).toBe('#/organizations/o1');
	});

	it('offers no delete button when not allowed', async () => {
		fakeBackend({ 'GET /users/u2': { body: ADMIN } });
		const root = mount(<UserPage id="u2" back={{ href: '#/users', label: 'Users' }} canDelete={() => false} />);
		await settle();

		expect(texts(root, '.details dd')).toContain('ada.one');
		expect(root.querySelector('button.danger')).toBeNull();
	});
});
