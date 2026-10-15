import { afterEach, vi } from 'vitest';

import { logout, takeLogoutNotice } from '../shared/api.js';
import { unmountAll } from './helpers.js';

// Every test starts logged out, at the start page, with nothing rendered and the real fetch/timers.
afterEach(() => {
	unmountAll();
	logout();
	takeLogoutNotice();
	sessionStorage.clear();
	history.replaceState(null, '', '/');
	vi.useRealTimers();
	vi.unstubAllGlobals();
});
