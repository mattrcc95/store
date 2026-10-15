import { appConfig } from '../vite.app.js';

export default appConfig(new URL('.', import.meta.url), { port: 5173, outDir: 'client' });
