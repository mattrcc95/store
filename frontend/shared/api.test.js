import { describe, expect, it, vi } from 'vitest';

import { fakeBackend, loginRoutes, problem } from '../test/helpers.js';
import { ApiError, api, claims, isLoggedIn, login, onSessionChange, takeLogoutNotice } from './api.js';

const ADMINS_ONLY = { allowedRoles: ['ADMIN'], wrongRoleMessage: 'Not for you.' };
const OLIVIA = { id: 'u1', role: 'ADMIN' };

describe('api', () => {
	it('turns a ProblemDetail into an ApiError with its field errors', async () => {
		fakeBackend({ 'POST /users': problem(400, 'Validation failed', { name: 'it must not be blank' }) });

		const error = await api('/users', { method: 'POST', body: {} }).catch((e) => e);

		expect(error).toBeInstanceOf(ApiError);
		expect(error.status).toBe(400);
		expect(error.message).toBe('Validation failed');
		expect(error.fieldErrors).toEqual({ name: 'it must not be blank' });
	});

	it('explains when the backend cannot be reached', async () => {
		vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new TypeError('Failed to fetch')));

		const error = await api('/users/me').catch((e) => e);

		expect(error.status).toBe(0);
		expect(error.message).toContain('Cannot reach the backend at http://localhost:8080');
	});

	it('returns the JSON body, or null for 204', async () => {
		fakeBackend({ 'GET /organizations': { body: [{ id: 'o1' }] }, 'DELETE /users/u1': { status: 204 } });

		expect(await api('/organizations')).toEqual([{ id: 'o1' }]);
		expect(await api('/users/u1', { method: 'DELETE' })).toBeNull();
	});

	it('sends the token and JSON bodies once logged in', async () => {
		const fetchMock = fakeBackend({
			...loginRoutes(OLIVIA),
			'PATCH /users/me': { body: {} },
		});
		await login('olivia', 'secret-password', ADMINS_ONLY);

		await api('/users/me', { method: 'PATCH', body: { name: 'Liv' } });

		const [url, init] = fetchMock.mock.calls[2]; // after POST /auth/login and GET /users/me
		expect(url).toBe('http://localhost:8080/users/me');
		expect(init.headers.Authorization).toMatch(/^Bearer .+\..+\..+$/);
		expect(init.headers['Content-Type']).toBe('application/json');
		expect(init.body).toBe('{"name":"Liv"}');
	});
});

describe('login', () => {
	it('keeps the token of a role the app is meant for', async () => {
		fakeBackend(loginRoutes(OLIVIA));

		await login('olivia', 'secret-password', ADMINS_ONLY);

		expect(isLoggedIn()).toBe(true);
		expect(claims().sub).toBe('u1');
		expect(sessionStorage.getItem('store.token')).not.toBeNull();
	});

	// The token carries no role: login asks for it with the new token, before keeping anything.
	it('reads the role from GET /users/me, sent with the new token', async () => {
		const fetchMock = fakeBackend(loginRoutes(OLIVIA));

		await login('olivia', 'secret-password', ADMINS_ONLY);

		const [url, init] = fetchMock.mock.calls[1];
		expect(url).toBe('http://localhost:8080/users/me');
		expect(init.headers.Authorization).toBe(`Bearer ${sessionStorage.getItem('store.token')}`);
	});

	it('refuses other roles, keeping nothing', async () => {
		fakeBackend(loginRoutes({ id: 'u2', role: 'REGULAR' }));

		const error = await login('james', 'secret-password', ADMINS_ONLY).catch((e) => e);

		expect(error.message).toBe('Not for you.');
		expect(isLoggedIn()).toBe(false);
		expect(sessionStorage.getItem('store.token')).toBeNull();
	});

	it('passes on the backend answer for wrong credentials', async () => {
		fakeBackend({ 'POST /auth/login': problem(401, 'Invalid username or password') });

		const error = await login('olivia', 'wrong', ADMINS_ONLY).catch((e) => e);

		expect(error.status).toBe(401);
		expect(error.message).toBe('Invalid username or password');
		expect(takeLogoutNotice()).toBeNull();
	});
});

describe('end of session', () => {
	it('logs out, with an explanation, when the backend rejects the token', async () => {
		fakeBackend({
			...loginRoutes(OLIVIA),
			'GET /organizations': problem(401, 'Invalid or expired access token'),
		});
		await login('olivia', 'secret-password', ADMINS_ONLY);
		const listener = vi.fn();
		onSessionChange(listener);

		await api('/organizations').catch(() => {});

		expect(isLoggedIn()).toBe(false);
		expect(listener).toHaveBeenCalled();
		expect(takeLogoutNotice()).toContain('no longer valid');
		expect(takeLogoutNotice()).toBeNull(); // read once
	});

	it('logs out by itself when the token expires', async () => {
		vi.useFakeTimers();
		fakeBackend(loginRoutes(OLIVIA, { exp: Math.floor(Date.now() / 1000) + 60 }));
		await login('olivia', 'secret-password', ADMINS_ONLY);

		vi.advanceTimersByTime(59_000);
		expect(isLoggedIn()).toBe(true);
		vi.advanceTimersByTime(1_000);

		expect(isLoggedIn()).toBe(false);
		expect(takeLogoutNotice()).toContain('expired');
	});
});
