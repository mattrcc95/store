import { fileURLToPath } from 'node:url';
import { defineConfig } from 'vite';

// Shared Vite setup of the two apps: each app folder is a Vite root with its own port and build output.
// JSX is compiled by Vite's built-in Oxc transform for Preact, so no extra plugin is needed.
export function appConfig(appDirUrl, { port, outDir }) {
	return defineConfig({
		root: fileURLToPath(appDirUrl),
		envDir: fileURLToPath(new URL('.', import.meta.url)),
		oxc: { jsx: { runtime: 'automatic', importSource: 'preact' } },
		server: { port, strictPort: true },
		preview: { port, strictPort: true },
		build: { outDir: fileURLToPath(new URL(`dist/${outDir}`, import.meta.url)), emptyOutDir: true },
	});
}
