// Serves the download page in site/ as a Cloudflare Worker with static assets.
// The page itself reads the release list straight from the GitHub API, so this
// worker only has to hand every request to the asset store.
export default {
  async fetch(request, env) {
    return env.ASSETS.fetch(request);
  },
};
