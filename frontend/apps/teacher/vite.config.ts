import { createPortalViteConfig } from '../../vite.shared';

export default createPortalViteConfig({
  base: '/teacher/',
  port: 5174,
  appRootUrl: import.meta.url,
});
