import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

const returnUrl = process.env.MP_RETURN_URL?.trim();
const paymentReturn = returnUrl ? new URL(returnUrl) : null;
const frontendOrigins = new Set(['http://localhost:5173', paymentReturn?.origin]);

export default defineConfig({
  plugins: [react()],
  server: {
    allowedHosts: paymentReturn ? [paymentReturn.hostname] : [],
    proxy: {
      '/api/': {
        target: 'http://localhost:8080',
        changeOrigin: true,
        rewrite: (path) => path.replace(/^\/api/, ''),
        configure(proxy) {
          proxy.on('proxyReq', (proxyRequest, request) => {
            const origin = request.headers.origin;
            if (origin && frontendOrigins.has(origin) && new URL(origin).host === request.headers.host) {
              proxyRequest.removeHeader('origin');
            }
          });
        },
      },
    },
  },
});
