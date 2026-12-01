import { createPortalViteConfig } from '../../vite.shared';

export default createPortalViteConfig({
  base: '/admin/',
  port: 5175,
  appRootUrl: import.meta.url,
});
