'use strict';
// The only transport is the pair of inherited, private pipes to the Windows host.
const handlers = new Map();
const pending = new Map();
let serial = 0;
const write = value => process.stdout.write(JSON.stringify(value) + '\n');
const notify = (op, data, id) => process.stdout.write('!' + JSON.stringify({op, data, id}) + '\n');
function call(op, data) {
  const id = ++serial;
  return new Promise((resolve, reject) => {
    pending.set(id, {resolve, reject});
    notify(op, data, id);
  });
}
function complete({id, value, error}) {
  const task = pending.get(id);
  if (!task) return;
  pending.delete(id);
  if (error) task.reject(new Error(error));
  else task.resolve(value);
}
const app = {
  getPath: () => process.argv[2], // Only userData is requested by the shared handlers.
  getAppPath: () => __dirname,
  getVersion: () => process.argv[3],
};
const ipcMain = {
  handle: (name, fn) => handlers.set(name, fn),
  on: (name, fn) => handlers.set(name, fn),
};
const dialog = {
  showOpenDialog: (_, options) => call('choose', options.title),
  showSaveDialog: (_, options) => call('save', options.defaultPath),
};
const shell = {trashItem: file => call('trash', file)};
const session = {defaultSession: {getCacheSize: () => call('cache')}};
const mainWindow = {webContents: { send: (event, value) => write({event, value}) }};
module.exports = {app, ipcMain, dialog, shell, session, mainWindow, handlers, complete, notify, call, write};
