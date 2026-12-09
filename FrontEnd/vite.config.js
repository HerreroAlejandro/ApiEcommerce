import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

const returnUrl = process.env.MP_RETURN_URL?.trim();
const returnHost = returnUrl ? new URL(returnUrl).hostname : undefined;

export default defineConfig({
  plugins: [react()],
  server: {
    allowedHosts: returnHost ? [returnHost] : [],
  },
});
