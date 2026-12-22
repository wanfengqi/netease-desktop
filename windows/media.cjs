'use strict';
const crypto = require('node:crypto');
const fs = require('node:fs/promises');
const path = require('node:path');
const {notify, call} = require('./host.cjs');
const tokens = new Map();

function registerFile(file) {
  if (!tokens.has(file)) tokens.set(file, crypto.randomBytes(16).toString('hex'));
  return tokens.get(file);
}
function unregisterFile(file) {
  if (tokens.has(file)) notify('forget', tokens.get(file));
  tokens.delete(file);
}
async function mediaUrl(file) {
  if (!file || !(await fs.stat(file).catch(() => null))?.isFile()) return null;
  const token = registerFile(file);
  notify('media', {token, file});
  return 'local-media://audio/' + token;
}
async function cacheArt(dir, cover) {
  if (!cover?.data || cover.data.length > 16 * 1024 * 1024) return '';
  const name = crypto.createHash('sha256').update(cover.data).digest('hex') + '.jpg';
  const file = path.join(dir, 'covers', name);
  if (!(await fs.stat(file).catch(() => null))) {
    await call('cover', {name, bytes: Buffer.from(cover.data).toString('base64')});
  }
  return 'local-media://cover/' + name;
}
module.exports = {registerFile, unregisterFile, mediaUrl, cacheArt};
