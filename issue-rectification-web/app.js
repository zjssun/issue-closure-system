const authStore = require('./stores/auth')

App({
  onLaunch() {
    authStore.hydrate()
    authStore.loadPublicConfig().catch(() => {})
  },
  onShow() {
    if (authStore.getToken()) {
      authStore.refreshCurrentUser().catch(() => {})
    }
  },
})
