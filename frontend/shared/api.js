// Backend access and login session, shared by both apps.
// The token lives in sessionStorage: it survives page reloads but not closing the tab.

const API_URL = import.meta.env.VITE_API_URL ?? 'http://localhost:8080';
const TOKEN_KEY = 'store.token';

// An error answered by the backend (RFC 9457 ProblemDetail): message = "detail", fieldErrors = "errors".
export class ApiError extends Error {
	constructor(status, problem) {
		super(problem?.detail ?? `Request failed (HTTP ${status})`);
		this.status = status;
		this.fieldErrors = problem?.errors ?? {};
	}
}

// ---- session ----

let token = sessionStorage.getItem(TOKEN_KEY);
let logoutNotice = null;
let expiryTimer = null;
const listeners = new Set();

// A JWT's payload (base64url JSON). Read for the expiry only: it carries no role or profile data (the backend
// never trusts claims, and every permission is enforced there).
function decode(jwt) {
	return JSON.parse(atob(jwt.split('.')[1].replace(/-/g, '+').replace(/_/g, '/')));
}

export const claims = () => (token ? decode(token) : null);

export const isLoggedIn = () => token !== null;

export function onSessionChange(listener) {
	listeners.add(listener);
	return () => listeners.delete(listener);
}

// The message shown on the login page after an automatic logout (read once).
export function takeLogoutNotice() {
	const notice = logoutNotice;
	logoutNotice = null;
	return notice;
}

function setToken(value) {
	token = value;
	clearTimeout(expiryTimer);
	if (value) {
		sessionStorage.setItem(TOKEN_KEY, value);
		const msLeft = claims().exp * 1000 - Date.now();
		expiryTimer = setTimeout(() => logout('Your session expired. Please log in again.'), Math.max(msLeft, 0));
	}
	else {
		sessionStorage.removeItem(TOKEN_KEY);
	}
	listeners.forEach((listener) => listener());
}

// Logs in only users whose role this app is meant for; anyone else is refused (the backend would answer
// their API calls with 403/404 anyway, the app just doesn't let them in). The token has no role in it: the
// role comes from GET /users/me, asked with the new token before the session starts.
export async function login(username, password, { allowedRoles, wrongRoleMessage }) {
	const { accessToken } = await api('/auth/login', { method: 'POST', body: { username, password } });
	const me = await api('/users/me', { bearer: accessToken });
	if (!allowedRoles.includes(me.role)) {
		throw new ApiError(403, { detail: wrongRoleMessage });
	}
	setToken(accessToken);
}

// Stateless JWT: there is nothing to call on the server, the token is simply forgotten.
export function logout(notice = null) {
	logoutNotice = notice;
	setToken(null);
}

if (token) {
	setToken(token); // re-arm the expiry timer after a page reload (logs out at once if already expired)
}

// ---- requests ----

// bearer: a token to use instead of the session's (login checks the role before the session starts).
export async function api(path, { method = 'GET', body, bearer = token } = {}) {
	const headers = {};
	if (bearer) headers.Authorization = `Bearer ${bearer}`;
	if (body !== undefined) headers['Content-Type'] = 'application/json';
	let response;
	try {
		response = await fetch(API_URL + path, {
			method,
			headers,
			body: body === undefined ? undefined : JSON.stringify(body),
		});
	}
	catch {
		throw new ApiError(0, { detail: `Cannot reach the backend at ${API_URL}: is it running?` });
	}
	// The token was rejected: expired, revoked by a password change, or the user/organization was deleted.
	if (response.status === 401 && token) {
		logout('Your session is no longer valid (expired, password changed or account deleted). Please log in again.');
	}
	if (!response.ok) {
		throw new ApiError(response.status, await response.json().catch(() => null));
	}
	return response.status === 204 ? null : response.json();
}
