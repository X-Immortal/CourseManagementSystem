import { createPortalViteConfig } from '../../vite.shared';

export default createPortalViteConfig({
  base: '/student/',
  port: 5173,
  appRootUrl: import.meta.url,
});
