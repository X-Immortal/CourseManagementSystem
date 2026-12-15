import { fileURLToPath, URL } from 'node:url';
import vue from '@vitejs/plugin-vue';
import { defineConfig, type UserConfig } from 'vite';

export interface PortalViteOptions {
  base: '/student/' | '/teacher/' | '/admin/';
  port: 5173 | 5174 | 5175;
  appRootUrl: string;
}

export function createPortalViteConfig(options: PortalViteOptions): UserConfig {
  return defineConfig({
    base: options.base,
    plugins: [vue()],
    resolve: {
      alias: {
        '@': fileURLToPath(new URL('./src', options.appRootUrl)),
      },
    },
    server: {
      port: options.port,
      strictPort: true,
      proxy: {
        '/api': {
          target: 'http://localhost:8180',
          changeOrigin: true,
        },
        '/authserver': {
          target: 'http://localhost:8180',
          changeOrigin: true,
          rewrite: (path) => `/api/school-sync/cas${path}`,
        },
      },
    },
  });
}
