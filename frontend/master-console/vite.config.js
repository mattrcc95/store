import { appConfig } from '../vite.app.js';

// VITE_CLIENT_URL: the store client's address, for the password reset links handed to ADMINs.
export default appConfig(new URL('.', import.meta.url), {
	port: 5174, outDir: 'master-console', requiredEnv: ['VITE_CLIENT_URL'],
});
