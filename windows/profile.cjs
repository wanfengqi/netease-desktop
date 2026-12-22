'use strict';
const fs = require('node:fs');
const path = require('node:path');
const crypto = require('node:crypto');
const config = require('../electron/storage/config.cjs');
const {atomicWrite} = require('../electron/services/localLibrary.cjs');

// Each Windows account holds its own DPAPI-protected data key. Never import Electron credentials.
function vault(key) {
  return {
    isEncryptionAvailable: () => true,
    encryptString(text) {
      const iv = crypto.randomBytes(12);
      const cipher = crypto.createCipheriv('aes-256-gcm', key, iv);
      const bytes = Buffer.concat([cipher.update(text, 'utf8'), cipher.final()]);
      return Buffer.concat([iv, cipher.getAuthTag(), bytes]);
    },
    decryptString(bytes) {
      const d = crypto.createDecipheriv('aes-256-gcm', key, bytes.subarray(0, 12));
      d.setAuthTag(bytes.subarray(12, 28));
      return Buffer.concat([d.update(bytes.subarray(28)), d.final()]).toString('utf8');
    },
  };
}
async function init(dir, previous, key) {
  const target = config.init(dir, dir, vault(key));
  if (previous && !fs.existsSync(target) && !fs.existsSync(target + '.bak')) {
    const old = path.join(previous, 'tide-config.json');
    let data;
    for (const file of [old, old + '.bak']) {
      if (!fs.existsSync(file)) continue;
      try {
        const value = JSON.parse(fs.readFileSync(file, 'utf8').replace(/^\uFEFF/, ''));
        if (value && typeof value === 'object' && !Array.isArray(value)) { data = value; break; }
      } catch { /* Try the previous version's backup before giving up. */ }
    }
    if (data) {
      delete data.cookie;
      delete data.encryptedCookie;
      for (const file of ['next-local-library.json', 'next-downloads.json']) {
        const src = path.join(previous, file), dest = path.join(dir, file);
        if (fs.existsSync(src) && !fs.existsSync(dest)) fs.copyFileSync(src, dest, fs.constants.COPYFILE_EXCL);
      }
      await atomicWrite(target, data);
    }
  }
  return config.load();
}
module.exports = {init, vault};
