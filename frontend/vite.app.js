import { fileURLToPath } from 'node:url';
import { defineConfig, loadEnv } from 'vite';

const envDir = fileURLToPath(new URL('.', import.meta.url));

// Shared Vite setup of the two apps: each app folder is a Vite root with its own port and build output.
// JSX is compiled by Vite's built-in Oxc transform for Preact, so no extra plugin is needed.
// requiredEnv: variables a build of this app can't do without (besides VITE_API_URL).
export function appConfig(appDirUrl, { port, outDir, requiredEnv = [] }) {
	return defineConfig(({ command, mode }) => {
		if (command === 'build') {
			requireEnv(mode, ['VITE_API_URL', ...requiredEnv]);
		}
		return {
			root: fileURLToPath(appDirUrl),
			envDir,
			oxc: { jsx: { runtime: 'automatic', importSource: 'preact' } },
			server: { port, strictPort: true },
			preview: { port, strictPort: true },
			build: { outDir: fileURLToPath(new URL(`dist/${outDir}`, import.meta.url)), emptyOutDir: true },
		};
	});
}

// URLs are baked into a build. Without them the apps would fall back to localhost (e.g. VITE_API_URL to
// http://localhost:8080, i.e. the visitor's own machine): a build fails instead (the dev servers keep the
// fallbacks).
function requireEnv(mode, names) {
	const env = loadEnv(mode, envDir, 'VITE_');
	const missing = names.filter((name) => !env[name] || !env[name].trim());
	if (missing.length > 0) {
		throw new Error(`${missing.join(', ')} not set: a build needs them, e.g. `
			+ 'VITE_API_URL=https://api.example.com npm run build (http://localhost:8080 for a local build; the '
			+ 'master console also needs VITE_CLIENT_URL, e.g. http://localhost:5173).');
	}
}
