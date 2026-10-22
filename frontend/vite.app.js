import { fileURLToPath } from 'node:url';
import { defineConfig, loadEnv } from 'vite';

const envDir = fileURLToPath(new URL('.', import.meta.url));

// Shared Vite setup of the two apps: each app folder is a Vite root with its own port and build output.
// JSX is compiled by Vite's built-in Oxc transform for Preact, so no extra plugin is needed.
export function appConfig(appDirUrl, { port, outDir }) {
	return defineConfig(({ command, mode }) => {
		if (command === 'build') {
			requireApiUrl(mode);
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

// The backend URL is baked into a build. Without VITE_API_URL the app would fall back to http://localhost:8080,
// i.e. call the visitor's own machine: a build fails instead (the dev server keeps the fallback).
function requireApiUrl(mode) {
	const url = loadEnv(mode, envDir, 'VITE_').VITE_API_URL;
	if (!url || !url.trim()) {
		throw new Error('VITE_API_URL is not set: a build needs the backend URL, e.g. '
			+ 'VITE_API_URL=https://api.example.com npm run build (http://localhost:8080 for a local build).');
	}
}
