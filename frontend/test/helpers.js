import { render } from 'preact';
import { act } from 'preact/test-utils';
import { vi } from 'vitest';

// ---- backend ----

// An access token shaped like the backend's: only sub, ver and the standard claims, never a role (the apps only
// decode it for the expiry, never verify it).
export function fakeJwt(claims) {
	const encode = (object) => btoa(JSON.stringify(object)).replace(/=+$/, '').replace(/\+/g, '-').replace(/\//g, '_');
	const exp = Math.floor(Date.now() / 1000) + 3600;
	return `${encode({ alg: 'HS256' })}.${encode({ iss: 'store', ver: 0, exp, ...claims })}.signature`;
}

// Replaces fetch with a fake backend: routes map "METHOD /path" to { status, body } or to a function
// (requestBody) => { status, body } or a promise of it (to answer later). Unknown routes fail the test. Returns
// the mock to inspect the calls.
export function fakeBackend(routes) {
	const fetchMock = vi.fn(async (url, init = {}) => {
		const key = `${init.method ?? 'GET'} ${new URL(url).pathname}${new URL(url).search}`;
		const route = routes[key];
		if (!route) throw new Error(`Unexpected request: ${key}`);
		const { status = 200, body } = await (typeof route === 'function' ? route(init.body && JSON.parse(init.body)) : route);
		return new Response(status === 204 ? null : JSON.stringify(body), {
			status,
			headers: { 'Content-Type': status >= 400 ? 'application/problem+json' : 'application/json' },
		});
	});
	vi.stubGlobal('fetch', fetchMock);
	return fetchMock;
}

// The requests sent to "METHOD /path", as their JSON bodies (null for requests without one).
export const sentBodies = (fetchMock, method, path) => fetchMock.mock.calls
	.filter(([url, init = {}]) => (init.method ?? 'GET') === method && new URL(url).pathname === path)
	.map(([, init]) => (init.body ? JSON.parse(init.body) : null));

export const loginResponse = (claims) => ({ body: { accessToken: fakeJwt(claims), tokenType: 'Bearer', expiresIn: 3600 } });

// The two requests of a login: the token, then GET /users/me, where the apps read the role. claims: extra token
// claims (e.g. exp).
export const loginRoutes = (me, claims = {}) => ({
	'POST /auth/login': loginResponse({ sub: me.id, ...claims }),
	'GET /users/me': { body: me },
});

export const problem = (status, detail, errors) => ({ status, body: { status, detail, ...(errors && { errors }) } });

// ---- rendering ----

const containers = new Set();

export function mount(vnode) {
	const container = document.createElement('div');
	document.body.append(container);
	containers.add(container);
	act(() => render(vnode, container));
	return container;
}

export function unmountAll() {
	for (const container of containers) {
		act(() => render(null, container));
		container.remove();
	}
	containers.clear();
}

// Lets pending promises (fake requests) settle and Preact re-render.
export async function settle() {
	for (let i = 0; i < 5; i++) {
		await act(async () => {
			await new Promise((resolve) => setTimeout(resolve, 0));
		});
	}
}

export async function type(input, value) {
	await act(() => {
		input.value = value;
		input.dispatchEvent(new Event('input', { bubbles: true }));
	});
}

export async function fill(form, values) {
	for (const [name, value] of Object.entries(values)) {
		await type(form.querySelector(`input[name="${name}"]`), value);
	}
}

export async function submit(form) {
	await act(() => form.dispatchEvent(new Event('submit', { bubbles: true, cancelable: true })));
	await settle();
}

export async function click(element) {
	await act(() => element.click());
	await settle();
}

export async function goTo(hash) {
	await act(() => {
		location.hash = hash;
		window.dispatchEvent(new HashChangeEvent('hashchange'));
	});
	await settle();
}

// Replaces IntersectionObserver (happy-dom has none). The returned scrollToEnd() tells every observer still
// watching that its target came into view, as scrolling down to it would.
export function fakeIntersectionObserver() {
	const observers = new Set();
	vi.stubGlobal('IntersectionObserver', class {
		constructor(callback) {
			this.callback = callback;
		}

		observe(target) {
			this.target = target;
			observers.add(this);
		}

		disconnect() {
			observers.delete(this);
		}
	});
	return async function scrollToEnd() {
		await act(() => {
			for (const observer of [...observers]) observer.callback([{ isIntersecting: true, target: observer.target }]);
		});
		await settle();
	};
}

// ---- queries ----

export const texts = (root, selector) => [...root.querySelectorAll(selector)].map((element) => element.textContent.trim());

export const formWithTitle = (root, title) =>
	[...root.querySelectorAll('form')].find((form) => form.querySelector('h1, h2')?.textContent.includes(title));
