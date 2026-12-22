const fs = require('node:fs');
const path = require('node:path');

// A profile key is an opaque directory name, never a login or an access token.
function profileDirectory(root, key, canUsePreview) {
  if (!/^[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}$/.test(key)) {
    throw new Error('Invalid LIVE profile');
  }
  const directory = path.join(root, 'Profiles', key);
  const preview = path.join(root, 'Desktop');
  // Only the previous local owner/admin can adopt the old preview, at most
  // once. Never copy a cookie database between profiles or fall back on error.
  if (canUsePreview && fs.existsSync(preview) && !fs.existsSync(directory)) {
    const marker = path.join(root, 'preview-owner');
    try { fs.writeFileSync(marker,key,{flag:'wx',mode:0o600}); }
    catch (error) { if (error.code !== 'EEXIST') throw error; }
    if (fs.readFileSync(marker,'utf8') === key) return preview;
  }
  fs.mkdirSync(directory,{recursive:true,mode:0o700});
  return directory;
}
module.exports = {profileDirectory};
