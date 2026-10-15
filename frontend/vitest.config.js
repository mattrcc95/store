import { defineConfig } from 'vitest/config';

// Unit/component tests of both apps and the shared code, in a simulated browser (happy-dom).
// Same JSX setup as the apps (vite.app.js); the backend is always faked (test/helpers.js).
export default defineConfig({
	oxc: { jsx: { runtime: 'automatic', importSource: 'preact' } },
	test: {
		environment: 'happy-dom',
		include: ['**/*.test.{js,jsx}'],
		setupFiles: ['test/setup.js'],
	},
});
