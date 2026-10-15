import { useCallback, useEffect, useState } from 'preact/hooks';

import { isLoggedIn, onSessionChange } from './api.js';

// Re-renders when the user logs in or out.
export function useLoggedIn() {
	const [loggedIn, setLoggedIn] = useState(isLoggedIn());
	useEffect(() => onSessionChange(() => setLoggedIn(isLoggedIn())), []);
	return loggedIn;
}

// Hash routing: "#/users/42" -> ["users", "42"]. navigate() changes the hash, which re-renders.
export function useRoute() {
	const read = () => location.hash.replace(/^#\/?/, '').split('/').filter(Boolean);
	const [route, setRoute] = useState(read);
	useEffect(() => {
		const onChange = () => setRoute(read());
		// The hash may have changed between the first render and now (e.g. navigate('/') right after login):
		// re-read it, since that hashchange event fired before this listener existed.
		onChange();
		addEventListener('hashchange', onChange);
		return () => removeEventListener('hashchange', onChange);
	}, []);
	return route;
}

export const navigate = (path) => {
	location.hash = path;
};

// Loads data with an async function: { data, error, reload }. Re-runs when deps change.
export function useLoad(load, deps) {
	const [state, setState] = useState({ data: null, error: null });
	const reload = useCallback(() => {
		load().then((data) => setState({ data, error: null }), (error) => setState({ data: null, error }));
	}, deps);
	useEffect(reload, [reload]);
	return { ...state, reload };
}

// State of a form submission: run(fn) clears the previous error, sets busy, and keeps the error of fn.
export function useSubmit() {
	const [error, setError] = useState(null);
	const [busy, setBusy] = useState(false);
	const run = async (fn) => {
		setError(null);
		setBusy(true);
		try {
			return await fn();
		}
		catch (e) {
			setError(e);
		}
		finally {
			setBusy(false);
		}
	};
	return { error, busy, run, setError };
}
